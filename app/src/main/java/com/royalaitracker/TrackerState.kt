package com.royalaitracker

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-wide tracker state shared by MainActivity, CaptureService and
 * OverlayService (all run in the app's main process).
 *
 * Manual controls and a future card recognizer both write here; the overlay
 * and the main screen read from here. Capture frames themselves are never
 * stored — only a frame counter and status flags are kept.
 */
object TrackerState {
    val engine = TrackerEngine()
    val cardCycle = OpponentCardCycle()
    val elixirTracker = OpponentElixirTracker()

    val captureActive = AtomicBoolean(false)
    val overlayActive = AtomicBoolean(false)
    val framesCaptured = AtomicLong(0L)

    @Volatile
    var captureStatus: String = "Screen capture not started"
        private set

    fun setCaptureStatus(status: String) {
        captureStatus = status
    }

    /** Record one confirmed opponent play in every tracker view. */
    @Synchronized
    fun recordOpponentPlay(cardName: String, cost: Int) {
        val name = cardName.trim().ifBlank { "Opponent card" }
        engine.recordOpponentPlay(name, cost)
        cardCycle.recordPlay(name, cost)
        elixirTracker.recordOpponentPlay(cost, System.currentTimeMillis())
    }

    @Synchronized
    fun resetMatch() {
        engine.reset()
        cardCycle.clear()
        elixirTracker.reset(TrackerEngine.START_ELIXIR, System.currentTimeMillis())
    }

    fun onCaptureStarted() {
        captureActive.set(true)
        framesCaptured.set(0L)
        captureStatus = "Screen capture active"
    }

    fun onCaptureFrame() {
        framesCaptured.incrementAndGet()
    }

    fun onCaptureStopped(reason: String = "Screen capture stopped") {
        captureActive.set(false)
        captureStatus = reason
    }
}
