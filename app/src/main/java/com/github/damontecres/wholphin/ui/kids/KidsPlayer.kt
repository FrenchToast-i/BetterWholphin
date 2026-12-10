package com.github.damontecres.wholphin.ui.kids

import android.content.Context
import android.widget.Toast
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlaybackNetworkGateway
import com.github.damontecres.wholphin.services.pbs.PbsKidsService
import com.github.damontecres.wholphin.services.pbs.PbsVideo
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays a PBS KIDS video from either show's page.
 *
 * A video the library already has opens as its own library item, which is the better picture and
 * keeps resume and watched state. Anything else is resolved from PBS at the moment it is opened —
 * the site rotates its stream addresses — and handed to the player as a stream.
 */
@Singleton
class KidsPlayer
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val pbsService: PbsKidsService,
        private val libraryMatcher: PbsLibraryMatcher,
        private val navigationManager: NavigationManager,
    ) {
        suspend fun play(
            showTitle: String?,
            showSlug: String?,
            video: PbsVideo,
        ) {
            val library = libraryMatcher.find(showTitle, video.title)
            if (library != null) {
                navigationManager.navigateTo(Destination.Playback(itemId = library, positionMs = 0L))
                return
            }
            val resolved = pbsService.resolve(video)
            val url = resolved.getOrNull()
            if (url == null) {
                Timber.w(resolved.exceptionOrNull(), "Could not resolve PBS video %s", video.title)
                showToast(context, context.getString(R.string.pbs_play_failed), Toast.LENGTH_LONG)
                return
            }
            // The player's HTTP stack is the app's authenticated one. A PBS stream is not the
            // household's server, so its own origin is claimed for the session and the library's
            // credential is stripped from its requests; the player releases it on the way out.
            PlaybackNetworkGateway.beginPbs(url)
            navigationManager.navigateTo(
                Destination.PlaybackStream(
                    url = url,
                    // Not a TMDB title: nothing about this video may be looked up as one.
                    tmdbId = null,
                    title = video.title,
                    pbsVideoId = video.id,
                    showTitle = showTitle ?: showSlug,
                    durationMs = video.duration?.let { it * 1_000L },
                    posterUrl = video.image,
                    description = video.description,
                ),
            )
        }
    }
