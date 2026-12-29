package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.GlassProgressBar
import com.github.damontecres.wholphin.ui.components.TitleOrLogo
import com.github.damontecres.wholphin.ui.detail.livetv.LiveRed
import com.github.damontecres.wholphin.ui.components.rememberLogoUrl
import com.github.damontecres.wholphin.ui.nav.LocalUserPreferences
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.theme.LivePulseDot
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.glassInteractive
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDateTime

internal const val HOME_CAROUSEL_ADVANCE_MS = 7_000L

/**
 * Phone portrait hero frame: the title's backdrop art fills the hero and fades into the page
 * background at the top and bottom, with a 3:4 poster centered near the top instead of a 16:9
 * slab stretched across a tall screen. The fade is drawn as an alpha mask and a soft scrim, so
 * there is no hard edge or flat dark block against the glass or ambient background.
 */
@Composable
internal fun HeroPhonePoster(
    item: BaseItem,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val imageService = LocalImageUrlService.current
    val backdropUrl =
        remember(item.id) {
            imageService.getItemImageUrl(
                item = item,
                imageType = ImageType.BACKDROP,
                fillWidth = 960,
                useSeriesForPrimary = true,
            )
        }
    val posterUrl =
        remember(item.id) {
            imageService.getItemImageUrl(
                item = item,
                imageType = ImageType.PRIMARY,
                fillWidth = 600,
                useSeriesForPrimary = true,
            ) ?: imageService.getItemImageUrl(
                item = item,
                imageType = ImageType.BACKDROP,
                fillWidth = 960,
                useSeriesForPrimary = true,
            )
        }
    val backdropScale = remember(item.id) { Animatable(if (reduced) 1f else 1.04f) }
    val posterScale = remember(item.id) { Animatable(1f) }
    LaunchedEffect(item.id, reduced) {
        if (reduced) {
            backdropScale.snapTo(1f)
        } else {
            backdropScale.snapTo(1.04f)
            backdropScale.animateTo(
                targetValue = 1.10f,
                animationSpec = tween(durationMillis = 10_000, easing = LinearEasing),
            )
        }
    }
    LaunchedEffect(item.id, reduced) {
        if (reduced) {
            posterScale.snapTo(1f)
        } else {
            posterScale.snapTo(1f)
            posterScale.animateTo(
                targetValue = 1.03f,
                animationSpec = tween(durationMillis = 10_000, easing = LinearEasing),
            )
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (backdropUrl != null) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = backdropScale.value
                            scaleY = backdropScale.value
                            compositingStrategy = CompositingStrategy.Offscreen
                        }.drawWithContent {
                            drawContent()
                            // Fade the art in from the top and out again at the bottom so the hero
                            // blends into whatever page background it sits on.
                            drawRect(
                                brush =
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.12f to Color.Black,
                                        0.60f to Color.Black,
                                        0.93f to Color.Transparent,
                                        1f to Color.Transparent,
                                    ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
            )
        }
        // Soft scrim behind the copy that clears again at the very bottom so the hero does not
        // end in a black slab above the bottom bar.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.16f),
                            0.22f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.72f to Color.Black.copy(alpha = 0.52f),
                            0.88f to Color.Black.copy(alpha = 0.74f),
                            1f to Color.Black.copy(alpha = 0.18f),
                        ),
                    ),
        )
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .fillMaxWidth(0.58f)
                        // The poster art is 2:3; a 3:4 box cropped the top and bottom of every
                        // poster. Keep the real aspect so the whole poster is shown.
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(18.dp))
                        .graphicsLayer {
                            scaleX = posterScale.value
                            scaleY = posterScale.value
                        },
            )
        }
    }
}

/**
 * The Home page's opening frame: a full-screen, Netflix-style hero carousel.
 *
 * One title fills the whole screen with its backdrop slowly pushing in, a readable scrim, its
 * logo or title, metadata, synopsis and the actions. The backdrop and copy crossfade to the next
 * title every nine seconds while the hero holds focus (reduced motion never auto-advances), and
 * the arrow pills step through the slides by hand. The buttons stay in one composition so D-pad
 * focus never falls off them when the slide changes; Play and Details always act on the title on
 * screen. Rows below the hero are the ordinary home shelves, reached by pressing down.
 *
 * The active slide is held by its item id in the parent, so scrolling the hero out of the
 * LazyColumn's composition and back does not reset the carousel to its first title.
 */
