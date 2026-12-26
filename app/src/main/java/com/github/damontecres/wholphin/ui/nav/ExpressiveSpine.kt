package com.github.damontecres.wholphin.ui.nav

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.ExpressiveAmbientBackground
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.ExpressiveType
import com.github.damontecres.wholphin.ui.theme.LocalMotionScheme
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.wholphinFocusRim
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalClock
import org.jellyfin.sdk.model.api.CollectionType

/**
 * The Expressive shell: a quiet left Spine that unfurls on focus, a Library Switcher panel, and
 * the page content inset into the safe area. No global top bar.
 *
 * Content is always laid out at x=136, y=28 with 776x484dp at the 960x540 baseline. The Spine
 * overlays the content when expanded; nothing reflows.
 */
@Composable
fun ExpressiveShell(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    userImageUrl: String?,
    serviceState: NavDrawerItemState,
    selectedIndex: Int,
    onClearBackdrop: () -> Unit,
    viewModel: NavDrawerViewModel,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val focusManager = LocalFocusManager.current
    val contentFocusRequester = remember { FocusRequester() }
    val homeFocusRequester = remember { FocusRequester() }
    val librariesFocusRequester = remember { FocusRequester() }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var switcherOpen by remember { mutableStateOf(false) }

    val allNavItems = remember(serviceState.items, serviceState.moreItems) {
        (serviceState.items + serviceState.moreItems).filterIsInstance<ServerNavDrawerItem>()
    }
    val liveTvItem = allNavItems.firstOrNull { it.type == CollectionType.LIVETV }
    val libraries = allNavItems.filterNot { it.type == CollectionType.LIVETV }
    val discoverEnabled = (serviceState.items + serviceState.moreItems).any { it is NavDrawerItem.Discover }
    val livingRoom = preferences.livingRoom
    val phone = isPhoneLayout()

    val isHomeDestination = destination is Destination.Home
    val onHome = isHomeDestination || selectedIndex == HOME_INDEX
    val onLiveTv =
        liveTvItem?.let { item ->
            destination == item.destination || destination is Destination.Recordings
        } ?: false
    val onLibrary = libraries.any { isLibrarySelected(destination, it) }
    val onSearch = destination is Destination.Search || selectedIndex == SEARCH_INDEX
    val onSettings =
        destination is Destination.Settings ||
            destination is Destination.SubtitleSettings ||
            destination is Destination.UserAppPreferences
    val onNowPlaying = destination is Destination.NowPlaying || selectedIndex == NOW_PLAYING_INDEX

    fun focusContent() {
        expanded = false
        // The page group gets first refusal; geometric Right from the still-focused Spine
        // item is the fallback when the page's first focusable child is not composed yet.
        if (!contentFocusRequester.tryRequestFocus("expressive content")) {
            focusManager.moveFocus(FocusDirection.Right)
        }
    }

    fun openDestination(target: Destination) {
        if (destination == target) {
            focusContent()
        } else {
            viewModel.navigationManager.navigateToFromDrawer(target)
            focusContent()
        }
    }

    BackHandler(enabled = switcherOpen) {
        switcherOpen = false
        librariesFocusRequester.tryRequestFocus("expressive libraries")
    }
    BackHandler(enabled = expanded && !switcherOpen) {
        if (isHomeDestination) {
            // Back on Home opens the Spine when it is collapsed; a second Back there leaves the
            // app rather than collapsing and reopening the Spine forever.
            viewModel.navigationManager.goBack()
        } else {
            focusContent()
        }
    }
    // Back on Home with the Spine collapsed opens the Spine, per the brief. On every other page
    // Back keeps its normal navigation meaning.
    BackHandler(enabled = isHomeDestination && !expanded && !switcherOpen && !destination.fullScreen) {
        expanded = true
        homeFocusRequester.tryRequestFocus("expressive home item")
    }

    Box(modifier.fillMaxSize()) {
        ExpressiveAmbientBackground(Modifier.matchParentSize(), animated = !isHomeDestination)
        // Page content in the safe content area.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (phone) 80.dp else 136.dp,
                        top = if (phone) 8.dp else 28.dp,
                        end = if (phone) 8.dp else 48.dp,
                        bottom = if (phone) 8.dp else 28.dp,
                    )
                    .onFocusChanged { if (it.hasFocus && !switcherOpen) expanded = false }
                    .focusGroup()
                    .focusRestorer()
                    .focusRequester(contentFocusRequester),
        ) {
            DestinationContent(
                destination = destination,
                preferences = preferences,
                onClearBackdrop = onClearBackdrop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Clock pill, top-right of the content area, non-focusable.
        if (preferences.appPreferences.interfacePreferences.showClock) {
            ExpressiveClockPill(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (phone) 8.dp else 40.dp, end = if (phone) 12.dp else 64.dp),
            )
        }

        // The Spine rail. Collapsed 72dp, expanded 248dp, overlaying content.
        val railWidth by
            animateDpAsState(
                targetValue = if (expanded) 248.dp else 72.dp,
                animationSpec = if (reduced) snap() else motion.slowSpatialSpec(),
                label = "spineWidth",
            )
        val corner by
            animateDpAsState(
                targetValue = if (expanded) 28.dp else 32.dp,
                animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
                label = "spineCorner",
            )
        val railShape = RoundedCornerShape(corner)
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = if (phone) 8.dp else 48.dp,
                        top = if (phone) 8.dp else 28.dp,
                        bottom = if (phone) 8.dp else 28.dp,
                    )
                    .width(railWidth)
                    .fillMaxHeight()
                    .clip(railShape)
                    .background(scheme.surfaceColorAtElevation(1.dp))
                    .onFocusChanged { if (!it.hasFocus && !switcherOpen) expanded = false }
                    .padding(horizontal = if (expanded) 16.dp else 8.dp, vertical = 10.dp),
        ) {
            Column(Modifier.fillMaxSize()) {
                // Top: profile disc (collapsed) or avatar + name + server (expanded).
                SpineProfile(
                    user = user,
                    serverName = server.name ?: server.url,
                    imageUrl = userImageUrl,
                    expanded = expanded,
                    onClick = {
                        expanded = false
                        viewModel.navigateToSetup(SetupDestination.UserList(server))
                    },
                )
                Spacer(Modifier.height(8.dp))

                // Middle: destinations and contextual items.
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.weight(1f).focusGroup(),
                ) {
                    item(key = "home") {
                        SpineItemRow(
                            icon = Icons.Default.Home,
                            label = stringResource(R.string.home),
                            selected = onHome,
                            expanded = expanded,
                            onFocused = { expanded = true },
                            onClick = {
                                if (onHome) {
                                    viewModel.navigationManager.reloadHome()
                                    onClearBackdrop.invoke()
                                    focusContent()
                                } else {
                                    viewModel.navigationManager.goToHome()
                                    focusContent()
                                }
                            },
                            onRight = { focusContent() },
                            modifier = Modifier.focusRequester(homeFocusRequester),
                        )
                    }
                    if (liveTvItem != null) {
                        item(key = "live_tv") {
                            SpineItemRow(
                                icon = Icons.Default.List,
                                label = stringResource(R.string.live_tv),
                                selected = onLiveTv,
                                expanded = expanded,
                                onFocused = { expanded = true },
                                onClick = { openDestination(liveTvItem.destination) },
                                onRight = { focusContent() },
                            )
                        }
                    }
                    if (libraries.isNotEmpty()) {
                        item(key = "libraries") {
                            SpineItemRow(
                                icon = Icons.Default.Star,
                                label =
                                    if (onLibrary) {
                                        libraries.firstOrNull { isLibrarySelected(destination, it) }?.name
                                            ?: stringResource(R.string.spine_libraries)
                                    } else {
                                        stringResource(R.string.spine_libraries)
                                    },
                                selected = onLibrary,
                                expanded = expanded,
                                onFocused = { expanded = true },
                                onClick = {
                                    if (libraries.size == 1) {
                                        openDestination(libraries.first().destination)
                                    } else {
                                        expanded = true
                                        switcherOpen = true
                                    }
                                },
                                onRight = {
                                    if (libraries.size == 1) {
                                        openDestination(libraries.first().destination)
                                    } else {
                                        expanded = true
                                        switcherOpen = true
                                    }
                                },
                                modifier =
                                    if (libraries.size > 1) {
                                        Modifier.focusRequester(librariesFocusRequester)
                                    } else {
                                        Modifier
                                    },
                            )
                        }
                    }
                    if (serviceState.nowPlayingEnabled) {
                        item(key = "now_playing") {
                            SpineItemRow(
                                icon = Icons.Default.PlayArrow,
                                label = stringResource(R.string.now_playing),
                                subtext = serviceState.nowPlayingTitle,
                                selected = onNowPlaying,
                                expanded = expanded,
                                onFocused = { expanded = true },
                                onClick = {
                                    openDestination(Destination.NowPlaying)
                                },
                                onRight = { focusContent() },
                            )
                        }
                    }
                }

                // Bottom: Search, Settings.
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SpineItemRow(
                        icon = Icons.Default.Search,
                        label = stringResource(R.string.search),
                        selected = onSearch,
                        expanded = expanded,
                        onFocused = { expanded = true },
                        onClick = {
                            openDestination(Destination.Search())
                        },
                        onRight = { focusContent() },
                    )
                    SpineItemRow(
                        icon = Icons.Default.Settings,
                        label = stringResource(R.string.settings),
                        selected = onSettings,
                        expanded = expanded,
                        onFocused = { expanded = true },
                        onClick = {
                            if (onSettings) {
                                focusContent()
                            } else {
                                viewModel.navigationManager.navigateTo(
                                    Destination.Settings(
                                        com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption.BASIC,
                                    ),
                                )
                                focusContent()
                            }
                        },
                        onRight = { focusContent() },
                    )
                }
            }
        }

        // Library Switcher panel, 520dp wide at x=312, overlaying content beside the expanded Spine.
        if (switcherOpen) {
            LibrarySwitcherPanel(
                libraries = libraries,
                selectedDestination = destination,
                discoverEnabled = discoverEnabled && !livingRoom,
                onSelectLibrary = { item ->
                    switcherOpen = false
                    openDestination(item.destination)
                },
                onExplore = { target ->
                    switcherOpen = false
                    openDestination(target)
                },
                modifier =
                    if (phone) {
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                    } else {
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 312.dp, top = 28.dp, bottom = 28.dp)
                            .width(520.dp)
                            .fillMaxHeight()
                    },
            )
        }
    }
}

