package com.github.damontecres.wholphin.ui.detail.music

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The karaoke fill, against the answer the ArchiveTune Lyrics plugin really sends.
 *
 * The sample is the plugin's own documentation (docs/jellyfin-lyrics-plugin.md, section 6): one
 * line, "Rocking around", two cues at character 0..4 and 4..7, in ticks.
 */
class WordHighlightTest {
    private val format =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
        }

    private val pluginAnswer =
        """
        {
          "Metadata": { "IsSynced": true },
          "Lyrics": [
            {
              "Text": "Rocking around",
              "Start": 74600000,
              "Cues": [
                { "Position": 0, "EndPosition": 4, "Start": 74600000, "End": 79000000 },
                { "Position": 4, "EndPosition": 7, "Start": 79000000, "End": 79800000 }
              ]
            }
          ]
        }
        """.trimIndent()

    private fun lyricLineSheet(vararg cues: WordCue, text: String = "abc def gh") =
        LyricSheet(lyrics = listOf(LyricSheetLine(text = text, start = 0L, cues = cues.toList())))

    @Test
    fun `the plugin's answer keeps its cues and reads its lines`() {
        val sheet = format.decodeFromString<LyricSheet>(pluginAnswer)
        assertEquals(1, sheet.lyrics.size)
        val line = sheet.lyrics.first()
        assertEquals("Rocking around", line.text)
        assertEquals(7_460L, line.startMs)
        assertEquals(2, line.cues?.size)
        assertEquals(0, line.cues?.first()?.position)
        assertEquals(4, line.cues?.first()?.endPosition)
        assertTrue(WordHighlight.hasCues(sheet.lyrics))
    }

    @Test
    fun `a line-timed answer has no cues and no fill`() {
        val sheet =
            format.decodeFromString<LyricSheet>(
                """{"Lyrics":[{"Text":"hello","Start":10000000}]}""",
            )
        assertEquals(1_000L, sheet.lyrics.first().startMs)
        assertFalse(WordHighlight.hasCues(sheet.lyrics))
        assertNull(WordHighlight.progress(sheet.lyrics.first().cues, 5, 2_000L))
    }

    @Test
    fun `the fill waits before the line, moves through it, and holds at its end`() {
        val sheet = format.decodeFromString<LyricSheet>(pluginAnswer)
        val line = sheet.lyrics.first()
        val length = line.text.length
        // `progress` takes the song's clock in ticks, like the cues it compares with: the sheet
        // is handed the player's position in milliseconds, which this multiplies by 10,000.
        fun at(ms: Long) = WordHighlight.progress(line.cues, length, ms * 10_000L)!!
        // Before the first word: nothing is lit.
        assertEquals(0f, at(7_000L), 0.001f)
        // Halfway into the first word (7.46 s .. 7.90 s): half of "Rocking" is lit.
        assertEquals(2f / length, at(7_680L), 0.02f)
        // The exact end of the first cue: all of "Rock" is lit, "ing" waits.
        assertEquals(4f / length, at(7_900L), 0.001f)
        // Past the last cue: the whole line is lit.
        assertEquals(1f, at(9_000L), 0.001f)
    }

    @Test
    fun `waiting shares are only for the current line`() {
        val t = 10_000L
        val line1 =
            LyricSheetLine(
                text = "abc def",
                start = 1_000L * t,
                cues =
                    listOf(
                        WordCue(position = 0, endPosition = 3, start = 1_000L * t, end = 2_000L * t),
                        WordCue(position = 3, endPosition = 7, start = 2_000L * t, end = 3_000L * t),
                    ),
            )
        val lines = listOf(LyricSheetLine(text = "abc", start = 0L), line1)
        // Halfway through the first word (1.0 s .. 2.0 s): 2 of the 7 characters are lit, so 5 of
        // 7 wait. The share is computed against the time, not read from the first test's result.
        val shares = WordHighlight.waitingShares(lines, current = 1, positionTicks = 1_500L * t)
        assertEquals(0f, shares[0], 0.001f)
        assertTrue("share=${shares[1]}", shares[1] in 0.85f..0.87f)
        // Before the first word the whole line waits; after the last cue nothing waits.
        assertTrue(WordHighlight.waitingShares(lines, 1, 999L * t)[1] > 0.99f)
        assertEquals(0f, WordHighlight.waitingShares(lines, 1, 3_000L * t)[1], 0.001f)
        // The line alone, computed directly: the two agree.
        val direct = 1f - WordHighlight.progress(line1.cues, line1.text.length, 1_500L * t)!!
        assertEquals(direct, shares[1], 0.0001f)
    }

    @Test
    fun `cues without an end light as far as they start`() {
        val lines = lyricLineSheet(WordCue(position = 0, endPosition = 3, start = 0L)).lyrics
        assertEquals(3f / 9f, WordHighlight.progress(lines.first().cues, 9, 10L)!!, 0.001f)
    }

    @Test
    fun `character positions past the text are clamped`() {
        val lines = lyricLineSheet(WordCue(position = 0, endPosition = 99, start = 0L, end = 0L)).lyrics
        assertEquals(1f, WordHighlight.progress(lines.first().cues, 9, 10L)!!, 0.001f)
    }

    @Test
    fun `a missing clock leaves the line whole`() {
        val lines = lyricLineSheet(WordCue(position = 0, endPosition = 3, start = 0L, end = 10L)).lyrics
        assertNull(WordHighlight.progress(lines.first().cues, 9, null))
    }
}