@Composable
internal fun HomeHeroCarousel(
    slides: List<HomeCarouselSlide>,
    activeSlideKey: String?,
    onActiveSlideKeyChange: (String) -> Unit,
    now: LocalDateTime,
    greeting: String?,
    greetingSubtitle: String?,
    focusRequester: FocusRequester,
    onPlay: (BaseItem) -> Unit,
    onDetails: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    onHeroFocusChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (slides.isEmpty()) return
    val reduced = LocalReduceMotion.current
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val showLogo = LocalUserPreferences.current?.appPreferences?.interfacePreferences?.showLogos ?: true
    val safeIndex =
        slides
            .indexOfFirst { it.item.id.toString() == activeSlideKey }
            .let { if (it >= 0) it else 0 }
    val active = slides[safeIndex]
    val activeKey = active.item.id.toString()
    var heroFocused by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    val isLive = active.kind == HomeLeadKind.LIVE
    val playLabel =
        stringResource(
            when {
                isLive -> R.string.watch_live
                active.kind == HomeLeadKind.CONTINUE -> R.string.liquid_glass_resume
                else -> R.string.liquid_glass_play
            },
        )
    val phone = isPhoneLayout()
    val phonePortrait =
        phone &&
            LocalConfiguration.current.let { it.screenHeightDp >= it.screenWidthDp }
    val phoneLandscape = phone && !phonePortrait
    val inset = if (phone) 16.dp else if (glass) GlassTokens.screenInset else 28.dp
    val select: (Int) -> Unit = { index ->
        val target = slides[((index % slides.size) + slides.size) % slides.size]
        onActiveSlideKeyChange(target.item.id.toString())
    }

    // If the active title leaves the list (for example a live programme ends), move the stored
    // key to the title now on screen instead of leaving a stale index behind.
    LaunchedEffect(slides, activeSlideKey, activeKey) {
        if (activeSlideKey != activeKey) onActiveSlideKeyChange(activeKey)
    }

    // Backdrop ownership stays with the hero only while one of its controls holds focus. A
    // viewer browsing the shelves below keeps the backdrop of the card they are on; returning to
    // the hero re-submits the slide on screen.
    LaunchedEffect(activeKey, heroFocused) {
        if (heroFocused) onUpdateBackdrop(active.item)
    }
    // The deck can be rebuilt while the timer runs (a shelf refresh). Read the current list when
    // the timer fires instead of advancing a stale index into a stale deck.
    val currentSlides by rememberUpdatedState(slides)
    // Auto-advance resets whenever the slide changes or focus moves between hero controls, so a
    // title cannot swap right after the viewer starts interacting with it.
    LaunchedEffect(slides.size, activeKey, heroFocused, interactionTick, reduced) {
        if (slides.size <= 1 || !heroFocused || reduced) return@LaunchedEffect
        delay(HOME_CAROUSEL_ADVANCE_MS)
        val deck = currentSlides
        if (deck.size <= 1) return@LaunchedEffect
        val index = deck.indexOfFirst { it.item.id.toString() == activeKey }
        if (index < 0) return@LaunchedEffect
        onActiveSlideKeyChange(deck[(index + 1) % deck.size].item.id.toString())
    }

    Box(
        modifier =
            modifier
                .background(if (phonePortrait) Color.Transparent else Color.Black)
                .then(
                    if (phone) {
                        Modifier.pointerInput(safeIndex, slides.size) {
                            var drag = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { drag = 0f },
                                onHorizontalDrag = { _, amount -> drag += amount },
                                onDragEnd = {
                                    if (drag < -80f) {
                                        select(safeIndex + 1)
                                    } else if (drag > 80f) {
                                        select(safeIndex - 1)
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ).onFocusChanged { state ->
                    if (state.hasFocus != heroFocused) {
                        heroFocused = state.hasFocus
                        onHeroFocusChange(state.hasFocus)
                    }
                    if (state.hasFocus) {
                        interactionTick++
                        onUpdateBackdrop(active.item)
                    }
                },
    ) {
        Crossfade(
            targetState = safeIndex,
            animationSpec = tween(durationMillis = if (reduced) 0 else if (phone) 300 else 700),
            label = "homeHeroBackdrop",
        ) { index ->
            val slide = slides.getOrNull(index) ?: active
            HeroBackdrop(item = slide.item, reduced = reduced, posterMode = phonePortrait)
        }
        // Cinematic scrims: dark at the top for the floating chrome, dark from the left behind
        // the copy, and dark at the bottom so the hero settles into the rows below. Phone
        // portrait draws its own soft backdrop fade in HeroPhonePoster, so it skips both washes.
        if (!phonePortrait) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.50f),
                            0.18f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.84f),
                            0.34f to Color.Black.copy(alpha = 0.46f),
                            0.68f to Color.Transparent,
                        ),
                    ),
            )
        }

        // Phone landscape has only ~250dp between the bars, so the hero copy is shorter, the
        // synopsis is clamped, and the actions sit on their own row below it instead of sharing
        // the available height with a tall poster block.
        Column(
            verticalArrangement = Arrangement.spacedBy(if (phoneLandscape) 4.dp else 6.dp),
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(if (phonePortrait) 1f else if (phoneLandscape) 0.62f else 0.60f)
                    .padding(
                        start = inset,
                        end = if (phonePortrait || phoneLandscape) inset else 0.dp,
                        bottom = if (phonePortrait) 28.dp else if (phoneLandscape) 10.dp else 64.dp,
                    ),
        ) {
            if (greeting != null && !phoneLandscape) {
                Text(
                    text = greeting,
                    style = GlassType.sectionLabel,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (greetingSubtitle != null) {
                    Text(
                        text = greetingSubtitle,
                        style = GlassType.meta,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Crossfade(
                targetState = safeIndex,
                animationSpec = tween(durationMillis = if (reduced) 0 else if (phone) 220 else 450),
                label = "homeHeroCopy",
            ) { index ->
                val slide = slides.getOrNull(index) ?: active
                HeroCopy(
                    slide = slide,
                    now = now,
                    showLogo = showLogo,
                    fullWidth = phonePortrait || phoneLandscape,
                    phoneLandscape = phoneLandscape,
                )
            }
            Spacer(Modifier.height(if (phoneLandscape) 2.dp else 4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) interactionTick++ }) {
                    GlassActionButton(
                        text = playLabel,
                        icon = Icons.Default.PlayArrow,
                        primary = true,
                        onClick = { onPlay(active.item) },
                        modifier = Modifier.focusRequester(focusRequester),
                        contentHeight = if (phoneLandscape) 40.dp else if (phone) 48.dp else 46.dp,
                    )
                }
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) interactionTick++ }) {
                    GlassActionButton(
                        text = stringResource(R.string.liquid_glass_details),
                        icon = Icons.Default.Info,
                        primary = false,
                        onClick = { onDetails(active.item) },
                        contentHeight = if (phoneLandscape) 40.dp else if (phone) 48.dp else 46.dp,
                    )
                }
                if (!phone) {
                    Spacer(Modifier.width(4.dp))
                    // The arrows stay composed even when a refresh leaves one slide, so focus on an
                    // arrow is never dropped by the control disappearing under it.
                    HomeCarouselArrow(
                        onClick = { select(safeIndex - 1) },
                        contentDescription = stringResource(R.string.previous),
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        modifier = Modifier.onFocusChanged { if (it.isFocused) interactionTick++ },
                    )
                    HomeCarouselArrow(
                        onClick = { select(safeIndex + 1) },
                        contentDescription = stringResource(R.string.next),
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        modifier = Modifier.onFocusChanged { if (it.isFocused) interactionTick++ },
                    )
                }
            }
            if (slides.size > 1) {
                Spacer(Modifier.height(2.dp))
                HomeCarouselDots(
                    count = slides.size,
                    activeIndex = safeIndex,
                    onSelect = { select(it) },
                )
            }
        }
    }
}

