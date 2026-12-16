package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale

/**
 * A labeled [Switch], but the entire composable is focusable & clickable
 */
@Composable
fun SwitchWithLabel(
    label: String,
    checked: Boolean,
    onStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val isFocused by interactionSource.collectIsFocusedAsState()
    val expressive = LocalMaterialExpressive.current
    val containerColor by
        animateColorAsState(
            targetValue =
                when {
                    !expressive ->
                        if (isFocused) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        }
                    isFocused -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                },
            animationSpec = if (expressive) expressiveEffectsSpec() else androidx.compose.animation.core.snap(),
            label = "switchWithLabelContainer",
        )
    val contentColor by
        animateColorAsState(
            targetValue =
                when {
                    !expressive ->
                        if (isFocused) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    isFocused -> MaterialTheme.colorScheme.onSecondary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            animationSpec = if (expressive) expressiveEffectsSpec() else androidx.compose.animation.core.snap(),
            label = "switchWithLabelContent",
        )
    val rowShape = if (expressive) ExpressiveTokens.pillShape else RoundedCornerShape(20.dp)
    Row(
        modifier =
            modifier
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.05f,
                            pressedScale = 0.97f,
                        )
                    } else {
                        Modifier
                    },
                ).clip(shape = rowShape)
                .background(containerColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onClick = {
                        if (enabled) {
                            onStateChange(!checked)
                        }
                    },
                ).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
        )

        Spacer(modifier = Modifier.padding(start = 8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = {
                onStateChange(!checked)
            },
        )
    }
}
