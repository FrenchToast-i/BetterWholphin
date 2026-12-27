package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.nav.LocalGlassTopBarFocus
import com.github.damontecres.wholphin.ui.nav.LocalUserPreferences
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Virtual loop start for the Glass pager: page modulo the slide count picks the title. */
internal const val GLASS_HERO_LOOP_START = 1_000_000

/** Maps an unbounded pager page to a slide index, wrapping in both directions. */
internal fun glassHeroSlideIndex(page: Int, count: Int): Int =
    if (count <= 0) 0 else ((page % count) + count) % count

/**
 * True when the pager sits off a page boundary and its own scrolling has stopped.
 *
 * The hero waits one frame before acting on this so a touch fling can start; see the settle
 * effect in [GlassHomeHeroStage].
 */
internal fun heroPagerNeedsSettle(
    scrolling: Boolean,
    offsetFraction: Float,
): Boolean = !scrolling && abs(offsetFraction) > 0.001f

/** Height of the collapsed hero row at the top of the shelves. */
internal val GlassHeroCompactHeight = 160.dp

/** Gap between the collapsed hero row and the first shelf. */
private val GlassHeroCompactGap = 14.dp

/** Full height of the collapsed hero row, including the space the top bar needs above it. */
internal val GlassHeroCompactTotalHeight = GlassTokens.contentTop + GlassHeroCompactHeight + GlassHeroCompactGap

private val HeroCompactStart = 24.dp
private val HeroCompactDotsBottom = 14.dp
private val HeroCompactActionBottom = 23.dp
private val HeroCompactCopyBottom = 73.dp
private val HeroExpandedDotsBottom = 64.dp
private val HeroExpandedActionBottom = 73.dp
private val HeroExpandedCopyBottom = 123.dp

private fun lerpF(
    a: Float,
    b: Float,
    t: Float,
): Float = a + (b - a) * t

/**
 * The Liquid Glass Home hero: a full-screen, horizontally paged carousel that collapses into a
 * compact row at the top of the shelves when focus leaves it, and expands back when focus returns.
 *
 * There are no arrow pills. D-pad left/right (handled at the pager's edge before focus search)
 * scrolls one page over on the shared glass spring, and a touch or trackpad swipe scrolls the
 * pager natively. Play is the single D-pad focus target in the hero: left/right always slide,
 * up leaves to the top bar, down asks the page to collapse the hero and move into the shelves.
 * Details stays clickable for touch and opens on a long press of Play, so the horizontal axis
 * never has to trade slide navigation for button navigation.
 *
 * The hero is one continuous artwork layer squeezed into the page pager; the shell's backdrop
 * follows the focused shelf once focus leaves, so the hero art is never repeated behind the rows.
 * The collapsed/expanded move is driven by a single [expansion] fraction read in the layout and
 * layer phases, so the animation does not recompose the shelves. Reduced motion snaps between the
 * two rest states with no animation.
 */
