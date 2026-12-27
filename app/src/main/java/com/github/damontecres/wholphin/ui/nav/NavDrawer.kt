package com.github.damontecres.wholphin.ui.nav

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.DrawerState
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawerItemDefaults
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.TimeDisplay
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.spacedByWithFooter
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlassBackdrop
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.toServerString
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.kashif_e.backdrop.backdrops.layerBackdrop
import com.kashif_e.backdrop.backdrops.rememberCombinedBackdrop
import com.kashif_e.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.model.api.CollectionType
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class NavDrawerViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val navDrawerService: NavDrawerService,
        val navigationManager: NavigationManager,
        val setupNavigationManager: SetupNavigationManager,
        val backdropService: BackdropService,
        private val musicService: MusicService,
    ) : ViewModel() {
        val serviceState = navDrawerService.state

        /** Bumped by every navigation, so the lit destination follows the stack. */
        val stackVersion = navigationManager.stackVersion

        private val _state = MutableStateFlow(NavDrawerState())
        val state: StateFlow<NavDrawerState> = _state

        fun onClickDrawerItem(
            index: Int,
            item: NavDrawerItem,
        ) {
            when (item) {
                NavDrawerItem.Favorites -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(
                        Destination.Favorites,
                    )
                }

                NavDrawerItem.Kids -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(Destination.Kids)
                }

                NavDrawerItem.More -> {
                    setShowMore(!state.value.moreExpanded)
                }

                NavDrawerItem.Discover -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(
                        Destination.Discover,
                    )
                }

                NavDrawerItem.Sports -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(Destination.Sports)
                }

                is ServerNavDrawerItem -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(item.destination)
                }
            }
        }

        fun setIndex(index: Int) {
            _state.update { it.copy(selectedIndex = index) }
        }

        fun setShowMore(value: Boolean) {
            _state.update { it.copy(moreExpanded = value) }
        }

        fun getUserImage(user: JellyfinUser): String = api.imageApi.getUserImageUrl(user.id)

        /**
         * Determine which nav drawer item should be highlighted as currently selected
         */
        fun updateSelectedIndex() {
            viewModelScope.launchDefault {
                val asDestinations =
                    buildList {
                        addAll(serviceState.value.items)
                        addAll(serviceState.value.moreItems)
                    }.map {
                        when (it) {
                            is ServerNavDrawerItem -> it.destination
                                        is NavDrawerItem.Favorites -> Destination.Favorites
                            is NavDrawerItem.Kids -> Destination.Kids
                            is Destination.PbsShowPage -> Destination.Kids
                            is NavDrawerItem.Discover -> Destination.Discover
                            is NavDrawerItem.Sports -> Destination.Sports
                            else -> null
                        }
                    }

                val backstack = navigationManager.backStack.toList().reversed()
                for (i in 0..<backstack.size) {
                    val key = backstack[i]
                    val index =
                        if (key is Destination.Home) {
                            HOME_INDEX
                        } else if (key is Destination.Search) {
                            SEARCH_INDEX
                        } else if (key is Destination.NowPlaying) {
                            NOW_PLAYING_INDEX
                        } else {
                            val idx = asDestinations.indexOf(key)
                            if (idx >= 0) {
                                idx
                            } else {
                                null
                            }
                        }
                    Timber.v("Found $index => $key")
                    if (index != null) {
                        _state.update { it.copy(selectedIndex = index) }
                        break
                    }
                }
            }
        }

        fun navigateToSetup(userList: SetupDestination) {
            viewModelScope.launchDefault {
                musicService.stop()
                setupNavigationManager.navigateTo(userList)
            }
        }
    }

data class NavDrawerState(
    val selectedIndex: Int = -1,
    val moreExpanded: Boolean = false,
)

/**
 * An item that can be shown in the nav drawer
 *
 * Some are built-in such as Favorites. Others are created dynamically for libraries.
 */
sealed interface NavDrawerItem {
    val id: String

    fun name(context: Context): String

    object Favorites : NavDrawerItem {
        override val id: String
            get() = "a_favorites"

        override fun name(context: Context): String = context.getString(R.string.favorites)
    }

    /**
     * The children's shelf. It is a built-in rather than a library because it gathers kid-rated
     * titles from every library the viewer has. When a library is literally named Kids, that
     * library's own entry opens this page instead and this built-in is left out, so the bar never
     * shows the same label twice.
     */
    object Kids : NavDrawerItem {
        override val id: String
            get() = "a_kids"

