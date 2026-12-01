package com.candlepilot.ai

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var pill: TextView? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val note = Notification.Builder(this, CHANNEL).setContentTitle("CandlePilot AI চলছে")
            .setContentText("যাচাইকৃত মার্কেট ডেটার অপেক্ষায়").setSmallIcon(android.R.drawable.ic_menu_view).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTICE_ID, note, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTICE_ID, note)
        if (Settings.canDrawOverlays(this)) showPill()
        startCapture(intent)
        return START_NOT_STICKY
    }
    private fun showPill() {
        if (pill != null) return
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val v = TextView(this).apply {
            text = "WAIT"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(20, 13, 20, 13)
            background = GradientDrawable().apply { setColor(Color.rgb(20, 35, 52)); cornerRadius = 60f; setStroke(2, Color.rgb(45, 212, 191)) }
            contentDescription = "CandlePilot AI next candle signal"
            setOnClickListener {
                val openApp = Intent(this@OverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(openApp)
            }
        }
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; x = 10 }
        wm?.addView(v, p); pill = v
    }
    private fun startCapture(intent: Intent?) {
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: return
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA) ?: return
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(code, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, Handler(Looper.getMainLooper()))
        val dm = resources.displayMetrics
        reader = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
        reader?.setOnImageAvailableListener({ source -> source.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
        projection?.createVirtualDisplay("CandlePilotScreen", dm.widthPixels, dm.heightPixels, dm.densityDpi,
            android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null)
        // Capture consent is wired. Chart-to-OHLC recognition is not enabled until validated.
        // The overlay therefore stays WAIT rather than guessing a direction from pixels.
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val c = NotificationChannel(CHANNEL, "CandlePilot status", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(c)
        }
    }
    override fun onDestroy() {
        pill?.let { wm?.removeView(it) }; pill = null
        reader?.close(); projection?.stop()
        super.onDestroy()
    }
    companion object {
        const val EXTRA_CODE = "capture_result_code"
        const val EXTRA_DATA = "capture_result_data"
        private const val CHANNEL = "candlepilot_status"
        private const val NOTICE_ID = 7412
    }
}
