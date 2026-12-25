package com.github.damontecres.wholphin.ui.playback

import android.widget.Toast
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.services.getPreferredLanguage
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.subtitleApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.RemoteSubtitleInfo
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

sealed interface SubtitleSearchStatus {
    data object Inactive : SubtitleSearchStatus

    data object Searching : SubtitleSearchStatus

    data object Downloading : SubtitleSearchStatus

    data class Success(
        val options: List<RemoteSubtitleInfo>,
    ) : SubtitleSearchStatus

    data class Error(
        val message: String?,
        val ex: Exception?,
    ) : SubtitleSearchStatus
}

/**
 * Trigger a search for subtitles in the given language for the currently playing media
 */
fun PlaybackViewModel.searchForSubtitles(language: String? = null) {
    val language =
        language ?: getPreferredLanguage(
            MediaStreamType.SUBTITLE,
            preferences,
            serverRepository
                .currentUserDto
                ?.configuration,
        )?.takeIf { it.isNotNullOrBlank() }
            ?: Locale.current.language

    subtitleSearchState.update {
        it.copy(
            status = SubtitleSearchStatus.Searching,
            language = language,
        )
    }
    val itemId = state.value.currentPlayback?.itemId
    if (itemId == null) {
        subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Inactive) }
        return
    }
    viewModelScope.launchIO {
        try {
            Timber.v("Searching for remote subtitles for %s", itemId)
            val results =
                api.subtitleApi
                    .searchRemoteSubtitles(
                        itemId = itemId,
                        language = language,
                    ).content
                    .sortedWith(
                        compareByDescending<RemoteSubtitleInfo> { it.isHashMatch }
                            .thenByDescending { it.communityRating }
                            .thenByDescending { it.downloadCount },
                    )
            subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Success(results)) }
        } catch (ex: Exception) {
            Timber.e(ex, "Exception while searching for subtitles")
            subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Error(null, ex)) }
        }
    }
}

/**
 * Download the remote subtitles and attempt to activate them once complete
 */
fun PlaybackViewModel.downloadAndSwitchSubtitles(
    subtitleId: String?,
    wasPlaying: Boolean,
) {
    if (subtitleId == null) {
        subtitleSearchState.update {
            it.copy(
                status =
                    SubtitleSearchStatus.Error(
                        "Subtitle has no ID",
                        null,
                    ),
            )
        }
    } else {
        subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Downloading) }
        viewModelScope.launchIO {
            try {
                state.value.currentPlayback?.let { currentPlayback ->
                    Timber.v(
                        "Downloading remote subtitles for itemId=%s, sourceId=%s: %s",
                        currentPlayback.itemId,
                        currentPlayback.sourceId,
                        subtitleId,
                    )
                    // The download route is the item, not the media source: Jellyfin's
                    // /Items/{itemId}/RemoteSearch/Subtitles/{subtitleId} looks up the item. A
                    // media source id here answered 404 and the subtitle was never saved.
                    api.subtitleApi.downloadRemoteSubtitles(
                        itemId = currentPlayback.itemId,
                        subtitleId = subtitleId,
                    )
                    val currentSubtitleStreams =
                        currentPlayback.mediaSourceInfo.mediaStreams
                            ?.filter { it.type == MediaStreamType.SUBTITLE }
                            .orEmpty()
                    val externalPaths = currentSubtitleStreams.mapNotNull { it.path }
                    val existingIndices = currentSubtitleStreams.map { it.index }.toSet()

                    var mediaSource: MediaSourceInfo? = null
                    var newStream: MediaStream? = null
                    var attempts = 4

                    // The server triggers a refresh in the background, so query periodically for the item until its updated
                    while (attempts > 0 && newStream == null) {
                        attempts--
                        delay(1500.milliseconds)
                        val base =
                            BaseItem(api.userLibraryApi.getItem(itemId = currentPlayback.itemId).content)
                        currentItem =
                            when (currentItem) {
                                is PlaylistItem.Intro -> PlaylistItem.Intro(base)
                                is PlaylistItem.Media -> PlaylistItem.Media(base)
                            }
                        mediaSource =
                            base.data.mediaSources?.firstOrNull { it.id?.toUUIDOrNull() == currentPlayback.sourceId }
                        if (mediaSource == null) {
                            // This shouldn't happen, but just in case
                            showToast(
                                context,
                                "Item is no longer playable...",
                                Toast.LENGTH_SHORT,
                            )
                            subtitleSearchState.update {
                                it.copy(status = SubtitleSearchStatus.Inactive)
                            }
                            return@launchIO
                        }

                        val subtitleStreams =
                            mediaSource.mediaStreams
                                ?.filter { it.type == MediaStreamType.SUBTITLE }
                                .orEmpty()
                        newStream =
                            subtitleStreams.firstOrNull { stream ->
                                stream.isExternal && stream.path != null && stream.path !in externalPaths
                            } ?: subtitleStreams.firstOrNull { stream ->
                                stream.isExternal && stream.index !in existingIndices
                            }
                    }
                    val source = mediaSource
                    if (newStream == null || source == null) {
                        showToast(
                            context,
                            context.getString(R.string.subtitle_download_too_long),
                        )
                    } else {
                        var audioIndex = currentPlayback.audioIndex
                        if (audioIndex != TrackIndex.UNSPECIFIED && audioIndex >= newStream.index) {
                            // User has previously picked a specific audio track
                            // If the new external subtitle track was added before the audio track, need to adjust the audio index as well
                            Timber.v("New external subtitle, audioIndex=$audioIndex, adding 1")
                            audioIndex += 1
                            state.value.currentItemPlayback?.let { currentItemPlayback ->
                                if (currentItemPlayback.audioIndex != TrackIndex.UNSPECIFIED) {
                                    Timber.d("User has a previously saved audio index that needs to be updated")
                                    saveTrackSelection(audioIndex, MediaStreamType.AUDIO)
                                }
                            }
                        }
                        saveTrackSelection(newStream.index, MediaStreamType.SUBTITLE)
                        updateCurrentMedia {
                            it.copy(
                                sourceId = source.id,
                                audioStreams = getAudioStreams(source),
                                subtitleStreams = getSubtitleStreams(source),
                            )
                        }
                        updateCurrentPlayback {
                            it?.copy(
                                item = currentItem.item,
                                mediaSourceInfo = source,
                                audioIndex = audioIndex,
                                subtitleIndex = newStream.index,
                            )
                        }

                        this@downloadAndSwitchSubtitles.changeStreams(
                            item = currentItem.item,
                            sourceId = currentPlayback.mediaSourceInfo.id,
                            audioIndex = audioIndex,
                            subtitleIndex = newStream.index,
                            positionMs = onMain { player.currentPosition },
                            enableDirectPlay = true,
                        )
                    }
                    subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Inactive) }
                    withContext(WholphinDispatchers.Main) {
                        if (wasPlaying) {
                            player.play()
                        }
                    }
                } ?: run {
                    subtitleSearchState.update {
                        it.copy(status = SubtitleSearchStatus.Inactive)
                    }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Exception while downloading subtitles: $subtitleId")
                subtitleSearchState.update {
                    it.copy(
                        status =
                            SubtitleSearchStatus.Error(
                                null,
                                ex,
                            ),
                    )
                }
            }
        }
    }
}

fun PlaybackViewModel.cancelSubtitleSearch() {
    subtitleSearchState.update { it.copy(status = SubtitleSearchStatus.Inactive) }
}
