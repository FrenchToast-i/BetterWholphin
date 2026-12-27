package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.ui.components.isPhoneLayout

import android.content.res.Resources
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.services.StreamChoiceResult
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.playback.SimpleMediaStream
import com.github.damontecres.wholphin.ui.roundMinutes
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.backdropOverlayGuard
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

/**
 * Parameters for rendering a [DialogPopup]
 */
data class DialogParams(
    val fromLongClick: Boolean,
    val title: String,
    val items: List<DialogItemEntry>,
)

private val SelectKeyCodes =
    setOf(
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A,
    )

/**
 * Swallows a Select release that arrives in a dialog window without a matching press in it.
 *
 * Holding OK on a card opens a context menu on the first repeat while the key is still down.
 * The new dialog window receives the rest of that hold and its final key-up, even though the
 * focused row never saw the key-down. The row read the release as a click, so long-pressing a
 * tile immediately chose the first menu item. This guard runs on the preview pass at the dialog
 * root: only a Select key-down with repeatCount 0 (a fresh press inside this window) arms the
 * release, and an unarmed release is consumed before any child sees it. Every dialog root uses
 * this modifier, so the same rule covers menus, pickers and prompts app-wide.
 */
@Composable
fun Modifier.selectKeyPressGuard(): Modifier {
    val armed = remember { booleanArrayOf(false) }
    return this.onPreviewKeyEvent { event ->
        val native = event.nativeKeyEvent
        if (native.keyCode !in SelectKeyCodes) return@onPreviewKeyEvent false
        when (native.action) {
            KeyEvent.ACTION_DOWN -> {
                if (native.repeatCount == 0) armed[0] = true
                false
            }

            KeyEvent.ACTION_UP -> {
                val freshPress = armed[0]
                armed[0] = false
                // Consume the orphan release; let a release that matches a press here through.
                !freshPress
            }

            else -> false
        }
    }
}

sealed interface DialogItemEntry

data object DialogItemDivider : DialogItemEntry

/**
 * An item within a [DialogPopup]
 */
data class DialogItem(
    val headlineContent: @Composable () -> Unit,
    val onClick: () -> Unit,
    val overlineContent: @Composable (() -> Unit)? = null,
    val supportingContent: @Composable (() -> Unit)? = null,
    val leadingContent: @Composable (BoxScope.() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val dismissOnClick: Boolean = false,
) : DialogItemEntry {
    constructor(
        @StringRes text: Int,
        @StringRes iconStringRes: Int,
        iconColor: Color = Color.Unspecified,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = stringResource(text),
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
                fontFamily = FontAwesome,
                color = iconColor,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        @StringRes iconStringRes: Int,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontFamily = FontAwesome,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        icon: ImageVector,
        iconColor: Color? = null,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = iconColor ?: LocalContentColor.current,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    companion object {
        fun divider(): DialogItemEntry = DialogItemDivider
    }
}

/**
 * Show a dialog with a list of entries.
 */
@Composable
fun DialogPopup(
    showDialog: Boolean,
    title: String,
    dialogItems: List<DialogItemEntry>,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    /**
     * Optional size for the scrollable item list. Long menus otherwise measure taller than the
     * TV screen: the pane is clipped at both edges and the final actions (Clear filters, Close)
     * cannot be seen without scrolling a list whose edges are already off screen.
     */
    listModifier: Modifier = Modifier,
) {
    // selectKeyPressGuard() below handles the long-press key-up itself, for holds of any length.
    if (showDialog) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties,
        ) {
            val glass = LocalLiquidGlass.current
            val expressive = LocalMaterialExpressive.current
            val shape =
                if (glass) {
                    GlassTokens.panelShape
                } else if (expressive) {
                    ExpressiveTokens.panelShape
                } else {
                    androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                }
            DialogPopupContent(
                title = title,
                dialogItems = dialogItems,
                onDismissRequest = onDismissRequest,
                dismissOnClick = dismissOnClick,
                listModifier = listModifier,
                modifier =
                    Modifier
                        .backdropOverlayGuard()
                        .selectKeyPressGuard()
                        .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.92f) else Modifier)
                        .glassDialogSurface(shape = shape, classicElevation = elevation)
                        .padding(PaddingValues(if (glass) 20.dp else 24.dp)),
            )
        }
    }
}

