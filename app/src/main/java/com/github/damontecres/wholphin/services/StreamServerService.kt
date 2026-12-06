package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URLEncoder
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The household's personal stream server, used only for titles Jellyfin is still fetching.
 *
 * Nothing here reads the server's mirrors or sources. The app asks for a *stream* for one TMDB
 * title and plays the URL it answers with; whatever is behind that URL is the server's business,
 * reached through the server's own `/api/proxy` rather than by the app. The only requests made are
 * the documented `/api/stream` calls, so the app never turns into a second client of anything the
 * server fronts.
 *
 * The address is a preference, not a build constant, like the TMDB key. A blank address is "the
 * feature is off", and every failure is silent: the dialog then shows exactly the request control
 * it showed before.
 */
@Singleton
class StreamServerService
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
        private val preferences: DataStore<AppPreferences>,
    ) {
        /** The configured base URL, or null when the feature is off. */
        val baseUrlFlow: Flow<String?> =
            preferences.data
                .map { StreamSourcePolicy.normalize(it.interfacePreferences.streamServerUrl) }
                .distinctUntilChanged()

        suspend fun baseUrl(): String? = baseUrlFlow.first()

        suspend fun setUrl(raw: String) {
            withContext(WholphinDispatchers.IO) {
                // Stored with its scheme, so a bare address gains its `http://` once here rather
                // than being re-guessed on every read.
                val normalized = StreamSourcePolicy.normalize(raw).orEmpty()
                preferences.updateData { prefs ->
                    prefs.updateInterfacePreferences { streamServerUrl = normalized }
                }
            }
        }

        /**
         * A stream for the title, or nothing when the server has none for it.
         *
         * A film and an episode are different routes on the server (the episode carries its
         * season and number), so an episode is asked for as an episode rather than as its series.
         */
        suspend fun resolve(item: TmdbItem): StreamResult {
            val base = baseUrl() ?: return StreamResult.Unavailable
            val route =
                if (item.isMovie) {
                    StreamSourcePolicy.movieUrl(base, item.id)
                } else {
                    val season = item.season
                    val episode = item.episode
                    if (season == null || episode == null) {
                        return StreamResult.Unavailable
                    }
                    StreamSourcePolicy.episodeUrl(base, item.id, season, episode)
                }
            return fetch(base, route)
        }

        internal suspend fun fetch(
            base: String,
            route: String,
        ): StreamResult =
            withContext(WholphinDispatchers.IO) {
                try {
                    client.newCall(Request.Builder().url(route).build()).execute().use { response ->
                        if (!response.isSuccessful) {
                            // The status only: a body can name a mirror, and a mirror is exactly
                            // what this app must not hold on to.
                            Timber.w("Stream server answered HTTP %s", response.code)
                            return@withContext StreamResult.Unavailable
                        }
                        val body = response.body.string()
                        val answer = answerFormat.decodeFromString<StreamResponse>(body)
                        val sources =
                            answer.entries
                                .mapNotNull { resolved(it) }
                                .map { StreamResult.Playable.Source(playableUrl(base, it.url), headers = it.headers) }
                        if (sources.isEmpty()) StreamResult.Unavailable else StreamResult.Playable(sources)
                    }
                } catch (e: Exception) {
                    Timber.w("Stream server request failed: %s", e.javaClass.simpleName)
                    StreamResult.Unavailable
                }
            }

        /** The format the server's answer is read with, shared with the tests. */
        internal val answerFormat: Json =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }

        /**
         * Every entry the player can open, in the server's own order.
         *
         * The server lists every source it found, best first, and they are not equally alive: on
         * a real answer most were refused by the proxy with 403 or 400 and only some served a
         * playlist. So the player is handed all of them and skips to the next when one fails; a
         * source with no address is dropped rather than played.
         */
        internal fun playable(entries: List<StreamEntry>): List<StreamEntry> =
            entries.filter { it.url?.let { raw -> resolvedAddress(raw) != null } == true }

        /** An entry with its address decoded. */
        internal fun resolved(entry: StreamEntry): StreamTarget? {
            val url = entry.url?.let { resolvedAddress(it) } ?: return null
            return StreamTarget(url = url, headers = headerPairs(entry.url, entry.token))
        }

        /**
         * The address inside a `url` field, or null when there is not one.
         *
         * The server hands out its `url` fields as base64 of `[url, requestHeaders]`, and older
         * ones as a plain address. Only the first element is read here; the headers are taken
         * from the `token` field so the household keeps that field authoritative.
         */
        internal fun resolvedAddress(raw: String): String? = decodeUrlField(raw)?.first

        /**
         * The base64-of-JSON form of a `url` field, if that is what this is.
         *
         * Decoded with `ignoreUnknownKeys` and nothing else, because the second element is a
         * free-form header map whose values are not ours to interpret.
         */
        private fun decodeUrlField(raw: String): Pair<String, List<Pair<String, String>>>? {
            val bytes = runCatching { Base64.getDecoder().decode(raw.trim()) }.getOrNull() ?: return null
            val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return null
            val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return null
            val url = (array.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            return url?.let { it to emptyList() }
        }

        /**
         * The headers the source asks for.
         *
         * The server's own `token` for the entry travels as `Authorization`, which is how the
         * proxy applies it. The token is a credential, so it is passed through and never logged.
         */
        private fun headerPairs(
            raw: String?,
            token: String?,
        ): List<Pair<String, String>> = token?.takeIf { it.isNotBlank() }?.let { listOf("Authorization" to it) }.orEmpty()

        /**
         * Turn the server's answer into a URL the television can open.
         *
         * A stream the server serves itself is already that URL. One it asks the client to relay
         * goes through `/api/proxy`: that is how a stream's required headers are supplied and how
         * segment and key URLs inside an HLS playlist keep naming the stream server rather than
         * the source, so the player never talks to anything the household did not configure.
         */
        internal fun playableUrl(
            base: String,
            stream: String,
        ): String {
            val local = StreamSourcePolicy.normalize(base) ?: return stream
            val direct = stream.trim().toHttpUrlOrNull() ?: return stream
            val localUrl = local.toHttpUrlOrNull() ?: return stream
            val sameHost = direct.host.equals(localUrl.host, ignoreCase = true) && direct.port == localUrl.port
            return if (sameHost) {
                direct.toString()
            } else {
                "$local/api/proxy?url=${URLEncoder.encode(direct.toString(), "UTF-8")}"
            }
        }
    }

