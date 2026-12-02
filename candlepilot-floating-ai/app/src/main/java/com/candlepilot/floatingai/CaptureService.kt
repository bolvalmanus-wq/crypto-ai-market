package com.candlepilot.floatingai

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.max

class CaptureService : Service() {
    companion object {
        const val EXTRA_RESULT = "resultCode"
        const val EXTRA_DATA = "projectionData"
        const val PREFS = "candlepilot_state"
        private const val CHANNEL = "candlepilot_capture"
    }
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var thread: HandlerThread? = null
    private var lastMinute = -1L
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("CandlePilot is analyzing")
            .setContentText("Screen capture is active")
            .setSmallIcon(android.R.drawable.ic_menu_search).build()
        startForeground(9, notification)
        val code = intent?.getIntExtra(EXTRA_RESULT, Activity.RESULT_CANCELED) ?: return START_NOT_STICKY
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA) ?: return START_NOT_STICKY
        projection = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi
        thread = HandlerThread("CandlePilotCapture").also { it.start() }
        val handler = Handler(thread!!.looper)
        projection!!.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, handler)
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader!!.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val nowMinute = System.currentTimeMillis() / 60_000L
                val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val manual = prefs.getBoolean("manual", false)
                if (nowMinute != lastMinute || manual) {
                    lastMinute = nowMinute
                    prefs.edit().putBoolean("manual", false).apply()
                    analyze(image, prefs)
                }
            } finally { image.close() }
        }, handler)
        display = projection!!.createVirtualDisplay(
            "CandlePilotScreen", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler
        )
        return START_NOT_STICKY
    }

    private fun analyze(image: Image, prefs: android.content.SharedPreferences) {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        var green = 0
        var red = 0
        // Experimental screen-colour heuristic only; not OHLC extraction.
        for (y in (height * 0.22).toInt() until (height * 0.82).toInt() step 3) {
            val base = y * rowStride
            for (x in (width * 0.08).toInt() until (width * 0.92).toInt() step 3) {
                val i = base + x * pixelStride
                if (i + 2 >= buffer.limit()) continue
                val r = buffer.get(i).toInt() and 255
                val g = buffer.get(i + 1).toInt() and 255
                val b = buffer.get(i + 2).toInt() and 255
                if (g > 105 && g > r * 1.28 && g > b * 1.18) green++
                if (r > 115 && r > g * 1.28 && r > b * 1.18) red++
            }
        }
        val total = red + green
        val signal = when {
            total < 90 -> "LOW DATA"
            green > red * 1.35 -> "LONG ↑"
            red > green * 1.35 -> "SHORT ↓"
            else -> "WAIT"
        }
        val confidence = if (total < 90) "LOW" else if (max(red, green) > total * 0.72) "MED" else "LOW"
        prefs.edit().putString("signal", "$signal · $confidence")
            .putInt("red", red).putInt("green", green)
            .putLong("updated", System.currentTimeMillis()).apply()
    }

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Screen analysis", NotificationManager.IMPORTANCE_LOW)
        )
    }
    override fun onDestroy() {
        display?.release()
        reader?.close()
        projection?.stop()
        thread?.quitSafely()
        super.onDestroy()
    }
}
