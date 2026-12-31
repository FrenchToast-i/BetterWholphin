@file:UseSerializers(UUIDSerializer::class)

package com.github.damontecres.wholphin.ui.nav

import androidx.navigation3.runtime.NavKey
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.CollectionFolderFilter
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.multiview.SplitGamesPlanner.WallMode
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.util.StringProvider
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.RequestHandler
import com.github.damontecres.wholphin.util.SEERR_PAGE_SIZE
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import java.util.UUID

/**
 * Represents a page in the app
 *
 * @param fullScreen whether the page should be full page aka not include the nav drawer
 */
@Serializable
sealed class Destination(
    val fullScreen: Boolean = false,
) : NavKey {
    /**
     * True for a destination that shows video or another full-screen media surface.
     *
     * The app-wide Christmas dressing is hidden over these screens (snow over a film is noise),
     * and the shell's shared motion clock stops while a video player is on top. Now Playing is the music
     * page drawn in Compose rather than a video surface; it is excluded from the app-wide dressing
     * because it keeps its own seasonal scene.
     */
    val isPlayerSurface: Boolean
        get() =
            when (this) {
                is Destination.Playback,
                is Destination.PlaybackStream,
                is Destination.PlaybackList,
                is Destination.MultiView,
                Destination.NowPlaying,
                is Destination.Slideshow,
                -> true
                else -> false
            }
    @Serializable
    data class Home(
        val id: Long = 0L,
    ) : Destination()

    @Serializable
    data object HomeSettings : Destination(true)

    @Serializable
    data class Settings(
        val screen: PreferenceScreenOption,
    ) : Destination(true)

    @Serializable
    data class SubtitleSettings(
        val hdr: Boolean,
    ) : Destination(true)

    @Serializable
    data class Search(
        val query: String = "",
    ) : Destination()

    data object UserAppPreferences : Destination(true)

    @Serializable
    data class SeriesOverview(
        val itemId: UUID,
        val type: BaseItemKind,
        val seasonEpisode: SeasonEpisodeIds? = null,
    ) : Destination() {
        override fun toString(): String = "SeriesOverview(itemId=$itemId, type=$type, seasonEpisode=$seasonEpisode)"
    }

    @Serializable
    data class MediaItem(
        val itemId: UUID,
        val type: BaseItemKind,
        val collectionType: CollectionType? = null,
        val initialSongId: UUID? = null,
    ) : Destination() {
        constructor(item: BaseItem) : this(item.id, item.type, item.data.collectionType)
    }

    @Serializable
    data class Recordings(
        val itemId: UUID,
    ) : Destination()

    @Serializable
    data class Playback(
        val itemId: UUID,
        val positionMs: Long,
        val forceTranscoding: Boolean = false,
        val backend: PlayerBackend? = null,
        val shuffle: Boolean = false,
    ) : Destination(true) {
        constructor(item: BaseItem) : this(item.id, item.resumeMs)
    }

    /**
     * A title playing from outside the library: a requested title from the personal stream server,
     * or a PBS KIDS video from PBS's own stream.
     *
     * [url] is the stream the server answered with (through its own proxy). [tmdbId] is null for a
     * PBS video, which is not a TMDB title and must never be looked up as one. [followLibrary] is
     * true only for a title watched from its first frame, which is the one case where the library
     * copy can take over without skipping anything.
     */
    @Serializable
    data class PlaybackStream(
        val url: String,
        val tmdbId: Int?,
        val title: String,
        val season: Int? = null,
        val episode: Int? = null,
        val followLibrary: Boolean = false,
        /**
         * Headers the stream's own source asked for, as `name=value` pairs.
         *
         * They are part of this destination so a configuration change does not lose them, and
         * they are credentials: a stream destination is never written to the continuity store.
         */
        val headers: List<String> = emptyList(),
        /**
         * The server's other sources, best first, tried in order when one fails to open.
         *
         * A personal server's source list is uneven: on a real answer most sources were refused
         * by the proxy and a few played. Asking for the title again would return the same list in
         * the same order, so the player carries the rest of it rather than being told twice.
         */
        val fallbackUrls: List<String> = emptyList(),
        /** Short labels for the ranked sources, aligned with [url] followed by [fallbackUrls]. */
        val sourceLabels: List<String> = emptyList(),
        /** Stable source keys for the ranked sources, in the same order as [sourceLabels]. */
        val sourceKeys: List<String> = emptyList(),
        /** Every source this title was offered, so a failure can name the last one honestly. */
        val handledUrls: List<String> = emptyList(),
        /** The PBS KIDS video's own id, for a video playing from PBS rather than from the server. */
        val pbsVideoId: String? = null,
        /** The video's running time, so the player's seek bar has an end. */
        val durationMs: Long? = null,
        /** The video's own still and description, for the player's overlay. */
        val posterUrl: String? = null,
        val description: String? = null,
        val showTitle: String? = null,
    ) : Destination(true)

    @Serializable
    data class PlaybackList(
        val itemId: UUID,
        val filter: GetItemsFilter = GetItemsFilter(),
        val startIndex: Int? = null,
        val shuffle: Boolean = false,
        val recursive: Boolean = false,
        val sortAndDirection: SortAndDirection? = null,
    ) : Destination(true) {
        override fun toString(): String = "PlaybackList(itemId=$itemId)"
    }

    @Serializable
    data class FilteredCollection(
        val itemId: UUID,
        val parentType: BaseItemKind,
        val filter: CollectionFolderFilter,
        val recursive: Boolean,
        val collectionType: CollectionType,
    ) : Destination(false)

    @Serializable
    data class ItemGrid<T>(
        val title: StringProvider,
        @Contextual val request: T,
        val requestHandler: RequestHandler<T>,
        val initialPosition: Int = 0,
        val viewOptions: ViewOptions = ViewOptions(),
    ) : Destination(false)

    @Serializable
    data class MoreHomeRow(
        val title: StringProvider,
        val config: HomeRowConfig,
        val initialPosition: Int,
    ) : Destination(false)

    @Serializable
    data class Slideshow(
        val parentId: UUID?,
        val index: Int,
        val filter: CollectionFolderFilter,
        val sortAndDirection: SortAndDirection,
        val recursive: Boolean,
        val startSlideshow: Boolean,
    ) : Destination(true)

    @Serializable
    data object Favorites : Destination(false)

    /**
     * PBS KIDS, as the app's Kids page: only the shows PBS KIDS publishes.
     */
    @Serializable
    data object Kids : Destination(false)

    /** One PBS KIDS show's page: its videos, ready to play from PBS's own streams. */
    @Serializable
    data class PbsShowPage(
        val slug: String,
        val title: String,
    ) : Destination(false)

    /**
     * The tuner's fixture board, beside Live TV rather than inside its tab strip.
     *
     * Live TV is now the EPG. Sport is a different question (what is on, what is next, which
     * day), so it gets its own destination and never draws the guide.
     */
    @Serializable
    data object Sports : Destination(false)

    /**
     * The game wall: several live channels at once, one of them with sound.
     *
     * [mode] picks the carousel, the 2x2 grid or the 3x3 grid from the Sports page. It is full
     * screen because it is a picture, not a page: a bar over the games would both cover one of
     * them and take the frame the wall exists to use.
     */
    @Serializable
    data class MultiView(
        val mode: WallMode = WallMode.TWO_BY_TWO,
        /** Live channels picked for the horizontal view, in carousel order. */
        val channelIds: List<UUID> = emptyList(),
    ) : Destination(true)

    /**
     * The MCU shelf: every Marvel Studios film in release order, on a timeline.
     *
     * Reached from the MCU tile in a movie library's Collections tab. Films the server owns play
     * from the timeline; the rest are looked up in Discover so they can be requested.
     */
    @Serializable
    data object Mcu : Destination(false)

    @Serializable
    data object Discover : Destination(false)

    @Serializable
    data class DiscoveredItem(
        val item: DiscoverItem,
        // Index to scroll to on the person page grid
        val startIndex: Int = 0,
    ) : Destination(false)

    @Serializable
    data class DiscoverMoreResult(
        val type: DiscoverRequestType,
        val startIndex: Int = SEERR_PAGE_SIZE,
        val initialFilter: DiscoverFilter = DiscoverFilter(),
        val titleOverride: StringProvider? = null,
    ) : Destination(false)

    @Serializable
    data object NowPlaying : Destination(true)

    /** The Star 102.5 live radio station page. */
    @Serializable
    data object StarRadio : Destination(false)

    @Serializable
    data object UpdateApp : Destination(true)

    @Serializable
    data object License : Destination(true)

    @Serializable
    data object Debug : Destination(true)

    @Serializable
    data object BugReports : Destination(true)
}
