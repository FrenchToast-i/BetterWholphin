package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.components.glassDialogSurface
import com.github.damontecres.wholphin.ui.components.glassMenuRowShape
import com.github.damontecres.wholphin.ui.components.selectKeyPressGuard
import com.github.damontecres.wholphin.ui.theme.backdropOverlayGuard
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemColors
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.components.SelectedLeadingContent
import com.github.damontecres.wholphin.ui.requestFocusWhenReady
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialog
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialogItem
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.launch
import kotlin.time.Duration

enum class PlaybackDialogType {
    DEBUG,
    CAPTIONS,
    SETTINGS,
    AUDIO,
    PLAYBACK_SPEED,
    VIDEO_SCALE,
    SUBTITLE_DELAY,
    BITRATE,
    LIVE_SOURCE,
}

/**
 * Row colours for the playback popups (captions, audio, settings, speed, bitrate, sleep timer).
 *
 * These menus sit over the player deck and video, where the general glass menu's dark focus wash
 * is nearly invisible on the smoked pane, while the current choice's white slab reads like the
 * focused row. Here the focused row takes the same lit white slab with dark ink as every other
 * glass button, and the current choice only gets a faint wash and its leading dot.
 */
@Composable
internal fun playbackMenuRowColors(): ListItemColors =
    if (LocalLiquidGlass.current) {
        ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White.copy(alpha = 0.86f),
            pressedContentColor = Color.Black,
            selectedContainerColor = Color.White.copy(alpha = 0.14f),
            selectedContentColor = Color.White,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = Color.White.copy(alpha = 0.38f),
        )
    } else {
        ListItemDefaults.colors()
    }

@Composable
private fun expressiveDialogItemColors() =
    if (LocalLiquidGlass.current) {
        playbackMenuRowColors()
    } else if (LocalMaterialExpressive.current) {
        ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = MaterialTheme.colorScheme.secondary,
            focusedContentColor = MaterialTheme.colorScheme.onSecondary,
            pressedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            pressedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    } else {
        ListItemDefaults.colors()
    }

@Composable
private fun expressiveDialogItemShape() =
    if (LocalLiquidGlass.current) {
        glassMenuRowShape()
    } else if (LocalMaterialExpressive.current) {
        ListItemDefaults.shape(
            shape = ExpressiveTokens.cardShape,
            focusedShape = ExpressiveTokens.cardShape,
            pressedShape = ExpressiveTokens.cardShape,
            selectedShape = ExpressiveTokens.cardShape,
            disabledShape = ExpressiveTokens.cardShape,
            focusedSelectedShape = ExpressiveTokens.cardShape,
            focusedDisabledShape = ExpressiveTokens.cardShape,
            pressedSelectedShape = ExpressiveTokens.cardShape,
        )
    } else {
        ListItemDefaults.shape()
    }

/**
 * The pane behind a playback submenu. These popups are their own windows over the player, so in
 * glass mode they take the same smoked fallback as every other dialog instead of a stock grey
 * elevation slab. Expressive keeps its spring entrance and large radius; classic keeps its slab.
 */
@Composable
internal fun Modifier.playbackPopupSurface(): Modifier {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current && !glass
    if (glass) {
        // The dialog fallback tops out at 62% smoke, which still let the deck underneath show
        // through these menus. A quiet dark backing keeps the labels on a solid pane while the
        // glass rim and lift stay on top.
        return this
            .background(Color.Black.copy(alpha = 0.72f), GlassTokens.panelShape)
            .glassDialogSurface()
    }
    return this
        .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.94f) else Modifier)
        .background(
            MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
            shape = if (expressive) ExpressiveTokens.panelShape else RoundedCornerShape(8.dp),
        )
}

data class PlaybackSettings(
    val showDebugInfo: Boolean,
    val audioIndex: Int?,
    val audioStreams: List<SimpleMediaStream>,
    val subtitleIndex: Int?,
    val subtitleStreams: List<SimpleMediaStream>,
    val playbackSpeed: Float,
    val contentScale: ContentScale,
    val subtitleDelay: Duration,
    val hasSubtitleDownloadPermission: Boolean,
    val playbackSpeedEnabled: Boolean,
    val maxBitrate: Long,
    val isLiveTv: Boolean,
    val liveDirectSource: Boolean,
    val liveDirectSourceAvailable: Boolean,
    val transcodingAllowed: Boolean,
)

/**
 * Centralized UI component for displaying dialogs during playback
 *
 * Typically, the user will click something generating a [com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction] which translates into the
 * [PlaybackDialogType] determining which dialog is shown by this component.
 *
 * @see com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
 */