/** The full-bleed artwork for one carousel slide, with a slow push-in. */
@Composable
internal fun HeroBackdrop(
    item: BaseItem,
    reduced: Boolean,
    posterMode: Boolean = false,
) {
    if (posterMode) {
        HeroPhonePoster(item = item, reduced = reduced)
        return
    }
    val imageService = LocalImageUrlService.current
    // Hero slides are chosen for their real Jellyfin landscape backdrop, so the art is always
    // that backdrop (an episode's series backdrop is resolved by the image service).
    val imageUrl =
        remember(item.id) {
            imageService.getItemImageUrl(
                item = item,
                imageType = ImageType.BACKDROP,
                fillWidth = 1920,
                useSeriesForPrimary = true,
            )
        }
    val scale = remember(item.id) { Animatable(if (reduced) 1f else 1.03f) }
    LaunchedEffect(item.id, reduced) {
        if (reduced) {
            scale.snapTo(1f)
        } else {
            scale.snapTo(1.03f)
            scale.animateTo(
                targetValue = 1.10f,
                animationSpec = tween(durationMillis = 10_000, easing = LinearEasing),
            )
        }
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(Color(0xFF23202B), Color(0xFF0B0A0E)))),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        },
            )
        }
    }
}

/** Kicker, logo (or title), metadata, synopsis and resume rule for one carousel slide. */
@Composable
internal fun HeroCopy(
    slide: HomeCarouselSlide,
    now: LocalDateTime,
    showLogo: Boolean,
    compact: Boolean = false,
    fullWidth: Boolean = false,
    phoneLandscape: Boolean = false,
) {
    val item = slide.item
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val isLive = slide.kind == HomeLeadKind.LIVE
    val title = item.title?.takeIf { it.isNotBlank() } ?: item.name.orEmpty()
    val channel = item.data.channelName
    val timeRange = rememberLocalTimeRange(item.data.startDate, item.data.endDate)
    val remaining = remember(item.id, item.data.userData) { item.timeRemainingOrRuntime }
    val remainingLabel = rememberTimeLeft(remaining)
    val meta =
        remember(slide.kind, channel, timeRange, remainingLabel, item.subtitleLong) {
            buildList {
                if (channel != null) add(channel)
                if (isLive && timeRange != null) add(timeRange)
                if (!isLive) item.subtitleLong?.let(::add)
                if (remainingLabel != null && !isLive) add(remainingLabel)
            }.joinToString(" · ")
        }
    val overview = item.data.overview?.takeIf { it.isNotBlank() }
    val logoUrl = rememberLogoUrl(item)
    val kicker =
        when {
            slide.waitingForYou -> stringResource(R.string.waiting_for_you_kicker)
            slide.kind == HomeLeadKind.LIVE -> stringResource(R.string.home_live_now)
            slide.kind == HomeLeadKind.CONTINUE -> stringResource(R.string.home_right_now)
            slide.kind == HomeLeadKind.NEW -> stringResource(R.string.home_new)
            else -> stringResource(R.string.home_start_something)
        }.uppercase()
    val progress =
        remember(item.id, item.data.userData, now, isLive) {
            val raw =
                when {
                    isLive -> {
                        val start = item.data.startDate
                        val end = item.data.endDate
                        if (start != null && end != null) {
                            val total = java.time.Duration.between(start, end).toMillis().coerceAtLeast(1L)
                            val elapsed = java.time.Duration.between(start, now).toMillis().coerceIn(0L, total)
                            elapsed.toFloat() / total
                        } else {
                            0f
                        }
                    }
                    else -> ((item.data.userData?.playedPercentage ?: 0.0) / 100.0).toFloat()
                }
            raw.coerceIn(0f, 1f)
        }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (compact || phoneLandscape) 3.dp else 5.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (!compact && !phoneLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isLive) {
                    if (glass) {
                        LivePulseDot(modifier = Modifier.size(8.dp), color = LiveRed)
                    } else {
                        Box(Modifier.size(7.dp).background(LiveRed, CircleShape))
                    }
                }
                Text(
                    text = kicker,
                    style = homeSectionLabelStyle(),
                    color = Color.White.copy(alpha = 0.80f),
                    fontWeight = if (expressive) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = if (expressive) 1.2.sp else 1.1.sp,
                )
            }
        }
        TitleOrLogo(
            title = title,
            logoImageUrl = logoUrl,
            showLogo = showLogo,
            modifier = Modifier.fillMaxWidth(if (compact) 0.78f else if (fullWidth) 1f else 0.88f),
            // A logo image carries its own transparent margin, so 52dp drew the Cars 2 logo
            // about 14dp tall on the phone hero. 88dp makes the logo readable at arm's length.
            logoHeight = if (compact) 36.dp else if (phoneLandscape) 34.dp else if (fullWidth) 88.dp else 64.dp,
            titleTextStyle = if (phoneLandscape) MaterialTheme.typography.titleLarge else null,
        )
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = homeMetaStyle(),
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(if (fullWidth) 1f else 0.94f),
            )
        }
        if (progress > 0.01f && progress < 0.995f) {
            if (glass) {
                GlassProgressBar(
                    progress = progress,
                    activeColor = if (isLive) LiveRed else Color.White,
                    trackColor = Color.Black.copy(alpha = 0.34f),
                    showThumb = true,
                    height = 12.dp,
                    modifier =
                        Modifier
                            .padding(top = 2.dp)
                            .width(if (compact) 160.dp else if (phoneLandscape) 140.dp else 220.dp),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .padding(top = 2.dp)
                            .width(if (compact) 160.dp else if (phoneLandscape) 140.dp else 220.dp)
                            .height(if (phoneLandscape) 2.dp else 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.24f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(if (isLive) LiveRed else Color.White.copy(alpha = 0.92f)),
                    )
                }
            }
        }
        if (!compact && overview != null) {
            Text(
                text = overview,
                style =
                    when {
                        phoneLandscape ->
                            (if (expressive) MaterialTheme.typography.bodyMedium else GlassType.meta)
                                .copy(fontSize = 12.sp, lineHeight = 16.sp)
                        expressive -> MaterialTheme.typography.bodyMedium
                        else -> GlassType.meta.copy(fontSize = 14.sp, lineHeight = 19.sp)
                    },
                color = Color.White.copy(alpha = 0.82f),
                maxLines = if (phoneLandscape) 2 else if (fullWidth) 3 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(if (fullWidth) 1f else 0.94f),
            )
        }
    }
}

