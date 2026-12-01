package com.candlepilot.ai

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private lateinit var statsStore: SignalStatsStore
    private var pipMode by mutableStateOf(false)

    private val captureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val service = Intent(this, OverlayService::class.java).apply {
                    putExtra(OverlayService.EXTRA_CODE, result.resultCode)
                    putExtra(OverlayService.EXTRA_DATA, result.data)
                }
                startForegroundService(service)
                enterFloatingWindow()
            } else {
                android.widget.Toast.makeText(this, "স্ক্রিন ক্যাপচার অনুমতি না দিলে CandlePilot চালু হবে না।", android.widget.Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pipMode = isInPictureInPictureMode
        statsStore = SignalStatsStore(this)
        setContent {
            val stats = remember { mutableStateOf(statsStore.today()) }
            val scanStatus = remember { mutableStateOf("WAIT • চার্ট স্ক্যানের অপেক্ষায়") }
            val scanDetail = remember { mutableStateOf("লাইভ সিগন্যাল যাচাই হয়নি") }
            val timeframe = remember {
                mutableStateOf(getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE)
                    .getLong(OverlayService.KEY_TIMEFRAME, OverlayService.DEFAULT_TIMEFRAME))
            }
            LaunchedEffect(pipMode) {
                while (pipMode) {
                    val prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE)
                    val capturedAt = prefs.getLong(OverlayService.KEY_CAPTURE_TIME, 0L)
                    val fresh = capturedAt > 0L && System.currentTimeMillis() - capturedAt < 5_000L
                    val recognized = prefs.getBoolean(OverlayService.KEY_CHART_LIKE, false)
                    val red = prefs.getInt(OverlayService.KEY_RED_COLUMNS, 0)
                    val green = prefs.getInt(OverlayService.KEY_GREEN_COLUMNS, 0)
                    val candleCount = prefs.getInt(OverlayService.KEY_CANDLE_COUNT, 0)
                    val direction = prefs.getString(OverlayService.KEY_SIGNAL_DIRECTION, "WAIT") ?: "WAIT"
                    val reason = prefs.getString(OverlayService.KEY_SIGNAL_REASON, "ডেটার অপেক্ষায়") ?: "ডেটার অপেক্ষায়"
                    scanStatus.value = if (!fresh || !recognized || candleCount < 80) {
                        "WAIT"
                    } else when (direction) {
                        "UP" -> "UP ↑"
                        "DOWN" -> "DOWN ↓"
                        else -> "WAIT"
                    }
                    scanDetail.value = if (fresh) {
                        "$candleCount candles • লাল $red / সবুজ $green • $reason"
                    } else {
                        "স্ক্রিন ক্যাপচার/চার্ট পরীক্ষা করুন"
                    }
                    kotlinx.coroutines.delay(1_000L)
                }
            }
            MaterialTheme {
                if (pipMode) {
                    Surface(Modifier.fillMaxSize(), color = Color(0xFF142334), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(scanStatus.value, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            Text(scanDetail.value, color = Color(0xFFB8C7D8), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                } else {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("CandlePilot AI", style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(8.dp))
                            Text("Pocket Option-এর ওপর একটি ছোট ভাসমান মিনি-উইন্ডো।")
                            Spacer(Modifier.height(18.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        timeframe.value = 60_000L
                                        getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE).edit()
                                            .putLong(OverlayService.KEY_TIMEFRAME, timeframe.value).apply()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (timeframe.value == 60_000L) "✓ 1 মিনিট" else "1 মিনিট") }
                                OutlinedButton(
                                    onClick = {
                                        timeframe.value = 120_000L
                                        getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE).edit()
                                            .putLong(OverlayService.KEY_TIMEFRAME, timeframe.value).apply()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (timeframe.value == 120_000L) "✓ 2 মিনিট" else "2 মিনিট") }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { requestCapture() }, modifier = Modifier.fillMaxWidth()) { Text("ভাসমান উইন্ডো চালু করুন") }
                            Spacer(Modifier.height(24.dp))
                            Text("আজকের সিগন্যাল রিপোর্ট", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(12.dp))
                            StatLine("মোট সিদ্ধান্ত (UP/DOWN)", stats.value.decisions)
                            StatLine("সঠিক", stats.value.correct)
                            StatLine("ভুল", stats.value.wrong)
                            StatLine("ফলাফল অপেক্ষমাণ", stats.value.pending)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { if (statsStore.markLatestPending(true)) stats.value = statsStore.today() }, enabled = stats.value.pending > 0, modifier = Modifier.fillMaxWidth()) { Text("সর্বশেষ সিদ্ধান্ত সঠিক হিসেবে চিহ্নিত করুন") }
                            OutlinedButton(onClick = { if (statsStore.markLatestPending(false)) stats.value = statsStore.today() }, enabled = stats.value.pending > 0, modifier = Modifier.fillMaxWidth()) { Text("সর্বশেষ সিদ্ধান্ত ভুল হিসেবে চিহ্নিত করুন") }
                            TextButton(onClick = { stats.value = statsStore.today() }) { Text("হিসাব রিফ্রেশ করুন") }
                            Spacer(Modifier.height(18.dp))
                            Text("EMA 9/21/50, RSI 14, MACD, Bollinger Bands, bullish/bearish engulfing, hammer ও shooting-star প্যাটার্ন ইঞ্জিনে যুক্ত। তবে Pocket Option স্ক্রিন থেকে নির্ভরযোগ্য OHLC ক্যান্ডেল এখনো শনাক্ত হয় না; তাই লাইভ সিগন্যালের বদলে WAIT দেখাবে।", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(14.dp))
                            Text("Android Picture-in-Picture ব্যবহার করা হয়। Screen Capture অনুমতি প্রতিবার চালুর সময় চাইতে পারে।", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    @Composable
    private fun StatLine(label: String, value: Int) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
    }

    private fun enterFloatingWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val params = PictureInPictureParams.Builder().setAspectRatio(Rational(23, 10)).build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "এই ফোনে Picture-in-Picture চালু করা যায়নি। ফোনের Picture-in-Picture সেটিংস পরীক্ষা করুন।", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun requestCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}
