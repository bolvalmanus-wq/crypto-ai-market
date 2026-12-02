package com.pockethelper.local

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 36, 28, 24); setBackgroundColor(Color.rgb(12, 20, 34)) }
        fun label(text: String, size: Float = 16f) = TextView(this).apply { this.text = text; textSize = size; setTextColor(Color.WHITE); setPadding(0, 12, 0, 12) }
        root.addView(label("Pocket Option Helper", 24f))
        root.addView(label("Local screen-capture prototype • No automatic trades"))
        status = label("প্রথমে স্ক্রিন ক্যাপচারের অনুমতি দিন।", 14f); root.addView(status)
        root.addView(Button(this).apply { text = "স্ক্রিন ক্যাপচার চালু করুন"; setOnClickListener {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
        }})
        root.addView(Button(this).apply { text = "Floating button অনুমতি"; setOnClickListener {
            if (!Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            else { startService(Intent(this@MainActivity, FloatingService::class.java)); status.text = "Floating button চালু হয়েছে।" }
        }})
        root.addView(label("সতর্কতা: এই প্রাথমিক সংস্করণে চার্টের AI/indicator বিশ্লেষণ সক্রিয় নয়; ফলাফল WAIT। বাস্তব ট্রেডিং সিদ্ধান্ত হিসেবে ব্যবহার করবেন না।", 13f))
        setContentView(root)
    }
    @Deprecated("Deprecated in Android but retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).putExtra("resultCode", resultCode).putExtra("data", data)
            startForegroundService(service)
            status.text = "স্ক্রিন ক্যাপচার অনুমোদিত। Floating button চালু করতে পরের বোতাম চাপুন।"
        } else if (requestCode == requestCapture) status.text = "স্ক্রিন ক্যাপচার অনুমতি দেওয়া হয়নি।"
    }
}
