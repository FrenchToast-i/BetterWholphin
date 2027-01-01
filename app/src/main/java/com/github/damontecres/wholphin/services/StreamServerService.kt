package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
        private val accountPreferencesService: AccountPreferencesService,
        private val streamPicker: StreamPicker,
    ) {
        /** The configured base URL, or null when the feature is off. */
        val baseUrlFlow: Flow<String?> =
            combine(preferences.data, accountPreferencesService.current) { prefs, account ->
                StreamSourcePolicy.normalize(
                    account.streamServerUrl ?: prefs.interfacePreferences.streamServerUrl,
                )
            }.distinctUntilChanged()

        suspend fun baseUrl(): String? = baseUrlFlow.first()

        suspend fun setUrl(raw: String) {
            withContext(WholphinDispatchers.IO) {
                // Stored with its scheme, so a bare address gains its `http://` once here rather
                // than being re-guessed on every read. The manual choice belongs to this account;
                // an account with no override still falls back to the old device value.
                val normalized = StreamSourcePolicy.normalize(raw).orEmpty()
                accountPreferencesService.setStreamServerUrl(normalized)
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
            val result = fetch(base, route)
            return when (result) {
                is StreamResult.Playable -> {
                    val ranked = streamPicker.rank(item, result.sources)
                    if (ranked.isEmpty()) StreamResult.Unavailable else StreamResult.Playable(ranked)
                }

                StreamResult.Unavailable -> StreamResult.Unavailable
            }
        }

        /**
         * One entry's address inside the proxy, with the entry's own headers applied by it.
         *
         * Nothing is handed to the player as a header: the proxy would apply it to the web
         * request *to the proxy*, and the proxy's host rejects a credential it did not ask for.
         * The player needs none.
         */
        private fun proxied(
            base: String,
            target: StreamTarget,
            entry: StreamEntry,
        ): StreamResult.Playable.Source {
            val host = target.url.toHttpUrlOrNull()?.host
            val providerPart = entry.provider?.takeIf { it.isNotBlank() } ?: entry.providerName?.takeIf { it.isNotBlank() } ?: host
            return StreamResult.Playable.Source(
                url = playableUrl(base, target.url, target.headers),
                provider = entry.provider,
                providerName = entry.providerName,
                protocol = entry.type,
                declaredQuality = entry.quality,
                upstreamUrl = target.url,
                upstreamHost = host,
                sourceKey = if (providerPart != null && host != null) "$providerPart|$host" else providerPart.orEmpty(),
                releaseGroup = entry.releaseGroup,
                width = entry.width,
                height = entry.height,
                bitrateBps = entry.bitrate,
                audioLanguages = entry.language?.takeIf { it.isNotBlank() }?.let { setOf(it) }.orEmpty(),
                fileSizeBytes = entry.size,
                durationMinutes = entry.durationMinutes,
                seeders = entry.seeders,
            )
        }

        /** Remember that the viewer picked a source for a title, or that it played or failed. */
        fun recordStreamChoice(
            titleKey: String,
            sourceKey: String,
        ) = streamPicker.recordChoice(titleKey, sourceKey)

        fun recordStreamPlayed(
            titleKey: String,
            sourceKey: String,
        ) = streamPicker.recordPlayed(titleKey, sourceKey)

        fun recordStreamFailure(
            titleKey: String,
            sourceKey: String,
        ) = streamPicker.recordFailure(titleKey, sourceKey)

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
                                .mapNotNull { entry -> resolved(entry)?.let { entry to it } }
                                .map { (entry, target) -> proxied(base, target, entry) }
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
            return StreamTarget(url = url, headers = entry.url?.trim()?.let { decodeUrlFieldOrNull(it)?.second }.orEmpty())
        }

        /**
         * The address inside a `url` field, or null when there is not one.
         *
         * A `url` field is either base64 of `[url, requestHeaders]` or a plain address, and a
         * real answer mixes the two: the base64 entries are the sources with headers, the plain
         * ones are the ones that need none. A field that is not base64 is its own address; one
         * that is, but decodes to something that is not a pair, is dropped. Only the first
         * element is read here; the headers are taken from the `token` field so the household
         * keeps that field authoritative.
         */
        internal fun resolvedAddress(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.toHttpUrlOrNull() != null) return trimmed
            return decodeUrlFieldOrNull(trimmed)?.first
        }

        /**
         * The base64-of-JSON form of a `url` field, if that is what this is.
         *
         * Decoded with `ignoreUnknownKeys` and nothing else, because the second element is a
         * free-form header map whose values are not ours to interpret.
         */
        private fun decodeUrlFieldOrNull(raw: String): Pair<String, List<Pair<String, String?>>>? {
            val bytes = decodeFlavours(raw) ?: return null
            val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return null
            val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return null
            val url = (array.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val headers =
                (array.getOrNull(1) as? JsonObject)
                    ?.mapNotNull { (name, value) ->
                        when (value) {
                            // A null value tells the server to drop the header rather than send it.
                            JsonNull -> name to null
                            is JsonPrimitive -> name to value.content
                            else -> null
                        }
                    }.orEmpty()
            return url?.let { it to headers }
        }

        /**
         * The field's bytes, whichever base64 alphabet and padding the server wrote it with.
         *
         * Real answers use both: the standard alphabet without padding on some entries, the
         * url-safe one elsewhere (`-` and `_`). The standard decoder refuses both of those, and a
         * refused field is a source silently dropped, including the server's best one.
         */
        private fun decodeFlavours(raw: String): ByteArray? {
            val unpadded = raw.trim().trimEnd('=')
            return runCatching { Base64.getDecoder().decode(unpadded) }.getOrNull()
                ?: runCatching { Base64.getUrlDecoder().decode(unpadded) }.getOrNull()
        }

        /**
         * Turn the server's answer into a URL the television can open.
         *
         * Whatever the entry names is played through the server's `/api/proxy`. The answer mixes
         * the server's own addresses with the ones it found elsewhere, and the ones it serves
         * itself still carry a play token in the query string: the player asks for the address as
         * given, so a token-bound playlist opened directly is refused. The proxy is the single
         * door that applies the required headers and rewrites segment and key URLs to keep naming
         * the stream server, so the player never talks to anything the household did not
         * configure. A server that omits the scheme gets plain http, like the base address.
         */
        internal fun playableUrl(
            base: String,
            stream: String,
            headers: List<Pair<String, String?>> = emptyList(),
        ): String {
            val local = StreamSourcePolicy.normalize(base) ?: return stream
            val withScheme =
                if (stream.trim().startsWith("http://", true) || stream.trim().startsWith("https://", true)) {
                    stream.trim()
                } else {
                    "http://${stream.trim()}"
                }
            withScheme.toHttpUrlOrNull() ?: return stream
            val proxied = "$local/api/proxy?url=${URLEncoder.encode(withScheme, "UTF-8")}"
            if (headers.isEmpty()) return proxied
            // The proxy applies these to the upstream request; they are the upstream site's, not
            // the proxy's, so they travel in the address rather than as the player's own header.
            val json: String =
                answerFormat.encodeToString(MapSerializer(String.serializer(), String.serializer().nullable), headers.associate { it })
            return "$proxied&headers=${URLEncoder.encode(json, "UTF-8")}"
        }
    }

