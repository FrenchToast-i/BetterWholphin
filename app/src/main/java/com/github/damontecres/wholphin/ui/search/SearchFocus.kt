package com.github.damontecres.wholphin.ui.search

import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Where D-pad Down from the search field should go.
 *
 * The target is resolved from the state the page is actually drawing, not from a fixed row
 * number: combined results live in a grid row, per-type results are a row per type, an empty
 * library offers the TMDB shelf, and an empty query offers recent searches or trending.
 */
internal sealed interface SearchDownTarget {
    data object RecentSearch : SearchDownTarget
    data object Trending : SearchDownTarget
    data object TmdbShelf : SearchDownTarget
    data class ResultRow(val rowIndex: Int) : SearchDownTarget
}

/**
 * Where an explicit search should hand focus once its results arrive.
 */
internal sealed interface SearchFocusLanding {
    data class ResultRow(val rowIndex: Int) : SearchFocusLanding
    data object TmdbShelf : SearchFocusLanding
    data object Waiting : SearchFocusLanding
    data object Nothing : SearchFocusLanding
}

internal fun searchDownTarget(
    query: String,
    isLibraryTab: Boolean,
    combinedMode: Boolean,
    includedSearchableTypes: List<BaseItemKind>,
    results: Map<BaseItemKind, SearchResult>,
    combinedResult: SearchResult,
    seerrResult: SearchResult,
    discoverVisible: Boolean,
    hasRecentSearches: Boolean,
    livingRoom: Boolean,
): SearchDownTarget? {
    if (query.isBlank()) {
        return when {
            hasRecentSearches -> SearchDownTarget.RecentSearch
            !livingRoom -> SearchDownTarget.Trending
            else -> null
        }
    }
    if (!isLibraryTab) {
        return if (combinedMode && seerrResult.isNonEmptySuccess()) {
            SearchDownTarget.ResultRow(SEERR_ROW)
        } else {
            null
        }
    }
    if (combinedMode) {
        return when {
            combinedResult is SearchResult.Success && combinedResult.items.isNotEmpty() ->
                SearchDownTarget.ResultRow(COMBINED_ROW)
            combinedResult is SearchResult.Success && combinedResult.items.isEmpty() ->
                SearchDownTarget.TmdbShelf
            else -> null
        }
    }
    val firstRow =
        includedSearchableTypes.indexOfFirst { type ->
            results[type].isNonEmptySuccess()
        }
    return when {
        firstRow >= 0 -> SearchDownTarget.ResultRow(RESULTS_START + firstRow)
        discoverVisible && seerrResult.isNonEmptySuccess() ->
            SearchDownTarget.ResultRow(SEERR_ROW)
        includedSearchableTypes.isNotEmpty() &&
            includedSearchableTypes.all { type ->
                (results[type] as? SearchResult.Success)?.items?.isEmpty() == true
            } -> SearchDownTarget.TmdbShelf
        else -> null
    }
}

internal fun searchFocusLanding(
    isLibraryTab: Boolean,
    combinedMode: Boolean,
    includedSearchableTypes: List<BaseItemKind>,
    results: Map<BaseItemKind, SearchResult>,
    combinedResult: SearchResult,
    seerrResult: SearchResult,
    discoverVisible: Boolean,
): SearchFocusLanding {
    if (!isLibraryTab) {
        return when {
            seerrResult == SearchResult.Searching -> SearchFocusLanding.Waiting
            seerrResult.isNonEmptySuccess() -> SearchFocusLanding.ResultRow(SEERR_ROW)
            else -> SearchFocusLanding.Nothing
        }
    }
    if (combinedMode) {
        return when {
            combinedResult == SearchResult.Searching -> SearchFocusLanding.Waiting
            combinedResult is SearchResult.Success && combinedResult.items.isNotEmpty() ->
                SearchFocusLanding.ResultRow(COMBINED_ROW)
            combinedResult is SearchResult.Success -> SearchFocusLanding.TmdbShelf
            else -> SearchFocusLanding.Nothing
        }
    }
    if (includedSearchableTypes.isEmpty()) return SearchFocusLanding.Nothing
    var allSettledEmpty = true
    for ((index, type) in includedSearchableTypes.withIndex()) {
        when (val result = results[type] ?: SearchResult.Searching) {
            SearchResult.Searching -> return SearchFocusLanding.Waiting
            is SearchResult.Success -> {
                if (result.items.isNotEmpty()) {
                    return SearchFocusLanding.ResultRow(RESULTS_START + index)
                }
            }
            is SearchResult.SuccessSeerr -> {
                if (result.items.isNotEmpty()) {
                    return SearchFocusLanding.ResultRow(RESULTS_START + index)
                }
            }
            is SearchResult.Error,
            SearchResult.NoQuery,
            -> allSettledEmpty = false
        }
    }
    if (allSettledEmpty) return SearchFocusLanding.TmdbShelf
    if (discoverVisible) {
        return when {
            seerrResult == SearchResult.Searching -> SearchFocusLanding.Waiting
            seerrResult.isNonEmptySuccess() -> SearchFocusLanding.ResultRow(SEERR_ROW)
            else -> SearchFocusLanding.Nothing
        }
    }
    return SearchFocusLanding.Nothing
}

/**
 * Whether a per-type result draws a row in the Search results list.
 *
 * An empty [SearchResult.Success] or [SearchResult.SuccessSeerr], and [SearchResult.NoQuery],
 * draw nothing. The page must not give them a LazyColumn item: Compose's beyond-bounds focus
 * search only lays out a couple of items past the focused one, so zero-height items between the
 * TMDB shelf and the Discover shelf used up that budget and Down stopped on the TMDB shelf.
 * [SearchResult.Searching] and [SearchResult.Error] still draw their placeholder.
 */
internal fun SearchResult?.drawsRow(): Boolean =
    when (this) {
        is SearchResult.Success -> items.isNotEmpty()
        is SearchResult.SuccessSeerr -> items.isNotEmpty()
        is SearchResult.Error,
        SearchResult.Searching,
        -> true
        SearchResult.NoQuery,
        null,
        -> false
    }

private fun SearchResult?.isNonEmptySuccess(): Boolean =
    when (this) {
        is SearchResult.Success -> items.isNotEmpty()
        is SearchResult.SuccessSeerr -> items.isNotEmpty()
        else -> false
    }
