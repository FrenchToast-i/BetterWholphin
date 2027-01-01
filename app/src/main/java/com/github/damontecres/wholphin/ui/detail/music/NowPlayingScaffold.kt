package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.services.StarNowPlaying
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import java.util.Locale

/**
 * The parts of the now-playing page that are material rather than behaviour: the title block, the
 * album cover on its plinth, the lyric sheet's pane, the progress rule, the transport strip and
 * the season's line.
 *
 * They live together so the page's layout reads as an arrangement and this file as the furniture.
 * Every piece is stated in the app's own glass tokens: a now-playing screen made of stock
 * Material cards would be the one page in the app that looked like a different app.
 *
 * Clocks here are plain milliseconds, not `kotlin.time.Duration`: the page hands the deck raw
 * numbers from the player, and a conversion at every boundary is one more place for two clocks to
 * disagree.
 */

/** A short, quiet uppercase label: what the block below it is. A blank one draws nothing. */
@Composable
internal fun MusicKicker(
    text: String,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    val expressive = LocalMaterialExpressive.current
    Text(
        text = text.uppercase(),
        style = if (expressive) MaterialTheme.typography.labelLarge else GlassType.sectionLabel,
        color = if (expressive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * The song, held beside the artwork rather than in a pane.
 *
 * The artist is over the title, the album under it: at ten feet the eye should find the song
 * before the controls, and a pane beside it only reads as one object if the copy carries the
 * same weight.
 */
@Composable
internal fun TrackHeading(
    current: AudioItem?,
    modifier: Modifier = Modifier,
    radio: StarNowPlaying? = null,
    unavailable: Boolean = false,
) {
    val expressive = LocalMaterialExpressive.current
    if (current?.isRadio == true) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier,
        ) {
            Text(
                text =
                    radio?.nowPlayingLine
                        ?: if (unavailable) {
                            stringResource(R.string.star_radio_stream_unavailable)
                        } else {
                            stringResource(R.string.star_radio_live)
                        },
                style = if (expressive) MaterialTheme.typography.titleMedium else GlassType.tab,
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // The feed still answers while the audio stream is down, so the live line stays;
            // the unavailable note is said under it instead of being hidden by the line.
            if (radio != null && unavailable) {
                Text(
                    text = stringResource(R.string.star_radio_stream_unavailable),
                    style = if (expressive) MaterialTheme.typography.bodySmall else GlassType.meta,
                    color = Color.White.copy(alpha = 0.66f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = current.title.orEmpty(),
                style = if (expressive) MaterialTheme.typography.headlineMedium else GlassType.hero.copy(color = Color.White),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        if (current?.artistNames != null) {
            Text(
                text = current.artistNames,
                style = if (expressive) MaterialTheme.typography.titleMedium else GlassType.tab,
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = current?.title.orEmpty(),
            style = if (expressive) MaterialTheme.typography.headlineMedium else GlassType.hero.copy(color = Color.White),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (current?.albumTitle != null) {
            Text(
                text = current.albumTitle,
                style = if (expressive) MaterialTheme.typography.bodyMedium else GlassType.meta,
                color = Color.White.copy(alpha = 0.66f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The album cover, lit like a record on a shelf.
 *
 * A drop shadow and a thin bright edge, not a glass pane: artwork has its own colours, and the
 * cover is the one object on this page that should look like a physical thing in the room.
 */
@Composable
internal fun AlbumCover(
    current: AudioItem?,
    modifier: Modifier = Modifier,
    size: Dp = 260.dp,
) {
    val coverShape = if (LocalMaterialExpressive.current) ExpressiveTokens.panelShape else RoundedCornerShape(10.dp)
    Box(
        modifier =
            modifier
                .size(size)
                .shadow(elevation = 28.dp, shape = coverShape)
                .clip(coverShape)
                .background(Color.Black.copy(alpha = 0.4f)),
    ) {
        AsyncImage(
            contentDescription = null,
            model = current?.imageUrl,
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(coverShape),
        )
        // The light along the top edge of a printed sleeve.
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                    ),
                ),
        )
    }
}

/** The lyric sheet inside the page's own glass. */
@Composable
internal fun LyricsPane(
    lyrics: LyricSheet?,
    currentLyricPosition: Int?,
    positionMs: Long?,
    modifier: Modifier = Modifier,
) {
    if (LocalLiquidGlass.current) {
        GlassPanel(
            modifier = modifier,
            scrim = 1f,
            shape = RoundedCornerShape(GlassTokens.panelRadius),
        ) {
            LyricsContent(
                lyrics = lyrics,
                currentLyricPosition = currentLyricPosition,
                positionMs = positionMs,
                glass = true,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
            )
        }
    } else {
        val expressive = LocalMaterialExpressive.current
        val paneShape = if (expressive) ExpressiveTokens.panelShape else RoundedCornerShape(GlassTokens.panelRadius)
        Box(
            modifier =
                modifier
                    .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.97f) else Modifier)
                    .clip(paneShape)
                    .background(
                        if (expressive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            Color.Black.copy(alpha = 0.30f)
                        },
                    ),
        ) {
            // `glass = false` tells the sheet it is on a flat, dark pane: its end fades then only
            // have to cover the sheet, not a bright glass edge.
            LyricsContent(
                lyrics = lyrics,
                currentLyricPosition = currentLyricPosition,
                positionMs = positionMs,
                glass = false,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
            )
        }
    }
}

/**
 * The transport under the cover: the three keys a listener makes, and the clock.
 *
 * A capsule, not a full-width bar: a music page is a record sleeve with three buttons under it.
 * Play/pause is the largest key because it is the only press most viewers ever make.
 */
@Composable
internal fun TransportStrip(
    playing: Boolean,
    positionMs: Long?,
    durationMs: Long?,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    /** False on live radio: a single stream has nothing to skip to, so the two keys are left out. */
    showSkip: Boolean = true,
) {
    // The app's own Font Awesome strings, read here so the glyphs cannot drift from the bar's.
    val glyphPrevious = stringResource(R.string.fa_angle_left)
    val glyphNext = stringResource(R.string.fa_angle_right)
    val glyphPlay = stringResource(R.string.fa_play)
    val glyphPause = stringResource(R.string.fa_pause)
    val expressive = LocalMaterialExpressive.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.96f, delayMillis = 80) else Modifier)
                .then(
                    if (LocalLiquidGlass.current) {
                        Modifier.glassSurface(
                            shape = RoundedCornerShape(percent = 50),
                            tint = GlassTokens.playerTint,
                            elevation = GlassTokens.islandElevation,
                            scrim = 0.35f,
                        )
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(
                                if (expressive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    Color.Black.copy(alpha = 0.38f)
                                },
                            )
                    },
                ).padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        if (showSkip) {
            TransportKey(glyph = glyphPrevious, enabled = canSkipPrevious, onClick = onPrevious)
        }
        TransportKey(
            glyph = if (playing) glyphPause else glyphPlay,
            enabled = true,
            large = true,
            onClick = onPlayPause,
        )
        if (showSkip) {
            TransportKey(glyph = glyphNext, enabled = canSkipNext, onClick = onNext)
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = positionMs?.let(::musicClock) ?: "",
                    style = GlassType.meta,
                    color = Color.White.copy(alpha = 0.82f),
                )
                Text(
                    text = durationMs?.let { "/ ${musicClock(it)}" } ?: "",
                    style = GlassType.meta,
                    color = Color.White.copy(alpha = 0.45f),
                )
            }
            TrackProgressRule(
                progress = musicProgress(positionMs, durationMs),
                modifier = Modifier.width(92.dp),
            )
        }
    }
}

/**
 * One key of the transport.
 *
 * The disc is drawn by `Button` (a smoked fill, white on focus); the mark over it is a Font
 * Awesome glyph, so the three keys match the bar's shuffle and the app's other marks instead of
 * mixing two icon sets on one page. The glyph's ink is decided here, from the same focus state,
 * so an idle white mark never lands on the white focus fill.
 */
@Composable
internal fun TransportKey(
    glyph: String,
    enabled: Boolean,
    onClick: () -> Unit,
    large: Boolean = false,
) {
    val size = if (large) 54.dp else 40.dp
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val idleFill =
        if (expressive) {
            if (large) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        } else {
            if (large) Color.White.copy(alpha = 0.94f) else Color.White.copy(alpha = 0.12f)
        }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val ink =
        when {
            !enabled -> if (expressive) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.22f)
            focused -> if (expressive) MaterialTheme.colorScheme.onPrimary else Color.Black
            large -> if (expressive) MaterialTheme.colorScheme.onPrimary else Color.Black
            else -> Color.White
        }
    if (glass) {
        com.github.damontecres.wholphin.ui.components.Button(
            onClick = onClick,
            enabled = enabled,
            glassProminent = large,
            glassFilled = !large,
            contentPadding = PaddingValues(0.dp),
            contentHeight = size,
            interactionSource = interactionSource,
            modifier =
                Modifier
                    .focusProperties { canFocus = enabled }
                    .height(size)
                    .width(size),
        ) {
            TransportGlyph(
                glyph = glyph,
                fontSize = if (large) 22.sp else 16.sp,
                ink =
                    when {
                        !enabled ->
                            if (large) {
                                Color.Black.copy(alpha = 0.45f)
                            } else {
                                Color.White.copy(alpha = 0.38f)
                            }
                        large || focused -> Color.Black
                        else -> Color.White
                    },
            )
        }
        return
    }
    androidx.tv.material3.Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = ButtonDefaults.shape(RoundedCornerShape(percent = 50)),
        colors =
            ButtonDefaults.colors(
                containerColor = idleFill,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                focusedContainerColor = if (expressive) MaterialTheme.colorScheme.primary else if (large) Color.White else idleFill,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                pressedContainerColor = if (expressive) MaterialTheme.colorScheme.primaryContainer else Color.White,
                pressedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                disabledContainerColor = idleFill,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ),
        scale =
            if (expressive) {
                ButtonDefaults.scale(1f, 1f, 1f, 1f, 1f)
            } else {
                ButtonDefaults.scale()
            },
        contentPadding = PaddingValues(0.dp),
        modifier =
            Modifier
                .focusProperties { canFocus = enabled }
                .height(size)
                .width(size)
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.08f,
                            pressedScale = 0.94f,
                        )
                    } else {
                        Modifier
                    },
                ),
    ) {
        TransportGlyph(
            glyph = glyph,
            fontSize = if (large) 22.sp else 16.sp,
            ink = ink,
        )
    }
}