/** What the personal server said about one title. */
sealed interface StreamResult {
    /** The sources to try, best first: [sources] minus the ones that failed to open. */
    data class Playable(
        val sources: List<Source>,
    ) : StreamResult {
        /**
         * One source: the URL to open. Its entry's headers are already inside [url], because the
         * proxy is what applies them; [headers] is kept for a source opened without the proxy.
         *
         * The remaining fields are the facts the picker used and the label the debug list shows.
         */
        data class Source(
            val url: String,
            val headers: List<Pair<String, String>> = emptyList(),
            val provider: String? = null,
            val providerName: String? = null,
            val protocol: String? = null,
            val declaredQuality: String? = null,
            val upstreamUrl: String? = null,
            val upstreamHost: String? = null,
            val sourceKey: String = "",
            val label: String = "",
            val codename: String = "",
            val score: Int = 0,
            val releaseGroup: String? = null,
            val width: Int? = null,
            val height: Int? = null,
            val bitrateBps: Long? = null,
            val audioLanguages: Set<String> = emptySet(),
            val fileSizeBytes: Long? = null,
            val durationMinutes: Int? = null,
            val seeders: Int? = null,
            val health: Float? = null,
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
    val provider: String? = null,
    val providerName: String? = null,
    val quality: String? = null,
    val releaseGroup: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val bitrate: Long? = null,
    val language: String? = null,
    val size: Long? = null,
    val durationMinutes: Int? = null,
    val seeders: Int? = null,
)

/** One entry's address, decoded, with the headers the source asks for. */
internal data class StreamTarget(
    val url: String,
    val headers: List<Pair<String, String?>> = emptyList(),
)