        override fun name(context: Context): String = context.getString(R.string.kids)
    }

    object More : NavDrawerItem {
        override val id: String
            get() = "a_more"

        override fun name(context: Context): String = context.getString(R.string.more)
    }

    object Discover : NavDrawerItem {
        override val id: String
            get() = "a_discover"

        override fun name(context: Context): String = context.getString(R.string.discover)
    }

    /**
     * The separate Sports page.
     *
     * It is only added when the viewer actually has a Live TV library, and is inserted directly
     * after it, so the two halves of the tuner sit together in the bar.
     */
    object Sports : NavDrawerItem {
        override val id: String
            get() = "a_sports"

        override fun name(context: Context): String = context.getString(R.string.sports)
    }
}

/**
 * A server provided nav drawer item, typically a library
 */
data class ServerNavDrawerItem(
    val itemId: UUID,
    val name: String,
    val destination: Destination,
    val type: CollectionType,
) : NavDrawerItem {
    override val id: String = getId(itemId)

    override fun name(context: Context): String = name

    companion object {
        fun getId(itemId: UUID) = "s_" + itemId.toServerString()
    }
}

internal const val HOME_INDEX = -1
internal const val SEARCH_INDEX = -2
internal const val NOW_PLAYING_INDEX = -3

/** No bar destination is current, e.g. while a full-screen page such as Settings is open. */
internal const val NO_INDEX = -4

/**
 * Display the left side navigation drawer with [DestinationContent] on the right
 */