@Composable
fun PlaybackDialog(
    enableSubtitleDelay: Boolean,
    enableVideoScale: Boolean,
    type: PlaybackDialogType,
    settings: PlaybackSettings,
    onDismissRequest: () -> Unit,
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onChangeSubtitleDelay: (Duration) -> Unit,
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // TODO, shouldn't this work out of the box?
    val leftGravity = remember(isLtr) { if (isLtr) Gravity.START else Gravity.END }
    val rightGravity = remember(isLtr) { if (isLtr) Gravity.END else Gravity.START }
    when (type) {
        PlaybackDialogType.DEBUG -> {
            throw IllegalStateException("Should not open a dialog with " + PlaybackDialogType.DEBUG)
        }

        PlaybackDialogType.CAPTIONS -> {
            SubtitleChoiceBottomDialog(
                choices = settings.subtitleStreams,
                currentChoice = settings.subtitleIndex,
                header = stringResource(R.string.subtitles),
                hasDownloadPermission = settings.hasSubtitleDownloadPermission,
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { subtitleIndex ->
                    onDismissRequest.invoke()
                    if (subtitleIndex >= 0) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(subtitleIndex))
                    } else if (subtitleIndex == TrackIndex.DISABLED) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.DISABLED))
                    } else if (subtitleIndex == TrackIndex.ONLY_FORCED) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.ONLY_FORCED))
                    }
                },
                onSelectSearch = {
                    onDismissRequest.invoke()
                    onPlaybackActionClick.invoke(PlaybackAction.SearchCaptions)
                },
                gravity = rightGravity,
            )
        }

        PlaybackDialogType.SETTINGS -> {
            val options =
                buildList {
                    add(
                        BottomDialogItem(
                            data = PlaybackDialogType.PLAYBACK_SPEED,
                            headline = stringResource(R.string.playback_speed),
                            supporting = settings.playbackSpeed.toString(),
                            enabled = settings.playbackSpeedEnabled,
                        ),
                    )
                    if (enableVideoScale) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.VIDEO_SCALE,
                                headline = stringResource(R.string.video_scale),
                                supporting =
                                    playbackScaleOptions[settings.contentScale]
                                        ?.let { stringResource(it) },
                            ),
                        )
                    }
                    if (enableSubtitleDelay) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.SUBTITLE_DELAY,
                                headline = stringResource(R.string.subtitle_delay),
                                supporting = settings.subtitleDelay.toString(),
                            ),
                        )
                    }
                    if (settings.transcodingAllowed) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.BITRATE,
                                headline = stringResource(R.string.max_bitrate),
                                supporting = remember(settings.maxBitrate) { formatMaxBitrate(settings.maxBitrate) },
                            ),
                        )
                    }
                    if (settings.isLiveTv) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.LIVE_SOURCE,
                                headline = stringResource(R.string.live_stream_source),
                                supporting =
                                    when {
                                        !settings.liveDirectSourceAvailable ->
                                            stringResource(R.string.live_source_unavailable)
                                        settings.liveDirectSource ->
                                            stringResource(R.string.live_source_direct)
                                        else -> stringResource(R.string.live_source_server)
                                    },
                                enabled = settings.liveDirectSourceAvailable,
                            ),
                        )
                    }
                    add(
                        BottomDialogItem(
                            data = PlaybackDialogType.DEBUG,
                            headline = stringResource(if (settings.showDebugInfo) R.string.hide_debug_info else R.string.show_debug_info),
                            supporting = null,
                        ),
                    )
                }
            BottomDialog(
                choices = options,
                currentChoice = null,
                header = stringResource(R.string.settings),
                onDismissRequest = onDismissRequest,
                onSelectChoice = { _, choice ->
                    if (choice.data == PlaybackDialogType.DEBUG) {
                        onPlaybackActionClick.invoke(PlaybackAction.ShowDebug)
                    } else {
                        onClickPlaybackDialogType(choice.data)
                    }
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.AUDIO -> {
            StreamChoiceBottomDialog(
                choices = settings.audioStreams,
                currentChoice = settings.audioIndex,
                header = stringResource(R.string.audio),
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.ToggleAudio(choice.index))
                },
                gravity = rightGravity,
            )
        }

        PlaybackDialogType.PLAYBACK_SPEED -> {
            val choices =
                playbackSpeedOptions.map {
                    BottomDialogItem(
                        data = it.toFloat(),
                        headline = it,
                        supporting = null,
                    )
                }
            BottomDialog(
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.playbackSpeed },
                header = stringResource(R.string.playback_speed),
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, value ->
                    onPlaybackActionClick.invoke(PlaybackAction.PlaybackSpeed(value.data))
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.VIDEO_SCALE -> {
            val choices =
                playbackScaleOptions.map { (scale, name) ->
                    BottomDialogItem(
                        data = scale,
                        headline = stringResource(name),
                        supporting = null,
                    )
                }
            BottomDialog(
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.contentScale },
                header = stringResource(R.string.video_scale),
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.Scale(choice.data))
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.SUBTITLE_DELAY -> {
            Dialog(
                onDismissRequest = onDismissRequest,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
                dialogWindowProvider?.window?.setDimAmount(0f)

                Box(
                    modifier =
                        Modifier
                            .backdropOverlayGuard()
                            .selectKeyPressGuard()
                            .wrapContentSize()
                            .then(
                                if (LocalLiquidGlass.current) {
                                    // Own window over the player: the same smoked glass fallback as
                                    // every other dialog.
                                    Modifier.playbackPopupSurface()
                                } else {
                                    Modifier.background(
                                        AppColors.TransparentBlack50,
                                        shape =
                                            if (LocalMaterialExpressive.current) {
                                                ExpressiveTokens.panelShape
                                            } else {
                                                RoundedCornerShape(16.dp)
                                            },
                                    )
                                },
                            ),
                ) {
                    SubtitleDelay(
                        delay = settings.subtitleDelay,
                        onChangeDelay = onChangeSubtitleDelay,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }

        PlaybackDialogType.BITRATE -> {
            val choices =
                AppPreference.bitrateValues.map { bitrate ->
                    BottomDialogItem(
                        data = bitrate,
                        headline = formatMaxBitrate(bitrate),
                        supporting = null,
                    )
                }
            BottomDialog(
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.maxBitrate },
                header = stringResource(R.string.max_bitrate),
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.ChangeBitrate(choice.data))
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.LIVE_SOURCE -> {
            val choices =
                listOf(
                    BottomDialogItem(
                        data = false,
                        headline = stringResource(R.string.live_source_server),
                        supporting = stringResource(R.string.live_source_server_summary),
                    ),
                    BottomDialogItem(
                        data = true,
                        headline = stringResource(R.string.live_source_direct),
                        supporting = stringResource(R.string.live_source_direct_summary),
                        enabled = settings.liveDirectSourceAvailable,
                    ),
                )
            BottomDialog(
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.liveDirectSource },
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onDismissRequest.invoke()
                    onPlaybackActionClick.invoke(PlaybackAction.SetLiveSource(choice.data))
                },
                gravity = leftGravity,
            )
        }
    }
}

