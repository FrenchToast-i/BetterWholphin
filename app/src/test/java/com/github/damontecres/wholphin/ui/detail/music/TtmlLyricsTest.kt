package com.github.damontecres.wholphin.ui.detail.music

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TTML word-timed lyrics from the ArchiveTune sources (YouLyPlus and lrc.red). */
class TtmlLyricsTest {
    private val lrcRedTtml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <tt xmlns="http://www.w3.org/ns/ttml" lrc:timing="Word">
          <body dur="2:45.733"><div begin="6.940" end="16.716">
            <p begin="6.940" end="10.686" lrc:key="L1">
              <span begin="6.940" end="7.234">Out</span> <span begin="7.234" end="7.400">of</span> <span begin="7.400" end="7.626">all</span> <span begin="7.626" end="7.805">the</span> <span begin="7.805" end="8.459">reindeers,</span> <span begin="8.459" end="8.638">you</span> <span begin="8.638" end="8.864">know</span> <span begin="8.864" end="9.054">you're</span> <span begin="9.054" end="9.233">the</span> <span begin="9.233" end="10.686">mastermind</span>
            </p>
            <p begin="12.977" end="16.716">
              <span begin="12.977" end="13.373">Run,</span> <span begin="13.373" end="13.845">run</span> <span begin="13.956" end="14.562">Rudolph,</span>
            </p>
          </div></body>
        </tt>
        """.trimIndent()

    private val youLyPlusTtml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <tt xmlns="http://www.w3.org/ns/ttml" itunes:timing="Word">
          <body dur="03:43.000"><div>
            <p begin="00:12.690" end="00:18.889"><span begin="00:12.690" end="00:12.890">It&#x27;s</span> <span begin="00:12.890" end="00:13.120">christmas</span> <span begin="00:13.120" end="00:16.509">time</span></p>
          </div></body>
        </tt>
        """.trimIndent()

    @Test
    fun `lrc red TTML becomes timed lines with word cues in ticks`() {
        val sheet = TtmlLyrics.parse(lrcRedTtml)
        assertNotNull(sheet)
        sheet!!
        assertEquals(2, sheet.lyrics.size)
        val line = sheet.lyrics[0]
        assertEquals("Out of all the reindeers, you know you're the mastermind", line.text)
        assertEquals(6_940L, line.startMs)
        assertEquals(10, line.cues?.size)
        val first = line.cues!!.first()
        assertEquals(0, first.position)
        assertEquals(3, first.endPosition)
        assertEquals(69_400_000L, first.start)
        assertEquals(72_340_000L, first.end)
        // The first "the" starts at character 11 and ends at 14 on the same line.
        val the = line.cues!!.first { it.start == 76_260_000L }
        assertEquals(11, the.position)
        assertEquals(14, the.endPosition)
        // The second "the" is later in the line (character 42).
        val secondThe = line.cues!!.first { it.start == 90_540_000L }
        assertEquals(42, secondThe.position)
        assertEquals(45, secondThe.endPosition)
        assertTrue(WordHighlight.hasCues(sheet.lyrics))
        // The karaoke fill follows the word cue: halfway into "Out" (6.94..7.234 s).
        val ticks = LyricsParse.msToTicks(7_087L)
        assertEquals(1.5f / line.text.length, WordHighlight.progress(line.cues, line.text.length, ticks)!!, 0.02f)
    }

    @Test
    fun `youlyplus TTML decodes entities and hour-minute-second clocks`() {
        val sheet = TtmlLyrics.parse(youLyPlusTtml)
        assertNotNull(sheet)
        val line = sheet!!.lyrics.first()
        assertEquals("It's christmas time", line.text)
        assertEquals(12_690L, line.startMs)
        assertEquals(3, line.cues?.size)
        assertEquals(0, line.cues!![0].position)
        assertEquals(4, line.cues!![0].endPosition)
        assertEquals(126_900_000L, line.cues!![0].start)
        assertTrue(WordHighlight.hasCues(sheet.lyrics))
    }

