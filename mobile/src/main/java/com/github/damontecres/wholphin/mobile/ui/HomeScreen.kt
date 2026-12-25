package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.MobileState
import com.github.damontecres.wholphin.mobile.core.PlayerMode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder

private data class HomeShelf(
    val title: String,
    val items: List<BaseItemDto>,
)

private data class HomeData(
    val resume: List<BaseItemDto>,
    val nextUp: List<BaseItemDto>,
    val shelves: List<HomeShelf>,
)

@Composable
fun HomeScreen(
    container: MobileContainer,
    state: MobileState,
    onOpenItem: (BaseItemDto) -> Unit,
    onPlayItem: (BaseItemDto, Long) -> Unit,
    onBackdrop: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<HomeData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var retryKey by remember { mutableStateOf(0) }

    LaunchedEffect(state.userId, retryKey) {
        loading = true
        error = null
        try {
            val loaded =
                coroutineScope {
                    val resume = async { safeCall { container.fetchResume() } }
                    val nextUp = async { safeCall { container.fetchNextUp() } }
                    val libraries = async { safeCall { container.fetchLibraries() } }
                    val resumeItems = resume.await().orEmpty()
                    val nextItems = nextUp.await().orEmpty()
                    val shelves = mutableListOf<HomeShelf>()
                    val libs = libraries.await().orEmpty()
                    for (lib in libs.take(4)) {
                        val types =
                            when (lib.collectionType) {
                                CollectionType.MOVIES -> listOf(BaseItemKind.MOVIE)
                                CollectionType.TVSHOWS -> listOf(BaseItemKind.SERIES)
                                else -> null
                            }
                        val items =
                            safeCall {
                                container.fetchItems(
                                    parentId = lib.id,
                                    includeTypes = types,
                                    sortBy = listOf(ItemSortBy.SORT_NAME),
                                    sortOrder = listOf(SortOrder.ASCENDING),
                                    limit = 20,
                                )
                            }
                        val shelfItems = items.orEmpty()
                        if (shelfItems.isNotEmpty()) {
                            shelves.add(HomeShelf(lib.name ?: "Library", shelfItems))
                        }
                    }
                    HomeData(resumeItems, nextItems, shelves)
                }
            data = loaded
            val hero = loaded.resume.firstOrNull() ?: loaded.nextUp.firstOrNull() ?: loaded.shelves.firstOrNull()?.items?.firstOrNull()
            onBackdrop(hero?.let { container.imageUrl(it, ImageType.BACKDROP, 1280) })
        } catch (ex: Exception) {
            error = "Could not load your library: ${ex.javaClass.simpleName}"
        } finally {
            loading = false
        }
    }

    val loaded = data
    if (loading && loaded == null) {
        LoadingBox()
        return
    }
    if (error != null && loaded == null) {
        Column(Modifier.fillMaxSize().padding(top = 80.dp)) {
            MessageLine(error!!, isError = true)
            GlassPillButton(
                text = "Try again",
                onClick = { data = null; error = null; loading = true; retryKey++ },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }
    val home = loaded ?: return
    val hero = home.resume.firstOrNull() ?: home.nextUp.firstOrNull() ?: home.shelves.firstOrNull()?.items?.firstOrNull()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Wholphin",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = state.userName.ifBlank { "Signed in" },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.hasTv) {
                    GlassPillButton(
                        text = if (state.mode == PlayerMode.TV) "TV: ${state.selectedTv?.displayName.orEmpty()}" else "TV found",
                        onClick = { container.setMode(if (state.mode == PlayerMode.TV) PlayerMode.PHONE else PlayerMode.TV) },
                        prominent = state.mode == PlayerMode.TV,
                    )
                }
                GlassPillButton(text = "Sign out", onClick = container::signOut)
            }
        }

        if (hero != null) {
            HeroCard(
                item = hero,
                container = container,
                state = state,
                onPlay = { onPlayItem(hero, resumeMs(hero)) },
                onDetails = { onOpenItem(hero) },
                onModeChange = container::setMode,
            )
        }

        Spacer(Modifier.height(20.dp))
        if (home.resume.isNotEmpty()) {
            ItemShelf(
                title = "Continue Watching",
                items = home.resume,
                container = container,
                onOpenItem = onOpenItem,
            )
            Spacer(Modifier.height(14.dp))
        }
        if (home.nextUp.isNotEmpty()) {
            ItemShelf(
                title = "Next Up",
                items = home.nextUp,
                container = container,
                onOpenItem = onOpenItem,
            )
            Spacer(Modifier.height(14.dp))
        }
        home.shelves.forEach { shelf ->
            ItemShelf(
                title = shelf.title,
                items = shelf.items,
                container = container,
                onOpenItem = onOpenItem,
            )
            Spacer(Modifier.height(14.dp))
        }
        if (home.resume.isEmpty() && home.nextUp.isEmpty() && home.shelves.isEmpty()) {
            MessageLine("Your library has no films or series yet.")
        }
    }
}

@Composable
private fun HeroCard(
    item: BaseItemDto,
    container: MobileContainer,
    state: MobileState,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onModeChange: (PlayerMode) -> Unit,
) {
    val backdrop = container.imageUrl(item, ImageType.BACKDROP, 1000)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .height(300.dp)
                .clip(RoundedCornerShape(26.dp)),
    ) {
        if (backdrop != null) {
            AsyncImage(
                model = backdrop,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .glassSurface(scrim = 1f, elevation = 12.dp)
                    .padding(16.dp)
                    .fillMaxWidth(),
        ) {
            Text(
                text = container.itemTitle(item),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = metaLine(item)
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val overview = item.overview
            if (!overview.isNullOrBlank()) {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val resuming = resumeMs(item) > 0L
                GlassPillButton(
                    text =
                        if (state.mode == PlayerMode.TV) {
                            if (resuming) "Resume on TV" else "Play on TV"
                        } else {
                            if (resuming) "Resume" else "Play"
                        },
                    onClick = onPlay,
                    prominent = true,
                )
                GlassPillButton(text = "Details", onClick = onDetails)
            }
            Spacer(Modifier.height(8.dp))
            ModeToggle(mode = state.mode, hasTv = state.hasTv, onModeChange = onModeChange)
        }
    }
}

private suspend fun <T> safeCall(block: suspend () -> T): T? =
    try {
        block()
    } catch (ex: kotlinx.coroutines.CancellationException) {
        throw ex
    } catch (ex: Exception) {
        null
    }
