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
            val history = remember { mutableStateOf(statsStore.history()) }
            val weekStats = remember { mutableStateOf(statsStore.thisWeek()) }
            val monthStats = remember { mutableStateOf(statsStore.thisMonth()) }
            val adaptive = remember { mutableStateOf(statsStore.adaptivePerformance()) }
            val pendingCount = remember { mutableIntStateOf(statsStore.pendingCount()) }
            val prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE)
            val instrument = remember { mutableStateOf(prefs.getString(OverlayService.KEY_INSTRUMENT, "Unknown") ?: "Unknown") }
            val stakeUsd = remember { mutableStateOf(prefs.getString(OverlayService.KEY_STAKE_USD, "0") ?: "0") }
            val scanStatus = remember { mutableStateOf("LOW DATA") }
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
                    scanStatus.value = if (!fresh || !recognized || candleCount < 3) {
                        "LOW DATA"
                    } else when (direction) {
                        "UP" -> if (reason.startsWith("LOW CONFIDENCE") || reason.startsWith("প্রাথমিক দিক")) "LOW CONFIDENCE ↑" else "LONG ↑"
                        "DOWN" -> if (reason.startsWith("LOW CONFIDENCE") || reason.startsWith("প্রাথমিক দিক")) "LOW CONFIDENCE ↓" else "SHORT ↓"
                        else -> if (direction == "WAIT") "LOW DATA" else "LOW CONFIDENCE"
                    }
                    scanDetail.value = if (fresh && recognized && candleCount >= 3) {
                        (if (timeframe.value == 120_000L) "M2" else "M1") + " • " + candleCount + " candles • " + reason.substringBefore("(").take(38)
                    } else {
                        "চার্ট/স্ক্রিন ক্যাপচার পরীক্ষা করুন"
                    }
                    kotlinx.coroutines.delay(1_000L)
                }
            }
            MaterialTheme {
                if (pipMode) {
                    Surface(
                        Modifier.fillMaxSize(),
                        color = Color(0xFF101B2A),
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("CANDLEPILOT AI", color = Color(0xFF91A8C2),
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                TextButton(
                                    onClick = {
                                        getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE).edit()
                                            .putLong(OverlayService.KEY_MANUAL_ANALYZE, System.currentTimeMillis()).apply()
                                    },
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp),
                                    shape = RoundedCornerShape(50)
                                ) { Text("SCAN", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                            }
                            Text(
                                scanStatus.value,
                                color = when {
                                    scanStatus.value.startsWith("LONG") -> Color(0xFF35D07F)
                                    scanStatus.value.startsWith("SHORT") -> Color(0xFFFF655F)
                                    else -> Color(0xFFFFC45C)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            Text(scanDetail.value, color = Color(0xFFB8C7D8),
                                style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
                            OutlinedButton(onClick = { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) { Text("ফ্লোটিং AI বাটন চালু করতে Accessibility Settings") }
                            Button(onClick = { requestCapture() }, modifier = Modifier.fillMaxWidth()) { Text("ভাসমান উইন্ডো চালু করুন") }
                            Spacer(Modifier.height(24.dp))
                            Text("বিশ্লেষণ ও ট্রেড রেকর্ড", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = instrument.value,
                                onValueChange = { instrument.value = it; prefs.edit().putString(OverlayService.KEY_INSTRUMENT, it).apply() },
                                label = { Text("অ্যাসেট / পেয়ার (যেমন EUR/USD OTC)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = stakeUsd.value,
                                onValueChange = { value -> if (value.isEmpty() || value.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) { stakeUsd.value = value; prefs.edit().putString(OverlayService.KEY_STAKE_USD, value).apply() } },
                                label = { Text("প্রতি ট্রেডের পরিমাণ (USD)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("আজকের পারফরম্যান্স", style = MaterialTheme.typography.titleMedium)
                            StatLine("মোট সিদ্ধান্ত", stats.value.decisions)
                            StatLine("সঠিক", stats.value.correct)
                            StatLine("ভুল", stats.value.wrong)
                            StatLine("ড্র", stats.value.draw)
                            StatLine("ফলাফল অপেক্ষমাণ", stats.value.pending)
                            StatLine("সঠিকতার হার", "${stats.value.accuracy}%")
                            Spacer(Modifier.height(8.dp))
                            Text("এই সপ্তাহ", style = MaterialTheme.typography.titleMedium)
                            StatLine("সিদ্ধান্ত", weekStats.value.decisions)
                            StatLine("সঠিক / ভুল / ড্র", "${weekStats.value.correct} / ${weekStats.value.wrong} / ${weekStats.value.draw}")
                            StatLine("সঠিকতার হার", "${weekStats.value.accuracy}%")
                            Text("এই মাস", style = MaterialTheme.typography.titleMedium)
                            StatLine("সিদ্ধান্ত", monthStats.value.decisions)
                            StatLine("সঠিক / ভুল / ড্র", "${monthStats.value.correct} / ${monthStats.value.wrong} / ${monthStats.value.draw}")
                            StatLine("সঠিকতার হার", "${monthStats.value.accuracy}%")
                            Spacer(Modifier.height(8.dp))
                            Text("সর্বশেষ অপেক্ষমাণ সিগন্যালের ফলাফল নিশ্চিত করুন:", style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { if (statsStore.markLatestPending("CORRECT")) { stats.value = statsStore.today(); history.value = statsStore.history(); weekStats.value = statsStore.thisWeek(); monthStats.value = statsStore.thisMonth(); adaptive.value = statsStore.adaptivePerformance(); pendingCount.intValue = statsStore.pendingCount() } }, enabled = pendingCount.intValue > 0, modifier = Modifier.weight(1f)) { Text("সঠিক") }
                                OutlinedButton(onClick = { if (statsStore.markLatestPending("WRONG")) { stats.value = statsStore.today(); history.value = statsStore.history(); weekStats.value = statsStore.thisWeek(); monthStats.value = statsStore.thisMonth(); adaptive.value = statsStore.adaptivePerformance(); pendingCount.intValue = statsStore.pendingCount() } }, enabled = pendingCount.intValue > 0, modifier = Modifier.weight(1f)) { Text("ভুল") }
                                OutlinedButton(onClick = { if (statsStore.markLatestPending("DRAW")) { stats.value = statsStore.today(); history.value = statsStore.history(); weekStats.value = statsStore.thisWeek(); monthStats.value = statsStore.thisMonth(); adaptive.value = statsStore.adaptivePerformance() } }, enabled = pendingCount.intValue > 0, modifier = Modifier.weight(1f)) { Text("ড্র") }
                            }
                            TextButton(onClick = { stats.value = statsStore.today(); history.value = statsStore.history(); weekStats.value = statsStore.thisWeek(); monthStats.value = statsStore.thisMonth(); adaptive.value = statsStore.adaptivePerformance(); pendingCount.intValue = statsStore.pendingCount() }) { Text("রেকর্ড রিফ্রেশ করুন") }
                            Spacer(Modifier.height(12.dp))
                            Text("ঐতিহাসিক পারফরম্যান্স (Adaptive Review)", style = MaterialTheme.typography.titleMedium)
                            Text("প্রতি অ্যাসেট/টাইমফ্রেম/দিকের অন্তত ৩০টি নিশ্চিত ফল না হওয়া পর্যন্ত নমুনা অপর্যাপ্ত দেখানো হবে। এটি পরিসংখ্যানভিত্তিক পর্যালোচনা; স্বয়ংক্রিয়ভাবে কৌশল বা মডেল বদলায় না।", style = MaterialTheme.typography.bodySmall)
                            adaptive.value.take(12).forEach { item ->
                                HorizontalDivider()
                                Text("${item.instrument} • ${item.timeframe} • ${item.direction}", style = MaterialTheme.typography.labelMedium)
                                Text(if (item.isMature) "${item.resolved} ফল • ${item.accuracy}% সঠিক" else "${item.resolved}/30 ফল • নমুনা অপর্যাপ্ত", style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("সাম্প্রতিক সিদ্ধান্ত", style = MaterialTheme.typography.titleMedium)
                            history.value.take(20).forEach { row ->
                                HorizontalDivider()
                                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text("${row.date} ${row.time}  •  ${row.instrument}  •  ${row.timeframe}", style = MaterialTheme.typography.labelSmall)
                                    Text("${row.direction}  •  checks ${row.confidenceChecks}/10  •  stake $ ${row.stakeUsd}  •  ${row.outcome}", style = MaterialTheme.typography.bodySmall)
                                    if (row.estimatedPrice > 0.0) Text("স্ক্রিন-পিক্সেল আনুমানিক মূল্য: ${row.estimatedPrice}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Text("চার্টের দৃশ্যমান পিক্সেল থেকে আনুমানিক ক্যান্ডেল তৈরি করে EMA, RSI, MACD, Bollinger Bands, ADX/DMI, ATR, Stochastic ও ক্যান্ডেল প্যাটার্ন বিশ্লেষণ করা হয়। ৩টির কম ক্যান্ডেল বা স্ক্যান ব্যর্থ হলে LOW DATA দেখাবে; ৩–২৯টি দৃশ্যমান ক্যান্ডেলে কেবল LOW CONFIDENCE price-action bias দেখাবে। সিগন্যাল পরীক্ষামূলক; এটি আসল OHLC/OTC ডেটা নয় এবং নির্ভুলতার নিশ্চয়তা দেয় না।", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(14.dp))
                            Text("সবসময় চালু রাখার জন্য HONOR Settings → Apps → App launch → CandlePilot AI → Manage manually চালু করে Auto-launch, Secondary launch এবং Run in background অন করুন। Battery optimization-এ CandlePilot AI-কে Don't optimize/Unrestricted দিন (যদি অপশন থাকে)। Recent Apps-এ অ্যাপ Lock করুন।", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                            Text("Android Picture-in-Picture ব্যবহার করা হয়। স্থায়ী notification চলমান সার্ভিসের অবস্থা দেখায়। Android/ফোনের সিস্টেম স্ক্রিন-ক্যাপচার বন্ধ করলে অ্যাপে ফিরে আবার Screen Capture অনুমতি দিতে হবে; এটি নিরাপত্তাজনিত সিস্টেম সীমা।", style = MaterialTheme.typography.bodySmall)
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
    private fun StatLine(label: String, value: Any) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
    }

    private fun enterFloatingWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val params = PictureInPictureParams.Builder().setAspectRatio(Rational(239, 100)).build()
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
