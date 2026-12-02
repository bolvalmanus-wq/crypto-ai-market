package com.candlepilot.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/** Captures the user-approved screen session; PiP is the floating UI. */
class OverlayService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var lastProbeMillis = 0L
    private var lastEvaluatedBucket = Long.MIN_VALUE
    private var lastHandledManualRequest = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        // Projection tokens are session-bound; do not create duplicate virtual displays.
        if (projection != null) return START_NOT_STICKY
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).apply {
                setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val note = Notification.Builder(this, CHANNEL)
            .setContentTitle("CandlePilot AI সক্রিয়")
            .setContentText("স্ক্রিন ক্যাপচার চালু • বন্ধ হলে অ্যাপে ফিরে আবার অনুমতি দিন")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openApp)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTICE_ID, note,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTICE_ID, note)
        startCapture(intent)
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent?) {
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: return
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA) ?: return
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = try {
            mgr.getMediaProjection(code, data)
        } catch (_: SecurityException) {
            null
        }
        if (projection == null) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_CAPTURE_ACTIVE, false)
                .putString(KEY_SCAN_STATUS, "CAPTURE_START_FAILED")
                .putString(KEY_SIGNAL_REASON, "স্ক্রিন-ক্যাপচার চালু হয়নি; আবার অনুমতি দিন।")
                .apply()
            stopSelf()
            return
        }
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_CAPTURE_ACTIVE, false)
                    .putString(KEY_SCAN_STATUS, "CAPTURE_STOPPED")
                    .putString(KEY_SIGNAL_REASON, "Android স্ক্রিন-ক্যাপচার সেশন বন্ধ করেছে; অ্যাপে ফিরে আবার অনুমতি দিন।")
                    .apply()
                stopSelf()
            }
        }, Handler(Looper.getMainLooper()))

        val dm = resources.displayMetrics
        reader = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
        reader?.setOnImageAvailableListener({ source ->
            val now = System.currentTimeMillis()
            val frame = source.acquireLatestImage()
            if (frame != null) {
                try {
                    if (now - lastProbeMillis >= PROBE_INTERVAL_MS) {
                        lastProbeMillis = now
                        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                        val timeframe = prefs.getLong(KEY_TIMEFRAME, DEFAULT_TIMEFRAME)
                        val result = ChartFrameProbe.inspect(frame, now, timeframe)
                        // Keep the displayed signal fresh throughout the candle even though
                        // the decision itself is intentionally evaluated only once per bucket.
                        prefs.edit().putLong(KEY_CAPTURE_TIME, result.capturedAtMillis).apply()
                        val candleBucket = now / timeframe
                        val manualRequest = prefs.getLong(KEY_MANUAL_ANALYZE, 0L)
                        val manualRequested = manualRequest > lastHandledManualRequest
                        val newCandleBucket = candleBucket != lastEvaluatedBucket
                        // Do not lock a candle bucket while the chart is still unrecognized.
                        // Retry automatically on the next frame until a valid direction exists.
                        // Manual SCAN always re-runs the current frame, even within a locked bucket.
                        val shouldEvaluate = newCandleBucket || manualRequested
                        if (!shouldEvaluate) return@setOnImageAvailableListener
                        if (manualRequested) lastHandledManualRequest = manualRequest
                        val signal = if (result.hasChartLikeContent) {
                            SignalEngine.evaluate(result.candles, timeframe)
                        } else {
                            Signal(Direction.WAIT, "কমপক্ষে ৩টি দৃশ্যমান ক্যান্ডেল শনাক্ত হয়নি; চার্টের রং/অঞ্চল যাচাই করুন।")
                        }
                        // Lock only after a real direction is produced from a recognized frame.
                        // LOW DATA / invalid sequences remain eligible for automatic retry.
                        if (result.hasChartLikeContent && signal.direction != Direction.WAIT) {
                            lastEvaluatedBucket = candleBucket
                        }
                        if (newCandleBucket && (signal.direction == Direction.UP || signal.direction == Direction.DOWN)) {
                            val instrument = prefs.getString(KEY_INSTRUMENT, "Unknown") ?: "Unknown"
                            val stake = prefs.getString(KEY_STAKE_USD, "0")?.toDoubleOrNull() ?: 0.0
                            val estimatedPrice = result.candles.lastOrNull()?.close ?: 0.0
                            SignalStatsStore(this).recordSignal(
                                direction = signal.direction.name,
                                instrument = instrument,
                                timeframe = if (timeframe == 120_000L) "M2" else "M1",
                                confidenceChecks = signal.agreementCount,
                                estimatedPrice = estimatedPrice,
                                stakeUsd = stake
                            )
                        }
                        prefs.edit()
                            .putLong(KEY_CAPTURE_TIME, result.capturedAtMillis)
                            .putInt(KEY_RED_COLUMNS, result.redColumns)
                            .putInt(KEY_GREEN_COLUMNS, result.greenColumns)
                            .putInt(KEY_CANDLE_COUNT, result.candles.size)
                            .putBoolean(KEY_CHART_LIKE, result.hasChartLikeContent)
                            .putString(KEY_SCAN_STATUS, if (result.hasChartLikeContent) "CANDLES_ESTIMATED" else "CHART_NOT_RECOGNIZED")
                            .putString(KEY_SIGNAL_DIRECTION, signal.direction.name)
                            .putString(KEY_SIGNAL_REASON, signal.reason)
                            .apply()
                    }
                } catch (_: Exception) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString(KEY_SCAN_STATUS, "FRAME_READ_ERROR")
                        .putString(KEY_SIGNAL_DIRECTION, Direction.WAIT.name)
                        .putString(KEY_SIGNAL_REASON, "স্ক্রিন ফ্রেম বিশ্লেষণে সমস্যা হয়েছে।")
                        .apply()
                } finally {
                    frame.close()
                }
            }
        }, Handler(Looper.getMainLooper()))

        virtualDisplay = projection?.createVirtualDisplay(
            "CandlePilotScreen", dm.widthPixels, dm.heightPixels, dm.densityDpi,
            android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, null
        )
        val started = virtualDisplay != null
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_CAPTURE_ACTIVE, started)
            .putString(KEY_SCAN_STATUS, if (started) "CAPTURE_ACTIVE" else "CAPTURE_START_FAILED")
            .apply()
        if (!started) stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "CandlePilot status", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground capture service alive when launcher task is swiped away.
        // Android/OEM policies can still stop it; MediaProjection cannot be silently recreated.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_CAPTURE_ACTIVE, false)
            .apply()
        reader?.setOnImageAvailableListener(null, null)
        virtualDisplay?.release()
        virtualDisplay = null
        reader?.close()
        reader = null
        projection?.stop()
        projection = null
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
        const val KEY_CANDLE_COUNT = "candle_count"
        const val KEY_SIGNAL_DIRECTION = "signal_direction"
        const val KEY_SIGNAL_REASON = "signal_reason"
        const val KEY_TIMEFRAME = "timeframe_ms"
        const val KEY_INSTRUMENT = "instrument_name"
        const val KEY_STAKE_USD = "stake_usd"
        const val KEY_MANUAL_ANALYZE = "manual_analyze_request"
        const val KEY_CAPTURE_ACTIVE = "capture_active"
        const val DEFAULT_TIMEFRAME = 60_000L
        private const val PROBE_INTERVAL_MS = 1_000L
        private const val CHANNEL = "candlepilot_status"
        private const val NOTICE_ID = 7412
    }
}
