package com.github.damontecres.wholphin.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the glass backdrop motion samplers.
 *
 * The wash reads drift and sweep from the shared clock inside its draw lambda; both are pure
 * functions of elapsed time, so they can be pinned here without a Compose runtime.
 */
class GlassMotionTest {
    @Test
    fun driftStaysInsideTheUnitDiscAndIsFinite() {
        val drift = GlassWanderDrift()
        var elapsed = 0.0
        while (elapsed <= 600_000.0) {
            val sample = drift.sample(elapsed)
            assertTrue("x not finite at $elapsed", sample.x.isFinite())
            assertTrue("y not finite at $elapsed", sample.y.isFinite())
            assertTrue("rotation not finite at $elapsed", sample.rotation.isFinite())
            assertTrue("x left the disc at $elapsed", kotlin.math.abs(sample.x) <= 0.86f)
            assertTrue("y left the disc at $elapsed", kotlin.math.abs(sample.y) <= 0.86f)
            elapsed += 1_000.0
        }
        val zero = drift.sample(0.0)
        assertEquals(GlassDriftSample.Zero, zero)
    }

    @Test
    fun driftIsDeterministicForTheSameElapsedTime() {
        val times = listOf(1_000.0, 7_500.0, 123_456.0, 500_000.0)
        for (time in times) {
            val a = GlassWanderDrift().sample(time)
            val b = GlassWanderDrift().sample(time)
            assertEquals("pose differs at $time", a, b)
        }
    }

    @Test
    fun driftHistoryPruningDoesNotChangeThePose() {
        val stepped = GlassWanderDrift()
        var t = 0.0
        while (t < 120_000.0) {
            t += 1_000.0
            stepped.sample(t)
        }
        val fresh = GlassWanderDrift().sample(120_000.0)
        assertEquals(fresh, stepped.sample(120_000.0))
    }

    @Test
    fun driftHandlesMultiDayElapsedTimeWithoutStalling() {
        // A device left on the home screen for a week: elapsed time is large but Double keeps
        // millisecond precision, and the sampler must still return a bounded pose.
        val weekMs = 7.0 * 24.0 * 60.0 * 60.0 * 1_000.0
        val drift = GlassWanderDrift()
        val first = drift.sample(weekMs)
        val second = drift.sample(weekMs + BackdropFrameIntervalNanos / 1_000_000.0)
        assertTrue(first.x.isFinite() && first.y.isFinite())
        assertTrue(second.x.isFinite() && second.y.isFinite())
        assertTrue(kotlin.math.abs(first.x) <= 0.86f && kotlin.math.abs(first.y) <= 0.86f)
        assertTrue(kotlin.math.abs(second.x) <= 0.86f && kotlin.math.abs(second.y) <= 0.86f)
    }

    @Test
    fun sweepGoesOutAndBackOverThirtySeconds() {
        assertEquals(0f, glassWashSweep(0.0), 1e-4f)
        assertEquals(1f, glassWashSweep(15_000.0), 1e-4f)
        assertEquals(0f, glassWashSweep(30_000.0), 1e-4f)
        assertEquals(1f, glassWashSweep(45_000.0), 1e-4f)
        val halfwayOut = glassWashSweep(7_500.0)
        assertTrue(halfwayOut > 0f && halfwayOut < 1f)
        // Precision stays intact after a long session (modulo is computed in Double).
        assertEquals(glassWashSweep(7_500.0), glassWashSweep(7_500.0 + 30_000.0 * 100_000.0), 1e-4f)
    }

    @Test
    fun backdropClockStartsAtZero() {
        val clock = BackdropFrameClock()
        assertEquals(0L, clock.elapsedNanos)
    }

    @Test
    fun loopProgressWrapsAtThePeriodAndHoldsAtRest() {
        assertEquals(0f, glassLoopProgress(0L, 1_600), 1e-6f)
        assertEquals(0.5f, glassLoopProgress(800_000_000L, 1_600), 1e-6f)
        assertEquals(0f, glassLoopProgress(1_600_000_000L, 1_600), 1e-6f)
        // A long session still wraps cleanly because the modulo happens in integer nanoseconds.
        val manyPeriods = 1_600_000_000L * 100_000L + 800_000_000L
        assertEquals(0.5f, glassLoopProgress(manyPeriods, 1_600), 1e-6f)
        assertEquals(0f, glassLoopProgress(1_000L, 0), 0f)
    }

    @Test
    fun reverseLoopGoesOutAndBackOverTwoPeriods() {
        assertEquals(0f, glassReverseLoopProgress(0L, 4_000), 1e-6f)
        assertEquals(1f, glassReverseLoopProgress(4_000_000_000L, 4_000), 1e-6f)
        assertEquals(0f, glassReverseLoopProgress(8_000_000_000L, 4_000), 1e-6f)
        assertEquals(0.5f, glassReverseLoopProgress(2_000_000_000L, 4_000), 1e-6f)
        assertEquals(0.5f, glassReverseLoopProgress(6_000_000_000L, 4_000), 1e-6f)
        val cycle = 8_000_000_000L * 50_000L
        assertEquals(1f, glassReverseLoopProgress(cycle + 4_000_000_000L, 4_000), 1e-6f)
    }

    @Test
    fun marqueeStaysStillWhenTheLabelFits() {
        // content 100px in a 120px slot: never overflows, never reads the clock into motion.
        assertEquals(0f, glassMarqueeOffsetPx(10_000.0, 100, 120, 1f), 0f)
        assertEquals(0.0, glassMarqueeTotalMillis(100, 120, 1f), 0.0)
        assertEquals(0f, glassMarqueeOffsetPx(10_000.0, 120, 120, 1f), 0f)
    }

