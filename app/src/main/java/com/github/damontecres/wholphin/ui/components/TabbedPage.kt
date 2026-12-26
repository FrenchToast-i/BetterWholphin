package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.ui.components.isPhoneLayout

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.RememberedTabService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.GlassTiming
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.StringProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.util.SortedMap

@HiltViewModel(assistedFactory = TabViewModel.Factory::class)
class TabViewModel
    @AssistedInject
    constructor(
        val userPreferencesService: UserPreferencesService,
        private val rememberedTabService: RememberedTabService,
        private val backdropService: BackdropService,
        @param:Assisted("itemId") private val itemId: String,
        @param:Assisted("tabCount") private val tabCount: Int,
        @param:Assisted("defaultTabIndex") private val defaultTabIndex: Int,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("itemId") itemId: String,
                @Assisted("tabCount") tabCount: Int,
                @Assisted("defaultTabIndex") defaultTabIndex: Int,
            ): TabViewModel
        }

        private val _state = MutableStateFlow<Int>(UNSET)
        val state: StateFlow<Int> = _state

        val isShowClock =
            userPreferencesService.flow.map { it.appPreferences.interfacePreferences.showClock }

        init {
            viewModelScope.launchIO {
                val startingTab =
                    if (shouldRememberTabs()) {
                        Timber.v("Getting remembered tab for %s", itemId)
                        try {
                            rememberedTabService
                                .getRememberedTab(itemId)
                                ?.coerceIn(0..<tabCount)
                        } catch (ex: Exception) {
                            Timber.e(ex, "Error getting tab for %s", itemId)
                            null
                        } ?: defaultTabIndex
                    } else {
                        defaultTabIndex
                    }
                _state.value = startingTab
            }
        }

        private suspend fun shouldRememberTabs(): Boolean =
            userPreferencesService
                .getCurrent()
                .appPreferences.interfacePreferences.rememberSelectedTab

        fun updateSelectedTabIndex(tabIndex: Int) {
            _state.value = tabIndex
            viewModelScope.launchIO {
                backdropService.clearBackdrop()
                if (shouldRememberTabs()) {
                    Timber.v("Saving remembered tab for %s: %s", itemId, tabIndex)
                    rememberedTabService.saveRememberedTab(itemId, tabIndex)
                }
            }
        }
    }

data class TabDetails(
    val title: StringProvider,
    val tabFocusRequester: FocusRequester = FocusRequester(),
    val contentFocusRequester: FocusRequester = FocusRequester(),
    val bringIntoViewRequester: BringIntoViewRequester = BringIntoViewRequester(),
) {
    constructor(
        @StringRes stringResId: Int,
    ) : this(ResStringProvider(stringResId))
}

const val UNSET = -1234

/**
 * A page showing multiple tabs
 *
 * This handles remembering the selected tabs via [TabViewModel] if needed
 */
@Composable
fun TabbedPage(
    itemId: String,
    tabs: List<TabDetails>,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    /**
     * The tab a page opens on when the viewer has not chosen one before. A library should
     * open on its own shelf, not on a recommendation rail the viewer has to leave; a page
     * that remembered a tab still opens there.
     */
    initialTabIndex: Int = 0,
    viewModel: TabViewModel =
        hiltViewModel<TabViewModel, TabViewModel.Factory>(
            key = "$itemId-${tabs.size}",
            creationCallback = { it.create(itemId, tabs.size, initialTabIndex) },
        ),
    header: (@Composable () -> Unit)? = null,
    tabContent: @Composable (Int, TabDetails) -> Unit,
) {
    val selectedTabIndex by viewModel.state.collectAsState()
    val isShowClock by viewModel.isShowClock.collectAsState(true)
    TabbedPage(
        selectedTabIndex = selectedTabIndex,
        tabs = tabs,
        updateSelectedTabIndex = viewModel::updateSelectedTabIndex,
        isShowClock = isShowClock,
        modifier = modifier,
        showTabs = showTabs,
        header = header,
        tabContent = tabContent,
    )
}

