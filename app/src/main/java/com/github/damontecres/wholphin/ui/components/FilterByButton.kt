package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.TvShowStatus
import com.github.damontecres.wholphin.data.filter.CommunityRatingFilter
import com.github.damontecres.wholphin.data.filter.DecadeFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilterBy
import com.github.damontecres.wholphin.data.filter.DiscoverMovieContentRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverMovieGenreFilter
import com.github.damontecres.wholphin.data.filter.DiscoverMovieStudiosFilter
import com.github.damontecres.wholphin.data.filter.DiscoverRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvContentRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvGenreFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvStatusFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvStudiosFilter
import com.github.damontecres.wholphin.data.filter.FavoriteFilter
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.FilterVideoType
import com.github.damontecres.wholphin.data.filter.GenreFilter
import com.github.damontecres.wholphin.data.filter.ItemFilterBy
import com.github.damontecres.wholphin.data.filter.OfficialRatingFilter
import com.github.damontecres.wholphin.data.filter.PlayedFilter
import com.github.damontecres.wholphin.data.filter.StudioFilter
import com.github.damontecres.wholphin.data.filter.VideoTypeFilter
import com.github.damontecres.wholphin.data.filter.YearFilter
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import java.util.UUID

/**
 * Button for filtering data.
 *
 * Clicking on it will show a glass menu of filterable options. Many of these show a second menu when clicked.
 * The menus use [GlassMenuSheet], the same edge pane as the view options, so Back closes only the
 * menu instead of popping the page behind it.
 *
 * @see GetItemsFilter
 * @see ItemFilterBy
 */
