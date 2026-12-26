package com.github.damontecres.wholphin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.components.AppScreensaver
import com.github.damontecres.wholphin.ui.components.LoadingGlyph
import com.github.damontecres.wholphin.ui.nav.ApplicationContent
import com.github.damontecres.wholphin.ui.nav.LocalUserPreferences
import com.github.damontecres.wholphin.ui.theme.LocalBackdropClock
import com.github.damontecres.wholphin.ui.theme.LocalGlassBackdrop
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlassBackdrop
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.WholphinAmbientBackground
import com.github.damontecres.wholphin.ui.theme.backdropInputGate
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.rememberBackdropFrameClock
import com.github.damontecres.wholphin.ui.theme.rememberBackdropInteractionGate
import com.kashif_e.backdrop.backdrops.layerBackdrop
import com.kashif_e.backdrop.backdrops.rememberLayerBackdrop
import com.github.damontecres.wholphin.ui.setup.SwitchServerContent
import com.github.damontecres.wholphin.ui.setup.SwitchUserContent
import com.github.damontecres.wholphin.ui.util.InterfaceCustomization
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization

@Composable
fun MainContent(
    backStack: MutableList<SetupDestination>,
    navigationManager: NavigationManager,
    userPreferences: UserPreferences,
    backdropService: BackdropService,
    screensaverService: ScreensaverService,
    modifier: Modifier = Modifier,
    onBackFromUserList: (() -> Unit)? = null,
) {
    val preferences by rememberUpdatedState(userPreferences)
    Surface(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.background),
        shape = RectangleShape,
    ) {
//                            val backStack = rememberNavBackStack(SetupDestination.Loading)
//                            setupNavigationManager.backStack = backStack
        val interfaceCustomization =
            remember(userPreferences.appPreferences) { InterfaceCustomization(userPreferences.appPreferences) }
        val liquidGlass = userPreferences.liquidGlass
        val expressive = userPreferences.expressiveUi
        // Setup has no artwork, so the theme's ambient field fills the screen instead of black;
        // glass panes on the server and user pickers refract that. The main shell later replaces
        // this with the real library backdrop.
        val setupBackdrop = if (liquidGlass) rememberLayerBackdrop() else null
        // Once a profile is signed in, ApplicationContent paints its own backdrop over the whole
        // screen. The setup ambient stays composed behind it otherwise: a full-screen animated
        // scene running for the entire session where nobody can see it. Uncompose it while the
        // app content is on top, and pace it on the shared glass clock like the main ambient.
        val showingApp = backStack.lastOrNull() is SetupDestination.AppContent
        // The same input gate as the main shell: the ambient field behind the server and profile
        // pickers holds still while the viewer moves through the list and resumes when they stop.
        val setupInputGate = rememberBackdropInteractionGate()
        val setupReduceMotion = LocalReduceMotion.current
        val setupClock =
            rememberBackdropFrameClock(
                active = {
                    liquidGlass &&
                        !setupReduceMotion &&
                        !showingApp &&
                        !setupInputGate.recentlyActive
                },
            )
        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        val phoneLayout = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
        val phoneFontDensity =
            androidx.compose.runtime.remember(baseDensity, phoneLayout) {
                if (phoneLayout) {
                    androidx.compose.ui.unit.Density(baseDensity.density, baseDensity.fontScale * 0.82f)
                } else {
                    baseDensity
                }
            }
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides phoneFontDensity,
            LocalInterfaceCustomization provides interfaceCustomization,
            // Provided above the host so pages and the navigation bar can read preferences that
            // change while they are on screen.
            LocalUserPreferences provides preferences,
            LocalLiquidGlass provides liquidGlass,
            LocalMaterialExpressive provides expressive,
            LocalGlassBackdrop provides setupBackdrop,
            LocalLiquidGlassBackdrop provides setupBackdrop,
            // Setup pages and the setup ambient share this clock while setup is on screen; the
            // app shell below provides its own clock once a profile is signed in.
            LocalBackdropClock provides if (liquidGlass && !showingApp) setupClock else null,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        // Only gate the setup screens; the app shell attaches its own gate.
                        .then(if (!showingApp) Modifier.backdropInputGate(setupInputGate) else Modifier),
            ) {
                if (!showingApp) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (setupBackdrop != null) {
                                        Modifier.layerBackdrop(setupBackdrop)
                                    } else {
                                        Modifier
                                    },
                                ),
                    ) {
                        WholphinAmbientBackground()
                    }
                }
                NavDisplay(
                    backStack = backStack,
                    onBack = { backStack.removeLastOrNull() },
                    entryDecorators =
                        listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                    entryProvider = { key ->
                        key as SetupDestination
                        NavEntry(key) {
                            when (key) {
                                SetupDestination.Loading -> {
                                    Box(
                                        modifier = Modifier.size(200.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        LoadingGlyph(Modifier.align(Alignment.Center))
                                    }
                                }

                                SetupDestination.ServerList -> {
                                    SwitchServerContent(Modifier.fillMaxSize())
                                }

                                is SetupDestination.UserList -> {
                                    androidx.activity.compose.BackHandler(
                                        enabled =
                                            com.github.damontecres.wholphin.ui.components.isPhoneLayout() &&
                                                onBackFromUserList != null,
                                    ) {
                                        onBackFromUserList?.invoke()
                                    }
                                    SwitchUserContent(
                                        server = key.server,
                                        Modifier.fillMaxSize(),
                                    )
                                }

                                is SetupDestination.AppContent -> {
                                    LaunchedEffect(Unit) {
                                        backdropService.clearBackdrop()
                                    }
                                    val current = key.current
                                    var showContent by remember {
                                        mutableStateOf(true)
                                    }
                                    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                                        if (!userPreferences.appPreferences.signInAutomatically) {
                                            showContent = false
                                        }
                                    }

                                    if (showContent) {
                                        ApplicationContent(
                                            user = current.user,
                                            server = current.server,
                                            navigationManager = navigationManager,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.size(200.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LoadingGlyph(Modifier.align(Alignment.Center))
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
                val screenSaverState by screensaverService.state.collectAsState()
                if (screenSaverState.enabled || screenSaverState.enabledTemp) {
                    AnimatedVisibility(
                        visible = screenSaverState.show,
                        enter =
                            if (expressive) {
                                fadeIn(animationSpec = expressiveEffectsSpec())
                            } else {
                                ScreensaverService.enterAnimation
                            },
                        exit =
                            if (expressive) {
                                fadeOut(animationSpec = expressiveEffectsSpec())
                            } else {
                                ScreensaverService.exitAnimation
                            },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        AppScreensaver(userPreferences.appPreferences, Modifier.fillMaxSize())
                    }
                }
                AnimatedVisibility(
                    visible = screenSaverState.showDim || (screenSaverState.dimEnabled && screenSaverState.show),
                    enter =
                        if (expressive) {
                            fadeIn(animationSpec = expressiveEffectsSpec())
                        } else {
                            ScreensaverService.enterAnimation
                        },
                    exit =
                        if (expressive) {
                            fadeOut(animationSpec = expressiveEffectsSpec())
                        } else {
                            ScreensaverService.exitAnimation
                        },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val alpha =
                        userPreferences.appPreferences.interfacePreferences.screensaverPreference.dimPercent / 100f
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = alpha)),
                    )
                }
            }
        }
    }
}
