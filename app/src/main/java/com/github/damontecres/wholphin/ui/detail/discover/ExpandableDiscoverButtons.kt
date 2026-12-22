package com.github.damontecres.wholphin.ui.detail.discover

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.ExpandablePlayButton
import com.github.damontecres.wholphin.ui.components.TrailerButton
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlin.time.Duration

/**
 * The action row on a Seerr detail page.
 *
 * Request is the lit action while nothing has been asked for. When a personal stream server is
 * configured, a quieter Stream button sits beside it, and an in-flight request turns the main
 * button into Stream until the library copy lands. When the title is available, the main button
 * resumes as Play or Go to.
 */
@Composable
fun ExpandableDiscoverButtons(
    canRequest: Boolean,
    canCancel: Boolean,
    availability: SeerrAvailability,
    trailers: List<Trailer>?,
    availableTextRes: Int = R.string.go_to,
    requestOnClick: () -> Unit,
    cancelOnClick: () -> Unit,
    goToOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    buttonOnFocusChanged: (FocusState) -> Unit,
    modifier: Modifier = Modifier,
    pendingOnClick: () -> Unit = {},
    /** Set when a personal stream server is configured and this title can be streamed now. */
    streamOnClick: (() -> Unit)? = null,
    streaming: Boolean = false,
    inWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null,
) {
    val firstFocus = remember { FocusRequester() }
    val streamInFlight =
        streamOnClick != null &&
            (availability == SeerrAvailability.PENDING || availability == SeerrAvailability.PROCESSING)
    val canDefaultStream = streamOnClick != null && availability == SeerrAvailability.UNKNOWN
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(8.dp),
        modifier =
            modifier
                .focusGroup()
                .focusRestorer(firstFocus),
    ) {
        val text =
            when {
                streamInFlight -> if (streaming) R.string.loading else R.string.tmdb_stream

                availability == SeerrAvailability.UNKNOWN -> R.string.request

                availability == SeerrAvailability.PARTIALLY_AVAILABLE -> R.string.go_to

                availability == SeerrAvailability.AVAILABLE -> availableTextRes

                availability == SeerrAvailability.DELETED -> R.string.delete

                availability == SeerrAvailability.BLOCKLISTED -> R.string.unavailable

                // PENDING or PROCESSING without a stream server: request is still in flight.
                else -> R.string.pending
            }
        val icon =
            when {
                streamInFlight -> if (streaming) R.string.fa_clock else R.string.fa_play

                availability == SeerrAvailability.UNKNOWN -> R.string.fa_download

                availability == SeerrAvailability.PARTIALLY_AVAILABLE ||
                    availability == SeerrAvailability.AVAILABLE -> R.string.fa_play

                availability == SeerrAvailability.DELETED -> R.string.fa_video

                availability == SeerrAvailability.BLOCKLISTED -> R.string.fa_xmark

                else -> R.string.fa_clock
            }
        val enabled =
            when {
                streamInFlight -> !streaming

                availability == SeerrAvailability.UNKNOWN -> canRequest

                availability == SeerrAvailability.PENDING ||
                    availability == SeerrAvailability.PROCESSING ||
                    availability == SeerrAvailability.PARTIALLY_AVAILABLE ||
                    availability == SeerrAvailability.AVAILABLE -> true

                else -> false
            }
        val prominent =
            streamInFlight ||
                (availability == SeerrAvailability.UNKNOWN && canRequest) ||
                availability == SeerrAvailability.PARTIALLY_AVAILABLE ||
                availability == SeerrAvailability.AVAILABLE
        item("first") {
            ExpandableFaButton(
                title = text,
                iconStringRes = icon,
                enabled = enabled,
                prominent = prominent,
                onClick = {
                    when {
                        streamInFlight -> streamOnClick?.invoke()

                        availability == SeerrAvailability.UNKNOWN -> {
                            requestOnClick.invoke()
                        }

                        availability == SeerrAvailability.PENDING ||
                            availability == SeerrAvailability.PROCESSING -> {
                            pendingOnClick.invoke()
                        }

                        availability == SeerrAvailability.PARTIALLY_AVAILABLE ||
                            availability == SeerrAvailability.AVAILABLE -> {
                            goToOnClick.invoke()
                        }

                        else -> {
                            // DELETED / BLOCKLISTED: disabled.
                        }
                    }
                },
                modifier =
                    Modifier
                        .focusRequester(firstFocus)
                        .onFocusChanged(buttonOnFocusChanged),
            )
        }
        if (canDefaultStream) {
            item("stream") {
                ExpandableFaButton(
                    title = if (streaming) R.string.loading else R.string.tmdb_stream,
                    iconStringRes = R.string.fa_play,
                    enabled = !streaming,
                    onClick = { streamOnClick?.invoke() },
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
            }
        }
        if (availability == SeerrAvailability.PARTIALLY_AVAILABLE) {
            item("request_partial") {
                ExpandableFaButton(
                    title = R.string.request,
                    iconStringRes = R.string.fa_download,
                    onClick = {
                        requestOnClick.invoke()
                    },
                    enabled = availability == SeerrAvailability.PARTIALLY_AVAILABLE,
                    modifier =
                        Modifier
                            .onFocusChanged(buttonOnFocusChanged),
                )
            }
        }

        if (canCancel) {
            item("cancel") {
                ExpandablePlayButton(
                    title = R.string.cancel,
                    icon = Icons.Default.Delete,
                    onClick = {
                        firstFocus.tryRequestFocus()
                        cancelOnClick.invoke()
                    },
                    resume = Duration.ZERO,
                    enabled = canCancel,
                    modifier =
                        Modifier
                            .onFocusChanged(buttonOnFocusChanged),
                )
            }
        }

        if (trailers != null) {
            item("trailers") {
                TrailerButton(
                    trailers = trailers,
                    trailerOnClick = trailerOnClick,
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
            }
        }

        if (onToggleWatchlist != null) {
            item("watchlist") {
                ExpandableFaButton(
                    title = if (inWatchlist) R.string.tmdb_watchlist_saved else R.string.tmdb_watchlist_add,
                    iconStringRes = R.string.fa_bookmark,
                    onClick = onToggleWatchlist,
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
            }
        }

        // More button
        // No functionality yet
//        item("more") {
//            ExpandablePlayButton(
//                R.string.more,
//                Duration.ZERO,
//                Icons.Default.MoreVert,
//                { moreOnClick.invoke() },
//                Modifier
//                    .onFocusChanged(buttonOnFocusChanged),
//            )
//        }
    }
}
