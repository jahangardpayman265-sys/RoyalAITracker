package com.royalaitracker

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Main screen: permissions, capture/overlay controls, live tracker status,
 * and manual confirmed-play controls.
 *
 * The manual controls are the usable fallback while automatic card
 * recognition is not included: record the opponent plays you see, and the
 * elixir estimate + card cycle update in the overlay immediately.
 */
class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var cardNameInput: EditText
    private lateinit var doubleElixirToggle: CheckBox

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            setBackgroundColor(Color.rgb(18, 15, 27))
        }

        fun label(text: String, size: Float = 16f, color: Int = Color.WHITE) =
            TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
                setPadding(0, 12, 0, 12)
            }

        fun button(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener { action() }
        }

        layout.addView(label("ROYAL AI TRACKER", 26f))
        layout.addView(label("Opponent elixir • card cycle • floating overlay"))
        layout.addView(
            label(
                "Version 0.4.0\n\n" +
                    "Screen capture and the floating tracker work on-device; " +
                    "frames are never saved or uploaded. Automatic card " +
                    "recognition is not included yet — use the manual " +
                    "controls below to record confirmed opponent plays.",
                14f,
                Color.LTGRAY
            )
        )

        statusView = label("", 15f, Color.rgb(210, 170, 255))
        layout.addView(statusView)

        layout.addView(button("1. Enable / show floating overlay") { onOverlayClicked() })
        layout.addView(button("2. Start screen capture") { requestScreenCapture() })
        layout.addView(button("Stop tracker") { stopTracker() })

        layout.addView(label("Manual opponent-play recording", 18f))
        layout.addView(
            label(
                "Type the card you saw (optional), then tap its elixir cost.",
                13f,
                Color.LTGRAY
            )
        )
        cardNameInput = EditText(this).apply {
            hint = "Opponent card name (optional)"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        layout.addView(cardNameInput)

        for (costs in listOf(1..5, 6..10)) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8 }
            }
            for (cost in costs) {
                row.addView(Button(this).apply {
                    text = cost.toString()
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                    setOnClickListener { recordManualPlay(cost) }
                })
            }
            layout.addView(row)
        }

        val correctionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
        }
        correctionRow.addView(Button(this).apply {
            text = "Elixir −1"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                TrackerState.engine.adjustElixir(-1.0)
                refreshStatus()
            }
        })
        correctionRow.addView(Button(this).apply {
            text = "Elixir +1"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                TrackerState.engine.adjustElixir(1.0)
                refreshStatus()
            }
        })
        layout.addView(correctionRow)

        doubleElixirToggle = CheckBox(this).apply {
            text = "Double elixir (final phase)"
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, checked ->
                TrackerState.engine.setDoubleElixir(checked)
                TrackerState.elixirTracker.setRegenerationRate(
                    if (checked) {
                        TrackerEngine.DOUBLE_ELIXIR_SECONDS
                    } else {
                        TrackerEngine.NORMAL_ELIXIR_SECONDS
                    }
                )
                refreshStatus()
            }
        }
        layout.addView(doubleElixirToggle)

        layout.addView(button("Reset match (elixir back to 5)") {
            TrackerState.resetMatch()
            doubleElixirToggle.isChecked = false
            refreshStatus()
            toast("Match tracker reset")
        })

        setContentView(ScrollView(this).apply { addView(layout) })
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun refreshStatus() {
        if (!::statusView.isInitialized) return
        val snapshot = TrackerState.engine.snapshot()
        val overlayText = when {
            TrackerState.overlayActive.get() -> "on"
            Settings.canDrawOverlays(this) -> "permitted, not shown"
            else -> "permission needed"
        }
        val cycleText = if (snapshot.cycle.isEmpty()) {
            "—"
        } else {
            snapshot.cycle.joinToString(" → ")
        }
        statusView.text = String.format(
            Locale.US,
            "Opponent elixir estimate: %.1f / 10%s\n" +
                "Last play: %s\n" +
                "Recent cycle: %s\n" +
                "Overlay: %s\n" +
                "%s (%d frames)",
            snapshot.opponentElixir,
            if (snapshot.doubleElixir) " (double elixir)" else "",
            snapshot.lastPlay,
            cycleText,
            overlayText,
            TrackerState.captureStatus,
            TrackerState.framesCaptured.get()
        )
    }

    private fun recordManualPlay(cost: Int) {
        val name = cardNameInput.text?.toString().orEmpty()
        TrackerState.recordOpponentPlay(name, cost)
        cardNameInput.text?.clear()
        refreshStatus()
        toast("Recorded opponent play: -$cost elixir")
    }

    private fun onOverlayClicked() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Allow “Display over other apps”, then come back")
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } else {
            startService(Intent(this, OverlayService::class.java))
            toast("Overlay shown — drag it to position")
        }
        refreshStatus()
    }

    private fun requestScreenCapture() {
        val manager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE)
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CAPTURE) return
        if (resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_RESULT_DATA, data)
            }
            startForegroundService(serviceIntent)
            if (Settings.canDrawOverlays(this)) {
                startService(Intent(this, OverlayService::class.java))
            }
            toast("Screen capture starting")
        } else {
            toast("Screen capture was not granted")
        }
        refreshStatus()
    }

    private fun stopTracker() {
        startService(
            Intent(this, CaptureService::class.java).apply {
                action = CaptureService.ACTION_STOP
            }
        )
        stopService(Intent(this, CaptureService::class.java))
        stopService(Intent(this, OverlayService::class.java))
        refreshStatus()
        toast("Tracker stopped")
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQUEST_CAPTURE = 4101
        private const val REQUEST_NOTIFICATIONS = 4102
        private const val REFRESH_MS = 500L
    }
}
