package com.pocketcandle.ai

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var chart: CandleChartView
    private lateinit var detected: TextView
    private lateinit var green: TextView
    private lateinit var red: TextView
    private lateinit var forecast: TextView
    private val requestCapture = 4102
    private val ui = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            if (!::status.isInitialized) return
            status.text = if (CaptureState.running) "●  স্ক্রিন সংযুক্ত · ${CaptureState.frames} ফ্রেম" else CaptureState.lastMessage
            status.setTextColor(if (CaptureState.running) Color.rgb(52,211,153) else Color.rgb(246,190,92))
            chart.setCandles(CaptureState.lastCandles)
            detected.text = CaptureState.detectedCandles.toString()
            green.text = CaptureState.greenCandles.toString()
            red.text = CaptureState.redCandles.toString()
            forecast.text = if (CaptureState.detectedCandles >= 5) "এখনো পূর্বাভাস চালু নয়\nক্যান্ডেলের সঠিক Open/Close ও সময় যাচাই চলছে" else "পর্যাপ্ত ক্যান্ডেল ডেটা পাওয়া যায়নি\nস্ক্রিন সংযুক্ত করে চার্ট পরিষ্কার রাখো"
            ui.postDelayed(this, 700)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10,18,32)
        window.navigationBarColor = Color.rgb(10,18,32)
        window.decorView.systemUiVisibility = 0

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(24))
            setBackgroundColor(Color.rgb(10,18,32))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = column().apply {
            addView(text("Pocket Candle AI", 25f, Color.WHITE, true))
            addView(text("YOUR PERSONAL CANDLE ANALYST", 10f, Color.rgb(143,164,190), false))
        }
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pill("ANDROID 15", Color.rgb(22,76,62), Color.rgb(73,222,166)))
        page.addView(header)
        page.addView(text("নিজস্ব ক্যান্ডেল বিশ্লেষণ · EUR/USD · M1", 14f, Color.rgb(190,205,224), false).apply { setPadding(0, dp(12), 0, dp(16)) })

        status = text(CaptureState.lastMessage, 13f, Color.rgb(246,190,92), true)
        val statusCard = card().apply { addView(status) }
        page.addView(statusCard, margin(0,0,0,12))

        page.addView(sectionTitle("LIVE CHART · স্ক্রিন থেকে শনাক্ত"))
        chart = CandleChartView(this)
        val chartCard = card().apply { addView(chart, LinearLayout.LayoutParams(-1, dp(245))) }
        page.addView(chartCard, margin(0,8,0,14))

        page.addView(sectionTitle("ক্যান্ডেল পর্যবেক্ষণ"))
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        detected = text("0", 25f, Color.WHITE, true)
        green = text("0", 25f, Color.rgb(52,211,153), true)
        red = text("0", 25f, Color.rgb(248,105,112), true)
        stats.addView(statCard("শনাক্ত", detected), LinearLayout.LayoutParams(0, dp(82), 1f).apply { marginEnd = dp(6) })
        stats.addView(statCard("সবুজ", green), LinearLayout.LayoutParams(0, dp(82), 1f).apply { marginEnd = dp(6) })
        stats.addView(statCard("লাল", red), LinearLayout.LayoutParams(0, dp(82), 1f))
        page.addView(stats, margin(0,8,0,14))

        page.addView(sectionTitle("NEXT CANDLE PREDICTION"))
        forecast = text("পর্যাপ্ত ক্যান্ডেল ডেটা পাওয়া যায়নি\nস্ক্রিন সংযুক্ত করে চার্ট পরিষ্কার রাখো", 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(24), dp(12), dp(24))
        }
        val forecastCard = card(Color.rgb(24,39,61)).apply {
            addView(forecast)
            addView(text("ভুল সংকেত এড়াতে যাচাই শেষ না হওয়া পর্যন্ত LONG/SHORT দেখানো হবে না।", 12f, Color.rgb(246,198,106), false).apply { gravity = Gravity.CENTER; setPadding(dp(8),0,dp(8),dp(8)) })
        }
        page.addView(forecastCard, margin(0,8,0,14))

        page.addView(sectionTitle("স্ক্রিন সংযোগ"))
        val start = Button(this).apply {
            text = "Pocket Option স্ক্রিন সংযুক্ত করো"
            isAllCaps = false
            textSize = 15f
            setOnClickListener {
                val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mgr.createScreenCaptureIntent(), requestCapture)
            }
        }
        val stop = Button(this).apply {
            text = "স্ক্রিন দেখা বন্ধ করো"
            isAllCaps = false
            setOnClickListener { stopService(Intent(this@MainActivity, ScreenCaptureService::class.java)); status.text = "স্ক্রিন শেয়ারিং বন্ধ" }
        }
        page.addView(start, margin(0,8,0,4))
        page.addView(stop, margin(0,0,0,12))
        page.addView(text("গোপনীয়তা: স্ক্রিন ফ্রেম ফোনেই বিশ্লেষণ হয়; এই সংস্করণে ছবি সার্ভারে পাঠানো হয় না এবং কোনো ট্রেড বাটন চাপা হয় না। ক্যান্ডেল শনাক্তকরণ এখনো প্রাথমিক, পরীক্ষামূলক পর্যায়ে।", 12f, Color.rgb(143,164,190), false))
        setContentView(scroll)
    }

    private fun sectionTitle(s: String) = text(s, 12f, Color.rgb(143,164,190), true)
    private fun text(s: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun card(color: Int = Color.rgb(20,33,52)) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(17).toFloat() }
    }
    private fun pill(label: String, bg: Int, fg: Int) = TextView(this).apply {
        text = label; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg)
        setPadding(dp(10),dp(7),dp(10),dp(7))
        background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(30).toFloat() }
    }
    private fun statCard(label: String, value: TextView) = card().apply {
        addView(text(label, 11f, Color.rgb(143,164,190), false))
        addView(value)
    }
    private fun margin(l: Int,t: Int,r: Int,b: Int) = LinearLayout.LayoutParams(-1,-2).apply {
        setMargins(dp(l),dp(t),dp(r),dp(b))
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onResume() { super.onResume(); ui.removeCallbacks(refresh); ui.post(refresh) }
    override fun onPause() { ui.removeCallbacks(refresh); super.onPause() }
    override fun onDestroy() { ui.removeCallbacks(refresh); super.onDestroy() }

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val svc = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
            status.text = "স্ক্রিন অনুমোদিত হয়েছে; ক্যাপচার চালু হচ্ছে"
        } else if (requestCode == requestCapture) status.text = "স্ক্রিন অনুমতি দেওয়া হয়নি"
    }
}
