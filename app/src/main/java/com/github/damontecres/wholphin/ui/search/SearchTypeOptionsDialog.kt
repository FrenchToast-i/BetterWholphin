package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.GlassToggle
import com.github.damontecres.wholphin.ui.main.settings.TitleText
import com.github.damontecres.wholphin.ui.preferences.SwitchColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemGlow
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.titleStringRes
import org.jellyfin.sdk.model.api.BaseItemKind

@Composable
fun SearchTypeOptionsDialog(
    onDismissRequest: () -> Unit,
    searchableTypes: List<BaseItemKind>,
    excludedSearchableTypes: List<BaseItemKind>,
    discoverAvailable: Boolean,
    discoverEnabled: Boolean,
    onClick: (BaseItemKind) -> Unit,
    onClickDiscover: () -> Unit,
) {
    BasicDialog(
        onDismissRequest = onDismissRequest,
        elevation = 3.dp,
    ) {
        SearchTypeOptionsDialogContent(
            searchableTypes = searchableTypes,
            excludedSearchableTypes = excludedSearchableTypes,
            discoverAvailable = discoverAvailable,
            discoverEnabled = discoverEnabled,
            onClick = onClick,
            onClickDiscover = onClickDiscover,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
fun SearchTypeOptionsDialogContent(
    searchableTypes: List<BaseItemKind>,
    excludedSearchableTypes: List<BaseItemKind>,
    discoverAvailable: Boolean,
    discoverEnabled: Boolean,
    onClick: (BaseItemKind) -> Unit,
    onClickDiscover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        TitleText(stringResource(R.string.include_types))

        LazyColumn {
            items(searchableTypes) { searchableType ->
                val checked = searchableType !in excludedSearchableTypes
                val interactionSource = remember { MutableInteractionSource() }
                ListItem(
                    enabled = true,
                    selected = false,
                    onClick = { onClick.invoke(searchableType) },
                    headlineContent = {
                        Text(stringResource(searchableType.titleStringRes))
                    },
                    trailingContent = {
                        GlassToggle(
                            checked = checked,
                            onCheckedChange = {},
                            colors = SwitchColors(),
                        )
                    },
                    colors = glassListItemColors(),
                    shape = glassListItemShape(),
                    scale = glassListItemScale(),
                    glow = glassListItemGlow(),
                    interactionSource = interactionSource,
                    modifier =
                        Modifier.expressiveAnimateItem(this).then(
                            if (LocalMaterialExpressive.current) {
                                Modifier.expressiveScale(
                                    interactionSource = interactionSource,
                                    focusedScale = 1.03f,
                                    pressedScale = 0.98f,
                                )
                            } else {
                                Modifier
                            },
                        ).phoneTouchClick(onClick = { onClick.invoke(searchableType) }),
                )
            }
            if (discoverAvailable) {
                item {
                    val interactionSource = remember { MutableInteractionSource() }
                    ListItem(
                        enabled = true,
                        selected = false,
                        onClick = onClickDiscover,
                        headlineContent = {
                            Text(stringResource(R.string.discover))
                        },
                        trailingContent = {
                            GlassToggle(
                                checked = discoverEnabled,
                                onCheckedChange = {},
                                colors = SwitchColors(),
                            )
                        },
                        colors = glassListItemColors(),
                        shape = glassListItemShape(),
                        scale = glassListItemScale(),
                        glow = glassListItemGlow(),
                        interactionSource = interactionSource,
                        modifier =
                            Modifier.expressiveAnimateItem(this).then(
                                if (LocalMaterialExpressive.current) {
                                    Modifier.expressiveScale(
                                        interactionSource = interactionSource,
                                        focusedScale = 1.03f,
                                        pressedScale = 0.98f,
                                    )
                                } else {
                                    Modifier
                                },
                            ).phoneTouchClick(onClick = onClickDiscover),
                    )
                }
            }
        }
    }
}
