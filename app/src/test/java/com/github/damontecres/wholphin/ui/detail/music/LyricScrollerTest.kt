package com.github.damontecres.wholphin.ui.detail.music

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricScrollerTest {
    private fun timed(
        vararg startsMs: Long,
        text: String = "line",
    ) = startsMs.map { LyricSheetLine(text = text, start = it * 10_000L) }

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
        val untimed = List(3) { LyricSheetLine(text = "x", start = null) }
        assertNull(LyricScroller.indexAt(untimed, 30_000))
        assertFalse(LyricScroller.hasTiming(LyricSheet(lyrics = untimed)))
    }

    @Test
    fun `timing is detected from any timed line`() {
        val mixed = listOf(LyricSheetLine("x", null), LyricSheetLine("y", 1_000L * 10_000L))
        assertTrue(LyricScroller.hasTiming(LyricSheet(lyrics = mixed)))
        assertFalse(LyricScroller.hasTiming(null))
    }

    @Test
    fun `blank lines are breaks`() {
        assertTrue(LyricScroller.isBreak(LyricSheetLine("  ", 0L)))
        assertFalse(LyricScroller.isBreak(LyricSheetLine("word", 0L)))
    }

    @Test
    fun `the sheet anchor is in line heights of dp`() {
        val lines = timed(1_000, 2_000, 3_000)
        assertEquals(0.dp, lyricAnchor(lines, null, 62.dp))
        assertEquals(0.dp, lyricAnchor(lines, 0, 62.dp))
        assertEquals(124.dp, lyricAnchor(lines, 2, 62.dp))
    }
}
