package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.jellyfinId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the library's copy of a streamed title is, and whether it has landed yet.
 *
 * A requested title exists in Seerr the moment it is asked for, with a Jellyfin id the server
 * creates for the arriving file. That id is what a hand-over has to play, so this reads it from
 * the same status the dialog already asked for, quietly and at most once a minute: a title that
 * is still downloading is the normal case, not an error, and a failed read must never end an
 * evening that is otherwise fine.
 */
@Singleton
class StreamUpgradeService
    @Inject
    constructor(
        private val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) {
        /** The library item the stream is waiting on, once it is known. */
        val libraryItemId = MutableStateFlow<UUID?>(null)

        /** The last availability read for the title on screen, or null when it could not be read. */
        val availability = MutableStateFlow<SeerrAvailability?>(null)

        /**
         * The title the cached values above belong to.
         *
         * This service is a singleton, so without the key a second streamed title would inherit
         * the first one's Jellyfin item: its metadata would describe another film and a hand-over
         * could open the wrong title. A different title clears both values.
         */
        private var cachedFor: Pair<Int, Boolean>? = null

        private fun noteTitle(
            tmdbId: Int,
            isMovie: Boolean,
        ) {
            val key = tmdbId to isMovie
            if (cachedFor != key) {
                cachedFor = key
                libraryItemId.value = null
                availability.value = null
            }
        }

        suspend fun findJellyfinItem(
            tmdbId: Int,
            isMovie: Boolean,
        ): UUID? {
            noteTitle(tmdbId, isMovie)
            libraryItemId.value?.let { return it }
            val mediaInfo = readQuietly(tmdbId, isMovie) ?: return null
            availability.value = SeerrAvailability.from(mediaInfo.status)
            return mediaInfo.jellyfinId?.also { libraryItemId.value = it }
        }

        /**
         * The Jellyfin item for this streamed title, once there is one.
         *
         * A film's id comes from Seerr, which creates the library item when it starts fetching.
         * An episode has no id of its own in Seerr's media info, so it is found by its show's
         * title and then by the season and number, which is what the season and episode are
         * carried on the stream destination for.
         */
        suspend fun findLibraryItem(
            tmdbId: Int,
            isMovie: Boolean,
            season: Int?,
            episode: Int?,
        ): UUID? {
            if (isMovie) return findJellyfinItem(tmdbId, isMovie = true)
            val show = findJellyfinItem(tmdbId, isMovie = false) ?: return null
            val seasonNumber = season ?: return null
            val episodeNumber = episode ?: return null
            return try {
                api.itemsApi
                    .getItems(
                        userId = serverRepository.currentUser?.id,
                        parentId = show,
                        includeItemTypes = listOf(BaseItemKind.EPISODE),
                        recursive = true,
                        // Both index numbers are always on the DTO; asking for fields the SDK
                        // does not name would only be noise.
                        fields = null,
                        // Not searched by the title passed in: for a series destination that is
                        // the show's name, and an episode's own name is what Jellyfin indexes.
                        limit = 500,
                    ).content.items
                    .firstOrNull { it.indexNumber == episodeNumber && it.parentIndexNumber == seasonNumber }
                    ?.id
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Could not look up a streamed episode: %s", ex.javaClass.simpleName)
                null
            }
        }

        /**
         * Whether the library item can be played right now.
         *
         * Seerr calls a title available once it has imported the file, but the item a stub was
         * created for exists much earlier with no source at all. Handing over to that would end
         * an evening's picture, so the item is only worth playing once it lists a media source.
         */
        suspend fun isPlayable(itemId: UUID): Boolean =
            try {
                api.itemsApi
                    .getItems(
                        userId = serverRepository.currentUser?.id,
                        ids = listOf(itemId),
                        fields = listOf(ItemFields.MEDIA_SOURCES),
                    ).content.items
                    .firstOrNull()
                    ?.mediaSources
                    .orEmpty()
                    .isNotEmpty()
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Could not read a streamed title's library copy: %s", ex.javaClass.simpleName)
                false
            }

        suspend fun availabilityFor(
            tmdbId: Int,
            isMovie: Boolean,
        ): SeerrAvailability? {
            noteTitle(tmdbId, isMovie)
            return readQuietly(tmdbId, isMovie)?.let { SeerrAvailability.from(it.status) }?.also {
                availability.value = it
            }
        }

        private suspend fun readQuietly(
            tmdbId: Int,
            isMovie: Boolean,
        ): MediaInfo? {
            if (!seerrServerRepository.active.first()) return null
            return try {
                if (isMovie) {
                    seerrService.api.moviesApi.movieMovieIdGet(movieId = tmdbId).mediaInfo
                } else {
                    seerrService.api.tvApi.tvTvIdGet(tvId = tmdbId).mediaInfo
                }
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Could not read the library copy's status: %s", ex.javaClass.simpleName)
                null
            }
        }
    }
