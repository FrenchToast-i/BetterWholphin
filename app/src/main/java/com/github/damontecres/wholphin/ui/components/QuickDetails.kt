package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.QuickDetailsData
import com.github.damontecres.wholphin.preferences.DisplayToggle
import com.github.damontecres.wholphin.ui.dot
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization
import org.jellyfin.sdk.model.DateTime
import kotlin.time.Duration

@Composable
fun QuickDetails(
    details: QuickDetailsData?,
    timeRemaining: Duration?,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
    endsAt: DateTime? = null,
    /**
     * Whether the line may claim when the title finishes.
     *
     * A card that shows its own finish time passes false so that time is not printed twice, a
     * second apart.
     */
    showEndsAt: Boolean = true,
    /**
     * Draw the whole line as one ellipsized text.
     *
     * The default is a Row of separate texts, which is right when the header is as wide as the
     * page. In a fixed-width pane (the glass hero) four unweighted texts each measure to their own
     * width and the last one is simply clipped by the pane's edge: "Ends at 11:20" loses its
     * minutes because the string inside the same sentence was too long.
     */
    oneLine: Boolean = false,
    /**
     * How many lines the [oneLine] form may use before it ellipsizes.
     *
     * An episode's line is longer than a movie's (episode code, date, runtime and finish time),
     * so inside the glass pane's 60% column one line ended at "Ends…". A header that can spare
     * the height passes 2 and lets the line wrap at its separators instead.
     */
    maxLines: Int = 1,
) {
    val enabled = LocalInterfaceCustomization.current.enabledDisplayToggles
    val inlineContentMap = rememberQuickDetailsContentMap(textStyle)
    if (oneLine && isPhoneLayout()) {
        PhoneQuickDetailsText(
            details = details,
            timeRemaining = timeRemaining,
            endsAt = endsAt,
            enabled = enabled,
            showEndsAt = showEndsAt,
            maxLines = maxLines,
            textStyle = textStyle,
            inlineContentMap = inlineContentMap,
            modifier = modifier,
        )
        return
    }
    if (oneLine) {
        Text(
            text = rememberQuickDetailsLine(details, timeRemaining, endsAt, enabled, showEndsAt),
            color = MaterialTheme.colorScheme.onSurface,
            style = textStyle,
            inlineContent = inlineContentMap,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    Row(modifier = modifier) {
        if (details != null) {
            QuickDetailsText(details.basic, Modifier, textStyle, inlineContentMap)
            if (DisplayToggle.OFFICIAL_RATING in enabled) {
                QuickDetailsText(details.officialRating, Modifier, textStyle, inlineContentMap)
            }
            if (DisplayToggle.COMMUNITY_RATING in enabled) {
                QuickDetailsText(details.communityRating, Modifier, textStyle, inlineContentMap)
            }
            if (DisplayToggle.CRITIC_RATING in enabled) {
                QuickDetailsText(details.criticRating, Modifier, textStyle, inlineContentMap)
            }
        }
        if (timeRemaining != null) {
            TimeRemaining(timeRemaining, textStyle = textStyle)
        } else if (endsAt != null && showEndsAt) {
            EndsAt(endsAt, textStyle = textStyle)
        }
    }
}

/**
 * Phone metadata line: each detail is an unbreakable segment and wraps as a whole, with the dot
 * only drawn between two segments on the same line. A line never ends on a dangling separator
 * and a time never splits from its AM/PM. Past [maxLines] the last line ends with an ellipsis.
 */
@Composable
private fun PhoneQuickDetailsText(
    details: QuickDetailsData?,
    timeRemaining: Duration?,
    endsAt: DateTime?,
    enabled: Collection<DisplayToggle>,
    showEndsAt: Boolean,
    maxLines: Int,
    textStyle: TextStyle,
    inlineContentMap: Map<String, InlineTextContent>,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val now by LocalClock.current.now
    val end =
        when {
            !showEndsAt -> null
            timeRemaining != null -> now.plusSeconds(timeRemaining.inWholeSeconds)
            else -> endsAt
        }
    val segments: List<AnnotatedString> =
        remember(details, end, enabled, resources, context) {
            fun afterDots(a: AnnotatedString): String =
                a.text
                    // AnnotatedString.text carries an inline-icon placeholder for the star and
                    // rating badges. Re-appending the icon below would otherwise draw that
                    // placeholder (a diamond box) followed by a second icon. Keep only the
                    // plain rating characters; the icons are appended once below.
                    .filter { it == '\u2022' || it.code in 32..126 }
                    .trimStart { it.isWhitespace() || it == '\u2022' }
                    .trim()
            buildList {
                fun addText(text: String) {
                    if (text.isNotBlank()) add(AnnotatedString(text))
                }
                details?.basic?.text
                    ?.split('\u2022')
                    ?.forEach { addText(it.trim()) }
                if (details != null) {
                    if (DisplayToggle.OFFICIAL_RATING in enabled) {
                        details.officialRating?.let { addText(afterDots(it)) }
                    }
                    if (DisplayToggle.COMMUNITY_RATING in enabled) {
                        details.communityRating?.let {
                            val text = afterDots(it)
                            if (text.isNotBlank()) {
                                add(
                                    buildAnnotatedString {
                                        append(text)
                                        appendInlineContent(id = "star")
                                    },
                                )
                            }
                        }
                    }
                    if (DisplayToggle.CRITIC_RATING in enabled) {
                        details.criticRating?.let {
                            val text = afterDots(it)
                            if (text.isNotBlank()) {
                                val percent = text.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0
                                add(
                                    buildAnnotatedString {
                                        append(text)
                                        appendInlineContent(id = if (percent >= 60) "fresh" else "rotten")
                                    },
                                )
                            }
                        }
                    }
                }
                if (end != null) {
                    addText(resources.getString(R.string.ends_at, formatTime(context, end)))
                }
            }
        }
    if (segments.isEmpty()) return
    val textColor = MaterialTheme.colorScheme.onSurface
    Layout(
        modifier = modifier,
        content = {
            segments.forEachIndexed { index, segment ->
                if (index > 0) {
                    Text(
                        text = "\u00b7",
                        style = textStyle,
                        color = textColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        // The dots run up against the segments without air; the phone meta line
                        // read as one run of text. Give every separator 3dp on each side.
                        modifier = Modifier.padding(horizontal = 3.dp),
                    )
                }
                Text(
                    text = segment,
                    style = textStyle,
                    color = textColor,
                    inlineContent = inlineContentMap,
                    maxLines = 1,
                )
            }
            Text(
                text = "\u2026",
                style = textStyle,
                color = textColor,
                maxLines = 1,
            )
        },
    ) { measurables, constraints ->
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val placeables =
            measurables.map {
                it.measure(Constraints(maxWidth = if (maxWidth == Int.MAX_VALUE) Int.MAX_VALUE else maxWidth))
            }
        val ellipsis = placeables.last()
        val lines = mutableListOf<MutableList<Int>>()
        var currentLine = mutableListOf<Int>()
        var lineWidth = 0
        var overflow = false
        for (i in segments.indices) {
            val segWidth = placeables[i * 2].width
            val sepWidth = if (currentLine.isNotEmpty()) placeables[i * 2 - 1].width else 0
            if (currentLine.isNotEmpty() && lineWidth + sepWidth + segWidth > maxWidth) {
                lines.add(currentLine)
                if (lines.size >= maxLines) {
                    overflow = true
                    break
                }
                currentLine = mutableListOf()
                lineWidth = 0
            }
            lineWidth += (if (currentLine.isNotEmpty()) placeables[i * 2 - 1].width else 0) + segWidth
            currentLine.add(i)
        }
        if (!overflow && currentLine.isNotEmpty()) lines.add(currentLine)
        val placements = mutableListOf<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
        var y = 0
        var lastLineWidth = 0
        var lastLineHeight = 0
        lines.forEach { lineSegs ->
            val height = lineSegs.maxOf { placeables[it * 2].height }
            var x = 0
            lineSegs.forEachIndexed { pos, i ->
                if (pos > 0) {
                    val sep = placeables[i * 2 - 1]
                    placements.add(Triple(sep, x, y + (height - sep.height) / 2))
                    x += sep.width
                }
                val seg = placeables[i * 2]
                placements.add(Triple(seg, x, y + (height - seg.height) / 2))
                x += seg.width
            }
            lastLineWidth = x
            lastLineHeight = height
            y += height
        }
        if (overflow) {
            val lastY = (y - lastLineHeight).coerceAtLeast(0)
            val ex = (lastLineWidth + 2).coerceAtMost((maxWidth - ellipsis.width).coerceAtLeast(0))
            placements.add(Triple(ellipsis, ex, lastY + (lastLineHeight - ellipsis.height) / 2))
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placements.maxOfOrNull { it.first.width + it.second } ?: 0
        layout(width, y.coerceAtLeast(0)) {
            placements.forEach { (placeable, px, py) -> placeable.placeRelative(px, py) }
        }
    }
}

/**
 * Every detail as one string, in the order the Row would draw them.
 *
 * Concatenating the parts (rather than re-deriving them) keeps the rating icons: each part is an
 * [AnnotatedString] carrying its own inline content, and `plus` carries the placeholders and
 * their ranges across.
 */
@Composable
private fun rememberQuickDetailsLine(
    details: QuickDetailsData?,
    timeRemaining: Duration?,
    endsAt: DateTime?,
    enabled: Collection<DisplayToggle>,
    showEndsAt: Boolean = true,
): AnnotatedString {
    val resources = LocalResources.current
    val context = LocalContext.current
    val now by LocalClock.current.now
    val end =
        when {
            !showEndsAt -> null
            timeRemaining != null -> now.plusSeconds(timeRemaining.inWholeSeconds)
            else -> endsAt
        }
    return remember(details, end, enabled, resources, context) {
        var line = details?.basic ?: AnnotatedString("")
        if (details != null) {
            if (DisplayToggle.OFFICIAL_RATING in enabled) details.officialRating?.let { line += it }
            if (DisplayToggle.COMMUNITY_RATING in enabled) details.communityRating?.let { line += it }
            if (DisplayToggle.CRITIC_RATING in enabled) details.criticRating?.let { line += it }
        }
        if (end != null) {
            line +=
                buildAnnotatedString {
                    dot()
                    append(resources.getString(R.string.ends_at, formatTime(context, end)))
                }
        }
        line
    }
}

@NonRestartableComposable
@Composable
fun QuickDetailsText(
    str: AnnotatedString?,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
    inlineContentMap: Map<String, InlineTextContent> = rememberQuickDetailsContentMap(textStyle),
) = str?.let {
    Text(
        text = str,
        color = MaterialTheme.colorScheme.onSurface,
        style = textStyle,
        inlineContent = inlineContentMap,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
fun rememberQuickDetailsContentMap(textStyle: TextStyle = MaterialTheme.typography.titleSmall) =
    remember(textStyle) {
        mapOf(
            "star" to
                InlineTextContent(
                    Placeholder(
                        textStyle.fontSize,
                        textStyle.fontSize,
                        PlaceholderVerticalAlign.TextCenter,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        tint = FilledStarColor,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            "rotten" to
                InlineTextContent(
                    Placeholder(
                        textStyle.fontSize,
                        textStyle.fontSize,
                        PlaceholderVerticalAlign.TextCenter,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_rotten_tomatoes_rotten),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        tint = Color.Unspecified,
                    )
                },
            "fresh" to
                InlineTextContent(
                    Placeholder(
                        textStyle.fontSize,
                        textStyle.fontSize,
                        PlaceholderVerticalAlign.TextCenter,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_rotten_tomatoes_fresh),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        tint = Color.Unspecified,
                    )
                },
        )
    }

@Composable
fun TimeRemaining(
    remaining: Duration,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val now by LocalClock.current.now
    EndsAt(
        endsAt = now.plusSeconds(remaining.inWholeSeconds),
        modifier = modifier,
        textStyle = textStyle,
    )
}

@Composable
fun EndsAt(
    endsAt: DateTime,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val remainingStr =
        remember(endsAt, resources, context) {
            val endTimeStr = formatTime(context, endsAt)
            buildAnnotatedString {
                dot()
                append(resources.getString(R.string.ends_at, endTimeStr))
            }
        }
    Text(
        text = remainingStr,
        style = textStyle,
        maxLines = 1,
        modifier = modifier,
    )
}
