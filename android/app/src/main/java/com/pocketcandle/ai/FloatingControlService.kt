package com.pocketcandle.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class FloatingControlService : Service() {
    private var wm: WindowManager? = null
    private var bubble: TextView? = null
    private var detail: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var expanded = false
    private var direction = "WAIT"
    private var asset = "ডেটা সংযুক্ত নয়"
    private var signalTime = 0L
    private var note = "বিশ্লেষক থেকে সংকেতের অপেক্ষায়"
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    override fun onCreate() {
        super.onCreate()
        try {
            createNotificationChannel()
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (error: Exception) {
            showFailure("Foreground service চালু হয়নি", error)
            stopSelf()
            return
        }

        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            showFailure("ভাসমান বাটনের অনুমতি নেই", null)
            stopSelf()
            return
        }

        try {
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 180 }
            bubbleParams = params
            bubble = TextView(this).apply {
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(14, 10, 14, 10)
                background = pill(Color.rgb(85, 91, 105))
                setOnTouchListener { _, event -> handleBubbleTouch(event) }
            }
            wm?.addView(bubble, params)
            refresh()
        } catch (error: Exception) {
            showFailure("ভাসমান বাটন স্ক্রিনে যোগ করা যায়নি", error)
            stopSelf()
        }
    }

    private fun showFailure(title: String, error: Throwable?) {
        val detail = error?.localizedMessage ?: error?.javaClass?.simpleName
        val message = if (detail.isNullOrBlank()) title else "$title: $detail"
        android.util.Log.e("PocketCandleOverlay", message, error)
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun handleBubbleTouch(event: MotionEvent): Boolean {
        val params = bubbleParams ?: return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX; downY = event.rawY
                startX = params.x; startY = params.y
                dragged = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downX).toInt()
                val dy = (event.rawY - downY).toInt()
                if (abs(dx) > 5 || abs(dy) > 5) dragged = true
                if (dragged) {
                    params.x = (startX - dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(0)
                    runCatching { wm?.updateViewLayout(bubble, params) }
                        .onFailure { showFailure("ভাসমান বাটন সরানো যায়নি", it) }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragged) toggleDetails()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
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
                if (expanded) {
                    detail?.let { runCatching { wm?.removeView(it) } }
                    detail = null; expanded = false; toggleDetails()
                }
            }
        }
        return START_STICKY
    }

    private fun toggleDetails() {
        if (expanded) {
            detail?.let { runCatching { wm?.removeView(it) } }
            detail = null; expanded = false
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            background = GradientDrawable().apply {
                setColor(Color.rgb(13, 24, 42)); cornerRadius = 18f
                setStroke(2, Color.rgb(67, 87, 112))
            }
        }
        val heading = TextView(this).apply {
            text = "POCKET CANDLE AI"; textSize = 10f; setTextColor(Color.LTGRAY)
        }
        val signal = TextView(this).apply {
            text = direction; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(signalColor()); setPadding(0, 5, 0, 3)
        }
        val info = TextView(this).apply {
            val time = if (signalTime > 0) SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(signalTime)) else "—"
            text = "$asset\nসময়: $time\n${note.ifBlank { "মূল বিশ্লেষক থেকে পাঠানো সিদ্ধান্ত" }}\n\n" +
                SignalLedger.dailySummary(this@FloatingControlService, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            textSize = 11f; setTextColor(Color.WHITE)
        }
        val close = TextView(this).apply {
            text = "বন্ধ করুন"; gravity = Gravity.END
            setTextColor(Color.rgb(115, 210, 180)); setPadding(0, 10, 0, 0)
            setOnClickListener { toggleDetails() }
        }
        box.addView(heading); box.addView(signal); box.addView(info); box.addView(close)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 240 }
        runCatching { wm?.addView(box, params) }
            .onSuccess { detail = box; expanded = true }
            .onFailure { showFailure("সংকেতের বিস্তারিত দেখানো যায়নি", it) }
    }

    private fun refresh() {
        bubble?.text = when (direction) {
            "LONG" -> "▲ LONG"
            "SHORT" -> "▼ SHORT"
            else -> "● WAIT"
        }
        bubble?.background = pill(signalColor())
    }
    private fun signalColor() = when (direction) {
        "LONG" -> Color.rgb(16, 142, 91)
        "SHORT" -> Color.rgb(184, 55, 66)
        else -> Color.rgb(85, 91, 105)
    }
    private fun pill(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = 48f; setStroke(1, Color.WHITE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Floating signal button", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, CHANNEL_ID)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("Pocket Candle AI চালু")
            .setContentText("ভাসমান সংকেত বাটন সক্রিয় · নিজে ট্রেড করে না")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        detail?.let { runCatching { wm?.removeView(it) } }
        bubble?.let { runCatching { wm?.removeView(it) } }
        detail = null; bubble = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "pocket_candle_overlay"
        private const val NOTIFICATION_ID = 7101
    }
}
