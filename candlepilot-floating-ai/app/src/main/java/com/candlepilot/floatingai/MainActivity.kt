package com.candlepilot.floatingai

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 41
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 48, 28, 24) }
        root.addView(TextView(this).apply { text = "CandlePilot AI"; textSize = 26f })
        root.addView(TextView(this).apply {
            text = "Pocket Option chart-এর উপর ছোট AI bubble দেখাতে Accessibility চালু করুন। তারপর screen capture অনুমতি দিন।"
            textSize = 16f; setPadding(0, 20, 0, 20)
        })
        root.addView(Button(this).apply {
            text = "১. Floating button চালু করুন"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "২. Screen analysis শুরু করুন"
            setOnClickListener {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
            }
        })
        root.addView(TextView(this).apply {
            text = "নোট: Android প্রতিবার capture session-এর অনুমতি চাইতে পারে। অ্যাপ নিজে trade করবে না।"
            textSize = 13f; setPadding(0, 20, 0, 0)
        })
        setContentView(root)
    }
    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT, resultCode); putExtra(CaptureService.EXTRA_DATA, data)
            }
            startForegroundService(service)
        }
    }
}
