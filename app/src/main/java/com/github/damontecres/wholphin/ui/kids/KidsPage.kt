package com.github.damontecres.wholphin.ui.kids

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * The PBS KIDS video app.
 *
 * The shelf is the site's own: each tile is one of the shows PBS KIDS publishes, with the site's
 * character artwork, and the hero and rail are that show's newest public videos. Opening a show
 * opens its page; a video plays from PBS's free stream, unless the library already has the episode.
 *
 * In Liquid Glass mode the top bar floats over the cyan sky, so the page starts under it.
 */
@Composable
fun KidsPage(
    modifier: Modifier = Modifier,
    viewModel: KidsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.init() }
    val state by viewModel.state.collectAsState()
    val glass = LocalLiquidGlass.current
    val topInset = if (glass && !com.github.damontecres.wholphin.ui.components.isPhoneLayout()) GlassTokens.contentTop else 0.dp

    Box(modifier.fillMaxSize()) {
        val loading = state.loading
        when {
            loading is LoadingState.Error -> {
                KidsBackdrop(null)
                KidsStatusPanel(
                    topInset = topInset,
                    title = stringResource(R.string.kids_error_title),
                    body = loading.localizedMessage.ifBlank { stringResource(R.string.kids_error_body) },
                    loading = false,
                    onRetry = viewModel::refresh,
                )
            }

            !state.isEmpty -> {
                // Show the shelf as soon as the first show is ready; the rest stream in below
                // instead of holding a full-screen spinner until the last show answers.
                KidsContent(
                    state = state,
                    onPlay = viewModel::play,
                    onOpen = { viewModel.openShow(it) },
                )
            }

            loading == LoadingState.Success -> {
                KidsBackdrop(null)
                KidsStatusPanel(
                    topInset = topInset,
                    title = stringResource(R.string.kids_empty_title),
                    body = stringResource(R.string.kids_empty_body),
                    loading = false,
                    onRetry = viewModel::refresh,
                )
            }

            else -> {
                KidsBackdrop(null)
                KidsStatusPanel(
                    topInset = topInset,
                    title = stringResource(R.string.loading),
                    body = stringResource(R.string.kids_loading_body),
                    loading = true,
                )
            }
        }

        if (glass) {
            // The bar keeps its contrast when a show's artwork scrolls under it. PBS blue is the
            // brand's own dark field, so the glass labels stay legible without leaving the palette.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(topInset)
                    .background(PbsKids.Blue),
            )
        }
    }
}

