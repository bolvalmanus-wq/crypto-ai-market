package com.pockethelper.local

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class FloatingService : Service() {
    private var window: WindowManager? = null
    private var bubble: TextView? = null
    private var closeButton: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var closeParams: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() { refreshBubble(); handler.postDelayed(this, 2000L) }
    }
    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { refreshBubble() }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        try {
            window = getSystemService(WINDOW_SERVICE) as WindowManager
            bubble = TextView(this).apply {
                textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                elevation = dp(8).toFloat()
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(75, 83, 100))
                    setStroke(dp(2), Color.rgb(115, 160, 220))
                }
                val size = dp(72)
                layoutParams = android.view.ViewGroup.LayoutParams(size, size)
            }
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            params = WindowManager.LayoutParams(dp(72), dp(72), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            params!!.gravity = Gravity.TOP or Gravity.END; params!!.x = dp(18); params!!.y = dp(220)
            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
            var moved = false
            val slop = ViewConfiguration.get(this).scaledTouchSlop
            bubble?.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY
                        startX = params!!.x; startY = params!!.y; moved = false; true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop) moved = true
                        if (moved) {
                            params!!.x = (startX - dx).coerceAtLeast(0)
                            params!!.y = (startY + dy).coerceAtLeast(0)
                            window?.updateViewLayout(bubble, params)
                            closeParams?.x = params!!.x + dp(18)
                            closeParams?.y = params!!.y + dp(76)
                            if (closeButton?.isAttachedToWindow == true) window?.updateViewLayout(closeButton, closeParams)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) requestFreshAnalysis()
                        true
                    }
                    else -> true
                }
            }
            window?.addView(bubble, params)
            closeButton = TextView(this).apply {
                text = "×"
                textSize = 22f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(150, 45, 50))
                    setStroke(dp(1), Color.WHITE)
                }
                setOnClickListener { stopSelf() }
            }
            closeParams = WindowManager.LayoutParams(dp(36), dp(36), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            closeParams!!.gravity = Gravity.TOP or Gravity.END
            closeParams!!.x = dp(36)
            closeParams!!.y = dp(296)
            closeButton?.contentDescription = "বন্ধ করুন"
            window?.addView(closeButton, closeParams)
            val filter = IntentFilter(CaptureService.ACTION_ANALYSIS)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(updates, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(updates, filter)
            handler.post(refreshTask)
        } catch (e: Exception) {
            getSharedPreferences("capture", MODE_PRIVATE).edit()
                .putString("last_error", "ফ্লোটিং বাটন তৈরি হয়নি: ${e.message ?: e.javaClass.simpleName}")
                .apply()
            sendBroadcast(Intent(CaptureService.ACTION_ANALYSIS).setPackage(packageName))
            stopSelf()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun requestFreshAnalysis() {
        val store = getSharedPreferences("capture", MODE_PRIVATE)
        val active = store.getBoolean("capture_active", false)
        if (!active) {
            bubble?.text = "POCKET\nSTART CAPTURE"
            val open = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(open)
            return
        }
        bubble?.text = "POCKET\nANALYZING"
        startService(Intent(this, CaptureService::class.java).setAction(CaptureService.ACTION_ANALYZE_NOW))
    }

    private fun refreshBubble() {
        val store = getSharedPreferences("capture", MODE_PRIVATE)
        val raw = store.getString("last_result", null)
        if (store.getString("analysis_state", "") == "ANALYZING") {
            bubble?.text = "POCKET\nANALYZING"
            (bubble?.background as? GradientDrawable)?.setColor(Color.rgb(55, 68, 88))
            return
        }
        val fresh = System.currentTimeMillis() - store.getLong("last_frame_ms", 0L) < 70_000L
        val signal = if (fresh) raw?.substringBefore("|") ?: "WAIT" else "WAIT"
        bubble?.text = if (fresh) "POCKET\n$signal" else "POCKET\nWAIT"
        val color = when (signal) {
            "CALL" -> Color.rgb(20, 125, 75)
            "PUT" -> Color.rgb(170, 45, 50)
            else -> Color.rgb(55, 68, 88)
        }
        (bubble?.background as? GradientDrawable)?.setColor(color)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        try { unregisterReceiver(updates) } catch (_: Exception) {}
        if (bubble?.isAttachedToWindow == true) window?.removeView(bubble)
        if (closeButton?.isAttachedToWindow == true) window?.removeView(closeButton)
        bubble = null
        closeButton = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}