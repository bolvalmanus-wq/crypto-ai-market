package com.pockethelper.local

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.ViewGroup

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    private var waitingForOverlaySettings = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 24)
            setBackgroundColor(Color.rgb(12, 20, 34))
        }
        fun label(text: String, size: Float = 16f) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 12)
        }

        root.addView(label("Pocket Option Helper", 24f))
        root.addView(label("Local screen-capture prototype • No automatic trades"))
        status = label("প্রথমে স্ক্রিন ক্যাপচারের অনুমতি দিন।", 14f)
        root.addView(status)

        root.addView(Button(this).apply {
            text = "স্ক্রিন ক্যাপচার চালু করুন"
            setOnClickListener {
                try {
                    val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    status.text = "Android-এর স্ক্রিন শেয়ার অনুমতির বার্তা এলে Start now চাপুন।"
                    startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
                } catch (e: Exception) {
                    status.text = "স্ক্রিন ক্যাপচার চালু করা যায়নি: ${e.message ?: "অজানা সমস্যা"}"
                }
            }
        })

        root.addView(Button(this).apply {
            text = "Floating button চালু করুন"
            setOnClickListener { requestOverlayPermissionOrStart() }
        })

        root.addView(label(
            "সতর্কতা: এই প্রাথমিক সংস্করণে চার্টের AI/indicator বিশ্লেষণ সক্রিয় নয়; ফলাফল WAIT। বাস্তব ট্রেডিং সিদ্ধান্ত হিসেবে ব্যবহার করবেন না.",
            13f
        ))
        setContentView(root)
    }

    private fun requestOverlayPermissionOrStart() {
        if (Settings.canDrawOverlays(this)) {
            startFloatingOverlay()
            return
        }
        waitingForOverlaySettings = true
        status.text = "‘Display over other apps’ পাতায় Pocket Option Helper নির্বাচন করে Allow করুন, তারপর Back দিয়ে এখানে ফিরুন।"
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (e: Exception) {
            waitingForOverlaySettings = false
            status.text = "Overlay সেটিংস খোলা যায়নি: ${e.message ?: "অজানা সমস্যা"}"
        }
    }

    override fun onResume() {
        super.onResume()
        if (waitingForOverlaySettings) {
            waitingForOverlaySettings = false
            if (Settings.canDrawOverlays(this)) {
                startFloatingOverlay()
            } else {
                status.text = "Overlay অনুমতি পাওয়া যায়নি। সেটিংসে Pocket Option Helper-এর জন্য Allow চালু করে আবার চেষ্টা করুন।"
            }
        }
    }

    private fun startFloatingOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            status.text = "Android এখনো Overlay অনুমতি দেয়নি।"
            return
        }
        try {
            startService(Intent(this, FloatingService::class.java))
            status.text = "Floating button চালু হয়েছে। স্ক্রিনের ডান পাশে AI WAIT বাটন দেখুন।"
        } catch (e: Exception) {
            status.text = "Floating button চালু করা যায়নি: ${e.message ?: "অজানা সমস্যা"}"
        }
    }

    @Deprecated("Deprecated in Android but retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture) {
            if (resultCode == RESULT_OK && data != null) {
                try {
                    val service = Intent(this, CaptureService::class.java)
                        .putExtra("resultCode", resultCode)
                        .putExtra("data", data)
                    startForegroundService(service)
                    status.text = "স্ক্রিন ক্যাপচার অনুমোদিত; ক্যাপচার সার্ভিস চালু করার অনুরোধ পাঠানো হয়েছে।"
                } catch (e: Exception) {
                    status.text = "ক্যাপচার সার্ভিস চালু হয়নি: ${e.message ?: "অজানা সমস্যা"}"
                }
            } else {
                status.text = "স্ক্রিন ক্যাপচার অনুমতি দেওয়া হয়নি। Android-এর বার্তায় Start now নির্বাচন করুন।"
            }
        }
    }
}