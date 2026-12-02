package com.candlepilot.floatingai

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class FloatingBubbleService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            val prefs = getSharedPreferences(CaptureService.PREFS, Context.MODE_PRIVATE)
            bubble?.text = prefs.getString("signal", "CP • READY") ?: "CP • READY"
            handler.postDelayed(this, 1000)
        }
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            text = "CP • SCAN"; textSize = 13f; setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(25, 45, 70)); setPadding(22, 14, 22, 14)
            setOnClickListener {
                getSharedPreferences(CaptureService.PREFS, Context.MODE_PRIVATE).edit().putBoolean("manual", true).apply()
                text = "CP • SCAN…"
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 260 }
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx=e.rawX; sy=e.rawY; ox=params.x; oy=params.y; true }
                MotionEvent.ACTION_MOVE -> { params.x=(ox + sx-e.rawX).toInt(); params.y=(oy + e.rawY-sy).toInt(); wm.updateViewLayout(v,params); true }
                MotionEvent.ACTION_UP -> { if (kotlin.math.abs(e.rawX-sx)<12 && kotlin.math.abs(e.rawY-sy)<12) v.performClick(); true }
                else -> true
            }
        }
        bubble = view
        wm.addView(view, params)
        handler.post(refresh)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* Intentionally do not inspect broker UI. */ }
    override fun onInterrupt() {}
    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        super.onDestroy()
    }
}
