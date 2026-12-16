package com.github.damontecres.wholphin.ui.main.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemBorder
import androidx.tv.material3.ListItemColors
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.ListItemGlow
import androidx.tv.material3.ListItemScale
import androidx.tv.material3.ListItemShape
import com.github.damontecres.wholphin.ui.preferences.PreferenceTitle
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemGlow
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale

@Composable
@NonRestartableComposable
fun HomeSettingsListItem(
    selected: Boolean,
    onClick: () -> Unit,
    headlineText: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    overlineContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable BoxScope.() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    tonalElevation: Dp = 3.dp,
    shape: ListItemShape = glassListItemShape(),
    colors: ListItemColors = glassListItemColors(),
    scale: ListItemScale = glassListItemScale(),
    border: ListItemBorder = ListItemDefaults.border(),
    glow: ListItemGlow = glassListItemGlow(),
    interactionSource: MutableInteractionSource? = null,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val expressive = LocalMaterialExpressive.current
    ListItem(
        selected = selected,
        onClick = onClick,
        headlineContent = {
            PreferenceTitle(headlineText)
        },
        modifier =
            if (expressive) {
                modifier.expressiveScale(
                    interactionSource = source,
                    focusedScale = 1.03f,
                    pressedScale = 0.98f,
                )
            } else {
                modifier
            },
        enabled = enabled,
        onLongClick = onLongClick,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        tonalElevation = if (expressive) 0.dp else tonalElevation,
        shape = shape,
        colors = colors,
        scale = scale,
        border = border,
        glow = glow,
        interactionSource = source,
    )
}

@Composable
@NonRestartableComposable
fun HomeSettingsLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(8.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(0.dp),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
