package com.github.damontecres.wholphin.ui.preferences

import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.contentColorFor
import com.github.damontecres.wholphin.preferences.AppSliderPreference
import com.github.damontecres.wholphin.ui.components.SliderBar

@Composable
fun SliderPreference(
    preference: AppSliderPreference<*>,
    title: String,
    summary: String?,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    summaryBelow: Boolean = false,
    additionalSummary: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val focused = interactionSource.collectIsFocusedAsState().value
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val phoneLandscape =
        com.github.damontecres.wholphin.ui.components.isPhoneLayout() &&
            LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val compactLandscape = glass && phoneLandscape && !summaryBelow && additionalSummary == null
    val targetBackground =
        when {
            glass -> if (focused) Color.White.copy(alpha = 0.16f) else Color.Transparent
            focused && expressive -> MaterialTheme.colorScheme.secondaryContainer
            focused -> MaterialTheme.colorScheme.inverseSurface
            else -> Color.Unspecified
        }
    val background by
        animateColorAsState(
            targetValue = targetBackground,
            animationSpec = if (expressive) expressiveEffectsSpec() else androidx.compose.animation.core.snap(),
            label = "sliderPreferenceBackground",
        )
    // Glass sliders sit inside the sheet's group rows, so they take the same white-on-glass ink
    // and focus wash as the click and switch rows around them instead of the classic dark slab.
    val contentColor = if (glass) Color.White else contentColorFor(targetBackground)
    val rowShape =
        when {
            glass -> RoundedCornerShape(GlassTokens.rowRadius)
            expressive -> ExpressiveTokens.cardShape
            else -> RoundedCornerShape(8.dp)
        }

    if (compactLandscape) {
        // Phone landscape is too short for the stacked title-over-slider row. The wide sheet
        // has room to put the title, slider and value on one line instead.
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                modifier
                    .defaultMinSize(minHeight = 52.dp)
                    .fillMaxWidth()
                    .background(background, shape = rowShape)
                    .padding(PaddingValues(horizontal = 16.dp, vertical = 4.dp)),
        ) {
            PreferenceTitle(title, color = contentColor, modifier = Modifier.weight(1f))
            SliderBar(
                value = value,
                min = preference.min,
                max = preference.max,
                interval = preference.interval,
                onChange = onChange,
                enableWrapAround = false,
                interactionSource = interactionSource,
                modifier = Modifier.weight(1.15f),
            )
            PreferenceSummary(summary, color = contentColor, modifier = Modifier.width(112.dp))
        }
    } else {
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier =
                modifier
                    .defaultMinSize(minHeight = 72.dp)
                    .fillMaxWidth()
                    .then(
                        if (expressive) {
                            Modifier.expressiveScale(
                                interactionSource = interactionSource,
                                focusedScale = 1.03f,
                                pressedScale = 0.98f,
                            )
                        } else {
                            Modifier
                        },
                    ).background(background, shape = rowShape)
                    .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
        ) {
            PreferenceTitle(title, color = contentColor, modifier = Modifier.padding(bottom = 8.dp))

            ProvideTextStyle(PreferenceSummaryStyle.copy(color = contentColor)) {
                additionalSummary?.invoke(this)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxSize(),
            ) {
                SliderBar(
                    value = value,
                    min = preference.min,
                    max = preference.max,
                    interval = preference.interval,
                    onChange = onChange,
                    enableWrapAround = false,
                    interactionSource = interactionSource,
                    modifier = Modifier.weight(1f),
                )

                if (!summaryBelow) {
                    PreferenceSummary(summary, color = contentColor)
                }
            }
            if (summaryBelow) {
                PreferenceSummary(summary, color = contentColor)
            }
        }
    }
}
