package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.mobile.MobileContainer
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType

@Composable
fun LibraryListScreen(
    container: MobileContainer,
    onOpenLibrary: (BaseItemDto) -> Unit,
) {
    var libraries by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            libraries = container.fetchLibraries()
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            error = "Could not load libraries: ${ex.javaClass.simpleName}"
        }
    }
    Column(Modifier.fillMaxSize().padding(top = 12.dp)) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        when {
            error != null -> MessageLine(error!!, isError = true)
            libraries == null -> LoadingBox()
            libraries!!.isEmpty() -> MessageLine("No libraries are shared with this user.")
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(libraries!!, key = { it.id.toString() }) { lib ->
                        val shape = MobileGlassTokens.cardShape
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .glassSurface(shape = shape, scrim = 1f, elevation = 8.dp)
                                    .clip(shape)
                                    .clickable { onOpenLibrary(lib) }
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = lib.name ?: "Library",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val kind =
                                    when (lib.collectionType) {
                                        CollectionType.MOVIES -> "Movies"
                                        CollectionType.TVSHOWS -> "TV shows"
                                        CollectionType.MUSIC -> "Music"
                                        CollectionType.BOXSETS -> "Collections"
                                        CollectionType.HOMEVIDEOS -> "Home videos"
                                        CollectionType.PLAYLISTS -> "Playlists"
                                        else -> "Library"
                                    }
                                Text(
                                    text = kind,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }
                            Text("›", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryItemsScreen(
    container: MobileContainer,
    library: BaseItemDto,
    onOpenItem: (BaseItemDto) -> Unit,
    onBack: () -> Unit,
) {
    var items by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(library.id) {
        try {
            val types =
                when (library.collectionType) {
                    CollectionType.MOVIES -> listOf(BaseItemKind.MOVIE)
                    CollectionType.TVSHOWS -> listOf(BaseItemKind.SERIES)
                    else -> null
                }
            items = container.fetchItems(parentId = library.id, includeTypes = types, limit = 200)
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            error = "Could not load this library: ${ex.javaClass.simpleName}"
        }
    }
    Column(Modifier.fillMaxSize()) {
        GlassTopRow(title = library.name ?: "Library", onBack = onBack)
        when {
            error != null -> MessageLine(error!!, isError = true)
            items == null -> LoadingBox()
            items!!.isEmpty() -> MessageLine("This library is empty.")
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(122.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(items!!, key = { it.id.toString() }) { item ->
                        PosterCard(
                            item = item,
                            container = container,
                            onClick = { onOpenItem(item) },
                            width = 120.dp,
                        )
                    }
                }
            }
        }
    }
}
