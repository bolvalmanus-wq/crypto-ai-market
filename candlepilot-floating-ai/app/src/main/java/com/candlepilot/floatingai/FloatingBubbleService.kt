package com.candlepilot.floatingai

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class FloatingBubbleService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var x0 = 0; private var y0 = 0; private var downX = 0f; private var downY = 0f
    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val v = TextView(this).apply {
            text = "CP  •  SCAN"; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(16, 11, 16, 11)
            background = GradientDrawable().apply { setColor(Color.rgb(25, 45, 70)); cornerRadius = 48f; setStroke(2, Color.rgb(80, 190, 160)) }
        }
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START; p.x = 24; p.y = 220
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x0=p.x; y0=p.y; downX=e.rawX; downY=e.rawY; true }
                MotionEvent.ACTION_MOVE -> { p.x=x0+(e.rawX-downX).toInt(); p.y=y0+(e.rawY-downY).toInt(); wm.updateViewLayout(view,p); true }
                MotionEvent.ACTION_UP -> { if (kotlin.math.abs(e.rawX-downX)<10 && kotlin.math.abs(e.rawY-downY)<10) { view.performClick(); view.post { view as TextView; view.text = "CP  •  WAIT"; view.contentDescription = "স্ক্রিন বিশ্লেষণের জন্য MediaProjection অনুমতি ও ক্যান্ডেল শনাক্তকরণ পরবর্তী সংস্করণে যুক্ত হবে" } }; true }
                else -> true
            }
        }
        wm.addView(v,p); bubble=v
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* Intentionally do not inspect broker UI. */ }
    override fun onInterrupt() {}
    override fun onDestroy() { bubble?.let { wm.removeView(it) }; bubble=null; super.onDestroy() }
}
