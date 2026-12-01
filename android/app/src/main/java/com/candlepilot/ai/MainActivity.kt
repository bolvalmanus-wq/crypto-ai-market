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
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val service = Intent(this, OverlayService::class.java).apply {
                putExtra(OverlayService.EXTRA_CODE, result.resultCode)
                putExtra(OverlayService.EXTRA_DATA, result.data)
            }
            startForegroundService(service)
            finish()
        }
    }

    private val overlayLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(this)) requestCapture()
        else showOverlayDeniedMessage()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("CandlePilot AI", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("Pocket Option-এর ওপর একটি মাত্র ভাসমান সিগন্যাল বাটন।")
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = { startOverlaySetup() }, modifier = Modifier.fillMaxWidth()) {
                            Text("ভাসমান বাটন চালু করুন")
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "প্রথমবার Android Settings-এ “Display over other apps” অনুমতি দিন। " +
                                "এরপর প্রতিবার স্ক্রিন বিশ্লেষণ শুরু করার সময় Android-এর Screen Capture সম্মতি চাইবে। " +
                                "এটি Android-এর নিরাপত্তা নিয়ম; অ্যাপ এটি এড়িয়ে যেতে বা স্থায়ীভাবে অনুমতি রাখতে পারে না.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "যাচাইকৃত ক্যান্ডেল ডেটা যুক্ত না হওয়া পর্যন্ত বাটনে WAIT থাকবে।",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    private fun startOverlaySetup() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayLauncher.launch(intent)
        } else requestCapture()
    }

    private fun showOverlayDeniedMessage() {
        android.widget.Toast.makeText(
            this,
            "CandlePilot দেখাতে Settings থেকে “Display over other apps” চালু করুন।",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }

    private fun requestCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}
