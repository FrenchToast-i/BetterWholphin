package com.github.damontecres.wholphin.ui.preferences.user

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import androidx.annotation.StringRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.SearchEditTextBox
import com.github.damontecres.wholphin.ui.components.SelectedLeadingContent
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemGlow
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * A filterable list of language choices ([PreferredLanguageType])
 */
@Composable
fun FilterableLanguagePreference(
    @StringRes title: Int,
    selectedOption: PreferredLanguageType,
    options: List<PreferredLanguageType>,
    onClickOption: (PreferredLanguageType) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }

    var filteredOptions by remember { mutableStateOf(options) }
    LaunchedEffect(query, options) {
        if (query.isNotNullOrBlank()) {
            delay(500.milliseconds)
            withContext(WholphinDispatchers.Default) {
                val q = query.lowercase()
                filteredOptions =
                    options
                        .filter {
                            // Only show languages, not "built-in" types
                            it is PreferredLanguageType.Language &&
                                (it.name.lowercase().contains(q) || it.iso.contains(q))
                        }.sortedByDescending {
                            // User is likely typing the first letters of a language, so show those first
                            // IE, for q="en", show English before Armenian and Bengali
                            (it as PreferredLanguageType.Language).name.lowercase().startsWith(q)
                        }
            }
        } else {
            filteredOptions = options
        }
    }

    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
        modifier,
    ) {
        Text(
            text = stringResource(title),
            style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.titleLarge,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        val listState = rememberLazyListState()
        val focusRequesters = remember(filteredOptions.size) { List(filteredOptions.size) { FocusRequester() } }
        LaunchedEffect(Unit) {
            focusRequesters.firstOrNull()?.tryRequestFocus()
        }
        LazyColumn(
            state = listState,
            modifier = Modifier,
        ) {
            item {
                SearchEditTextBox(
                    value = query,
                    onValueChange = { query = it },
                    onSearchClick = { focusRequesters.firstOrNull()?.tryRequestFocus() },
                    modifier =
                        Modifier
                            .padding(bottom = 8.dp)
                            .fillMaxWidth(),
                )
            }
            itemsIndexed(filteredOptions) { index, option ->
                if (option is PreferredLanguageType.Divider) {
                    HorizontalDivider()
                } else {
                    val interactionSource = remember { MutableInteractionSource() }
                    ListItem(
                        selected = false,
                        onClick = {
                            onClickOption.invoke(option)
                        },
                        leadingContent = {
                            SelectedLeadingContent(option == selectedOption)
                        },
                        headlineContent = {
                            val text =
                                when (option) {
                                    PreferredLanguageType.AnyLanguage -> option.displayString.getString()
                                    is PreferredLanguageType.Language -> option.displayString.getString()
                                    is PreferredLanguageType.ServerProfile -> stringResource(R.string.use_user_profile)
                                }
                            Text(text)
                        },
                        supportingContent =
                            when (option) {
                                PreferredLanguageType.AnyLanguage,
                                is PreferredLanguageType.Language,
                                -> {
                                    null
                                }

                                is PreferredLanguageType.ServerProfile -> {
                                    option.name?.let {
                                        {
                                            Text(it)
                                        }
                                    }
                                }
                            },
                        colors = glassListItemColors(),
                        shape = glassListItemShape(),
                        scale = glassListItemScale(),
                        glow = glassListItemGlow(),
                        interactionSource = interactionSource,
                        modifier =
                            Modifier
                                .focusRequester(focusRequesters[index])
                                .then(
                                    if (LocalMaterialExpressive.current) {
                                        Modifier.expressiveScale(
                                            interactionSource = interactionSource,
                                            focusedScale = 1.03f,
                                            pressedScale = 0.98f,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ).phoneTouchClick(onClick = { onClickOption.invoke(option) }),
                    )
                }
            }
        }
    }
}
