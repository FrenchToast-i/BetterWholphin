package com.github.damontecres.wholphin.services.pbs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * One show on the PBS KIDS site.
 *
 * [slug] is the site's own name for the show and is what the catalog is asked for; [fallback] is
 * the show's character artwork, used only when a show has no video image to show.
 */
data class PbsShow(
    val slug: String,
    val title: String,
    val characterImage: String? = null,
    val squareImage: String? = null,
)

/** One video the PBS KIDS site publishes for a show. */
@Serializable
data class PbsVideo(
    val id: String,
    val title: String,
    @SerialName("description_short") val description: String? = null,
    /** Seconds. */
    val duration: Int? = null,
    @SerialName("asset_type") val assetType: String? = null,
    /** The show the video belongs to, if the catalog says. */
    @SerialName("show_slug") val showSlug: String? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    val t16x9: PbsImage? = null,
    val t4x3: PbsImage? = null,
    val videos: List<PbsVideoSource> = emptyList(),
) {
    val image: String? get() = t16x9?.image ?: t4x3?.image
}

/** An image the catalog offers for a video, in one aspect/profile. */
@Serializable
data class PbsImage(
    val image: String? = null,
    val profile: String? = null,
)

/** One encoded file for a video: `hls-16x9-720p`, `mp4-16x9-720p`, ... and where it lives. */
@Serializable
data class PbsVideoSource(
    val profile: String,
    val url: String,
)

/** What PBS's redirect resolver answered for one stream list. */
@Serializable
data class PbsResolved(
    val status: String? = null,
    val url: String? = null,
)

/**
 * The rules the PBS KIDS catalog is read with, kept free of network and Android so the shapes that
 * decide whether a title plays can be tested directly.
 *
 * Only the public videos are ever asked for, and only the two profiles that are not DRM-bound are
 * played: an HLS list when there is one, an MP4 file otherwise. The 12 files a title lists are
 * one per audio and caption track, so the lists are taken in the order PBS puts them in (English
 * first) rather than deduplicated.
 */
object PbsCatalog {
    const val GRAPHQL_URL = "https://graph.services.pbskids.org/"

    /** The site only answers its own pages' requests. */
    const val SITE_ORIGIN = "https://pbskids.org"

    /** How the resolver is asked for JSON rather than a redirect. */
    const val RESOLVE_SUFFIX = "?format=json"

    private const val PAGE_SIZE = 100

    /** Enough to hold any show's public catalog; a page is 100 and no show comes near that. */
    private const val MAX_PAGES = 5

    /**
     * The shows on the site, in the order PBS lists them. The catalog namespace itself (`pbs-kids`)
     * is not a show and is left out.
     */
    val queryShows: String =
        "query { pbsKidsShows { slug title } }"

    /**
     * One show's own artwork.
     *
     * The transparent circle is the character cut-out the site puts on its show buttons; the
     * square is the crop a wider tile takes when the show has no video to show.
     */
    fun queryShowImage(slug: String): String =
        """
        query {
          pbsKidsShow(slug: ${quoted(slug)}) {
            showCircleImageTransparent { url }
            showSquareImage { url }
          }
        }
        """.trimIndent()

    /**
     * One show's public videos, newest first, with the fields the page needs.
     *
     * The image profiles are the two the site's own tiles use: a 16:9 still for the hero and rail,
     * a 4:3 one for a square-ish card.
     */
    fun queryVideos(
        slug: String,
        page: Int,
    ): String =
        """
        query {
          mediaManagerVideoSearch(showSlug: ${quoted(slug)}, available: "public", page: $page, pageSize: $PAGE_SIZE) {
            id
            title
            description_short
            duration
            asset_type
            show_slug
            episode_number
            t16x9: image(profile: "asset-kids-mezzanine1-16x9") { image profile }
            t4x3: image(profile: "asset-kids-mezzanine-4x3") { image profile }
            videos { profile url }
          }
        }
        """.trimIndent()

    fun pages(): IntRange = 1..MAX_PAGES

    fun pageSize(): Int = PAGE_SIZE

    private fun quoted(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /**
     * The ordered stream lists worth trying for a video: every HLS list, then every MP4 file.
     *
     * HLS is preferred because it adapts to the connection; the MP4 profile is the fallback for a
     * file the player can open without a playlist.
     */
    fun streamLists(video: PbsVideo): List<PbsVideoSource> {
        val hls = video.videos.filter { it.profile.startsWith("hls-", ignoreCase = true) }
        val mp4 = video.videos.filter { it.profile.startsWith("mp4-", ignoreCase = true) }
        return hls + mp4
    }

    /**
     * The first list worth asking the resolver about, or null when a video has no open stream.
     *
     * PBS rotates and refuses its own lists, so the list being advertised is not the same as the
     * list playing. The page asks this one before it offers the title; [streamLists] still holds
     * the rest, and the player tries them one by one when the title is opened.
     */
    fun checkList(video: PbsVideo): PbsVideoSource? = streamLists(video).firstOrNull()

    /**
     * The lists a check tries, best first.
     *
     * The first list is asked first and usually answers. A second list is asked only when the
     * first refuses, because PBS's lists are uneven and a check that trusted one list dropped
     * videos the player would have played. Three is enough for that and keeps a page fast.
     */
    fun checks(video: PbsVideo): List<PbsVideoSource> = streamLists(video).take(3)

    /**
     * The resolved address of a stream list, if the resolver gave a usable one.
     *
     * A resolver answer is a redirect description: `status: "ok"` and an absolute `url`. Anything
     * else — a refused or expired list, a missing address — is a failure rather than an address.
     */
    fun playableAddress(answer: PbsResolved?): String? {
        if (answer?.status != "ok") return null
        val url = answer.url?.trim().orEmpty()
        val parsed = url.toHttpUrlOrNull() ?: return null
        return if (parsed.scheme == "https" || parsed.scheme == "http") url else null
    }

    /** The title of a video, falling back to its show's name when PBS gave none. */
    fun displayTitle(
        video: PbsVideo,
        showTitle: String?,
    ): String = video.title.trim().ifEmpty { showTitle ?: "PBS KIDS" }
}
