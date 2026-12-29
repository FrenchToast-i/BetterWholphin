package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchColors
import androidx.tv.material3.SwitchDefaults
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import io.github.androidpoet.liquidkit.LiquidGlassStyle
import io.github.androidpoet.liquidkit.toggle.LiquidToggle

/**
 * A toggle in the active look.
 *
 * Classic and Expressive keep the tv-material [Switch]. In Liquid Glass mode the switch is
 * LiquidKit's iOS-style liquid glass toggle (`io.github.androidpoet:liquidkit`), restored after
 * it was replaced by a flat hand-drawn pill. It keeps the iOS signal: a green track with a white
 * knob when on and a grey track when off. The toggle never takes D-pad focus itself: the enclosing
 * row or list item is the focus target and performs the toggle, so TV navigation is unchanged.
 */
@Composable
fun GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SwitchColors? = null,
) {
    if (!LocalLiquidGlass.current) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier.focusProperties { canFocus = false },
            enabled = enabled,
            colors = colors ?: SwitchDefaults.colors(),
        )
        return
    }
    Box(
        modifier =
            modifier
                .focusProperties { canFocus = false }
                .size(width = 84.dp, height = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidToggle(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange(it) },
            modifier = Modifier.scale(1.25f).focusProperties { canFocus = false },
            enabled = enabled,
            style = LiquidGlassStyle.Control,
        )
    }
}