/** A round arrow control that moves the carousel one slide back or forward. */
@Composable
private fun HomeCarouselArrow(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val phoneArrow = isPhoneLayout()
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
            modifier
                .phoneTouchClick(onClick = onClick)
                .then(
                when {
                    expressive ->
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.buttonFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    glass ->
                        Modifier.glassInteractive(
                            interactionSource = interactionSource,
                            shape = CircleShape,
                            focusScale = 1.05f,
                            pressScale = 0.95f,
                        )
                    else -> Modifier
                },
            ),
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Black.copy(alpha = 0.38f),
                contentColor = Color.White,
                focusedContainerColor = if (expressive) MaterialTheme.colorScheme.secondary else Color.White,
                focusedContentColor = if (expressive) MaterialTheme.colorScheme.onSecondary else Color.Black,
                pressedContainerColor = if (expressive) MaterialTheme.colorScheme.primaryContainer else Color.White,
                pressedContentColor = if (expressive) MaterialTheme.colorScheme.onPrimaryContainer else Color.Black,
            ),
        scale =
            if (expressive || glass) {
                ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
            },
        glow =
            ClickableSurfaceDefaults.glow(
                glow = Glow.None,
                focusedGlow = Glow.None,
                pressedGlow = Glow.None,
            ),
        border = ClickableSurfaceDefaults.border(),
    ) {
        Box(modifier = Modifier.size(if (phoneArrow) 40.dp else 46.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/** The carousel's position dots: the active slide is a long bright pill. */
@Composable
internal fun HomeCarouselDots(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: ((Int) -> Unit)? = null,
) {
    val reduced = LocalReduceMotion.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (onSelect != null) 0.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val selected = index == activeIndex
            val width by
                animateDpAsState(
                    targetValue = if (selected) 22.dp else 7.dp,
                    animationSpec = if (reduced) snap() else tween(durationMillis = 260),
                    label = "heroDotWidth",
                )
            if (onSelect != null) {
                Box(
                    modifier =
                        Modifier
                            .height(32.dp)
                            .width(if (selected) 30.dp else 18.dp)
                            .phoneTouchClick(onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .width(width)
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = if (selected) 0.96f else 0.38f)),
                    )
                }
            } else {
                Box(
                    Modifier
                        .width(width)
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = if (selected) 0.96f else 0.38f)),
                )
            }
        }
    }
}