/** What the personal server said about one title. */
sealed interface StreamResult {
    /** The sources to try, best first: [sources] minus the ones that failed to open. */
    data class Playable(
        val sources: List<Source>,
    ) : StreamResult {
        /** One source: the URL to open, with the headers its own entry asked for. */
        data class Source(
            val url: String,
            val headers: List<Pair<String, String>> = emptyList(),
        )
    }

    /** Nothing to play: not configured, nothing found, or the request failed. */
    data object Unavailable : StreamResult
}

/**
 * The server's answer for one title: a `streams` list, best source first.
 *
 * A single `stream` string is still read, because an older answer of that shape should play
 * rather than show a dead button. It is treated as a `url` field, so it is decoded the same way.
 */
@Serializable
internal data class StreamResponse(
    val streams: List<StreamEntry> = emptyList(),
    @SerialName("stream") val stream: String? = null,
) {
    /** Both shapes collapsed into the one list [StreamServerService.playable] reads. */
    val entries: List<StreamEntry>
        get() = if (streams.isNotEmpty() || stream.isNullOrBlank()) streams else listOf(StreamEntry(url = stream))
}

/**
 * One source: the address, and the format the server labels it with.
 *
 * The provider, provider name and token name where the server got the stream. They are not
 * read, stored, logged or shown: only the address is, and only to hand it to the player.
 */
@Serializable
internal data class StreamEntry(
    val url: String? = null,
    val type: String? = null,
    val token: String? = null,
)

/** One entry's address, decoded, with the headers the source asks for. */
internal data class StreamTarget(
    val url: String,
    val headers: List<Pair<String, String>> = emptyList(),
)