@Composable
fun NavDrawer(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    drawerState: DrawerState,
    navDrawerListState: LazyListState,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NavDrawerViewModel =
        hiltViewModel(
            LocalView.current.findViewTreeViewModelStoreOwner()!!,
            key = "${server.id}_${user.id}", // Keyed to the server & user to ensure its reset when switching either
        ),
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current

    // The requesters the classic drawer shares between its phases, kept apart on purpose: one
    // requester on both the item of the current page and its Back handler made the item's geometry
    // ambiguous, and arrows then skipped the destination you were already on.
    val focusRequester = remember { FocusRequester() }
    val currentItemFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    val profileFocusRequester = remember { FocusRequester() }
    // The page's own content. Moving focus here is how the drawer is left: the sheet closes
    // whenever focus leaves it, so this is both "go back into the page" and the Back press.
    val contentFocusRequester = remember { FocusRequester() }
    // Only consume the press if the other end actually took focus. A control the viewer has
    // turned off (Settings hidden, profile hidden) has no requester attached, and swallowing the
    // key then would leave the D-pad dead at that edge.
    val wrapTo:
        (DrawerStop) -> Boolean =
        { stop ->
            when (stop) {
                DrawerStop.Settings -> settingsFocusRequester.tryRequestFocus("drawer wrap to settings")
                DrawerStop.Profile -> profileFocusRequester.tryRequestFocus("drawer wrap to profile")
            }
        }
    fun Modifier.wrapsDrawer(at: DrawerStop): Modifier =
        onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                val direction = event.focusDirection()
                val target = direction?.let { drawerWrapTarget(at, it) }
                target != null && wrapTo(target)
            }
        }
    // Leaving the drawer: land on the page's own content, which clicks the sheet shut everywhere
    // (it closes whenever focus leaves it). A page with nothing focusable still gets the drawer
    // closed, so Back is never a press that does nothing at all.
    fun leaveDrawer() {
        contentFocusRequester.tryRequestFocus("drawer leave")
        drawerState.setValue(DrawerValue.Closed)
    }
    val liquidGlass = LocalLiquidGlass.current
    val phone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()

    // If the user presses back while on the home page, open the nav drawer, another back press will quit the app.
    // In glass mode the rail is always visible, so back on the home page exits like any root screen.
    // On a phone Home is a root tab: Back leaves the app instead of opening a rail that is not there.
    val expressiveShell = LocalMaterialExpressive.current
    BackHandler(
        enabled =
            !phone &&
                !liquidGlass &&
                !expressiveShell &&
                drawerState.currentValue == DrawerValue.Closed &&
                destination is Destination.Home,
    ) {
        drawerState.setValue(DrawerValue.Open)
        focusRequester.requestFocus()
    }
    val serviceState by viewModel.serviceState.collectAsState()
    val state by viewModel.state.collectAsState()
    // Re-derive the lit destination whenever the stack changes: a cold start that restores a
    // page, and Back, both change the current place without going through a drawer click.
    // The library list is a key too: the highlight is matched *against* those destinations, and
    // on a cold start they arrive after the first composition, so deriving once against an empty
    // list left Home lit on whatever page was restored.
    val stackVersion by viewModel.stackVersion.collectAsState()
    LaunchedEffect(stackVersion, serviceState.items, serviceState.moreItems) {
        viewModel.updateSelectedIndex()
    }
    val moreExpanded = state.moreExpanded
    // A negative index is a built-in page, >=0 is a library
    val selectedIndex = state.selectedIndex
    val userImageUrl = remember(user) { viewModel.getUserImage(user) }

    BackHandler(
        enabled = !phone && !liquidGlass && !expressiveShell && moreExpanded && drawerState.currentValue == DrawerValue.Open,
    ) {
        viewModel.setShowMore(false)
    }
    // Back out of the drawer itself. Without this the press fell through to the page (popping it
    // from under the open drawer) or, on Home, left the app entirely. On Home the drawer is the
    // root menu, so a second Back there leaves the app instead of closing and reopening the
    // drawer forever.
    BackHandler(
        enabled = !phone && !liquidGlass && !expressiveShell && drawerState.currentValue == DrawerValue.Open && !moreExpanded,
    ) {
        if (destination is Destination.Home) {
            viewModel.navigationManager.goBack()
        } else {
            leaveDrawer()
        }
    }

    // Phones get one navigation shell for every look: a Material 3 bottom bar and a compact top
    // app bar. The TV top bar, classic rail and Expressive Spine never compose on a phone.
    if (phone) {
        PhoneShell(
            destination = destination,
            preferences = preferences,
            user = user,
            server = server,
            userImageUrl = userImageUrl,
            serviceState = serviceState,
            selectedIndex = selectedIndex,
            onClearBackdrop = onClearBackdrop,
            viewModel = viewModel,
            modifier = modifier,
        )
        return
    }

    if (expressiveShell && !liquidGlass) {
        ExpressiveShell(
            destination = destination,
            preferences = preferences,
            user = user,
            server = server,
            userImageUrl = userImageUrl,
            serviceState = serviceState,
            selectedIndex = selectedIndex,
            onClearBackdrop = onClearBackdrop,
            viewModel = viewModel,
            modifier = modifier,
        )
        return
    }

    if (liquidGlass) {
        GlassTopBarScaffold(
            destination = destination,
            preferences = preferences,
            user = user,
            server = server,
            userImageUrl = userImageUrl,
            serviceState = serviceState,
            selectedIndex = selectedIndex,
            moreExpanded = moreExpanded,
            onClearBackdrop = onClearBackdrop,
            viewModel = viewModel,
            modifier = modifier,
        )
        return
    }

    val closedDrawerWidth = CollapsedDrawerItemWidth
    val openDrawerWidth = ExpandedDrawerItemWidth
    val offset by animateIntOffsetAsState(
        targetValue =
            IntOffset(
                x =
                    with(density) {
                        if (drawerState.isOpen) (openDrawerWidth - closedDrawerWidth).roundToPx() else 0
                    },
                y = 0,
            ),
        animationSpec =
            if (LocalMaterialExpressive.current) {
                expressiveSpatialSpec()
            } else {
                spring(
                    stiffness = DrawerAnimationStiffness,
                    visibilityThreshold = IntOffset.VisibilityThreshold,
                )
            },
    )

    ModalNavigationDrawer(
        modifier = modifier,
        drawerState = drawerState,
        drawerContent = { drawerValue ->
            val isOpen = drawerValue.isOpen
            val spacedBy = 4.dp
            val searchFocusRequester = remember { FocusRequester() }

            ProvideTextStyle(MaterialTheme.typography.labelMedium) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacedBy),
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    // Even though some must be clicked, focusing on it should clear other focused items
                    val interactionSource = remember { MutableInteractionSource() }
                    ProfileIcon(
                        user = user,
                        imageUrl = userImageUrl,
                        serverName = server.name ?: server.url,
                        drawerOpen = isOpen,
                        interactionSource = interactionSource,
                        onClick = {
                            viewModel.navigateToSetup(
                                SetupDestination.UserList(server),
                            )
                        },
                        // The profile is the bottom of the drawer's column: Up from it goes back
                        // to the last item instead of being swallowed at the edge.
                        modifier =
                            Modifier
                                .focusRequester(profileFocusRequester)
                                .wrapsDrawer(DrawerStop.Profile),
                    )
                    val expressiveDrawer = LocalMaterialExpressive.current
                    AnimatedVisibility(
                        visible = serviceState.nowPlayingEnabled,
                        enter =
                            if (expressiveDrawer) {
                                expandVertically(
                                    animationSpec = expressiveSpatialSpec(),
                                    expandFrom = Alignment.Top,
                                )
                            } else {
                                expandVertically(expandFrom = Alignment.Top)
                            },
                        exit =
                            if (expressiveDrawer) {
                                shrinkVertically(
                                    animationSpec = expressiveSpatialSpec(),
                                    shrinkTowards = Alignment.Top,
                                )
                            } else {
                                shrinkVertically(shrinkTowards = Alignment.Top)
                            },
                    ) {
                        val interactionSource = remember { MutableInteractionSource() }
                        IconNavItem(
                            text = stringResource(R.string.now_playing),
                            subtext = serviceState.nowPlayingTitle,
                            icon = Icons.Default.PlayArrow,
                            selected = selectedIndex == NOW_PLAYING_INDEX,
                            drawerOpen = isOpen,
                            interactionSource = interactionSource,
                            onClick = {
                                viewModel.setIndex(NOW_PLAYING_INDEX)
                                viewModel.navigationManager.navigateTo(Destination.NowPlaying)
                            },
                            modifier =
                                Modifier
                                    .ifElse(
                                        selectedIndex == NOW_PLAYING_INDEX,
                                        Modifier.focusRequester(currentItemFocusRequester),
                                    ),
                        )
                    }
                    LazyColumn(
                        state = navDrawerListState,
                        contentPadding = PaddingValues(0.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedByWithFooter(spacedBy),
                        modifier =
                            Modifier
                                .focusGroup()
                                .focusRequester(focusRequester)
                                .focusProperties {
                                    onEnter = {
                                        // Down from the page opens the drawer at the top of its
                                        // list (Search). This is the direction the viewer moves
                                        // in: Down used to land on the profile capsule pinned at
                                        // the bottom, while Up started inside the list.
                                        if (requestedFocusDirection == FocusDirection.Down) {
                                            searchFocusRequester.tryRequestFocus("drawer top")
                                        } else {
                                            // Up from the page starts on the destination it is on.
                                            // If that page has no row of its own, nothing is
                                            // requested and the nearest item answers instead.
                                            currentItemFocusRequester.tryRequestFocus("drawer current")
                                        }
                                    }
                                }.fillMaxHeight(),
                    ) {
                        item {
                            val interactionSource = remember { MutableInteractionSource() }
                            IconNavItem(
                                text = stringResource(R.string.search),
                                icon = Icons.Default.Search,
                                selected = selectedIndex == SEARCH_INDEX,
                                drawerOpen = isOpen,
                                interactionSource = interactionSource,
                                onClick = {
                                    viewModel.setIndex(SEARCH_INDEX)
                                    viewModel.navigationManager.navigateToFromDrawer(Destination.Search())
                                },
                                modifier =
                                    Modifier
                                        .ifElse(
                                            selectedIndex == SEARCH_INDEX,
                                            Modifier.focusRequester(currentItemFocusRequester),
                                        ).ifElse(
                                            selectedIndex != SEARCH_INDEX,
                                            Modifier.focusRequester(searchFocusRequester),
                                        ),
                            )
                        }
                        item {
                            val interactionSource = remember { MutableInteractionSource() }
                            IconNavItem(
                                text = stringResource(R.string.home),
                                icon = Icons.Default.Home,
                                selected = selectedIndex == HOME_INDEX,
                                drawerOpen = isOpen,
                                interactionSource = interactionSource,
                                onClick = {
                                    viewModel.setIndex(HOME_INDEX)
                                    if (destination is Destination.Home) {
                                        viewModel.navigationManager.reloadHome()
                                        onClearBackdrop.invoke()
                                    } else {
                                        viewModel.navigationManager.goToHome()
                                    }
                                },
                                modifier =
                                    Modifier
                                        .ifElse(
                                            selectedIndex == HOME_INDEX,
                                            Modifier.focusRequester(currentItemFocusRequester),
                                        ),
                            )
                        }
                        itemsIndexed(serviceState.items) { index, it ->
                            val interactionSource = remember { MutableInteractionSource() }
                            NavItem(
                                library = it,
                                selected = selectedIndex == index,
                                moreExpanded = moreExpanded,
                                drawerOpen = isOpen,
                                interactionSource = interactionSource,
                                onClick = {
                                    viewModel.onClickDrawerItem(index, it)
                                },
                                modifier =
                                    Modifier
                                        .ifElse(
                                            selectedIndex == index,
                                            Modifier.focusRequester(currentItemFocusRequester),
                                        ),
                            )
                        }
                        if (serviceState.moreItems.isNotEmpty()) {
                            item {
                                val index = serviceState.items.size
                                val interactionSource = remember { MutableInteractionSource() }
                                NavItem(
                                    library = NavDrawerItem.More,
                                    selected = false,
                                    moreExpanded = moreExpanded,
                                    drawerOpen = isOpen,
                                    interactionSource = interactionSource,
                                    onClick = {
                                        viewModel.onClickDrawerItem(index, NavDrawerItem.More)
                                    },
                                    modifier =
                                        Modifier
                                            .ifElse(
                                                selectedIndex == index,
                                                Modifier.focusRequester(currentItemFocusRequester),
                                            ),
                                )
                            }
                        }
                        if (moreExpanded) {
                            itemsIndexed(serviceState.moreItems) { index, it ->
                                val adjustedIndex =
                                    remember(serviceState) { (index + serviceState.items.size) }
                                val interactionSource = remember { MutableInteractionSource() }
                                NavItem(
                                    library = it,
                                    selected = selectedIndex == adjustedIndex,
                                    moreExpanded = moreExpanded,
                                    drawerOpen = isOpen,
                                    onClick = {
                                        viewModel.onClickDrawerItem(
                                            adjustedIndex,
                                            it,
                                        )
                                    },
                                    containerColor =
                                        if (isOpen) {
                                            MaterialTheme.colorScheme.surface.copy(alpha = .5f)
                                        } else {
                                            Color.Unspecified
                                        },
                                    interactionSource = interactionSource,
                                    modifier =
                                        Modifier
                                            .ifElse(
                                                selectedIndex == adjustedIndex,
                                                Modifier.focusRequester(currentItemFocusRequester),
                                            ),
                                )
                            }
                        }
                        item {
                            val interactionSource = remember { MutableInteractionSource() }
                            IconNavItem(
                                text = stringResource(R.string.settings),
                                icon = Icons.Default.Settings,
                                selected = false,
                                drawerOpen = isOpen,
                                interactionSource = interactionSource,
                                onClick = {
                                    viewModel.navigationManager.navigateTo(
                                        Destination.Settings(
                                            PreferenceScreenOption.BASIC,
                                        ),
                                    )
                                },
                                // The last item: Down past it reaches the profile capsule,
                                // wrapped around the bottom of the drawer.
                                modifier =
                                    Modifier
                                        .focusRequester(settingsFocusRequester)
                                        .wrapsDrawer(DrawerStop.Settings),
                            )
                        }
                    }
                }
            }
        },
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            // Drawer content
            DestinationContent(
                destination = destination,
                preferences = preferences,
                onClearBackdrop = onClearBackdrop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .focusRequester(contentFocusRequester)
                        .offset {
                            offset
                        }.padding(start = closedDrawerWidth + 8.dp, end = 16.dp),
            )
            if (preferences.appPreferences.interfacePreferences.showClock) {
                TimeDisplay()
            }
        }
    }
}

