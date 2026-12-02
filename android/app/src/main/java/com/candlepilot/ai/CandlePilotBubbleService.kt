package com.candlepilot.ai

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * User-enabled accessibility overlay. It draws only CandlePilot's own floating control;
 * it deliberately does not inspect UI nodes, click broker controls, or place trades.
 */
class CandlePilotBubbleService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var downWindowX = 0
    private var downWindowY = 0
    private var dragged = false

    private val refresh = object : Runnable {
        override fun run() {
            refreshLabel()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        attachBubble()
        handler.post(refresh)
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {
        // Intentionally unused: no broker UI or accessibility-node content is read.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        removeBubble()
        super.onDestroy()
    }

    private fun attachBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "CP  •  SCAN"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(15), dp(11), dp(15), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.rgb(18, 35, 54))
                setStroke(dp(1), Color.rgb(61, 190, 151))
            }
            elevation = dp(10).toFloat()
            contentDescription = "CandlePilot AI scan button"
            setOnTouchListener { v, event ->
                val params = this@CandlePilotBubbleService.layoutParams ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        downWindowX = params.x
                        downWindowY = params.y
                        dragged = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (kotlin.math.abs(dx) > dp(5) || kotlin.math.abs(dy) > dp(5)) dragged = true
                        if (dragged) {
                            // END gravity means positive X moves inward from the right edge.
                            params.x = (downWindowX - dx.toInt()).coerceAtLeast(0)
                            params.y = (downWindowY + dy.toInt()).coerceAtLeast(0)
                            try { windowManager?.updateViewLayout(v, params) } catch (_: IllegalArgumentException) { }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!dragged) {
                            performClick()
                            requestScan()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> true
                    else -> false
                }
            }
        }
        val type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(8)
            y = 0
        }
        bubble = view
        layoutParams = params
        try {
            windowManager?.addView(view, params)
        } catch (_: SecurityException) {
            bubble = null
            layoutParams = null
        } catch (_: WindowManager.BadTokenException) {
            bubble = null
            layoutParams = null
        }
    }

    private fun refreshLabel() {
        val prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE)
        val capturedAt = prefs.getLong(OverlayService.KEY_CAPTURE_TIME, 0L)
        val fresh = capturedAt > 0L && System.currentTimeMillis() - capturedAt < 5_000L
        val recognized = prefs.getBoolean(OverlayService.KEY_CHART_LIKE, false)
        val count = prefs.getInt(OverlayService.KEY_CANDLE_COUNT, 0)
        val direction = prefs.getString(OverlayService.KEY_SIGNAL_DIRECTION, "WAIT") ?: "WAIT"
        val reason = prefs.getString(OverlayService.KEY_SIGNAL_REASON, "") ?: ""
        val label = when {
            !fresh || !recognized || count < 3 -> "CP  •  NO DATA"
            direction == "UP" -> if (reason.startsWith("LOW CONFIDENCE") || reason.startsWith("প্রাথমিক দিক")) "CP  •  LOW CONF ↑" else "CP  •  LONG ↑"
            direction == "DOWN" -> if (reason.startsWith("LOW CONFIDENCE") || reason.startsWith("প্রাথমিক দিক")) "CP  •  LOW CONF ↓" else "CP  •  SHORT ↓"
            else -> "CP  •  SCAN"
        }
        bubble?.text = label
    }

    private fun requestScan() {
        getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE).edit()
            .putLong(OverlayService.KEY_MANUAL_ANALYZE, System.currentTimeMillis())
            .apply()
    }

    private fun removeBubble() {
        val view = bubble ?: return
        try { windowManager?.removeView(view) } catch (_: IllegalArgumentException) { }
        bubble = null
        layoutParams = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REFRESH_MS = 750L
    }
}
