package ai.candlemind.helper

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 4102
    private val overlayRequest = 4103
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }
        status = TextView(this).apply {
            text = "CANDLEMIND Helper\n\nপ্রথমে Overlay permission দিন, তারপর Screen Capture অনুমোদন করুন।\n\nএই প্রাথমিক সংস্করণ শুধু সংযোগের ভিত্তি তৈরি করে; এখনো candle চিনে BUY/SELL দেয় না।"
            textSize = 17f
        }
        val overlayButton = Button(this).apply {
            text = "১. Floating overlay অনুমতি"
            setOnClickListener { requestOverlayPermission() }
        }
        val captureButton = Button(this).apply {
            text = "২. Screen capture চালু করুন"
            setOnClickListener { requestCapture() }
        }
        val stopButton = Button(this).apply {
            text = "Capture বন্ধ করুন"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                stopService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                status.text = "Capture বন্ধ করা হয়েছে।"
            }
        }
        layout.addView(status)
        layout.addView(overlayButton)
        layout.addView(captureButton)
        layout.addView(stopButton)
        setContentView(layout)
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            status.text = "Overlay permission আগে থেকেই চালু আছে।"
            return
        }
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        startActivityForResult(intent, overlayRequest)
    }

    private fun requestCapture() {
        if (!Settings.canDrawOverlays(this)) {
            status.text = "আগে Overlay permission চালু করুন।"
            requestOverlayPermission()
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Activity result API kept minimal for the initial scaffold")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == overlayRequest) {
            status.text = if (Settings.canDrawOverlays(this)) "Overlay permission দেওয়া হয়েছে। এখন Screen Capture চালু করুন।" else "Overlay permission দেওয়া হয়নি।"
            return
        }
        if (requestCode == captureRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val serviceIntent = Intent(this, CaptureService::class.java).apply {
                    putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                }
                startForegroundService(serviceIntent)
                startService(Intent(this, FloatingOverlayService::class.java))
                status.text = "Screen capture session চালু হয়েছে। Chart recognition এখনো তৈরি হচ্ছে।"
            } else {
                status.text = "Screen capture অনুমতি দেওয়া হয়নি।"
            }
        }
    }
}
