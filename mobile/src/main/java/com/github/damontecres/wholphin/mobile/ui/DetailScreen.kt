package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.github.damontecres.wholphin.mobile.core.RemoteController
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import java.util.UUID

@Composable
fun DetailScreen(
    container: MobileContainer,
    state: MobileState,
    itemId: String,
    onBack: () -> Unit,
    onPlayPhone: (BaseItemDto, Long, String?) -> Unit,
    onOpenRemote: () -> Unit,
    onBackdrop: (String?) -> Unit,
    onModeChange: (PlayerMode) -> Unit,
    onSelectTv: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var item by remember { mutableStateOf<BaseItemDto?>(null) }
    var episodes by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(itemId) {
        loading = true
        error = null
        try {
            val id = UUID.fromString(itemId)
            val loaded = container.fetchItem(id)
            item = loaded
            onBackdrop(container.imageUrl(loaded, ImageType.BACKDROP, 1280))
            if (loaded.type == BaseItemKind.SERIES || loaded.type == BaseItemKind.SEASON) {
                episodes = runCatching { container.fetchEpisodes(id) }.getOrDefault(emptyList())
            } else {
                episodes = emptyList()
            }
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            error = "Could not load this title: ${ex.javaClass.simpleName}"
        }
        loading = false
    }

    val current = item
    if (loading && current == null) {
        LoadingBox()
        return
    }
    if (error != null || current == null) {
        Column(Modifier.fillMaxSize()) {
            GlassTopRow(title = "Details", onBack = onBack)
            MessageLine(error ?: "Nothing here.", isError = true)
        }
        return
    }

    val backdropUrl = container.imageUrl(current, ImageType.BACKDROP, 1280)
    val posterUrl = container.imageUrl(current, ImageType.PRIMARY, 420)
    fun play(target: BaseItemDto) {
        val position = resumeMs(target)
        if (state.mode == PlayerMode.TV && state.selectedTv != null) {
            scope.launch {
                if (container.playOnTv(target.id, position)) {
                    onOpenRemote()
                }
            }
        } else {
            onPlayPhone(target, position, container.imageUrl(target, ImageType.BACKDROP, 1280))
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                if (backdropUrl != null) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = current.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(Modifier.fillMaxSize().padding(top = 4.dp)) {
                    GlassTopRow(title = "", onBack = onBack)
                }
            }
        }
        item {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .glassSurface(scrim = 1f, elevation = 14.dp)
                        .padding(18.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (posterUrl != null) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = current.name,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .height(150.dp)
                                    .fillMaxWidth(0.28f)
                                    .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = container.itemTitle(current),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = metaLine(current)
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        val seriesLine =
                            listOfNotNull(
                                current.seriesName,
                                current.indexNumber?.let { n ->
                                    val s = current.parentIndexNumber
                                    if (s != null) "S${s}E$n" else "Episode $n"
                                },
                            ).joinToString(" · ")
                        if (seriesLine.isNotBlank() && current.type == BaseItemKind.EPISODE) {
                            Text(
                                text = seriesLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val overview = current.overview
                if (!overview.isNullOrBlank()) {
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                val resuming = resumeMs(current) > 0L
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (current.type == BaseItemKind.MOVIE ||
                        current.type == BaseItemKind.EPISODE ||
                        current.type == BaseItemKind.VIDEO
                    ) {
                        GlassPillButton(
                            text =
                                when {
                                    state.mode == PlayerMode.TV -> if (resuming) "Resume on TV" else "Play on TV"
                                    resuming -> "Resume"
                                    else -> "Play"
                                },
                            onClick = { play(current) },
                            prominent = true,
                        )
                    }
                    if (state.hasTv) {
                        GlassPillButton(
                            text = "Play on TV",
                            onClick = {
                                scope.launch {
                                    if (container.playOnTv(current.id, resumeMs(current))) {
                                        onOpenRemote()
                                    }
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ModeToggle(mode = state.mode, hasTv = state.hasTv, onModeChange = onModeChange)
                if (state.tvDevices.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.tvDevices.forEach { device ->
                            GlassPillButton(
                                text = device.displayName,
                                onClick = { onSelectTv(device.id) },
                                prominent = state.selectedTv?.id == device.id,
                            )
                        }
                    }
                }
            }
        }
        if (episodes.isNotEmpty()) {
            item {
                SectionTitle(
                    title = if (current.type == BaseItemKind.SEASON) "Episodes" else "Episodes",
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            items(episodes, key = { it.id.toString() }) { episode ->
                val epShape = MobileGlassTokens.cardShape
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .glassSurface(shape = epShape, scrim = 1f, elevation = 6.dp)
                            .clip(epShape)
                            .clickable { play(episode) }
                            .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val thumb = container.imageUrl(episode, ImageType.PRIMARY, 300)
                    if (thumb != null) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = episode.name,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .height(64.dp)
                                    .fillMaxWidth(0.24f)
                                    .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        val label =
                            buildString {
                                val s = episode.parentIndexNumber
                                val e = episode.indexNumber
                                if (s != null || e != null) {
                                    if (s != null) append("S$s")
                                    if (e != null) append("E$e")
                                    append(" · ")
                                }
                                append(episode.name ?: "Episode")
                            }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val progress = progressFraction(episode)
                        if (progress > 0f) {
                            val remaining = ((episode.runTimeTicks ?: 0L) / 10_000L) - resumeMs(episode)
                            Text(
                                text = "Resume · ${RemoteController.formatTime(remaining)} left",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        } else {
                            val r = runtimeLabel(episode)
                            if (r.isNotBlank()) {
                                Text(
                                    text = r,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
