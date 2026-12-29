package com.github.damontecres.wholphin.services.tvprovider

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.database.Cursor
import android.text.format.DateFormat
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.hilt.work.HiltWorker
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.Channels
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import androidx.tvprovider.media.tv.WatchNextProgram
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.github.damontecres.wholphin.MainActivity
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.IntentService
import com.github.damontecres.wholphin.services.LatestNextUpService
import com.github.damontecres.wholphin.ui.SlimItemFields
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.firstOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.GetProgramsDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetLatestMediaRequest
import org.jellyfin.sdk.model.api.request.GetLiveTvChannelsRequest
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import java.util.UUID
import kotlin.collections.contains
import kotlin.collections.orEmpty
import kotlin.time.Duration.Companion.minutes

/**
 * Updates the Android OS resume watching row for a given Jellyfin user
 *
 * @see TvProviderSchedulerService
 */
@HiltWorker
class TvProviderWorker
    @AssistedInject
    constructor(
        @Assisted private val context: Context,
        @Assisted workerParams: WorkerParameters,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val api: ApiClient,
        private val latestNextUpService: LatestNextUpService,
        private val imageUrlService: ImageUrlService,
    ) : CoroutineWorker(context, workerParams) {
        fun BaseItem.getLocalImage(imageType: ImageType? = null): Uri? {
            val imageType =
                imageType
                    ?: when (this.type) {
                        BaseItemKind.EPISODE -> {
                            ImageType.THUMB
                        }

                        else -> {
                            if (ImageType.THUMB in this.data.imageTags.orEmpty()) {
                                ImageType.THUMB
                            } else {
                                ImageType.PRIMARY
                            }
                        }
                    }
            val serverUri = imageUrlService.getItemImageUrl(this, imageType) ?: return null
            return ImageProvider.getImageUri(serverUri)
        }

        override suspend fun doWork(): Result {
            Timber.d("Start")
            val serverId =
                inputData.getString(PARAM_SERVER_ID)?.toUUIDOrNull() ?: return Result.failure()
            val userId =
                inputData.getString(PARAM_USER_ID)?.toUUIDOrNull() ?: return Result.failure()

            if (api.baseUrl.isNullOrBlank() || api.accessToken.isNullOrBlank()) {
                // Not active
                val result = serverRepository.restoreLastSession()
                if (result !is RestoredSession.Success) {
                    Timber.w("No user found during run")
                    return Result.failure()
                }
            }
            try {
                val prefs = preferences.data.firstOrNull() ?: AppPreferences.getDefaultInstance()
                val potentialItemsToAdd =
                    getPotentialItems(
                        userId,
                        prefs.homePagePreferences.enableRewatchingNextUp,
                        prefs.homePagePreferences.maxDaysNextUp,
                    )
                val potentialItemsToAddIds = potentialItemsToAdd.map { it.id.toString() }

                Timber.v("potentialItemsToAddIds=%s", potentialItemsToAddIds)
                val currentItems = getCurrentTvChannelNextUp()
                val currentItemIds = currentItems.mapNotNull { it.internalProviderId }

                // A row the viewer removed from the launcher is marked not browsable. Remember
                // those ids so the next refresh does not put them straight back, and forget an
                // id once the server no longer offers it (watched or left Next Up).
                val channelsPrefs = context.getSharedPreferences(CHANNELS_PREFS, Context.MODE_PRIVATE)
                val dismissedKey = KEY_DISMISSED_PREFIX + userId
                val previouslyDismissed = channelsPrefs.getStringSet(dismissedKey, emptySet()).orEmpty()
                val userRemovedIds = currentItems.filterNot { it.isBrowsable }.mapNotNull { it.internalProviderId }
                val dismissed =
                    mergeDismissedIds(
                        previouslyDismissed = previouslyDismissed,
                        userRemovedIds = userRemovedIds,
                        potentialIds = potentialItemsToAddIds,
                    )
                if (dismissed != previouslyDismissed) {
                    channelsPrefs.edit(true) { putStringSet(dismissedKey, dismissed) }
                }

                val desired =
                    potentialItemsToAdd
                        .filter { it.id.toString() !in dismissed }
                        .mapNotNull { convert(it) }
                // Replace the whole row, not only the added and removed ids: a title already on
                // the row still changes its episode, resume position and engagement time.
                currentItems
                    .map { TvContractCompat.buildWatchNextProgramUri(it.id) }
                    .forEach {
                        context.contentResolver.delete(it, null, null)
                    }
                Timber.v(
                    "Replacing watch next row: current=%s desired=%s dismissed=%s",
                    currentItemIds.size,
                    desired.size,
                    dismissed.size,
                )

                // Add the fresh rows
                val addedCount =
                    if (desired.isEmpty()) {
                        0
                    } else {
                        context.contentResolver.bulkInsert(
                            WatchNextPrograms.CONTENT_URI,
                            desired.map { it.toContentValues() }.toTypedArray(),
                        )
                    }
                Timber.v("Added %s", addedCount)

                addOtherChannels()
                // Sport is its own launcher row. A failure here must not cost the viewer the
                // Continue Watching row, so it is contained rather than part of the main try.
                runCatching { addLiveSportChannel(userId) }
                    .onFailure { Timber.w(it, "Could not publish the live sport row") }

                Timber.d("Completed successfully")
            } catch (_: ApiClientException) {
                return Result.retry()
            } catch (_: Exception) {
                return Result.failure()
            }
            return Result.success()
        }

        private suspend fun getPotentialItems(
            userId: UUID,
            enableRewatching: Boolean,
            maxDaysNextUp: Int,
        ): List<BaseItem> {
            val resumeItems = latestNextUpService.getResume(userId, 10, true)
            val seriesIds = resumeItems.mapNotNull { it.data.seriesId }
            val nextUpItems =
                latestNextUpService
                    .getNextUp(userId, 10, enableRewatching, false, maxDaysNextUp)
                    .filter { it.data.seriesId != null && it.data.seriesId !in seriesIds }
            return latestNextUpService.buildCombined(resumeItems, nextUpItems)
        }

        private suspend fun getCurrentTvChannelNextUp(): List<WatchNextProgram> =
            context.contentResolver
                .query(
                    WatchNextPrograms.CONTENT_URI,
                    WatchNextProgram.PROJECTION,
                    null,
                    null,
                    null,
                )?.map(WatchNextProgram::fromCursor)
                .orEmpty()

        private fun convert(item: BaseItem): WatchNextProgram? =
            WatchNextProgram
                .Builder()
                .apply {
                    val dto = item.data
                    setInternalProviderId(item.id.toString())

                    val type =
                        when (item.type) {
                            BaseItemKind.EPISODE -> WatchNextPrograms.TYPE_TV_EPISODE
                            BaseItemKind.MOVIE -> WatchNextPrograms.TYPE_MOVIE
                            else -> WatchNextPrograms.TYPE_CLIP
                        }
                    setType(type)

                    val resumePosition = dto.userData?.playbackPositionTicks?.ticks
                    if (resumePosition != null && resumePosition >= 2.minutes) {
                        // https://developer.android.com/training/tv/discovery/guidelines-app-developers#types-of-content
                        setWatchNextType(WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                        setLastPlaybackPositionMillis(resumePosition.inWholeMilliseconds.toInt())
                    } else {
                        setWatchNextType(WatchNextPrograms.WATCH_NEXT_TYPE_NEXT)
                    }
                    dto.runTimeTicks
                        ?.ticks
                        ?.inWholeMilliseconds
                        ?.toInt()
                        ?.let(::setDurationMillis)

                    setLastEngagementTimeUtcMillis(
                        watchNextEngagementMillis(dto.userData?.lastPlayedDate),
                    )

                    setTitle(item.title)
                    setDescription(dto.overview)
                    if (item.type == BaseItemKind.EPISODE) {
                        setEpisodeTitle(item.name)
                        dto.indexNumber?.let(::setEpisodeNumber)
                        dto.parentIndexNumber?.let(::setSeasonNumber)
                    }

                    setPosterArtAspectRatio(TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_16_9)

                    setPosterArtUri(item.getLocalImage())

                    setIntent(
                        Intent(context, MainActivity::class.java)
                            .putExtra(IntentService.INTENT_ITEM_ID, item.id.toString())
                            .putExtra(IntentService.INTENT_ITEM_TYPE, item.type.serialName)
                            .apply {
                                if (item.type == BaseItemKind.EPISODE) {
                                    putExtra(
                                        IntentService.INTENT_SERIES_ID,
                                        dto.seriesId?.toString(),
                                    )
                                    putExtra(
                                        IntentService.INTENT_SEASON_ID,
                                        dto.seasonId?.toString(),
                                    )
                                    dto.parentIndexNumber?.let {
                                        putExtra(
                                            IntentService.INTENT_SEASON_NUMBER,
                                            it,
                                        )
                                    }
                                    dto.indexNumber?.let {
                                        putExtra(
                                            IntentService.INTENT_EPISODE_NUMBER,
                                            it,
                                        )
                                    }
                                }
                            },
                    )
                }.build()

        private suspend fun addOtherChannels() {
            val preferences = preferences.data.firstOrNull()
            val channelsPrefs = context.getSharedPreferences(CHANNELS_PREFS, Context.MODE_PRIVATE)

            val latest =
                api.userLibraryApi
                    .getLatestMedia(
                        GetLatestMediaRequest(
                            fields = SlimItemFields,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                            imageTypeLimit = 1,
                            parentId = null,
                            groupItems = true,
                            limit =
                                preferences?.homePagePreferences?.maxItemsPerRow
                                    ?: AppPreference.HomePageItems.defaultValue.toInt(),
                            isPlayed = null, // Server will handle user's preference
                        ),
                    ).content
                    .map { BaseItem(it, true) }

            // The channel id is cached across runs, but a channel outlives neither the viewer
            // removing the row nor the launcher dropping the app's channels. Publishing against
            // a dead id fails the program inserts (a foreign key error), and a cached id that is
            // never re-checked turns that into a permanent failure: the recently added row
            // disappeared for good the first time somebody tidied their home screen.
            repeat(CHANNEL_ATTEMPTS) { attempt ->
                val channelId = resolveChannel(channelsPrefs, KEY_LATEST_CHANNEL, R.string.recently_added)
                val programs = latest.map { convert(channelId, it).toContentValues() }.toTypedArray()

                // Delete & replace this channel's own rows only. Deleting every preview program
                // wiped the live sport row every time the recently added row refreshed.
                deleteChannelPrograms(ContentUris.parseId(channelId))
                val count =
                    context.contentResolver.bulkInsert(
                        TvContractCompat.PreviewPrograms.CONTENT_URI,
                        programs,
                    )
                Timber.v("Inserted $count records")
                if (count > 0 || programs.isEmpty() || attempt == CHANNEL_ATTEMPTS - 1) {
                    return
                }
                // The channel went away between the check and the insert. Forget it and rebuild
                // once rather than reporting a failure that has no bearing on the next run.
                Timber.w("No preview programs inserted, rebuilding the recently added channel")
                channelsPrefs.edit(true) { remove(KEY_LATEST_CHANNEL) }
            }
        }

        /**
         * The channel the recently added programs hang off, created on first use and recreated if
         * the copy remembered in preferences no longer exists.
         */
        private fun resolveChannel(
            channelsPrefs: SharedPreferences,
            key: String,
            nameRes: Int,
        ): Uri {
            val cached = channelsPrefs.getString(key, null)
            if (cached != null) {
                val cachedUri = cached.toUri()
                if (channelExists(cachedUri)) {
                    return cachedUri
                }
                Timber.d("Cached channel no longer exists, recreating")
                channelsPrefs.edit(true) { remove(key) }
            }

            val channel =
                Channel
                    .Builder()
                    .apply {
                        setDisplayName(context.getString(nameRes))
                        setType(Channels.TYPE_PREVIEW)
                        setAppLinkIntent(Intent(context, MainActivity::class.java))
                    }.build()
            val channelId =
                context.contentResolver.insert(
                    Channels.CONTENT_URI,
                    channel.toContentValues(),
                ) ?: throw IllegalStateException("channelId was null")
            channelsPrefs.edit(true) {
                putString(key, channelId.toString())
            }
            TvContractCompat.requestChannelBrowsable(
                context,
                ContentUris.parseId(channelId),
            )
            return channelId
        }

        /**
         * Today's games on the television's own home screen.
         *
         * The app cannot ring a bell on a television, but the launcher row is the next best thing:
         * the viewer sees the fixture before opening the app, and selecting it tunes the channel
         * directly. Rows are capped at six because the row is a glance, not the guide.
         */
        private suspend fun addLiveSportChannel(userId: UUID) {
            val now = LocalDateTime.now()
            val channels =
                api.liveTvApi
                    .getLiveTvChannels(
                        GetLiveTvChannelsRequest(
                            startIndex = 0,
                            userId = userId,
                            addCurrentProgram = true,
                        ),
                    ).content.items
                    .associateBy { it.id }
            val programmes =
                api.liveTvApi
                    .getPrograms(
                        GetProgramsDto(
                            userId = userId,
                            isSports = true,
                            minEndDate = now.minusMinutes(1),
                            maxStartDate = now.plusHours(12),
                            sortBy = listOf(ItemSortBy.START_DATE),
                            enableImages = true,
                            imageTypeLimit = 1,
                            limit = 24,
                        ),
                    ).content.items
            val games =
                programmes
                    .filter { dto -> dto.startDate != null && dto.endDate != null && dto.channelId != null }
                    .mapNotNull { dto -> dto.channelId?.let { channel -> channel to dto } }
                    .filter { (channelId, dto) -> channels.containsKey(channelId) && dto.endDate!!.isAfter(now) }
                    .sortedWith(
                        compareBy(
                            { (_, dto) -> dto.endDate!!.isBefore(now) },
                            { (_, dto) ->
                                java.time.Duration.between(dto.startDate!!, dto.endDate!!).toHours() > 6
                            },
                            { (_, dto) -> dto.startDate },
                        ),
                    ).distinctBy { (channelId, _) -> channelId }
                    .take(6)

            val channelsPrefs = context.getSharedPreferences(CHANNELS_PREFS, Context.MODE_PRIVATE)
            val channelUri = resolveChannel(channelsPrefs, KEY_SPORT_CHANNEL, R.string.live_sport_row)
            // Replace only this row. The recently added row has its own programs.
            deleteChannelPrograms(ContentUris.parseId(channelUri))
            val rows =
                games.mapNotNull { (channelId, dto) ->
                    val channel = channels[channelId] ?: return@mapNotNull null
                    val imageUrl =
                        imageUrlService.getItemImageUrl(
                            dto.id,
                            ImageType.PRIMARY,
                            tag = dto.imageTags?.get(ImageType.PRIMARY),
                        ) ?: channels[channelId]?.let { channelDto ->
                            imageUrlService.getItemImageUrl(
                                channelDto.id,
                                ImageType.PRIMARY,
                                tag = channelDto.imageTags?.get(ImageType.PRIMARY),
                            )
                        } ?: return@mapNotNull null
                    val title = (dto.seriesName ?: dto.name)?.replace(Regex("\\s+"), " ")?.trim()
                    if (title.isNullOrBlank()) return@mapNotNull null
                    val time =
                        DateFormat
                            .getTimeFormat(context)
                            .format(Date.from(dto.startDate!!.atZone(ZoneId.systemDefault()).toInstant()))
                    val channelName = channel.channelName ?: channel.name
                    PreviewProgram
                        .Builder()
                        .setChannelId(ContentUris.parseId(channelUri))
                        .setInternalProviderId(dto.id.toString())
                        .setType(WatchNextPrograms.TYPE_TV_EPISODE)
                        .setTitle(title)
                        .setDescription(
                            context.getString(
                                R.string.live_sport_row_description,
                                channelName ?: title,
                                time,
                            ),
                        )
                        .setPosterArtAspectRatio(TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_16_9)
                        .setPosterArtUri(imageUrl.toUri())
                        .setIntent(
                            Intent(context, MainActivity::class.java)
                                .putExtra(IntentService.INTENT_ITEM_ID, channelId.toString())
                                .putExtra(IntentService.INTENT_ITEM_TYPE, BaseItemKind.TV_CHANNEL.serialName),
                        ).build()
                }
            val count =
                context.contentResolver.bulkInsert(
                    TvContractCompat.PreviewPrograms.CONTENT_URI,
                    rows.map { it.toContentValues() }.toTypedArray(),
                )
            Timber.v("Inserted %s live sport rows", count)
        }

        /**
         * Delete this channel's preview programs.
         *
         * Android's TvProvider rejects a delete (or a query) with a selection on
         * `preview_program` ("Selection not allowed for content://android.media.tv/preview_program"),
         * so read the rows and delete each one by its own URI. That was throwing out of
         * [addOtherChannels] and failing the whole worker on recent Android TV builds.
         */
        private fun deleteChannelPrograms(channelId: Long) {
            val projection =
                arrayOf(
                    TvContractCompat.BaseTvColumns._ID,
                    TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID,
                )
            context.contentResolver
                .query(TvContractCompat.PreviewPrograms.CONTENT_URI, projection, null, null, null)
                ?.use { cursor ->
                    val idIndex = cursor.getColumnIndexOrThrow(TvContractCompat.BaseTvColumns._ID)
                    val channelIndex = cursor.getColumnIndexOrThrow(TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID)
                    while (cursor.moveToNext()) {
                        if (cursor.getLong(channelIndex) == channelId) {
                            val uri =
                                ContentUris.withAppendedId(
                                    TvContractCompat.PreviewPrograms.CONTENT_URI,
                                    cursor.getLong(idIndex),
                                )
                            context.contentResolver.delete(uri, null, null)
                        }
                    }
                }
        }

        private fun channelExists(channelUri: Uri): Boolean =
            context.contentResolver
                .query(channelUri, arrayOf(Channels._ID), null, null, null)
                ?.use { it.count > 0 }
                ?: false

        private fun convert(
            channelId: Uri,
            item: BaseItem,
        ): PreviewProgram =
            PreviewProgram
                .Builder()
                .apply {
                    setChannelId(ContentUris.parseId(channelId))

                    val dto = item.data
                    setInternalProviderId(item.id.toString())

                    val type =
                        when (item.type) {
                            BaseItemKind.SERIES -> WatchNextPrograms.TYPE_TV_SERIES
                            BaseItemKind.SEASON -> WatchNextPrograms.TYPE_TV_SEASON
                            BaseItemKind.EPISODE -> WatchNextPrograms.TYPE_TV_EPISODE
                            BaseItemKind.MOVIE -> WatchNextPrograms.TYPE_MOVIE
                            else -> WatchNextPrograms.TYPE_CLIP
                        }
                    setType(type)

                    val resumePosition = dto.userData?.playbackPositionTicks?.ticks
                    if (resumePosition != null && resumePosition >= 2.minutes) {
                        // https://developer.android.com/training/tv/discovery/guidelines-app-developers#types-of-content
                        setLastPlaybackPositionMillis(resumePosition.inWholeMilliseconds.toInt())
                    }
                    dto.runTimeTicks
                        ?.ticks
                        ?.inWholeMilliseconds
                        ?.toInt()
                        ?.let(::setDurationMillis)

                    setTitle(item.title)
                    setDescription(dto.overview)
                    if (item.type == BaseItemKind.EPISODE) {
                        setEpisodeTitle(item.name)
                        dto.indexNumber?.let(::setEpisodeNumber)
                        dto.parentIndexNumber?.let(::setSeasonNumber)
                    }

                    setPosterArtAspectRatio(TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_16_9)
                    setPosterArtUri(item.getLocalImage(ImageType.THUMB))

                    setIntent(
                        Intent(context, MainActivity::class.java)
                            .putExtra(IntentService.INTENT_ITEM_ID, item.id.toString())
                            .putExtra(IntentService.INTENT_ITEM_TYPE, item.type.serialName)
                            .apply {
                                if (item.type == BaseItemKind.EPISODE) {
                                    putExtra(
                                        IntentService.INTENT_SERIES_ID,
                                        dto.seriesId?.toString(),
                                    )
                                    putExtra(
                                        IntentService.INTENT_SEASON_ID,
                                        dto.seasonId?.toString(),
                                    )
                                    dto.parentIndexNumber?.let {
                                        putExtra(
                                            IntentService.INTENT_SEASON_NUMBER,
                                            it,
                                        )
                                    }
                                    dto.indexNumber?.let {
                                        putExtra(
                                            IntentService.INTENT_EPISODE_NUMBER,
                                            it,
                                        )
                                    }
                                }
                            },
                    )
                }.build()

        companion object {
            const val WORK_NAME = "com.github.damontecres.wholphin.services.tvprovider.TvProviderWorker"
            const val PARAM_USER_ID = "userId"
            const val PARAM_SERVER_ID = "serverId"

            private const val CHANNELS_PREFS = "channels"
            private const val KEY_LATEST_CHANNEL = "latest"
            private const val KEY_SPORT_CHANNEL = "sport"
            private const val KEY_DISMISSED_PREFIX = "dismissed_"

            /**
             * One rebuild of a vanished channel, then give up: a second failure is not a stale id.
             */
            private const val CHANNEL_ATTEMPTS = 2
        }
    }

fun <T> Cursor.map(transform: (Cursor) -> T): List<T> =
    this.use {
        buildList {
            if (moveToFirst()) {
                do {
                    add(transform.invoke(this@map))
                } while (moveToNext())
            }
        }
    }
