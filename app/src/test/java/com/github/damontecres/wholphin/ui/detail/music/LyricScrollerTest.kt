package com.github.damontecres.wholphin.ui.detail.music

import org.jellyfin.sdk.model.api.LyricDto
import org.jellyfin.sdk.model.api.LyricLine
import org.jellyfin.sdk.model.api.LyricMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricScrollerTest {
    private val metadata = LyricMetadata()

    private fun timed(
        vararg startsMs: Long,
        text: String = "line",
    ) = startsMs.map { LyricLine(text = text, start = it * 10_000L) }

    @Test
    fun `nothing is current before the first timed line`() {
        val lines = timed(5_000, 10_000)
        assertNull(LyricScroller.indexAt(lines, 0))
        assertNull(LyricScroller.indexAt(lines, 4_999))
        // The intro is drawn with the first line centred and unlit.
        assertNull(LyricScroller.indexAt(lines, null))
    }

    @Test
    fun `the line current at its exact start`() {
        val lines = timed(5_000, 10_000, 20_000)
        assertEquals(0, LyricScroller.indexAt(lines, 5_000))
        assertEquals(1, LyricScroller.indexAt(lines, 10_000))
        assertEquals(2, LyricScroller.indexAt(lines, 99_000))
    }

    @Test
    fun `empty sheet has no current line`() {
        assertNull(LyricScroller.indexAt(emptyList(), 1_000))
    }

    @Test
    fun `untimed lines never become current`() {
        val untimed = List(3) { LyricLine(text = "x", start = null) }
        assertNull(LyricScroller.indexAt(untimed, 30_000))
        assertFalse(LyricScroller.hasTiming(LyricDto(lyrics = untimed, metadata = metadata)))
    }

    @Test
    fun `timing is detected from any timed line`() {
        val mixed = listOf(LyricLine("x", null), LyricLine("y", 1_000L * 10_000L))
        assertTrue(LyricScroller.hasTiming(LyricDto(lyrics = mixed, metadata = metadata)))
        assertFalse(LyricScroller.hasTiming(null))
    }

    @Test
    fun `blank lines are breaks`() {
        assertTrue(LyricScroller.isBreak(LyricLine("  ", 0L)))
        assertFalse(LyricScroller.isBreak(LyricLine("word", 0L)))
    }
}