@Composable
fun DialogPopupContent(
    title: String,
    dialogItems: List<DialogItemEntry>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnClick: Boolean = true,
    listModifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = title,
            // `onSurface` is a dark ink in the glass colour scheme: on a smoked dialog pane it
            // would be nearly invisible, which made a long-press menu look like it had no title.
            style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.titleLarge,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val focusRequesters = remember(dialogItems.size) { List(dialogItems.size) { FocusRequester() } }
        LazyColumn(
            state = listState,
            modifier = listModifier,
        ) {
            itemsIndexed(dialogItems) { index, item ->
                when (item) {
                    is DialogItemDivider -> {
                        HorizontalDivider(Modifier.height(16.dp))
                    }

                    is DialogItem -> {
                        val phone = isPhoneLayout()
                        val performClick = {
                            if (dismissOnClick || item.dismissOnClick) {
                                onDismissRequest.invoke()
                            }
                            item.onClick.invoke()
                        }
                        if (phone) {
                            // The TV ListItem centres its content inside the row, which on a
                            // phone made every choice sit in the middle with the selected one
                            // shifted right by its dot. A touch dialog gets a simple left-aligned
                            // row with the dot column always reserved.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .phoneTouchClick(
                                            enabled = item.enabled,
                                            onClick = performClick,
                                        ).padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Box(
                                    modifier = Modifier.width(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    item.leadingContent?.invoke(this)
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    item.overlineContent?.invoke()
                                    item.headlineContent()
                                    item.supportingContent?.invoke()
                                }
                                item.trailingContent?.invoke()
                            }
                        } else {
                            val interactionSource = remember { MutableInteractionSource() }
                            val focused by interactionSource.collectIsFocusedAsState()
                            ListItem(
                                selected = item.selected,
                                enabled = item.enabled,
                                shape = glassMenuRowShape(),
                                colors = glassMenuRowColors(),
                                glow = glassMenuRowGlow(),
                                onClick = performClick,
                                headlineContent = item.headlineContent,
                                overlineContent = item.overlineContent,
                                supportingContent = item.supportingContent,
                                leadingContent = item.leadingContent,
                                trailingContent = item.trailingContent,
                                interactionSource = interactionSource,
                                modifier =
                                    Modifier
                                        .phoneTouchClick(
                                            enabled = item.enabled,
                                            onClick = performClick,
                                        ).focusRequester(focusRequesters[index])
                                        // A disabled row is information, not an action. Leaving it
                                        // focusable put a dead stop between Refresh and Close and
                                        // drew a focus ring around a row that could not be activated.
                                        .focusProperties { canFocus = item.enabled }
                                        .lazyListWrapScrolling(
                                            listState,
                                            focused,
                                            index == 0,
                                            index == dialogItems.lastIndex,
                                            focusRequesters[0],
                                            focusRequesters[dialogItems.lastIndex],
                                        ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DialogPopup(
    params: DialogParams,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    listModifier: Modifier = Modifier,
) = DialogPopup(
    showDialog = true,
    title = params.title,
    dialogItems = params.items,
    onDismissRequest = onDismissRequest,
    dismissOnClick = dismissOnClick,
    properties = properties,
    elevation = elevation,
    listModifier = listModifier,
)

/**
 * A dialog that can be scrolled, typically for longer text content
 */
@Composable
fun ScrollableDialog(
    onDismissRequest: () -> Unit,
    width: Dp = 600.dp,
    maxHeight: Dp = 380.dp,
    itemSpacing: Dp = 8.dp,
    content: LazyListScope.() -> Unit,
) {
    val scrollAmount = 100f
    val columnState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val shape =
        if (glass) {
            GlassTokens.panelShape
        } else if (expressive) {
            ExpressiveTokens.panelShape
        } else {
            androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
        }

    fun scroll(reverse: Boolean = false) {
        scope.launch(ExceptionHandler()) {
            columnState.scrollBy(if (reverse) -scrollAmount else scrollAmount)
        }
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (glass) Color.White else LocalContentColor.current,
        ) {
            LazyColumn(
                state = columnState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                content = content,
                modifier =
                    Modifier
                        .backdropOverlayGuard()
                        .selectKeyPressGuard()
                        .then(if (isPhoneLayout()) Modifier.fillMaxWidth(0.94f) else Modifier.width(width))
                        .heightIn(max = maxHeight)
                        .focusable()
                        .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.92f) else Modifier)
                        .glassDialogSurface(shape = shape, classicElevation = 3.dp)
                        .onKeyEvent {
                            if (it.type == KeyEventType.KeyUp) {
                                return@onKeyEvent false
                            }
                            if (it.key == Key.DirectionDown) {
                                scroll(false)
                                return@onKeyEvent true
                            }
                            if (it.key == Key.DirectionUp) {
                                scroll(true)
                                return@onKeyEvent true
                            }
                            return@onKeyEvent false
                        },
            )
        }
    }
}

/**
 * Shows a basic dialog
 */
@Composable
fun BasicDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val shape =
        if (glass) {
            GlassTokens.panelShape
        } else if (expressive) {
            ExpressiveTokens.panelShape
        } else {
            androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
        }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        Box(
            modifier =
                Modifier
                    .backdropOverlayGuard()
                    .selectKeyPressGuard()
                    .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.92f) else Modifier)
                    .glassDialogSurface(shape = shape, classicElevation = elevation),
        ) {
            // A dialog is its own window with no page surface to inherit an ink from, so the
            // theme's dark `onSurface` would paint every unstyled label dark-on-dark over the
            // smoked pane. Providing the ink here fixes a whole class of dialogs at once
            // instead of asking each one to remember to pass white.
            CompositionLocalProvider(
                LocalContentColor provides if (glass) Color.White else LocalContentColor.current,
            ) {
                content()
            }
        }
    }
}

