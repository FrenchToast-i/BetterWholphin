package com.github.damontecres.wholphin.mobile.core

import java.net.URLEncoder

/** URL and tick helpers shared by Android now and a future iOS client later. */
object JellyfinUrls {
    private const val TICKS_PER_MS = 10_000L

    /** Trim a server address, add a scheme when missing, and remove any trailing slash. */
    fun normalizeServerUrl(input: String): String {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        return if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun absoluteUrl(
        baseUrl: String,
        path: String,
    ): String =
        when {
            path.startsWith("http://", true) || path.startsWith("https://", true) -> path
            path.startsWith("/") -> baseUrl.trimEnd('/') + path
            else -> "${baseUrl.trimEnd('/')}/$path"
        }

    fun appendApiKey(
        url: String,
        apiKey: String,
    ): String {
        if (apiKey.isBlank()) return url
        val separator = if (url.contains('?')) '&' else '?'
        return "$url${separator}api_key=${URLEncoder.encode(apiKey, "UTF-8")}"
    }

    fun imageUrl(
        baseUrl: String,
        itemId: String,
        imageType: String = "Primary",
        tag: String? = null,
        maxWidth: Int? = 600,
        apiKey: String? = null,
    ): String {
        val params = buildList {
            if (maxWidth != null && maxWidth > 0) add("maxWidth=$maxWidth")
            if (!tag.isNullOrBlank()) add("tag=${URLEncoder.encode(tag, "UTF-8")}")
            add("quality=90")
        }
        val path = "/Items/${URLEncoder.encode(itemId, "UTF-8")}/Images/$imageType?${params.joinToString("&")}"
        return appendApiKey(absoluteUrl(baseUrl, path), apiKey.orEmpty())
    }

    fun userImageUrl(
        baseUrl: String,
        userId: String,
        apiKey: String? = null,
    ): String = appendApiKey(absoluteUrl(baseUrl, "/Users/$userId/Images/Primary?quality=90"), apiKey.orEmpty())

    /**
     * A direct-play stream URL. Used when the server's playback info does not offer a transcoding
     * URL, and as the simple path for phone playback.
     */
    fun directStreamUrl(
        baseUrl: String,
        itemId: String,
        mediaSourceId: String? = null,
        apiKey: String,
    ): String {
        val id = URLEncoder.encode(mediaSourceId ?: itemId, "UTF-8")
        val path = "/Videos/${URLEncoder.encode(itemId, "UTF-8")}/stream?static=true&mediaSourceId=$id"
        return appendApiKey(absoluteUrl(baseUrl, path), apiKey)
    }

    fun msToTicks(ms: Long): Long = ms.coerceAtLeast(0L) * TICKS_PER_MS

    fun ticksToMs(ticks: Long?): Long = ((ticks ?: 0L).coerceAtLeast(0L)) / TICKS_PER_MS
}
