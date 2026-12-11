package com.github.damontecres.wholphin.services.pbs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The PBS KIDS rules a video's playability rests on: which of its files are tried, in what order,
 * and what a resolver answer has to say before it is an address the player can open.
 */
class PbsCatalogTest {
    private fun video(vararg profiles: String) =
        PbsVideo(
            id = "c8ee339b-6747-4020-8988-5a3f850fe00d",
            title = "Spots in the Desert",
            videos = profiles.map { PbsVideoSource(profile = it, url = "https://urs.pbs.org/redirect/$it/p/pbs-kids/") },
        )

    /** A real title lists 12 files (audio and caption tracks); both HLS lists play before the MP4s. */
    @Test
    fun `every hls list is tried before any mp4 file`() {
        val lists =
            PbsCatalog
                .streamLists(
                    video(
                        "mp4-16x9-baseline",
                        "mp4-16x9-720p",
                        "hls-16x9-720p",
                        "hls-16x9-1080p",
                        "hls-16x9-720p",
                        "mp4-16x9-baseline",
                    ),
                ).map { it.profile }
        assertEquals(
            listOf("hls-16x9-720p", "hls-16x9-1080p", "hls-16x9-720p", "mp4-16x9-baseline", "mp4-16x9-720p", "mp4-16x9-baseline"),
            lists,
        )
    }

    @Test
    fun `a title with no known profile has nothing to try`() {
        assertEquals(emptyList<PbsVideoSource>(), PbsCatalog.streamLists(video("dash-1080")))
        assertNull(PbsCatalog.checkList(video("dash-1080")))
    }

    /** The page proves a video with the one list the player would open first. */
    @Test
    fun `the list checked is the one played first`() {
        val title = video("mp4-16x9-720p", "hls-16x9-1080p", "hls-16x9-720p")
        assertEquals(PbsCatalog.streamLists(title).first(), PbsCatalog.checkList(title))
        assertEquals("hls-16x9-1080p", PbsCatalog.checkList(title)?.profile)
    }

    /** PBS's lists are uneven, so a check asks more than one — but never more than three. */
    @Test
    fun `a check tries the first lists, best first`() {
        val title = video("mp4-1", "hls-a", "hls-b", "hls-c", "hls-d")
        assertEquals(listOf("hls-a", "hls-b", "hls-c"), PbsCatalog.checks(title).map { it.profile })
        assertEquals(listOf("hls-a"), PbsCatalog.checks(video("hls-a")).map { it.profile })
    }

    /** The resolver's own answer: a redirect description, not a media file. */
    @Test
    fun `a resolved answer is the media address`() {
        val address = "https://kids.pbs-video.pbs.org/p/pbs-kids/sid/4dca/videos/wild-kratts/x/y/z/playlist.m3u8"
        assertEquals(
            address,
            PbsCatalog.playableAddress(PbsResolved(status = "ok", url = address)),
        )
    }

    @Test
    fun `only an ok answer is an address`() {
        val address = "https://kids.pbs-video.pbs.org/p/pbs-kids/x.m3u8"
        assertNull(PbsCatalog.playableAddress(PbsResolved(status = "not_found", url = address)))
        assertNull(PbsCatalog.playableAddress(PbsResolved(status = "ok", url = null)))
        assertNull(PbsCatalog.playableAddress(PbsResolved(status = "ok", url = "not a url")))
        assertNull(PbsCatalog.playableAddress(null))
    }

    /** A slug is written into a query string, so its quotes have to be escaped. */
    @Test
    fun `a quote in a slug is escaped`() {
        val query = PbsCatalog.queryVideos("wild-kratts\" }", 1)
        assertTrue(query.contains("showSlug: \"wild-kratts\\\" }\""))
    }

    @Test
    fun `a video's title falls back to its show`() {
        assertEquals("Spots in the Desert", PbsCatalog.displayTitle(video("hls-16x9-720p"), "Wild Kratts"))
        assertEquals("Wild Kratts", PbsCatalog.displayTitle(video("hls-16x9-720p").copy(title = " "), "Wild Kratts"))
    }
}
