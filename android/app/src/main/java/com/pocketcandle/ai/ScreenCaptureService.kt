package com.pocketcandle.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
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

class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val CHANNEL_ID = "pocket_candle_capture"
        private const val NOTIFICATION_ID = 71
    }
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Pocket Candle AI")
            .setContentText("অনুমোদিত Pocket Option চার্ট পর্যবেক্ষণ চলছে")
            .setSmallIcon(R.drawable.pocket_candle_logo).setOngoing(true).build()
        startForeground(NOTIFICATION_ID, notification)
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java) else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = mgr.getMediaProjection(code, data)
            val width = resources.displayMetrics.widthPixels
            val height = resources.displayMetrics.heightPixels
            val density = resources.displayMetrics.densityDpi
            thread = HandlerThread("CandleScreenFrames").also { it.start() }
            handler = Handler(thread!!.looper)
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            reader!!.setOnImageAvailableListener({ source ->
                val frame = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    CaptureState.frames += 1
                    CaptureState.running = true
                    CaptureState.lastMessage = "স্ক্রিন সংযুক্ত · ${CaptureState.frames} ফ্রেম"
                    val now = System.currentTimeMillis()
                    if (CaptureState.analysisEnabled && now - CaptureState.lastAnalysisAt >= 500L) {
                        CaptureState.lastAnalysisAt = now
                        try {
                            val candles = CandleVision.detect(frame).sortedBy { it.xCenter }
                            CaptureState.lastCandles = candles
                            CaptureState.detectedCandles = candles.size
                            CaptureState.greenCandles = candles.count { it.direction == "GREEN" }
                            CaptureState.redCandles = candles.count { it.direction == "RED" }
                            CaptureState.lastCandleUpdateAt = now
                            CaptureState.consecutiveEmptyFrames = if (candles.isEmpty()) CaptureState.consecutiveEmptyFrames + 1 else 0
                            CaptureState.analysisSummary = when {
                                candles.size >= 3 -> "দৃশ্যমান চার্টে ${candles.size}টি ক্যান্ডেল-সদৃশ গঠন · সবুজ ${CaptureState.greenCandles} · লাল ${CaptureState.redCandles}"
                                candles.isNotEmpty() -> "${candles.size}টি সম্ভাব্য গঠন পাওয়া গেছে · আরও ডেটা যাচাই হচ্ছে"
                                CaptureState.consecutiveEmptyFrames >= 4 -> "ক্যান্ডেল শনাক্ত হয়নি · চার্ট জুম/থিম/দৃশ্যমান অংশ পরীক্ষা করো"
                                else -> "চার্টের রঙিন ক্যান্ডেল খোঁজা হচ্ছে…"
                            }
                        } catch (e: Exception) {
                            CaptureState.analysisSummary = "ফ্রেম বিশ্লেষণে সমস্যা: ${e.message ?: "অজানা"}"
                        }
                    }
                } finally { frame.close() }
            }, handler)
            projection!!.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, handler)
            display = projection!!.createVirtualDisplay("PocketCandleAI", width, height, density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler)
            CaptureState.running = true
        } catch (e: Exception) {
            CaptureState.running = false
            CaptureState.lastMessage = "ক্যাপচার চালু হয়নি: " + (e.message ?: "অজানা সমস্যা")
            stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Screen capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    override fun onDestroy() {
        CaptureState.running = false; CaptureState.analysisEnabled = false
        CaptureState.lastMessage = "স্ক্রিন শেয়ারিং বন্ধ"
        display?.release(); reader?.close(); projection?.stop(); thread?.quitSafely()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}