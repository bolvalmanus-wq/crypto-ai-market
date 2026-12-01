package com.candlepilot.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Captures the user-approved screen session. The floating UI is provided by
 * MainActivity's system Picture-in-Picture window, so SYSTEM_ALERT_WINDOW is
 * not required on Android 15 / HONOR devices.
 */
class OverlayService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val note = Notification.Builder(this, CHANNEL)
            .setContentTitle("CandlePilot AI চলছে")
            .setContentText("যাচাইকৃত মার্কেট ডেটার অপেক্ষায়")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTICE_ID,
                note,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTICE_ID, note)
        }

        startCapture(intent)
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent?) {
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: return
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA) ?: return
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(code, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, Handler(Looper.getMainLooper()))

        val dm = resources.displayMetrics
        reader = ImageReader.newInstance(
            dm.widthPixels,
            dm.heightPixels,
            PixelFormat.RGBA_8888,
            2
        )
        reader?.setOnImageAvailableListener(
            { source -> source.acquireLatestImage()?.close() },
            Handler(Looper.getMainLooper())
        )
        projection?.createVirtualDisplay(
            "CandlePilotScreen",
            dm.widthPixels,
            dm.heightPixels,
            dm.densityDpi,
            android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface,
            null,
            null
        )
        // Chart-to-OHLC recognition and a trusted Pocket Option/OTC feed
        // are not implemented. The PiP indicator must therefore remain WAIT.
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL,
                "CandlePilot status",
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        reader?.close()
        projection?.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_CODE = "capture_result_code"
        const val EXTRA_DATA = "capture_result_data"
        private const val CHANNEL = "candlepilot_status"
        private const val NOTICE_ID = 7412
    }
}
