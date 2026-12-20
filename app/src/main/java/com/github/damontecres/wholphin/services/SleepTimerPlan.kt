package com.github.damontecres.wholphin.services

/**
 * "Stop after this one."
 *
 * A viewer who starts an episode late needs the television to stop on its own, or they wake up to
 * the next one. The timer is intentionally dumb — it counts wall-clock time from the moment it is
 * set in fixed lengths — because a TV that keeps playing while a viewer falls asleep is the thing
 * the feature exists to prevent.
 *
 * Kept pure and separate from the player so the arithmetic is testable without media3 or Android;
 * the interesting part is the fade ramp in [fadeVolume].
 */
object SleepTimerPlan {
    /**
     * Offered lengths, in minutes. A television sleep timer is for the end of an evening, so the
     * list starts at a quarter of an hour and ends at a film: "in 5 minutes" belongs to a phone
     * alarm, and every extra row makes the sheet taller than the picture it hangs over.
     */
    val OPTIONS = listOf(15, 30, 45, 60, 90)

    /** The last [FADE_SECONDS] of the timer ramp the volume down instead of cutting the sound. */
    const val FADE_SECONDS = 20

    /**
     * Player volume for [remainingSeconds] left on the timer: full until the fade begins, then a
     * linear ramp to silence at zero.
     */
    fun fadeVolume(remainingSeconds: Int): Float =
        if (remainingSeconds >= FADE_SECONDS) {
            1f
        } else {
            (remainingSeconds.coerceAtLeast(0).toFloat() / FADE_SECONDS).coerceIn(0f, 1f)
        }

    /** Whole minutes a viewer should see: a timer with 61 seconds left says "2m", not "1m". */
    fun remainingMinutes(remainingSeconds: Int): Int = (remainingSeconds.coerceAtLeast(0) + 59) / 60
}
