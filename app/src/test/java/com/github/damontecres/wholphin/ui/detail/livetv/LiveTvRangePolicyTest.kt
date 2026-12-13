package com.github.damontecres.wholphin.ui.detail.livetv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTvRangePolicyTest {
    @Test
    fun `a full fetch already in flight is not queued again`() {
        assertFalse(LiveTvRangePolicy.shouldFetch(0..9, 0..47, 0..47))
    }

    @Test
    fun `a range already loaded is not fetched again`() {
        assertFalse(LiveTvRangePolicy.shouldFetch(0..47, null, 0..9))
        assertFalse(LiveTvRangePolicy.shouldFetch(0..47, null, 0..47))
    }

    @Test
    fun `a range outside both loaded and in flight is fetched`() {
        assertTrue(LiveTvRangePolicy.shouldFetch(0..9, null, 0..47))
        assertTrue(LiveTvRangePolicy.shouldFetch(0..47, null, 40..59))
    }

    @Test
    fun `an empty request does nothing`() {
        assertFalse(LiveTvRangePolicy.shouldFetch(0..9, null, 0..-1))
    }
}
