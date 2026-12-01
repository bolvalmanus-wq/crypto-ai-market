package com.pocketcandle.ai

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var status: TextView
    private var waitingForOverlayPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 18, 32)
        window.navigationBarColor = Color.rgb(10, 18, 32)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 28, 22, 24); setBackgroundColor(Color.rgb(10, 18, 32))
        }
        val scroll = ScrollView(this).apply { addView(page) }
        page.addView(label("Pocket Candle AI", 26, Color.WHITE, true))
        page.addView(label("LIVE SIGNAL COMPANION", 11, Color.rgb(125, 160, 190), true))
        page.addView(label("মূল সফটওয়্যার সিদ্ধান্ত তৈরি করবে। এই অ্যাপ শুধু সেই সিদ্ধান্ত ভাসমান বাটনে দেখাবে; নিজে চার্ট বিশ্লেষণ করে না।", 14, Color.LTGRAY, false).apply { setPadding(0, 18, 0, 18) })
        status = label("প্রাথমিক সংকেত: WAIT · বিশ্লেষক সংযুক্ত নয়", 16, Color.rgb(246, 198, 106), true)
        page.addView(card().apply { addView(status) })
        page.addView(action("ভাসমান সংকেত বাটন চালু করো") { enableOverlay() })
        page.addView(action("ভাসমান বাটন বন্ধ করো") { stopService(Intent(this@MainActivity, FloatingControlService::class.java)); status.text = "ভাসমান বাটন বন্ধ" })
        page.addView(label("আজকের রেকর্ড", 17, Color.WHITE, true).apply { setPadding(0, 22, 0, 8) })
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        page.addView(card().apply { addView(label(SignalLedger.dailySummary(this@MainActivity, day), 14, Color.WHITE, false)) })
        page.addView(label("সংযোগ নোট", 16, Color.WHITE, true).apply { setPadding(0, 20, 0, 8) })
        page.addView(label("এই MVP-তে SignalBridge.publish(...) ফাংশন দিয়ে মূল বিশ্লেষক একই Android অ্যাপের মধ্যে LONG / SHORT / WAIT পাঠাতে পারে। বর্তমান রিপোজিটরির Pocket Option ১-মিনিট/OTC নির্ভরযোগ্য ডেটা ফিড নেই, তাই নিজে থেকে কোনো ট্রেডিং সংকেত তৈরি করা হয় না।", 13, Color.rgb(170, 187, 207), false))
        setContentView(scroll)
    }

    private fun startOverlayService() {
        try {
            val intent = Intent(this, FloatingControlService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            status.text = "ভাসমান বাটন চালু করার অনুরোধ পাঠানো হয়েছে"
        } catch (error: Exception) {
            status.text = "সার্ভিস চালু হয়নি: ${error.localizedMessage ?: error.javaClass.simpleName}"
            Toast.makeText(this, status.text, Toast.LENGTH_LONG).show()
        }
    }

    private fun enableOverlay() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = true
            status.text = "পরবর্তী স্ক্রিনে Pocket Candle AI-এর জন্য 'Display over other apps' অনুমতি চালু করুন"
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (error: Exception) {
                waitingForOverlayPermission = false
                status.text = "অনুমতির সেটিংস খোলা যায়নি: ${error.localizedMessage ?: error.javaClass.simpleName}"
            }
        } else {
            waitingForOverlayPermission = false
            startOverlayService()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::status.isInitialized) return

        if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
            if (waitingForOverlayPermission) {
                waitingForOverlayPermission = false
                status.text = "অনুমতি পাওয়া গেছে · ভাসমান বাটন চালু হচ্ছে"
                startOverlayService()
            } else if (status.text.isNullOrBlank() || status.text.toString().contains("অনুমতি")) {
                status.text = "ভাসমান বাটনের অনুমতি আছে · চালু করতে বোতাম চাপুন"
            }
        } else if (waitingForOverlayPermission) {
            waitingForOverlayPermission = false
            status.text = "অনুমতি দেওয়া হয়নি · Android Settings থেকে Display over other apps চালু করে আবার চেষ্টা করুন"
        } else {
            status.text = "ভাসমান বাটনের অনুমতি প্রয়োজন"
        }
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(16, 15, 16, 15)
        background = GradientDrawable().apply { setColor(Color.rgb(20, 33, 52)); cornerRadius = 18f }
    }
    private fun action(value: String, click: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; setOnClickListener { click() }
    }
}
