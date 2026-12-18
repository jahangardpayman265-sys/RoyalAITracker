package com.royalaitracker

/**
 * Offline opponent-elixir estimator.
 *
 * Feed confirmed opponent card deployments from a vision recognizer.
 * This class never reads an opponent elixir bar, game memory, or network traffic.
 */
class OpponentElixirTracker(
    private val maxElixir: Double = 10.0,
    private var secondsPerElixir: Double = 2.8
) {
    var estimate: Double = maxElixir
        private set
    private var lastUpdateMs: Long? = null

    fun setRegenerationRate(secondsPerPoint: Double) {
        require(secondsPerPoint > 0.0)
        secondsPerElixir = secondsPerPoint
    }

    /** Advance the estimate using monotonic elapsed time. */
    fun advance(nowMs: Long): Double {
        val previous = lastUpdateMs
        if (previous != null && nowMs >= previous) {
            val elapsedSeconds = (nowMs - previous) / 1000.0
            estimate = (estimate + elapsedSeconds / secondsPerElixir).coerceAtMost(maxElixir)
        }
        lastUpdateMs = nowMs
        return estimate
    }

    /** Call only after a card deployment has been confidently recognized. */
    fun recordOpponentPlay(elixirCost: Int, nowMs: Long): Double {
        require(elixirCost in 0..10)
        advance(nowMs)
        estimate = (estimate - elixirCost).coerceAtLeast(0.0)
        return estimate
    }

    /** Allows the player to correct drift after a missed/ambiguous detection. */
    fun correct(value: Double, nowMs: Long): Double {
        advance(nowMs)
        estimate = value.coerceIn(0.0, maxElixir)
        return estimate
    }

    fun reset(initialElixir: Double = maxElixir, nowMs: Long? = null) {
        estimate = initialElixir.coerceIn(0.0, maxElixir)
        lastUpdateMs = nowMs
    }
}