@Composable
fun SubtitleChoiceBottomDialog(
    choices: List<SimpleMediaStream>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int) -> Unit,
    onSelectSearch: () -> Unit,
                gravity: Int,
                hasDownloadPermission: Boolean,
                currentChoice: Int? = null,
                header: String? = null,
) {
    val numberBefore = 2
    val initialChoice =
        remember(choices) {
            choices.indexOfFirstOrNull { it.index == currentChoice }
        }
    val scope = rememberCoroutineScope()
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = initialChoice?.plus(numberBefore) ?: 0,
        )
    val firstFocusRequester = remember { FocusRequester() }
    val lastFocusRequester = remember { FocusRequester() }
    val choiceFocusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    LaunchedEffect(Unit) {
        val focusRequester =
            initialChoice?.let { choiceFocusRequesters.getOrNull(it) } ?: firstFocusRequester
        focusRequester.requestFocusWhenReady()
    }
    // TODO enforcing a width ends up ignore the gravity
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        dialogWindowProvider?.window?.let { window ->
            window.setGravity(Gravity.BOTTOM or gravity) // Move down, by default dialogs are in the centre
            window.setDimAmount(0f) // Remove dimmed background of ongoing playback
        }

        Box(
            modifier =
                Modifier
                    .backdropOverlayGuard()
                    .selectKeyPressGuard()
                    .wrapContentSize()
                    .padding(8.dp)
                    .playbackPopupSurface(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                header?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (LocalLiquidGlass.current) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .fillMaxWidth()
//                        .widthIn(max = 240.dp)
                        .wrapContentWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    ListItem(
                        selected = currentChoice == TrackIndex.DISABLED,
                        interactionSource = interactionSource,
                        shape = expressiveDialogItemShape(),
                        colors = expressiveDialogItemColors(),
                        onClick = {
                            onSelectChoice(TrackIndex.DISABLED)
                        },
                        leadingContent = {
                            SelectedLeadingContent(currentChoice == TrackIndex.DISABLED)
                        },
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.none),
                            )
                        },
                        supportingContent = {},
                        modifier =
                            Modifier
                                .focusRequester(firstFocusRequester)
                                .onKeyEvent {
                                    if (focused && isUp(it) && it.type == KeyEventType.KeyDown) {
                                        scope.launch {
                                            listState.animateScrollToItem(Int.MAX_VALUE)
                                            lastFocusRequester.tryRequestFocus()
                                        }
                                        return@onKeyEvent true
                                    }
                                    false
                                },
                    )
                }
                item {
                    ListItem(
                        selected = currentChoice == TrackIndex.ONLY_FORCED,
                        shape = expressiveDialogItemShape(),
                        colors = expressiveDialogItemColors(),
                        onClick = {
                            onSelectChoice(TrackIndex.ONLY_FORCED)
                        },
                        leadingContent = {
                            SelectedLeadingContent(currentChoice == TrackIndex.ONLY_FORCED)
                        },
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.only_forced_subtitles),
                            )
                        },
                        supportingContent = {},
                    )
                    if (choices.isNotEmpty()) {
                        HorizontalDivider()
                    }
                }
                itemsIndexed(choices) { index, choice ->
                    val interactionSource = remember { MutableInteractionSource() }
                    ListItem(
                        selected = choice.index == currentChoice,
                        shape = expressiveDialogItemShape(),
                        colors = expressiveDialogItemColors(),
                        onClick = {
                            onSelectChoice(choice.index)
                        },
                        leadingContent = {
                            SelectedLeadingContent(choice.index == currentChoice)
                        },
                        headlineContent = {
                            Text(
                                text = choice.streamTitle ?: choice.displayTitle,
                            )
                        },
                        supportingContent = {
                            if (choice.streamTitle != null) Text(choice.displayTitle)
                        },
                        interactionSource = interactionSource,
                        modifier = Modifier.focusRequester(choiceFocusRequesters[index]),
                    )
                }
                item {
                    HorizontalDivider()
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    ListItem(
                        selected = false,
                        enabled = hasDownloadPermission,
                        shape = expressiveDialogItemShape(),
                        colors = expressiveDialogItemColors(),
                        onClick = onSelectSearch,
                        leadingContent = {},
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.search_and_download),
                            )
                        },
                        supportingContent = {},
                        interactionSource = interactionSource,
                        modifier =
                            Modifier
                                .focusRequester(lastFocusRequester)
                                .focusProperties { canFocus = hasDownloadPermission }
                                .onKeyEvent {
                                    if (focused && isDown(it) && it.type == KeyEventType.KeyDown) {
                                        scope.launch {
                                            listState.animateScrollToItem(0)
                                            firstFocusRequester.tryRequestFocus()
                                        }
                                        return@onKeyEvent true
                                    }
                                    false
                                },
                    )
                }
                }
            }
        }
    }
}

