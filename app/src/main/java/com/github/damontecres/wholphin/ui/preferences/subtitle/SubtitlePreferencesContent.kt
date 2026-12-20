package com.github.damontecres.wholphin.ui.preferences.subtitle

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.preferences.ClickPreference
import com.github.damontecres.wholphin.ui.preferences.ComposablePreference
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import com.github.damontecres.wholphin.ui.preferences.PreferenceValidation
import com.github.damontecres.wholphin.ui.preferences.PreferencesViewModel
import com.github.damontecres.wholphin.ui.preferences.glassPreferenceRow
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.launch

@Composable
fun SubtitlePreferencesContent(
    title: String,
    preferences: SubtitlePreferences,
    prefList: List<PreferenceGroup<SubtitlePreferences>>,
    onPreferenceChange: suspend (SubtitlePreferences) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = hiltViewModel(),
    onFocus: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val firstFocusRequester = remember { FocusRequester() }
    val lastFocusRequester = remember { FocusRequester() }
    var focusedIndex by rememberSaveable { mutableStateOf(Pair(0, 0)) }
    val state = rememberLazyListState()

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Forces the animated to trigger
        visible = true
    }

    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current && !glass
    AnimatedVisibility(
        visible = visible,
        enter =
            if (expressive) {
                fadeIn(animationSpec = expressiveEffectsSpec()) +
                    slideInHorizontally(animationSpec = expressiveSpatialSpec()) { it / 2 }
            } else {
                fadeIn() + slideInHorizontally { it / 2 }
            },
        exit =
            if (expressive) {
                fadeOut(animationSpec = expressiveEffectsSpec()) +
                    slideOutHorizontally(animationSpec = expressiveSpatialSpec()) { it / 2 }
            } else {
                fadeOut() + slideOutHorizontally { it / 2 }
            },
        modifier = modifier,
    ) {
        LaunchedEffect(Unit) {
            focusRequester.tryRequestFocus()
        }
        Column(
            modifier =
                if (glass) {
                    // The subtitle style page keeps the glass shell, so its settings column is a
                    // panel of the same material as the settings sheet instead of an opaque slab.
                    Modifier.glassSurface(
                        shape = RoundedCornerShape(GlassTokens.panelRadius),
                        scrim = 1f,
                    )
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
                },
        ) {
            Text(
                text = title,
                style =
                    when {
                        glass -> GlassType.sectionTitle
                        else -> MaterialTheme.typography.headlineSmall
                    },
                color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
                textAlign = if (glass || expressive) TextAlign.Start else TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (glass) GlassTokens.rowInset else if (expressive) 16.dp else 0.dp,
                            top = if (glass) 22.dp else if (expressive) 14.dp else 8.dp,
                            bottom = if (glass) 10.dp else 8.dp,
                        ),
            )
            LazyColumn(
                state = state,
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(0.dp),
                contentPadding =
                    PaddingValues(
                        start = if (glass) 8.dp else 16.dp,
                        end = if (glass) 8.dp else 16.dp,
                        top = if (glass) 4.dp else 16.dp,
                        bottom = 16.dp,
                    ),
            ) {
                prefList.forEachIndexed { groupIndex, group ->
                    item {
                        Text(
                            text =
                                if (glass) {
                                    stringResource(group.title).uppercase()
                                } else {
                                    stringResource(group.title)
                                },
                            style =
                                when {
                                    glass -> GlassType.sectionLabel
                                    expressive -> MaterialTheme.typography.titleLarge
                                    else -> MaterialTheme.typography.titleMedium
                                },
                            color =
                                when {
                                    glass -> Color.White.copy(alpha = 0.72f)
                                    expressive -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                            textAlign = TextAlign.Start,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (glass) GlassTokens.rowInset else 0.dp,
                                        top = if (glass) 22.dp else if (expressive) 20.dp else 8.dp,
                                        bottom = if (glass) 6.dp else if (expressive) 8.dp else 4.dp,
                                    ),
                        )
                    }
                    val groupPreferences =
                        group.preferences +
                            group.conditionalPreferences
                                .filter { it.condition.invoke(preferences) }
                                .map { it.preferences }
                                .flatten()
                    groupPreferences.forEachIndexed { prefIndex, pref ->
                        pref as AppPreference<SubtitlePreferences, Any>
                        item {
                            val isFirst = groupIndex == 0 && prefIndex == 0
                            val isLast =
                                groupIndex == prefList.lastIndex && prefIndex == groupPreferences.lastIndex
                            val interactionSource = remember { MutableInteractionSource() }
                            val bringIntoViewRequester = remember { BringIntoViewRequester() }
                            val focused = interactionSource.collectIsFocusedAsState().value
                            LaunchedEffect(focused) {
                                if (focused) {
                                    focusedIndex = Pair(groupIndex, prefIndex)
                                    onFocus.invoke(groupIndex, prefIndex)
                                }
                            }
                            if (preferences.useSeparateHdr && pref == SubtitleSettings.SeparateHdr) {
                                LaunchedEffect(Unit) {
                                    bringIntoViewRequester.bringIntoView()
                                }
                            }
                            val focusModifier =
                                Modifier
                                    .glassPreferenceRow(first = isFirst, last = isLast)
                                    .ifElse(
                                        groupIndex == focusedIndex.first && prefIndex == focusedIndex.second,
                                        Modifier.focusRequester(focusRequester),
                                    ).bringIntoViewRequester(bringIntoViewRequester)
                                    .lazyListWrapScrolling(
                                        state,
                                        focused,
                                        isFirst,
                                        isLast,
                                        firstFocusRequester,
                                        lastFocusRequester,
                                    )

                            when (pref) {
                                SubtitleSettings.Reset -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            scope.launch(ExceptionHandler()) {
                                                val newValue =
                                                    SubtitlePreferences
                                                        .newBuilder()
                                                        .apply { resetSubtitles() }
                                                        .build()
                                                onPreferenceChange.invoke(newValue)
                                            }
                                        },
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }

                                else -> {
                                    val value = pref.getter.invoke(preferences)
                                    ComposablePreference(
                                        preference = pref,
                                        value = value,
                                        onNavigate = viewModel.navigationManager::navigateTo,
                                        onValueChange = { newValue ->
                                            val validation = pref.validate(preferences, newValue)
                                            when (validation) {
                                                is PreferenceValidation.Invalid -> {
                                                    // TODO?
                                                    Toast
                                                        .makeText(
                                                            context,
                                                            validation.message,
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                }

                                                PreferenceValidation.Valid -> {
                                                    scope.launch(ExceptionHandler()) {
                                                        onPreferenceChange.invoke(
                                                            pref.setter(
                                                                preferences,
                                                                newValue,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
