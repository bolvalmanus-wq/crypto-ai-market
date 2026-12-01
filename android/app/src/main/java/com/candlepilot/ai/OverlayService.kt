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
    private var lastProbeMillis = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val note = Notification.Builder(this, CHANNEL)
            .setContentTitle("CandlePilot AI চলছে")
            .setContentText("চার্ট পর্যবেক্ষণ হচ্ছে; সিগন্যাল এখনো যাচাই হয়নি")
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
            { source ->
                val now = System.currentTimeMillis()
                val frame = source.acquireLatestImage()
                if (frame != null) {
                    try {
                        // Probe at most once per second; never retain full-resolution frames.
                        if (now - lastProbeMillis >= PROBE_INTERVAL_MS) {
                            lastProbeMillis = now
                            val result = ChartFrameProbe.inspect(frame, now)
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putLong(KEY_CAPTURE_TIME, result.capturedAtMillis)
                                .putInt(KEY_RED_COLUMNS, result.redColumns)
                                .putInt(KEY_GREEN_COLUMNS, result.greenColumns)
                                .putBoolean(KEY_CHART_LIKE, result.hasChartLikeContent)
                                .putString(
                                    KEY_SCAN_STATUS,
                                    if (result.hasChartLikeContent) "CHART_CANDLES_SEEN" else "CHART_NOT_RECOGNIZED"
                                )
                                .apply()
                        }
                    } catch (_: Exception) {
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(KEY_SCAN_STATUS, "FRAME_READ_ERROR")
                            .apply()
                    } finally {
                        frame.close()
                    }
                }
            },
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
        // Pixel probe is diagnostic only. It does not derive trusted OHLC,
        // candle timestamps, instrument identity, or a trading direction.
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
        reader?.setOnImageAvailableListener(null, null)
        reader?.close()
        projection?.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_CODE = "capture_result_code"
        const val EXTRA_DATA = "capture_result_data"
        const val PREFS = "candlepilot_capture"
        const val KEY_CAPTURE_TIME = "capture_time"
        const val KEY_RED_COLUMNS = "red_columns"
        const val KEY_GREEN_COLUMNS = "green_columns"
        const val KEY_CHART_LIKE = "chart_like"
        const val KEY_SCAN_STATUS = "scan_status"
        private const val PROBE_INTERVAL_MS = 1_000L
        private const val CHANNEL = "candlepilot_status"
        private const val NOTICE_ID = 7412
    }
}
