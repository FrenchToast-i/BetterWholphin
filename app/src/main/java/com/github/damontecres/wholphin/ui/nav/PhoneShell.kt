package com.github.damontecres.wholphin.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.LocalPhoneTabReselect
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.ExpressiveAmbientBackground
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.PhoneTokens
import com.github.damontecres.wholphin.ui.theme.PhoneType
import com.github.damontecres.wholphin.ui.theme.glassCapsule
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.util.LocalClock
import org.jellyfin.sdk.model.api.CollectionType

internal fun phoneBottomBarHeight(landscape: Boolean): Dp =
    if (landscape) PhoneTokens.bottomBarHeightLandscape else PhoneTokens.bottomBarHeight

/**
 * The phone shell: a compact single-row top app bar, the page between two bars, and a Material 3
 * bottom navigation bar.
 *
 * This replaces every look's TV chrome on a phone: Glass mode's two-row top capsule bar, Classic's
 * 64dp icon rail and Expressive's 72dp Spine. The looks keep their palette, backdrop and
 * animations inside the pages; only the navigation frame is shared.
 *
 * The five bottom destinations are Home, Live TV, Libraries, Search and Settings. Libraries opens
 * the library sheet, which carries every pinned and unpinned library, Favorites, Kids, Discover
 * and Sports — the things the TV bar and drawer carry.
 */
