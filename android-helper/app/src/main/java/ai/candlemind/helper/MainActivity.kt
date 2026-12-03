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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 4102
    private val overlayRequest = 4103
    private lateinit var status: TextView
    private lateinit var endpointInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("candlemind", Context.MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }
        status = TextView(this).apply {
            text = "CANDLEMIND Helper\n\nওয়েব অ্যাপের HTTPS মূল ঠিকানা দিন। Screen capture-এর OCR ওয়েবে পাঠানো হবে; ক্যান্ডেল ক্যালিব্রেশন না হওয়া পর্যন্ত ফলাফল WAIT থাকবে।"
            textSize = 16f
        }
        endpointInput = EditText(this).apply {
            hint = "https://your-candlemind-site.pages.dev"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString("web_base_url", ""))
        }
        val saveEndpoint = Button(this).apply {
            text = "ওয়েব ঠিকানা সংরক্ষণ"
            setOnClickListener {
                val value = endpointInput.text.toString().trim().trimEnd('/')
                if (!value.startsWith("https://") || value.contains("/api/")) {
                    status.text = "সঠিক HTTPS ওয়েব অ্যাপের মূল ঠিকানা দিন (API path ছাড়া)।"
                } else {
                    prefs.edit().putString("web_base_url", value).apply()
                    status.text = "ওয়েব ঠিকানা সংরক্ষিত। Capture চালু করলে সংযোগ পরীক্ষা হবে।"
                }
            }
        }
        val overlayButton = Button(this).apply {
            text = "১. Floating overlay অনুমতি"
            setOnClickListener { requestOverlayPermission() }
        }
        val captureButton = Button(this).apply {
            text = "২. Screen capture ও web link চালু করুন"
            setOnClickListener {
                val url = endpointInput.text.toString().trim()
                if (!url.startsWith("https://")) {
                    status.text = "আগে HTTPS ওয়েব ঠিকানা সংরক্ষণ করুন।"
                } else {
                    prefs.edit().putString("web_base_url", url.trimEnd('/')).apply()
                    requestCapture()
                }
            }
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
        layout.addView(endpointInput)
        layout.addView(saveEndpoint)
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
        startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), overlayRequest)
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
                status.text = "Screen capture চলছে। ওয়েব সংযোগ ও OCR status overlay-তে দেখা যাবে।"
            } else status.text = "Screen capture অনুমতি দেওয়া হয়নি।"
        }
    }
}
