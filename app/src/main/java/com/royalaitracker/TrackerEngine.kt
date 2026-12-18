package com.royalaitracker

/**
 * Deterministic opponent-elixir estimator.
 *
 * Feed it confirmed opponent plays (from a future recognizer, or from the
 * manual controls in MainActivity). Estimates are bounded to the game cap
 * and advance with elapsed real time. The clock is injectable for tests.
 */
class TrackerEngine(
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    data class Snapshot(
        val opponentElixir: Double,
        val opponentCardsSeen: Int,
        val cycle: List<String>,
        val lastPlay: String,
        val doubleElixir: Boolean
    )

    private var elixir = START_ELIXIR
    private var lastUpdateMs = clockMs()
    private var opponentCardsSeen = 0
    private val played = mutableListOf<String>()
    private var lastPlay = "No plays recorded yet"
    private var doubleElixir = false

    // Game clock mode is selected by the user; actual match phase detection
    // is not implemented (that needs the future recognizer).
    private val regenSeconds: Double
        get() = if (doubleElixir) DOUBLE_ELIXIR_SECONDS else NORMAL_ELIXIR_SECONDS

    @Synchronized
    fun setDoubleElixir(enabled: Boolean) {
        updateRegen()
        doubleElixir = enabled
    }

    @Synchronized
    fun isDoubleElixir(): Boolean = doubleElixir

    @Synchronized
    private fun updateRegen() {
        val now = clockMs()
        val elapsed = ((now - lastUpdateMs).coerceAtLeast(0L)) / 1000.0
        elixir = (elixir + elapsed / regenSeconds).coerceIn(0.0, MAX_ELIXIR)
        lastUpdateMs = now
    }

    /** Record one confirmed opponent deployment. */
    @Synchronized
    fun recordOpponentPlay(cardName: String, cost: Int) {
        require(cost in 0..10) { "Elixir cost must be between 0 and 10" }
        updateRegen()
        elixir = (elixir - cost).coerceAtLeast(0.0)
        val name = cardName.trim().ifBlank { "Opponent card" }
        played.add(name)
        opponentCardsSeen++
        lastPlay = "$name (-$cost)"
    }

    /** Manual correction when the estimate has drifted (missed/extra play). */
    @Synchronized
    fun correctElixir(value: Double) {
        updateRegen()
        elixir = value.coerceIn(0.0, MAX_ELIXIR)
    }

    @Synchronized
    fun adjustElixir(delta: Double) {
        updateRegen()
        elixir = (elixir + delta).coerceIn(0.0, MAX_ELIXIR)
    }

    @Synchronized
    fun snapshot(): Snapshot {
        updateRegen()
        // The four cards shown are the most recent recorded plays as a simple
        // provisional cycle history. Full hand/rotation reconstruction needs
        // reliable detections of every opponent deployment and deck state.
        return Snapshot(
            opponentElixir = elixir,
            opponentCardsSeen = opponentCardsSeen,
            cycle = played.takeLast(4).reversed(),
            lastPlay = lastPlay,
            doubleElixir = doubleElixir
        )
    }

    @Synchronized
    fun reset() {
        elixir = START_ELIXIR
        lastUpdateMs = clockMs()
        opponentCardsSeen = 0
        played.clear()
        lastPlay = "No plays recorded yet"
        doubleElixir = false
    }

    companion object {
        const val MAX_ELIXIR = 10.0
        const val START_ELIXIR = 5.0
        const val NORMAL_ELIXIR_SECONDS = 2.8
        const val DOUBLE_ELIXIR_SECONDS = 1.4
    }
}
