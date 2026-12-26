package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchColors
import androidx.tv.material3.SwitchDefaults
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion

/**
 * A toggle in the active look.
 *
 * Classic and Expressive keep the tv-material [Switch]. In Liquid Glass mode the toggle is the
 * same monochrome signal as a selected pill in the bar: a lit white track with a black knob when
 * on, and a smoked track with a white knob when off. The toggle never takes D-pad focus itself:
 * the enclosing row or list item is the focus target and performs the toggle, so TV navigation is
 * unchanged.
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
    val reduceMotion = LocalReduceMotion.current
    val progress by
        animateFloatAsState(
            targetValue = if (checked) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else GlassSprings.Settle,
            label = "glassToggle",
        )
    val trackColor = lerp(Color.Black.copy(alpha = 0.32f), Color.White, progress)
    val thumbColor = lerp(Color.White.copy(alpha = 0.80f), Color.Black, progress)
    val borderColor = lerp(Color.White.copy(alpha = 0.28f), Color.Transparent, progress)
    val knobOffset = lerp(4.dp, 28.dp, progress)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .focusProperties { canFocus = false }
                .size(width = 84.dp, height = 40.dp)
                .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 64.dp, height = 36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(trackColor)
                    .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                    .clickable(
                        enabled = enabled && !isPhoneLayout(),
                        interactionSource = interactionSource,
                        indication = null,
                    ) { onCheckedChange(!checked) },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier =
                    Modifier
                        .offset(x = knobOffset)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(thumbColor),
            )
        }
    }
}