@Composable
internal fun GlassHomeHeroStage(
    slides: List<HomeCarouselSlide>,
    activeSlideKey: String?,
    onActiveSlideKeyChange: (String) -> Unit,
    expanded: Boolean,
    onHeroFocusChange: (Boolean) -> Unit,
    onRequestFocusDown: () -> Unit,
    now: LocalDateTime,
    greeting: String?,
    greetingSubtitle: String?,
    focusRequester: FocusRequester,
    onPlay: (BaseItem) -> Unit,
    onDetails: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    /** Viewport height the expanded hero fills; the collapsed hero is the compact row height. */
    fullHeight: Dp,
    modifier: Modifier = Modifier,
) {
    if (slides.isEmpty()) return
    val slideCount = slides.size
    val reduced = LocalReduceMotion.current
    val phone = isPhoneLayout()
    val phonePortrait =
        phone &&
            LocalConfiguration.current.let { it.screenHeightDp >= it.screenWidthDp }
    val phoneLandscape = phone && !phonePortrait
    val showLogo = LocalUserPreferences.current?.appPreferences?.interfacePreferences?.showLogos ?: true
    val initialIndex =
        remember(slides) {
            slides.indexOfFirst { it.item.id.toString() == activeSlideKey }.let { if (it >= 0) it else 0 }
        }
    val initialPage =
        remember(initialIndex, slideCount) {
            // Start on a page whose modulo is the restored slide, far enough from either end that
            // the carousel can be scrolled in both directions for a very long time.
            (GLASS_HERO_LOOP_START / slideCount) * slideCount + initialIndex
        }
    val pagerState =
        rememberPagerState(initialPage = initialPage, pageCount = { Int.MAX_VALUE })
    val activeIndex = glassHeroSlideIndex(pagerState.currentPage, slideCount)
    val active = slides.getOrNull(activeIndex) ?: slides.first()
    val activeKey = active.item.id.toString()

    // 1f is the full-screen hero, 0f the compact row. Read in layout/layer lambdas only.
    val expansion = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded, reduced) {
        val target = if (expanded) 1f else 0f
        if (reduced) {
            expansion.snapTo(target)
        } else {
            expansion.animateTo(target, GlassSprings.HeroCollapse)
        }
    }

    var heroFocused by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    // Up to the top bar leaves the hero full-screen rather than collapsing it; only moving into
    // the shelves (or touching a shelf) should collapse it.
    var keepExpandedOnFocusLoss by remember { mutableStateOf(false) }
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val topBarFocus = LocalGlassTopBarFocus.current
    val slideSpec: FiniteAnimationSpec<Float> = if (reduced) snap() else GlassSprings.HeroSlide
    // Cancelling a pager animation can leave the pager parked between two pages, which paints a
    // strip of the neighbour at the card's edge and reads as a clipped slide. A cancelled slide
    // must finish by snapping to the page it was heading for, unless a newer slide has already
    // taken over (its generation is newer and it will settle on its own).
    var slideGeneration by remember { mutableIntStateOf(0) }
    val settleCanceledSlide: suspend (Int) -> Unit = { generation ->
        val current = currentCoroutineContext()
        if (!current.isActive && generation == slideGeneration) {
            withContext(NonCancellable) {
                runCatching { pagerState.scrollToPage(pagerState.targetPage) }
            }
        }
    }
    val slideBy: (Int) -> Unit = { delta ->
        if (slideCount > 1) {
            interactionTick++
            val generation = ++slideGeneration
            scope.launch {
                try {
                    val target = pagerState.currentPage + delta
                    if (reduced) {
                        pagerState.scrollToPage(target)
                    } else {
                        pagerState.animateScrollToPage(
                            page = target,
                            animationSpec = slideSpec,
                        )
                    }
                } finally {
                    settleCanceledSlide(generation)
                }
            }
        }
    }

    // The parent keeps the active title id so the page returns to the same slide. The pager is
    // the source of truth while scrolling; the stored key only steers it when the list changes.
    LaunchedEffect(pagerState, slideCount) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val target = slides.getOrNull(glassHeroSlideIndex(page, slideCount)) ?: return@collect
            onActiveSlideKeyChange(target.item.id.toString())
        }
    }
    LaunchedEffect(slideCount, activeSlideKey) {
        val key = activeSlideKey ?: return@LaunchedEffect
        val desired = slides.indexOfFirst { it.item.id.toString() == key }
        if (desired < 0) return@LaunchedEffect
        val current = glassHeroSlideIndex(pagerState.currentPage, slideCount)
        if (current != desired && !pagerState.isScrollInProgress) {
            val currentPage = pagerState.currentPage
            pagerState.scrollToPage(currentPage - current + desired)
        }
    }

    // A cancelled slide (an auto-advance interrupted by a key or by focus leaving the hero) can
    // leave the pager parked between two pages, which paints a strip of the neighbour at the
    // card's edge and reads as a clipped slide. Whenever the pager rests off a page boundary,
    // settle it onto the nearer page so no neighbour page is ever left visible.
    LaunchedEffect(pagerState, slideSpec) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.currentPageOffsetFraction }
            .distinctUntilChanged()
            .collect { (scrolling, offset) ->
                if (heroPagerNeedsSettle(scrolling, offset)) {
                    // A finger release reports "not scrolling" for a frame or two before the pager's
                    // own fling takes over. Settling right then cancelled touch flings (a quick
                    // right swipe snapped back to the slide it started on). Give the fling time to
                    // start, then only settle if the pager is really parked off a boundary.
                    delay(150)
                    if (
                        heroPagerNeedsSettle(
                            pagerState.isScrollInProgress,
                            pagerState.currentPageOffsetFraction,
                        )
                    ) {
                        val nearest =
                            if (pagerState.currentPageOffsetFraction >= 0.5f) {
                                pagerState.currentPage + 1
                            } else {
                                pagerState.currentPage
                            }
                        pagerState.animateScrollToPage(nearest, animationSpec = slideSpec)
                    }
                }
            }
    }

    LaunchedEffect(activeKey, heroFocused) {
        if (heroFocused) onUpdateBackdrop(active.item)
    }
    // Auto-advance runs while the full hero is showing and the viewer is idle. Any key press,
    // focus change or touch drag bumps interactionTick (or isDragged), which restarts this timer,
    // so the next slide only moves after a full idle pause. Reduced motion never auto-advances.
    LaunchedEffect(slideCount, activeKey, expanded, interactionTick, reduced, isDragged) {
        if (slideCount <= 1 || !expanded || reduced || isDragged) return@LaunchedEffect
        delay(HOME_CAROUSEL_ADVANCE_MS)
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        val generation = ++slideGeneration
        try {
            pagerState.animateScrollToPage(pagerState.currentPage + 1, animationSpec = slideSpec)
        } finally {
            settleCanceledSlide(generation)
        }
    }

    val density = LocalDensity.current
    val fullHeightPx = with(density) { fullHeight.toPx() }
    val compactTopPx = with(density) { GlassTokens.contentTop.toPx() }
    val compactHeightPx = with(density) { GlassHeroCompactHeight.toPx() }
    val compactGapPx = with(density) { GlassHeroCompactGap.toPx() }
    val compactTotalPx = compactTopPx + compactHeightPx + compactGapPx
    val screenInsetPx = with(density) { (if (phone) 16.dp else GlassTokens.screenInset).toPx() }
    val panelRadiusPx = with(density) { GlassTokens.panelRadius.toPx() }
    val compactStartPx = with(density) { (if (phone) 16.dp else HeroCompactStart).toPx() }
    val compactDotsBottomPx = with(density) { HeroCompactDotsBottom.toPx() }
    val compactActionBottomPx = with(density) { HeroCompactActionBottom.toPx() }
    val compactCopyBottomPx = with(density) { HeroCompactCopyBottom.toPx() }
    val expandedDotsBottomPx =
        with(density) {
            (
                when {
                    phoneLandscape -> 8.dp
                    phonePortrait -> 24.dp
                    else -> HeroExpandedDotsBottom
                }
            ).toPx()
        }
    val expandedActionBottomPx =
        with(density) {
            (
                when {
                    phoneLandscape -> 26.dp
                    phonePortrait -> 66.dp
                    else -> HeroExpandedActionBottom
                }
            ).toPx()
        }
    val expandedCopyBottomPx =
        with(density) {
            (
                when {
                    phoneLandscape -> 74.dp
                    phonePortrait -> 128.dp
                    else -> HeroExpandedCopyBottom
                }
            ).toPx()
        }

    val isLive = active.kind == HomeLeadKind.LIVE
    val playLabel =
        stringResource(
            when {
                isLive -> R.string.watch_live
                active.kind == HomeLeadKind.CONTINUE -> R.string.liquid_glass_resume
                else -> R.string.liquid_glass_play
            },
        )
    val detailsLabel = stringResource(R.string.liquid_glass_details)

    Box(
        modifier =
            modifier
                .layout { measurable, constraints ->
                    val e = expansion.value.coerceIn(0f, 1f)
                    // The item grows from the compact row to the full hero as it expands, so the
                    // LazyColumn can scroll it off the top like any other row.
                    val height = lerpF(compactTotalPx, fullHeightPx, e).roundToInt()
                    val placeable =
                        measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                    layout(constraints.maxWidth, height) { placeable.place(0, 0) }
                }
                .onPreviewKeyEvent { event ->
                    heroKeyEvent(
                        event = event,
                        onSlide = slideBy,
                        onDown = {
                            interactionTick++
                            // Down collapses the hero; letting the focus-loss callback run tells
                            // the page to reserve the top-bar space for the shelves.
                            onRequestFocusDown()
                        },
                        onUp = {
                            interactionTick++
                            keepExpandedOnFocusLoss = true
                            // Up from the hero lands on the top bar's own entry stop.
                            val moved =
                                topBarFocus?.let {
                                    runCatching { it.requestFocus() }.isSuccess
                                } ?: false
                            if (!moved) {
                                focusManager.moveFocus(FocusDirection.Up)
                            }
                        },
                    )
                }
                .onFocusChanged { state ->
                    if (state.hasFocus != heroFocused) {
                        heroFocused = state.hasFocus
                        if (state.hasFocus) {
                            keepExpandedOnFocusLoss = false
                            onHeroFocusChange(true)
                        } else if (!keepExpandedOnFocusLoss) {
                            onHeroFocusChange(false)
                        }
                    }
                    if (state.hasFocus) {
                        interactionTick++
                        onUpdateBackdrop(active.item)
                    }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .layout { measurable, constraints ->
                        val e = expansion.value.coerceIn(0f, 1f)
                        val top = lerpF(compactTopPx, 0f, e).roundToInt()
                        val inset = lerpF(screenInsetPx, 0f, e).roundToInt()
                        val innerHeight =
                            lerpF(compactHeightPx, fullHeightPx, e).roundToInt()
                        val width = (constraints.maxWidth - inset * 2).coerceAtLeast(0)
                        val placeable =
                            measurable.measure(
                                Constraints.fixed(width, innerHeight.coerceAtLeast(0)),
                            )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(inset, top)
                        }
                    }
                    .graphicsLayer {
                        val e = expansion.value.coerceIn(0f, 1f)
                        shape = RoundedCornerShape(lerpF(panelRadiusPx, 0f, e))
                        clip = true
                    },
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize().graphicsLayer { clip = true },
            ) { page ->
                val slide = slides.getOrNull(glassHeroSlideIndex(page, slideCount)) ?: slides.first()
                Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    if (phonePortrait) {
                        HeroBackdrop(item = slide.item, reduced = reduced)
                        HeroPhonePoster(
                            item = slide.item,
                            reduced = reduced,
                            modifier = Modifier.graphicsLayer {
                                alpha = ((expansion.value - 0.55f) / 0.3f).coerceIn(0f, 1f)
                            },
                        )
                    } else {
                        HeroBackdrop(item = slide.item, reduced = reduced)
                    }
                    // Cinematic scrims. Phone portrait has a centered poster and full-width copy
                    // below it, so it keeps a vertical vignette and drops the left-side wash.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                if (phonePortrait) {
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.50f),
                                        0.22f to Color.Transparent,
                                        0.55f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.92f),
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.50f),
                                        0.18f to Color.Transparent,
                                        0.55f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.90f),
                                    )
                                },
                            ),
                    )
                    if (!phonePortrait) {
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
                    // Full hero copy: greeting, complete title block and synopsis. Fades away as
                    // the hero shrinks so the compact row can show the smaller title block.
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier =
                            Modifier
                                .heroAnchor(
                                    expansion = expansion,
                                    startCompactPx = compactStartPx,
                                    startExpandedPx = screenInsetPx,
                                    bottomCompactPx = compactCopyBottomPx,
                                    bottomExpandedPx = expandedCopyBottomPx,
                                ).graphicsLayer {
                                    alpha = ((expansion.value - 0.25f) / 0.35f).coerceIn(0f, 1f)
                                }.fillMaxWidth(if (phonePortrait) 1f else if (phoneLandscape) 0.62f else 0.60f)
                                    .padding(end = if (phonePortrait || phoneLandscape) 16.dp else 0.dp),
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
                        HeroCopy(
                            slide = slide,
                            now = now,
                            showLogo = showLogo,
                            fullWidth = phonePortrait || phoneLandscape,
                            phoneLandscape = phoneLandscape,
                        )
                    }
                    // Compact copy for the collapsed row: the title/logo and the metadata line.
                    Column(
                        modifier =
                            Modifier
                                .heroAnchor(
                                    expansion = expansion,
                                    startCompactPx = compactStartPx,
                                    startExpandedPx = screenInsetPx,
                                    bottomCompactPx = compactCopyBottomPx,
                                    bottomExpandedPx = expandedCopyBottomPx,
                                ).graphicsLayer {
                                    alpha = ((0.75f - expansion.value) / 0.35f).coerceIn(0f, 1f)
                                }.fillMaxWidth(if (phonePortrait) 1f else if (phoneLandscape) 0.62f else 0.72f)
                                    .padding(end = if (phonePortrait || phoneLandscape) 16.dp else 0.dp),
                    ) {
                        HeroCopy(
                            slide = slide,
                            now = now,
                            showLogo = showLogo,
                            compact = true,
                        )
                    }
                }
            }

            // The controls stay fixed over the pager: the slide moves under them, so focus on Play
            // never falls off a control while the carousel scrolls and always acts on the title on
            // screen.
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.heroAnchor(
                        expansion = expansion,
                        startCompactPx = compactStartPx,
                        startExpandedPx = screenInsetPx,
                        bottomCompactPx = compactActionBottomPx,
                        bottomExpandedPx = expandedActionBottomPx,
                    ),
            ) {
                GlassActionButton(
                    text = playLabel,
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                    onClick = { onPlay(active.item) },
                    onLongClick = { onDetails(active.item) },
                    modifier =
                        Modifier
                            .onFocusChanged { if (it.isFocused) interactionTick++ }
                            .focusRequester(focusRequester),
                    contentHeight = if (phoneLandscape) 40.dp else if (phone) 48.dp else 46.dp,
                )
                GlassActionButton(
                    text = detailsLabel,
                    icon = Icons.Default.Info,
                    primary = false,
                    onClick = { onDetails(active.item) },
                    modifier = Modifier.focusProperties { canFocus = false },
                    contentHeight = if (phoneLandscape) 40.dp else if (phone) 48.dp else 46.dp,
                )
            }

            if (slideCount > 1) {
                HomeCarouselDots(
                    count = slideCount,
                    activeIndex = activeIndex,
                    modifier =
                        Modifier.heroAnchor(
                            expansion = expansion,
                            startCompactPx = compactStartPx,
                            startExpandedPx = screenInsetPx,
                            bottomCompactPx = compactDotsBottomPx,
                            bottomExpandedPx = expandedDotsBottomPx,
                        ),
                    onSelect = { index ->
                        interactionTick++
                        val generation = ++slideGeneration
                        scope.launch {
                            try {
                                val current = glassHeroSlideIndex(pagerState.currentPage, slideCount)
                                val target = pagerState.currentPage - current + index
                                if (reduced) {
                                    pagerState.scrollToPage(target)
                                } else {
                                    pagerState.animateScrollToPage(target, animationSpec = slideSpec)
                                }
                            } finally {
                                settleCanceledSlide(generation)
                            }
                        }
                    },
                )
            }
        }
    }
}

