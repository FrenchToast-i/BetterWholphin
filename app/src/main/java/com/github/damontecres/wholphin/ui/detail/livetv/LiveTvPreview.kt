@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.detail.livetv

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive

/**
 * The guide's top-right preview: a small muted live picture of the focused channel.
 *
 * Until the picture is ready (and if the stream cannot play) the programme or channel still is
 * shown underneath, so the slot is never empty. The preview player is released when this leaves
 * the screen.
 */
@Composable
fun LiveTvPreview(
    channel: TvChannel?,
    fallbackImageUrl: String?,
    fallbackLabel: String,
    modifier: Modifier = Modifier,
    viewModel: LiveTvPreviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val channelId = channel?.id
    LaunchedEffect(channelId) {
        viewModel.show(channelId)
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stop() }
    }

    val expressive = LocalMaterialExpressive.current
    val shape = if (expressive) ExpressiveTokens.cardShape else RoundedCornerShape(12.dp)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(
                    if (expressive) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        GuideEpg.preview
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        val currentChannel = state.channelId == channelId
        val playing =
            currentChannel &&
                state.status == LiveTvPreviewViewModel.Status.PLAYING &&
                state.player != null
        if (!playing) {
            // The channel/programme name always sits under the still, not instead of it. A
            // failed or missing image used to leave the preview slot as an empty dark box; with
            // the label behind the image the slot says what it is either way.
            Text(
                text = fallbackLabel,
                color =
                    if (expressive) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        GuideEpg.text.copy(alpha = 0.55f)
                    },
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            if (!fallbackImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = fallbackImageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (currentChannel && state.status == LiveTvPreviewViewModel.Status.CONNECTING && channelId != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.4f)),
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (playing) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                        layoutParams =
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                    }
                },
                update = { view -> view.player = if (currentChannel) state.player else null },
                onRelease = { view -> view.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