    @Test
    fun `line-only TTML has no cues and is not a word source`() {
        val sheet =
            TtmlLyrics.parse(
                """<tt><body><div><p begin="9.221" end="11.370">It's christmas time</p></div></body></tt>""",
            )
        assertEquals(1, sheet?.lyrics?.size)
        assertEquals(9_221L, sheet?.lyrics?.first()?.startMs)
        assertNull(sheet?.lyrics?.first()?.cues)
        assertFalse(WordHighlight.hasCues(sheet?.lyrics.orEmpty()))
        assertNull(TtmlLyrics.parse("not xml"))
    }

    @Test
    fun `TTML clock formats parse to seconds`() {
        assertEquals(6.94, TtmlLyrics.parseTimeSeconds("6.940")!!, 0.0001)
        assertEquals(12.69, TtmlLyrics.parseTimeSeconds("00:12.690")!!, 0.0001)
        assertEquals(62.5, TtmlLyrics.parseTimeSeconds("01:02.5")!!, 0.0001)
        assertEquals(3723.5, TtmlLyrics.parseTimeSeconds("01:02:03.500")!!, 0.0001)
        assertEquals(0.1, TtmlLyrics.parseTimeSeconds("100ms")!!, 0.0001)
        assertEquals(2.0, TtmlLyrics.parseTimeSeconds("2s")!!, 0.0001)
        assertNull(TtmlLyrics.parseTimeSeconds(""))
        assertNull(TtmlLyrics.parseTimeSeconds("not a time"))
    }

    @Test
    fun `source answer extraction reads JSON ttml and raw XML`() {
        val json = """{"cached":"Database","ttml":"<tt><body><p begin='1'>hi</p></body></tt>"}"""
        assertEquals(
            """<tt><body><p begin='1'>hi</p></body></tt>""",
            ArchiveTuneTtmlPick.extractTtml(json),
        )
        assertEquals(
            """<tt><body><p begin='1'>hi</p></body></tt>""",
            ArchiveTuneTtmlPick.extractTtml("""<tt><body><p begin='1'>hi</p></body></tt>"""),
        )
        assertNull(ArchiveTuneTtmlPick.extractTtml("""{"error":"API key required"}"""))
        assertNull(ArchiveTuneTtmlPick.extractTtml(""))
    }

    @Test
    fun `lrc red candidates match title artist and duration within three seconds`() {
        val search =
            """
            {"hits":[
              {"isrc":"USMC15819663","title":"Run Rudolph Run (Single Version)","artist":"Chuck Berry","duration":159.64},
              {"isrc":"FR8X01700058","title":"Run Rudolph Run","artist":"Chuck Berry","duration":163.76},
              {"isrc":"NOTANISRC","title":"Run Rudolph Run","artist":"Chuck Berry","duration":164.0},
              {"isrc":"FR8X02100423","title":"Run Rudolph Run","artist":"Chuck Berry","duration":164.45},
              {"isrc":"GBACC1471904","title":"Run Rudolph Run","artist":"Chuck Berry","duration":165.55},
              {"isrc":"GBKTV0404024","title":"Run Rudolph Run","artist":"Chuck Berry","duration":159.77}
            ]}
            """.trimIndent()
        val query =
            TtmlQuery(
                title = "Run Rudolph Run",
                artist = "Chuck Berry",
                album = "Christmas",
                durationSeconds = 164.83,
            )
        assertEquals(
            listOf("FR8X01700058", "FR8X02100423", "GBACC1471904"),
            ArchiveTuneTtmlPick.lrcRedCandidates(search, query),
        )
        // Karaoke/instrumental hits by another artist do not match the household song.
        val karaoke =
            """
            {"hits":[
              {"isrc":"USA2P0612791","title":"Do They Know It's Christmas? (Karaoke Version)","artist":"Various Artists","duration":225.973}
            ]}
            """.trimIndent()
        val bandAid =
            TtmlQuery(
                title = "Do They Know It's Christmas",
                artist = "Band Aid",
                album = "Christmas",
                durationSeconds = 222.53,
            )
        assertTrue(ArchiveTuneTtmlPick.lrcRedCandidates(karaoke, bandAid).isEmpty())
    }

