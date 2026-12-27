package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.cards.GenreCard
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.components.Genre
import com.github.damontecres.wholphin.ui.util.StringProvider
import com.github.damontecres.wholphin.util.DataLoadingState

@Composable
fun DiscoverGenreRow(
    title: StringProvider,
    items: DataLoadingState<List<Genre>>,
    onClickItem: (Int, Genre) -> Unit,
    onCardFocus: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongClickItem: (Int, Genre) -> Unit = { _, _ -> },
) {
    when (items) {
        is DataLoadingState.Error -> {
            ErrorMessage(items.message, items.exception, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            val glass = LocalLiquidGlass.current
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier,
            ) {
                ItemRowTitle(title.getString())
                Text(
                    text = stringResource(R.string.loading),
                    style = if (glass) GlassType.meta else MaterialTheme.typography.titleMedium,
                    color = if (glass) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        is DataLoadingState.Success<List<Genre>> -> {
            ItemRow(
                title = title.getString(),
                items = items.data,
                onClickItem = onClickItem,
                onLongClickItem = onLongClickItem,
                cardContent = { index, item, mod, onClick, onLongClick ->
                    GenreCard(
                        genre = item,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        modifier =
                            mod
                                .then(
                                    if (com.github.damontecres.wholphin.ui.components.isPhonePortrait()) {
                                        Modifier
                                    } else {
                                        Modifier.height(Cards.heightEpisode)
                                    },
                                )
                                .onFocusChanged {
                                    if (it.isFocused) onCardFocus.invoke(index)
                                },
                    )
                },
                modifier = modifier,
                horizontalPadding = 16.dp,
                showViewMore = false,
                viewMoreCardContent = {},
            )
        }
    }
}
