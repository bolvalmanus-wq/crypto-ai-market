package com.candlepilot.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private lateinit var statsStore: SignalStatsStore

    private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val service = Intent(this, OverlayService::class.java).apply {
                putExtra(OverlayService.EXTRA_CODE, result.resultCode)
                putExtra(OverlayService.EXTRA_DATA, result.data)
            }
            startForegroundService(service)
            finish()
        } else {
            android.widget.Toast.makeText(this, "স্ক্রিন ক্যাপচার অনুমতি না দিলে ভাসমান বাটন চালু হবে না।", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private val overlayLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(this)) requestCapture()
        else showOverlayDeniedMessage()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statsStore = SignalStatsStore(this)
        setContent {
            val stats = remember { mutableStateOf(statsStore.today()) }
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("CandlePilot AI", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("Pocket Option-এর ওপর একটি মাত্র ভাসমান সিগন্যাল বাটন।")
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { startOverlaySetup() }, modifier = Modifier.fillMaxWidth()) {
                            Text("ভাসমান বাটন চালু করুন")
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
                                else android.widget.Toast.makeText(this@MainActivity, "আজকের কোনো অপেক্ষমাণ সিদ্ধান্ত নেই।", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            enabled = stats.value.pending > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("সর্বশেষ সিদ্ধান্ত সঠিক হিসেবে চিহ্নিত করুন") }
                        OutlinedButton(
                            onClick = {
                                if (statsStore.markLatestPending(false)) stats.value = statsStore.today()
                                else android.widget.Toast.makeText(this@MainActivity, "আজকের কোনো অপেক্ষমাণ সিদ্ধান্ত নেই।", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            enabled = stats.value.pending > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("সর্বশেষ সিদ্ধান্ত ভুল হিসেবে চিহ্নিত করুন") }
                        TextButton(onClick = { stats.value = statsStore.today() }) { Text("হিসাব রিফ্রেশ করুন") }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "গুরুত্বপূর্ণ: এখনো যাচাইকৃত Pocket Option/OTC ক্যান্ডেল ডেটা সংযুক্ত নেই। তাই লাইভ UP/DOWN সিদ্ধান্ত তৈরি হচ্ছে না এবং রিপোর্টে কোনো ভুয়া সংখ্যা দেখানো হবে না। ডেটা সংযোগ হলে প্রতিটি UP/DOWN সিদ্ধান্ত স্বয়ংক্রিয়ভাবে এখানে জমা হবে; ফল নিশ্চিত হলে সঠিক/ভুল হিসেবে চিহ্নিত করুন। WAIT সিদ্ধান্ত মোট সিদ্ধান্তের মধ্যে গণনা হবে না।",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "প্রথমবার Android Settings-এ “Display over other apps” অনুমতি দিন। এরপর প্রতিবার স্ক্রিন বিশ্লেষণ শুরু করার সময় Android-এর Screen Capture সম্মতি চাইবে। এটি Android-এর নিরাপত্তা নিয়ম; অ্যাপ এটি এড়িয়ে যেতে বা স্থায়ীভাবে অনুমতি রাখতে পারে না.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun StatLine(label: String, value: Int) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
    }

    private fun startOverlaySetup() {
        if (Settings.canDrawOverlays(this)) {
            requestCapture()
            return
        }

        // Android 15 and some OEM settings apps may not open the package-specific route.
        val appSpecific = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            overlayLauncher.launch(appSpecific)
        } catch (_: Exception) {
            try {
                overlayLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                    android.widget.Toast.makeText(
                        this,
                        "App info থেকে Special app access > Display over other apps > CandlePilot AI চালু করুন। তারপর অ্যাপে ফিরে আবার বোতাম চাপুন।",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } catch (_: Exception) {
                    showOverlayDeniedMessage()
                }
            }
        }
    }

    private fun showOverlayDeniedMessage() {
        android.widget.Toast.makeText(
            this,
            "CandlePilot দেখাতে Settings > Apps > Special app access > Display over other apps > CandlePilot AI > Allow চালু করুন।",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }

    private fun requestCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}