@Composable
fun PhoneShell(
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
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarTotal = statusTop + PhoneTokens.topBarHeight
    val bottomBarHeight = phoneBottomBarHeight(landscape)
    val bottomBarTotal = bottomBarHeight + navBottom
    var librariesOpen by rememberSaveable { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current
    // Bumped when the active bottom tab is tapped again, so the visible page scrolls to its top.
    var reselectTick by remember { mutableIntStateOf(0) }

    val allItems = remember(serviceState.items, serviceState.moreItems) {
        serviceState.items + serviceState.moreItems
    }
    val liveTvIndex =
        remember(allItems) {
            allItems.indexOfFirst { it is ServerNavDrawerItem && it.type == CollectionType.LIVETV }
        }
    val liveTvItem = allItems.getOrNull(liveTvIndex)
    val liveTvServerItem = liveTvItem as? ServerNavDrawerItem
    val settingsDestination =
        destination is Destination.Settings ||
            destination is Destination.SubtitleSettings ||
            destination is Destination.UserAppPreferences
    val onHome = destination is Destination.Home
    val onSearch = destination is Destination.Search
    val onLiveTv =
        liveTvServerItem != null &&
            (
                destination == liveTvServerItem.destination ||
                    (destination is Destination.Recordings && liveTvServerItem.itemId == destination.itemId)
            )
    val detailDestination =
        (destination is Destination.MediaItem && destination.collectionType == null) ||
            destination is Destination.SeriesOverview
    val onLibraries =
        !onHome && !onSearch && !onLiveTv && !settingsDestination && !detailDestination
    // A detail page opened from Search or Home belongs to that tab, not to Libraries. Walk the
    // back stack for the page that opened it (the shell is rebuilt per destination entry, so a
    // local "last tab" would reset to Home on every push).
    fun tabOf(d: Destination): Int? =
        when (d) {
            is Destination.Home, Destination.HomeSettings, is Destination.MoreHomeRow -> 0
            is Destination.Recordings -> 1
            is Destination.MediaItem ->
                when {
                    d.collectionType == CollectionType.LIVETV -> 1
                    d.collectionType != null -> 2
                    else -> null
                }
            is Destination.Search -> 3
            is Destination.Settings,
            is Destination.SubtitleSettings,
            Destination.UserAppPreferences,
            Destination.UpdateApp,
            Destination.Debug,
            Destination.BugReports,
            Destination.License,
            -> 4
            Destination.Favorites,
            Destination.Kids,
            is Destination.PbsShowPage,
            Destination.Sports,
            Destination.Mcu,
            Destination.Discover,
            Destination.StarRadio,
            is Destination.FilteredCollection,
            is Destination.ItemGrid<*>,
            -> 2
            else -> null
        }
    val selectedTab =
        tabOf(destination)
            ?: viewModel.navigationManager.backStack.asReversed().firstNotNullOfOrNull { tabOf(it) }
            ?: 0
    val liveTvGuide =
        destination is Destination.MediaItem && destination.collectionType == CollectionType.LIVETV
    val kidsPage = destination is Destination.Kids || destination is Destination.PbsShowPage
    val fullBleed = onHome || kidsPage || liveTvGuide
    val backVisible = !onHome

    fun goHome() {
        if (onHome) {
            // Already home: scroll back to the top instead of rebuilding the page.
            reselectTick++
        } else {
            viewModel.navigationManager.goToHome()
        }
        librariesOpen = false
    }

    fun openSearch() {
        if (onSearch) {
            reselectTick++
            librariesOpen = false
            return
        }
        viewModel.setIndex(SEARCH_INDEX)
        viewModel.navigationManager.navigateToFromDrawer(Destination.Search())
        librariesOpen = false
    }

    fun openSettings() {
        if (settingsDestination) {
            reselectTick++
            librariesOpen = false
            return
        }
        viewModel.navigationManager.navigateToFromDrawer(
            Destination.Settings(
                com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption.BASIC,
            ),
        )
        librariesOpen = false
    }

    fun openLiveTv() {
        val item = liveTvItem ?: return
        if (onLiveTv) {
            reselectTick++
            librariesOpen = false
            return
        }
        viewModel.onClickDrawerItem(liveTvIndex, item)
        librariesOpen = false
    }

    BackHandler(enabled = librariesOpen) {
        librariesOpen = false
    }

    CompositionLocalProvider(LocalPhoneTabReselect provides reselectTick) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(if (liveTvGuide) Color.Black else Color.Unspecified),
    ) {
        if (expressive && !glass) {
            ExpressiveAmbientBackground(Modifier.matchParentSize(), animated = !onHome)
        }
        // The page sits below the top app bar and above the bottom bar. The padding is computed
        // once here from the real bar heights so a page never adds its own status-bar inset or
        // TV contentTop a second time.
        DestinationContent(
            destination = destination,
            preferences = preferences,
            onClearBackdrop = onClearBackdrop,
            modifier =
                Modifier
                    .fillMaxSize()
                    // Pad by the measured bar heights, then clip the page to that viewport so
                    // nothing can draw into either glass bar while scrolling. The bars still
                    // sample and blur the app backdrop behind them.
                    .padding(
                        start = if (fullBleed) 0.dp else PhoneTokens.side,
                        end = if (fullBleed) 0.dp else PhoneTokens.side,
                        top = topBarTotal,
                        bottom = bottomBarTotal,
                    ).clipToBounds(),
        )

        AnimatedVisibility(
            visible = librariesOpen,
            enter =
                if (reduceMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(200)) +
                        slideInVertically(
                            animationSpec =
                                spring<IntOffset>(
                                    dampingRatio = 0.86f,
                                    stiffness = 420f,
                                    visibilityThreshold = IntOffset(1, 1),
                                ),
                        ) { fullHeight -> fullHeight / 5 }
                },
            exit =
                if (reduceMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(140)) + slideOutVertically(tween(180)) { fullHeight -> fullHeight / 6 }
                },
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(
                        start = PhoneTokens.side,
                        end = PhoneTokens.side,
                        top = topBarTotal,
                        bottom = bottomBarTotal,
                    ),
        ) {
            LibrariesSheet(
                user = user,
                userImageUrl = userImageUrl,
                items = allItems,
                selectedIndex = selectedIndex,
                onSelect = { index, item ->
                    librariesOpen = false
                    viewModel.onClickDrawerItem(index, item)
                },
                onProfileClick = {
                    librariesOpen = false
                    viewModel.navigateToSetup(SetupDestination.UserList(server))
                },
                onDismiss = { librariesOpen = false },
                modifier = Modifier,
            )
        }

        PhoneTopBar(
            title =
                if (librariesOpen) {
                    stringResource(R.string.spine_libraries)
                } else {
                    phoneDestinationTitle(destination, serviceState)
                },
            showBack = backVisible,
            onBack = {
                librariesOpen = false
                viewModel.navigationManager.goBack()
            },
            showClock = preferences.appPreferences.interfacePreferences.showClock,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        PhoneBottomBar(
            onHome = selectedTab == 0,
            onLiveTv = selectedTab == 1,
            liveTvAvailable = liveTvItem != null,
            onLibraries = selectedTab == 2,
            librariesOpen = librariesOpen,
            onSearch = selectedTab == 3,
            onSettings = selectedTab == 4,
            barHeight = bottomBarHeight,
            onClickHome = ::goHome,
            onClickLiveTv = ::openLiveTv,
            onClickLibraries = { librariesOpen = !librariesOpen },
            onClickSearch = ::openSearch,
            onClickSettings = ::openSettings,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    }
}