private fun isLibrarySelected(
    destination: Destination,
    item: ServerNavDrawerItem,
): Boolean =
    when (destination) {
        is Destination.MediaItem -> destination.itemId == item.itemId
        is Destination.Recordings -> destination.itemId == item.itemId
        else -> item.destination == destination
    }

@Composable
private fun ExpressiveClockPill(modifier: Modifier = Modifier) {
    val time by LocalClock.current.timeString
    Box(
        modifier =
            modifier
                .width(96.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.borderVariant.copy(alpha = 0.5f),
                    RoundedCornerShape(20.dp),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = time,
            style = ExpressiveType.clock,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun SpineProfile(
    user: JellyfinUser,
    serverName: String,
    imageUrl: String?,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = ExpressiveTokens.pillShape
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .phoneTouchClick(onClick = onClick)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.04f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).wholphinFocusRim(focused, shape = shape),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                focusedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                pressedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                pressedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp) else Arrangement.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (expanded) 8.dp else 0.dp, vertical = 4.dp),
        ) {
            UserIconCardImage(
                id = user.id,
                name = user.name,
                imageUrl = imageUrl,
                modifier = Modifier.size(if (expanded) 40.dp else 48.dp),
            )
            if (expanded) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = user.name ?: user.id.toString(),
                        style = ExpressiveType.tab,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = serverName,
                        style = ExpressiveType.cardMeta,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpineItemRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtext: String? = null,
    primary: Boolean = false,
    onRight: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = ExpressiveTokens.pillShape
    val container by
        animateColorAsState(
            targetValue =
                when {
                    primary -> scheme.primary
                    selected && focused -> scheme.primary
                    selected -> scheme.primaryContainer
                    focused -> scheme.secondaryContainer
                    else -> Color.Transparent
                },
            label = "spineFill",
        )
    val content by
        animateColorAsState(
            targetValue =
                when {
                    primary -> scheme.onPrimary
                    selected && focused -> scheme.onPrimary
                    selected -> scheme.onPrimaryContainer
                    focused -> scheme.onSecondaryContainer
                    else -> scheme.onSurfaceVariant
                },
            label = "spineContent",
        )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .phoneTouchClick(onClick = onClick)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        event.key == Key.DirectionRight &&
                        onRight != null
                    ) {
                        onRight.invoke()
                        true
                    } else {
                        false
                    }
                }.expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.04f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).wholphinFocusRim(focused, selected = selected || primary, shape = shape),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor =
                    if (primary) scheme.primary else scheme.primaryContainer,
                pressedContentColor =
                    if (primary) scheme.onPrimary else scheme.onPrimaryContainer,
            ),
    ) {
        if (expanded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Box {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = ExpressiveType.navItem,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtext != null) {
                        Text(
                            text = subtext,
                            style = ExpressiveType.cardMeta,
                            color = content.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = content,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun LibrarySwitcherPanel(
    libraries: List<ServerNavDrawerItem>,
    selectedDestination: Destination,
    discoverEnabled: Boolean,
    onSelectLibrary: (ServerNavDrawerItem) -> Unit,
    onExplore: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = ExpressiveTokens.panelShape
    val currentIndex = libraries.indexOfFirst { isLibrarySelected(selectedDestination, it) }
    val initialFocusIndex = if (currentIndex >= 0) currentIndex else 0
    val focusRequesters = remember(libraries.size) { List(libraries.size) { FocusRequester() } }
    LaunchedEffect(libraries.size) {
        withFrameNanos { }
        focusRequesters.getOrNull(initialFocusIndex)?.tryRequestFocus("switcher initial")
    }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(scheme.surfaceColorAtElevation(3.dp))
                .border(1.dp, scheme.borderVariant.copy(alpha = 0.4f), shape),
    ) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text(
                text = stringResource(R.string.spine_libraries),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(14.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.weight(1f, fill = false).focusGroup(),
            ) {
                items(libraries, key = { it.id }) { item ->
                    val index = libraries.indexOf(item)
                    LibraryCard(
                        item = item,
                        selected = isLibrarySelected(selectedDestination, item),
                        onClick = { onSelectLibrary(item) },
                        modifier =
                            if (index >= 0) {
                                Modifier.focusRequester(focusRequesters[index])
                            } else {
                                Modifier
                            },
                    )
                }
            }
            if (discoverEnabled) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(scheme.borderVariant.copy(alpha = 0.5f)),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.switcher_explore),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwitcherExplorePill(
                        label = stringResource(R.string.discover),
                        onClick = { onExplore(Destination.Discover) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(
    item: ServerNavDrawerItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = ExpressiveTokens.cardShape
    val container =
        when {
            selected && focused -> scheme.primary
            selected -> scheme.primaryContainer
            focused -> scheme.secondaryContainer
            else -> scheme.surfaceVariant.copy(alpha = 0.55f)
        }
    val content =
        when {
            selected && focused -> scheme.onPrimary
            selected -> scheme.onPrimaryContainer
            focused -> scheme.onSecondaryContainer
            else -> scheme.onSurface
        }
    val tileColors =
        when (item.type) {
            CollectionType.MOVIES -> scheme.primaryContainer to scheme.onPrimaryContainer
            CollectionType.TVSHOWS -> scheme.secondaryContainer to scheme.onSecondaryContainer
            CollectionType.MUSIC -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            else -> scheme.surfaceColorAtElevation(3.dp) to scheme.onSurfaceVariant
        }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .height(84.dp)
                .widthIn(min = 100.dp)
                .fillMaxWidth()
                .phoneTouchClick(onClick = onClick)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.04f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).wholphinFocusRim(focused, selected = selected, shape = shape),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor = scheme.primaryContainer,
                pressedContentColor = scheme.onPrimaryContainer,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tileColors.first),
            ) {
                Icon(
                    imageVector = when (item.type) {
                        CollectionType.MOVIES -> Icons.Default.PlayArrow
                        CollectionType.TVSHOWS -> Icons.Default.List
                        CollectionType.MUSIC -> Icons.Default.Star
                        else -> Icons.Default.List
                    },
                    contentDescription = null,
                    tint = tileColors.second,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = ExpressiveType.cardTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.type.name.lowercase().replace('_', ' '),
                    style = ExpressiveType.cardMeta,
                    color = content.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SwitcherExplorePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = ExpressiveTokens.pillShape
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .heightIn(min = if (isPhoneLayout()) 48.dp else 44.dp)
                .phoneTouchClick(onClick = onClick)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.06f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).wholphinFocusRim(focused, shape = shape),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.surfaceVariant.copy(alpha = 0.55f),
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.secondaryContainer,
                focusedContentColor = scheme.onSecondaryContainer,
                pressedContainerColor = scheme.primaryContainer,
                pressedContentColor = scheme.onPrimaryContainer,
            ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}