@Composable
fun TabbedPage(
    selectedTabIndex: Int,
    tabs: List<TabDetails>,
    updateSelectedTabIndex: (Int) -> Unit,
    isShowClock: Boolean,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    tabModifier: Modifier = Modifier,
    tabContent: @Composable (Int, TabDetails) -> Unit,
) {
    // The clock reserves 184dp on the classic drawer layout because it floats over the page's
    // top-right. In glass mode the clock lives in the top bar, above this content entirely, so
    // the reservation only made a long tab row start scrolling early.
    val glass = LocalLiquidGlass.current
    val phone = isPhoneLayout()
    val endPadding =
        remember(isShowClock, glass, phone) {
            if (isShowClock && !glass && !phone) {
                184.dp
            } else {
                0.dp
            }
        }
    Column(
        modifier = modifier,
    ) {
        // An optional identity band above the tabs. Live TV uses it for the live game count, so
        // every tab — guide, channels, DVR — says whether anything is on before the viewer
        // opens a schedule. Pages that do not pass one pay no space for it.
        header?.invoke()
        val expressive = LocalMaterialExpressive.current
        AnimatedVisibility(
            showTabs,
            enter =
                if (expressive) {
                    expandVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    expandVertically()
                },
            exit =
                if (expressive) {
                    shrinkVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    shrinkVertically()
                },
        ) {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                modifier =
                    Modifier
                        .padding(top = 16.dp, bottom = 16.dp, end = endPadding),
                tabs = tabs,
                onClick = updateSelectedTabIndex,
                tabModifier = tabModifier,
            )
        }
        selectedTabIndex.let { tabIndex ->
            if (tabIndex in tabs.indices) {
                tabContent.invoke(tabIndex, tabs[tabIndex])
            } else {
                DelayedLoadingPage(focusEnabled = false)
            }
        }
    }
}

@Composable
fun <T> KeyedTabbedPage(
    selectedTabKey: T,
    tabs: SortedMap<T, TabDetails>,
    updateSelectedTabKey: (T) -> Unit,
    isShowClock: Boolean,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    tabContent: @Composable (T, TabDetails) -> Unit,
) {
    // The clock reserves 184dp on the classic drawer layout because it floats over the page's
    // top-right. In glass mode the clock lives in the top bar, above this content entirely, so
    // the reservation only made a long tab row start scrolling early.
    val glass = LocalLiquidGlass.current
    val phone = isPhoneLayout()
    val endPadding =
        remember(isShowClock, glass, phone) {
            if (isShowClock && !glass && !phone) {
                184.dp
            } else {
                0.dp
            }
        }
    Column(
        modifier = modifier,
    ) {
        // An optional identity band above the tabs. Live TV uses it for the live game count, so
        // every tab — guide, channels, DVR — says whether anything is on before the viewer
        // opens a schedule. Pages that do not pass one pay no space for it.
        header?.invoke()
        val expressive = LocalMaterialExpressive.current
        AnimatedVisibility(
            showTabs,
            enter =
                if (expressive) {
                    expandVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    expandVertically()
                },
            exit =
                if (expressive) {
                    shrinkVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    shrinkVertically()
                },
        ) {
            KeyedTabRow(
                selectedTabKey = selectedTabKey,
                modifier =
                    Modifier
                        .padding(top = 16.dp, bottom = 16.dp, end = endPadding),
                tabs = tabs,
                onClick = updateSelectedTabKey,
            )
        }
        // transitionSpec is not a composable lambda, so resolve the theme's specs here.
        val tabFadeSpec = expressiveEffectsSpec<Float>()
        val expressiveTabs = LocalMaterialExpressive.current
        val glassTabs = LocalLiquidGlass.current
        val reducedTabs = LocalReduceMotion.current
        AnimatedContent(
            targetState = selectedTabKey,
            transitionSpec = {
                when {
                    expressiveTabs ->
                        fadeIn(animationSpec = tabFadeSpec)
                            .togetherWith(fadeOut(animationSpec = tabFadeSpec))
                    // Reduced motion only replaces the glass transition; classic and expressive
                    // keep their own specs (their tweens already collapse under animator scale 0).
                    glassTabs && reducedTabs -> EnterTransition.None togetherWith ExitTransition.None
                    glassTabs ->
                        // Glass sub-tab change: the new page fades in while settling up from 98.5%
                        // on the shared settle spring (the fade-plus-scale container pattern of
                        // skydoves/compose-animations, Apache-2.0), so it lands in the pane instead
                        // of snapping over the old one. The old page leaves quickly on a tween.
                        (
                            fadeIn(animationSpec = tween(durationMillis = GlassTiming.TabFadeIn)) +
                                scaleIn(animationSpec = GlassSprings.Settle, initialScale = 0.985f)
                            ) togetherWith
                            fadeOut(animationSpec = tween(durationMillis = GlassTiming.TabFadeOut))
                    else ->
                        (
                            fadeIn(animationSpec = tween(durationMillis = GlassTiming.TabFadeIn)) +
                                scaleIn(animationSpec = GlassSprings.Settle, initialScale = 0.985f)
                        ) togetherWith
                            fadeOut(animationSpec = tween(durationMillis = GlassTiming.TabFadeOut))
                }
            },
        ) { tabKey ->
            val tab = tabs[tabKey]
            if (tab != null) {
                tabContent.invoke(tabKey, tab)
            } else {
                DelayedLoadingPage(focusEnabled = false)
            }
        }
    }
}
