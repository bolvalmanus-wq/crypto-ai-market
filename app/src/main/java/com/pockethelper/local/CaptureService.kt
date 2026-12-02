package com.pockethelper.local

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.provider.Settings

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var worker: HandlerThread? = null
    private var lastAnalysis = 0L
    @Volatile private var analysisRequested = false
    private val candleTimerHandler = Handler(Looper.getMainLooper())
    private val captureWatchdog = Runnable {
        if (analysisRequested) {
            analysisRequested = false
            getSharedPreferences("capture", MODE_PRIVATE).edit()
                .putString("analysis_state", "ERROR")
                .putString("last_error", "স্ক্রিন ক্যাপচার থেকে ৮ সেকেন্ডের মধ্যে নতুন ফ্রেম পাওয়া যায়নি। Pocket Option চার্ট সামনে রাখুন এবং Screen capture চালু আছে কি না দেখুন।")
                .apply()
            sendBroadcast(Intent(ACTION_ANALYSIS).setPackage(packageName))
        }
    }
    private val candleTimer = object : Runnable {
        override fun run() {
            analysisRequested = true
            candleTimerHandler.removeCallbacks(captureWatchdog)
            candleTimerHandler.postDelayed(captureWatchdog, 8_000L)
            val store = getSharedPreferences("capture", MODE_PRIVATE)
            val targetStart = ((System.currentTimeMillis() / 60_000L) + 1L) * 60_000L
            store.edit().putLong("scheduled_target_ms", targetStart)
                .putString("analysis_state", "ANALYZING").putString("last_error", "").apply()
            sendBroadcast(Intent(ACTION_ANALYSIS).setPackage(packageName))
            candleTimerHandler.postDelayed(this, 60_000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = "capture_status"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
            NotificationChannel(channel, "Screen capture", NotificationManager.IMPORTANCE_LOW))
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel)
            else Notification.Builder(this)
        val notification = builder.setContentTitle("Pocket Option Helper")
            .setContentText("স্ক্রিন বিশ্লেষণ চালু আছে")
            .setSmallIcon(android.R.drawable.ic_menu_camera).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(9, notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(9, notification)

        if (projection != null) {
            if (intent?.action == ACTION_ANALYZE_NOW) {
                lastAnalysis = 0L
                analysisRequested = true
                candleTimerHandler.removeCallbacks(captureWatchdog)
                candleTimerHandler.postDelayed(captureWatchdog, 8_000L)
                getSharedPreferences("capture", MODE_PRIVATE).edit()
                    .putLong("scheduled_target_ms", 0L)
                    .putString("analysis_state", "ANALYZING").putString("last_error", "").apply()
                sendBroadcast(Intent(ACTION_ANALYSIS).setPackage(packageName))
            }
            return START_NOT_STICKY
        }
        val code = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("data", Intent::class.java)
            else @Suppress("DEPRECATION") intent?.getParcelableExtra("data")
        if (data == null || code != Activity.RESULT_OK) { stopSelf(); return START_NOT_STICKY }

        try {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = mgr.getMediaProjection(code, data)
            val dm = resources.displayMetrics
            worker = HandlerThread("PocketChartAnalyzer").also { it.start() }
            val handler = Handler(worker!!.looper)
            reader = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 3)
            projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }
            projection!!.registerCallback(projectionCallback!!, handler)
            getSharedPreferences("capture", MODE_PRIVATE).edit().putBoolean("capture_active", true).apply()
            display = projection!!.createVirtualDisplay("PocketHelperCapture",
                dm.widthPixels, dm.heightPixels, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler)
            // Launch the overlay from the already-running foreground capture service.
            // This avoids requiring a second manual start step after screen capture.
            if (Settings.canDrawOverlays(this)) {
                try { startService(Intent(this, FloatingService::class.java)) }
                catch (overlayError: Exception) {
                    getSharedPreferences("capture", MODE_PRIVATE).edit()
                        .putString("last_error", "ফ্লোটিং বাটন চালু হয়নি: ${overlayError.message ?: overlayError.javaClass.simpleName}").apply()
                }
            } else {
                getSharedPreferences("capture", MODE_PRIVATE).edit()
                    .putString("last_error", "ফ্লোটিং বাটনের অনুমতি এই অ্যাপের জন্য চালু নেই। অ্যাপের Floating button চাপুন।").apply()
            }
            // Start the request at second 20, giving the AI about 40 seconds to finish
            // before the next device-clock minute boundary. A typical 15-20 second response
            // therefore arrives about 20-25 seconds before that boundary.
            // This assumes the broker candle clock is aligned with the device clock.
            val nowForSchedule = System.currentTimeMillis()
            var firstDelay = 20_000L - (nowForSchedule % 60_000L)
            if (firstDelay < 1_000L) firstDelay += 60_000L
            candleTimerHandler.postDelayed(candleTimer, firstDelay)

            reader!!.setOnImageAvailableListener({ source ->
                val now = System.currentTimeMillis()
                if (!analysisRequested || now - lastAnalysis < 2500) {
                    source.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                analysisRequested = false
                candleTimerHandler.removeCallbacks(captureWatchdog)
                try {
                    val plane = image.planes[0]
                    val paddedWidth = plane.rowStride / plane.pixelStride
                    val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                    padded.copyPixelsFromBuffer(plane.buffer)
                    val frame = Bitmap.createBitmap(padded, 0, 0, dm.widthPixels, dm.heightPixels)
                    padded.recycle()
                    val marketMode = if (getSharedPreferences("capture", MODE_PRIVATE).getInt("market_mode", 0) == 1) "OTC" else "NORMAL"
                    image.close()
                    val analyzed = try { AiChartAnalyzer.analyze(frame, marketMode) }
                        catch (aiError: Exception) {
                            ChartResult("WAIT", 0, 0, 50.0, 0.0, 0.0, "অজানা",
                                "AI বিশ্লেষণ ব্যর্থ: " + (aiError.message ?: "নেটওয়ার্ক সমস্যা"))
                        }
                    frame.recycle()
                    lastAnalysis = now
                    val store = getSharedPreferences("capture", MODE_PRIVATE)
                    val targetStart = store.getLong("scheduled_target_ms", 0L)
                    val result = if (targetStart > 0L && System.currentTimeMillis() >= targetStart) {
                        ChartResult("WAIT", 0, 0, 50.0, 0.0, 0.0, "অজানা",
                            "AI উত্তর নতুন ১ মিনিটের ক্যান্ডেল শুরু হওয়ার পরে এসেছে; এই সিগন্যাল সময়মতো নয়।")
                    } else analyzed
                    val previousSignal = store.getString("last_result", null)?.substringBefore("|")
                    val edit = store.edit()
                        .putLong("last_capture_ms", now)
                        .putLong("last_frame_ms", now)
                        .putString("last_result", result.encode())
                        .putString("analysis_state", "READY")
                        .putString("last_error", if (result.signal == "WAIT") result.note else "")
                    if (result.signal == "CALL" || result.signal == "PUT") {
                        edit.putLong("signal_since_ms", now)
                    }
                    edit.apply()
                    SignalHistory.recordPrediction(
                        store,
                        if (marketMode == "OTC") "OTC" else "Normal",
                        result.signal,
                        result.confidence,
                        result.trend,
                        result.note,
                        now
                    )
                    sendBroadcast(Intent(ACTION_ANALYSIS).setPackage(packageName))
                } catch (e: Exception) {
                    getSharedPreferences("capture", MODE_PRIVATE).edit()
                        .putString("analysis_state", "ERROR")
                        .putString("last_error", e.message ?: e.javaClass.simpleName).apply()
                    sendBroadcast(Intent(ACTION_ANALYSIS).setPackage(packageName))
                } finally { image.close() }
            }, handler)
        } catch (e: Exception) {
            getSharedPreferences("capture", MODE_PRIVATE).edit()
                .putString("last_error", e.message ?: e.javaClass.simpleName).apply()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        getSharedPreferences("capture", MODE_PRIVATE).edit().putBoolean("capture_active", false).apply()
        candleTimerHandler.removeCallbacks(candleTimer)
        candleTimerHandler.removeCallbacks(captureWatchdog)
        display?.release()
        reader?.close()
        projectionCallback?.let { projection?.unregisterCallback(it) }
        projection?.stop()
        worker?.quitSafely()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null

    companion object {
        const val ACTION_ANALYSIS = "com.pockethelper.local.ANALYSIS_UPDATED"
        const val ACTION_ANALYZE_NOW = "com.pockethelper.local.ANALYZE_NOW"
    }
}