@Composable
fun NavigationDrawerScope.ProfileIcon(
    user: JellyfinUser,
    imageUrl: String?,
    serverName: String,
    drawerOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val focused by interactionSource.collectIsFocusedAsState()
    NavigationDrawerItem(
        modifier = modifier.phoneTouchClick(onClick = onClick),
        selected = false,
        onClick = onClick,
        leadingContent = {
            UserIconCardImage(
                id = user.id,
                name = user.name,
                imageUrl = imageUrl,
                alpha = if (drawerOpen) 1f else .5f,
                modifier = Modifier.size(DrawerIconSize),
            )
        },
        supportingContent = {
            Text(
                text = serverName,
                maxLines = 1,
            )
        },
        interactionSource = interactionSource,
    ) {
        Text(
            modifier = Modifier.enableMarquee(focused),
            text = user.name ?: user.id.toString(),
            maxLines = 1,
        )
    }
}

@Composable
fun NavigationDrawerScope.IconNavItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    selected: Boolean,
    drawerOpen: Boolean,
    modifier: Modifier = Modifier,
    subtext: String? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val focused by interactionSource.collectIsFocusedAsState()
    val expressive = LocalMaterialExpressive.current
    NavigationDrawerItem(
        modifier = modifier.phoneTouchClick(onClick = onClick),
        selected = false,
        onClick = onClick,
        leadingContent = {
            val color = if (expressive) LocalContentColor.current else navItemColor(selected, focused, drawerOpen)
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(DrawerIconSize),
            )
        },
        supportingContent =
            subtext?.let {
                {
                    Text(
                        text = it,
                        maxLines = 1,
                    )
                }
            },
        interactionSource = interactionSource,
    ) {
        Text(
            modifier = Modifier.enableMarquee(focused),
            text = text,
            maxLines = 1,
        )
    }
}

