package com.github.damontecres.wholphin.ui.detail.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import kotlin.math.abs
import org.jellyfin.sdk.model.api.LyricDto
import org.jellyfin.sdk.model.api.LyricLine

/**
 * The lyric sheet: the line being sung, held in the middle of the pane, everything else fading
 * away above and below it.
 *
 * This is not a list. A list of lyric rows invites a D-pad into a poem nobody wants to navigate,
 * and a focused row with a fill behind it reads as a menu. The sheet is one column that moves: the
 * current line's centre is animated to the visual centre, the lines around it shrink and dim with
 * their distance from it, and the whole band is faded at both ends by a gradient mask so there is
 * no edge to the poem. Nothing on this screen takes focus, which is why the remote stays with the
 * player.
 *
 * The line being sung is the only one in the accent the theme gives lyrics (white on glass, the
 * theme's boundary colour otherwise); the line just after it is a step brighter than the rest, so
 * a singer can read ahead without losing the middle.
 */
@Composable
fun LyricsContent(
    lyrics: LyricDto?,
    currentLyricPosition: Int?,
    modifier: Modifier = Modifier,
    /** Pane height, so the gradient mask knows where its fade starts. */
    maskHeight: Dp = 360.dp,
    /** True when the sheet sits on a glass panel and must not paint its own backdrop. */
    glass: Boolean = LocalLiquidGlass.current,
) {
    val lines = lyrics?.lyrics.orEmpty()
    if (lines.isEmpty()) return

    val timed = LyricScroller.hasTiming(lyrics)
    // The current line only exists on a timed sheet; an untimed one draws whole and dim, because
    // there is nothing to follow.
    val current = if (timed) currentLyricPosition else null
    val lineHeight = 62.dp
    val anchor = remember(lines, current) { lyricAnchor(lines, current, lineHeight) }

    BoxWithConstraints(
        modifier =
            modifier
                .clipToBounds()
                .then(if (glass) Modifier else Modifier.background(Color.Black.copy(alpha = 0.22f))),
    ) {
        val paneHeight = maxHeight
        val centre = (paneHeight - lineHeight).value / 2f
        // One suspension per line change, not a layout per frame: the sheet glides to the next
        // line and rests, which is how a singer's eye wants it.
        val origin = remember { Animatable(0f) }

        LaunchedEffect(anchor) {
            origin.animateTo(
                targetValue = anchor,
                animationSpec = tween(durationMillis = if (current == null) 300 else 520),
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        translationY = centre - origin.value.coerceAtLeast(0f)
                    },
        ) {
            lines.forEachIndexed { index, line ->
                LyricRow(
                    line = line,
                    index = index,
                    current = current,
                    lineHeight = lineHeight,
                    glass = glass,
                )
            }
        }

        // The fade at both ends. Drawn as two bands of the pane's own backdrop rather than a
        // shader: over glass a shader cannot sample the layer anyway, and a black-to-clear band
        // over a dark room reads as depth, not as a painted rectangle.
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(maskHeight.coerceAtMost(paneHeight / 2))
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Black.copy(alpha = if (glass) 0.42f else 0.62f),
                                    Color.Transparent,
                                ),
                        ),
                    ),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(maskHeight.coerceAtMost(paneHeight / 2))
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = if (glass) 0.42f else 0.62f),
                                ),
                        ),
                    ),
        )
        // A quiet name for the panel, so the sheet reads as lyrics and not as a transcript.
        if (timed) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .width(18.dp)
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(1.dp)),
            )
        }
    }
}

/**
 * One line of the sheet.
 *
 * Its size and brightness are a function of the distance from the current line: the current line
 * is full size and full colour, the next two lines are readable, and everything further away is
 * the haze that makes the middle obvious.
 */
@Composable
private fun LyricRow(
    line: LyricLine,
    index: Int,
    current: Int?,
    lineHeight: Dp,
    glass: Boolean,
) {
    val distance = if (current == null) Int.MAX_VALUE else abs(index - current)
    val isCurrent = current == index
    val ahead = current != null && index == current + 1
    val (size, alpha) =
        when {
            isCurrent -> 1f to 1f
            ahead -> 0.84f to 0.78f
            current == null -> 0.92f to if (glass) 0.74f else 0.82f
            distance == 2 -> 0.78f to 0.42f
            distance == 3 -> 0.72f to 0.24f
            else -> 0.66f to 0.12f
        }
    val colour =
        when {
            isCurrent -> Color.White
            current == null -> Color.White.copy(alpha = alpha)
            glass -> Color.White.copy(alpha = alpha)
            else -> Color.White.copy(alpha = alpha)
        }
    val style =
        if (glass) {
            GlassType.subtitle.copy(
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            )
        } else {
            MaterialTheme.typography.headlineSmall.copy(
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            )
        }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(lineHeight)
                .graphicsLayer {
                    scaleX = 0.86f + 0.14f * size
                    scaleY = 0.86f + 0.14f * size
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    this.alpha = if (distance > 6 && current != null) 0f else 1f
                },
    ) {
        if (LyricScroller.isBreak(line)) {
            // A breath between verses, drawn as a small mark rather than as a gap.
            Box(
                Modifier
                    .padding(start = 14.dp)
                    .width(10.dp)
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(50)),
            )
        } else {
            Text(
                text = line.text.trim(),
                style = style,
                color = colour,
                textAlign = TextAlign.Start,
                maxLines = 3,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

/**
 * Where the sheet must sit for [current] to be centred.
 *
 * Pure, so the glide can be tested without a composition: every line is [lineHeight] tall, so the
 * origin is simply the current line's top edge, or zero before the first line has come.
 */
internal fun lyricAnchor(
    lines: List<LyricLine>,
    current: Int?,
    lineHeight: Dp,
): Float {
    if (current == null || current <= 0) return 0f
    return current.toFloat() * lineHeight.value
}
