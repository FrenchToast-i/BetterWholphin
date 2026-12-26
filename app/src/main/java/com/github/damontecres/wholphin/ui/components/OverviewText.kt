package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.playOnClickSound
import com.github.damontecres.wholphin.ui.playSoundOnFocus

/**
 * Show the overview text for an item. Uses a fixed size and allows for clicking.
 */
@Composable
fun OverviewText(
    overview: String,
    maxLines: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    textBoxHeight: Dp = maxLines * 20.dp,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    // Half the library's descriptions are several paragraphs separated by blank lines. Those
    // breaks count against maxLines, and when the limit lands on one Compose paints the overflow
    // ellipsis alone on the next line. A preview is one block of copy, so collapse the breaks;
    // the full description still opens from the click.
    val preview = remember(overview) { overview.replace(Regex("\\s+"), " ").trim() }
    val phone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    // Compose's own ellipsis fills the last line to the pixel and cuts a word in half. On a phone
    // the preview ends at the last whole word instead: measure first, then pin the text to that
    // word boundary and draw the ellipsis after it.
    var phoneText by remember(overview, maxLines) { mutableStateOf<String?>(null) }
    val shownText = phoneText ?: preview
    val isFocused = interactionSource.collectIsFocusedAsState().value
    val expressive = LocalMaterialExpressive.current
    val bgColor by
        animateColorAsState(
            targetValue =
                if (isFocused) {
                    if (expressive) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = .4f)
                    }
                } else {
                    Color.Unspecified
                },
            animationSpec = if (expressive) expressiveEffectsSpec() else androidx.compose.animation.core.snap(),
            label = "overviewTextFocus",
        )
    Box(
        modifier =
            modifier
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
                ).background(bgColor, shape = if (expressive) ExpressiveTokens.cardShape else RoundedCornerShape(8.dp))
                .playSoundOnFocus(true)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                ) {
                    playOnClickSound(context)
                    onClick.invoke()
                },
    ) {
        Text(
            text = shownText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = if (phone) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { layout: TextLayoutResult ->
                if (phone && phoneText == null && layout.hasVisualOverflow && maxLines > 0) {
                    val end = layout.getLineEnd(maxLines - 1, visibleEnd = true).coerceIn(0, preview.length)
                    val space = preview.lastIndexOf(' ', (end - 1).coerceAtLeast(0))
                    val cut = if (space > 0) space else end
                    val trimmed = preview.substring(0, cut).trimEnd().trimEnd(',', '.', ';', ':')
                    phoneText = if (trimmed.isNotEmpty()) "$trimmed\u2026" else preview
                }
            },
            modifier =
                Modifier
                    .padding(8.dp)
                    .height(textBoxHeight),
        )
    }
}
