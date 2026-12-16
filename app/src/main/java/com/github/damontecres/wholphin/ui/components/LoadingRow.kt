package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.SeasonCard
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.util.RowLoadingState
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer

@Composable
fun LoadingRow(
    title: String,
    state: RowLoadingState,
    rowIndex: Int,
    position: RowColumn,
    focusRequester: FocusRequester,
    onClickItem: (Int, BaseItem) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    modifier: Modifier = Modifier,
    showIfEmpty: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    cardContent: @Composable (
        index: Int,
        item: BaseItem?,
        modifier: Modifier,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
    ) -> Unit = @Composable { index, item, mod, onClick, onLongClick ->
        SeasonCard(
            item = item,
            onClick = {
                onClickPosition.invoke(RowColumn(rowIndex, index))
                onClick.invoke()
            },
            onLongClick = onLongClick,
            imageHeight = Cards.height2x3,
            modifier =
                mod
                    .ifElse(
                        position.row == rowIndex && position.column == index,
                        Modifier.focusRequester(focusRequester),
                    ),
        )
    },
) {
    when (val r = state) {
        is RowLoadingState.Error -> {
            LoadingRowPlaceholder(
                title = title,
                message = r.localizedMessage,
                messageColor = MaterialTheme.colorScheme.error,
                modifier = Modifier,
            )
        }

        RowLoadingState.Pending,
        RowLoadingState.Loading,
        -> {
            if (LocalMaterialExpressive.current) {
                LoadingRowSkeleton(
                    title = title,
                    modifier = modifier,
                    horizontalPadding = horizontalPadding,
                )
            } else {
                LoadingRowPlaceholder(
                    title = title,
                    message = stringResource(R.string.loading),
                    modifier = modifier,
                )
            }
        }

        is RowLoadingState.Success -> {
            if (r.items.isNotEmpty()) {
                ItemRow(
                    title = title,
                    items = r.items,
                    onClickItem = onClickItem,
                    onLongClickItem = { _, _ -> },
                    modifier = modifier,
                    cardContent = cardContent,
                    horizontalPadding = horizontalPadding,
                )
            } else if (showIfEmpty) {
                LoadingRowPlaceholder(
                    title = title,
                    message = stringResource(R.string.no_results),
                    modifier = modifier,
                )
            }
        }
    }
}

/**
 * The row while its request is in flight: the real heading, then a line of shimmering poster
 * skeletons shaped like the cards that will replace them.
 *
 * The shimmer is a third-party Compose modifier (compose-shimmer) rather than a hand-rolled
 * gradient sweep. With reduced motion it draws a still placeholder instead of moving light.
 */
@Composable
private fun LoadingRowSkeleton(
    title: String,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
) {
    val glass = LocalLiquidGlass.current
    val reduced = LocalReduceMotion.current
    val shimmer = rememberShimmer(shimmerBounds = ShimmerBounds.View)
    val skeletonColor =
        if (glass) {
            Color.White.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(bottom = 32.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = horizontalPadding),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(horizontalPadding),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (glass) 0.dp else horizontalPadding)
                    .then(if (reduced) Modifier else Modifier.shimmer(shimmer)),
        ) {
            val posterWidth = Cards.height2x3 * (2f / 3f)
            // Glass posters round to the glass card radius; classic posters use Expressive.
            val posterShape = if (glass) RoundedCornerShape(GlassTokens.cardRadius) else ExpressiveTokens.cardShape
            repeat(6) {
                Box(
                    modifier =
                        Modifier
                            .width(posterWidth)
                            .height(Cards.height2x3)
                            .clip(posterShape)
                            .background(skeletonColor),
                )
            }
        }
    }
}

@Composable
fun LoadingRowPlaceholder(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    messageColor: Color = Color.Unspecified,
) {
    // A row's title and its "nothing here" line sit straight on the artwork. The glass scheme's
    // onBackground is a dark ink, which is invisible there — and a placeholder is exactly what a
    // viewer sees when a row is still loading, so it cannot be the one unreadable thing on the page.
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(bottom = 32.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color =
                when {
                    messageColor != Color.Unspecified -> messageColor
                    glass -> Color.White.copy(alpha = 0.66f)
                    else -> MaterialTheme.colorScheme.onBackground
                },
        )
    }
}
