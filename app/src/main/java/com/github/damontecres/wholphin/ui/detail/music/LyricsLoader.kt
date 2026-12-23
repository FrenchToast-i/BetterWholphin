package com.github.damontecres.wholphin.ui.detail.music

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import timber.log.Timber
import java.util.UUID

/**
 * The lyric routes the player calls, as plain status + JSON so the flow can be tested without a
 * server.
 *
 * Jellyfin's own lyric API is the whole plugin interface: `/Audio/{itemId}/Lyrics` returns the
 * saved lyric, `/Audio/{itemId}/RemoteSearch/Lyrics` lists the versions the enabled providers
 * found (the ArchiveTune Lyrics plugin registers them as ordinary lyric fetchers) and the POST to
 * `/Audio/{itemId}/RemoteSearch/Lyrics/{lyricId}` downloads the chosen one. The list already
 * holds each version's full lyric object, but the download is still made for the chosen version
 * because that is the route that records the choice on the server.
 */
internal data class LyricsHttpResponse(
    val status: Int,
    val body: JsonElement?,
)

internal interface LyricsTransport {
    suspend fun get(
        path: String,
        pathParameters: Map<String, String>,
    ): LyricsHttpResponse

    suspend fun post(
        path: String,
        pathParameters: Map<String, String>,
    ): LyricsHttpResponse
}

/**
 * One remote search result: the provider's name and the lyric object it returned.
 *
 * The SDK's `RemoteLyricInfoDto` has the same fields (`Id`, `ProviderName`, `Lyrics`) but its
 * `LyricLine` drops word cues, so the answer is parsed into [LyricSheet] instead.
 */
@Serializable
internal data class RemoteLyricDto(
    @SerialName("Id") val id: String = "",
    @SerialName("ProviderName") val providerName: String? = null,
    @SerialName("Lyrics") val lyrics: LyricSheet? = null,
)

/** What the player learned about the current song's lyrics. */
internal sealed interface LyricOutcome {
    data object Loading : LyricOutcome

    data class Loaded(
        val sheet: LyricSheet,
        val provider: String? = null,
    ) : LyricOutcome

    data object NoLyrics : LyricOutcome

    /** The song has no saved lyric and the user may not search remote lyrics (403). */
    data object PermissionRequired : LyricOutcome

    /** A network or server failure; retried on the next track change. */
    data object Unavailable : LyricOutcome
}

/** Pure choices over lyric answers, shared by the loader and the tests. */
internal object LyricsPick {
    /** A sheet is usable when it has at least one line with words or cues. */
    fun usable(sheet: LyricSheet?): Boolean =
        sheet?.lyrics?.any { line -> line.text.isNotBlank() || !line.cues.isNullOrEmpty() } == true

    private fun score(version: RemoteLyricDto): Int {
        val lines = version.lyrics?.lyrics.orEmpty()
        var score = 0
        if (LyricScroller.hasTiming(version.lyrics)) score += 2
        if (WordHighlight.hasCues(lines)) score += 4
        return score
    }

    /**
     * Choose the version to play: a word-timed one first, then any synced one, then a plain
     * lyric; ties keep the server's order. Versions with no usable lyric are ignored.
     */
    fun pickBestVersion(versions: List<RemoteLyricDto>): RemoteLyricDto? =
        versions
            .filter { usable(it.lyrics) }
            .maxByOrNull(::score)
}

/**
 * Resolve one song's lyric: saved answer first, then remote search, then download the best
 * version. Every failure becomes an outcome, never an exception, so a 403 or a dropped
 * connection cannot crash or loop the player.
 */
internal class LyricsLoader(
    private val transport: LyricsTransport,
    private val format: Json,
) {
    suspend fun load(itemId: UUID): LyricOutcome =
        try {
            loadInternal(itemId)
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w("Lyrics load failed for %s: %s", itemId, ex.javaClass.simpleName)
            LyricOutcome.Unavailable
        }

    private suspend fun loadInternal(itemId: UUID): LyricOutcome {
        val saved =
            transport.get(
                "/Audio/{itemId}/Lyrics",
                mapOf("itemId" to itemId.toString()),
            )
        when (saved.status) {
            200 -> {
                val sheet = parseSheet(saved.body)
                if (LyricsPick.usable(sheet)) {
                    return LyricOutcome.Loaded(sheet!!)
                }
                // An empty saved object is the same as no saved lyric: try the providers.
            }

            403 -> return LyricOutcome.PermissionRequired
            404 -> Unit
            else -> return LyricOutcome.Unavailable
        }

        val search =
            transport.get(
                "/Audio/{itemId}/RemoteSearch/Lyrics",
                mapOf("itemId" to itemId.toString()),
            )
        val versions =
            when (search.status) {
                200 -> parseVersions(search.body)
                403 -> return LyricOutcome.PermissionRequired
                404 -> return LyricOutcome.NoLyrics
                else -> return LyricOutcome.Unavailable
            }
        val best = LyricsPick.pickBestVersion(versions) ?: return LyricOutcome.NoLyrics
        val fallbackSheet = best.lyrics ?: return LyricOutcome.NoLyrics
        if (best.id.isBlank()) {
            return LyricOutcome.Loaded(fallbackSheet, best.providerName)
        }
        val downloaded =
            transport.post(
                "/Audio/{itemId}/RemoteSearch/Lyrics/{lyricId}",
                mapOf(
                    "itemId" to itemId.toString(),
                    "lyricId" to best.id,
                ),
            )
        return when (downloaded.status) {
            200 -> {
                val sheet = parseSheet(downloaded.body)
                if (LyricsPick.usable(sheet)) {
                    LyricOutcome.Loaded(sheet!!, best.providerName)
                } else {
                    LyricOutcome.Loaded(fallbackSheet, best.providerName)
                }
            }

            403 -> LyricOutcome.PermissionRequired
            // The search answer already carries the full lyric, so a failed download still
            // lets the viewer read what was found.
            else -> LyricOutcome.Loaded(fallbackSheet, best.providerName)
        }
    }

    private fun parseSheet(body: JsonElement?): LyricSheet? =
        (body as? JsonObject)?.let {
            runCatching { format.decodeFromString<LyricSheet>(it.toString()) }.getOrNull()
        }

    private fun parseVersions(body: JsonElement?): List<RemoteLyricDto> =
        (body as? JsonArray)?.let {
            runCatching { format.decodeFromString<List<RemoteLyricDto>>(it.toString()) }
                .getOrDefault(emptyList())
        } ?: emptyList()
}