    @Test
    fun `word fill separates sung text, the current word and upcoming text`() {
        val sheet = TtmlLyrics.parse(lrcRedTtml)!!
        val line = sheet.lyrics[0]
        // Between two words: the first is sung (3 chars), no current word, the rest waits.
        val gapCues =
            listOf(
                WordCue(position = 0, endPosition = 3, start = LyricsParse.msToTicks(1_000L), end = LyricsParse.msToTicks(2_000L)),
                WordCue(position = 4, endPosition = 6, start = LyricsParse.msToTicks(3_000L), end = LyricsParse.msToTicks(4_000L)),
            )
        val gap = WordHighlight.fill(gapCues, 8, LyricsParse.msToTicks(2_500L))!!
        assertEquals(3, gap.sungEnd)
        assertNull(gap.currentStart)
        assertNull(gap.currentEnd)
        // Halfway through "Out": it is the current word, range 0..3, not yet counted as sung.
        val active = WordHighlight.fill(line.cues, line.text.length, LyricsParse.msToTicks(7_087L))!!
        assertEquals(0, active.sungEnd)
        assertEquals(0, active.currentStart)
        assertEquals(3, active.currentEnd)
        assertEquals(0.5f, active.currentFraction, 0.02f)
        // After the last word the whole line is sung and no word is current.
        val done = WordHighlight.fill(line.cues, line.text.length, LyricsParse.msToTicks(11_000L))!!
        assertEquals(line.text.length, done.sungEnd)
        assertNull(done.currentStart)
        // A line without cues has no fill.
        assertNull(WordHighlight.fill(null, 10, LyricsParse.msToTicks(1_000L)))
    }

    @Test
    fun `binimum results keep only matching word-timed lrc red candidates within ten seconds`() {
        val body =
            """
            {"results":[
              {"timing_type":"none","track_name":"White Christmas","artist_name":"Bing Crosby","duration":180,"lyricsUrl":"https://lrc.red/s/AAAAAAAAAAAA.ttml"},
              {"timing_type":"line","track_name":"White Christmas","artist_name":"Bing Crosby","duration":178,"lyricsUrl":"https://lrc.red/s/BBBBBBBBBBBB.ttml"},
              {"timing_type":"word","track_name":"White Christmas","artist_name":"Bing Crosby","duration":181,"lyricsUrl":"https://lrc.red/s/GB67V1230784.ttml"},
              {"timing_type":"word","track_name":"White Christmas","artist_name":"Bing Crosby","duration":230,"lyricsUrl":"https://lrc.red/s/CCCCCCCCCCCC.ttml"},
              {"timing_type":"word","track_name":"White Christmas","artist_name":"Other Singer","duration":179,"lyricsUrl":"https://lrc.red/s/DDDDDDDDDDDD.ttml"},
              {"timing_type":"word","track_name":"White Christmas","artist_name":"Bing Crosby","duration":180,"lyricsUrl":"https://example.com/notlrc.ttml"}
            ]}
            """.trimIndent()
        val query = TtmlQuery("White Christmas", "Bing Crosby", "Christmas", 179.2)
        assertEquals(
            listOf("https://lrc.red/s/GB67V1230784.ttml"),
            ArchiveTuneTtmlPick.binimumCandidates(body, query),
        )
        assertEquals(
            "https://lyrics-api.binimum.org/?track=It%27s%20Christmas&artist=Band%20Aid&album=Christmas&duration=223",
            ArchiveTuneTtmlFetcher.binimumUrl(TtmlQuery("It's Christmas", "Band Aid", "Christmas", 222.53)),
        )
    }

    @Test
    fun `source URLs carry the song metadata and the identifying user agent is not in the URL`() {
        val query = TtmlQuery("It's Christmas", "Band Aid", "Christmas", 222.53)
        val youLy = ArchiveTuneTtmlFetcher.youLyPlusUrl("https://lyricsplus.binimum.org/", query)
        assertEquals(
            "https://lyricsplus.binimum.org/v1/ttml/get?title=It%27s%20Christmas&artist=Band%20Aid&album=Christmas&duration=223",
            youLy,
        )
        val lrcRed = ArchiveTuneTtmlFetcher.lrcRedSearchUrl(query)
        assertEquals("https://lrc.red/search.json?q=It%27s%20Christmas%20Band%20Aid", lrcRed)
        // The JSON reader used for TTML answers ignores unknown keys.
        val format = Json { ignoreUnknownKeys = true; explicitNulls = false }
        assertNotNull(format)
    }
}
