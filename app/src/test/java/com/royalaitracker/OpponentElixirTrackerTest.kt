package com.royalaitracker

import org.junit.Assert.assertEquals
import org.junit.Test

class OpponentElixirTrackerTest {

    @Test
    fun advanceRegeneratesAndCaps() {
        val tracker = OpponentElixirTracker()
        tracker.reset(5.0, 0L)
        assertEquals(6.0, tracker.advance(2_800L), 0.001)
        assertEquals(10.0, tracker.advance(2_800L * 50), 0.001)
    }

    @Test
    fun recordPlayDeductsAfterAdvancing() {
        val tracker = OpponentElixirTracker()
        tracker.reset(5.0, 0L)
        // After 2.8s: 6 elixir, minus a 4-cost play = 2.
        assertEquals(2.0, tracker.recordOpponentPlay(4, 2_800L), 0.001)
    }

    @Test
    fun correctionClampsToRange() {
        val tracker = OpponentElixirTracker()
        tracker.reset(5.0, 0L)
        assertEquals(10.0, tracker.correct(99.0, 0L), 0.001)
        assertEquals(0.0, tracker.correct(-3.0, 0L), 0.001)
    }
}
