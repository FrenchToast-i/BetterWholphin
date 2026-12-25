package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import kotlin.math.abs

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
 *
 * On a word-timed lyric (TTML through the ArchiveTune Lyrics plugin) the current line is drawn as
 * two inks: the words already sung in white, the words still to come dimmed in place, so the fill
 * moves along the words instead of jumping a whole line at a time.
 */
@Composable
internal fun LyricsContent(
    lyrics: LyricSheet?,
    currentLyricPosition: Int?,
    positionMs: Long?,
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
    // The offset moves the whole sheet against the song's clock. A positive offset means the
    // file's times are late, so the sheet is read that much earlier.
    // `WordHighlight` compares with the cues' own unit, so the page's milliseconds and the file's
    // millisecond offset are moved to ticks here, once, by `LyricClock`.
    val sheetPosition = positionMs?.plus(lyrics?.offsetMs ?: 0L)?.let { LyricsParse.msToTicks(it) }
    val fill =
        remember(lines, current, sheetPosition) {
            if (current != null && current in lines.indices) {
                WordHighlight.fill(lines[current].cues, lines[current].text.length, sheetPosition)
            } else {
                null
            }
        }
    val lineHeight = 62.dp
    val density = LocalDensity.current
    // The sheet moves in pixels, not in dp numbers: `graphicsLayer.translationY` is pixels,
    // so a dp value used raw moved half as far as the lines on a 2.0-density television and the
    // current line drifted off the bottom of the pane after a few lines.
    val anchor = remember(lines, current, lineHeight, density) { with(density) { lyricAnchor(lines, current, lineHeight).toPx() } }
    val expressive = LocalMaterialExpressive.current
    val reduceMotion = LocalReduceMotion.current

    BoxWithConstraints(
        modifier =
            modifier
                .clipToBounds()
                .then(
                    if (glass) {
                        Modifier
                    } else {
                        Modifier.background(
                            if (expressive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                Color.Black.copy(alpha = 0.22f)
                            },
                        )
                    },
                ),
    ) {
        val paneHeight = maxHeight
        if (!timed) {
            // An untimed sheet is a poem, not a karaoke track: show the whole block from the top
            // so the reader sees every line from the start, with no anchor scroll to lock the
            // sheet at its first line's centre and no fade bands eating the first and last lines.
            Column(
                verticalArrangement = Arrangement.spacedBy(0.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 10.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                ) {
                    lines.forEachIndexed { index, line ->
                        LyricRow(
                            line = line,
                            index = index,
                            current = null,
                            lineHeight = lineHeight,
                            glass = glass,
                            fill = null,
                        )
                    }
                }
            }
        } else {
        val centrePx = with(density) { ((paneHeight - lineHeight) / 2).toPx() }
        // One suspension per line change, not a layout per frame: the sheet glides to the next
        // line and rests, which is how a singer's eye wants it.
        val origin = remember { Animatable(0f) }
        val scrollSpec =
            if (expressive) {
                expressiveSpatialSpec<Float>()
            } else {
                tween(durationMillis = if (current == null) 300 else 520)
            }

        LaunchedEffect(anchor, reduceMotion) {
            if (reduceMotion) {
                // Reduced motion snaps to the current line instead of gliding the sheet.
                origin.snapTo(anchor)
            } else {
                origin.animateTo(
                    targetValue = anchor,
                    animationSpec = scrollSpec,
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    // The column holds the whole sheet, not only the lines that fit the pane:
                    // measured against the pane's bounded height, rows below the viewport were
                    // collapsed to zero height and the current line vanished after row 7.
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        translationY = centrePx - origin.value.coerceAtLeast(0f)
                    },
        ) {
            lines.forEachIndexed { index, line ->
                LyricRow(
                    line = line,
                    index = index,
                    current = current,
                    lineHeight = lineHeight,
                    glass = glass,
                    fill = if (index == current) fill else null,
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
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .width(if (expressive) 22.dp else 18.dp)
                    .height(if (expressive) 4.dp else 2.dp)
                    .background(
                        if (expressive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            Color.White.copy(alpha = 0.28f)
                        },
                        if (expressive) ExpressiveTokens.pillShape else RoundedCornerShape(1.dp),
                    ),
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
 *
 * [fill] gives the current line's word-timed three inks: already sung stays white, the word
 * being sung now stands out in warm gold and bold, and the words still to come wait dimmed in
 * place. One text with spans, so no word moves as the highlight passes it.
 */
@Composable
private fun LyricRow(
    line: LyricSheetLine,
    index: Int,
    current: Int?,
    lineHeight: Dp,
    glass: Boolean,
    fill: WordFill?,
) {
    val expressive = LocalMaterialExpressive.current
    val reduceMotion = LocalReduceMotion.current
    val distance = if (current == null) Int.MAX_VALUE else abs(index - current)
    val isCurrent = current == index
    val ahead = current != null && index == current + 1
    val (size, alpha) =
        when {
            isCurrent -> 1f to 1f
            ahead -> 0.84f to 0.78f
            current == null -> 0.94f to if (glass) 0.92f else 0.94f
            distance == 2 -> 0.78f to 0.42f
            distance == 3 -> 0.72f to 0.24f
            else -> 0.66f to 0.12f
        }
    val animatedSize by
        animateFloatAsState(
            targetValue = size,
            animationSpec =
                if (expressive && !reduceMotion) {
                    expressiveSpatialSpec()
                } else {
                    androidx.compose.animation.core.snap()
                },
            label = "lyricLineSize",
        )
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
                    scaleX = 0.86f + 0.14f * animatedSize
                    scaleY = 0.86f + 0.14f * animatedSize
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    this.alpha = if (distance > 6 && current != null) 0f else 1f
                },
    ) {
        when {
            LyricScroller.isBreak(line) -> {
                // A breath between verses, drawn as a small mark rather than as a gap.
                Box(
                    Modifier
                        .padding(start = 14.dp)
                        .width(if (expressive) 14.dp else 10.dp)
                        .height(if (expressive) 4.dp else 3.dp)
                        .background(
                            if (expressive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                Color.White.copy(alpha = 0.22f)
                            },
                            RoundedCornerShape(50),
                        ),
                )
            }

            isCurrent && fill != null && (fill.currentStart != null || fill.sungEnd < line.text.length) -> {
                // Word-timed: sung white, current word warm gold and bold, waiting dimmed in place.
                val text = line.text.trimEnd()
                val sungEnd = fill.sungEnd.coerceIn(0, text.length)
                val curStart = fill.currentStart?.coerceIn(0, text.length)
                val curEnd = fill.currentEnd?.coerceIn(curStart ?: 0, text.length)
                Text(
                    text =
                        buildAnnotatedString {
                            if (curStart != null && curEnd != null && curEnd > curStart) {
                                if (curStart > 0) {
                                    withStyle(SpanStyle(color = Color.White)) {
                                        append(text.substring(0, curStart))
                                    }
                                }
                                withStyle(
                                    SpanStyle(
                                        color = Color(0xFFFFE082),
                                        fontWeight = FontWeight.Bold,
                                    ),
                                ) {
                                    append(text.substring(curStart, curEnd))
                                }
                                if (curEnd < text.length) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.32f))) {
                                        append(text.substring(curEnd))
                                    }
                                }
                            } else {
                                if (sungEnd > 0) {
                                    withStyle(SpanStyle(color = Color.White)) {
                                        append(text.substring(0, sungEnd))
                                    }
                                }
                                if (sungEnd < text.length) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.32f))) {
                                        append(text.substring(sungEnd))
                                    }
                                }
                            }
                        },
                    style = style,
                    color = Color.White,
                    maxLines = 3,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }

            else -> {
                Text(
                    text = line.text.trim(),
                    style = style,
                    color = Color.White.copy(alpha = alpha),
                    maxLines = 3,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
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
    lines: List<LyricSheetLine>,
    current: Int?,
    lineHeight: Dp,
): Dp {
    if (current == null || current <= 0) return 0.dp
    return lineHeight * current
}