@Composable
fun NavigationDrawerScope.NavItem(
    library: NavDrawerItem,
    onClick: () -> Unit,
    selected: Boolean,
    moreExpanded: Boolean,
    drawerOpen: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    containerColor: Color = Color.Unspecified,
) {
    val context = LocalContext.current
    val (icon, useFont) = rememberNavDrawerItemIcon(library)
    val focused by interactionSource.collectIsFocusedAsState()
    val expressive = LocalMaterialExpressive.current
    val moreRotation by
        animateFloatAsState(
            targetValue = if (moreExpanded) 180f else 0f,
            animationSpec =
                if (expressive) {
                    expressiveSpatialSpec()
                } else {
                    androidx.compose.animation.core.snap()
                },
            label = "navMoreRotation",
        )
    NavigationDrawerItem(
        modifier = modifier.phoneTouchClick(onClick = onClick),
        selected = false,
        onClick = onClick,
        colors =
            NavigationDrawerItemDefaults.colors(
                containerColor = containerColor,
            ),
        leadingContent = {
            val color = if (expressive) LocalContentColor.current else navItemColor(selected, focused, drawerOpen)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (useFont) {
                    Text(
                        text = stringResource(icon),
                        textAlign = TextAlign.Center,
                        fontSize = 16.sp,
                        fontFamily = FontAwesome,
                        color = color,
                        modifier = Modifier,
                    )
                } else {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(DrawerIconSize),
                    )
                }
            }
        },
        trailingContent =
            if (library is NavDrawerItem.More) {
                {
                    Icon(
                        imageVector = if (moreExpanded) Icons.Default.ArrowDropDown else Icons.Default.KeyboardArrowLeft,
                        contentDescription = null,
                        modifier =
                            if (expressive) {
                                Modifier.graphicsLayer { rotationZ = moreRotation }
                            } else {
                                Modifier
                            },
                    )
                }
            } else {
                null
            },
        interactionSource = interactionSource,
    ) {
        Text(
            modifier = Modifier.enableMarquee(focused),
            text = library.name(context),
            maxLines = 1,
        )
    }
}

