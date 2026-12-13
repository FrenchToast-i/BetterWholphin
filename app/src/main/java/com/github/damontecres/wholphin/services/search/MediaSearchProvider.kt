package com.github.damontecres.wholphin.services.search

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.github.damontecres.wholphin.data.ServerRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetLiveTvChannelsRequest
import timber.log.Timber

/**
 * The app in the television's own search.
 *
 * A viewer who says a team or a film into the remote should not be told "no results" by the
 * launcher because the answer lives inside one app. This provider answers the system's search with
 * two things the app can act on: tuner channels and library titles. Selecting a row is a normal
 * `wholphin://` deep link, so it opens the same page a press inside the app would.
 *
 * It is best effort. The system calls this on its own thread while the viewer types, so it has a
 * short timeout and returns nothing rather than a spinner or an error.
 */
class MediaSearchProvider : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SearchEntryPoint {
        fun api(): ApiClient

        fun serverRepository(): ServerRepository
    }

    private val columns =
        arrayOf(
            "_id",
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_INTENT_ACTION,
            SearchManager.SUGGEST_COLUMN_INTENT_DATA,
        )

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(columns)
        val query = selectionArgs?.firstOrNull()?.trim().orEmpty()
        if (query.length < 2) return cursor
        val context = context ?: return cursor
        return runCatching {
            val entryPoint =
                EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    SearchEntryPoint::class.java,
                )
            val api = entryPoint.api()
            val userId = entryPoint.serverRepository().currentUser?.id ?: return@runCatching cursor
            runBlocking {
                // Each source has its own budget and its own failure. A tuner without Live TV
                // must not turn a film search into "no results".
                withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    runCatching { addChannels(api, cursor, query) }
                        .onFailure { Timber.d("Global search: channels unavailable") }
                }
                withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    runCatching { addLibrary(api, userId, cursor, query) }
                        .onFailure { Timber.d("Global search: library unavailable") }
                }
            }
            cursor
        }.getOrElse { ex ->
            // A search provider's failure is not the viewer's problem; the launcher just shows
            // its other answers.
            Timber.d("Global search provider returned nothing: %s", ex.javaClass.simpleName)
            cursor
        }
    }

    private suspend fun addChannels(
        api: ApiClient,
        cursor: MatrixCursor,
        query: String,
    ) {
        val channels =
            api.liveTvApi
                .getLiveTvChannels(
                    GetLiveTvChannelsRequest(startIndex = 0, addCurrentProgram = true),
                ).content.items
                .filter { dto ->
                    listOfNotNull(dto.channelName, dto.name).any { it.contains(query, ignoreCase = true) } ||
                        dto.currentProgram?.name?.contains(query, ignoreCase = true) == true
                }.take(4)
        channels.forEach { dto ->
            addRow(
                cursor = cursor,
                id = dto.id.toString(),
                title = dto.channelName ?: dto.name ?: return@forEach,
                subtitle = dto.currentProgram?.name ?: "Live TV",
            )
        }
    }

    private suspend fun addLibrary(
        api: ApiClient,
        userId: java.util.UUID,
        cursor: MatrixCursor,
        query: String,
    ) {
        val items =
            api.itemsApi
                .getItems(
                    userId = userId,
                    searchTerm = query,
                    recursive = true,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    limit = 8,
                ).content.items
        items.forEach { dto -> addItem(cursor, dto) }
    }

    private fun addItem(
        cursor: MatrixCursor,
        dto: BaseItemDto,
    ) {
        val title = dto.name ?: return
        val subtitle =
            when (dto.type) {
                BaseItemKind.EPISODE -> dto.seriesName ?: "Episode"
                BaseItemKind.SERIES -> "Series"
                BaseItemKind.MOVIE -> "Film"
                else -> dto.type?.name?.replace('_', ' ') ?: ""
            }
        addRow(cursor, dto.id.toString(), title, subtitle)
    }

    private fun addRow(
        cursor: MatrixCursor,
        id: String,
        title: String,
        subtitle: String,
    ) {
        cursor.addRow(
            arrayOf<Any?>(
                id.hashCode(),
                title,
                subtitle,
                Intent.ACTION_VIEW,
                "wholphin://view?itemId=$id",
            ),
        )
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private companion object {
        const val SEARCH_TIMEOUT_MS = 2_500L
    }
}
