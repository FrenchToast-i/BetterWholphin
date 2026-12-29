package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.cards.ViewMoreCard
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.components.isPhonePortrait
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState

@Composable
fun DiscoverRow(
    row: DiscoverRowData,
    onClickItem: (Int, DiscoverItem) -> Unit,
    onLongClickItem: (Int, DiscoverItem) -> Unit,
    onCardFocus: (Int) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    enableViewMore: Boolean = false,
    onClickViewMore: () -> Unit = {},
) {
    when (val state = row.items) {
        is DataLoadingState.Error -> {
            ErrorMessage(state.message, state.exception, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            val glass = LocalLiquidGlass.current
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier,
            ) {
                ItemRowTitle(row.title.getString())
                Text(
                    text = stringResource(R.string.loading),
                    style = if (glass) GlassType.meta else MaterialTheme.typography.titleMedium,
                    color = if (glass) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        is DataLoadingState.Success<List<DiscoverItem>> -> {
            DiscoverItemRow(
                title = row.title.getString(),
                items = state.data,
                onClickItem = onClickItem,
                onLongClickItem = onLongClickItem,
                onCardFocus = onCardFocus,
                enableViewMore = enableViewMore,
                onClickViewMore = onClickViewMore,
                modifier = modifier.focusRequester(focusRequester),
            )
        }
    }
}

@Composable
fun DiscoverItemRow(
    title: String,
    items: List<DiscoverItem?>,
    onClickItem: (Int, DiscoverItem) -> Unit,
    onLongClickItem: (Int, DiscoverItem) -> Unit,
    onCardFocus: (Int) -> Unit,
    enableViewMore: Boolean,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    onClickViewMore: () -> Unit = {},
) {
    val glass = LocalLiquidGlass.current
    // Glass pages sit inside the shell's screen inset, so the row's edge padding is zero to keep
    // the first card on the same left edge as the page heading (same rule as ItemRow).
    val edgePadding = if (glass) 0.dp else horizontalPadding
    val state = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val focusRequester = remember { FocusRequester() }
    var position by rememberInt()

    val currentOnClickItem by rememberUpdatedState(onClickItem)
    val currentOnLongClickItem by rememberUpdatedState(onLongClickItem)
    val currentOnCardFocus by rememberUpdatedState(onCardFocus)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier.focusProperties {
                onEnter = {
                    // Resume on the card the viewer was on; see ItemRow.
                    if (!firstFocus.tryRequestFocus("row resume")) {
                        focusRequester.tryRequestFocus("row start")
                    }
                }
            },
    ) {
        ItemRowTitle(title)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // On a portrait phone the card height is capped to the screen, but a page with
            // horizontal padding (Discover's 16dp list inset) leaves less room than that
            // formula assumes; size the three cards to the width the row actually gets so the
            // third card is not sliced at the right edge.
            val phoneWidth: Dp? =
                if (isPhonePortrait() && maxWidth.value > 0f) {
                    val available = maxWidth - edgePadding * 2 - horizontalPadding * 2
                    (available / 3).coerceAtLeast(64.dp)
                } else {
                    null
                }
            LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(horizontalPadding),
            contentPadding = PaddingValues(horizontal = edgePadding, vertical = 8.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusGroup()
                    .focusRestorer(firstFocus)
                    .focusRequester(focusRequester),
        ) {
            itemsIndexed(items) { index, item ->
                val cardModifier =
                    remember(index, position) {
                        (if (index == position) Modifier.focusRequester(firstFocus) else Modifier)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    position = index
                                    currentOnCardFocus.invoke(index)
                                }
                            }
                    }

                val onClick =
                    remember(index, item) {
                        {
                            position = index
                            if (item != null) currentOnClickItem(index, item)
                        }
                    }

                val onLongClick =
                    remember(index, item) {
                        {
                            position = index
                            if (item != null) currentOnLongClickItem(index, item)
                        }
                    }

                DiscoverItemCard(
                    item = item,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    showOverlay = true,
                    phoneWidth = phoneWidth,
                    modifier = cardModifier.expressiveAnimateItem(this),
                )
            }
            if (enableViewMore) {
                item {
                    ViewMoreCard(
                        onClick =
                            remember {
                                {
                                    position = items.size
                                    onClickViewMore.invoke()
                                }
                            },
                        onLongClick = {},
                        modifier =
                            Modifier
                                .expressiveAnimateItem(this)
                                .ifElse(items.size == position, Modifier.focusRequester(firstFocus))
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        currentOnCardFocus.invoke(items.size)
                                    }
                                },
                    )
                }
            }
            }
        }
    }
}