@Composable
@ReadOnlyComposable
fun navItemColor(
    selected: Boolean,
    focused: Boolean,
    drawerOpen: Boolean,
): Color {
    val theme = LocalTheme.current
    if (theme == AppThemeColors.OLED_BLACK) {
        return when {
            selected && focused -> Color.Black
            selected && !drawerOpen -> Color.White.copy(alpha = .5f)
            selected && drawerOpen -> Color.White.copy(alpha = .85f)
            focused -> Color.Black.copy(alpha = .5f)
            drawerOpen -> Color(0xFF707070)
            else -> Color(0xFF505050).copy(alpha = .66f)
        }
    } else {
        val alpha =
            when {
                drawerOpen -> .85f
                selected && !drawerOpen -> .5f
                else -> .2f
            }
        return when {
            selected && focused -> {
                when (theme) {
                    AppThemeColors.UNRECOGNIZED,
                    AppThemeColors.PURPLE,
                    AppThemeColors.BLUE,
                    AppThemeColors.GREEN,
                    AppThemeColors.ORANGE,
                    AppThemeColors.RED,
                    AppThemeColors.BROWN,
                    AppThemeColors.CHRISTMAS,
                    -> MaterialTheme.colorScheme.border

                    AppThemeColors.BOLD_BLUE,
                    AppThemeColors.OLED_BLACK,
                    -> MaterialTheme.colorScheme.primary
                }
            }

            selected -> {
                MaterialTheme.colorScheme.border
            }

            focused -> {
                LocalContentColor.current
            }

            else -> {
                MaterialTheme.colorScheme.onSurface
            }
        }.copy(alpha = alpha)
    }
}

val DrawerState.isOpen: Boolean get() = this.currentValue.isOpen

val DrawerValue.isOpen: Boolean get() = this == DrawerValue.Open

/**
 * The Liquid Glass shell: floating glass capsules across the top, page content beneath them.
 */