    @Test
    fun marqueeScrollsThreePassesWithDelaysThenRests() {
        // density 1, 40dp/s = 0.04 px/ms; 200px content + round(120/3)=40px spacing = 240px
        // per pass, 6000ms per pass, 250ms lead-in, 1200ms between passes.
        val content = 200
        val container = 120
        val density = 1f
        val total = glassMarqueeTotalMillis(content, container, density)
        assertEquals(250.0 + 3 * 6000.0 + 2 * 1200.0, total, 0.001)
        assertEquals(0f, glassMarqueeOffsetPx(0.0, content, container, density), 0f)
        assertEquals(0f, glassMarqueeOffsetPx(250.0, content, container, density), 0f)
        assertEquals(120f, glassMarqueeOffsetPx(250.0 + 3000.0, content, container, density), 0.01f)
        assertEquals(240f, glassMarqueeOffsetPx(250.0 + 6000.0, content, container, density), 0.01f)
        // Holds at the end of a pass during the pause between passes.
        assertEquals(240f, glassMarqueeOffsetPx(250.0 + 6000.0 + 600.0, content, container, density), 0.01f)
        // Second pass starts again from the left edge.
        assertEquals(0f, glassMarqueeOffsetPx(250.0 + 7200.0, content, container, density), 0.01f)
        assertEquals(120f, glassMarqueeOffsetPx(250.0 + 7200.0 + 3000.0, content, container, density), 0.01f)
        // Last pass snaps back to rest once its scroll ends.
        assertEquals(0f, glassMarqueeOffsetPx(250.0 + 2 * 7200.0 + 6000.0, content, container, density), 0.01f)
        assertEquals(0f, glassMarqueeOffsetPx(total, content, container, density), 0f)
        assertEquals(0f, glassMarqueeOffsetPx(total + 30_000.0, content, container, density), 0f)
    }

    @Test
    fun marqueeScrollScalesWithDensityAndStaysBounded() {
        // At density 2 the same 40dp/s velocity covers 240px in half the time.
        val totalHd = glassMarqueeTotalMillis(200, 120, 2f)
        assertEquals(250.0 + 3 * 3000.0 + 2 * 1200.0, totalHd, 0.001)
        var elapsed = 0.0
        while (elapsed <= totalHd + 5_000.0) {
            val offset = glassMarqueeOffsetPx(elapsed, 200, 120, 2f)
            assertTrue("offset out of range at $elapsed: $offset", offset >= 0f && offset <= 240f)
            elapsed += 50.0
        }
        // Zero iterations is disabled, not a divide-by-zero or a stuck scroll.
        assertEquals(0f, glassMarqueeOffsetPx(10_000.0, 200, 120, 2f, iterations = 0), 0f)
        assertEquals(0.0, glassMarqueeTotalMillis(200, 120, 2f, iterations = 0), 0.0)
    }

    @Test
    fun marqueeDrawKeepsALabelCopyOnScreenThroughTheTailAndPause() {
        val content = 200
        val container = 120
        val spacing = glassMarqueeSpacingPx(container)
        assertEquals(40, spacing)
        // LTR: at rest the primary copy starts at the left edge; the wrapped copy waits off-screen.
        val ltrRest = glassMarqueeCopyX(0f, content, container, spacing, rtl = false)
        assertEquals(0f, ltrRest.primaryX, 0f)
        assertEquals(240f, ltrRest.wrappedX, 0f)
        // Tail of a pass: the primary has left the slot while the wrapped copy has not yet
        // reached the left edge, so both are partly clipped and the label never disappears.
        val ltrTail = glassMarqueeCopyX(205f, content, container, spacing, rtl = false)
        assertEquals(-205f, ltrTail.primaryX, 0f)
        assertEquals(35f, ltrTail.wrappedX, 0f)
        // The pause holds the wrapped copy exactly at rest (x = 0), so the next pass starts on the
        // same frame with no visible jump.
        val pauseOffset = glassMarqueeOffsetPx(250.0 + 6000.0, content, container, 1f)
        val ltrPause = glassMarqueeCopyX(pauseOffset, content, container, spacing, rtl = false)
        assertEquals(240f, pauseOffset, 0.01f)
        assertEquals(0f, ltrPause.wrappedX, 0.01f)
        // RTL mirrors the same motion: at rest the copy is right-aligned to the slot's right
        // edge, and after a pass the wrapped copy sits at that same right-aligned rest position.
        val rtlRest = glassMarqueeCopyX(0f, content, container, spacing, rtl = true)
        assertEquals(-80f, rtlRest.primaryX, 0f)
        val rtlTail = glassMarqueeCopyX(205f, content, container, spacing, rtl = true)
        assertEquals(-115f, rtlTail.wrappedX, 0f)
        val rtlPause = glassMarqueeCopyX(pauseOffset, content, container, spacing, rtl = true)
        assertEquals(-80f, rtlPause.wrappedX, 0.01f)
        // At every point of a pass in either direction at least one copy overlaps the slot.
        for (rtl in listOf(false, true)) {
            var offset = 0f
            while (offset <= 240f) {
                val copies = glassMarqueeCopyX(offset, content, container, spacing, rtl)
                val primaryVisible = copies.primaryX < container && copies.primaryX + content > 0f
                val wrappedVisible = copies.wrappedX < container && copies.wrappedX + content > 0f
                assertTrue(
                    "no copy visible at offset $offset rtl=$rtl",
                    primaryVisible || wrappedVisible,
                )
                offset += 1f
            }
        }
    }
}
