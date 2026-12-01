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
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FloatingControlService : Service() {
    private var wm: WindowManager? = null
    private var bubble: TextView? = null
    private var detail: LinearLayout? = null
    private var expanded = false
    private var direction = "WAIT"
    private var asset = "ডেটা সংযুক্ত নয়"
    private var signalTime = 0L
    private var note = "বিশ্লেষক থেকে সংকেতের অপেক্ষায়"

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END; x = 12; y = 180
        }
        bubble = TextView(this).apply {
            textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(16, 12, 16, 12)
            background = pill(Color.rgb(85, 91, 105))
            setOnClickListener { toggleDetails() }
        }
        wm?.addView(bubble, p)
        refresh()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == SignalBridge.ACTION_PUBLISH) {
            val next = intent.getStringExtra(SignalBridge.EXTRA_DIRECTION)?.uppercase() ?: "WAIT"
            if (next in setOf("LONG", "SHORT", "WAIT")) {
                direction = next
                asset = intent.getStringExtra(SignalBridge.EXTRA_ASSET) ?: "Unknown"
                signalTime = intent.getLongExtra(SignalBridge.EXTRA_TIME, System.currentTimeMillis())
                note = intent.getStringExtra(SignalBridge.EXTRA_NOTE) ?: ""
                SignalLedger.add(this, signalTime, direction, asset)
                refresh()
            }
        }
        return START_STICKY
    }

    private fun toggleDetails() {
        if (expanded) {
            detail?.let { wm?.removeView(it) }; detail = null; expanded = false
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(14, 12, 14, 12)
            background = GradientDrawable().apply { setColor(Color.rgb(13, 24, 42)); cornerRadius = 18f; setStroke(2, Color.rgb(67, 87, 112)) }
        }
        val heading = TextView(this).apply { text = "POCKET CANDLE AI"; textSize = 10f; setTextColor(Color.LTGRAY) }
        val signal = TextView(this).apply { text = direction; textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(signalColor()); setPadding(0, 5, 0, 3) }
        val info = TextView(this).apply {
            val time = if (signalTime > 0) SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(signalTime)) else "—"
            text = "$asset\nসময়: $time\n${note.ifBlank { "মূল বিশ্লেষক থেকে পাঠানো সিদ্ধান্ত" }}\n\n" + SignalLedger.dailySummary(this@FloatingControlService, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            textSize = 11f; setTextColor(Color.WHITE)
        }
        val close = TextView(this).apply { text = "বন্ধ করুন"; gravity = Gravity.END; setTextColor(Color.rgb(115, 210, 180)); setPadding(0, 10, 0, 0); setOnClickListener { toggleDetails() } }
        box.addView(heading); box.addView(signal); box.addView(info); box.addView(close)
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END; x = 12; y = 240
        }
        wm?.addView(box, params); detail = box; expanded = true
    }

    private fun refresh() {
        bubble?.text = when(direction) { "LONG" -> "▲ LONG"; "SHORT" -> "▼ SHORT"; else -> "● WAIT" }
        bubble?.background = pill(signalColor())
    }
    private fun signalColor() = when(direction) {
        "LONG" -> Color.rgb(16, 142, 91)
        "SHORT" -> Color.rgb(184, 55, 66)
        else -> Color.rgb(85, 91, 105)
    }
    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = 48f; setStroke(1, Color.WHITE) }

    override fun onDestroy() {
        detail?.let { wm?.removeView(it) }; bubble?.let { wm?.removeView(it) }
        detail = null; bubble = null; super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
