package com.github.damontecres.wholphin.services

import android.app.SearchManager
import android.content.Intent
import androidx.annotation.VisibleForTesting
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.nav.Destination
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IntentService
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val userPreferencesService: UserPreferencesService,
    ) {
        suspend fun parseIntent(intent: Intent): IntentResult {
            Timber.v("Parsing intent %s", intent)
            Timber.v("Intent extras: %s", intent.extras)
            Timber.v("Intent data: %s", intent.data)
            val action = intent.data?.host ?: intent.action
            if (
                intent.getStringParam(INTENT_ITEM_TYPE) == null &&
                (action == Intent.ACTION_MAIN || action.isNullOrBlank())
            ) {
                // Normal app launch
                return IntentResult.NoOp
            }

            val result = prepare(intent)
            if (result != null) {
                return result
            }

            // Existence of this key implies launching from Play Next channel
            if (intent.getStringParam(INTENT_ITEM_TYPE) != null) {
                return getDestinationFromChannel(intent)?.let {
                    IntentResult.Target(
                        destinations = listOf(it),
                        addHomeToBackStack = false,
                    )
                } ?: IntentResult.Error("Invalid parameters")
            }

            val normalizedAction = intent.normalizedAction(action)
            if (normalizedAction == Intent.ACTION_SEARCH || normalizedAction == ACTION_MEDIA_SEARCH) {
                val query = intent.getStringParam(SearchManager.QUERY)?.trim().orEmpty()
                return IntentResult.Target(listOf(Destination.Search(query)))
            }

            if (normalizedAction == ACTION_MEDIA_PLAY_FROM_SEARCH) {
                return resolveMediaPlay(intent)
            }

            if (normalizedAction == ACTION_RESUME) {
                return resolveResume()
            }

            val itemId = intent.itemIdParam()
            val item =
                itemId?.let {
                    try {
                        api.userLibraryApi
                            .getItem(itemId)
                            .content
                            .let { BaseItem(it) }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Error fetching item %s", itemId)
                        if (normalizedAction == Intent.ACTION_VIEW) {
                            // A link to an item that no longer exists must not throw the viewer
                            // out of the app: fall back to Home like a link with no item.
                            return IntentResult.Target(emptyList(), addHomeToBackStack = true)
                        }
                        return IntentResult.Error("Could not fetch item $itemId")
                    }
                }
            val itemDestination = item?.destination()

            val destinations =
                when (normalizedAction) {
                    Intent.ACTION_VIEW -> {
                        if (itemDestination != null) {
                            listOf(itemDestination)
                        } else {
                            // Will go to the home page
                            emptyList()
                        }
                    }

                    ACTION_PLAYBACK -> {
                        if (itemId == null || itemDestination == null) {
                            return IntentResult.Error("Cannot start playback with no itemId")
                        }
                        val position = intent.getLongParam("position")?.coerceAtLeast(0)
                        val shuffle = intent.getBooleanExtra("shuffle", false)

                        val playbackDestination =
                            Destination.Playback(
                                itemId = itemId,
                                positionMs = position ?: 0L,
                                shuffle = shuffle,
                            )

                        if (itemDestination is Destination.Playback) {
                            listOf(playbackDestination)
                        } else {
                            listOf(
                                itemDestination,
                                playbackDestination,
                            )
                        }
                    }

                    else -> {
                        return IntentResult.Error("Invalid action: ${intent.action}")
                    }
                }

            return IntentResult.Target(destinations, true)
        }

        /**
         * The host in a `wholphin://` link is a shorthand for an action, so a link can arrive
         * without an intent action (a browser or the TV assistant does not set one).
         */
        private fun Intent.normalizedAction(action: String?): String? {
            val host = data?.host?.lowercase()
            return when {
                action == Intent.ACTION_SEARCH ||
                    action == "search" ||
                    action == ACTION_MEDIA_SEARCH ||
                    host == "search" -> Intent.ACTION_SEARCH

                action == ACTION_MEDIA_PLAY_FROM_SEARCH ||
                    action == "mediaPlayFromSearch" -> ACTION_MEDIA_PLAY_FROM_SEARCH

                action == ACTION_PLAYBACK ||
                    action == "play" ||
                    host == "play" -> ACTION_PLAYBACK

                // Check the resume host before VIEW: a tapped link has the VIEW action and
                // would otherwise fall through to the normal view handler and land on Home.
                action == ACTION_RESUME || host in RESUME_HOSTS -> ACTION_RESUME

                action == Intent.ACTION_VIEW ||
                    action == "view" ||
                    host in ITEM_HOSTS -> Intent.ACTION_VIEW

                else -> {
                    // An unknown wholphin:// link opened with a browser VIEW action still falls
                    // back to Home, like a link with no item, instead of showing an error.
                    if (this.action == Intent.ACTION_VIEW) Intent.ACTION_VIEW else action
                }
            }
        }

        /**
         * A voice "play <title>" arrives as [ACTION_MEDIA_PLAY_FROM_SEARCH]. The hardware might
         * ask for a film, an episode or a series, so look the title up in the library first and
         * open the best match; an unmatched query falls back to the app's own search so the
         * command never dead-ends on a blank page.
         */
        private suspend fun resolveMediaPlay(intent: Intent): IntentResult {
            val query =
                (
                    intent.getStringParam(SearchManager.QUERY)
                        ?: intent.getStringParam(INTENT_QUERY)
                        ?: intent.getStringParam("android.app.search.query")
                )?.trim()
            if (query.isNullOrBlank()) {
                return IntentResult.Target(listOf(Destination.Search("")))
            }
            val userId = serverRepository.currentUser?.id
                ?: return IntentResult.Target(listOf(Destination.Search(query)))
            val items: List<BaseItemDto> =
                runCatching {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                searchTerm = query,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                                fields = SlimItemFields,
                                limit = 20,
                            ),
                        ).content.items
                }.getOrElse { ex ->
                    Timber.w(ex, "Voice search failed")
                    emptyList()
                }
            val match = chooseVoiceMatch(query, items)
                ?: return IntentResult.Target(listOf(Destination.Search(query)))
            val item = BaseItem(match)
            val destinations =
                when (item.type) {
                    BaseItemKind.MOVIE,
                    BaseItemKind.EPISODE,
                    -> listOf(item.destination(), Destination.Playback(item.id, item.resumeMs))

                    else -> listOf(item.destination())
                }
            return IntentResult.Target(destinations, true)
        }

        /**
         * `wholphin://resume` (also `continue` / `continue-watching`) resumes the title shown
         * first in the viewer's own Continue Watching row. The resume endpoint does not sort by
         * last played, so the newest timestamp wins.
         */
        private suspend fun resolveResume(): IntentResult {
            val userId = serverRepository.currentUser?.id
                ?: return IntentResult.Target(emptyList(), true)
            val items =
                runCatching {
                    api.itemsApi
                        .getResumeItems(
                            GetResumeItemsRequest(
                                userId = userId,
                                fields = SlimItemFields,
                                limit = 10,
                                mediaTypes = listOf(MediaType.VIDEO),
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                }.getOrElse { ex ->
                    Timber.w(ex, "Could not load resume items")
                    emptyList()
                }
            val latest =
                items.maxByOrNull {
                    it.userData
                        ?.lastPlayedDate
                        ?.atZone(java.time.ZoneId.systemDefault())
                        ?.toInstant()
                        ?.toEpochMilli()
                        ?: Long.MIN_VALUE
                }
                    ?: return IntentResult.Target(emptyList(), true)
            val item = BaseItem(latest)
            val destinations =
                when (item.type) {
                    BaseItemKind.MOVIE,
                    BaseItemKind.EPISODE,
                    -> listOf(item.destination(), Destination.Playback(item.id, item.resumeMs))

                    else -> listOf(item.destination())
                }
            return IntentResult.Target(destinations, true)
        }

        @VisibleForTesting
        internal suspend fun prepare(intent: Intent): IntentResult? {
            val appPrefs = userPreferencesService.flow.first().appPreferences

            val userId = intent.getStringParam(INTENT_USER_ID)?.toUUIDOrNull()
            val serverId = intent.getStringParam(INTENT_SERVER_ID)?.toUUIDOrNull()
            return if (userId != null && serverId != null) {
                Timber.v("Intent switches user")
                val user = serverRepository.tryChangeUser(serverId, userId)
                if (user != null) {
                    null
                } else {
                    IntentResult.Error("Error restoring user")
                }
            } else if (appPrefs.signInAutomatically) {
                Timber.v("No current user, so restoring last")
                val result = serverRepository.restoreLastSession()
                Timber.v("Restored result=%s", result)
                when (result) {
                    RestoredSession.None,
                    is RestoredSession.ServerOnly,
                    -> {
                        IntentResult.Error("Could not auto sign-in, specify a server & user")
                    }

                    is RestoredSession.Success -> {
                        if (result.currentUser.user.isProtected) {
                            IntentResult.Error("Could not auto sign-in, user is protected")
                        } else {
                            null
                        }
                    }
                }
            } else {
                IntentResult.Error("Auto sign-in not enabled")
            }
        }

        private fun Intent.getStringParam(key: String) = getStringExtra(key) ?: data?.getQueryParameter(key)

        private fun Intent.getLongParam(key: String) =
            getLongExtra(key, -1).takeIf { it >= 0 } ?: data?.getQueryParameter(key)?.toLongOrNull()

        /**
         * The item id can come as an extra or query parameter, or as the last path segment of a
         * link such as `wholphin://movie/<id>`.
         */
        private fun Intent.itemIdParam() =
            getStringParam(INTENT_ITEM_ID)?.toUUIDOrNull()
                ?: data
                    ?.takeIf { it.host?.lowercase() in ITEM_PATH_HOSTS }
                    ?.pathSegments
                    ?.lastOrNull()
                    ?.toUUIDOrNull()

        private fun getDestinationFromChannel(intent: Intent): Destination? =
            intent.let {
                val itemId =
                    it.getStringExtra(INTENT_ITEM_ID)?.toUUIDOrNull()
                val type =
                    it.getStringExtra(INTENT_ITEM_TYPE)?.let(BaseItemKind::fromNameOrNull)
                if (itemId != null && type != null) {
                    val seriesId = it.getStringExtra(INTENT_SERIES_ID)?.toUUIDOrNull()
                    val seasonId = it.getStringExtra(INTENT_SEASON_ID)?.toUUIDOrNull()
                    val episodeNumber = it.getIntExtra(INTENT_EPISODE_NUMBER, -1)
                    val seasonNumber = it.getIntExtra(INTENT_SEASON_NUMBER, -1)
                    if (seriesId != null && seasonId != null && episodeNumber >= 0 && seasonNumber >= 0) {
                        Destination.SeriesOverview(
                            itemId = seriesId,
                            type = BaseItemKind.SERIES,
                            seasonEpisode =
                                SeasonEpisodeIds(
                                    seasonId = seasonId,
                                    seasonNumber = seasonNumber,
                                    episodeId = itemId,
                                    episodeNumber = episodeNumber,
                                ),
                        )
                    } else if (type == BaseItemKind.TV_CHANNEL) {
                        // A channel is not a page with a Play button on it: the launcher row and the
                        // remote's own shortcuts are all "put the game on", so a channel goes
                        // straight to the player.
                        Destination.Playback(itemId, 0L)
                    } else {
                        Destination.MediaItem(itemId, type)
                    }
                } else {
                    null
                }
            }

        companion object {
            const val INTENT_ITEM_ID = "itemId"
            const val INTENT_ITEM_TYPE = "itemType"
            const val INTENT_SERIES_ID = "seriesId"
            const val INTENT_EPISODE_NUMBER = "epNum"
            const val INTENT_SEASON_NUMBER = "seaNum"
            const val INTENT_SEASON_ID = "seaId"
            const val INTENT_SERVER_ID = "serverId"
            const val INTENT_USER_ID = "userId"
            const val INTENT_QUERY = "query"

            const val ACTION_PLAYBACK = "com.github.damontecres.wholphin.PLAYBACK"
            const val ACTION_MEDIA_PLAY_FROM_SEARCH = "android.media.action.MEDIA_PLAY_FROM_SEARCH"
            const val ACTION_MEDIA_SEARCH = "android.intent.action.MEDIA_SEARCH"
            const val ACTION_RESUME = "resume"

            private val ITEM_HOSTS = setOf("item", "movie", "series", "episode")
            private val ITEM_PATH_HOSTS = ITEM_HOSTS + "play"
            private val RESUME_HOSTS = setOf("resume", "continue", "continue-watching")
        }
    }

sealed interface IntentResult {
    data class Error(
        val message: String,
    ) : IntentResult

    data object NoOp : IntentResult

    data class Target(
        val destinations: List<Destination>,
        val addHomeToBackStack: Boolean = true,
    ) : IntentResult
}
