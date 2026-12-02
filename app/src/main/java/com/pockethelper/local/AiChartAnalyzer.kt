package com.pockethelper.local

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import android.os.SystemClock

object AiChartAnalyzer {
    private const val ENDPOINT = "https://crypto-ai-market-worker.bolvalmanus.workers.dev/pocket-option/analyze-image"

    fun analyze(bitmap: Bitmap, marketMode: String): ChartResult {
        val analysisStartedAt = SystemClock.elapsedRealtime()
        val scaled = Bitmap.createScaledBitmap(bitmap,
            if (bitmap.width > 1280) 1280 else bitmap.width,
            if (bitmap.width > 1280) (bitmap.height * 1280f / bitmap.width).toInt() else bitmap.height,
            true)
        val bytes = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, bytes)
        if (scaled !== bitmap) scaled.recycle()
        val encoded = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 35000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val payload = JSONObject()
                .put("market", marketMode)
                .put("image", "data:image/jpeg;base64,$encoded")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            if (status !in 200..299) {
                val message = JSONObject(response).optString("error", "AI সার্ভারে সংযোগ হয়নি")
                return ChartResult("WAIT", 0, 0, 50.0, 0.0, 0.0, "অজানা", message)
            }
            val result = JSONObject(response)
            val signal = result.optString("decision", "WAIT").uppercase()
                .takeIf { it in listOf("CALL", "PUT", "WAIT") } ?: "WAIT"
            val confidence = when (result.optString("confidence", "LOW").uppercase()) {
                "HIGH" -> 3
                "MEDIUM" -> 2
                else -> 1
            }
            val rationale = result.optString("rationale", "স্পষ্ট দিক পাওয়া যায়নি।")
            val invalidation = result.optString("invalidation", "")
            val evidence = result.optString("visible_evidence", "")
            val elapsedSeconds = (SystemClock.elapsedRealtime() - analysisStartedAt) / 1000.0
            val note = buildList {
                add("AI উত্তর পেতে সময়: ${"%.1f".format(java.util.Locale.US, elapsedSeconds)} সেকেন্ড")
                add("AI-এর কারণ: $rationale")
                if (evidence.isNotBlank()) add("স্ক্রিনে দেখা প্রমাণ: $evidence")
                if (invalidation.isNotBlank()) add("যে অবস্থায় সিগন্যাল বাতিল: $invalidation")
            }.joinToString("\n")
            return ChartResult(signal, confidence,
                0, 0.0, 0.0, 0.0, result.optString("trend", "অজানা"), note)
        } finally {
            connection.disconnect()
            bytes.close()
        }
    }
}