@Composable
private fun PhoneTopBar(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    showClock: Boolean,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val scheme = MaterialTheme.colorScheme
    val time = LocalClock.current.timeString.value
    val ink = scheme.onSurface
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (glass) Modifier else Modifier.background(scheme.surface))
                .statusBarsPadding()
                .height(PhoneTokens.topBarHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .then(
                        if (glass) {
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PhoneTokens.side, vertical = 4.dp)
                                .glassCapsule(shape = GlassTokens.barShape)
                        } else {
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PhoneTokens.side)
                        },
                    ).padding(horizontal = if (glass) 8.dp else 0.dp),
        ) {
            AnimatedVisibility(
                visible = showBack,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(100)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(44.dp)
                            .phoneTouchClick(onClick = onBack),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.phone_back),
                        tint = ink,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            if (!showBack) {
                Spacer(Modifier.size(4.dp))
            }
            Crossfade(
                targetState = title,
                animationSpec = tween(180),
                label = "phoneTopTitle",
                modifier = Modifier.weight(1f).padding(start = if (showBack) 4.dp else 8.dp),
            ) { currentTitle ->
                Text(
                    text = currentTitle,
                    style = PhoneType.topTitle,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (showClock) {
                Text(
                    text = time,
                    style = PhoneType.meta,
                    color = ink.copy(alpha = 0.82f),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PhoneBottomBar(
    onHome: Boolean,
    onLiveTv: Boolean,
    liveTvAvailable: Boolean,
    onLibraries: Boolean,
    librariesOpen: Boolean,
    onSearch: Boolean,
    onSettings: Boolean,
    barHeight: Dp,
    onClickHome: () -> Unit,
    onClickLiveTv: () -> Unit,
    onClickLibraries: () -> Unit,
    onClickSearch: () -> Unit,
    onClickSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val scheme = MaterialTheme.colorScheme
    val container = if (glass) Color.Transparent else scheme.surface
    val selectedIcon = if (glass) Color.White else scheme.onSecondaryContainer
    val selectedText = if (glass) Color.White else scheme.onSurface
    val indicator =
        if (glass) Color.White.copy(alpha = 0.24f) else scheme.secondaryContainer
    val unselectedIcon = if (glass) Color.White.copy(alpha = 0.72f) else scheme.onSurfaceVariant
    val unselectedText = if (glass) Color.White.copy(alpha = 0.76f) else scheme.onSurfaceVariant
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (glass) Modifier else Modifier.background(container))
                .navigationBarsPadding()
                .height(barHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                if (glass) {
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = PhoneTokens.side, vertical = 4.dp)
                        .glassCapsule(shape = GlassTokens.barShape)
                } else {
                    Modifier.fillMaxSize()
                },
        ) {
            val homeLabel = stringResource(R.string.home)
            val liveLabel = stringResource(R.string.live_tv)
            val librariesLabel = stringResource(R.string.spine_libraries)
            val searchLabel = stringResource(R.string.search)
            val settingsLabel = stringResource(R.string.settings)
            PhoneTabItem(
                label = homeLabel,
                icon = Icons.Default.Home,
                selected = onHome,
                onClick = onClickHome,
                indicatorColor = indicator,
                selectedIconColor = selectedIcon,
                selectedTextColor = selectedText,
                unselectedIconColor = unselectedIcon,
                unselectedTextColor = unselectedText,
            )
            PhoneTabItem(
                label = liveLabel,
                icon = Icons.Default.PlayArrow,
                selected = onLiveTv,
                enabled = liveTvAvailable,
                onClick = onClickLiveTv,
                indicatorColor = indicator,
                selectedIconColor = selectedIcon,
                selectedTextColor = selectedText,
                unselectedIconColor = unselectedIcon,
                unselectedTextColor = unselectedText,
            )
            PhoneTabItem(
                label = librariesLabel,
                icon = Icons.Default.List,
                selected = onLibraries || librariesOpen,
                onClick = onClickLibraries,
                indicatorColor = indicator,
                selectedIconColor = selectedIcon,
                selectedTextColor = selectedText,
                unselectedIconColor = unselectedIcon,
                unselectedTextColor = unselectedText,
            )
            PhoneTabItem(
                label = searchLabel,
                icon = Icons.Default.Search,
                selected = onSearch,
                onClick = onClickSearch,
                indicatorColor = indicator,
                selectedIconColor = selectedIcon,
                selectedTextColor = selectedText,
                unselectedIconColor = unselectedIcon,
                unselectedTextColor = unselectedText,
            )
            PhoneTabItem(
                label = settingsLabel,
                icon = Icons.Default.Settings,
                selected = onSettings,
                onClick = onClickSettings,
                indicatorColor = indicator,
                selectedIconColor = selectedIcon,
                selectedTextColor = selectedText,
                unselectedIconColor = unselectedIcon,
                unselectedTextColor = unselectedText,
            )
        }
    }
}

@Composable
private fun RowScope.PhoneTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    indicatorColor: Color,
    selectedIconColor: Color,
    selectedTextColor: Color,
    unselectedIconColor: Color,
    unselectedTextColor: Color,
    enabled: Boolean = true,
) {
    val alpha = if (enabled) 1f else 0.38f
    val reduced = LocalReduceMotion.current
    val colorSpec = if (reduced) snap<Color>() else tween(180)
    val iconColor by
        animateColorAsState(
            targetValue = (if (selected) selectedIconColor else unselectedIconColor).copy(alpha = alpha),
            animationSpec = colorSpec,
            label = "barIconColor",
        )
    val textColor by
        animateColorAsState(
            targetValue = (if (selected) selectedTextColor else unselectedTextColor).copy(alpha = alpha),
            animationSpec = colorSpec,
            label = "barTextColor",
        )
    val selectedProgress by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec =
                if (reduced) {
                    snap()
                } else {
                    spring(dampingRatio = 0.8f, stiffness = 500f, visibilityThreshold = 0.001f)
                },
            label = "barSelection",
        )
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .phoneTouchClick(enabled = enabled, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(width = 56.dp, height = 30.dp)
                        .graphicsLayer {
                            val p = selectedProgress.coerceIn(0f, 1f)
                            this.alpha = p
                            val s = 0.72f + 0.28f * p
                            scaleX = s
                            scaleY = s
                        }
                        .background(
                            indicatorColor,
                            RoundedCornerShape(50),
                        ),
            ) {
                M3Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp),
                )
            }
            M3Text(
                text = label,
                style = if (selected) PhoneType.barLabelSelected else PhoneType.barLabel,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The library sheet behind the Libraries tab. Every pinned and unpinned destination is listed,
 * with the profile row at the top so switching user is still one tap away.
 */
@Composable
private fun LibrariesSheet(
    user: JellyfinUser,
    userImageUrl: String?,
    items: List<NavDrawerItem>,
    selectedIndex: Int,
    onSelect: (Int, NavDrawerItem) -> Unit,
    onProfileClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val ink = if (glass) Color.White else scheme.onSurface
    val shape = RoundedCornerShape(PhoneTokens.sheetCorner)
    Box(modifier = modifier.fillMaxSize()) {
        // Scrim behind the sheet; a tap outside closes it.
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .phoneTouchClick(onClick = onDismiss),
        )
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .then(
                        if (glass) {
                            // Over a bright cartoon backdrop the 40% tint left white row labels
                            // hard to read. A 58% tint and full copy smoke keep the sheet legible.
                            Modifier.glassSurface(
                                shape = shape,
                                tint = Color.Black.copy(alpha = 0.58f),
                                scrim = 1f,
                            )
                        } else {
                            Modifier.background(scheme.surface, shape)
                        },
                    )
                    // Swallow taps on the sheet itself so only a tap on the visible scrim
                    // around it reaches the dismiss handler behind.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(horizontal = PhoneTokens.side, vertical = PhoneTokens.gap),
        ) {
            Text(
                text = stringResource(R.string.spine_libraries),
                style = PhoneType.sheetTitle,
                color = ink,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            // Profile row.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhoneTokens.gap),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(PhoneTokens.rowHeight)
                        .phoneTouchClick(onClick = onProfileClick)
                        .padding(horizontal = 4.dp),
            ) {
                UserIconCardImage(
                    id = user.id,
                    name = user.name,
                    imageUrl = userImageUrl,
                    alpha = 1f,
                    modifier = Modifier.size(36.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = user.name ?: user.id.toString(),
                        style = PhoneType.listTitle,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.switch_user),
                        style = PhoneType.caption,
                        color = ink.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val selected = selectedIndex == index
                    val rowBg =
                        if (selected) {
                            if (glass) Color.White.copy(alpha = 0.18f) else scheme.primaryContainer
                        } else {
                            Color.Transparent
                        }
                    val rowInk = if (selected && !glass) scheme.onPrimaryContainer else ink
                    // The Live TV drawable is blank at this tint, so give the phone sheet the same
                    // Font Awesome set the other rows use.
                    val (iconRes, useFont) =
                        if (item is ServerNavDrawerItem && item.type == CollectionType.LIVETV) {
                            R.string.fa_tv to true
                        } else {
                            rememberNavDrawerItemIcon(item)
                        }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PhoneTokens.gap),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(PhoneTokens.rowHeight)
                                .background(rowBg, RoundedCornerShape(14.dp))
                                .phoneTouchClick(onClick = { onSelect(index, item) })
                                .padding(horizontal = 8.dp),
                    ) {
                        if (useFont) {
                            Text(
                                text = stringResource(iconRes),
                                fontFamily = FontAwesome,
                                fontSize = 17.sp,
                                color = rowInk,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = rowInk,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            text = item.name(context),
                            style = PhoneType.listTitle,
                            color = rowInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun phoneDestinationTitle(
    destination: Destination,
    serviceState: NavDrawerItemState,
): String {
    val matchName =
        remember(destination, serviceState.items, serviceState.moreItems) {
            val id =
                when (destination) {
                    is Destination.MediaItem -> destination.itemId
                    is Destination.Recordings -> destination.itemId
                    else -> null
                }
            if (id == null) {
                null
            } else {
                (serviceState.items + serviceState.moreItems)
                    .filterIsInstance<ServerNavDrawerItem>()
                    .firstOrNull { it.itemId == id }
                    ?.name
            }
        }
    return when (destination) {
        is Destination.Home -> stringResource(R.string.home)
        is Destination.Search -> stringResource(R.string.search)
        is Destination.Settings,
        is Destination.SubtitleSettings,
        Destination.UserAppPreferences,
        -> stringResource(R.string.settings)
        is Destination.Sports -> stringResource(R.string.sports)
        is Destination.Discover -> stringResource(R.string.discover)
        Destination.Favorites -> stringResource(R.string.favorites)
        Destination.Kids,
        is Destination.PbsShowPage,
        -> stringResource(R.string.kids)
        is Destination.MediaItem -> {
            when {
                matchName != null -> matchName
                destination.collectionType == CollectionType.LIVETV -> stringResource(R.string.live_tv)
                else -> stringResource(R.string.phone_details)
            }
        }
        is Destination.Recordings -> matchName ?: stringResource(R.string.phone_details)
        is Destination.SeriesOverview -> stringResource(R.string.phone_details)
        is Destination.DiscoveredItem ->
            destination.item.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.discover)
        is Destination.ItemGrid<*> -> destination.title.getString()
        is Destination.MoreHomeRow -> destination.title.getString()
        else -> stringResource(R.string.app_name)
    }
}
