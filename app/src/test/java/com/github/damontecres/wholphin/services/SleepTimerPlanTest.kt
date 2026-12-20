package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the sleep timer's arithmetic: the fade ramp and the countdown rounding.
 *
 * Both are the kind of off-by-one that is invisible in code review and obvious in a living room —
 * audio cut mid-sentence instead of ramped down, or a timer that reads zero while still running.
 */
class SleepTimerPlanTest {
    @Test
    fun volumeIsFullUntilTheFadeAndThenLinear() {
        assertEquals(1f, SleepTimerPlan.fadeVolume(SleepTimerPlan.FADE_SECONDS), 0f)
        assertEquals(1f, SleepTimerPlan.fadeVolume(600), 0f)
        assertEquals(0.5f, SleepTimerPlan.fadeVolume(SleepTimerPlan.FADE_SECONDS / 2), 0f)
        assertEquals(0f, SleepTimerPlan.fadeVolume(0), 0f)
        // A negative countdown (a coroutine that woke late) must not invert the volume.
        assertEquals(0f, SleepTimerPlan.fadeVolume(-3), 0f)
    }

    @Test
    fun countdownRoundsUpSoItNeverReadsZeroWhileStillRunning() {
        assertEquals(1, SleepTimerPlan.remainingMinutes(30))
        assertEquals(2, SleepTimerPlan.remainingMinutes(61))
        assertEquals(30, SleepTimerPlan.remainingMinutes(30 * 60))
        assertEquals(0, SleepTimerPlan.remainingMinutes(0))
    }
}
