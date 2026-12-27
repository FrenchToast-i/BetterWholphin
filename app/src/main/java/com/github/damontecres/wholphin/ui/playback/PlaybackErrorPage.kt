package com.github.damontecres.wholphin.ui.playback

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.ErrorViewModel
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.glassEnter
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState

/**
 * The screen a playback failure lands on.
 *
 * The old page was a diagnostic banner in the corner: a tiny title, a log-upload button, and a
 * sentence naming two settings the viewer had to go and find. On a television that is a dead end.
 * This puts the message on a card, makes the useful escape — transcode this one title — the focused
 * primary action, and leaves the log upload as a secondary control.
 */
@Composable
fun PlaybackErrorPage(
    error: LoadingState.Error,
    onPlayWithTranscoding: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    errorViewModel: ErrorViewModel = hiltViewModel(),
) {
    val transcodingHint = stringResource(R.string.transcoding_disabled_error)
    val canTranscode = onPlayWithTranscoding != null && error.message == transcodingHint
    val phone = isPhoneLayout()
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current && !glass
    val panelShape =
        when {
            glass -> GlassTokens.panelShape
            expressive -> ExpressiveTokens.panelShape
            else -> RectangleShape
        }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(canTranscode) {
        focusRequester.tryRequestFocus()
    }
    BackHandler(onBack = onBack)
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (phone) 12.dp else 18.dp),
            modifier =
                Modifier
                    .then(
                        when {
                            glass -> Modifier.glassEnter(fromScale = 0.94f)
                            expressive -> Modifier.expressiveEnter(fromScale = 0.92f)
                            else -> Modifier
                        },
                    ).widthIn(max = 760.dp)
                    .fillMaxWidth(if (phone) 0.92f else 0.74f)
                    .then(
                        when {
                            // Over the player there is no Compose backdrop to sample, so the
                            // error card is the same smoked fallback a dialog uses — rounded, lit
                            // by the shared rim and lifted like every other pane over video.
                            glass ->
                                Modifier.glassSurface(
                                    shape = panelShape,
                                    backdrop = null,
                                    tint = GlassTokens.dialogTint,
                                    frost = GlassTokens.DIALOG_FROST,
                                    elevation = GlassTokens.dialogElevation,
                                    scrim = 0.35f,
                                )
                            expressive ->
                                Modifier
                                    .clip(panelShape)
                                    .background(Color.Black.copy(alpha = 0.42f), panelShape)
                            else -> Modifier
                        },
                    ).then(if (phone) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(
                        horizontal = if (phone) 20.dp else 32.dp,
                        vertical = if (phone) 20.dp else 28.dp,
                    ),
        ) {
            Text(
                text = stringResource(R.string.playback_error_title),
                style =
                    if (phone) {
                        MaterialTheme.typography.titleLarge
                    } else if (glass) {
                        GlassType.pageTitle
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                color = Color.White,
            )
            error.message?.let { message ->
                Text(
                    text = message,
                    style =
                        if (phone) {
                            MaterialTheme.typography.bodyMedium
                        } else if (glass) {
                            GlassType.subtitle
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
            if (phone) {
                // Phone: full-width stacked actions. Side by side they clipped in landscape,
                // and a touch screen needs a visible Back button instead of a remote hint.
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (canTranscode) {
                        Button(
                            onClick = { onPlayWithTranscoding?.invoke() },
                            glassProminent = true,
                            contentHeight = 48.dp,
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        ) {
                            Text(text = stringResource(R.string.play_with_transcoding))
                        }
                    }
                    TextButton(
                        stringRes = R.string.send_app_logs,
                        onClick = { errorViewModel.sendLogs() },
                        glassFilled = true,
                        contentHeight = 48.dp,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .then(if (canTranscode) Modifier else Modifier.focusRequester(focusRequester)),
                    )
                    TextButton(
                        stringRes = R.string.back,
                        onClick = onBack,
                        glassFilled = true,
                        contentHeight = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canTranscode) {
                        Button(
                            onClick = { onPlayWithTranscoding?.invoke() },
                            glassProminent = true,
                            modifier = Modifier.focusRequester(focusRequester),
                        ) {
                            Text(text = stringResource(R.string.play_with_transcoding))
                        }
                    }
                    TextButton(
                        stringRes = R.string.send_app_logs,
                        onClick = { errorViewModel.sendLogs() },
                        glassFilled = true,
                        modifier = if (canTranscode) Modifier else Modifier.focusRequester(focusRequester),
                    )
                }
                Text(
                    text = stringResource(R.string.playback_error_back_hint),
                    style = if (glass) GlassType.meta else MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }
        }
    }
}
