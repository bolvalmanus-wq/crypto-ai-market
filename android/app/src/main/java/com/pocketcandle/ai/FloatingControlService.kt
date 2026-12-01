package com.pocketcandle.ai

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class FloatingControlService : Service() {
    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        bubble = TextView(this).apply {
            text = "AI  •  START"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(22, 14, 22, 14)
            background = GradientDrawable().apply {
                setColor(Color.rgb(20, 116, 87))
                cornerRadius = 48f
                setStroke(2, Color.rgb(115, 238, 190))
            }
            setOnClickListener {
                CaptureState.analysisEnabled = !CaptureState.analysisEnabled
                refreshLabel()
                if (!CaptureState.running && CaptureState.analysisEnabled) {
                    CaptureState.analysisEnabled = false
                    text = "AI • OPEN APP"
                    startActivity(Intent(this@FloatingControlService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 260
        }
        windowManager?.addView(bubble, params)
    }

    private fun refreshLabel() {
        bubble?.text = if (CaptureState.analysisEnabled) "AI  •  STOP" else "AI  •  START"
        val color = if (CaptureState.analysisEnabled) Color.rgb(145, 54, 60) else Color.rgb(20, 116, 87)
        bubble?.background = GradientDrawable().apply { setColor(color); cornerRadius = 48f; setStroke(2, Color.WHITE) }
    }

    override fun onDestroy() {
        CaptureState.analysisEnabled = false
        bubble?.let { windowManager?.removeView(it) }
        bubble = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}