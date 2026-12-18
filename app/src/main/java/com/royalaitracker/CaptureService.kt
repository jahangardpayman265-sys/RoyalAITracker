package com.royalaitracker

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log

/**
 * Foreground MediaProjection capture service.
 *
 * Frames are counted and immediately released; they are never saved or
 * uploaded. A future recognizer can consume frames at the marked point in
 * [onFrameAvailable] — until then this proves the capture pipeline runs.
 */
class CaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var frameThread: HandlerThread? = null
    private var frameHandler: Handler? = null
    private var projectionCallback: MediaProjection.Callback? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture("Screen capture stopped")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        // Must be called promptly after startForegroundService(), and on
        // Android 10+ with the mediaProjection type (required on Android 14+).
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            TrackerState.onCaptureStopped("Could not start capture service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data = extractResultData(intent)

        if (resultCode != Activity.RESULT_OK || data == null) {
            Log.w(TAG, "Capture started without a valid consent result")
            TrackerState.onCaptureStopped("Screen capture consent was not granted")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        // Restarting with a fresh consent token: release the old session first
        // so displays/readers/projections never leak or stack up.
        stopCapture(releaseProjection = true)

        val manager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val newProjection = try {
            manager.getMediaProjection(resultCode, data)
        } catch (e: Exception) {
            Log.e(TAG, "getMediaProjection failed", e)
            null
        }
        if (newProjection == null) {
            TrackerState.onCaptureStopped("Android refused the capture session")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        projection = newProjection

        // Android 14+ requires a registered callback before createVirtualDisplay().
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                Log.i(TAG, "MediaProjection stopped by system/user")
                stopCapture("Screen capture stopped")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        projectionCallback = callback
        newProjection.registerCallback(callback, null)

        return if (startCapture(newProjection)) {
            TrackerState.onCaptureStarted()
            START_NOT_STICKY
        } else {
            stopCapture("Could not create the capture display")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun extractResultData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        }
    }

    private fun startCapture(activeProjection: MediaProjection): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val density = metrics.densityDpi

        val thread = HandlerThread("royal-capture-frames").apply { start() }
        val handler = Handler(thread.looper)
        frameThread = thread
        frameHandler = handler

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, MAX_IMAGES)
        reader.setOnImageAvailableListener({ availableReader ->
            onFrameAvailable(availableReader)
        }, handler)
        imageReader = reader

        virtualDisplay = try {
            activeProjection.createVirtualDisplay(
                "RoyalAITracker",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "createVirtualDisplay failed", e)
            null
        }
        return virtualDisplay != null
    }

    private fun onFrameAvailable(reader: ImageReader) {
        // Always acquire and close the latest frame; otherwise the
        // ImageReader queue fills and capture stalls.
        val image = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            Log.w(TAG, "acquireLatestImage failed", e)
            null
        } ?: return
        try {
            TrackerState.onCaptureFrame()
            // Future recognizer integration point: analyze `image` here.
            // Frames are intentionally not saved or uploaded.
        } finally {
            image.close()
        }
    }

    private fun stopCapture(
        reason: String? = null,
        releaseProjection: Boolean = true
    ) {
        virtualDisplay?.release()
        virtualDisplay = null

        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null

        frameThread?.quitSafely()
        frameThread = null
        frameHandler = null

        if (releaseProjection) {
            projectionCallback?.let { callback ->
                try {
                    projection?.unregisterCallback(callback)
                } catch (e: Exception) {
                    Log.w(TAG, "unregisterCallback failed", e)
                }
            }
            projectionCallback = null
            try {
                projection?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "MediaProjection.stop failed", e)
            }
            projection = null
        }

        if (reason != null) {
            TrackerState.onCaptureStopped(reason)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Royal AI screen capture",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows while Royal AI Tracker is capturing the screen"
        }
        getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Royal AI Tracker")
            .setContentText("Screen capture session active — frames stay on this device")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Stop",
                    stopIntent
                ).build()
            )
            .build()
    }

    override fun onDestroy() {
        stopCapture("Screen capture stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val ACTION_STOP = "com.royalaitracker.action.STOP_CAPTURE"
        private const val CHANNEL_ID = "royal_capture"
        private const val NOTIFICATION_ID = 9
        private const val MAX_IMAGES = 2
        private const val TAG = "CaptureService"
    }
}
