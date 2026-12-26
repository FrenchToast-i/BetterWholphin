package com.github.damontecres.wholphin.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.data.ChooseVersionParams
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.theme.PreviewInteractionSource
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Standard row of [ExpandablePlayButton] including Play (or Resume & Restart), Mark played, & More
 */
@Composable
fun ExpandablePlayButtons(
    title: String,
    resumePosition: Duration,
    watched: Boolean,
    favorite: Boolean,
    canDelete: Boolean,
    trailers: List<Trailer>?,
    playOnClick: (position: Duration) -> Unit,
    watchOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    onConfirmDelete: () -> Unit,
    chooseVersionParams: ChooseVersionParams?,
    buttonOnFocusChanged: (FocusState) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the watch party hub for this title; null on pages that cannot host one. */
    watchTogetherOnClick: (() -> Unit)? = null,
    /** Phone only: item to cast to a TV session, null hides the action. */
    playOnTvItemId: String? = null,
    playOnTvPositionMs: Long = 0L,
) {
    val resources = LocalResources.current
    val firstFocus = remember { FocusRequester() }
    val restartInteractionSource = remember { MutableInteractionSource() }
    val restartButtonFocused by restartInteractionSource.collectIsFocusedAsState()
    LaunchedEffect(resumePosition) {
        // Reset focus if the restart button was focuses and it is going to disappear
        if (restartButtonFocused && resumePosition == Duration.ZERO) {
            firstFocus.tryRequestFocus()
        }
    }

    var chooseVersion by remember { mutableStateOf<DialogParams?>(null) }

    if (isPhoneLayout()) {
        var showPhoneTrailerDialog by remember { mutableStateOf(false) }
        var showPhoneDeleteDialog by remember { mutableStateOf(false) }
        val onWatchTogether = watchTogetherOnClick
        val phonePrimaryTitle = stringResource(if (resumePosition > Duration.ZERO) R.string.resume else R.string.play)
        val overflowActions =
            buildList {
                if (onWatchTogether != null) {
                    add(
                        PhoneActionItem(
                            label = stringResource(R.string.watch_together),
                            onClick = { onWatchTogether() },
                        ) {
                            Text(
                                text = stringResource(R.string.fa_users),
                                fontFamily = FontAwesome,
                                fontSize = 18.sp,
                            )
                        },
                    )
                }
                if (chooseVersionParams != null && chooseVersionParams.mediaSources.size > 1) {
                    add(
                        PhoneActionItem(
                            label = stringResource(R.string.version),
                            onClick = {
                                chooseVersion =
                                    chooseVersionParams(
                                        resources,
                                        chooseVersionParams.mediaSources.orEmpty(),
                                        chooseVersionParams.chosenStreams
                                            ?.source
                                            ?.id
                                            ?.toUUIDOrNull(),
                                    ) { idx ->
                                        val source = chooseVersionParams.mediaSources[idx]
                                        chooseVersionParams.onChooseVersion.invoke(source)
                                    }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.fa_file_video),
                                fontFamily = FontAwesome,
                                fontSize = 18.sp,
                            )
                        },
                    )
                }
                if (trailers != null) {
                    add(
                        PhoneActionItem(
                            label = stringResource(R.string.trailers_title),
                            onClick = {
                                if (trailers.size == 1) {
                                    trailerOnClick.invoke(trailers.first())
                                } else {
                                    showPhoneTrailerDialog = true
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.fa_film),
                                fontFamily = FontAwesome,
                                fontSize = 18.sp,
                            )
                        },
                    )
                }
                if (canDelete) {
                    add(
                        PhoneActionItem(
                            label = stringResource(R.string.delete),
                            destructive = true,
                            onClick = { showPhoneDeleteDialog = true },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = Color.Red.copy(alpha = 0.9f),
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
            }
        val rowActions =
            buildList {
                if (resumePosition > Duration.ZERO) {
                    add(
                        PhoneActionItem(
                            label = stringResource(R.string.restart),
                            onClick = { playOnClick.invoke(Duration.ZERO) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
                add(
                    PhoneActionItem(
                        label = stringResource(if (watched) R.string.mark_unwatched else R.string.mark_watched),
                        onClick = watchOnClick,
                    ) {
                        Text(
                            text = stringResource(if (watched) R.string.fa_eye else R.string.fa_eye_slash),
                            fontFamily = FontAwesome,
                            fontSize = 18.sp,
                        )
                    },
                )
                add(
                    PhoneActionItem(
                        label = stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                        onClick = favoriteOnClick,
                    ) {
                        Text(
                            text = stringResource(R.string.fa_heart),
                            fontFamily = FontAwesome,
                            fontSize = 18.sp,
                            color = if (favorite) Color.Red else androidx.compose.ui.graphics.Color.White,
                        )
                    },
                )
            }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                modifier
                    .focusGroup()
                    .focusRestorer(firstFocus),
        ) {
            PhoneDetailActionBar(
                primaryLabel = phonePrimaryTitle,
                onPrimaryClick = { playOnClick.invoke(resumePosition) },
                primaryModifier =
                    Modifier
                        .onFocusChanged(buttonOnFocusChanged)
                        .focusRequester(firstFocus),
                rowActions = rowActions,
                overflowActions = overflowActions,
                onMoreOptions = moreOnClick,
                playOnTvItemId = playOnTvItemId,
                playOnTvPositionMs = playOnTvPositionMs,
                onFocusChanged = buttonOnFocusChanged,
            )
        }
        if (showPhoneTrailerDialog) {
            TrailerDialog(
                onDismissRequest = { showPhoneTrailerDialog = false },
                trailers = trailers.orEmpty(),
                onClick = trailerOnClick,
            )
        }
        if (showPhoneDeleteDialog) {
            ConfirmDeleteDialog(
                itemTitle = title,
                onCancel = { showPhoneDeleteDialog = false },
                onConfirm = {
                    onConfirmDelete.invoke()
                    showPhoneDeleteDialog = false
                },
            )
        }
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(8.dp),
            modifier =
                modifier
                    .focusGroup()
                    .focusRestorer(firstFocus),
        ) {
            item("play") {
                ExpandablePlayButton(
                    title = if (resumePosition > Duration.ZERO) R.string.resume else R.string.play,
                    resume = resumePosition,
                    icon = Icons.Default.PlayArrow,
                    onClick = playOnClick,
                    prominent = true,
                    modifier =
                        Modifier
                            .onFocusChanged(buttonOnFocusChanged)
                            .focusRequester(firstFocus),
                )
            }
            if (playOnTvItemId != null) {
                item("play_on_tv") {
                    com.github.damontecres.wholphin.ui.phone.PhonePlayOnTvAction(
                        itemId = playOnTvItemId,
                        positionMs = playOnTvPositionMs,
                        modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                    )
                }
            }
            if (resumePosition > Duration.ZERO) {
                item("restart") {
                    ExpandablePlayButton(
                        title = R.string.restart,
                        resume = Duration.ZERO,
                        icon = Icons.Default.Refresh,
                        onClick = playOnClick,
                        prominent = true,
                        modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                        mirrorIcon = true,
                        interactionSource = restartInteractionSource,
                    )
                }
            }
    
            val onWatchTogether = watchTogetherOnClick
            if (onWatchTogether != null) {
                item("watch_together") {
                    ExpandableFaButton(
                        title = R.string.watch_together,
                        iconStringRes = R.string.fa_users,
                        onClick = { onWatchTogether() },
                        modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                    )
                }
            }
    
            if (chooseVersionParams != null && chooseVersionParams.mediaSources.size > 1) {
                item {
                    ExpandableFaButton(
                        title = R.string.version,
                        iconStringRes = R.string.fa_file_video,
                        onClick = {
                            chooseVersion =
                                chooseVersionParams(
                                    resources,
                                    chooseVersionParams.mediaSources.orEmpty(),
                                    chooseVersionParams.chosenStreams
                                        ?.source
                                        ?.id
                                        ?.toUUIDOrNull(),
                                ) { idx ->
                                    val source = chooseVersionParams.mediaSources[idx]
                                    chooseVersionParams.onChooseVersion.invoke(source)
                                }
                        },
                        modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                    )
                }
            }
    
            // Watched button
            item("watched") {
                ExpandableFaButton(
                    title = if (watched) R.string.mark_unwatched else R.string.mark_watched,
                    iconStringRes = if (watched) R.string.fa_eye else R.string.fa_eye_slash,
                    onClick = watchOnClick,
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
            }
    
            // Favorite button
            item("favorite") {
                ExpandableFaButton(
                    title = if (favorite) R.string.remove_favorite else R.string.add_favorite,
                    iconStringRes = R.string.fa_heart,
                    onClick = favoriteOnClick,
                    iconColor = if (favorite) Color.Red else Color.Unspecified,
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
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
            if (canDelete) {
                item("delete") {
                    DeleteButton(
                        title = title,
                        onConfirmDelete = onConfirmDelete,
                        modifier =
                            Modifier
                                .onFocusChanged(buttonOnFocusChanged),
                    )
                }
            }
    
            // More button
            item("more") {
                ExpandablePlayButton(
                    title = R.string.more,
                    resume = Duration.ZERO,
                    icon = Icons.Default.MoreVert,
                    onClick = { moreOnClick.invoke() },
                    modifier = Modifier.onFocusChanged(buttonOnFocusChanged),
                )
            }
        }
    }
    chooseVersion?.let { params ->
        DialogPopup(
            showDialog = true,
            title = params.title,
            dialogItems = params.items,
            onDismissRequest = { chooseVersion = null },
            dismissOnClick = true,
        )
    }
}

@Composable
fun PhoneIconActionButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier =
            modifier
                .size(48.dp)
                .semantics { this.contentDescription = contentDescription },
        glassFilled = true,
        contentPadding = PaddingValues(0.dp),
        contentHeight = 48.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/** One secondary action on a phone detail page; it lives in the icon row or the More sheet. */
internal class PhoneActionItem(
    val label: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
    val icon: @Composable () -> Unit = {},
)

/**
 * Phone action block for a detail page: one full-width primary Play button, then one row that
 * never wraps (Play on TV, at most three icon actions, and More). Every other action lives in
 * the More sheet, so no icon is left alone on a second line.
 */
@Composable
internal fun PhoneDetailActionBar(
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    rowActions: List<PhoneActionItem>,
    overflowActions: List<PhoneActionItem> = emptyList(),
    onMoreOptions: (() -> Unit)? = null,
    playOnTvItemId: String? = null,
    playOnTvPositionMs: Long = 0L,
    primaryModifier: Modifier = Modifier,
    onFocusChanged: (FocusState) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showSheet by remember { mutableStateOf(false) }
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Button(
            onClick = onPrimaryClick,
            modifier = primaryModifier.fillMaxWidth(),
            glassProminent = glass,
            glassFilled = !glass,
            contentHeight = 48.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    maxLines = 1,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (playOnTvItemId != null) {
                com.github.damontecres.wholphin.ui.phone.PhonePlayOnTvAction(
                    itemId = playOnTvItemId,
                    positionMs = playOnTvPositionMs,
                    modifier = Modifier.onFocusChanged(onFocusChanged),
                    compact = true,
                )
            }
            rowActions.take(3).forEach { action ->
                PhoneIconActionButton(
                    contentDescription = action.label,
                    onClick = action.onClick,
                    modifier = Modifier.onFocusChanged(onFocusChanged),
                ) {
                    action.icon()
                }
            }
            if (overflowActions.isNotEmpty() || onMoreOptions != null) {
                PhoneIconActionButton(
                    contentDescription = stringResource(R.string.more),
                    onClick = { showSheet = true },
                    modifier = Modifier.onFocusChanged(onFocusChanged),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
    if (showSheet) {
        PhoneActionsSheet(
            actions = overflowActions,
            onDismissRequest = { showSheet = false },
            onMoreOptions = onMoreOptions,
        )
    }
}

/** Bottom-anchored sheet that holds the actions that do not fit the phone's one icon row. */
@Composable
internal fun PhoneActionsSheet(
    actions: List<PhoneActionItem>,
    onDismissRequest: () -> Unit,
    onMoreOptions: (() -> Unit)? = null,
) {
    val glass = LocalLiquidGlass.current
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    val all =
        buildList {
            addAll(actions)
            if (onMoreOptions != null) {
                add(
                    PhoneActionItem(
                        label = stringResource(R.string.more),
                        onClick = onMoreOptions,
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
        }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .glassDialogSurface(shape = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.panelRadius))
                        .padding(vertical = 8.dp),
            ) {
                all.forEach { action ->
                    val color = if (action.destructive) Color(0xFFFF6B6B) else ink
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .phoneTouchClick(
                                    onClick = {
                                        onDismissRequest()
                                        action.onClick()
                                    },
                                ).padding(horizontal = 20.dp),
                    ) {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides color) {
                                action.icon()
                            }
                        }
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = color,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

val MinButtonSize = 40.dp

/**
 * An icon button typically used in a row for playing media
 *
 * Only shows the icon until focused when it expands to show the title
 */
@Composable
fun ExpandablePlayButton(
    @StringRes title: Int,
    resume: Duration,
    icon: ImageVector,
    onClick: (position: Duration) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    mirrorIcon: Boolean = false,
    enabled: Boolean = true,
    prominent: Boolean = false,
) = ExpandablePlayButton(
    title = title,
    resume = resume,
    icon = {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier =
                Modifier
                    .size(28.dp)
                    .ifElse(mirrorIcon, Modifier.graphicsLayer { scaleX = -1f }),
        )
    },
    onClick = onClick,
    modifier = modifier,
    interactionSource = interactionSource,
    enabled = enabled,
    prominent = prominent,
)

@Composable
fun ExpandablePlayButton(
    @StringRes title: Int,
    resume: Duration,
    icon: Painter,
    onClick: (position: Duration) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    mirrorIcon: Boolean = false,
    enabled: Boolean = true,
    prominent: Boolean = false,
) = ExpandablePlayButton(
    title = title,
    resume = resume,
    icon = {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier =
                Modifier
                    .size(28.dp)
                    .ifElse(mirrorIcon, Modifier.graphicsLayer { scaleX = -1f }),
        )
    },
    onClick = onClick,
    modifier = modifier,
    interactionSource = interactionSource,
    enabled = enabled,
    prominent = prominent,
)

@Composable
fun ExpandablePlayButton(
    @StringRes title: Int,
    resume: Duration,
    icon: @Composable BoxScope.() -> Unit,
    onClick: (position: Duration) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
    /** The page's main action, drawn as the lit white capsule rather than a smoked disc. */
    prominent: Boolean = false,
) {
    val isFocused = interactionSource.collectIsFocusedAsState().value
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    // The label only shows while focused, so an unfocused icon button would otherwise have no
    // accessible name for TalkBack.
    val titleText = stringResource(title)
    Button(
        onClick = { onClick.invoke(resume) },
        enabled = enabled,
        modifier =
            modifier
                .semantics { contentDescription = titleText }
                .requiredSizeIn(
                    minWidth = MinButtonSize,
                    minHeight = MinButtonSize,
                    maxHeight = if (glass && prominent) 44.dp else MinButtonSize,
                ),
        contentPadding = if (glass && prominent) PaddingValues(horizontal = 18.dp) else DefaultButtonPadding,
        contentHeight = if (glass && prominent) 44.dp else MinButtonSize,
        glassProminent = glass && prominent,
        glassFilled = glass && !prominent,
        interactionSource = interactionSource,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .padding(start = if (glass && prominent) 0.dp else 2.dp)
                    .height(MinButtonSize),
        ) {
            icon.invoke(this)
        }
        // A page's main action is always labelled on glass. Unlabelled discs are fine for
        // secondary tools, but the control the viewer pressed the page to reach should say what
        // it does without waiting to be focused.
        AnimatedVisibility(
            visible = isFocused || (glass && prominent),
            enter =
                if (expressive) {
                    fadeIn(animationSpec = expressiveEffectsSpec()) +
                        expandHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeIn() + expandHorizontally()
                },
            exit =
                if (expressive) {
                    fadeOut(animationSpec = expressiveEffectsSpec()) +
                        shrinkHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeOut() + shrinkHorizontally()
                },
        ) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(title),
                style = if (glass) GlassType.button else MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

/**
 * Similar to [ExpandablePlayButton], but uses a [FontAwesome] string instead of an Icon
 */
@Composable
fun ExpandableFaButton(
    @StringRes title: Int,
    @StringRes iconStringRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    iconColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    size: Dp = MinButtonSize,
    glass: Boolean = false,
    expandLabel: Boolean = true,
    /** The page's main action, drawn as the lit capsule rather than a smoked disc. */
    prominent: Boolean = false,
) {
    val isFocused = interactionSource.collectIsFocusedAsState().value
    val liquidGlass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val titleText = stringResource(title)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .semantics { contentDescription = titleText }
                .requiredSizeIn(
                    minWidth = size,
                    minHeight = size,
                    maxHeight = if (liquidGlass && prominent) 44.dp else size,
                ),
        contentPadding = if (liquidGlass && prominent) PaddingValues(horizontal = 18.dp) else DefaultButtonPadding,
        contentHeight = if (liquidGlass && prominent) 44.dp else MinButtonSize,
        interactionSource = interactionSource,
        glass = glass,
        glassProminent = liquidGlass && prominent,
        // Outside an existing pane, a bare glyph on artwork is unreadable. The smoked disc is
        // the secondary action's material, matching the hero's Details button.
        glassFilled = liquidGlass && !glass && !prominent,
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp),
        ) {
            Text(
                text = stringResource(iconStringRes),
                style = MaterialTheme.typography.titleSmall,
                color = iconColor,
                fontSize = 16.sp,
                fontFamily = FontAwesome,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        AnimatedVisibility(
            visible = (isFocused || (liquidGlass && prominent)) && expandLabel,
            enter =
                if (expressive) {
                    fadeIn(animationSpec = expressiveEffectsSpec()) +
                        expandHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeIn() + expandHorizontally()
                },
            exit =
                if (expressive) {
                    fadeOut(animationSpec = expressiveEffectsSpec()) +
                        shrinkHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeOut() + shrinkHorizontally()
                },
        ) {
            Text(
                text = stringResource(title),
                style = if (liquidGlass) GlassType.button else MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

@Composable
fun TrailerButton(
    trailers: List<Trailer>,
    trailerOnClick: (Trailer) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }
    ExpandableFaButton(
        title =
            if (trailers.isEmpty()) {
                R.string.no_trailers
            } else if (trailers.size == 1) {
                R.string.play_trailer
            } else {
                R.string.trailers_title
            },
        iconStringRes = R.string.fa_film,
        enabled = trailers.isNotEmpty(),
        onClick = {
            if (trailers.size == 1) {
                trailerOnClick.invoke(trailers.first())
            } else {
                showDialog = true
            }
        },
        modifier = modifier,
    )
    if (showDialog) {
        TrailerDialog(
            onDismissRequest = { showDialog = false },
            trailers = trailers,
            onClick = trailerOnClick,
        )
    }
}

@Composable
fun DeleteButton(
    onConfirmDelete: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val focused by interactionSource.collectIsFocusedAsState()
    val glass = LocalLiquidGlass.current
    val iconTint by
        animateColorAsState(
            targetValue =
                if (focused) {
                    Color.Red.copy(alpha = .8f)
                } else if (glass) {
                    // On a smoked glass disc the theme's onSurface is nearly black.
                    Color.White.copy(alpha = 0.90f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(
                        alpha = 0.8f,
                    )
                },
            animationSpec =
                if (glass) {
                    tween(
                        easing = LinearEasing,
                    )
                } else if (LocalMaterialExpressive.current) {
                    expressiveEffectsSpec()
                } else {
                    tween(easing = LinearEasing)
                },
        )
    ExpandablePlayButton(
        title = R.string.delete,
        resume = Duration.ZERO,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = if (iconTint.isSpecified) iconTint else LocalContentColor.current,
                modifier =
                    Modifier
                        .padding(start = 2.dp)
                        .size(24.dp),
            )
        },
        onClick = { showDeleteDialog = true },
        interactionSource = interactionSource,
        modifier = modifier,
    )
    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            itemTitle = title,
            onCancel = { showDeleteDialog = false },
            onConfirm = {
                onConfirmDelete.invoke()
                showDeleteDialog = false
            },
        )
    }
}

@PreviewTvSpec
@Composable
private fun ExpandablePlayButtonsPreview() {
    WholphinTheme(true) {
        ExpandablePlayButtons(
            title = "Movie",
            resumePosition = 10.seconds,
            watched = false,
            favorite = false,
            playOnClick = {},
            watchOnClick = {},
            favoriteOnClick = {},
            moreOnClick = {},
            buttonOnFocusChanged = {},
            trailers = listOf(),
            trailerOnClick = {},
            canDelete = true,
            onConfirmDelete = {},
            chooseVersionParams = null,
            modifier = Modifier,
        )
    }
}

@PreviewTvSpec
@Composable
private fun ViewOptionsPreview() {
    val source = remember { PreviewInteractionSource() }
    WholphinTheme {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            ExpandablePlayButton(
                title = R.string.play,
                resume = Duration.ZERO,
                icon = Icons.Default.PlayArrow,
                onClick = {},
                interactionSource = source,
            )
            ExpandablePlayButton(
                title = R.string.play,
                resume = Duration.ZERO,
                icon = painterResource(R.drawable.baseline_pause_24),
                onClick = {},
                interactionSource = source,
            )
            ExpandableFaButton(
                title = R.string.play,
                iconStringRes = R.string.fa_eye,
                onClick = {},
                modifier = Modifier,
                interactionSource = source,
            )

            Row {
                ExpandableFaButton(
                    title = R.string.mark_unwatched,
                    iconStringRes = R.string.fa_eye,
                    onClick = {},
                    modifier = Modifier,
                )
                DeleteButton(
                    onConfirmDelete = {},
                    title = "Movie",
                )
                SortByButton(
                    sortOptions = listOf(),
                    current = SortAndDirection(ItemSortBy.DEFAULT, SortOrder.ASCENDING),
                    onSortChange = {},
                )
            }
            DeleteButton(
                onConfirmDelete = {},
                title = "Movie",
                interactionSource = source,
            )
        }
    }
}
