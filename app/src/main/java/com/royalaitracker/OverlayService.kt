package com.royalaitracker

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs

/**
 * Floating tracker overlay. Reads live state from [TrackerState] and
 * refreshes twice a second. Draggable; never focusable, so it does not
 * steal input from the game.
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlay: LinearLayout? = null
    private var valueView: TextView? = null
    private var detailView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted; stopping")
            TrackerState.overlayActive.set(false)
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(Color.argb(215, 28, 19, 42))
        }
        val title = TextView(this).apply {
            text = "ROYAL AI  •  ESTIMATE"
            textSize = 11f
            setTextColor(Color.LTGRAY)
        }
        val value = TextView(this).apply {
            text = "Opponent: -- / 10"
            textSize = 18f
            setTextColor(Color.WHITE)
        }
        val detail = TextView(this).apply {
            text = "Waiting for recorded plays"
            textSize = 11f
            setTextColor(Color.rgb(210, 170, 255))
        }
        panel.addView(title)
        panel.addView(value)
        panel.addView(detail)
        valueView = value
        detailView = detail

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 160
        }
        layoutParams = params
        installDrag(panel, params)

        try {
            windowManager?.addView(panel, params)
            overlay = panel
            TrackerState.overlayActive.set(true)
            refresh()
            handler.postDelayed(refreshRunnable, REFRESH_MS)
        } catch (e: Exception) {
            // Permission can be revoked between the check and addView.
            Log.e(TAG, "Could not add overlay view", e)
            TrackerState.overlayActive.set(false)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        refresh()
        return START_NOT_STICKY
    }

    private fun refresh() {
        val snapshot = TrackerState.engine.snapshot()
        valueView?.text = String.format(
            Locale.US,
            "Opponent: %.1f / 10%s",
            snapshot.opponentElixir,
            if (snapshot.doubleElixir) "  (2x)" else ""
        )
        val cycleText = if (snapshot.cycle.isEmpty()) {
            "Cycle: —"
        } else {
            "Cycle: ${snapshot.cycle.joinToString(" → ")}"
        }
        val captureText = if (TrackerState.captureActive.get()) {
            "Capture: on (${TrackerState.framesCaptured.get()} frames)"
        } else {
            "Capture: off"
        }
        detailView?.text =
            "Last: ${snapshot.lastPlay}\n$cycleText\n$captureText"
    }

    private fun installDrag(panel: LinearLayout, params: WindowManager.LayoutParams) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        panel.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > 4 || abs(dy) > 4) {
                        params.x = (startX + dx).toInt().coerceAtLeast(0)
                        params.y = (startY + dy).toInt().coerceAtLeast(0)
                        try {
                            windowManager?.updateViewLayout(panel, params)
                        } catch (e: Exception) {
                            Log.w(TAG, "Overlay drag update failed", e)
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(refreshRunnable)
        overlay?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (e: Exception) {
                Log.w(TAG, "Overlay already removed", e)
            }
        }
        overlay = null
        valueView = null
        detailView = null
        layoutParams = null
        TrackerState.overlayActive.set(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.royalaitracker.action.STOP_OVERLAY"
        private const val REFRESH_MS = 500L
        private const val TAG = "OverlayService"
    }
}