/** A Font Awesome mark, drawn as type. */
@Composable
internal fun TransportGlyph(
    glyph: String,
    fontSize: TextUnit,
    ink: Color = Color.White,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(
            text = glyph,
            fontFamily = FontAwesome,
            fontSize = fontSize,
            color = ink,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The hairline rule under a timecode: where the song is, in the theme's brass.
 *
 * A whisper, not the video player's chunky seek bar. The numbers beside it do the talking; the
 * rule is what makes the page feel live when the scene behind it is still.
 */
@Composable
internal fun TrackProgressRule(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val fraction = progress.coerceIn(0f, 1f)
    val expressive = LocalMaterialExpressive.current
    val animatedFraction by
        animateFloatAsState(
            targetValue = fraction,
            animationSpec =
                if (expressive) {
                    expressiveEffectsSpec()
                } else {
                    androidx.compose.animation.core.snap()
                },
            label = "trackProgressRule",
        )
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(if (expressive) 5.dp else 3.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (expressive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                    } else {
                        Color.White.copy(alpha = 0.16f)
                    },
                ),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animatedFraction)
                .fillMaxHeight()
                .background(
                    if (expressive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    RoundedCornerShape(50),
                ),
        )
    }
}

/**
 * The season's line beside the cover, in the Christmas theme.
 *
 * Gold, the smallest type on the page: the room's light catches the countdown and then the eye
 * moves on to the song. It is not a heading, so it is not raised to one.
 */
@Composable
internal fun SeasonCaption(
    text: String,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = GlassType.sectionLabel,
        color = MaterialTheme.colorScheme.secondary,
        maxLines = 1,
        modifier = modifier,
    )
}

/** "3:07": the clock a listener reads, shared by every clock on the page. */
internal fun musicClock(milliseconds: Long): String {
    val total = (milliseconds / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

/** Where the rule is filled: nothing when the length is unknown. */
internal fun musicProgress(
    positionMs: Long?,
    durationMs: Long?,
): Float =
    if (positionMs != null && durationMs != null && durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
