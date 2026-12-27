package com.github.damontecres.wholphin.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.rememberDrawerState
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.AppChristmasEffects
import com.github.damontecres.wholphin.ui.theme.BackdropOverlayGate
import com.github.damontecres.wholphin.ui.theme.GlassBackdropWash
import com.github.damontecres.wholphin.ui.theme.LocalBackdropLight
import com.github.damontecres.wholphin.ui.theme.LocalBackdropLuminance
import com.github.damontecres.wholphin.ui.theme.LocalGlassBackdrop
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlassBackdrop
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.GlassTiming
import com.github.damontecres.wholphin.ui.theme.LocalBackdropClock
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.backdropInputGate
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.rememberBackdropFrameClock
import com.github.damontecres.wholphin.ui.theme.rememberBackdropInteractionGate
import com.github.damontecres.wholphin.ui.theme.shouldShowAppChristmasEffects
import com.kashif_e.backdrop.backdrops.layerBackdrop
import com.kashif_e.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * The preferences of the current user, provided above the navigation host.
 *
 * A page is composed inside a [NavEntry], and an entry is built once per destination. A
 * preference captured when the entry was created therefore stays frozen for as long as that page
 * is on screen: switching Liquid Glass on in Settings, or hiding an item from the top bar, did not
 * reach the shell until the viewer navigated somewhere else. Reading the provider instead means
 * every page, and the bar above it, sees the value that is current now.
 */
val LocalUserPreferences = staticCompositionLocalOf<UserPreferences?> { null }

// Top scrim configuration for text readability (clock, season tabs)
const val TOP_SCRIM_ALPHA = 0.55f
const val TOP_SCRIM_END_FRACTION = 0.25f // Fraction of backdrop image height

@HiltViewModel
class ApplicationContentViewModel
    @Inject
    constructor(
        val backdropService: BackdropService,
    ) : ViewModel() {
        fun clearBackdrop() {
            viewModelScope.launchIO { backdropService.clearBackdrop() }
        }
    }

/**
 * Glass keeps the last artwork when a page asks for the backdrop to be cleared.
 *
 * A pane refracts its environment, so a destination that blanks the artwork leaves every sheet
 * and capsule with nothing to sample and the material collapses into dark chrome. The classic UI
 * still clears, because there the backdrop belongs to the page rather than to the frame.
 */
private fun keepBackdropForGlass(
    liquidGlass: Boolean,
    clear: () -> Unit,
): () -> Unit = if (liquidGlass) ({}) else clear

/**
 * This is generally the root composable of the of the app
 *
 * Here the navigation backstack is used and pages are rendered in the nav drawer or full screen
 */
