package com.github.damontecres.wholphin.ui.kids

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which PBS videos the viewer's own library already has.
 *
 * A copy in the library is the better playback: Jellyfin's own stream, resume position and watched
 * state all work on it, and it costs PBS nothing. So before a PBS stream is opened, the library is
 * asked for an episode of the same show with the same name. A library without the show simply
 * answers nothing, and the PBS stream plays.
 */
@Singleton
class PbsLibraryMatcher
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) {
        /**
         * The library episode for one PBS video, if the library has it.
         *
         * Both names are searched together, and the match is narrowed to the show's own series
         * so "Wild Kratts" cannot match some other show's episode that happens to share a name.
         */
        suspend fun find(
            showTitle: String?,
            videoTitle: String,
        ): UUID? =
            withContext(WholphinDispatchers.IO) {
                val searchTerm = listOfNotNull(showTitle, videoTitle.takeUnless { it == showTitle }).joinToString(" ").trim()
                if (searchTerm.isBlank()) return@withContext null
                try {
                    api.itemsApi
                        .getItems(
                            userId = serverRepository.currentUser?.id,
                            includeItemTypes = listOf(BaseItemKind.EPISODE),
                            recursive = true,
                            searchTerm = searchTerm,
                            limit = 20,
                            enableImages = true,
                        ).content.items
                        .firstOrNull { episode ->
                            episode.name?.equals(videoTitle, ignoreCase = true) == true &&
                                (
                                    showTitle == null ||
                                        episode.seriesName?.equals(showTitle, ignoreCase = true) == true
                                )
                        }?.id
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Could not look a PBS video up in the library: %s", ex.javaClass.simpleName)
                    null
                }
            }
    }
