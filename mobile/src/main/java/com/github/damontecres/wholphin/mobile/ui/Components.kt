package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.core.PlayerMode
import com.github.damontecres.wholphin.mobile.core.RemoteController
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType

@Composable
fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    enabled: Boolean = true,
    contentColor: Color? = null,
) {
    val shape = MobileGlassTokens.pillShape
    val tint = if (prominent) Color.White.copy(alpha = 0.94f) else Color.Transparent
    Box(
        modifier =
            modifier
                .glassSurface(shape = shape, tint = tint, elevation = 8.dp)
                .clip(shape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color =
                contentColor
                    ?: if (prominent) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = Color.White,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White)
    }
}

@Composable
fun MessageLine(
    text: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    Text(
        text = text,
        color = if (isError) Color(0xFFFF8A8F) else Color.White.copy(alpha = 0.72f),
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
fun ModeToggle(
    mode: PlayerMode,
    hasTv: Boolean,
    onModeChange: (PlayerMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!hasTv) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Play on",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.7f),
        )
        GlassPillButton(
            text = "Phone",
            onClick = { onModeChange(PlayerMode.PHONE) },
            prominent = mode == PlayerMode.PHONE,
        )
        GlassPillButton(
            text = "TV",
            onClick = { onModeChange(PlayerMode.TV) },
            prominent = mode == PlayerMode.TV,
        )
    }
}

fun runtimeLabel(item: BaseItemDto): String {
    val ms = (item.runTimeTicks ?: 0L) / 10_000L
    if (ms <= 0L) return ""
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

fun metaLine(item: BaseItemDto): String =
    listOfNotNull(
        item.productionYear?.toString(),
        item.officialRating,
        runtimeLabel(item).takeIf { it.isNotBlank() },
        item.communityRating?.let { "★ %.1f".format(it) },
    ).joinToString(" · ")

fun resumeMs(item: BaseItemDto): Long =
    ((item.userData?.playbackPositionTicks ?: 0L) / 10_000L).coerceAtLeast(0L)

fun progressFraction(item: BaseItemDto): Float {
    val position = item.userData?.playbackPositionTicks ?: 0L
    val total = item.runTimeTicks ?: 0L
    if (position <= 0L || total <= 0L) return 0f
    return (position.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

@Composable
fun PosterCard(
    item: BaseItemDto,
    container: MobileContainer,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 136.dp,
) {
    val url = container.imageUrl(item, ImageType.PRIMARY, 420)
    Column(
        modifier =
            modifier
                .width(width)
                .clickable(onClick = onClick),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(width * 1.5f)
                    .glassSurface(shape = MobileGlassTokens.cardShape, tint = Color.Black.copy(alpha = 0.16f), elevation = 6.dp)
                    .clip(MobileGlassTokens.cardShape),
        ) {
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val fraction = progressFraction(item)
            if (fraction > 0f) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = container.itemTitle(item),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = item.seriesName?.takeIf { item.type.name == "EPISODE" } ?: metaLine(item)
        if (!sub.isNullOrBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ItemShelf(
    title: String,
    items: List<BaseItemDto>,
    container: MobileContainer,
    onOpenItem: (BaseItemDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id.toString() }) { item ->
                PosterCard(item = item, container = container, onClick = { onOpenItem(item) })
            }
        }
    }
}

@Composable
fun GlassTopRow(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            GlassPillButton(text = "Back", onClick = onBack, modifier = Modifier.padding(end = 10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Suppress("unused")
private fun formatRemoteTime(ms: Long?) = RemoteController.formatTime(ms)
