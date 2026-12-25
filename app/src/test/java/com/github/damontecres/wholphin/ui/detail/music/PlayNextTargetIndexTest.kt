package com.github.damontecres.wholphin.ui.detail.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayNextTargetIndexTest {
    @Test
    fun currentItemIsNoOp() {
        assertNull(playNextTargetIndex(index = 2, currentIndex = 2))
    }

    @Test
    fun nextItemIsNoOp() {
        assertNull(playNextTargetIndex(index = 3, currentIndex = 2))
    }

    @Test
    fun laterItemMovesToRightAfterCurrent() {
        assertEquals(3, playNextTargetIndex(index = 5, currentIndex = 2))
    }

    @Test
    fun earlierItemMovesToCurrentPosition() {
        assertEquals(2, playNextTargetIndex(index = 0, currentIndex = 2))
    }
}