@Composable
fun StreamChoiceBottomDialog(
    choices: List<SimpleMediaStream>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int, SimpleMediaStream) -> Unit,
    gravity: Int,
    currentChoice: Int? = null,
    header: String? = null,
) {
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    LaunchedEffect(Unit) {
        if (choices.isNotEmpty()) {
            val target =
                choices.indexOfFirstOrNull { it.index == currentChoice } ?: 0
            focusRequesters.getOrNull(target)?.requestFocusWhenReady()
        }
    }
    // TODO enforcing a width ends up ignore the gravity
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        dialogWindowProvider?.window?.let { window ->
            window.setGravity(Gravity.BOTTOM or gravity) // Move down, by default dialogs are in the centre
            window.setDimAmount(0f) // Remove dimmed background of ongoing playback
        }

        Box(
            modifier =
                Modifier
                    .backdropOverlayGuard()
                    .selectKeyPressGuard()
                    .wrapContentSize()
                    .padding(8.dp)
                    .playbackPopupSurface(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                header?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (LocalLiquidGlass.current) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
//                        .widthIn(max = 240.dp)
                        .wrapContentWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(choices) { index, choice ->
                    val interactionSource = remember { MutableInteractionSource() }
                    ListItem(
                        selected = choice.index == currentChoice,
                        shape = expressiveDialogItemShape(),
                        colors = expressiveDialogItemColors(),
                        onClick = {
                            onDismissRequest()
                            onSelectChoice(index, choice)
                        },
                        leadingContent = {
                            SelectedLeadingContent(choice.index == currentChoice)
                        },
                        headlineContent = {
                            Text(
                                text = choice.streamTitle ?: choice.displayTitle,
                            )
                        },
                        supportingContent = {
                            if (choice.streamTitle != null) Text(choice.displayTitle)
                        },
                        interactionSource = interactionSource,
                        modifier = Modifier.focusRequester(focusRequesters[index]),
                    )
                }
                }
            }
        }
    }
}