@Composable
private fun GlassTopBarScaffold(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    userImageUrl: String?,
    serviceState: NavDrawerItemState,
    selectedIndex: Int,
    moreExpanded: Boolean,
    onClearBackdrop: () -> Unit,
    viewModel: NavDrawerViewModel,
    modifier: Modifier = Modifier,
) {
    // Every non-destination control on the bar can be switched off, the same way a library can be
    // unpinned from the drawer.
    val topBar = preferences.appPreferences.interfacePreferences.topBarPreferences
    // Live TV is a listing page: it gets the bar, not a band of empty artwork above the schedule.
    // The bar keeps every control but shrinks to 38dp, and the page starts immediately under it.
    val liveTvGuide =
        destination is Destination.MediaItem && destination.collectionType == CollectionType.LIVETV
    // Kids paints its own sky all the way to the top edge, so the page starts under the bar
    // rather than inside the padded content box every other page uses.
    val kidsPage = destination is Destination.Kids || destination is Destination.PbsShowPage
    val fullBleed = liveTvGuide || kidsPage || destination is Destination.Home
    val phone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    val phoneStatusTop =
        if (phone) {
            androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        } else {
            0.dp
        }
    val phoneLandscape =
        phone &&
            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >
            androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val phoneNavBottom =
        if (phone) {
            androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        } else {
            0.dp
        }
    val glass = LocalLiquidGlass.current
    // Glass hangs the Christmas light string in the top 20dp, so the mini bar starts below it
    // instead of under the bulbs (which hid part of its label). Classic keeps its tight top.
    val miniBarTop = if (glass) 20.dp else 8.dp
    val compactTop = miniBarTop + 38.dp + 6.dp + 2.dp
    // Where a repeated press on the current page's pill sends focus. Entry into a page is left to
    // the page itself (Home resumes its last row, a library its grid), so this is only the
    // explicit "put me back in this page" request.
    val contentFocusRequester = remember(destination) { FocusRequester() }
    // Home's hero sends Up to the bar through this requester, so Up always reaches the bar.
    val topBarFocusRequester = remember { FocusRequester() }
    // ArchiveTune's nav bar records the whole screen content under it into a layer and floats the
    // bar above as a sibling, so the capsules blur and bend the cards, text and art scrolling
    // behind them rather than only the flat colour wash. The page is recorded here; the bar stays
    // outside the recorded node, so no glass surface samples itself. The art layer is combined
    // underneath so transparent parts of the page still show the artwork.
    val artBackdrop = LocalLiquidGlassBackdrop.current
    val pageBackdrop = rememberLayerBackdrop()
    val barBackdrop =
        if (artBackdrop != null) {
            rememberCombinedBackdrop(artBackdrop, pageBackdrop)
        } else {
            pageBackdrop
        }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(if (liveTvGuide) Color.Black else Color.Unspecified),
    ) {
        val settingsDestination =
            destination is Destination.Settings ||
                destination is Destination.SubtitleSettings ||
                destination is Destination.UserAppPreferences
        CompositionLocalProvider(LocalGlassTopBarFocus provides topBarFocusRequester) {
            DestinationContent(
                destination = destination,
                preferences = preferences,
                onClearBackdrop = onClearBackdrop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(pageBackdrop)
                        .focusRequester(contentFocusRequester)
                        .padding(
                            start = if (fullBleed) 0.dp else if (phone) 12.dp else GlassTokens.screenInset,
                            end = if (fullBleed) 0.dp else if (phone) 12.dp else GlassTokens.screenInset,
                            // Home and Kids own their top inset so their content can scroll under
                            // the floating bar. Live TV leaves only the compact bar's height;
                            // every other page keeps the padded shell. The phone bar is more
                            // than one row in portrait (icons, then destinations) and a single
                            // 50dp row in landscape. Phone pages also stop above the gesture bar.
                            top =
                                when {
                                    liveTvGuide -> compactTop
                                    destination is Destination.Home -> 0.dp
                                    kidsPage -> 0.dp
                                    phone -> phoneStatusTop + if (phoneLandscape) 64.dp else 108.dp
                                    else -> GlassTokens.contentTop
                                },
                            bottom = if (phone && !destination.isPlayerSurface) phoneNavBottom else 0.dp,
                        ),
            )
        }
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides barBackdrop) {
            GlassTopBar(
                items = serviceState.items,
                moreItems = serviceState.moreItems,
                // Settings and its subpages are full-screen pages reached from the gear rather
                // than from a library pill, so the destination capsule goes quiet and the gear
                // carries the selection.
                selectedIndex = if (settingsDestination) NO_INDEX else selectedIndex,
                settingsSelected = settingsDestination,
                moreExpanded = moreExpanded,
                nowPlayingEnabled = serviceState.nowPlayingEnabled,
                nowPlayingTitle = serviceState.nowPlayingTitle,
                user = user,
                userImageUrl = userImageUrl,
                // The clock never yields to the library pills: on a full bar it shrinks to a watch
                // face disc instead (see GlassTopBar), because a television without a clock is a
                // worse trade than a smaller readout.
                showClock = preferences.appPreferences.interfacePreferences.showClock && !phone,
                showHome = !topBar.hideHome,
                showNowPlaying = !topBar.hideNowPlaying,
                showSettings = !topBar.hideSettings,
                showProfile = !topBar.hideProfile,
                showSearch =
                    !topBar.hideSearch &&
                        destination !is Destination.Search &&
                        !settingsDestination,
                onProfileClick = {
                    viewModel.navigateToSetup(SetupDestination.UserList(server))
                },
                onNowPlayingClick = {
                    viewModel.setIndex(NOW_PLAYING_INDEX)
                    viewModel.navigationManager.navigateTo(Destination.NowPlaying)
                },
                onHomeClick = {
                    viewModel.setIndex(HOME_INDEX)
                    if (destination is Destination.Home) {
                        viewModel.navigationManager.reloadHome()
                        onClearBackdrop.invoke()
                    } else {
                        viewModel.navigationManager.goToHome()
                    }
                },
                onSelect = viewModel::onClickDrawerItem,
                onMoreClick = {
                    viewModel.onClickDrawerItem(serviceState.items.size, NavDrawerItem.More)
                },
                onSettingsClick = {
                    viewModel.navigationManager.navigateTo(
                        Destination.Settings(PreferenceScreenOption.BASIC),
                    )
                },
                onSearchClick = {
                    viewModel.setIndex(SEARCH_INDEX)
                    viewModel.navigationManager.navigateToFromDrawer(Destination.Search())
                },
                // A page with nothing to name focus on (Settings, the empty states) leaves focus where
                // it is; the alternative was reloading the page under the viewer's feet.
                onCurrentClick = { contentFocusRequester.tryRequestFocus("current page") },
                // Down from any bar stop enters the page: the geometric search below the capsules
                // came back empty, which left the page unreachable from the bar.
                onDownFromBar = { contentFocusRequester.tryRequestFocus("bar down") },
                miniBar = liveTvGuide || phone,
                phone = phone,
                barFocusRequester = topBarFocusRequester,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .then(if (phone) Modifier.statusBarsPadding() else Modifier)
                        .padding(
                            horizontal = if (phone) 12.dp else GlassTokens.screenInset,
                            vertical = if (phone) 4.dp else if (liveTvGuide) miniBarTop else GlassTokens.barTopInset,
                        ),
            )
        }
    }
}

