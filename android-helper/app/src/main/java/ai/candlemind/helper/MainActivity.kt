package ai.candlemind.helper

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 4102
    private val overlayRequest = 4103
    private lateinit var status: TextView
    private lateinit var endpointInput: EditText
    private lateinit var leftInput: EditText
    private lateinit var topInput: EditText
    private lateinit var rightInput: EditText
    private lateinit var bottomInput: EditText
    private lateinit var highPriceInput: EditText
    private lateinit var lowPriceInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val prefs = getSharedPreferences("candlemind", Context.MODE_PRIVATE)
        status = findViewById(R.id.statusText)
        endpointInput = findViewById(R.id.endpointInput)
        leftInput = findViewById(R.id.leftInput)
        topInput = findViewById(R.id.topInput)
        rightInput = findViewById(R.id.rightInput)
        bottomInput = findViewById(R.id.bottomInput)
        highPriceInput = findViewById(R.id.highPriceInput)
        lowPriceInput = findViewById(R.id.lowPriceInput)

        endpointInput.setText(prefs.getString("web_base_url", ""))
        leftInput.setText(prefs.getString("chart_left", "0.08"))
        topInput.setText(prefs.getString("chart_top", "0.12"))
        rightInput.setText(prefs.getString("chart_right", "0.88"))
        bottomInput.setText(prefs.getString("chart_bottom", "0.78"))
        highPriceInput.setText(prefs.getString("chart_top_price", ""))
        lowPriceInput.setText(prefs.getString("chart_bottom_price", ""))

        findViewById<Button>(R.id.saveButton).setOnClickListener { saveSettings() }
        findViewById<Button>(R.id.overlayButton).setOnClickListener { requestOverlayPermission() }
        findViewById<Button>(R.id.captureButton).setOnClickListener {
            if (saveSettings()) requestCapture()
        }
        findViewById<Button>(R.id.stopButton).setOnClickListener {
            stopService(Intent(this, CaptureService::class.java))
            stopService(Intent(this, FloatingOverlayService::class.java))
            status.text = "Capture বন্ধ করা হয়েছে।"
        }
    }

    private fun saveSettings(): Boolean {
        val base = endpointInput.text.toString().trim().trimEnd('/')
        val l = leftInput.text.toString().toFloatOrNull()
        val t = topInput.text.toString().toFloatOrNull()
        val r = rightInput.text.toString().toFloatOrNull()
        val b = bottomInput.text.toString().toFloatOrNull()
        val hi = highPriceInput.text.toString().replace(",", "").trim().toDoubleOrNull()
        val lo = lowPriceInput.text.toString().replace(",", "").trim().toDoubleOrNull()
        if (!base.startsWith("https://") || base.contains("/api/")) {
            status.text = "সঠিক HTTPS ওয়েব অ্যাপের মূল ঠিকানা দিন (API path ছাড়া)।"
            return false
        }
        if (l == null || t == null || r == null || b == null ||
            !l.isFinite() || !t.isFinite() || !r.isFinite() || !b.isFinite() ||
            l < 0f || t < 0f || r > 1f || b > 1f || r - l < 0.2f || b - t < 0.15f ||
            hi == null || lo == null || !hi.isFinite() || !lo.isFinite() || hi <= lo) {
            status.text = "চার্টের ROI 0–1 অনুপাতে দিন এবং উপরের দাম নিচের দামের চেয়ে বড় দিন।"
            return false
        }
        getSharedPreferences("candlemind", Context.MODE_PRIVATE).edit()
            .putString("web_base_url", base)
            .putString("chart_left", l.toString()).putString("chart_top", t.toString())
            .putString("chart_right", r.toString()).putString("chart_bottom", b.toString())
            .putString("chart_top_price", hi.toString()).putString("chart_bottom_price", lo.toString())
            .apply()
        status.text = "সেটিংস সংরক্ষিত। ক্যান্ডেল শনাক্তকরণ পরীক্ষামূলক; ভুল শনাক্ত হলে WAIT থাকবে।"
        return true
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            status.text = "Overlay permission আগে থেকেই চালু আছে।"
            return
        }
        startActivityForResult(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            overlayRequest
        )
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

    @Deprecated("Legacy result API retained for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == overlayRequest) {
            status.text = if (Settings.canDrawOverlays(this))
                "Overlay permission দেওয়া হয়েছে। এখন Screen Capture চালু করুন।"
            else "Overlay permission দেওয়া হয়নি।"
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
                status.text = "Screen capture চলছে। চার্ট যাচাই না হওয়া পর্যন্ত WAIT দেখাবে।"
            } else {
                status.text = "Screen capture অনুমতি দেওয়া হয়নি।"
            }
        }
    }
}