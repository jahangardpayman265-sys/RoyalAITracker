package com.royalaitracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpponentCardCycleTest {

    @Test
    fun recentPlaysAreNewestFirst() {
        val cycle = OpponentCardCycle()
        cycle.recordPlay("Knight", 3)
        cycle.recordPlay("Archers", 3)
        cycle.recordPlay("Giant", 5)
        assertEquals(
            listOf("Giant", "Archers", "Knight"),
            cycle.recentPlays().map { it.cardId }
        )
    }

    @Test
    fun expectedReturnIsLastFourPlayed() {
        val cycle = OpponentCardCycle()
        listOf("A", "B", "C", "D", "E").forEach { cycle.recordPlay(it, 3) }
        assertEquals(listOf("B", "C", "D", "E"), cycle.expectedReturnAfterNextFour())
    }

    @Test
    fun clearEmptiesHistory() {
        val cycle = OpponentCardCycle()
        cycle.recordPlay("Knight", 3)
        cycle.clear()
        assertTrue(cycle.recentPlays().isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankCardIsRejected() {
        OpponentCardCycle().recordPlay(" ", 3)
    }
}
