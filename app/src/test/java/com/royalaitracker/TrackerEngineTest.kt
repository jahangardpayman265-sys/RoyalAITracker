package com.royalaitracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerEngineTest {

    @Test
    fun startsAtFiveElixir() {
        val engine = TrackerEngine { 0L }
        assertEquals(5.0, engine.snapshot().opponentElixir, 0.001)
    }

    @Test
    fun regeneratesOverTimeAndCapsAtTen() {
        var now = 0L
        val engine = TrackerEngine { now }
        now = 2_800L // one elixir at normal rate
        assertEquals(6.0, engine.snapshot().opponentElixir, 0.001)
        now = 2_800L * 100
        assertEquals(10.0, engine.snapshot().opponentElixir, 0.001)
    }

    @Test
    fun recordPlayDeductsCostAndTracksCycle() {
        val engine = TrackerEngine { 0L }
        engine.recordOpponentPlay("Giant", 5)
        engine.recordOpponentPlay("Musketeer", 4)
        val snapshot = engine.snapshot()
        assertEquals(0.0, snapshot.opponentElixir, 0.001) // 5 - 5 - 4, floored at 0
        assertEquals(2, snapshot.opponentCardsSeen)
        assertEquals(listOf("Musketeer", "Giant"), snapshot.cycle)
        assertEquals("Musketeer (-4)", snapshot.lastPlay)
    }

    @Test
    fun doubleElixirRegeneratesTwiceAsFast() {
        var now = 0L
        val engine = TrackerEngine { now }
        engine.setDoubleElixir(true)
        now = 1_400L
        assertEquals(6.0, engine.snapshot().opponentElixir, 0.001)
        assertTrue(engine.snapshot().doubleElixir)
    }

    @Test
    fun correctionAndResetWork() {
        val engine = TrackerEngine { 0L }
        engine.correctElixir(7.5)
        assertEquals(7.5, engine.snapshot().opponentElixir, 0.001)
        engine.adjustElixir(10.0)
        assertEquals(10.0, engine.snapshot().opponentElixir, 0.001)
        engine.recordOpponentPlay("Knight", 3)
        engine.reset()
        val snapshot = engine.snapshot()
        assertEquals(5.0, snapshot.opponentElixir, 0.001)
        assertEquals(0, snapshot.opponentCardsSeen)
        assertTrue(snapshot.cycle.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCostIsRejected() {
        TrackerEngine { 0L }.recordOpponentPlay("Too expensive", 11)
    }
}
