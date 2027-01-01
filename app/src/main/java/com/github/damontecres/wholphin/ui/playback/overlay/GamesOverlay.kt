package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardScale
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.detail.livetv.LiveBadge
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.LiveGame
import com.github.damontecres.wholphin.ui.playback.LiveGameSwitch
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.ui.util.ProgramTime
import com.github.damontecres.wholphin.ui.tryRequestFocus
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

/**
 * The games that are on, as one strip inside the player.
 *
 * Watching a sport is not watching one title: a Sunday afternoon is four games at once, and the
 * interesting one changes every quarter. Leaving the player to pick another is the wrong shape for
 * that, because it throws away the picture, the panel mode and the session for a channel that is
 * one tuner away.
 *
 * The strip is opened with Up (or the ball on the transport) and a card tunes the channel in place
 * through the same player. It deliberately stays open after a switch: the next flip is right then,
 * not after reopening the deck, and the card for the channel on the screen is marked so the viewer
 * can see where they are in the set.
 */
@Composable
fun GamesOverlay(
    games: List<LiveGame>,
    currentChannelId: UUID?,
    onSelectGame: (LiveGame) -> Unit,
    onClose: () -> Unit,
    controllerViewState: ControllerViewState,
    modifier: Modifier = Modifier,
    now: LocalDateTime = LocalDateTime.now(),
) {
    // The first focus is fixed for as long as the deck is open. A channel switch briefly clears
    // the current item, and recomputing this on that gap would move the focus requester off the
    // card the viewer was standing on — losing focus exactly while they are flipping.
    val startIndex =
        remember {
            LiveGameSwitch.startIndex(games, currentChannelId)
        }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The strip is anchored one card before the focus, so the game on the screen stays
        // visible beside the next one. Scrolling straight to the focused card pushed the current
        // game off the left edge, which hid both the WATCHING mark and the way to see what the
        // other games are being compared against.
        // Not scrollToItem(0): that ignores the row's content padding and parks the first card
        // flush against the screen edge, losing its rounded corner. At the start the row is
        // already where it belongs.
        if (startIndex > 1) listState.scrollToItem(startIndex - 1)
        focusRequester.tryRequestFocus()
        // Reading the strip is not an idle transport: the deck has to outlive the usual
        // few-second timeout or the cards vanish while the viewer is choosing a game.
        controllerViewState.showControls(Long.MAX_VALUE)
    }
    BackHandler { onClose() }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier.background(
                // The strip sits over live video, whose own graphics (a scoreboard, a lower third)
                // land wherever they like. The frost on each card is not enough for the heading,
                // so the deck carries its own shelf of shade.
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)),
                ),
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 16.dp),
        ) {
            // Glass mode's `onSurface` is a dark ink, which is right for a page and invisible on
            // a deck over live video: the strip's own heading drew black-on-black there.
            val glass = LocalLiquidGlass.current
            Text(
                text = stringResource(R.string.live_tv_games),
                style = if (glass) GlassType.rowTitle else MaterialTheme.typography.titleLarge,
                color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRestorer(focusRequester),
        ) {
            itemsIndexed(games, key = { _, game -> game.channelId }) { index, game ->
                GameCard(
                    game = game,
                    now = now,
                    current = game.channelId == currentChannelId,
                    onClick = { onSelectGame(game) },
                    modifier =
                        Modifier.ifElse(
                            index == startIndex,
                            Modifier.focusRequester(focusRequester),
                        ).onFocusChanged {
                            if (it.isFocused) controllerViewState.pulseControls(Long.MAX_VALUE)
                        },
                )
            }
        }
    }
}

@Composable
private fun GameCard(
    game: LiveGame,
    now: LocalDateTime,
    current: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val timeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val startLabel = remember(game.start) { game.start.format(timeFormatter) }
    val meta =
        stringResource(
            R.string.live_tv_games_time_left_short,
            startLabel,
            ProgramTime.shortMinutes(game.minutesLeftAt(now)),
        )
    val interactionSource = remember { MutableInteractionSource() }
    val glass = LocalLiquidGlass.current
    Card(
        onClick = onClick,
        modifier = modifier.width(GAME_CARD_WIDTH).aspectRatio(16f / 9f).glassCardMotion(interactionSource),
        onLongClick = {},
        interactionSource = interactionSource,
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale = glassCardScale(),
        colors = CardDefaults.colors(containerColor = Color.Transparent),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (glass) {
                            Modifier.glassPlayerDeck(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.cardRadius),
                            )
                        } else {
                            Modifier.background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.30f),
                                        Color.Black.copy(alpha = 0.72f),
                                    ),
                                ),
                            )
                        },
                    ),
        ) {
            game.imageUrl?.let { imageUrl ->
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.55f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
            ) {
                LiveBadge()
                if (current) {
                    // The card for the channel on the screen is a place, not an action: marking
                    // it is what stops a viewer pressing it and expecting the picture to change.
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(Color.White.copy(alpha = 0.92f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.live_tv_games_on),
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            ),
                        ).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // A sports tuner names the channel after the fixture, so the channel line is
                // usually the title again; only a different name carries information.
                game.channelName
                    ?.takeIf { !it.equals(game.title, ignoreCase = true) }
                    ?.let { channelName ->
                        Text(
                            text = channelName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
            }
        }
    }
}

private val GAME_CARD_WIDTH = 268.dp
