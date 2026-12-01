package com.pocketcandle.ai

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Build
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val requestCapture = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(26, 48, 26, 24); setBackgroundColor(Color.rgb(10,18,32)) }
        val title = TextView(this).apply { text = "Pocket Candle AI"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        val intro = TextView(this).apply { text = "নিজস্ব ক্যান্ডেল বিশ্লেষণ\\nপ্রথম লক্ষ্য: EUR/USD · M1"; textSize = 16f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER; setPadding(0,20,0,24) }
        status = TextView(this).apply { text = CaptureState.lastMessage; textSize = 14f; setTextColor(Color.YELLOW); gravity = Gravity.CENTER; setPadding(0,16,0,16) }
        val start = Button(this).apply { text = "Pocket Option স্ক্রিন সংযুক্ত করো"; setOnClickListener { val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager; startActivityForResult(mgr.createScreenCaptureIntent(), requestCapture) } }
        val stop = Button(this).apply { text = "স্ক্রিন দেখা বন্ধ করো"; setOnClickListener { stopService(Intent(this@MainActivity, ScreenCaptureService::class.java)); status.text = "স্ক্রিন শেয়ারিং বন্ধ" } }
        val note = TextView(this).apply { text = "Android-এর অনুমতি ছাড়া স্ক্রিন দেখা হবে না। এই প্রাথমিক সংস্করণ শুধু স্ক্রিন ফ্রেম গ্রহণ করে; ক্যান্ডেল পূর্বাভাস এখনো চালু নয়। কোনো ট্রেড বাটন চাপবে না।"; textSize = 13f; setTextColor(Color.LTGRAY); setPadding(0,26,0,0) }
        root.addView(title); root.addView(intro); root.addView(status); root.addView(start); root.addView(stop); root.addView(note)
        setContentView(root)
    }

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val svc = Intent(this, ScreenCaptureService::class.java).apply { putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode); putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data) }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
            status.text = "স্ক্রিন অনুমোদিত হয়েছে; ক্যাপচার চালু হচ্ছে"
        } else status.text = "স্ক্রিন অনুমতি দেওয়া হয়নি"
    }
}