@Composable
fun ApplicationContent(
    server: JellyfinServer,
    user: JellyfinUser,
    navigationManager: NavigationManager,
    modifier: Modifier = Modifier,
    enableTopScrim: Boolean = true,
    viewModel: ApplicationContentViewModel = hiltViewModel(),
    phoneTvViewModel: com.github.damontecres.wholphin.services.PhoneTvViewModel = hiltViewModel(),
) {
    val preferences =
        LocalUserPreferences.current
            ?: error("ApplicationContent requires LocalUserPreferences to be provided")
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val liquidGlass = preferences.liquidGlass
    val reduceMotion = LocalReduceMotion.current
    // A single captured layer that every glass surface samples from
    val glassBackdrop = if (liquidGlass) rememberLayerBackdrop() else null
    // The moving field behind glass (ambient scene, artwork wash and backdrop crossfade) forces
    // every glass pane to re-run its blur and lens on each tick of the captured layer. The same
    // paced clock drives the app-wide Christmas dressing in every look. It stops when motion is
    // reduced, while a video player is on top (the player never samples the app backdrop), and
    // during a burst of remote input (the live wallpaper steps aside until the viewer has been
    // quiet for a moment, so its slow light never competes with the frame being waited for).
    val topDestination = navigationManager.backStack.lastOrNull()
    val interfacePreferences = preferences.appPreferences.interfacePreferences
    val showChristmasEffects =
        shouldShowAppChristmasEffects(interfacePreferences.appThemeColors, topDestination)
    // The app-wide Christmas dressing runs in every look, so Classic and Expressive also need the
    // paced clock while it (or the Now Playing seasonal scene) is on screen; Glass always runs it.
    val christmasClockActive =
        interfacePreferences.appThemeColors == AppThemeColors.CHRISTMAS &&
            (showChristmasEffects || topDestination is Destination.NowPlaying)
    val inputGate = rememberBackdropInteractionGate()
    val backdropClock =
        rememberBackdropFrameClock(
            active = {
                (liquidGlass || christmasClockActive) &&
                    !reduceMotion &&
                    !inputGate.recentlyActive &&
                    BackdropOverlayGate.openOverlays == 0 &&
                    (topDestination?.isPlayerSurface != true || topDestination is Destination.NowPlaying)
            },
        )
    // The palette drives both the wash over the artwork and how much smoke a copy pane needs:
    // a pale frame cannot hold white labels through clear glass.
    val backdrop by viewModel.backdropService.backdropFlow.collectAsStateWithLifecycle()
    Box(
        modifier = modifier.backdropInputGate(inputGate),
    ) {
        // The backdrop is left exactly as the user configured it, including the dynamic colour
        // wash derived from the focused item's artwork. Glass mode changes the material over the
        // background, not the background itself.
        val backdropStyle = preferences.appPreferences.interfacePreferences.backdropStyle
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (glassBackdrop != null) {
                            Modifier.layerBackdrop(glassBackdrop)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            CompositionLocalProvider(LocalBackdropClock provides if (liquidGlass) backdropClock else null) {
                Backdrop(
                    drawerIsOpen = !liquidGlass && drawerState.isOpen,
                    backdropStyle = backdropStyle,
                    enableTopScrim = enableTopScrim,
                    viewModel = viewModel,
                    // The artwork still follows the focused item, but glass mode bleeds it across
                    // the frame so every pane has something to refract.
                    fullBleed = liquidGlass,
                    // A shorter dissolve in glass mode: each crossfade frame re-records the
                    // sampled backdrop layer, so a long fade keeps every pane busy while the
                    // viewer moves across a shelf.
                    crossfadeDuration = if (liquidGlass) 400.milliseconds else 800.milliseconds,
                )
                if (liquidGlass && backdrop.imageUrl != null) {
                    // The stock dynamic-colour backdrop, layered on top of the artwork: the frame
                    // keeps taking its palette from whatever is focused. With no artwork the
                    // ambient scene already paints its own moving colours, so the wash would be
                    // a second full-screen animated layer over it for no visible gain.
                    GlassBackdropWash(
                        primary = backdrop.primaryColor.orEmpty(),
                        secondary = backdrop.secondaryColor.orEmpty(),
                        tertiary = backdrop.tertiaryColor.orEmpty(),
                    )
                }
            }
        }
        val navDrawerListState = rememberLazyListState()
        CompositionLocalProvider(
            LocalLiquidGlass provides liquidGlass,
            LocalGlassBackdrop provides glassBackdrop,
            LocalLiquidGlassBackdrop provides glassBackdrop,
            LocalBackdropLight provides backdrop.isPale,
            LocalBackdropLuminance provides backdrop.luminance,
            LocalBackdropClock provides backdropClock,
            com.github.damontecres.wholphin.ui.phone.LocalPhoneTv provides phoneTvViewModel,
        ) {
            // Every look gets the same page change: a short fade, a slight forward glide and a
            // 1.5% settle (the fade-and-scale container pattern from skydoves/compose-animations,
            // Apache-2.0). Expressive uses its own motion-scheme springs; Glass and Classic use
            // the shared glass springs. Reduced motion cuts instantly in every look.
            val expressiveLook = LocalMaterialExpressive.current
            val sceneSlide: FiniteAnimationSpec<IntOffset> =
                if (expressiveLook) expressiveSpatialSpec() else GlassSprings.Glide
            val sceneSettle: FiniteAnimationSpec<Float> =
                if (expressiveLook) expressiveSpatialSpec() else GlassSprings.Settle
            val sceneFadeIn: FiniteAnimationSpec<Float> =
                if (expressiveLook) {
                    expressiveEffectsSpec()
                } else {
                    tween(
                        durationMillis = GlassTiming.SceneFadeIn,
                        delayMillis = GlassTiming.SceneFadeInDelay,
                    )
                }
            val sceneFadeOut: FiniteAnimationSpec<Float> =
                if (expressiveLook) {
                    expressiveEffectsSpec()
                } else {
                    tween(durationMillis = GlassTiming.SceneFadeOut)
                }
            val phoneLayout = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
            NavDisplay(
                backStack = navigationManager.backStack,
                onBack = { navigationManager.goBack() },
                transitionSpec = {
                    when {
                        reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
                        phoneLayout && navigationManager.lastNavigationWasTabSwitch -> phoneTabTransform()
                        phoneLayout -> phoneSceneTransform(forward = true)
                        else ->
                            sceneTransform(
                                forward = true,
                                slideSpec = sceneSlide,
                                settleSpec = sceneSettle,
                                fadeInSpec = sceneFadeIn,
                                fadeOutSpec = sceneFadeOut,
                            )
                    }
                },
                popTransitionSpec = {
                    when {
                        reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
                        phoneLayout && navigationManager.lastNavigationWasTabSwitch -> phoneTabTransform()
                        phoneLayout -> phoneSceneTransform(forward = false)
                        else ->
                            sceneTransform(
                                forward = false,
                                slideSpec = sceneSlide,
                                settleSpec = sceneSettle,
                                fadeInSpec = sceneFadeIn,
                                fadeOutSpec = sceneFadeOut,
                            )
                    }
                },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider = { key ->
                    key as Destination
                    val contentKey = "${key}_${server?.id}_${user?.id}"
                    NavEntry(key, contentKey = contentKey) {
                        // Read the mode here rather than closing over the value from above: an
                        // entry that was already composed (Settings, typically) otherwise keeps
                        // the shell it was built with, and switching Liquid Glass on leaves that
                        // page without a bar until the user navigates away.
                        val glass = LocalLiquidGlass.current
                        val expressive = LocalMaterialExpressive.current
                        // Settings is full screen in the classic UI, but glass and Expressive keep
                        // their shell so navigation stays one press away from every page.
                        // Expressive also keeps the Spine on the settings subpages Settings links to.
                        val keepRail =
                            (
                                glass &&
                                    (
                                        key is Destination.Settings ||
                                            key is Destination.SubtitleSettings ||
                                            key is Destination.UserAppPreferences
                                    )
                            ) ||
                                (
                                    expressive &&
                                        (
                                            key is Destination.Settings ||
                                                key is Destination.SubtitleSettings ||
                                                key is Destination.UserAppPreferences
                                        )
                                )
                        // Read through the local so a switch applies without a restart, and so
                        // a page built before the drawer service saw living room mode is still
                        // sent home. Discover is the door the switch removes.
                        val livingRoom = (LocalUserPreferences.current ?: preferences).livingRoom
                        val phone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
                        // On a phone the navigation shell wraps every page, fullScreen ones
                        // included (Settings and its subpages), so the bottom bar and Back arrow
                        // stay available. Player surfaces keep the whole frame.
                        val phoneBare = phone && key.isPlayerSurface
                        if (key == Destination.Discover && livingRoom) {
                            LaunchedEffect(key) { navigationManager.replace(Destination.Home()) }
                        } else if ((key.fullScreen && !keepRail && !phone) || phoneBare) {
                            DestinationContent(
                                destination = key,
                                preferences = LocalUserPreferences.current ?: preferences,
                                onClearBackdrop = keepBackdropForGlass(glass, viewModel::clearBackdrop),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (user != null && server != null) {
                            // The glass rail expects content that leaves room for it
                            NavDrawer(
                                destination = key,
                                preferences = LocalUserPreferences.current ?: preferences,
                                user = user,
                                server = server,
                                drawerState = drawerState,
                                navDrawerListState = navDrawerListState,
                                onClearBackdrop = keepBackdropForGlass(glass, viewModel::clearBackdrop),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            ErrorMessage("Trying to go to $key without a user logged in", null)
                        }
                    }
                },
            )
            // The app-wide Christmas dressing (snow everywhere, bulbs along the top when on) is
            // one overlay over the navigation host, so every page and look shares it. Player
            // surfaces are excluded through Destination.isPlayerSurface so nothing falls over video.
            if (showChristmasEffects) {
                AppChristmasEffects(
                    lights = interfacePreferences.christmasLights,
                    snow = interfacePreferences.christmasSnow,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Phone bottom-bar tab change: a quick fade-through with a slight settle. The old page leaves in
 * 90ms, the new one fades in over 200ms and rises from 97%, so switching tabs never hard-cuts or
 * slides like a pushed page.
 */
private fun AnimatedContentTransitionScope<Scene<Destination>>.phoneTabTransform(): ContentTransform =
    (
        fadeIn(animationSpec = tween(durationMillis = 200, delayMillis = 50)) +
            scaleIn(animationSpec = tween(durationMillis = 220), initialScale = 0.97f)
        ) togetherWith fadeOut(animationSpec = tween(durationMillis = 90))

/**
 * Phone page push/pop: the entering page slides in a short distance from the edge while fading in,
 * the old page slips slightly the other way and fades out. Short (240ms) and light, so opening a
 * library or a detail page feels connected to the tap that opened it.
 */
private fun AnimatedContentTransitionScope<Scene<Destination>>.phoneSceneTransform(
    forward: Boolean,
): ContentTransform {
    val direction = if (forward) 1 else -1
    return (
        fadeIn(animationSpec = tween(durationMillis = 200)) +
            slideInHorizontally(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            ) { width -> direction * (width / 10) } +
            scaleIn(animationSpec = tween(durationMillis = 240), initialScale = 0.985f)
        ) togetherWith
        (
            fadeOut(animationSpec = tween(durationMillis = 140)) +
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                ) { width -> -direction * (width / 16) }
            )
}

/**
 * The page-change transform: the entering page fades in while gliding a small fraction of the screen
 * from the side and settling up from 98.5%; the old page fades out quickly. The glide is tiny on
 * purpose — a television should change pages with a lift, not a carousel slide.
 */
private fun AnimatedContentTransitionScope<Scene<Destination>>.sceneTransform(
    forward: Boolean,
    slideSpec: FiniteAnimationSpec<IntOffset>,
    settleSpec: FiniteAnimationSpec<Float>,
    fadeInSpec: FiniteAnimationSpec<Float>,
    fadeOutSpec: FiniteAnimationSpec<Float>,
): ContentTransform {
    val direction = if (forward) 1 else -1
    return (
        fadeIn(animationSpec = fadeInSpec) +
            slideInHorizontally(animationSpec = slideSpec) { width ->
                direction * (width / 26)
            } +
            scaleIn(animationSpec = settleSpec, initialScale = 0.985f)
        ) togetherWith fadeOut(animationSpec = fadeOutSpec)
}

/** Unset palette entries simply contribute nothing to the wash. */
private fun Color.orEmpty(): Color = if (isSpecified) this else Color.Transparent
