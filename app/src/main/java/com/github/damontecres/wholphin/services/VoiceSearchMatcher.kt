package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Picks the library item a spoken title most likely means.
 *
 * The TV assistant sends the raw words as the search term; the library returns everything whose
 * name contains them. An exact name beats a prefix, a prefix beats a word start, and a word start
 * beats a loose substring. Ties prefer a film or series over a single episode, which is the page
 * a viewer means by a show's name.
 */
internal fun chooseVoiceMatch(query: String, items: List<BaseItemDto>): BaseItemDto? {
    val normalizedQuery = normalizeTitle(query)
    if (normalizedQuery.isBlank()) return null
    val allowed = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE)
    return items
        .filter { it.type in allowed }
        .mapNotNull { dto ->
            val score = titleMatchScore(normalizedQuery, dto.name.orEmpty()) ?: return@mapNotNull null
            Triple(dto, score, typeRank(dto.type))
        }.minWithOrNull(
            compareBy(
                { it.second },
                { it.third },
                { it.first.name?.length ?: Int.MAX_VALUE },
                { it.first.name.orEmpty() },
            ),
        )?.first
}

internal fun normalizeTitle(value: String): String =
    value
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

internal fun titleMatchScore(query: String, name: String): Int? {
    val q = normalizeTitle(query)
    val n = normalizeTitle(name)
    if (q.isBlank() || n.isBlank()) return null
    return when {
        n == q -> 0
        n.startsWith(q) -> 1
        n.split(' ').any { it.startsWith(q) } -> 2
        n.contains(q) -> 3
        else -> null
    }
}

private fun typeRank(type: BaseItemKind?): Int =
    when (type) {
        BaseItemKind.MOVIE -> 0
        BaseItemKind.SERIES -> 1
        BaseItemKind.EPISODE -> 2
        else -> 3
    }
