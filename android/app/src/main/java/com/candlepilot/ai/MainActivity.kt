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
                android.widget.Toast.makeText(
                    this,
                    "স্ক্রিন ক্যাপচার অনুমতি না দিলে CandlePilot চালু হবে না।",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pipMode = isInPictureInPictureMode
        statsStore = SignalStatsStore(this)
        setContent {
            val stats = remember { mutableStateOf(statsStore.today()) }
            MaterialTheme {
                if (pipMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color(0xFF142334),
                        shape = RoundedCornerShape(32.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "WAIT  •  CandlePilot AI",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                } else {
                    Surface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("CandlePilot AI", style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(8.dp))
                            Text("Pocket Option-এর ওপর একটি ছোট ভাসমান মিনি-উইন্ডো।")
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { requestCapture() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ভাসমান উইন্ডো চালু করুন")
                            }

                            Spacer(Modifier.height(24.dp))
                            Text("আজকের সিগন্যাল রিপোর্ট", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(12.dp))
                            StatLine("মোট সিদ্ধান্ত (UP/DOWN)", stats.value.decisions)
                            StatLine("সঠিক", stats.value.correct)
                            StatLine("ভুল", stats.value.wrong)
                            StatLine("ফলাফল অপেক্ষমাণ", stats.value.pending)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (statsStore.markLatestPending(true)) stats.value = statsStore.today()
                                    else android.widget.Toast.makeText(
                                        this@MainActivity,
                                        "আজকের কোনো অপেক্ষমাণ সিদ্ধান্ত নেই।",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                enabled = stats.value.pending > 0,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("সর্বশেষ সিদ্ধান্ত সঠিক হিসেবে চিহ্নিত করুন") }
                            OutlinedButton(
                                onClick = {
                                    if (statsStore.markLatestPending(false)) stats.value = statsStore.today()
                                    else android.widget.Toast.makeText(
                                        this@MainActivity,
                                        "আজকের কোনো অপেক্ষমাণ সিদ্ধান্ত নেই।",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                enabled = stats.value.pending > 0,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("সর্বশেষ সিদ্ধান্ত ভুল হিসেবে চিহ্নিত করুন") }
                            TextButton(onClick = { stats.value = statsStore.today() }) {
                                Text("হিসাব রিফ্রেশ করুন")
                            }

                            Spacer(Modifier.height(18.dp))
                            Text(
                                "গুরুত্বপূর্ণ: এখনো যাচাইকৃত Pocket Option/OTC ক্যান্ডেল ডেটা সংযুক্ত নেই। " +
                                    "তাই লাইভ UP/DOWN সিদ্ধান্ত তৈরি হচ্ছে না; ভাসমান উইন্ডোতে WAIT দেখাবে। " +
                                    "রিপোর্টে কোনো ভুয়া সংখ্যা দেখানো হবে না।",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "এই সংস্করণে Android-এর Picture-in-Picture মিনি-উইন্ডো ব্যবহার করা হয়েছে। " +
                                    "তাই Display over other apps অনুমতি লাগবে না। চালু করার সময় Android-এর " +
                                    "Screen Capture অনুমতি দিতে হবে; এটি প্রতিবার ব্যবহার শুরুর সময় সিস্টেম চাইতে পারে।",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    @Composable
    private fun StatLine(label: String, value: Int) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
    }

    private fun enterFloatingWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(2, 1))
                    .build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {
                android.widget.Toast.makeText(
                    this,
                    "এই ফোনে Picture-in-Picture চালু করা যায়নি। ফোনের Picture-in-Picture সেটিংস পরীক্ষা করুন।",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun requestCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}
