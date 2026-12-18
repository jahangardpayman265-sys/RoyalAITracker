package com.royalaitracker

/**
 * Lightweight card-cycle state.
 *
 * The vision system should call recordPlay only for a confirmed deployment.
 * A played card becomes available again after four subsequent opponent plays.
 * This tracks observed history; it cannot know the full deck/hand from visuals
 * until the recognizer has observed enough cards.
 */
class OpponentCardCycle {
    data class Play(val cardId: String, val cost: Int, val sequence: Long)

    private val history = mutableListOf<Play>()
    private var sequence = 0L

    fun recordPlay(cardId: String, cost: Int): Play {
        require(cardId.isNotBlank())
        require(cost in 0..10)
        val play = Play(cardId, cost, ++sequence)
        history.add(play)
        return play
    }

    /** Card most recently played that should cycle back after four further plays. */
    fun expectedReturnAfterNextFour(): List<String> =
        history.takeLast(4).map { it.cardId }

    fun recentPlays(limit: Int = 8): List<Play> =
        history.takeLast(limit.coerceAtLeast(0)).asReversed()

    fun clear() {
        history.clear()
        sequence = 0L
    }
}
