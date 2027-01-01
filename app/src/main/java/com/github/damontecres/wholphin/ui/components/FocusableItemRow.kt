package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale

/**
 * Placeholder for [com.github.damontecres.wholphin.ui.cards.ItemRow]. It is [focusable] so it can be scrolled.
 */
@Composable
@NonRestartableComposable
fun FocusableItemRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) = FocusableItemRow(
    titleContent = {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    },
    subtitleContent = {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.titleMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 8.dp),
        )
    },
    modifier = modifier,
)

@Composable
fun FocusableItemRow(
    titleContent: @Composable () -> Unit,
    subtitleContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val background by animateColorAsState(
        when {
            glass -> if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent
            expressive -> if (focused) MaterialTheme.colorScheme.secondary else Color.Transparent
            focused -> MaterialTheme.colorScheme.border.copy(alpha = .25f)
            else -> Color.Transparent
        },
        animationSpec = if (expressive) expressiveEffectsSpec() else spring(),
        label = "focusableRowBackground",
    )
    val rowShape =
        when {
            glass -> GlassTokens.barItemShape
            expressive -> ExpressiveTokens.cardShape
            else -> RoundedCornerShape(8.dp)
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .padding(start = 8.dp)
                .focusable(interactionSource = interactionSource)
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.03f,
                            pressedScale = 1f,
                        )
                    } else {
                        Modifier
                    },
                ).background(background, shape = rowShape)
                .padding(8.dp),
    ) {
        titleContent.invoke()
        subtitleContent.invoke()
    }
}
