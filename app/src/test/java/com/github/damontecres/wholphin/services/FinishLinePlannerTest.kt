package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.services.FinishLinePlanner.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class FinishLinePlannerTest {
    private val bedtime = 23 * 60 + 30 // 23:30

    @Test
    fun `a film that ends before bed fits`() {
        val finish = FinishLinePlanner.finish(LocalTime.of(21, 0), 100, bedtime)
        assertEquals(Verdict.FITS, finish.verdict)
        assertEquals(-50, finish.overByMinutes)
    }

    @Test
    fun `ending at the bedtime is tight, not a fit`() {
        val finish = FinishLinePlanner.finish(LocalTime.of(22, 30), 60, bedtime)
        assertEquals(Verdict.TIGHT, finish.verdict)
        assertEquals(0, finish.overByMinutes)
    }

    @Test
    fun `a long overrun is a warning`() {
        val finish = FinishLinePlanner.finish(LocalTime.of(22, 0), 130, bedtime)
        assertEquals(Verdict.OVERRUN, finish.verdict)
        assertEquals(40, finish.overByMinutes)
    }

    @Test
    fun `a bedtime after midnight wraps rather than reading as a whole day`() {
        // 00:30 bedtime stored as 1470; ending at 00:40 is ten minutes over, not 23h10m under.
        val finish = FinishLinePlanner.finish(LocalTime.of(23, 0), 100, 1470)
        assertEquals(Verdict.TIGHT, finish.verdict)
        assertEquals(10, finish.overByMinutes)
    }

    @Test
    fun `the difference is signed and bounded to half a day`() {
        assertEquals(60, FinishLinePlanner.modularDifference(60, 0))
        assertEquals(-60, FinishLinePlanner.modularDifference(0, 60))
        // 23:00 against a 00:30 bedtime is 22h30m ahead of the day, which reads as 90m short.
        assertEquals(-90, FinishLinePlanner.modularDifference(1380, 30))
    }

    @Test
    fun `nothing to compare is unknown`() {
        assertFalse(FinishLinePlanner.finish(LocalTime.of(21, 0), 0, bedtime).known)
        assertFalse(FinishLinePlanner.finish(LocalTime.of(21, 0), 100, null).known)
        assertFalse(FinishLinePlanner.finish(startMinutes = 1260, remainingMinutes = null, bedtimeMinutes = bedtime).known)
        assertTrue(FinishLinePlanner.finish(LocalTime.of(21, 0), 60, bedtime).known)
    }
}