/**
 * Maps a [NavDrawerItem] to its icon resource, and whether that icon comes from the bundled
 * Font Awesome font rather than a drawable.
 */
@Composable
internal fun rememberNavDrawerItemIcon(library: NavDrawerItem): Pair<Int, Boolean> {
    val useFont = library !is ServerNavDrawerItem || library.type != CollectionType.LIVETV
    val icon =
        remember(library) {
            when (library) {
                NavDrawerItem.Favorites -> {
                    R.string.fa_heart
                }

                NavDrawerItem.Kids -> {
                    R.string.fa_child
                }

                NavDrawerItem.More -> {
                    R.string.fa_ellipsis
                }

                NavDrawerItem.Discover -> {
                    R.string.fa_magnifying_glass_plus
                }

                NavDrawerItem.Sports -> {
                    R.string.fa_football
                }

                is ServerNavDrawerItem -> {
                    when (library.type) {
                        CollectionType.MOVIES -> R.string.fa_film
                        CollectionType.TVSHOWS -> R.string.fa_tv
                        CollectionType.HOMEVIDEOS -> R.string.fa_video
                        CollectionType.LIVETV -> R.drawable.gf_dvr
                        CollectionType.MUSIC -> R.string.fa_music
                        CollectionType.BOXSETS -> R.string.fa_open_folder
                        CollectionType.PLAYLISTS -> R.string.fa_list_ul
                        else -> R.string.fa_film
                    }
                }
            }
        }
    return icon to useFont
}
