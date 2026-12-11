package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The library's winter shelf.
 *
 * The home page already has a lead, a live rail, Keep Going, New and For You. What it never had is
 * the season: a shelf of the Christmas films the household owns, which every December means a
 * search for the same eight names by hand. This asks the library once, by genre, and draws what
 * comes back.
 *
 * It is a query, not a list: the shelf follows the library, so a film added in December joins it,
 * and one that is not Christmas never does. Every card is real and playable, which is the rule
 * every other shelf on the page follows.
 *
 * The row is allowed to be absent. A library with no Christmas films gets no heading, and a server
 * that is slow gets silence rather than an error between two rows.
 */
@Singleton
class HolidayService
    @Inject
    constructor(
        private val api: ApiClient,
    ) {
        suspend fun recommendations(
            userId: UUID,
            limit: Int = MAX_ITEMS,
        ): List<BaseItem>? {
            val items =
                try {
                    api.itemsApi
                        .getItems(
                            userId = userId,
                            recursive = true,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                            genres = GENRES,
                            sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            fields = FIELDS,
                            limit = limit,
                        ).content.items
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Holiday shelf unavailable: %s", ex.javaClass.simpleName)
                    return null
                }
            if (items.size < MIN_ITEMS) return null
            return items.map { BaseItem(it, true) }
        }

        /** Whether a genre name is the holiday genre, for tests and for the shelf's copy. */
        fun isHolidayGenre(name: String): Boolean = name.trim().lowercase() in GENRE_KEYS

        companion object {
            /** Fewer than this looks like a failed query, not a shelf worth a heading. */
            const val MIN_ITEMS = 4

            /** Only what the poster and its badge need to draw. */
            internal val FIELDS =
                listOf(
                    ItemFields.GENRES,
                    ItemFields.OVERVIEW,
                    ItemFields.SORT_NAME,
                    ItemFields.MEDIA_SOURCE_COUNT,
                    ItemFields.CAN_DELETE,
                    ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                )

            /**
             * What a Christmas film is tagged with, as the metadata agents write it. One server
             * spells it "Holiday", another "Christmas"; both are the genre, and the Jellyfin query
             * matches any of them.
             */
            internal val GENRES = listOf("Holiday", "Christmas")

            /** At most two rows' worth: a longer shelf stops being a shelf. */
            const val MAX_ITEMS = 20

            private val GENRE_KEYS = GENRES.map { it.lowercase() }.toSet()
        }
    }
