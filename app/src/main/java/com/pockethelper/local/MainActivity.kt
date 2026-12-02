package com.pockethelper.local

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    private lateinit var signal: TextView
    private lateinit var details: TextView
    private lateinit var stats: TextView
    private lateinit var market: Spinner
    private var waitingForOverlaySettings = false
    private val prefs by lazy { getSharedPreferences("capture", MODE_PRIVATE) }

    private val analysisReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { refreshDashboard() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(Color.rgb(10, 17, 29))
        }
        fun text(value: String, size: Float = 15f, color: Int = Color.WHITE) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); setPadding(0, 7, 0, 7) }
        fun button(value: String, action: () -> Unit) =
            Button(this).apply { text = value; setOnClickListener { action() } }

        root.addView(text("POCKET OPTION • AI SCREEN ANALYZER", 21f))
        root.addView(text("ইন্টারনেট-ভিত্তিক Vision AI | অটো-ট্রেড নেই", 13f, Color.LTGRAY))
        root.addView(text("মার্কেট ধরন", 14f))
        market = Spinner(this)
        market.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Normal Market", "OTC Market"))
        market.setSelection(prefs.getInt("market_mode", 0))
        market.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putInt("market_mode", position).apply()
                refreshDashboard()
            }
        }
        root.addView(market)
        root.addView(text("Pocket Option-এ ১ মিনিটের চার্ট ও ১ মিনিটের Expiry নির্বাচন করুন। OTC হলে ইন্সট্রুমেন্টের নামের পাশে OTC লেখা, চার্টের 1m টাইমফ্রেম ও 1m Expiry—তিনটিই স্ক্রিনশটে দৃশ্যমান রাখুন। এগুলো না দেখা গেলে AI নিরাপত্তার জন্য WAIT দেবে। ফলাফল এখনো নিজে Win/Loss হিসেবে নথিভুক্ত করতে হবে।", 13f, Color.LTGRAY))
        root.addView(text("ক্যাপচার চালু হলে অনুমতি থাকলে ফ্লোটিং বাটন নিজে থেকেই আসবে। বাটনে ট্যাপ করলে নতুন বিশ্লেষণ হবে।", 13f, Color.CYAN))
        root.addView(button("১. স্ক্রিন ক্যাপচার ও বিশ্লেষণ চালু করুন") { requestCapture() })
        root.addView(button("২. Floating button চালু করুন") { requestOverlayPermissionOrStart() })
        root.addView(button("স্ক্রিন বিশ্লেষণ বন্ধ করুন") {
            stopService(Intent(this, CaptureService::class.java))
            status.text = "স্ক্রিন বিশ্লেষণ বন্ধ করা হয়েছে।"
        })
        root.addView(text("সর্বশেষ বিশ্লেষণ", 17f))
        signal = text("WAIT", 30f, Color.YELLOW)
        signal.gravity = Gravity.CENTER
        root.addView(signal)
        details = text("এখনো কোনো চার্ট ফ্রেম পাওয়া যায়নি।", 14f, Color.LTGRAY)
        root.addView(details)
        status = text("প্রথমে স্ক্রিন ক্যাপচার চালু করুন।", 13f, Color.CYAN)
        root.addView(status)
        root.addView(text("সিগন্যালের ১ মিনিটের ট্রেড ফলাফল নথিভুক্ত করুন (ম্যানুয়াল যাচাই)", 16f))
        root.addView(button("CALL/PUT সফল হয়েছে") { recordOutcome(true) })
        root.addView(button("CALL/PUT ব্যর্থ হয়েছে") { recordOutcome(false) })
        stats = text("", 14f)
        root.addView(stats)
        root.addView(text("ক্যাপচার চললে অ্যাপ প্রতি ডিভাইস-মিনিটের ৪০তম সেকেন্ডে স্ক্রিন বিশ্লেষণ শুরু করবে; এটি ব্রোকারের ক্যান্ডেল-ঘড়ির সঙ্গে মিলেছে কি না Demo-তে যাচাই করুন। Vision AI স্ক্রিনশট দেখে অনুমান করে; ৭০–৮০% নির্ভুলতার নিশ্চয়তা নেই। OTC-র কোনো আলাদা broker feed নেই। ফলাফল বর্তমানে ম্যানুয়ালি নিশ্চিত করতে হবে।", 12f, Color.LTGRAY))
        setContentView(ScrollView(this).apply { addView(root) })
        refreshDashboard()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(CaptureService.ACTION_ANALYSIS)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(analysisReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(analysisReceiver, filter)
    }
    override fun onStop() {
        try { unregisterReceiver(analysisReceiver) } catch (_: Exception) {}
        super.onStop()
    }

    private fun requestCapture() {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            status.text = "Android-এর অনুমতি পপ-আপে Start now চাপুন।"
            startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
        } catch (e: Exception) { status.text = "ক্যাপচার অনুমতি খোলা যায়নি: ${e.message}" }
    }

    private fun requestOverlayPermissionOrStart() {
        if (Settings.canDrawOverlays(this)) { startFloatingOverlay(); return }
        waitingForOverlaySettings = true
        status.text = "Pocket Option Helper নির্বাচন করে Allow দিন, তারপর Back চাপুন।"
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) { waitingForOverlaySettings = false; status.text = "Overlay সেটিংস খোলা যায়নি: ${e.message}" }
    }
    override fun onResume() {
        super.onResume()
        if (waitingForOverlaySettings) {
            waitingForOverlaySettings = false
            if (Settings.canDrawOverlays(this)) startFloatingOverlay()
            else status.text = "Overlay অনুমতি চালু হয়নি। সেটিংসে Allow দিন।"
        }
        refreshDashboard()
    }
    private fun startFloatingOverlay() {
        if (!Settings.canDrawOverlays(this)) { status.text = "Overlay permission নেই।"; return }
        try {
            startService(Intent(this, FloatingService::class.java))
            status.text = "Floating বাটন চালু হয়েছে।"
        } catch (e: Exception) { status.text = "Floating বাটন চালু হয়নি: ${e.message}" }
    }

    @Deprecated("MediaProjection permission activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == this.requestCapture) {
            if (resultCode == RESULT_OK && data != null) {
                try {
                    val service = Intent(this, CaptureService::class.java)
                        .putExtra("resultCode", resultCode).putExtra("data", data)
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
                    if (Settings.canDrawOverlays(this)) {
                        // Launch overlay while Activity is foreground; do not rely only on a background service.
                        startFloatingOverlay()
                        status.text = "ক্যাপচার শুরু হয়েছে। ফ্লোটিং বাটন চালু করা হয়েছে—চার্ট সামনে রাখুন এবং বাটনে ট্যাপ করুন।"
                    } else {
                        status.text = "ক্যাপচার শুরু হয়েছে। এই অ্যাপের ফ্লোটিং অনুমতি চালু করা প্রয়োজন।"
                    }
                } catch (e: Exception) { status.text = "ক্যাপচার সার্ভিস ব্যর্থ: ${e.message}" }
            } else status.text = "স্ক্রিন ক্যাপচার অনুমতি বাতিল হয়েছে।"
        }
    }

    private fun refreshDashboard() {
        val raw = prefs.getString("last_result", null)
        if (raw != null) {
            val p = raw.split("|")
            if (p.size >= 8) {
                val frameFresh = System.currentTimeMillis() - prefs.getLong("last_frame_ms", 0L) < 10_000L
                val shownSignal = if (frameFresh) p[0] else "WAIT"
                signal.text = shownSignal
                signal.setTextColor(when (shownSignal) { "CALL" -> Color.GREEN; "PUT" -> Color.RED; else -> Color.YELLOW })
                val mode = if (prefs.getInt("market_mode", 0) == 1) "OTC" else "Normal"
                val confidenceLabel = when (p[1].toIntOrNull() ?: 0) { 3 -> "উচ্চ"; 2 -> "মাঝারি"; else -> "কম/অনিশ্চিত" }
                details.text = if (!frameFresh) "সর্বশেষ স্ক্রিনশট ১০ সেকেন্ডের বেশি পুরোনো। নতুন ফল পেতে ফ্লোটিং বাটনে ট্যাপ করুন। এখন নিরাপত্তার জন্য WAIT।" else
                    "মার্কেট: $mode\nবিশ্লেষণ: স্ক্রিনশট-ভিত্তিক Vision AI\nAI আস্থার স্তর: $confidenceLabel (শতাংশ নয়)\nট্রেন্ড: ${p[6]}\nAI পর্যবেক্ষণ ও কারণ:\n${p[7]}\n\nনোট: এই Vision AI স্ক্রিনশট থেকে RSI/EMA/ক্যান্ডেল সংখ্যা নির্ভরযোগ্যভাবে গণনা করে না; তাই সেগুলো দেখানো হচ্ছে না।\nসর্বশেষ বিশ্লেষণ: ${java.text.DateFormat.getTimeInstance().format(java.util.Date(prefs.getLong("last_frame_ms", 0L)))}"
            }
        }
        val error = prefs.getString("last_error", "") ?: ""
        if (error.isNotBlank()) status.text = "ক্যাপচার/বিশ্লেষণ সমস্যা: $error"
        else if (prefs.getLong("last_capture_ms", 0L) > 0) status.text = "স্ক্রিন ফ্রেম বিশ্লেষণ চলছে।"
        val wins = prefs.getInt("wins", 0); val losses = prefs.getInt("losses", 0)
        stats.text = "ম্যানুয়াল ট্রেড ফলাফল: জয় $wins  •  হার $losses  •  মোট ${wins + losses}\\n\\n" + SignalHistory.summary(prefs)
    }

    private fun recordOutcome(win: Boolean) {
        val raw = prefs.getString("last_result", null)
        val p = raw?.split("|")
        if (p == null || p.isEmpty() || p[0] == "WAIT") {
            status.text = "WAIT সিগন্যালের জন্য জয়/হার রেকর্ড করা যাবে না।"
            return
        }
        val stamp = prefs.getLong("signal_since_ms", 0L)
        if (System.currentTimeMillis() - stamp < 60_000L) {
            status.text = "CALL/PUT সিগন্যাল অন্তত ১ মিনিট স্থির থাকার পর ফলাফল নথিভুক্ত করুন।"
            return
        }
        if (prefs.getLong("recorded_stamp", 0L) == stamp) {
            status.text = "এই সিগন্যালের ফলাফল আগেই রেকর্ড করা হয়েছে।"
            return
        }
        prefs.edit().putInt(if (win) "wins" else "losses",
            prefs.getInt(if (win) "wins" else "losses", 0) + 1)
            .putLong("recorded_stamp", stamp).apply()
        status.text = if (settled) "ফলাফল হিস্ট্রিতে সংরক্ষণ হয়েছে।" else "মোট ফলাফল সংরক্ষণ হয়েছে; সংশ্লিষ্ট সিগন্যালের রেকর্ড মেলেনি।"
        refreshDashboard()
    }
}