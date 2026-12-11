package com.github.damontecres.wholphin.ui.kids

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.pbs.PbsCatalog
import com.github.damontecres.wholphin.services.pbs.PbsShow
import com.github.damontecres.wholphin.services.pbs.PbsVideo
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.VideoType
import java.util.UUID

/** One PBS KIDS show as the page draws it: its name and its own artwork. */
data class KidsShow(
    val slug: String,
    val title: String,
    val characterImage: String?,
    val tileImage: String?,
    /** Running times of the videos the catalog published for this show, in seconds. */
    val durations: List<Int?> = emptyList(),
)

/**
 * The page's items, made from the catalog rather than from a server.
 *
 * They are cards for [BaseItemDto]s that are in memory only: a video's id is derived from its PBS
 * id so a tap can be turned back into the video it came from, its picture is PBS's own still, and
 * its running time is the video's. Nothing is written to the library.
 */
internal object KidsItems {
    fun show(
        show: PbsShow,
        videos: List<PbsVideo> = emptyList(),
    ): KidsShow =
        KidsShow(
            slug = show.slug,
            title = show.title,
            characterImage = show.characterImage,
            tileImage = show.squareImage,
            durations = videos.map { it.duration },
        )

    fun video(
        show: PbsShow,
        video: PbsVideo,
    ): BaseItem = video(show.title, show.slug, video)

    fun video(
        showTitle: String?,
        showSlug: String,
        video: PbsVideo,
    ): BaseItem {
        val image = video.image
        return BaseItem(
            data =
                BaseItemDto(
                    id = pbsItemId(video.id),
                    name = PbsCatalog.displayTitle(video, showTitle),
                    seriesName = showTitle,
                    // The show's slug, so a tap from the page becomes the show's page or stream.
                    originalTitle = showSlug,
                    type = BaseItemKind.EPISODE,
                    overview = video.description,
                    runTimeTicks = video.duration?.let { it * 10_000_000L },
                    officialRating = "TV-Y",
                    videoType = VideoType.VIDEO_FILE,
                ),
            imageUrlOverride = image,
        )
    }
}

/**
 * The card id of a PBS video.
 *
 * Derived from the PBS id alone, so the same video is the same card every time the page loads.
 */
internal fun pbsItemId(videoId: String): UUID = UUID.nameUUIDFromBytes("pbs-kids:$videoId".toByteArray())

