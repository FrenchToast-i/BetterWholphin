package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.systemApi
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Read-only access to the household's Streamystats server.
 *
 * Streamystats is a watch-analytics service for Jellyfin. Its `/api/recommendations` endpoint
 * takes the signed-in viewer's own Jellyfin access token (`Authorization: MediaBrowser
 * Token="..."`) and scores library titles from their watch history. This client only ever sends
 * GET requests to that one endpoint; it never writes anything to Streamystats or Jellyfin.
 *
 * The address is a device preference, like the TMDB key. A blank address means "not configured",
 * and every failure is silent: the caller falls back to Jellyfin's own signals. Nothing here logs
 * a request, a URL, a token or an exception message.
 */
@Singleton
class StreamystatsService
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
        private val preferences: DataStore<AppPreferences>,
        private val serverRepository: ServerRepository,
        private val apiClient: ApiClient,
        private val accountPreferencesService: AccountPreferencesService,
    ) {
        private val json =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }

        /** The configured base URL, or null when Streamystats is off. */
        val baseUrlFlow: Flow<String?> =
            combine(preferences.data, accountPreferencesService.current) { prefs, account ->
                StreamSourcePolicy.normalize(
                    account.streamystatsUrl ?: prefs.interfacePreferences.streamystatsUrl,
                )
            }.distinctUntilChanged()

        suspend fun baseUrl(): String? = baseUrlFlow.first()

        /**
         * The viewer's personalized Streamystats recommendations, or an empty list when the
         * service is not configured, has no answer for this viewer, or cannot be reached.
         */
        suspend fun recommendations(userId: java.util.UUID): List<StreamystatsRecommendation> =
            withContext(WholphinDispatchers.IO) {
                val base = baseUrl() ?: return@withContext emptyList()
                val user =
                    serverRepository.currentUser?.takeIf { it.id == userId }
                        ?: return@withContext emptyList()
                val token =
                    user.accessToken?.takeIf { it.isNotBlank() }
                        ?: return@withContext emptyList()
                // The signed-in viewer's token above is what Streamystats needs. Its API also
                // requires the Jellyfin server identifier, read from the connected server's
                // public system info (the same source that names the server on sign-in).
                val serverName = publicServerName() ?: return@withContext emptyList()
                val url =
                    "$base/api/recommendations"
                        .toHttpUrlOrNull()
                        ?.newBuilder()
                        ?.addQueryParameter("serverName", serverName)
                        ?.addQueryParameter("limit", RECOMMENDATION_LIMIT.toString())
                        ?.addQueryParameter("type", "all")
                        ?.addQueryParameter("range", "all")
                        ?.addQueryParameter("format", "full")
                        ?.addQueryParameter("includeBasedOn", "true")
                        ?.addQueryParameter("includeReasons", "true")
                        ?.build()
                        ?: return@withContext emptyList()
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .header("Authorization", "MediaBrowser Token=\"$token\"")
                        .get()
                        .build()
                try {
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            Timber.w("Streamystats recommendations answered HTTP %s", response.code)
                            return@withContext emptyList()
                        }
                        val body = response.body.string()
                        val parsed =
                            json.decodeFromString<StreamystatsRecommendationsResponse>(body)
                        parsed.data.mapNotNull { dto ->
                            val id = dto.item.id?.toString().orEmpty().trim()
                            if (id.isBlank()) {
                                null
                            } else {
                                StreamystatsRecommendation(
                                    itemId = id,
                                    name = dto.item.name.orEmpty(),
                                    type = dto.item.type,
                                    genres = dto.item.genres.orEmpty(),
                                    similarity = dto.similarity,
                                    basedOn = dto.basedOn.mapNotNull { it.name?.takeIf(String::isNotBlank) },
                                    reason = dto.reason,
                                )
                            }
                        }
                    }
                } catch (ex: Exception) {
                    // Only the class: a message can carry the request URL or token.
                    Timber.w("Streamystats recommendations failed: %s", ex.javaClass.simpleName)
                    emptyList()
                }
            }

        private suspend fun publicServerName(): String? =
            try {
                val info by apiClient.systemApi.getPublicSystemInfo()
                info.serverName?.takeIf { it.isNotBlank() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                // Only the class: a message can carry the request URL or token.
                Timber.w("Streamystats could not read the Jellyfin server name: %s", ex.javaClass.simpleName)
                null
            }

        companion object {
            private const val RECOMMENDATION_LIMIT = 12
        }
    }

/** One title Streamystats recommends for the signed-in viewer. */
data class StreamystatsRecommendation(
    val itemId: String,
    val name: String,
    val type: String?,
    val genres: List<String>,
    val similarity: Double,
    val basedOn: List<String>,
    val reason: String?,
)

@Serializable
private data class StreamystatsRecommendationsResponse(
    val data: List<StreamystatsRecommendationDto> = emptyList(),
)

@Serializable
private data class StreamystatsRecommendationDto(
    val item: StreamystatsItemDto = StreamystatsItemDto(),
    val similarity: Double = 0.0,
    val basedOn: List<StreamystatsItemDto> = emptyList(),
    val reason: String? = null,
)

@Serializable
private data class StreamystatsItemDto(
    @SerialName("id") val id: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("genres") val genres: List<String>? = null,
)
