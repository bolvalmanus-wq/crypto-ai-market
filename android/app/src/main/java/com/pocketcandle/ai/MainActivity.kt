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
import android.provider.Settings
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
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
    private var waitingForOverlayPermission = false
    private val ui = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            if (!::status.isInitialized) return
            status.text = if (CaptureState.running) "● স্ক্রিন সংযুক্ত · ${CaptureState.frames} ফ্রেম" else CaptureState.lastMessage
            status.setTextColor(if (CaptureState.running) Color.rgb(52,211,153) else Color.rgb(246,190,92))
            chart.setCandles(CaptureState.lastCandles)
            detected.text = CaptureState.detectedCandles.toString()
            green.text = CaptureState.greenCandles.toString()
            red.text = CaptureState.redCandles.toString()
            forecast.text = if (!CaptureState.analysisEnabled) "AI বিশ্লেষণ বন্ধ · ভাসমান বাটনে START চাপো"
                else CaptureState.analysisSummary + "\nএটি স্ক্রিন-ভিত্তিক পর্যবেক্ষণ; ব্রোকারের পূর্ণ OHLC ডেটা নয়"
            ui.postDelayed(this, 700)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10,18,32)
        window.navigationBarColor = Color.rgb(10,18,32)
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
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.pocket_candle_logo)
            contentDescription = "Pocket Candle AI logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pill("ANDROID 15", Color.rgb(22,76,62), Color.rgb(73,222,166)))
        page.addView(header)
        page.addView(text("Pocket Option · Live chart observation", 14f, Color.rgb(190,205,224), false).apply { setPadding(0, dp(12), 0, dp(16)) })
        status = text(CaptureState.lastMessage, 13f, Color.rgb(246,190,92), true)
        page.addView(card().apply { addView(status) }, margin(0,0,0,12))
        page.addView(sectionTitle("LIVE CHART · SCREEN CAPTURE"))
        chart = CandleChartView(this)
        page.addView(card().apply { addView(chart, LinearLayout.LayoutParams(-1, dp(245))) }, margin(0,8,0,14))
        page.addView(sectionTitle("লাইভ ফ্রেমে ক্যান্ডেল শনাক্তকরণ"))
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        detected = text("0",25f,Color.WHITE,true); green = text("0",25f,Color.rgb(52,211,153),true); red = text("0",25f,Color.rgb(248,105,112),true)
        stats.addView(statCard("এই ফ্রেমে",detected),LinearLayout.LayoutParams(0,dp(82),1f).apply{marginEnd=dp(6)})
        stats.addView(statCard("সবুজ",green),LinearLayout.LayoutParams(0,dp(82),1f).apply{marginEnd=dp(6)})
        stats.addView(statCard("লাল",red),LinearLayout.LayoutParams(0,dp(82),1f))
        page.addView(stats,margin(0,8,0,14))
        page.addView(sectionTitle("NEXT CANDLE · 1 MINUTE"))
        forecast = text("AI বিশ্লেষণ বন্ধ",19f,Color.WHITE,true).apply{gravity=Gravity.CENTER;setPadding(dp(12),dp(24),dp(12),dp(24))}
        page.addView(card(Color.rgb(24,39,61)).apply{addView(forecast);addView(text("পরীক্ষিত ক্যান্ডেল ডেটা ছাড়া UP/DOWN সংকেত দেখানো হবে না।",12f,Color.rgb(246,198,106),false))},margin(0,8,0,14))
        page.addView(sectionTitle("প্রথমবারের সেটআপ"))
        val capture = Button(this).apply {
            text = "১ · Pocket Option স্ক্রিন সংযুক্ত করো"; isAllCaps = false
            setOnClickListener { val mgr=getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager; startActivityForResult(mgr.createScreenCaptureIntent(),requestCapture) }
        }
        val floating = Button(this).apply {
            text = "২ · ভাসমান AI বাটন চালু করো"; isAllCaps = false
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) {
                    waitingForOverlayPermission = true
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    } catch (e: Exception) {
                        waitingForOverlayPermission = false
                        status.text = "সেটিংস খোলা যায়নি: " + (e.message ?: "অনুমতি সেটিংস খুঁজে পাওয়া যায়নি")
                    }
                } else {
                    startFloatingControls()
                }
            }
        }
        val stopCapture = Button(this).apply {
            text = "স্ক্রিন সংযোগ বন্ধ করো"; isAllCaps = false
            setOnClickListener { stopService(Intent(this@MainActivity,ScreenCaptureService::class.java)); CaptureState.analysisEnabled=false; status.text="স্ক্রিন শেয়ারিং বন্ধ" }
        }
        page.addView(capture,margin(0,8,0,4)); page.addView(floating,margin(0,4,0,4)); page.addView(stopCapture,margin(0,4,0,12))
        page.addView(text("ব্যবহার: Pocket Option-এর চার্ট স্ক্রিনে রেখে স্ক্রিন সংযোগ চালু করো, তারপর ভাসমান START চাপো। অ্যাপটি দৃশ্যমান চার্টের ক্যান্ডেল ফ্রেম ধরে শনাক্ত করার চেষ্টা করবে; চার্ট বদলালে নতুন দৃশ্যমান মার্কেট পর্যবেক্ষণ হবে। এটি সব মার্কেট একসঙ্গে পড়ে না এবং এখনো নির্ভুল OHLC/পূর্বাভাস বা সঠিক-ভুলের ট্র্যাকিং নয়।",12f,Color.rgb(143,164,190),false))
        setContentView(scroll)
    }

    private fun sectionTitle(s:String)=text(s,12f,Color.rgb(143,164,190),true)
    private fun text(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.create("sans-serif",Typeface.BOLD)}
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    private fun card(color:Int=Color.rgb(20,33,52))=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(14),dp(13),dp(14),dp(13));background=GradientDrawable().apply{setColor(color);cornerRadius=dp(17).toFloat()}}
    private fun pill(label:String,bg:Int,fg:Int)=TextView(this).apply{text=label;textSize=10f;typeface=Typeface.DEFAULT_BOLD;setTextColor(fg);setPadding(dp(10),dp(7),dp(10),dp(7));background=GradientDrawable().apply{setColor(bg);cornerRadius=dp(30).toFloat()}}
    private fun statCard(label:String,value:TextView)=card().apply{addView(text(label,11f,Color.rgb(143,164,190),false));addView(value)}
    private fun margin(l:Int,t:Int,r:Int,b:Int)=LinearLayout.LayoutParams(-1,-2).apply{setMargins(dp(l),dp(t),dp(r),dp(b))}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    override fun onResume(){
        super.onResume()
        if (waitingForOverlayPermission) {
            waitingForOverlayPermission = false
            if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                startFloatingControls()
                status.text = "ভাসমান বাটনের অনুমতি পাওয়া গেছে"
            } else {
                status.text = "ভাসমান বাটনের অনুমতি বন্ধ আছে · Settings থেকে Allow করো"
            }
        }
        ui.removeCallbacks(refresh);ui.post(refresh)
    }

    private fun startFloatingControls() {
        try {
            startService(Intent(this, FloatingControlService::class.java))
            status.text = "ভাসমান AI বাটন চালু হয়েছে"
        } catch (e: Exception) {
            status.text = "ভাসমান বাটন চালু হয়নি: " + (e.message ?: "অজানা সমস্যা")
        }
    }
    override fun onPause(){ui.removeCallbacks(refresh);super.onPause()}
    override fun onDestroy(){ui.removeCallbacks(refresh);super.onDestroy()}

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==requestCapture && resultCode==RESULT_OK && data!=null){
            val svc=Intent(this,ScreenCaptureService::class.java).apply{putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,resultCode);putExtra(ScreenCaptureService.EXTRA_RESULT_DATA,data)}
            if(Build.VERSION.SDK_INT>=26)startForegroundService(svc) else startService(svc)
            status.text="স্ক্রিন অনুমোদিত হয়েছে; ক্যাপচার চালু হচ্ছে"
        } else if(requestCode==requestCapture) status.text="স্ক্রিন অনুমতি দেওয়া হয়নি"
    }
}