@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.services.ExtractedColors
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.livetv.LiveRed
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.ui.theme.ExpressiveType
import com.github.damontecres.wholphin.ui.theme.LivePulseDot
import com.github.damontecres.wholphin.ui.theme.LocalMotionScheme
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.RobotoFlexExpandedFamily
import com.github.damontecres.wholphin.ui.theme.drawFittedShape
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The Expressive home screen: a single-focus cinema marquee.
 *
 * Instead of rows of cards, the page shows one "act" at a time: a table-of-contents rail on the
 * left (Stage, Keep going, live sport, New, then each library shelf) and a large artwork
 * aperture on the right: a tall arch for films and shows, a wide screen for live and episodes, a
 * record sleeve for music, or a rotating portal for See all. Title and synopsis sit over the art
 * like a film poster, with the slide position on a film ruler and a large numeral in the rail.
 *
 * Remote model: Up/Down changes act, Left/Right browses the current act (wrapping), OK opens or
 * plays, the Play key starts playback. The Stage keeps focusable Resume/Play and Details buttons.
 * The hero/owned-library/live-sport order still comes from [buildExpressiveHome].
 */
@Composable
internal fun ExpressiveHomeContent(
    homeRows: List<HomeRowLoadingState>,
    rowConfigs: List<HomeRowConfig>,
    onFocusPosition: (RowColumn) -> Unit,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onPlayItem: (BaseItem) -> Unit,
    onOpenItem: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    onExtractColors: suspend (String?) -> ExtractedColors?,
    showViewMore: Boolean,
    onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
    onOpenSearch: () -> Unit,
    holidayItems: List<BaseItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val now = rememberTickingNow()
    val model = remember(homeRows, rowConfigs, now) { buildExpressiveHome(homeRows, rowConfigs, now) }
    val scheme = M3MaterialTheme.colorScheme
    val imageService = LocalImageUrlService.current
    val ambientState = remember { HomeAmbientState(model.hero?.feedItem?.item) }
    val focusMemory = rememberSaveable(saver = HomeFocusMemorySaver) { HomeFocusMemory() }
    val restoredTargetId = remember { focusMemory.lastFocusedId }
    var initialFocusTaken by rememberSaveable { mutableStateOf(false) }
    val acts = rememberHomeActs(model, holidayItems, showViewMore)
    var activeActKey by rememberSaveable { mutableStateOf<String?>(null) }
    val activeAct =
        acts.firstOrNull { it.key == activeActKey }
            ?: acts.firstOrNull { act -> targetIndexInAct(act, restoredTargetId) != null }
            ?: acts.firstOrNull()
    // If the active act disappears (for example a live program ends), keep the fallback act as
    // the chosen one so the page does not jump back when the old act returns.
    LaunchedEffect(activeAct?.key) {
        val key = activeAct?.key
        if (key != null && activeActKey != key) activeActKey = key
    }
    var slidePositions by rememberSaveable(stateSaver = SlidePositionsSaver) {
        mutableStateOf<Map<String, Int>>(emptyMap())
    }
    val restoredSlideIndex = activeAct?.let { targetIndexInAct(it, restoredTargetId) }
    val activeSlideIndex =
        activeAct?.let { act ->
            val count = act.slideCount
            if (count <= 0) {
                0
            } else {
                (slidePositions[act.key] ?: restoredSlideIndex ?: 0).coerceIn(0, count - 1)
            }
        } ?: 0
    val activeSlide = activeAct?.let { act -> act.slideAt(activeSlideIndex) }
    var slideDirection by remember { mutableStateOf(1) }
    val stageFocusRequester = remember { FocusRequester() }
    val heroPrimaryFocusRequester = remember { FocusRequester() }
    val heroDetailsFocusRequester = remember { FocusRequester() }
    val emptyFocusRequester = remember { FocusRequester() }
    val stageInteraction = remember { MutableInteractionSource() }

    val callbacks =
        ExpressiveHomeCallbacks(
            onFocusPosition = onFocusPosition,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onPlayItem = onPlayItem,
            onOpenItem = onOpenItem,
            onUpdateBackdrop = onUpdateBackdrop,
            onClickViewMore = onClickViewMore,
        )

    val showEmpty = !model.pending && acts.isEmpty()

    // Initial focus, act changes and returns from details all land on the one focusable that owns
    // the current act: the hero's primary button or the stage itself.
    LaunchedEffect(activeAct?.key, initialFocusTaken, showEmpty) {
        if (showEmpty) {
            repeat(12) {
                if (runCatching { emptyFocusRequester.requestFocus() }.isSuccess) {
                    initialFocusTaken = true
                    return@LaunchedEffect
                }
                delay(50)
            }
            return@LaunchedEffect
        }
        val act = activeAct ?: return@LaunchedEffect
        val target =
            if (act.kind == HomeActKind.HERO) {
                if (focusMemory.heroButtonIndex == 1) heroDetailsFocusRequester else heroPrimaryFocusRequester
            } else {
                stageFocusRequester
            }
        repeat(12) {
            if (runCatching { target.requestFocus() }.isSuccess) {
                if (!initialFocusTaken) {
                    initialFocusTaken = true
                    if (focusMemory.lastFocusedId == null) {
                        focusMemory.lastFocusedId = act.items.firstOrNull()?.item?.id?.toString()
                    }
                }
                return@LaunchedEffect
            }
            delay(50)
        }
    }

    // Focus memory, ambient light and the shell backdrop all follow the active slide.
    LaunchedEffect(activeAct?.key, activeSlide?.key) {
        when (val slide = activeSlide) {
            is ItemSlide -> {
                focusMemory.lastFocusedId = slide.feedItem.item.id.toString()
                onFocusPosition(slide.feedItem.position)
                ambientState.show(slide.feedItem.item)
                onUpdateBackdrop(slide.feedItem.item)
            }

            is SeeAllSlide -> {
                focusMemory.lastFocusedId = slide.key
                onFocusPosition(RowColumn(slide.shelfIndex, slide.row.items.size))
                slide.item?.let { cover ->
                    ambientState.show(cover)
                    onUpdateBackdrop(cover)
                }
            }

            null -> {}
        }
    }

    fun moveAct(delta: Int) {
        if (acts.isEmpty()) return
        val current = acts.indexOfFirst { it.key == activeAct?.key }.coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, acts.lastIndex)
        if (next != current) {
            activeActKey = acts[next].key
        }
    }

    fun moveSlide(delta: Int) {
        val act = activeAct ?: return
        if (act.slideCount <= 1) return
        val next = ((activeSlideIndex + delta) % act.slideCount + act.slideCount) % act.slideCount
        slideDirection = delta
        slidePositions = slidePositions + (act.key to next)
    }

    val onClickStage: () -> Unit = {
        val act = activeAct
        val slide = activeSlide
        if (act != null && slide != null) {
            when (slide) {
                is ItemSlide ->
                    when (act.kind) {
                        HomeActKind.LIVE_SPORT,
                        HomeActKind.LIVE_TV,
                        -> callbacks.onPlayItem(slide.feedItem.item)

                        HomeActKind.HOLIDAY -> callbacks.onOpenItem(slide.feedItem.item)
                        HomeActKind.HERO -> {}
                        else -> callbacks.onClickItem(slide.feedItem.position, slide.feedItem.item)
                    }

                is SeeAllSlide -> {
                    callbacks.onClickViewMore(
                        RowColumn(slide.shelfIndex, slide.row.items.size),
                        slide.row,
                    )
                }
            }
        }
    }
    val onLongStage: () -> Unit = {
        val act = activeAct
        val slide = activeSlide
        if (act != null && slide is ItemSlide && act.kind.showsItemMenu) {
            callbacks.onLongClickItem(slide.feedItem.position, slide.feedItem.item)
        }
    }
    val currentItem = (activeSlide as? ItemSlide)?.feedItem?.item
    val playStage: (() -> Unit)? =
        if (activeAct != null && activeAct.kind != HomeActKind.HERO && currentItem != null &&
            (activeAct.isLive || currentItem.playable)
        ) {
            val item = currentItem
            { callbacks.onPlayItem(item) }
        } else {
            null
        }
    val stageModifier =
        if (activeAct != null && activeAct.kind != HomeActKind.HERO) {
            Modifier
                .focusRequester(stageFocusRequester)
                .onKeyEvent { event ->
                    if (playStage != null && isPlayKeyUp(event)) {
                        playStage.invoke()
                        true
                    } else {
                        false
                    }
                }.combinedClickable(
                    interactionSource = stageInteraction,
                    indication = null,
                    onClick = onClickStage,
                    onLongClick = onLongStage,
                )
        } else {
            Modifier
        }
    val heroItem = model.hero?.feedItem?.item

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val act = activeAct
                    if (acts.isEmpty() || act == null) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionUp,
                        Key.DirectionDown,
                        -> {
                            if (event.type == KeyEventType.KeyDown) {
                                moveAct(if (event.key == Key.DirectionUp) -1 else 1)
                            }
                            // Always consume vertical moves so focus never jumps out of the
                            // marquee into the surrounding shell.
                            true
                        }

                        Key.DirectionLeft,
                        Key.DirectionRight,
                        -> {
                            if (act.kind == HomeActKind.HERO) {
                                // Let the Stage's own buttons share Left/Right focus.
                                false
                            } else {
                                if (event.type == KeyEventType.KeyDown) {
                                    moveSlide(if (event.key == Key.DirectionLeft) -1 else 1)
                                }
                                true
                            }
                        }

                        else -> false
                    }
                },
    ) {
        HomeAmbientLayer(
            state = ambientState,
            imageService = imageService,
            onExtractColors = onExtractColors,
            modifier = Modifier.matchParentSize(),
        )
        // The rail floats on the ambient canvas; a left wash keeps its type readable over art.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.46f),
                        0.22f to Color.Black.copy(alpha = 0.24f),
                        0.36f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                ),
        )
        when {
            showEmpty -> {
                MarqueeEmpty(
                    focusRequester = emptyFocusRequester,
                    onOpenSearch = onOpenSearch,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            activeAct == null || activeSlide == null -> {
                MarqueeSkeleton(Modifier.fillMaxSize())
            }

            else -> {
                val frame =
                    StageFrame(
                        act = activeAct,
                        slide = activeSlide,
                        slideIndex = activeSlideIndex,
                        slideCount = activeAct.slideCount,
                        direction = slideDirection,
                    )
                Row(Modifier.fillMaxSize()) {
                    MarqueeRail(
                        acts = acts,
                        activeAct = activeAct,
                        activeSlideIndex = activeSlideIndex,
                        slideCount = activeAct.slideCount,
                        hasLive = acts.any { it.isLive },
                        now = now,
                        modifier = Modifier.width(186.dp).fillMaxHeight(),
                    )
                    StageViewport(
                        frame = frame,
                        stageModifier = stageModifier,
                        stageInteraction = stageInteraction,
                        heroPrimaryFocusRequester = heroPrimaryFocusRequester,
                        heroDetailsFocusRequester = heroDetailsFocusRequester,
                        callbacks = callbacks,
                        now = now,
                        onHeroFocused = { buttonIndex ->
                            heroItem?.let { focusMemory.lastFocusedId = it.id.toString() }
                            focusMemory.heroButtonIndex = buttonIndex
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Acts and slides
// ---------------------------------------------------------------------------------------------

private enum class HomeActKind {
    HERO,
    KEEP_GOING,
    LIVE_SPORT,
    LIVE_TV,
    NEW,
    LIBRARY,
    HOLIDAY,
}

private enum class StageAperture { ARCH, SCREEN, SLEEVE, PORTAL }

private val HomeActKind.showsItemMenu: Boolean
    get() =
        this == HomeActKind.KEEP_GOING ||
            this == HomeActKind.NEW ||
            this == HomeActKind.LIBRARY

private data class HomeAct(
    val key: String,
    val kind: HomeActKind,
    val label: String,
    val items: List<HomeFeedItem>,
    val hero: ExpressiveHero? = null,
    val shelfIndex: Int? = null,
    val viewMoreRow: HomeRowLoadingState.Success? = null,
    val hasSeeAll: Boolean = false,
    val aperture: StageAperture = StageAperture.ARCH,
) {
    val isLive: Boolean
        get() = kind == HomeActKind.LIVE_SPORT || kind == HomeActKind.LIVE_TV

    val slideCount: Int
        get() = items.size + if (hasSeeAll) 1 else 0
}

private sealed interface HomeSlide {
    val key: String
    val item: BaseItem?
}

private data class ItemSlide(
    val actKey: String,
    val feedItem: HomeFeedItem,
) : HomeSlide {
    override val key: String
        get() = "item_${feedItem.item.id}"

    override val item: BaseItem
        get() = feedItem.item
}

private data class SeeAllSlide(
    val actKey: String,
    val shelfIndex: Int,
    val row: HomeRowLoadingState.Success,
    val cover: BaseItem?,
) : HomeSlide {
    override val key: String
        get() = "seeall_$actKey"

    override val item: BaseItem?
        get() = cover
}

private data class StageFrame(
    val act: HomeAct,
    val slide: HomeSlide,
    val slideIndex: Int,
    val slideCount: Int,
    val direction: Int,
) {
    val key: String
        get() = "${act.key}:${slide.key}"
}

private fun HomeAct.slideAt(index: Int): HomeSlide? =
    when {
        index in items.indices -> ItemSlide(key, items[index])
        hasSeeAll && index == items.size && shelfIndex != null && viewMoreRow != null -> {
            SeeAllSlide(
                actKey = key,
                shelfIndex = shelfIndex,
                row = viewMoreRow,
                cover = items.firstOrNull()?.item,
            )
        }

        else -> null
    }

private fun targetIndexInAct(
    act: HomeAct,
    targetId: String?,
): Int? {
    if (targetId == null) return null
    val itemIndex = act.items.indexOfFirst { it.item.id.toString() == targetId }
    if (itemIndex >= 0) return itemIndex
    if (act.hasSeeAll && targetId == "seeall_${act.key}") return act.items.size
    return null
}

@Composable
private fun rememberHomeActs(
    model: ExpressiveHomeModel,
    holidayItems: List<BaseItem>,
    showViewMore: Boolean,
): List<HomeAct> {
    val stageLabel = stringResource(R.string.home_marquee_stage)
    val result = mutableListOf<HomeAct>()
    model.hero?.let { hero ->
        result.add(
            HomeAct(
                key = "hero",
                kind = HomeActKind.HERO,
                label = stageLabel,
                items = listOf(hero.feedItem),
                hero = hero,
                aperture = StageAperture.ARCH,
            ),
        )
    }
    // The season sits above Keep Going: in December the viewer's own Christmas films are the
    // more wanted answer than the episode they left unfinished in October.
    if (holidayItems.isNotEmpty()) {
        result.add(
            HomeAct(
                key = "holiday",
                kind = HomeActKind.HOLIDAY,
                label = stringResource(R.string.holiday_shelf_title),
                items = holidayItems.mapIndexed { index, item -> HomeFeedItem(item, RowColumn(-1, index)) },
                aperture = StageAperture.ARCH,
            ),
        )
    }
    for (shelf in model.shelves) {
        when (shelf) {
            is ExpressiveHomeShelf.Curated -> {
                val act =
                    when (shelf.kind) {
                        ExpressiveShelfKind.KEEP_GOING -> {
                            HomeAct(
                                key = shelf.key,
                                kind = HomeActKind.KEEP_GOING,
                                label = stringResource(R.string.home_keep_going),
                                items = shelf.items,
                                aperture = StageAperture.SCREEN,
                            )
                        }

                        ExpressiveShelfKind.LIVE_SPORT -> {
                            HomeAct(
                                key = shelf.key,
                                kind = HomeActKind.LIVE_SPORT,
                                label = stringResource(R.string.home_live_sport),
                                items = shelf.items,
                                aperture = StageAperture.SCREEN,
                            )
                        }

                        ExpressiveShelfKind.LIVE_TV -> {
                            HomeAct(
                                key = shelf.key,
                                kind = HomeActKind.LIVE_TV,
                                label = stringResource(R.string.home_live_tv),
                                items = shelf.items,
                                aperture = StageAperture.SCREEN,
                            )
                        }

                        ExpressiveShelfKind.NEW -> {
                            HomeAct(
                                key = shelf.key,
                                kind = HomeActKind.NEW,
                                label = stringResource(R.string.home_new_in_library),
                                items = shelf.items,
                                aperture = StageAperture.ARCH,
                            )
                        }
                    }
                result.add(act)
            }

            is ExpressiveHomeShelf.Library -> {
                val aperture =
                    when (libraryCardLayout(shelf.items)) {
                        LibraryCardLayout.LANDSCAPE -> StageAperture.SCREEN
                        LibraryCardLayout.SQUARE -> StageAperture.SLEEVE
                        LibraryCardLayout.PORTRAIT -> StageAperture.ARCH
                    }
                val seeAll = showViewMore && shelf.row.showViewMore
                result.add(
                    HomeAct(
                        key = shelf.key,
                        kind = HomeActKind.LIBRARY,
                        label = shelf.row.title.getString(),
                        items = shelf.items,
                        shelfIndex = shelf.index,
                        viewMoreRow = shelf.row.takeIf { seeAll },
                        hasSeeAll = seeAll,
                        aperture = aperture,
                    ),
                )
            }
        }
    }
    return result
}

private enum class LibraryCardLayout { PORTRAIT, SQUARE, LANDSCAPE }

private fun libraryCardLayout(items: List<HomeFeedItem>): LibraryCardLayout {
    val sample = items.firstOrNull()?.item?.type ?: return LibraryCardLayout.PORTRAIT
    return when (sample) {
        BaseItemKind.EPISODE,
        BaseItemKind.PROGRAM,
        BaseItemKind.TV_PROGRAM,
        BaseItemKind.TV_CHANNEL,
        BaseItemKind.VIDEO,
        -> LibraryCardLayout.LANDSCAPE

        BaseItemKind.AUDIO,
        BaseItemKind.MUSIC_ALBUM,
        BaseItemKind.MUSIC_ARTIST,
        -> LibraryCardLayout.SQUARE

        else -> LibraryCardLayout.PORTRAIT
    }
}

private val LiveFixtureSplitRegex = Regex("(?i)\\s+at\\s+")

/** Splits a fixture title such as "Cavaliers at Magic" into its two sides, or null. */
internal fun splitLiveFixtureTitle(title: String): Pair<String, String>? {
    val parts = LiveFixtureSplitRegex.split(title.trim(), limit = 2)
    if (parts.size != 2) return null
    val home = parts[0].trim()
    val away = parts[1].trim()
    return if (home.isNotEmpty() && away.isNotEmpty()) home to away else null
}

private fun actAccent(
    kind: HomeActKind,
    scheme: ColorScheme,
): Color =
    when (kind) {
        HomeActKind.LIVE_SPORT,
        HomeActKind.LIVE_TV,
        -> LiveRed

        HomeActKind.NEW,
        HomeActKind.HOLIDAY,
        -> scheme.tertiary

        else -> scheme.primary
    }

private fun apertureShape(aperture: StageAperture): Shape =
    when (aperture) {
        StageAperture.ARCH -> {
            RoundedCornerShape(
                topStart = 184.dp,
                topEnd = 184.dp,
                bottomStart = 36.dp,
                bottomEnd = 36.dp,
            )
        }

        StageAperture.SCREEN -> RoundedCornerShape(34.dp)
        StageAperture.SLEEVE,
        StageAperture.PORTAL,
        -> RoundedCornerShape(40.dp)
    }

// ---------------------------------------------------------------------------------------------
// Left rail: date, table of contents, slide numeral and the remote hint
// ---------------------------------------------------------------------------------------------

@Composable
private fun MarqueeRail(
    acts: List<HomeAct>,
    activeAct: HomeAct,
    activeSlideIndex: Int,
    slideCount: Int,
    hasLive: Boolean,
    now: LocalDateTime,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val dateText =
        remember(now.toLocalDate()) {
            DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
                .format(now)
                .uppercase(Locale.getDefault())
        }
    val compact = acts.size > 8
    Column(modifier.padding(top = 8.dp, bottom = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(start = 4.dp, bottom = 14.dp),
        ) {
            ShapeGlyph(
                shape = MaterialShapes.Clover4Leaf,
                color = scheme.primary,
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = dateText,
                style = ExpressiveType.kicker.copy(fontSize = 12.sp, letterSpacing = 1.8.sp),
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
            )
            if (hasLive) {
                Spacer(Modifier.width(1.dp))
                LivePulseDot(modifier = Modifier.size(8.dp), color = LiveRed)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp, Alignment.CenterVertically),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(end = 4.dp),
        ) {
            acts.forEachIndexed { index, act ->
                MarqueeRailItem(
                    index = index,
                    label = act.label,
                    selected = act.key == activeAct.key,
                    accent = actAccent(act.kind, scheme),
                    compact = compact,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        ) {
            Text(
                text = (activeSlideIndex + 1).toString().padStart(2, '0'),
                style =
                    ExpressiveType.stageTitle.copy(
                        fontSize = 34.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = " / ${slideCount.toString().padStart(2, '0')}",
                style = ExpressiveType.meta.copy(fontSize = 14.sp, fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Text(
            text = stringResource(R.string.home_marquee_hint),
            style = ExpressiveType.meta.copy(fontSize = 12.sp, letterSpacing = 0.2.sp),
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
    }
}

@Composable
private fun MarqueeRailItem(
    index: Int,
    label: String,
    selected: Boolean,
    accent: Color,
    compact: Boolean,
) {
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val alpha by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0.56f,
            animationSpec = if (reduced) snap() else motion.defaultEffectsSpec(),
            label = "railItemAlpha",
        )
    val scale by
        animateFloatAsState(
            targetValue = if (selected) 1.05f else 1f,
            animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
            label = "railItemScale",
        )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 1.dp else 2.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(if (compact) 16.dp else 22.dp)
                .clip(CircleShape)
                .background(if (selected) accent else Color.Transparent),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = (index + 1).toString().padStart(2, '0'),
            style =
                ExpressiveType.badge.copy(
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontFeatureSettings = "tnum",
                ),
            color = if (selected) accent else Color.White.copy(alpha = 0.48f),
            maxLines = 1,
            modifier = Modifier.width(17.dp).padding(top = 2.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style =
                ExpressiveType.title.copy(
                    fontSize = if (compact) 13.sp else 16.sp,
                    lineHeight = if (compact) 15.sp else 18.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
            color = Color.White.copy(alpha = alpha),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Stage: one slide at a time, sliding horizontally inside an act and fading between acts
// ---------------------------------------------------------------------------------------------

@Composable
private fun StageViewport(
    frame: StageFrame,
    stageModifier: Modifier,
    stageInteraction: MutableInteractionSource,
    heroPrimaryFocusRequester: FocusRequester,
    heroDetailsFocusRequester: FocusRequester,
    callbacks: ExpressiveHomeCallbacks,
    now: LocalDateTime,
    onHeroFocused: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stageFocused by stageInteraction.collectIsFocusedAsState()
    val reduced = LocalReduceMotion.current
    Box(modifier.then(stageModifier)) {
        AnimatedContent(
            targetState = frame,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else if (initialState.act.key == targetState.act.key) {
                    val dir = targetState.direction
                    (
                        fadeIn(tween(360)) +
                            slideInHorizontally(
                                animationSpec = tween(480, easing = FastOutSlowInEasing),
                            ) { width -> dir * (width * 0.16f).toInt() } +
                            scaleIn(
                                animationSpec = tween(480, easing = FastOutSlowInEasing),
                                initialScale = 0.93f,
                            )
                    ) togetherWith (
                        fadeOut(tween(260)) +
                            slideOutHorizontally(
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                            ) { width -> -dir * (width * 0.10f).toInt() } +
                            scaleOut(
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                                targetScale = 0.96f,
                            )
                    )
                } else {
                    (
                        fadeIn(tween(400)) +
                            scaleIn(
                                animationSpec = tween(520, easing = FastOutSlowInEasing),
                                initialScale = 0.90f,
                            )
                    ) togetherWith (
                        fadeOut(tween(250)) +
                            scaleOut(
                                animationSpec = tween(360, easing = FastOutSlowInEasing),
                                targetScale = 1.035f,
                            )
                    )
                }
            },
            contentKey = { it.key },
            label = "marqueeStage",
        ) { shown ->
            MarqueeStage(
                frame = shown,
                focused = stageFocused && shown.act.kind != HomeActKind.HERO,
                heroPrimaryFocusRequester = heroPrimaryFocusRequester,
                heroDetailsFocusRequester = heroDetailsFocusRequester,
                callbacks = callbacks,
                now = now,
                onHeroFocused = onHeroFocused,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun MarqueeStage(
    frame: StageFrame,
    focused: Boolean,
    heroPrimaryFocusRequester: FocusRequester,
    heroDetailsFocusRequester: FocusRequester,
    callbacks: ExpressiveHomeCallbacks,
    now: LocalDateTime,
    onHeroFocused: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val act = frame.act
    val slide = frame.slide
    val scheme = M3MaterialTheme.colorScheme
    val accent = actAccent(act.kind, scheme)
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val aperture = if (slide is SeeAllSlide) StageAperture.PORTAL else act.aperture
    val shape = apertureShape(aperture)
    val apertureScale by
        animateFloatAsState(
            targetValue = if (focused) 1f else 0.978f,
            animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
            label = "marqueeApertureScale",
        )

    // One large Material shape turns slowly behind the aperture, visible around its curved edge.
    val decorTransition = if (reduced) null else rememberInfiniteTransition(label = "marqueeDecor")
    val decorTurn =
        decorTransition?.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 72000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "marqueeDecorTurn",
        )
    // The record behind a music sleeve spins with its own grooves.
    val discSpin by
        if (aperture == StageAperture.SLEEVE && decorTransition != null) {
            decorTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 26000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "marqueeDiscSpin",
            )
        } else {
            remember { mutableStateOf(0f) }
        }

    Box(modifier) {
        val apertureModifier =
            when (aperture) {
                StageAperture.ARCH -> {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 14.dp, bottom = 14.dp)
                        .width(368.dp)
                        .fillMaxHeight()
                }

                StageAperture.SCREEN -> {
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 38.dp)
                        .width(466.dp)
                        .height(286.dp)
                }

                StageAperture.SLEEVE -> {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 30.dp)
                        .size(340.dp)
                }

                StageAperture.PORTAL -> {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .size(340.dp)
                }
            }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = (-20).dp, y = (-44).dp)
                .size(330.dp)
                .graphicsLayer { rotationZ = decorTurn?.value ?: 0f },
        ) {
            ShapeGlyph(
                shape = MaterialShapes.Cookie12Sided,
                color = accent.copy(alpha = 0.11f),
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (aperture == StageAperture.SLEEVE) {
            Canvas(
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(y = 30.dp)
                    .size(280.dp)
                    .graphicsLayer { rotationZ = discSpin },
            ) {
                val radius = size.minDimension / 2f
                drawCircle(Color(0xFF0B0B10))
                for (i in 0 until 5) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.07f),
                        radius = radius * (0.94f - i * 0.09f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                drawCircle(color = accent.copy(alpha = 0.85f), radius = radius * 0.30f)
                drawCircle(color = accent.copy(alpha = 0.35f), radius = radius * 0.22f)
                drawCircle(color = Color.Black.copy(alpha = 0.75f), radius = radius * 0.035f)
                drawArc(
                    color = Color.White.copy(alpha = 0.22f),
                    startAngle = 210f,
                    sweepAngle = 50f,
                    useCenter = false,
                    topLeft = Offset(radius * 0.42f, radius * 0.42f),
                    size = Size(radius * 1.16f, radius * 1.16f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        // The artwork aperture: arch, screen, sleeve or See all portal.
        Box(
            modifier =
                apertureModifier
                    .graphicsLayer {
                        scaleX = apertureScale
                        scaleY = apertureScale
                    }.shadow(26.dp, shape, clip = false, ambientColor = accent, spotColor = accent)
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.45f), scheme.surfaceContainerHigh),
                        ),
                    ).border(
                        width = 1.5.dp,
                        brush =
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.42f),
                                    Color.White.copy(alpha = 0.06f),
                                    Color.White.copy(alpha = 0.24f),
                                ),
                            ),
                        shape = shape,
                    ),
        ) {
            when (slide) {
                is SeeAllSlide -> {
                    PortalArt(
                        accent = accent,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                is ItemSlide -> {
                    ApertureArt(
                        act = act,
                        slide = slide,
                        aperture = aperture,
                        accent = accent,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            if (focused) {
                FocusSheenOverlay(Modifier.matchParentSize())
                Box(
                    Modifier
                        .matchParentSize()
                        .border(2.5.dp, Color.White.copy(alpha = 0.94f), shape),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(2.5.dp)
                        .border(2.dp, Color.Black.copy(alpha = 0.62f), shape),
                )
            } else {
                Box(
                    Modifier
                        .matchParentSize()
                        .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
                )
            }
        }

        if (act.isLive) {
            LiveSignalArcs(
                color = LiveRed,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 2.dp)
                        .size(150.dp),
            )
        }

        // Stage scrim: the art stays vivid on the right while the copy side falls into shadow.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.66f),
                        0.30f to Color.Black.copy(alpha = 0.48f),
                        0.55f to Color.Black.copy(alpha = 0.22f),
                        0.80f to Color.Black.copy(alpha = 0.02f),
                        1f to Color.Black.copy(alpha = 0.12f),
                    ),
                ),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.06f),
                        0.72f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.86f),
                    ),
                ),
        )

        // Redraw the focus rim above the scrim so the primary focus cue stays bright all round.
        if (focused) {
            Box(
                modifier =
                    apertureModifier
                        .graphicsLayer {
                            scaleX = apertureScale
                            scaleY = apertureScale
                        }.border(2.5.dp, Color.White.copy(alpha = 0.94f), shape),
            )
            Box(
                modifier =
                    apertureModifier
                        .graphicsLayer {
                            scaleX = apertureScale
                            scaleY = apertureScale
                        }.padding(2.5.dp)
                        .border(2.dp, Color.Black.copy(alpha = 0.62f), shape),
            )
        }

        // The slide numeral is set into the top-left like a magazine folio.
        Text(
            text = (frame.slideIndex + 1).toString().padStart(2, '0'),
            style =
                ExpressiveType.stageTitle.copy(
                    fontFamily = RobotoFlexExpandedFamily,
                    fontSize = 128.sp,
                    lineHeight = 128.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-4).sp,
                    fontFeatureSettings = "tnum",
                ),
            color = accent.copy(alpha = 0.30f),
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart).offset(x = (-6).dp, y = (-22).dp).graphicsLayer {
                alpha = if (focused) 1f else 0.72f
            },
        )

        if (frame.slideCount > 1) {
            SlideRuler(
                index = frame.slideIndex,
                count = frame.slideCount,
                accent = accent,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(top = 70.dp, bottom = 54.dp, end = 3.dp)
                        .width(12.dp),
            )
        }

        SlideCopy(
            frame = frame,
            accent = accent,
            heroPrimaryFocusRequester = heroPrimaryFocusRequester,
            heroDetailsFocusRequester = heroDetailsFocusRequester,
            callbacks = callbacks,
            now = now,
            onHeroFocused = onHeroFocused,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun ApertureArt(
    act: HomeAct,
    slide: ItemSlide,
    aperture: StageAperture,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val item = slide.feedItem.item
    val title = item.title.orEmpty().ifBlank { item.name.orEmpty() }
    val wide = aperture == StageAperture.SCREEN
    val imageType = if (wide) ImageType.THUMB else ImageType.PRIMARY
    val url = rememberItemImage(item, imageType, fillWidth = if (wide) 960 else 720, wideFallback = true)
    val reduced = LocalReduceMotion.current
    val kenTransition = if (reduced) null else rememberInfiniteTransition(label = "apertureKenBurns")
    val kenBurns =
        kenTransition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 38000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "apertureKenBurnsPhase",
        )
    Box(
        modifier.background(
            Brush.linearGradient(
                listOf(accent.copy(alpha = 0.55f), scheme.surfaceContainerHigh),
            ),
        ),
    ) {
        var imageFailed by remember(url) { mutableStateOf(false) }
        val showLiveSlate = act.isLive && (url == null || imageFailed)
        if (showLiveSlate) {
            // A sports tuner often has no artwork for a fixture: draw a broadcast slate instead
            // of an empty panel with a lone initial.
            LiveSlate(
                channel = item.data.channelName?.takeIf { it.isNotBlank() } ?: title,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            // Under the art: a shape and initial, so a missing image is still a complete panel.
            ShapeGlyph(
                shape = MaterialShapes.Cookie9Sided,
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.align(Alignment.Center).size(124.dp),
            )
            val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
            if (initial.isNotEmpty()) {
                Text(
                    text = initial,
                    style =
                        ExpressiveType.stageTitle.copy(
                            fontSize = 64.sp,
                            lineHeight = 68.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    onSuccess = { imageFailed = false },
                    modifier =
                        Modifier.fillMaxSize().graphicsLayer {
                            val p = kenBurns?.value ?: 0f
                            val s = if (wide) 1.05f + 0.06f * p else 1.06f + 0.07f * p
                            scaleX = s
                            scaleY = s
                            translationX = (p - 0.5f) * 12.dp.toPx()
                            translationY = (p - 0.5f) * (-8).dp.toPx()
                        },
                )
            }
        }
        // Colour grade: cool accent light from above, smoke at the base. The live slate has its
        // own dark gradient, so it gets a much lighter grade.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to accent.copy(alpha = if (showLiveSlate) 0.08f else 0.16f),
                        0.30f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (showLiveSlate) 0.24f else 0.60f),
                    ),
                ),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color.Black.copy(alpha = if (showLiveSlate) 0.05f else 0.26f), Color.Transparent),
                    ),
                ),
        )
        HalftoneTexture(
            color = Color.White,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun LiveSlate(
    channel: String,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReduceMotion.current
    val transition = if (reduced) null else rememberInfiniteTransition(label = "liveSlate")
    val turn =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 48000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "liveSlateTurn",
        )
    val breathe =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "liveSlateBreathe",
        )
    Box(
        modifier =
            modifier.background(
                Brush.linearGradient(
                    listOf(Color(0xFF3D0D18), Color(0xFF1B0A13), Color(0xFF0B0710)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        listOf(LiveRed.copy(alpha = 0.42f), Color.Transparent, LiveRed.copy(alpha = 0.16f)),
                    ),
                ),
        )
        ShapeGlyph(
            shape = MaterialShapes.Cookie12Sided,
            color = LiveRed.copy(alpha = 0.24f),
            modifier =
                Modifier.fillMaxSize(0.86f).graphicsLayer {
                    rotationZ = turn?.value ?: 0f
                    val p = breathe?.value ?: 0.5f
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize(0.68f)) {
            val radius = size.minDimension / 2f
            listOf(1f, 0.76f, 0.52f).forEachIndexed { index, fraction ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f - index * 0.03f),
                    radius = radius * fraction,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            drawArc(
                color = LiveRed.copy(alpha = 0.85f),
                startAngle = 200f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(radius * 0.14f, radius * 0.14f),
                size = Size(radius * 1.72f, radius * 1.72f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LivePulseDot(modifier = Modifier.size(14.dp), color = Color.White)
                Text(
                    text = stringResource(R.string.sports_live).uppercase(Locale.getDefault()),
                    style =
                        ExpressiveType.stageTitle.copy(
                            fontSize = 62.sp,
                            lineHeight = 64.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                        ),
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Text(
                text = channel,
                style = ExpressiveType.title.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

@Composable
private fun PortalArt(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val transition = if (reduced) null else rememberInfiniteTransition(label = "marqueePortal")
    val turn =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 34000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "marqueePortalTurn",
        )
    val breathe =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "marqueePortalBreathe",
        )
    Box(
        modifier =
            modifier.background(
                Brush.radialGradient(
                    listOf(
                        accent.copy(alpha = 0.48f),
                        scheme.surfaceContainerHigh,
                        scheme.surfaceContainerLowest,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        ShapeGlyph(
            shape = MaterialShapes.Cookie12Sided,
            color = accent.copy(alpha = 0.25f),
            modifier =
                Modifier.fillMaxSize(0.88f).graphicsLayer {
                    rotationZ = turn?.value ?: 0f
                    val b = breathe?.value ?: 0.4f
                    val s = 0.92f + 0.08f * b
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize(0.70f)) {
            val radius = size.minDimension / 2f
            listOf(1f, 0.78f, 0.56f).forEachIndexed { index, fraction ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f - index * 0.025f),
                    radius = radius * fraction,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            ShapeGlyph(
                shape = MaterialShapes.Cookie9Sided,
                color = accent,
                modifier =
                    Modifier.fillMaxSize().graphicsLayer {
                        rotationZ = -(turn?.value ?: 0f) * 0.6f
                    },
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = scheme.onPrimary,
            )
        }
    }
}

@Composable
private fun LiveSignalArcs(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReduceMotion.current
    val transition = if (reduced) null else rememberInfiniteTransition(label = "marqueeLiveArcs")
    val phase =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 2600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "marqueeLiveArcsPhase",
        )
    Canvas(modifier) {
        val p = phase?.value ?: 0.4f
        val center = Offset(size.width, size.height * 0.2f)
        val maxRadius = size.width * 0.95f
        for (i in 0 until 3) {
            val t = (p + i / 3f) % 1f
            val radius = 18.dp.toPx() + maxRadius * t
            drawArc(
                color = color.copy(alpha = (1f - t) * 0.55f),
                startAngle = 95f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        drawCircle(color = color.copy(alpha = 0.9f), radius = 3.5.dp.toPx(), center = center)
    }
}

@Composable
private fun HalftoneTexture(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val step = 9.dp.toPx()
        val spanX = size.width * 0.5f
        val spanY = size.height * 0.52f
        val startX = size.width - spanX
        var row = 0
        var y = 0f
        while (y < spanY) {
            var x = startX + if (row % 2 == 0) 0f else step / 2f
            while (x < size.width) {
                val fx = ((x - startX) / spanX).coerceIn(0f, 1f)
                val fy = 1f - (y / spanY).coerceIn(0f, 1f)
                val alpha = fx * fy * 0.15f
                if (alpha > 0.012f) {
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = 1.15.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                x += step
            }
            y += step
            row++
        }
    }
}

@Composable
private fun SlideRuler(
    index: Int,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    if (count <= 1) return
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val fraction by
        animateFloatAsState(
            targetValue = index.toFloat() / (count - 1).toFloat(),
            animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
            label = "slideRulerFraction",
        )
    Canvas(modifier) {
        val x = size.width / 2f
        val top = 0f
        val bottom = size.height
        drawLine(
            color = Color.White.copy(alpha = 0.20f),
            start = Offset(x, top),
            end = Offset(x, bottom),
            strokeWidth = 1.dp.toPx(),
        )
        val ticks = minOf(count, 10)
        for (i in 0 until ticks) {
            val y = top + (bottom - top) * (if (ticks == 1) 0f else i.toFloat() / (ticks - 1))
            val major = i == 0 || i == ticks - 1
            val length = if (major) 5.dp.toPx() else 3.dp.toPx()
            drawLine(
                color = Color.White.copy(alpha = if (major) 0.55f else 0.32f),
                start = Offset(x - length, y),
                end = Offset(x + 3.dp.toPx(), y),
                strokeWidth = 1.dp.toPx(),
            )
        }
        val markerY = top + (bottom - top) * fraction
        drawRoundRect(
            color = accent,
            topLeft = Offset(x - 3.dp.toPx(), markerY - 12.dp.toPx()),
            size = Size(6.dp.toPx(), 24.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = Offset(x - 1.5.dp.toPx(), markerY - 7.dp.toPx()),
            size = Size(3.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Editorial copy over the stage: kicker, big title, meta, synopsis, progress and actions
// ---------------------------------------------------------------------------------------------

@Composable
private fun SlideCopy(
    frame: StageFrame,
    accent: Color,
    heroPrimaryFocusRequester: FocusRequester,
    heroDetailsFocusRequester: FocusRequester,
    callbacks: ExpressiveHomeCallbacks,
    now: LocalDateTime,
    onHeroFocused: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val act = frame.act
    val slide = frame.slide
    val isSeeAll = slide is SeeAllSlide
    val isHero = act.kind == HomeActKind.HERO
    val isLive = act.isLive
    val item = (slide as? ItemSlide)?.feedItem?.item
    val rawTitle = item?.title.orEmpty().ifBlank { item?.name.orEmpty() }.orEmpty()
    val teams = if (isLive && item != null) splitLiveFixtureTitle(rawTitle) else null
    val title = if (isSeeAll) stringResource(R.string.home_see_all) else rawTitle

    val kickerText =
        when {
            isSeeAll -> stringResource(R.string.home_see_all)
            act.kind == HomeActKind.HERO -> {
                stringResource(
                    when (act.hero?.kind ?: ExpressiveHeroKind.LIBRARY) {
                        ExpressiveHeroKind.CONTINUE -> R.string.home_keep_going
                        ExpressiveHeroKind.UP_NEXT -> R.string.home_up_next
                        ExpressiveHeroKind.NEW -> R.string.home_new_in_library
                        ExpressiveHeroKind.LIBRARY -> R.string.home_start_something
                    },
                )
            }

            act.kind == HomeActKind.KEEP_GOING -> stringResource(R.string.home_keep_going)
            act.kind == HomeActKind.LIVE_SPORT -> stringResource(R.string.home_live_sport)
            act.kind == HomeActKind.LIVE_TV -> stringResource(R.string.home_live_tv)
            act.kind == HomeActKind.NEW -> stringResource(R.string.home_new)
            act.kind == HomeActKind.HOLIDAY -> stringResource(R.string.holiday_shelf_title)
            else -> stringResource(R.string.home_from_library)
        }

    val progress =
        if (isLive && item != null) {
            val start = item.data.startDate
            val end = item.data.endDate
            val sane =
                start != null && end != null &&
                    java.time.Duration.between(start, end).toMinutes() in 1..360
            if (sane) {
                val total = java.time.Duration.between(start, end).toMillis().coerceAtLeast(1L)
                val elapsed = java.time.Duration.between(start, now).toMillis().coerceIn(0L, total)
                elapsed.toFloat() / total
            } else {
                0f
            }
        } else {
            ((item?.data?.userData?.playedPercentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
        }
    val timeLeft = rememberTimeLeft(item?.timeRemainingOrRuntime)
    val liveStart = item?.data?.startDate
    val liveEnd = item?.data?.endDate
    val liveSane =
        liveStart != null && liveEnd != null &&
            java.time.Duration.between(liveStart, liveEnd).toMinutes() in 1..360
    val liveTimeRangeState = rememberLocalTimeRange(liveStart, liveEnd)
    val liveRemaining = if (isLive && liveSane && item != null) remainingLiveLabel(item, now) else null
    val liveMeta =
        if (isLive && item != null) {
            val channel =
                item.data.channelName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && !it.equals(rawTitle, ignoreCase = true) }
            val whenText =
                (liveRemaining ?: liveTimeRangeState.takeIf { liveSane })
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            listOfNotNull(channel, whenText)
                .distinct()
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
        } else {
            null
        }

    val meta =
        when {
            isSeeAll -> act.label
            isHero -> {
                if (item == null) {
                    ""
                } else {
                    buildList {
                        if (item.type == BaseItemKind.EPISODE) {
                            item.subtitle?.takeIf { it.isNotBlank() }?.let(::add)
                        } else {
                            item.data.productionYear?.let { add(it.toString()) }
                            item.data.genres
                                ?.take(2)
                                ?.takeIf { it.isNotEmpty() }
                                ?.joinToString(" / ")
                                ?.let(::add)
                        }
                        if (progress > 0f && timeLeft != null) add(timeLeft)
                    }.joinToString(" · ")
                }
            }

            act.kind == HomeActKind.KEEP_GOING -> {
                val episode = item?.name?.takeIf { it != rawTitle }
                val corner = item?.ui?.episodeCornerText
                listOfNotNull(corner, episode, timeLeft).joinToString(" · ")
            }

            isLive -> liveMeta ?: stringResource(R.string.home_live_now)
            else -> {
                item?.let { it ->
                    it.subtitle?.takeIf { subtitle -> subtitle.isNotBlank() && subtitle != rawTitle }
                        ?: buildList {
                            it.data.productionYear?.let { add(it.toString()) }
                            it.data.genres
                                ?.take(2)
                                ?.takeIf { it.isNotEmpty() }
                                ?.joinToString(" / ")
                                ?.let(::add)
                        }.joinToString(" · ").takeIf { it.isNotBlank() }
                }.orEmpty()
            }
        }

    val overview =
        when {
            isSeeAll || isLive -> null
            item != null -> {
                item.data.overview
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: item.subtitle?.takeIf { it.isNotBlank() && it != meta && it != rawTitle }
            }

            else -> null
        }

    val titleStyle =
        when {
            teams != null -> {
                ExpressiveType.stageTitle.copy(
                    fontSize = 34.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                )
            }

            isSeeAll -> {
                ExpressiveType.stageTitle.copy(
                    fontSize = 50.sp,
                    lineHeight = 52.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.0).sp,
                )
            }

            title.length > 34 -> {
                ExpressiveType.stageTitle.copy(
                    fontSize = 29.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            title.length > 22 -> {
                ExpressiveType.stageTitle.copy(
                    fontSize = 33.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            else -> {
                ExpressiveType.stageTitle.copy(
                    fontSize = 40.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

    val showPlayHint = !isSeeAll && (isLive || isHero || item?.playable == true)
    val okLabel =
        when {
            isSeeAll -> stringResource(R.string.home_hint_open_shelf)
            isLive -> stringResource(R.string.home_hint_watch)
            else -> stringResource(R.string.liquid_glass_details)
        }

    Column(
        modifier = modifier.width(356.dp).padding(start = 2.dp, bottom = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isLive) {
                LivePulseDot(modifier = Modifier.size(10.dp), color = LiveRed)
            } else {
                ShapeGlyph(
                    shape = MaterialShapes.Clover4Leaf,
                    color = accent,
                    modifier = Modifier.size(11.dp),
                )
            }
            Text(
                text = kickerText.uppercase(Locale.getDefault()),
                style = ExpressiveType.kicker.copy(fontSize = 12.sp, letterSpacing = 1.8.sp),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(7.dp))
        if (teams != null) {
            Text(
                text = teams.first,
                style = titleStyle,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_live_at).uppercase(Locale.getDefault()),
                    style = ExpressiveType.kicker.copy(fontSize = 11.sp, letterSpacing = 2.sp),
                    color = accent,
                    maxLines = 1,
                )
                Box(
                    Modifier
                        .width(28.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.35f)),
                )
            }
            Text(
                text = teams.second,
                style = titleStyle,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = title,
                style = titleStyle,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = meta,
                style =
                    ExpressiveType.stageMeta.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                color = if (isSeeAll) accent.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!overview.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = overview,
                style = ExpressiveType.stageBody.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = Color.White.copy(alpha = 0.76f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress > 0f) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                GlowProgressBar(
                    progress = progress,
                    animateKey = slide.key,
                    modifier = Modifier.weight(1f),
                    height = 6.dp,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    startColor = accent,
                    endColor = if (isLive) LiveRed else scheme.tertiary,
                    showKnob = !isLive,
                )
                if (!isLive) {
                    Text(
                        text = stringResource(R.string.home_watched_percent, (progress * 100).roundToInt()),
                        style = ExpressiveType.cardMeta.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (isHero && act.hero != null && item != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MarqueePillButton(
                    text =
                        stringResource(
                            if (act.hero.kind == ExpressiveHeroKind.CONTINUE) {
                                R.string.liquid_glass_resume
                            } else {
                                R.string.liquid_glass_play
                            },
                        ),
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                    onClick = { callbacks.onPlayItem(item) },
                    onFocused = { onHeroFocused(0) },
                    modifier = Modifier.focusRequester(heroPrimaryFocusRequester),
                )
                MarqueePillButton(
                    text = stringResource(R.string.liquid_glass_details),
                    icon = Icons.Default.Info,
                    primary = false,
                    onClick = { callbacks.onOpenItem(item) },
                    onFocused = { onHeroFocused(1) },
                    modifier = Modifier.focusRequester(heroDetailsFocusRequester),
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyHint(
                    keyText = stringResource(R.string.home_key_ok),
                    label = okLabel,
                )
                if (showPlayHint) {
                    KeyHint(
                        icon = Icons.Default.PlayArrow,
                        label = stringResource(R.string.liquid_glass_play),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyHint(
    label: String,
    keyText: String? = null,
    icon: ImageVector? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier =
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        if (keyText != null) {
            Text(
                text = keyText,
                style = ExpressiveType.badge.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                color = Color.White.copy(alpha = 0.70f),
                maxLines = 1,
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = Color.White.copy(alpha = 0.78f),
            )
        }
        Text(
            text = label,
            style = ExpressiveType.cardMeta.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.86f),
            maxLines = 1,
        )
    }
}

@Composable
private fun MarqueePillButton(
    text: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
) {
    val scheme = M3MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val elevation by
        animateFloatAsState(
            targetValue = if (focused && !reduced) 1f else 0f,
            animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
            label = "marqueePillElevation",
        )
    val idleContainer = if (primary) scheme.primary else Color.Black.copy(alpha = 0.42f)
    val idleContent = if (primary) scheme.onPrimary else Color.White
    val focusedContainer = if (primary) scheme.primaryContainer else scheme.secondary
    val focusedContent = if (primary) scheme.onPrimaryContainer else scheme.onSecondary
    val container = if (focused) focusedContainer else idleContainer
    val content = if (focused) focusedContent else idleContent
    val shape = CircleShape
    val glow = if (primary) scheme.primary else scheme.secondary
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
            modifier
                .shadow(18.dp * elevation, shape, clip = false, ambientColor = glow, spotColor = glow)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.06f,
                    pressedScale = 0.95f,
                ).onFocusChanged { if (it.isFocused) onFocused() }
                .then(
                    when {
                        focused -> Modifier.border(2.5.dp, Color.White.copy(alpha = 0.94f), shape)
                        !primary -> Modifier.border(1.dp, Color.White.copy(alpha = 0.20f), shape)
                        else -> Modifier
                    },
                ),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = focusedContainer,
                focusedContentColor = focusedContent,
                pressedContainerColor = focusedContainer,
                pressedContentColor = focusedContent,
            ),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None, pressedGlow = Glow.None),
        border = ClickableSurfaceDefaults.border(),
    ) {
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(48.dp).padding(horizontal = 22.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = content,
                )
                Text(
                    text = text,
                    style = ExpressiveType.button.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = content,
                    maxLines = 1,
                )
            }
            if (focused) {
                FocusSheenOverlay(Modifier.matchParentSize())
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Loading and empty states
// ---------------------------------------------------------------------------------------------

@Composable
private fun MarqueeSkeleton(modifier: Modifier = Modifier) {
    val scheme = M3MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val shimmer =
        if (reduced) {
            null
        } else {
            rememberInfiniteTransition(label = "marqueeSkeleton").animateFloat(
                initialValue = 0.42f,
                targetValue = 0.82f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "marqueeSkeletonAlpha",
            )
        }
    Row(
        modifier.graphicsLayer { alpha = shimmer?.value ?: 0.62f },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.width(186.dp).fillMaxHeight().padding(top = 18.dp),
        ) {
            SkeletonBlock(width = 96.dp, height = 14.dp, radius = 7.dp)
            Spacer(Modifier.height(6.dp))
            repeat(5) { index ->
                SkeletonBlock(
                    width = if (index % 2 == 0) 132.dp else 108.dp,
                    height = 20.dp,
                    radius = 10.dp,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = 14.dp)
                    .width(368.dp)
                    .fillMaxHeight()
                    .clip(
                        RoundedCornerShape(
                            topStart = 184.dp,
                            topEnd = 184.dp,
                            bottomStart = 36.dp,
                            bottomEnd = 36.dp,
                        ),
                    ).background(
                        Brush.linearGradient(
                            listOf(scheme.surfaceContainerHigh, scheme.surfaceContainer),
                        ),
                    ),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.BottomStart).width(340.dp).padding(bottom = 22.dp),
            ) {
                SkeletonBlock(width = 96.dp, height = 18.dp, radius = 9.dp)
                SkeletonBlock(width = 280.dp, height = 42.dp, radius = 12.dp)
                SkeletonBlock(width = 200.dp, height = 20.dp, radius = 8.dp)
                SkeletonBlock(width = 320.dp, height = 16.dp, radius = 8.dp)
                Spacer(Modifier.height(2.dp))
                SkeletonBlock(width = 156.dp, height = 48.dp, radius = 24.dp)
            }
        }
    }
}

@Composable
private fun SkeletonBlock(
    width: Dp,
    height: Dp,
    radius: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(M3MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f)),
    )
}

@Composable
private fun MarqueeEmpty(
    focusRequester: FocusRequester,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val turn =
        if (reduced) {
            null
        } else {
            rememberInfiniteTransition(label = "marqueeEmpty").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 42000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "marqueeEmptyTurn",
            )
        }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).padding(start = 30.dp, end = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShapeGlyph(
                    shape = MaterialShapes.Clover4Leaf,
                    color = scheme.primary,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = stringResource(R.string.home_marquee_stage).uppercase(Locale.getDefault()),
                    style = ExpressiveType.kicker.copy(fontSize = 12.sp, letterSpacing = 1.8.sp),
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                )
            }
            Text(
                text = stringResource(R.string.home_empty_title),
                style =
                    ExpressiveType.stageTitle.copy(
                        fontSize = 44.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.home_empty_body),
                style = ExpressiveType.stageBody.copy(fontSize = 16.sp, lineHeight = 22.sp),
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            MarqueePillButton(
                text = stringResource(R.string.home_search_library),
                icon = Icons.Default.Search,
                primary = true,
                onClick = onOpenSearch,
                modifier = Modifier.focusRequester(focusRequester),
            )
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                ShapeGlyph(
                    shape = MaterialShapes.Cookie12Sided,
                    color = scheme.primary.copy(alpha = 0.22f),
                    modifier =
                        Modifier.fillMaxSize().graphicsLayer {
                            rotationZ = turn?.value ?: 0f
                        },
                )
                Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    ShapeGlyph(
                        shape = MaterialShapes.Cookie9Sided,
                        color = scheme.primary.copy(alpha = 0.90f),
                        modifier = Modifier.fillMaxSize(),
                    )
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = scheme.onPrimary,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

private data class ExpressiveHomeCallbacks(
    val onFocusPosition: (RowColumn) -> Unit,
    val onClickItem: (RowColumn, BaseItem) -> Unit,
    val onLongClickItem: (RowColumn, BaseItem) -> Unit,
    val onPlayItem: (BaseItem) -> Unit,
    val onOpenItem: (BaseItem) -> Unit,
    val onUpdateBackdrop: (BaseItem) -> Unit,
    val onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
)

private class HomeFocusMemory(
    initialLastFocusedId: String? = null,
    initialHeroButtonIndex: Int = 0,
) {
    var lastFocusedId: String? = initialLastFocusedId
    var heroButtonIndex: Int = initialHeroButtonIndex
}

private val HomeFocusMemorySaver =
    Saver<HomeFocusMemory, String>(
        save = { "${it.lastFocusedId.orEmpty()}|${it.heroButtonIndex}" },
        restore = { saved ->
            val separator = saved.lastIndexOf('|')
            if (separator >= 0) {
                HomeFocusMemory(
                    initialLastFocusedId = saved.substring(0, separator).ifEmpty { null },
                    initialHeroButtonIndex = saved.substring(separator + 1).toIntOrNull() ?: 0,
                )
            } else {
                HomeFocusMemory(saved.ifEmpty { null })
            }
        },
    )

private val SlidePositionsSaver =
    Saver<Map<String, Int>, ArrayList<String>>(
        save = { positions -> ArrayList(positions.map { (key, index) -> "$key=$index" }) },
        restore = { entries ->
            entries.mapNotNull { entry ->
                val separator = entry.lastIndexOf('=')
                if (separator <= 0) {
                    null
                } else {
                    entry.substring(0, separator) to (entry.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null)
                }
            }.toMap()
        },
    )

@Composable
private fun ShapeGlyph(
    shape: RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val path = shape.toPath()
    val bounds = remember(path) { path.getBounds() }
    Canvas(modifier) {
        // Fit the path's own bounds to the canvas and centre it, so every shape renders at the
        // full requested size regardless of its source coordinate range.
        drawFittedShape(
            path = path,
            bounds = bounds,
            color = color,
            center = Offset(size.width / 2f, size.height / 2f),
            radius = size.minDimension / 2f,
        )
    }
}