/**
 * Shows a confirmation dialog
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    bodyColor: Color = LocalContentColor.current,
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) = BasicDialog(
    onDismissRequest = onCancel,
    properties = properties,
    elevation = elevation,
    content = {
        ConfirmDialogContent(title, body, onCancel, onConfirm, Modifier, bodyColor, cancelStringRes, confirmStringRes)
    },
)

/**
 * Content for a confirmation dialog
 */
@Composable
fun ConfirmDialogContent(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    bodyColor: Color = LocalContentColor.current,
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier,
    ) {
        item {
            val glass = LocalLiquidGlass.current
            Text(
                text = title,
                color = LocalContentColor.current,
                style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillParentMaxWidth(),
            )
        }
        body?.let {
            item {
                Text(
                    text = body,
                    color = bodyColor,
                )
            }
        }

        item {
            val glass = LocalLiquidGlass.current
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    stringRes = cancelStringRes,
                    onClick = onCancel,
                    glassFilled = glass,
                )
                TextButton(
                    stringRes = confirmStringRes,
                    onClick = onConfirm,
                    glassFilled = glass,
                )
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    itemTitle: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    elevation: Dp = 3.dp,
) {
    BasicDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        elevation = elevation,
    ) {
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.wrapContentWidth(),
        ) {
            item {
                Text(
                    text = stringResource(R.string.delete_item),
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalContentColor.current,
                )
            }
            item {
                Text(
                    text = itemTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = LocalContentColor.current,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .padding(bottom = 8.dp),
                )
            }

            item {
                val glass = LocalLiquidGlass.current
                Row(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier,
                ) {
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.width(72.dp),
                        glassFilled = glass,
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        glassFilled = glass,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = Color.Red.copy(alpha = .8f),
                                modifier = Modifier,
                            )
                            Text(
                                text = stringResource(R.string.confirm),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun chooseVersionParams(
    resources: Resources,
    sources: List<MediaSourceInfo>,
    chosenSourceId: UUID?,
    onClick: (Int) -> Unit,
): DialogParams =
    DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(R.string.version)),
        items =
            sources.filter { it.id.isNotNullOrBlank() }.mapIndexed { index, source ->
                val uuid = source.id?.toUUIDOrNull()
                val videoStream =
                    source.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
                val title = source.name ?: source.path ?: source.id ?: ""
                DialogItem(
                    headlineContent = {
                        Text(text = title)
                    },
                    leadingContent = {
                        SelectedLeadingContent(uuid != null && uuid == chosenSourceId)
                    },
                    supportingContent = {
                        val text =
                            remember {
                                buildList {
                                    videoStream?.displayTitle?.let(::add)
                                    source.bitrate?.let(::formatBitrate)?.let(::add)
                                }.joinToString(", ")
                            }
                        Text(text)
                    },
                    trailingContent = {
                        val runtime =
                            remember {
                                source.runTimeTicks
                                    ?.ticks
                                    ?.roundMinutes
                                    .toString()
                            }
                        Text(runtime)
                    },
                    onClick = { onClick.invoke(index) },
                )
            },
    )

@StringRes
fun resourceFor(type: MediaStreamType): Int =
    when (type) {
        MediaStreamType.AUDIO -> R.string.audio
        MediaStreamType.VIDEO -> R.string.video
        MediaStreamType.SUBTITLE -> R.string.subtitles
        MediaStreamType.EMBEDDED_IMAGE -> 0
        MediaStreamType.DATA -> 0
        MediaStreamType.LYRIC -> 0
    }

fun chooseStream(
    resources: Resources,
    streams: List<MediaStream>,
    streamChoice: StreamChoiceResult?,
    type: MediaStreamType,
    preferredSubtitleLanguage: String?,
    onClick: (Int) -> Unit,
): DialogParams {
    val filteredStreams = streams.filter { it.type == type }
    val currentIndex = streamChoice?.stream?.index
    return DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(resourceFor(type))),
        items =
            buildList {
                if (type == MediaStreamType.SUBTITLE) {
                    add(
                        DialogItem(
                            selected = currentIndex == null,
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == null)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.none))
                            },
                            supportingContent = {
                            },
                            trailingContent =
                                if (currentIndex == null && streamChoice != null) {
                                    {
                                        Text(
                                            text = streamChoice.reason.description.getString(),
                                        )
                                    }
                                } else {
                                    null
                                },
                            onClick = { onClick.invoke(TrackIndex.DISABLED) },
                        ),
                    )
                    add(
                        DialogItem(
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == TrackIndex.ONLY_FORCED)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.only_forced_subtitles))
                            },
                            supportingContent = {
                            },
                            onClick = { onClick.invoke(TrackIndex.ONLY_FORCED) },
                        ),
                    )
                    if (filteredStreams.isNotEmpty()) {
                        add(DialogItemDivider)
                    }
                }
                addAll(
                    filteredStreams
                        .let {
                            if (type == MediaStreamType.SUBTITLE && preferredSubtitleLanguage.isNotNullOrBlank()) {
                                it.sortedByDescending { it.language != null && it.language == preferredSubtitleLanguage }
                            } else {
                                it
                            }
                        }.mapIndexed { index, stream ->
                            val simpleStream = SimpleMediaStream.from(resources, stream, true)
                            DialogItem(
                                selected = currentIndex == stream.index,
                                leadingContent = {
                                    SelectedLeadingContent(currentIndex == stream.index)
                                },
                                headlineContent = {
                                    Text(
                                        text =
                                            simpleStream.streamTitle
                                                ?: simpleStream.displayTitle,
                                    )
                                },
                                supportingContent = {
                                    if (simpleStream.streamTitle != null) Text(text = simpleStream.displayTitle)
                                },
                                trailingContent =
                                    if (currentIndex == stream.index) {
                                        {
                                            Text(
                                                text = streamChoice.reason.description.getString(),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                onClick = { onClick.invoke(stream.index) },
                            )
                        },
                )
            },
    )
}
