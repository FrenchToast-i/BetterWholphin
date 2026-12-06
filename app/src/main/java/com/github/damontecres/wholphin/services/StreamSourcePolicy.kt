package com.github.damontecres.wholphin.services

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The rules that let a title play from a personal stream server before Jellyfin owns a copy.
 *
 * Two things make this safe to bolt onto the app. The first is the address: only a URL the viewer
 * configured in Settings is ever fetched, and the player falls back to Jellyfin the moment a
 * response comes back from anywhere else (HLS playlists and children resolve relative to the host
 * that served them, so a mirror inside a playlist would otherwise take over the session). The
 * second is the credential: the video player's HTTP stack is the app's *authenticated* client, and
 * every request through it carries the Jellyfin `Authorization` header. That header is the user's
 * access token, so it is stripped from every request that is not going to the Jellyfin server —
 * the stream server, the CORS proxy, and any segment or mirror either of them names.
 */
object StreamSourcePolicy {
    /**
     * The configured address, with a scheme so the viewer does not have to type one.
     *
     * A blank value means the feature is off. A bare address is always plain http: a personal
     * stream server is a LAN machine with a port and no certificate, so an address typed without
     * a scheme is never meant as https.
     */
    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
        if (trimmed.isBlank()) return null
        val withScheme =
            when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                else -> "http://$trimmed"
            }
        return withScheme.toHttpUrlOrNull()?.toString()?.trimEnd('/')
    }

    /** Same origin: the host and the port, since a playlist that changes scheme must not count. */
    private fun sameOrigin(
        a: String?,
        b: String?,
    ): Boolean {
        val urlA = a?.toHttpUrlOrNull() ?: return false
        val urlB = b?.toHttpUrlOrNull() ?: return false
        return urlA.host.equals(urlB.host, ignoreCase = true) && urlA.port == urlB.port
    }

    /**
     * Whether [url] is requestable while a personal stream is on screen.
     *
     * Anything that leaves the stream server and the Jellyfin server is refused rather than
     * offered without a credential: a stream splitting itself across two hosts is not something
     * the household asked for, and the request that fails (that segment) is the honest outcome.
     */
    fun allowedWhileStreaming(
        url: String,
        streamBase: String?,
        jellyfinBase: String?,
    ): Boolean = sameOrigin(url, streamBase) || sameOrigin(url, jellyfinBase)

    /**
     * What to do with one request header while a personal stream is on screen.
     *
     * [isWebSocket] holds the socket headers (where media3 supports them) and [header] is the
     * name being decided. One function with a `when` because the whole point is that there is
     * exactly one set of answers: a second copy of "should this keep its Authorization" is how a
     * token ends up on a host the viewer never configured.
     */
    fun credentialsFor(
        url: String,
        isWebSocket: Boolean,
        header: String,
        streamBase: String?,
        jellyfinBase: String?,
    ): CredentialAction {
        if (isWebSocket) return CredentialAction.Keep
        if (sameOrigin(url, jellyfinBase)) return CredentialAction.Keep
        return when (header) {
            "Authorization", "Cookie", "Proxy-Authorization" -> CredentialAction.Strip
            else -> if (allowedWhileStreaming(url, streamBase, jellyfinBase)) CredentialAction.Keep else CredentialAction.Strip
        }
    }

    /**
     * Whether a request for [url] may be answered at all.
     *
     * Called with [streamBase] only while a personal stream owns the screen; ordinary playback
     * keeps the app's previous behaviour and this returns true.
     */
    fun allowsRequest(
        url: String,
        streamBase: String?,
        jellyfinBase: String?,
    ): Boolean {
        if (streamBase == null) return true
        if (sameOrigin(url, jellyfinBase)) return true
        // The proxy relays whatever URL it was given, so it carries the stream server's
        // authority; the interceptor drops the credential from those requests itself.
        if (sameOrigin(url, streamBase) && url.toHttpUrlOrNull()?.encodedPath == "/api/proxy") return true
        return allowedWhileStreaming(url, streamBase, jellyfinBase)
    }

    /** The two URLs a title can be streamed from on the personal server. */
    fun movieUrl(
        base: String,
        tmdbId: Int,
    ): String = "$base/api/stream/movie/$tmdbId"

    fun episodeUrl(
        base: String,
        tmdbId: Int,
        season: Int,
        episode: Int,
    ): String = "$base/api/stream/tv/$tmdbId/$season/$episode"
}

/** What to do with one request header while a personal stream is on screen. */
enum class CredentialAction {
    /** Leave the header as it is, and add it when it is missing. */
    Keep,

    /** Drop the header from this request. */
    Strip,
}
