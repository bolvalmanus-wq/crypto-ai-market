package ai.candlemind.helper

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.Executors

/** HTTPS transport. Directional decisions require calibrated OHLC and a server-validated response. */
object HelperApi {
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var lastOcrSendMs = 0L
    @Volatile private var lastOhlcSendMs = 0L

    fun sendOcr(context: Context, timerSeconds: Int, ocrText: String, diagnostic: String = "OCR_ONLY") {
        val now = System.currentTimeMillis()
        if (now - lastOcrSendMs < 15_000) return
        lastOcrSendMs = now
        val payload = JSONObject()
            .put("kind", "ocr_timer")
            .put("capturedAt", Instant.now().toString())
            .put("timerSeconds", if (timerSeconds in 0..60) timerSeconds else JSONObject.NULL)
            .put("text", ocrText.take(500))
            .put("diagnostic", diagnostic)
        send(context, payload, isOhlc = false)
    }

    fun sendOhlc(
        context: Context,
        capturedAtMs: Long,
        secondsToClose: Int,
        candles: List<Map<String, Any>>,
        confidence: Double
    ) {
        val candleArray = JSONArray()
        candles.forEach { candle ->
            candleArray.put(JSONObject()
                .put("timestamp", candle["timestamp"])
                .put("open", candle["open"])
                .put("high", candle["high"])
                .put("low", candle["low"])
                .put("close", candle["close"])
                .put("volume", candle["volume"] ?: 0))
        }
        val payload = JSONObject()
            .put("kind", "calibrated_ohlc")
            .put("chartCalibrated", true)
            .put("chartConfidence", confidence)
            .put("capturedAt", Instant.ofEpochMilli(capturedAtMs).toString())
            .put("timeframeSeconds", 60)
            .put("secondsToClose", secondsToClose)
            .put("candles", candleArray)
        send(context, payload, isOhlc = true)
    }

    private fun send(context: Context, payload: JSONObject, isOhlc: Boolean) {
        val now = System.currentTimeMillis()
        if (isOhlc) {
            if (now - lastOhlcSendMs < 5_000) return
            lastOhlcSendMs = now
        }
        val base = context.getSharedPreferences("candlemind", Context.MODE_PRIVATE)
            .getString("web_base_url", "")?.trim().orEmpty().trimEnd('/')
        if (!base.startsWith("https://")) {
            broadcast(context, "WAIT", "WEB_URL_NOT_CONFIGURED", false); return
        }
        lastSendMs = now
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$base/api/candlemind/helper").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Cache-Control", "no-store")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val response = JSONObject(body)
                val rawDecision = response.optString("decision", "WAIT")
                val validDirectional = code in 200..299 &&
                    response.optString("status") == "RESEARCH_SIGNAL" &&
                    response.optBoolean("chartDataReady", false) &&
                    (rawDecision == "BUY" || rawDecision == "SELL")
                val decision = if (validDirectional) rawDecision else "WAIT"
                val reason = response.optString("reason", "INVALID_SERVER_RESPONSE")
                broadcast(context, decision, reason, code in 200..299)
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
