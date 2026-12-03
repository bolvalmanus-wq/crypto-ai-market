package ai.candlemind.helper

import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.Executors

/** HTTPS transport for diagnostics. OCR-only payloads are intentionally non-directional. */
object HelperApi {
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var lastSendMs = 0L

    fun sendOcr(context: Context, timerSeconds: Int, ocrText: String) {
        val now = System.currentTimeMillis()
        if (now - lastSendMs < 5_000) return
        val base = context.getSharedPreferences("candlemind", Context.MODE_PRIVATE)
            .getString("web_base_url", "")?.trim().orEmpty().trimEnd('/')
        if (!base.startsWith("https://")) {
            broadcast(context, "WAIT", "WEB_URL_NOT_CONFIGURED", false)
            return
        }
        lastSendMs = now
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("$base/api/candlemind/helper")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Cache-Control", "no-store")
                }
                val payload = JSONObject()
                    .put("kind", "ocr_timer")
                    .put("capturedAt", Instant.now().toString())
                    .put("timerSeconds", if (timerSeconds in 0..60) timerSeconds else JSONObject.NULL)
                    .put("text", ocrText.take(500))
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val response = JSONObject(body)
                val decision = response.optString("decision", "WAIT")
                val reason = response.optString("reason", "INVALID_SERVER_RESPONSE")
                broadcast(context, if (decision == "BUY" || decision == "SELL") decision else "WAIT", reason, code in 200..299)
            } catch (_: Exception) {
                broadcast(context, "WAIT", "WEB_CONNECTION_ERROR", false)
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun broadcast(context: Context, decision: String, reason: String, connected: Boolean) {
        context.sendBroadcast(Intent(ACTION_RESULT).setPackage(context.packageName)
            .putExtra(EXTRA_DECISION, decision)
            .putExtra(EXTRA_REASON, reason)
            .putExtra(EXTRA_CONNECTED, connected))
    }

    const val ACTION_RESULT = "ai.candlemind.helper.ANALYSIS_RESULT"
    const val EXTRA_DECISION = "decision"
    const val EXTRA_REASON = "reason"
    const val EXTRA_CONNECTED = "connected"
}
