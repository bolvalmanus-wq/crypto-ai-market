package ai.candlemind.helper

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

/**
 * Draggable, non-trading status overlay.
 * Signals are deliberately not rendered until the chart pipeline provides validated OHLC.
 */
class FloatingOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var badge: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var downX = 0
    private var downY = 0
    private var initialX = 0
    private var initialY = 0
    private var moved = false

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        badge = TextView(this).apply {
            text = "CANDLEMIND\nANALYZING"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(18, 12, 18, 12)
            setBackgroundColor(0xE622344A.toInt())
            contentDescription = "CANDLEMIND status. Chart recognition is not active."
        }
        val overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 18
            y = 180
        }
        params = overlayParams
        badge?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX.toInt()
                    downY = event.rawY.toInt()
                    initialX = overlayParams.x
                    initialY = overlayParams.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX.toInt() - downX
                    val dy = event.rawY.toInt() - downY
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    if (moved) {
                        overlayParams.x = (initialX - dx).coerceAtLeast(0)
                        overlayParams.y = (initialY + dy).coerceAtLeast(0)
                        windowManager?.updateViewLayout(view, overlayParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        // Opens the helper configuration screen; never performs broker actions.
                        val launch = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(launch)
                    }
                    true
                }
                else -> true
            }
        }
        windowManager?.addView(badge, overlayParams)
    }

    override fun onDestroy() {
        badge?.let { windowManager?.removeView(it) }
        badge = null
        params = null
        windowManager = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