@Composable
fun FilterByButton(
    filterOptions: List<ItemFilterBy<*>>,
    current: GetItemsFilter,
    onFilterChange: (GetItemsFilter) -> Unit,
    getPossibleValues: suspend (ItemFilterBy<*>) -> List<FilterValueOption>,
    modifier: Modifier = Modifier,
    onShow: ((Boolean) -> Unit)? = null,
) {
    var dropDown by remember { mutableStateOf(false) }
    var nestedDropDown by remember { mutableStateOf<ItemFilterBy<*>?>(null) }
    val filterCount = remember(current, filterOptions) { current.countFilters(filterOptions) }

    Box(modifier = modifier) {
        ExpandableFilterButton(
            filterCount = filterCount,
            onClick = {
                onShow?.invoke(true)
                dropDown = true
            },
            modifier = Modifier,
        )

        if (dropDown) {
            GlassMenuSheet(
                title = stringResource(R.string.filter),
                onDismissRequest = {
                    onShow?.invoke(false)
                    dropDown = false
                    nestedDropDown = null
                },
            ) {
                if (filterCount > 0) {
                    item(key = "remove_all") {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color.Red.copy(alpha = .8f),
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.remove),
                                    color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                onFilterChange.invoke(current.delete(filterOptions))
                                dropDown = false
                                onShow?.invoke(false)
                            },
                            interactionSource = interactionSource,
                            modifier = Modifier,
                        )
                    }
                    item(key = "remove_all_divider") {
                        HorizontalDivider()
                    }
                }
                itemsIndexed(
                    items = filterOptions,
                    key = { index, filterOption -> "$index-${filterOption.stringRes}" },
                ) { _, filterOption ->
                    val currentValue = remember(current, filterOption) { filterOption.get(current) }
                    TvDropdownMenuItem(
                        leadingIcon = {
                            if (currentValue != null) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Filter active",
                                )
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(filterOption.stringRes),
                            )
                        },
                        onClick = {
                            nestedDropDown = filterOption
                            dropDown = false
                        },
                        modifier = Modifier,
                    )
                }
            }
        }

        val nestedOption = nestedDropDown
        if (nestedOption != null) {
            val filterOption = nestedOption as ItemFilterBy<Any>
            val currentValue = filterOption.get(current)
            var possibleValues by remember(nestedOption) { mutableStateOf<List<FilterValueOption>?>(null) }
            LaunchedEffect(nestedOption) {
                possibleValues = getPossibleValues.invoke(filterOption)
            }
            GlassMenuSheet(
                title = stringResource(nestedOption.stringRes),
                onDismissRequest = {
                    nestedDropDown = null
                    dropDown = true
                },
            ) {
                if (currentValue != null) {
                    item(key = "remove_current") {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color.Red.copy(alpha = .8f),
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.remove),
                                    color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                onFilterChange.invoke(filterOption.set(null, current))
                                nestedDropDown = null
                                dropDown = true
                            },
                            interactionSource = interactionSource,
                            modifier = Modifier,
                        )
                    }
                    item(key = "remove_current_divider") {
                        HorizontalDivider()
                    }
                }

                val values = possibleValues
                if (values == null) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgress(Modifier.size(48.dp))
                        }
                    }
                } else if (values.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = stringResource(R.string.no_results))
                        }
                    }
                } else {
                    itemsIndexed(
                        items = values,
                        key = { index, value -> "$index-${value.name}" },
                    ) { index, value ->
                        val focusRequester = remember { FocusRequester() }
                        if (index == 0) {
                            LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                        }
                        val isSelected =
                            remember(currentValue) {
                                when (filterOption) {
                                    GenreFilter,
                                    StudioFilter,
                                    -> {
                                        (currentValue as? List<UUID>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    FavoriteFilter,
                                    PlayedFilter,
                                    -> {
                                        (currentValue as? Boolean) == value.name.toBoolean()
                                    }

                                    OfficialRatingFilter -> {
                                        (currentValue as? List<String>)
                                            .orEmpty()
                                            .contains(value.name)
                                    }

                                    VideoTypeFilter -> {
                                        (currentValue as? List<FilterVideoType>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    YearFilter,
                                    DecadeFilter,
                                    -> {
                                        (currentValue as? List<Int>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    CommunityRatingFilter -> {
                                        (currentValue as? Int) == value.value
                                    }
                                }
                            }
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            interactionSource = interactionSource,
                            leadingIcon = {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Filter active",
                                    )
                                }
                            },
                            text = {
                                if (filterOption == CommunityRatingFilter) {
                                    SimpleStarRating(
                                        "${value.name}+",
                                        starColor = if (focused) EmptyStarColor else FilledStarColor,
                                    )
                                } else {
                                    Text(
                                        text = value.name,
                                    )
                                }
                            },
                            onClick = {
                                val newFilter =
                                    when (filterOption) {
                                        GenreFilter,
                                        StudioFilter,
                                        -> {
                                            val list = (currentValue as? List<UUID>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as UUID)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        FavoriteFilter,
                                        PlayedFilter,
                                        -> {
                                            val played = value.name.toBoolean()
                                            filterOption.set(played, current)
                                        }

                                        OfficialRatingFilter -> {
                                            val list = (currentValue as? List<String>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.name)
                                                        } else {
                                                            add(value.name)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        VideoTypeFilter -> {
                                            val list =
                                                (currentValue as? List<FilterVideoType>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value)
                                                        } else {
                                                            add(value.value as FilterVideoType)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        YearFilter,
                                        DecadeFilter,
                                        -> {
                                            val list =
                                                (currentValue as? List<Int>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value)
                                                        } else {
                                                            add(value.value as Int)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        CommunityRatingFilter -> {
                                            filterOption.set(
                                                value.value as? Int,
                                                current,
                                            )
                                        }
                                    }

                                onFilterChange.invoke(newFilter)
                                if (!filterOption.supportMultiple) {
                                    nestedDropDown = null
                                    dropDown = true
                                }
                            },
                            modifier = Modifier.focusRequester(focusRequester),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableFilterButton(
    filterCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    iconColor: Color = Color.Unspecified,
) {
    val isFocused = interactionSource.collectIsFocusedAsState().value
    // Above a library's cards these controls float on the page artwork, not inside a pane, so
    // they take the same smoked capsule as the view-options disc beside them. Left as the
    // classic opaque chip they read as a different material in the same row — two greys and a
    // glass disc three across.
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    Button(
        onClick = onClick,
        modifier =
            modifier.requiredSizeIn(
                minWidth = MinButtonSize,
                minHeight = MinButtonSize,
                maxHeight = MinButtonSize,
            ),
        contentPadding = PaddingValues(0.dp), // DefaultButtonPadding,
        interactionSource = interactionSource,
        glassFilled = glass,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = if (filterCount > 0 || isFocused) (MinButtonSize - 12.dp) else MinButtonSize),
        ) {
            Text(
                text = stringResource(R.string.fa_filter),
                style = if (glass) GlassType.button else MaterialTheme.typography.titleSmall,
                color = iconColor,
                fontSize = 16.sp,
                fontFamily = FontAwesome,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        AnimatedVisibility(
            visible = filterCount > 0,
            enter =
                if (expressive) {
                    fadeIn(animationSpec = expressiveEffectsSpec()) +
                        expandHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeIn() + expandHorizontally()
                },
            exit =
                if (expressive) {
                    fadeOut(animationSpec = expressiveEffectsSpec()) +
                        shrinkHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeOut() + shrinkHorizontally()
                },
        ) {
            Text(
                text = filterCount.toString(),
                style = if (glass) GlassType.button else MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        AnimatedVisibility(
            visible = isFocused,
            enter =
                if (expressive) {
                    fadeIn(animationSpec = expressiveEffectsSpec()) +
                        expandHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeIn() + expandHorizontally()
                },
            exit =
                if (expressive) {
                    fadeOut(animationSpec = expressiveEffectsSpec()) +
                        shrinkHorizontally(animationSpec = expressiveSpatialSpec())
                } else {
                    fadeOut() + shrinkHorizontally()
                },
        ) {
            Text(
                text = stringResource(R.string.filter),
                style = if (glass) GlassType.button else MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
        }
    }
}

// TODO this all duplicated code from FilterByButton
@Composable
fun DiscoverFilterByButton(
    filterOptions: List<DiscoverFilterBy<*>>,
    current: DiscoverFilter,
    onFilterChange: (DiscoverFilter) -> Unit,
    getPossibleValues: suspend (DiscoverFilterBy<*>) -> List<FilterValueOption>,
    modifier: Modifier = Modifier,
    onShow: ((Boolean) -> Unit)? = null,
) {
    var dropDown by remember { mutableStateOf(false) }
    var nestedDropDown by remember { mutableStateOf<DiscoverFilterBy<*>?>(null) }
    val filterCount = remember(current, filterOptions) { current.countFilters(filterOptions) }

    Box(modifier = modifier) {
        ExpandableFilterButton(
            filterCount = filterCount,
            onClick = {
                onShow?.invoke(true)
                dropDown = true
            },
            modifier = Modifier,
        )

        if (dropDown) {
            GlassMenuSheet(
                title = stringResource(R.string.filter),
                onDismissRequest = {
                    onShow?.invoke(false)
                    dropDown = false
                    nestedDropDown = null
                },
            ) {
                if (filterCount > 0) {
                    item(key = "remove_all") {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color.Red.copy(alpha = .8f),
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.remove),
                                    color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                onFilterChange.invoke(current.delete(filterOptions))
                                dropDown = false
                                onShow?.invoke(false)
                            },
                            interactionSource = interactionSource,
                            modifier = Modifier,
                        )
                    }
                    item(key = "remove_all_divider") {
                        HorizontalDivider()
                    }
                }
                itemsIndexed(
                    items = filterOptions,
                    key = { index, filterOption -> "$index-${filterOption.stringRes}" },
                ) { _, filterOption ->
                    val currentValue = remember(current, filterOption) { filterOption.get(current) }
                    TvDropdownMenuItem(
                        leadingIcon = {
                            if (currentValue != null) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Filter active",
                                )
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(filterOption.stringRes),
                            )
                        },
                        onClick = {
                            nestedDropDown = filterOption
                            dropDown = false
                        },
                        modifier = Modifier,
                    )
                }
            }
        }

        val nestedOption = nestedDropDown
        if (nestedOption != null) {
            val filterOption = nestedOption as DiscoverFilterBy<Any>
            val currentValue = filterOption.get(current)
            var possibleValues by remember(nestedOption) { mutableStateOf<List<FilterValueOption>?>(null) }
            LaunchedEffect(nestedOption) {
                possibleValues = getPossibleValues.invoke(filterOption)
            }
            GlassMenuSheet(
                title = stringResource(nestedOption.stringRes),
                onDismissRequest = {
                    nestedDropDown = null
                    dropDown = true
                },
            ) {
                if (currentValue != null) {
                    item(key = "remove_current") {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color.Red.copy(alpha = .8f),
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.remove),
                                    color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                onFilterChange.invoke(filterOption.set(null, current))
                                nestedDropDown = null
                                dropDown = true
                            },
                            interactionSource = interactionSource,
                            modifier = Modifier,
                        )
                    }
                    item(key = "remove_current_divider") {
                        HorizontalDivider()
                    }
                }

                val values = possibleValues
                if (values == null) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgress(Modifier.size(48.dp))
                        }
                    }
                } else if (values.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = stringResource(R.string.no_results))
                        }
                    }
                } else {
                    itemsIndexed(
                        items = values,
                        key = { index, value -> "$index-${value.name}" },
                    ) { index, value ->
                        val focusRequester = remember { FocusRequester() }
                        if (index == 0) {
                            LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                        }

                        val isSelected =
                            remember(currentValue) {
                                when (filterOption) {
                                    DiscoverMovieGenreFilter,
                                    DiscoverTvGenreFilter,
                                    DiscoverMovieStudiosFilter,
                                    DiscoverTvStudiosFilter,
                                    -> {
                                        (currentValue as? List<Int>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverTvStatusFilter -> {
                                        (currentValue as? List<TvShowStatus>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverMovieContentRatingFilter,
                                    DiscoverTvContentRatingFilter,
                                    -> {
                                        (currentValue as? List<String>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverRatingFilter -> {
                                        (currentValue as? Int) == value.value
                                    }
                                }
                            }
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            interactionSource = interactionSource,
                            leadingIcon = {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Filter active",
                                    )
                                }
                            },
                            text = {
                                if (filterOption == DiscoverRatingFilter) {
                                    SimpleStarRating(
                                        "${value.name}+",
                                        starColor = if (focused) EmptyStarColor else FilledStarColor,
                                    )
                                } else {
                                    Text(
                                        text = value.name,
                                    )
                                }
                            },
                            onClick = {
                                val newFilter =
                                    when (filterOption) {
                                        DiscoverMovieGenreFilter,
                                        DiscoverTvGenreFilter,
                                        DiscoverMovieStudiosFilter,
                                        DiscoverTvStudiosFilter,
                                        -> {
                                            val list = (currentValue as? List<Int>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as Int)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverTvStatusFilter -> {
                                            val list =
                                                (currentValue as? List<TvShowStatus>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as TvShowStatus)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverMovieContentRatingFilter,
                                        DiscoverTvContentRatingFilter,
                                        -> {
                                            val list = (currentValue as? List<String>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as String)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverRatingFilter -> {
                                            filterOption.set(
                                                value.value as? Int,
                                                current,
                                            )
                                        }
                                    }

                                onFilterChange.invoke(newFilter)
                                if (!filterOption.supportMultiple) {
                                    nestedDropDown = null
                                    dropDown = true
                                }
                            },
                            modifier = Modifier.focusRequester(focusRequester),
                        )
                    }
                }
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun ExpandableFilterButtonPreview() {
    WholphinTheme {
        Column {
            ExpandableFilterButton(
                filterCount = 2,
                onClick = {},
            )

            ExpandableFilterButton(
                filterCount = 0,
                onClick = {},
            )
        }
    }
}
