package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.ui.components.phoneDialogWidth

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import android.view.Gravity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.GlassToggle
import com.github.damontecres.wholphin.ui.components.glassDialogSurface
import com.github.damontecres.wholphin.ui.components.selectKeyPressGuard
import com.github.damontecres.wholphin.ui.preferences.SwitchColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemGlow
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.backdropOverlayGuard
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.expressiveScale

@Composable
fun SearchViewOptionsDialog(
    combinedResults: Boolean,
    onCombinedResultsChange: (Boolean) -> Unit,
    voiceSearchButtonVisible: Boolean,
    onVoiceSearchButtonVisibleChange: (Boolean) -> Unit,
    onClickFilterTypes: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        dialogWindowProvider?.window?.setGravity(Gravity.CENTER)

        val glass = LocalLiquidGlass.current
        val expressive = LocalMaterialExpressive.current
        val panelShape =
            when {
                glass -> GlassTokens.panelShape
                expressive -> ExpressiveTokens.panelShape
                else -> RoundedCornerShape(28.dp)
            }
        Box(
            modifier =
                Modifier
                    .backdropOverlayGuard()
                    .selectKeyPressGuard()
                    .phoneDialogWidth(400.dp)
                    .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.94f) else Modifier)
                    // The old hand-rolled background was an opaque elevation surface, which on a
                    // glass page read as a grey card pasted over the artwork. The shared dialog
                    // surface gives the popup the same smoked material as every other menu, and
                    // its tint fallback is what a popup window can honestly use.
                    .glassDialogSurface(
                        shape = panelShape,
                        classicElevation = 3.dp,
                    ).padding(24.dp),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (glass) Color.White else LocalContentColor.current,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val combinedSource = remember { MutableInteractionSource() }
                    val voiceSource = remember { MutableInteractionSource() }
                    val typesSource = remember { MutableInteractionSource() }
                    Text(
                        text = stringResource(R.string.view_options),
                        style = if (glass) GlassType.pageTitle else MaterialTheme.typography.headlineSmall,
                        color = LocalContentColor.current,
                    )

                    ListItem(
                        selected = false,
                        headlineContent = {
                            Text(stringResource(R.string.combined_search_results))
                        },
                        supportingContent = {
                            Text(
                                if (combinedResults) {
                                    stringResource(R.string.combined_search_results_on)
                                } else {
                                    stringResource(R.string.combined_search_results_off)
                                },
                            )
                        },
                        trailingContent = {
                            GlassToggle(
                                checked = combinedResults,
                                onCheckedChange = onCombinedResultsChange,
                                colors = SwitchColors(),
                            )
                        },
                        onClick = { onCombinedResultsChange(!combinedResults) },
                        colors = glassListItemColors(),
                        shape = glassListItemShape(),
                        scale = glassListItemScale(),
                        glow = glassListItemGlow(),
                        interactionSource = combinedSource,
                        modifier =
                            Modifier.fillMaxWidth().then(
                                if (expressive) {
                                    Modifier.expressiveScale(
                                        interactionSource = combinedSource,
                                        focusedScale = 1.03f,
                                        pressedScale = 0.98f,
                                    )
                                } else {
                                    Modifier
                                },
                            ).phoneTouchClick(onClick = { onCombinedResultsChange(!combinedResults) }),
                    )

                    ListItem(
                        selected = false,
                        headlineContent = {
                            Text(stringResource(R.string.show_voice_search_button))
                        },
                        supportingContent = {
                            Text(
                                if (voiceSearchButtonVisible) {
                                    stringResource(R.string.visible_ui)
                                } else {
                                    stringResource(R.string.hidden_ui)
                                },
                            )
                        },
                        trailingContent = {
                            GlassToggle(
                                checked = voiceSearchButtonVisible,
                                onCheckedChange = onVoiceSearchButtonVisibleChange,
                                colors = SwitchColors(),
                            )
                        },
                        onClick = { onVoiceSearchButtonVisibleChange(!voiceSearchButtonVisible) },
                        colors = glassListItemColors(),
                        shape = glassListItemShape(),
                        scale = glassListItemScale(),
                        glow = glassListItemGlow(),
                        interactionSource = voiceSource,
                        modifier =
                            Modifier.fillMaxWidth().then(
                                if (expressive) {
                                    Modifier.expressiveScale(
                                        interactionSource = voiceSource,
                                        focusedScale = 1.03f,
                                        pressedScale = 0.98f,
                                    )
                                } else {
                                    Modifier
                                },
                            ).phoneTouchClick(onClick = { onVoiceSearchButtonVisibleChange(!voiceSearchButtonVisible) }),
                    )

                    ListItem(
                        selected = false,
                        headlineContent = {
                            Text(stringResource(R.string.include_types))
                        },
                        onClick = onClickFilterTypes,
                        colors = glassListItemColors(),
                        shape = glassListItemShape(),
                        scale = glassListItemScale(),
                        glow = glassListItemGlow(),
                        interactionSource = typesSource,
                        modifier =
                            Modifier.fillMaxWidth().then(
                                if (expressive) {
                                    Modifier.expressiveScale(
                                        interactionSource = typesSource,
                                        focusedScale = 1.03f,
                                        pressedScale = 0.98f,
                                    )
                                } else {
                                    Modifier
                                },
                            ).phoneTouchClick(onClick = onClickFilterTypes),
                    )
                }
            }
        }
    }
}
