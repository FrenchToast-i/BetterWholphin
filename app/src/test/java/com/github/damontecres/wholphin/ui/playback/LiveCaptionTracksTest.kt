package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCaptionTracksTest {
    private fun tracks(vararg formats: Pair<String, Format>): Tracks =
        Tracks(
            formats.map { (_, format) ->
                val group = androidx.media3.common.TrackGroup(format)
                Tracks.Group(group, false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(false))
            },
        )

    private fun text(language: String?, label: String?): Format =
        Format
            .Builder()
            .setId("${language ?: label}")
            .setSampleMimeType("text/vtt")
            .setLanguage(language)
            .setLabel(label)
            .build()

    private fun video(): Format =
        Format
            .Builder()
            .setId("video")
            .setSampleMimeType("video/avc")
            .build()

    @Test
    fun `reads the jellysports english caption track`() {
        val tracks = tracks("video" to video(), "cc" to text("en", "English"))
        val found = LiveCaptionTracks.fromTracks(tracks)
        assertEquals(1, found.size)
        assertEquals(LiveCaptionTracks.INDEX_BASE, found[0].index)
        assertEquals("English", found[0].displayTitle)
        assertEquals("English", LiveCaptionTracks.toSimpleStreams(found)[0].displayTitle)
        assertTrue(LiveCaptionTracks.isLiveCaptionIndex(found[0].index))
        assertFalse(LiveCaptionTracks.isLiveCaptionIndex(2))
        assertFalse(LiveCaptionTracks.isLiveCaptionIndex(null))
    }

    @Test
    fun `prefers the profile language then english then the first track`() {
        val es = LiveCaptionTrack(LiveCaptionTracks.INDEX_BASE, 1, "es", "Spanish")
        val en = LiveCaptionTrack(LiveCaptionTracks.INDEX_BASE + 1, 2, "en", "English")
        val fr = LiveCaptionTrack(LiveCaptionTracks.INDEX_BASE + 2, 3, "fr", "French")
        assertEquals(en, LiveCaptionTracks.pickDefault(listOf(es, en, fr), null))
        assertEquals(es, LiveCaptionTracks.pickDefault(listOf(es, en, fr), "spanish"))
        assertEquals(en, LiveCaptionTracks.pickDefault(listOf(es, en, fr), "eng"))
        assertEquals(fr, LiveCaptionTracks.pickDefault(listOf(fr), "de"))
        assertNull(LiveCaptionTracks.pickDefault(emptyList(), "en"))
    }

    @Test
    fun `selection sets an override or disables text tracks`() {
        val cc = text("en", "English")
        val found = LiveCaptionTracks.fromTracks(tracks("cc" to cc))
        val track = assertNotNull(found.firstOrNull())
        val base = androidx.media3.common.TrackSelectionParameters.Builder().build()
        val selected =
            LiveCaptionTracks.applySelection(base, tracks("cc" to cc), found.first())
        assertTrue(selected.overrides.isNotEmpty())
        assertFalse(selected.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        val off = LiveCaptionTracks.applySelection(selected, tracks("cc" to cc), null)
        assertTrue(off.overrides.isEmpty())
        assertTrue(off.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
    }
}
