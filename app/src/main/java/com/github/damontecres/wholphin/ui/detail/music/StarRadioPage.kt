package com.github.damontecres.wholphin.ui.detail.music

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.services.StarRadioConfig
import com.github.damontecres.wholphin.services.StarRadioService
import com.github.damontecres.wholphin.services.StarRadioState
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardScale
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.components.Button as WholphinButton
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class StarRadioViewModel
    @Inject
    constructor(
        private val starRadioService: StarRadioService,
        private val musicService: MusicService,
        private val navigationManager: NavigationManager,
    ) : ViewModel() {
        val radioState = starRadioService.state
        val musicState = musicService.state
        private var acquired = false

        fun onVisible() {
            if (!acquired) {
                acquired = true
                starRadioService.acquire()
            }
        }

        fun onHidden() {
            if (acquired) {
                acquired = false
                starRadioService.release()
            }
        }

        override fun onCleared() {
            onHidden()
            super.onCleared()
        }

        /** Start the station (unless it is already playing) and open Now Playing. */
        fun play() {
            viewModelScope.launchDefault {
                val music = musicState.value
                if (!(music.isRadio && music.status == NowPlayingStatus.PLAYING)) {
                    musicService.playRadio()
                }
                navigationManager.navigateTo(Destination.NowPlaying)
            }
        }
    }

/** The Star 102.5 station screen, reachable from the Music section and the Home Music row. */
@Composable
fun StarRadioPage(
    modifier: Modifier = Modifier,
    viewModel: StarRadioViewModel = hiltViewModel(),
) {
    val radio by viewModel.radioState.collectAsState()
    val music by viewModel.musicState.collectAsState()
    LifecycleResumeEffect(Unit) {
        viewModel.onVisible()
        onPauseOrDispose { viewModel.onHidden() }
    }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(8) {
            if (runCatching { playFocus.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(50)
        }
    }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        StarRadioStationPanel(
            radioState = radio,
            streamUnavailable = music.isRadio && music.radioUnavailable,
            playing = music.isRadio && music.status == NowPlayingStatus.PLAYING,
            onPlay = viewModel::play,
            focusRequester = playFocus,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
        )
    }
}

/**
 * The station's entry in the Music library's Recommended tab: the same station panel, compact,
 * with the live now-playing line and a Play button.
 */
@Composable
fun StarRadioMusicEntry(
    modifier: Modifier = Modifier,
    viewModel: StarRadioViewModel = hiltViewModel(),
) {
    val radio by viewModel.radioState.collectAsState()
    val music by viewModel.musicState.collectAsState()
    LifecycleResumeEffect(Unit) {
        viewModel.onVisible()
        onPauseOrDispose { viewModel.onHidden() }
    }
    val playFocus = remember { FocusRequester() }
    StarRadioStationPanel(
        radioState = radio,
        streamUnavailable = music.isRadio && music.radioUnavailable,
        playing = music.isRadio && music.status == NowPlayingStatus.PLAYING,
        onPlay = viewModel::play,
        focusRequester = playFocus,
        compact = true,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun StarRadioStationPanel(
    radioState: StarRadioState,
    streamUnavailable: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    val stationName = stringResource(R.string.star_radio_name)
    val nowLine =
        radioState.nowPlaying?.nowPlayingLine
            ?: if (radioState.reachable == false) {
                stringResource(R.string.star_radio_info_unavailable)
            } else {
                stringResource(R.string.star_radio_live)
            }
    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 28.dp),
            modifier = Modifier.padding(if (compact) 16.dp else 28.dp),
        ) {
            StarRadioLogo(
                width = if (compact) 132.dp else 240.dp,
                height = if (compact) 40.dp else 68.dp,
                corner = if (compact) 10.dp else 14.dp,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                MusicKicker(stringResource(R.string.star_radio_kicker))
                Text(
                    text = stationName,
                    style =
                        when {
                            glass && compact -> GlassType.rowTitle
                            glass -> GlassType.pageTitle
                            expressive && compact -> MaterialTheme.typography.titleLarge
                            expressive -> MaterialTheme.typography.headlineMedium
                            else -> MaterialTheme.typography.headlineMedium
                        }.copy(color = ink, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = nowLine,
                    style =
                        if (glass) {
                            if (compact) GlassType.chip else GlassType.tab
                        } else {
                            MaterialTheme.typography.bodyMedium
                        }.copy(color = ink.copy(alpha = 0.80f)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (streamUnavailable) {
                    Text(
                        text = stringResource(R.string.star_radio_stream_unavailable),
                        style = if (glass) GlassType.meta else MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.66f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            WholphinButton(
                onClick = onPlay,
                glassProminent = glass,
                modifier =
                    Modifier.then(
                        if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                    ),
            ) {
                Text(
                    text = stringResource(if (playing) R.string.star_radio_playing else R.string.play),
                    color = if (glass) Color.Black else MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
    if (glass) {
        GlassPanel(
            modifier = modifier,
            scrim = 1f,
            shape = RoundedCornerShape(com.github.damontecres.wholphin.ui.theme.GlassTokens.panelRadius),
        ) {
            content()
        }
    } else {
        Box(
            modifier =
                modifier
                    .clip(if (expressive) ExpressiveTokens.panelShape else RoundedCornerShape(18.dp))
                    .background(
                        if (expressive) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
                        },
                    ),
        ) {
            content()
        }
    }
}

/**
 * The station logo on a plate.
 *
 * The server serves a wide wordmark (2092 x 387), not a square icon: fitted into a square tile it
 * shrinks to a smudge at ten feet. The plate keeps the banner's proportions so the name reads on
 * the station card, the station page and the Home row card alike.
 */
@Composable
internal fun StarRadioLogo(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    val glass = LocalLiquidGlass.current
    AsyncImage(
        model = StarRadioConfig.iconUrl(),
        contentDescription = stringResource(R.string.star_radio_name),
        contentScale = ContentScale.Fit,
        modifier =
            modifier
                .width(width)
                .height(height)
                .clip(RoundedCornerShape(corner))
                .background(
                    if (glass) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                ).padding(horizontal = width * 0.07f, vertical = height * 0.14f),
    )
}

/** A small card that leads a Home Music row into the station screen. */
@Composable
fun StarRadioRowCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val interactionSource = remember { MutableInteractionSource() }
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    val cardShape = glassCardShape()
    val cardModifier =
        if (glass) {
            Modifier.glassSurface(
                shape = RoundedCornerShape(GlassTokens.cardRadius),
                tint = GlassTokens.playerTint,
                elevation = GlassTokens.islandElevation,
                scrim = 0.5f,
            )
        } else {
            Modifier
        }
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
            Modifier
                .width(132.dp)
                .height(132.dp)
                .then(cardModifier)
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.cardFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    } else {
                        Modifier.glassCardMotion(interactionSource)
                    },
                ).then(modifier),
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale =
            if (expressive || glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                glassCardScale()
            },
        colors =
            CardDefaults.colors(
                containerColor =
                    if (glass) {
                        Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    },
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(10.dp),
        ) {
            StarRadioLogo(width = 108.dp, height = 32.dp, corner = 9.dp)
            Text(
                text = stringResource(R.string.star_radio_name),
                style = if (glass) GlassType.chip else MaterialTheme.typography.titleSmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (glass) 15.sp else 14.sp,
            )
            Text(
                text = stringResource(R.string.star_radio_kicker),
                style = if (glass) GlassType.posterBadge else MaterialTheme.typography.bodySmall,
                color = ink.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

