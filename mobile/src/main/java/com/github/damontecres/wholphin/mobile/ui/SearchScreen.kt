package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.mobile.MobileContainer
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

@Composable
fun SearchScreen(
    container: MobileContainer,
    onOpenItem: (BaseItemDto) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        val q = query.trim()
        error = null
        if (q.isBlank()) {
            results = emptyList()
            loading = false
            return@LaunchedEffect
        }
        delay(350L)
        loading = true
        try {
            results =
                container.fetchItems(
                    parentId = null,
                    includeTypes =
                        listOf(
                            BaseItemKind.MOVIE,
                            BaseItemKind.SERIES,
                            BaseItemKind.EPISODE,
                            BaseItemKind.VIDEO,
                        ),
                    searchTerm = q,
                    limit = 60,
                )
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            error = "Search failed: ${ex.javaClass.simpleName}"
            results = emptyList()
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(top = 12.dp)) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Films, series, episodes…") },
            singleLine = true,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .glassSurface(shape = MobileGlassTokens.pillShape, scrim = 1f, elevation = 8.dp),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.White.copy(alpha = 0.7f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    cursorColor = Color.White,
                ),
        )
        when {
            query.isBlank() -> MessageLine("Search your Jellyfin library.")
            loading -> MessageLine("Searching…")
            error != null -> MessageLine(error!!, isError = true)
            results.isEmpty() -> MessageLine("Nothing in your library matches \"$query\".")
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(122.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(results, key = { it.id.toString() }) { item ->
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