private fun heroKeyEvent(
    event: KeyEvent,
    onSlide: (Int) -> Unit,
    onDown: () -> Unit,
    onUp: () -> Unit,
): Boolean =
    when (event.key) {
        Key.DirectionLeft -> {
            if (event.type == KeyEventType.KeyDown) onSlide(-1)
            true
        }
        Key.DirectionRight -> {
            if (event.type == KeyEventType.KeyDown) onSlide(1)
            true
        }
        Key.DirectionDown -> {
            if (event.type == KeyEventType.KeyDown) onDown()
            true
        }
        Key.DirectionUp -> {
            if (event.type == KeyEventType.KeyDown) onUp()
            true
        }
        else -> false
    }

/**
 * Places a child at the hero's left edge and above the controls, interpolating its start and
 * bottom paddings with the hero's expansion. Everything is read in the layout phase so the
 * collapse animation does not recompose the copy or the pager.
 */
private fun Modifier.heroAnchor(
    expansion: Animatable<Float, AnimationVector1D>,
    startCompactPx: Float,
    startExpandedPx: Float,
    bottomCompactPx: Float,
    bottomExpandedPx: Float,
): Modifier =
    layout { measurable, constraints ->
        val e = expansion.value.coerceIn(0f, 1f)
        val start = lerpF(startCompactPx, startExpandedPx, e).roundToInt()
        val bottom = lerpF(bottomCompactPx, bottomExpandedPx, e).roundToInt()
        val placeable =
            measurable.measure(
                Constraints(
                    maxWidth = (constraints.maxWidth - start).coerceAtLeast(0),
                    maxHeight = constraints.maxHeight,
                ),
            )
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(start, (constraints.maxHeight - bottom - placeable.height).coerceAtLeast(0))
        }
    }
