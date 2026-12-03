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
import android.widget.ScrollView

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
        val prefs = getSharedPreferences("candlemind", Context.MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
        }
        status = TextView(this).apply {
            text = "CANDLEMIND Helper\n\nPocket Option-এ আগে সঠিক asset/market বেছে M1 (১ মিনিট) চার্ট চালু রাখুন এবং অন্তত ৩৫টি ক্যান্ডেল দৃশ্যমান রাখুন। এরপর চার্টের plot area-র চার প্রান্ত স্ক্রিনের প্রস্থ/উচ্চতার অনুপাতে 0–1 হিসেবে দিন এবং plot area-র ওপর/নিচের দামের মান দিন। সবুজ ক্যান্ডেল = bullish, লাল = bearish ধরে পরীক্ষামূলক বিশ্লেষণ হয়। ভুল/অন্য রঙ হলে WAIT থাকবে। Asset ও OTC/regular market অ্যাপটি নিজে শনাক্ত করে না।"
            textSize = 15f
        }
        endpointInput = field("ওয়েব অ্যাপ HTTPS মূল ঠিকানা", "https://your-candlemind-site.pages.dev", prefs.getString("web_base_url", "") ?: "")
        leftInput = field("Chart left (0–1)", "0.08", prefs.getString("chart_left", "0.08") ?: "0.08")
        topInput = field("Chart top (0–1)", "0.12", prefs.getString("chart_top", "0.12") ?: "0.12")
        rightInput = field("Chart right (0–1)", "0.88", prefs.getString("chart_right", "0.88") ?: "0.88")
        bottomInput = field("Chart bottom (0–1)", "0.78", prefs.getString("chart_bottom", "0.78") ?: "0.78")
        highPriceInput = field("চার্টের উপরের দৃশ্যমান দাম", "যেমন 68000", prefs.getString("chart_top_price", "") ?: "")
        lowPriceInput = field("চার্টের নিচের দৃশ্যমান দাম", "যেমন 67000", prefs.getString("chart_bottom_price", "") ?: "")
        val save = Button(this).apply {
            text = "ওয়েব ঠিকানা ও চার্ট ক্যালিব্রেশন সংরক্ষণ"
            setOnClickListener { saveSettings() }
        }
        val overlayButton = Button(this).apply {
            text = "১. Floating overlay অনুমতি"
            setOnClickListener { requestOverlayPermission() }
        }
        val captureButton = Button(this).apply {
            text = "২. Screen capture চালু করুন"
            setOnClickListener {
                if (!saveSettings()) return@setOnClickListener
                requestCapture()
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
        listOf(endpointInput, leftInput, topInput, rightInput, bottomInput, highPriceInput, lowPriceInput).forEach { layout.addView(it) }
        layout.addView(save); layout.addView(overlayButton); layout.addView(captureButton); layout.addView(stopButton)
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(layout) }
        setContentView(scroll)
    }

    private fun field(label: String, hintText: String, value: String): EditText =
        EditText(this).apply {
            hint = "$label — $hintText"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(value)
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
            status.text = "সঠিক HTTPS ওয়েব অ্যাপের মূল ঠিকানা দিন (API path ছাড়া)।"; return false
        }
        if (l == null || t == null || r == null || b == null ||
            !l.isFinite() || !t.isFinite() || !r.isFinite() || !b.isFinite() ||
            l < 0f || t < 0f || r > 1f || b > 1f || r - l < 0.2f || b - t < 0.15f ||
            hi == null || lo == null || !hi.isFinite() || !lo.isFinite() || hi <= lo) {
            status.text = "চার্টের ROI 0–1 অনুপাতে দিন এবং উপরের দাম নিচের দামের চেয়ে বড় দিন।"; return false
        }
        getSharedPreferences("candlemind", Context.MODE_PRIVATE).edit()
            .putString("web_base_url", base)
            .putString("chart_left", l.toString()).putString("chart_top", t.toString())
            .putString("chart_right", r.toString()).putString("chart_bottom", b.toString())
            .putString("chart_top_price", hi.toString()).putString("chart_bottom_price", lo.toString())
            .apply()
        status.text = "সেটিংস সংরক্ষিত। ক্যান্ডেল রঙ/জ্যামিতি এখনো পরীক্ষামূলক; ভুল শনাক্ত হলে WAIT দেখাবে।"
        return true
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            status.text = "Overlay permission আগে থেকেই চালু আছে."; return
        }
        startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), overlayRequest)
    }

    private fun requestCapture() {
        if (!Settings.canDrawOverlays(this)) {
            status.text = "আগে Overlay permission চালু করুন।"
            requestOverlayPermission(); return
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
                status.text = "Screen capture চলছে। চার্ট ক্যালিব্রেশন ও ডেটা যাচাই শেষে শুধু তখনই signal সম্ভব; অন্যথায় WAIT।"
            } else status.text = "Screen capture অনুমতি দেওয়া হয়নি।"
        }
    }
}
