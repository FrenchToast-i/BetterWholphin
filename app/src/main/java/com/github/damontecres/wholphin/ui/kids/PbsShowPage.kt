package com.github.damontecres.wholphin.ui.kids

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.tryRequestFocus

/**
 * One PBS KIDS show, as the site draws it: the show's own videos under its name.
 *
 * Everything here comes from PBS KIDS, and a video plays from PBS's stream when the library does
 * not have it. The page shares the Kids page's sky, so a show feels like a room inside it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PbsShowPage(
    destination: Destination.PbsShowPage,
    modifier: Modifier = Modifier,
    viewModel: PbsShowViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(destination.slug) { viewModel.load(destination.slug, destination.title) }
    val glass = LocalLiquidGlass.current
    val topInset = if (glass && !com.github.damontecres.wholphin.ui.components.isPhoneLayout()) GlassTokens.contentTop else 0.dp

    Box(modifier.fillMaxSize().background(PbsKids.Cyan)) {
        if (glass) {
            // Same blue strip as the shelf: the floating glass bar keeps its contrast over the
            // show page too, instead of white labels sitting on bright cyan.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(topInset)
                    .background(PbsKids.Blue),
            )
        }
        Column(Modifier.fillMaxSize().padding(top = topInset)) {
            ShowHeader(
                title = destination.title,
                image = state.heroImage,
                total = state.items.size,
            )
            when {
                state.loading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (LocalMaterialExpressive.current) {
                            LoadingIndicator(color = PbsKids.Blue, modifier = Modifier.size(40.dp))
                        } else {
                            CircularProgressIndicator(color = PbsKids.Blue, modifier = Modifier.size(40.dp))
                        }
                    }
                }

                state.items.isEmpty() -> {
                    val retryFocus = remember { FocusRequester() }
                    LaunchedEffect(state.error) {
                        if (state.error) {
                            repeat(12) {
                                if (retryFocus.tryRequestFocus()) return@LaunchedEffect
                                kotlinx.coroutines.delay(50)
                            }
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(start = 32.dp, end = 32.dp, bottom = 48.dp),
                    ) {
                        Text(
                            text =
                                stringResource(
                                    if (state.error) R.string.kids_error_title else R.string.pbs_show_empty,
                                ),
                            color = PbsKids.Ink,
                            fontFamily = PbsSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 48.dp),
                        )
                        KidsButton(
                            text = stringResource(R.string.retry),
                            onClick = { viewModel.retry() },
                            modifier = Modifier.focusRequester(retryFocus),
                        )
                    }
                }

                else -> {
                    val firstFocus = remember { FocusRequester() }
                    LaunchedEffect(state.items.isNotEmpty()) {
                        if (state.items.isNotEmpty()) {
                            // Coming from the shelf the focused tile is gone, so hand focus to the
                            // first video instead of leaving the remote pointing at nothing.
                            repeat(12) {
                                if (firstFocus.tryRequestFocus()) return@LaunchedEffect
                                kotlinx.coroutines.delay(50)
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(SHOW_COLUMNS),
                        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                            Box(Modifier.fillMaxWidth().expressiveAnimateItem(this)) {
                                PbsVideoTile(
                                    item = item,
                                    onPlay = { viewModel.play(item) },
                                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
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
private fun ShowHeader(
    title: String,
    image: String?,
    total: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 12.dp, bottom = 18.dp),
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.95f)),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column {
            Text(
                text = title.uppercase(),
                color = PbsKids.Blue,
                fontFamily = PbsHeadline,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                letterSpacing = 0.4.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun PbsVideoTile(
    item: BaseItem,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(18.dp)
    Column(modifier) {
        Card(
            onClick = onPlay,
            onLongClick = {},
            shape = CardDefaults.shape(shape),
            border =
                CardDefaults.border(
                    border = Border(BorderStroke(3.dp, Color.White), shape = shape),
                    focusedBorder = Border(BorderStroke(5.dp, PbsKids.Yellow), shape = shape),
                ),
            scale = CardDefaults.scale(focusedScale = 1.04f, pressedScale = 0.98f),
            colors = CardDefaults.colors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        ) {
            if (item.imageUrlOverride != null) {
                AsyncImage(
                    model = item.imageUrlOverride,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(PbsKids.Blue),
                ) {
                    Text(
                        text = item.name?.take(1).orEmpty(),
                        color = Color.White,
                        fontFamily = PbsHeadline,
                        fontWeight = FontWeight.Bold,
                        fontSize = 40.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.name.orEmpty(),
            color = PbsKids.Ink,
            fontFamily = PbsSans,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        item.durationLabel()?.let {
            Text(
                text = it,
                color = PbsKids.Ink.copy(alpha = 0.7f),
                fontFamily = PbsSans,
                fontSize = 12.sp,
            )
        }
    }
}

/** The card's running time, worded the way the site words it. */
private fun BaseItem.durationLabel(): String? {
    val minutes = (data.runTimeTicks ?: return null) / 10_000_000L / 60
    if (minutes <= 0) return null
    return if (minutes >= 60) "${minutes / 60} hr ${minutes % 60} min" else "$minutes min"
}

private const val SHOW_COLUMNS = 4