@Composable
private fun KidsContent(
    state: KidsState,
    onPlay: (BaseItem) -> Unit,
    onOpen: (String) -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val topInset = if (glass && !com.github.damontecres.wholphin.ui.components.isPhoneLayout()) GlassTokens.contentTop else 0.dp
    val heroFocus = remember { FocusRequester() }
    val featured = state.featured
    var heroIndex by remember(featured.firstOrNull()?.id) { mutableIntStateOf(0) }
    var heroFocusLatched by remember { mutableStateOf(false) }
    val reducedMotion = LocalReduceMotion.current

    LaunchedEffect(featured, reducedMotion) {
        if (reducedMotion || featured.size <= 1) return@LaunchedEffect
        while (true) {
            delay(HERO_ROTATION_MS)
            heroIndex = (heroIndex + 1) % featured.size
        }
    }

    LaunchedEffect(featured.isNotEmpty()) {
        if (heroFocusLatched || featured.isEmpty()) return@LaunchedEffect
        // The page opens on the hero, so one Select starts the thing being shown. Latch once:
        // as more shows stream in, focus must not jump back to the hero while the viewer is
        // already moving through the shelves.
        repeat(12) {
            if (heroFocus.tryRequestFocus()) {
                heroFocusLatched = true
                return@LaunchedEffect
            }
            delay(50)
        }
    }

    // After the cutoff the page leads with shows whose episodes are short: the same shelf, the
    // same hero and the same cards, in the order a child at bedtime can finish. The clock is
    // re-read on a timer so a page left open at seven moves over on its own.
    val evening = rememberKidsEvening()
    val orderedShows =
        remember(state.shows, evening) {
            KidsNightMode.order(state.shows, { it.durations }, evening)
        }
    val orderedFeatured =
        remember(featured, evening) {
            val durations = state.shows.associate { it.slug to it.durations }
            KidsNightMode.featured(featured, { durations[it.data.originalTitle].orEmpty() }, evening)
        }
    val showRows = remember(orderedShows) { orderedShows.chunked(SHOW_COLUMNS) }
    val activeIndex = if (orderedFeatured.isEmpty()) 0 else heroIndex % orderedFeatured.size
    val active = orderedFeatured.getOrNull(activeIndex)
    val activeBrand = remember(active?.data?.originalTitle) {
        state.shows.firstOrNull { it.slug == active?.data?.originalTitle }
    }

    Box(Modifier.fillMaxSize()) {
        KidsBackdrop(active?.imageUrlOverride)

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding =
                PaddingValues(
                    start = 32.dp,
                    end = 32.dp,
                    top = topInset + 4.dp,
                    bottom = 48.dp,
                ),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "masthead") {
                KidsMasthead()
            }

            if (active != null) {
                item(key = "hero") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        KidsHero(
                            item = active,
                            showTitle = activeBrand?.title,
                            focusRequester = heroFocus,
                            onClick = { onPlay(active) },
                        )
                        if (orderedFeatured.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 7.dp),
                            ) {
                                orderedFeatured.indices.forEach { index ->
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .background(
                                                if (index == activeIndex) Color.White else PbsKids.Ink.copy(alpha = 0.22f),
                                                CircleShape,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showRows.isNotEmpty()) {
                item(key = "shows_title") {
                    Column { KidsShowsHeading(nightMode = KidsNightMode.isNightMode(evening)) }
                }

                showRows.forEachIndexed { rowIndex, row ->
                    item(key = "show_row_$rowIndex") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().expressiveAnimateItem(this),
                        ) {
                            row.forEach { show ->
                                KidsShowTile(
                                    show = show,
                                    onClick = { onOpen(show.slug) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(SHOW_COLUMNS - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (state.watchNow.isNotEmpty()) {
                item(key = "watch_title") {
                    KidsSectionTitle(
                        text = stringResource(R.string.kids_watch_now),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
                item(key = "watch_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(end = 8.dp),
                    ) {
                        items(state.watchNow, key = { it.id }) { item ->
                            Box(Modifier.expressiveAnimateItem(this)) {
                                KidsVideoCard(
                                    item = item,
                                    showTitle = state.shows.firstOrNull { it.slug == item.data.originalTitle }?.title,
                                    onPlay = { onPlay(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KidsMasthead() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(bottom = 6.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.pbs_kids_logo),
            contentDescription = stringResource(R.string.kids),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(54.dp).clip(CircleShape),
        )
        Box(
            Modifier
                .background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(percent = 50))
                .padding(horizontal = 18.dp, vertical = 7.dp),
        ) {
            Text(
                text = stringResource(R.string.kids_pick_a_show).uppercase(),
                color = PbsKids.Blue,
                fontFamily = PbsHeadline,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

/**
 * The "Shows" heading, or in the evening the bedtime heading that explains the order.
 *
 * One quiet line under the title rather than a modal or a separate page: the shelf is the same
 * shelf, and the label is the only thing that says why the first row changed.
 */
@Composable
private fun KidsShowsHeading(nightMode: Boolean) {
    val clock =
        stringResource(
            R.string.kids_night_subtitle,
            String.format("%d:%02d", KidsNightMode.CUTOFF_HOUR % 12, KidsNightMode.CUTOFF_MINUTE),
        )
    Column(modifier = Modifier.padding(top = 6.dp)) {
        KidsSectionTitle(text = stringResource(if (nightMode) R.string.kids_night_title else R.string.kids_shows))
        if (nightMode) {
            Text(
                text = clock,
                color = PbsKids.Ink.copy(alpha = 0.72f),
                fontFamily = PbsSans,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 19.dp, top = 1.dp),
            )
        }
    }
}

/**
 * The local time, re-read once a minute.
 *
 * The Kids page is often left open through the evening, so a clock read once at composition would
 * keep an afternoon order all night.
 */
@Composable
private fun rememberKidsEvening(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }
    return now
}

@Composable
private fun KidsSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = modifier,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(PbsKids.Green, CircleShape),
        )
        Text(
            text = text.uppercase(),
            color = PbsKids.Blue,
            fontFamily = PbsHeadline,
            fontWeight = FontWeight.Bold,
            fontSize = 25.sp,
            letterSpacing = 0.4.sp,
        )
    }
}

@Composable
private fun KidsHero(
    item: BaseItem,
    showTitle: String?,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    val shape = if (LocalMaterialExpressive.current) ExpressiveTokens.panelShape else RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()

    Card(
        onClick = onClick,
        onLongClick = {},
        interactionSource = interaction,
        shape = CardDefaults.shape(shape),
        border =
            CardDefaults.border(
                border = Border(BorderStroke(4.dp, Color.White), shape = shape),
                focusedBorder = Border(BorderStroke(6.dp, PbsKids.Yellow), shape = shape),
            ),
        scale = CardDefaults.scale(focusedScale = 1.035f, pressedScale = 0.99f),
        colors = CardDefaults.colors(containerColor = Color.Transparent),
        modifier =
            Modifier
                .width(290.dp)
                .focusRequester(focusRequester),
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            ) {
                KidsArtwork(
                    item = item,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isFocused) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .size(54.dp)
                                .background(PbsKids.Blue.copy(alpha = 0.95f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(PbsKids.Blue)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = item.name.orEmpty(),
                    color = Color.White,
                    fontFamily = PbsHeadline,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!showTitle.isNullOrBlank()) {
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = showTitle,
                        color = Color.White.copy(alpha = 0.9f),
                        fontFamily = PbsSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A show's tile: its official character cut-out on a white sticker, exactly as the site's show
 * buttons look.
 */
@Composable
private fun KidsShowTile(
    show: KidsShow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(18.dp)
    Column(modifier = modifier) {
        Card(
            onClick = onClick,
            onLongClick = {},
            shape = CardDefaults.shape(shape),
            border =
                CardDefaults.border(
                    border = Border(BorderStroke(3.dp, Color.White), shape = shape),
                    focusedBorder = Border(BorderStroke(5.dp, PbsKids.Yellow), shape = shape),
                ),
            scale = CardDefaults.scale(focusedScale = 1.05f, pressedScale = 0.98f),
            colors = CardDefaults.colors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 2f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(PbsKids.Cyan, PbsKids.Blue))),
            ) {
                if (show.characterImage != null) {
                    AsyncImage(
                        model = show.characterImage,
                        contentDescription = show.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxHeight(0.92f).fillMaxWidth(0.92f),
                    )
                } else if (show.tileImage != null) {
                    AsyncImage(
                        model = show.tileImage,
                        contentDescription = show.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = show.title.take(1).uppercase(),
                        color = Color.White,
                        fontFamily = PbsHeadline,
                        fontWeight = FontWeight.Bold,
                        fontSize = 42.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = show.title,
            color = PbsKids.Ink,
            fontFamily = PbsSans,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun KidsVideoCard(
    item: BaseItem,
    showTitle: String?,
    onPlay: () -> Unit,
) {
    val shape = if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(16.dp)

    Column(Modifier.width(224.dp)) {
        Card(
            onClick = onPlay,
            onLongClick = {},
            shape = CardDefaults.shape(shape),
            border =
                CardDefaults.border(
                    border = Border(BorderStroke(3.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
                    focusedBorder = Border(BorderStroke(5.dp, PbsKids.Yellow), shape = shape),
                ),
            scale = CardDefaults.scale(focusedScale = 1.04f, pressedScale = 0.98f),
            colors = CardDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.fillMaxWidth().height(126.dp),
        ) {
            KidsArtwork(
                item = item,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.name.orEmpty(),
            color = PbsKids.Ink,
            fontFamily = PbsSans,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!showTitle.isNullOrBlank()) {
            Text(
                text = showTitle,
                color = PbsKids.Ink.copy(alpha = 0.72f),
                fontFamily = PbsSans,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The video's own still, or the PBS mark when a title has none. */
@Composable
private fun KidsArtwork(
    item: BaseItem,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val image = item.imageUrlOverride
    if (image != null) {
        AsyncImage(
            model = image,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(PbsKids.Blue),
        ) {
            Text(
                text = item.name?.trim()?.take(1)?.uppercase().orEmpty(),
                color = Color.White,
                fontFamily = PbsHeadline,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KidsStatusPanel(
    topInset: Dp,
    title: String,
    body: String?,
    loading: Boolean,
    onRetry: (() -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxSize()
                .padding(start = 32.dp, end = 32.dp, top = topInset + 24.dp, bottom = 24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 460.dp)
                    .background(
                        Color.White.copy(alpha = 0.97f),
                        if (LocalMaterialExpressive.current) ExpressiveTokens.panelShape else RoundedCornerShape(28.dp),
                    )
                    .padding(horizontal = 32.dp, vertical = 24.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.pbs_kids_logo),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(62.dp).clip(CircleShape),
            )
            if (loading) {
                if (LocalMaterialExpressive.current) {
                    LoadingIndicator(
                        color = PbsKids.Blue,
                        modifier = Modifier.size(38.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        color = PbsKids.Blue,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
            Text(
                text = title,
                color = PbsKids.Blue,
                fontFamily = PbsHeadline,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                textAlign = TextAlign.Center,
            )
            if (!body.isNullOrBlank()) {
                Text(
                    text = body,
                    color = PbsKids.Ink.copy(alpha = 0.78f),
                    fontFamily = PbsSans,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onRetry != null) {
                val retryFocus = remember { FocusRequester() }
                LaunchedEffect(retryFocus) {
                    // The panel is a dead end for the remote unless Retry takes focus, so one
                    // Select restores the page instead of the viewer hunting for the button.
                    repeat(12) {
                        if (retryFocus.tryRequestFocus()) return@LaunchedEffect
                        delay(50)
                    }
                }
                KidsButton(
                    text = stringResource(R.string.retry),
                    onClick = onRetry,
                    modifier = Modifier.focusRequester(retryFocus),
                )
            }
        }
    }
}

@Composable
internal fun KidsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = PbsKids.Blue,
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = PbsKids.Blue,
                pressedContainerColor = PbsKids.Blue.copy(alpha = 0.86f),
                pressedContentColor = Color.White,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, PbsKids.Blue), shape = shape),
            ),
        modifier = modifier.height(44.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxHeight().padding(horizontal = 26.dp),
        ) {
            Text(
                text = text,
                color = LocalContentColor.current,
                fontFamily = PbsHeadline,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }
}

/**
 * The page's own sky: PBS KIDS cyan with a soft burst of light, and the featured video's own still
 * fading into it. Drawn behind the content so the whole page changes colour with the hero.
 */
@Composable
private fun KidsBackdrop(heroImage: String?) {
    Box(Modifier.fillMaxSize().background(PbsKids.Cyan)) {
        Canvas(Modifier.fillMaxSize()) {
            val origin = Offset(size.width * 1.02f, -size.height * 0.18f)
            val length = size.width * 1.8f
            for (index in 0..14) {
                val angle = Math.toRadians(126.0 + index * 5.4)
                drawLine(
                    color = Color.White.copy(alpha = 0.075f),
                    start = origin,
                    end =
                        Offset(
                            origin.x + cos(angle).toFloat() * length,
                            origin.y + sin(angle).toFloat() * length,
                        ),
                    strokeWidth = 48.dp.toPx(),
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.width * 0.22f,
                center = Offset(size.width * 0.06f, size.height * 0.96f),
            )
        }
        Crossfade(
            targetState = heroImage,
            animationSpec =
                if (LocalMaterialExpressive.current) {
                    expressiveEffectsSpec<Float>()
                } else {
                    tween()
                },
        ) { active ->
            if (active != null) {
                Box(Modifier.fillMaxWidth().height(390.dp)) {
                    AsyncImage(
                        model = active,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        PbsKids.Blue.copy(alpha = 0.7f),
                                        PbsKids.Cyan.copy(alpha = 0.85f),
                                        PbsKids.Cyan,
                                    ),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

private const val SHOW_COLUMNS = 6
private const val HERO_ROTATION_MS = 9_000L
