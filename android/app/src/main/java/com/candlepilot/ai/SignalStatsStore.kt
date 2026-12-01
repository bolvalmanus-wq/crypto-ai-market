package com.candlepilot.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyStats(
    val decisions: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    val pending: Int = 0
)

/**
 * Local, on-device signal journal. Only UP/DOWN calls are decisions;
 * WAIT is deliberately excluded. Outcomes remain pending until confirmed.
 */
class SignalStatsStore(context: Context) {
    private val prefs = context.getSharedPreferences("candlepilot_signal_stats", Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Synchronized
    fun recordSignal(direction: String, instrument: String = "Unknown", timeframe: String = "Unknown") {
        if (direction != "UP" && direction != "DOWN") return
        val rows = readRows()
        rows.put(JSONObject().apply {
            put("date", dateFormat.format(Date()))
            put("timestamp", System.currentTimeMillis())
            put("direction", direction)
            put("instrument", instrument)
            put("timeframe", timeframe)
            put("outcome", "PENDING")
        })
        prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
    }

    @Synchronized
    fun markLatestPending(correct: Boolean): Boolean {
        val rows = readRows()
        val today = dateFormat.format(Date())
        for (i in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("date") == today && row.optString("outcome") == "PENDING") {
                row.put("outcome", if (correct) "CORRECT" else "WRONG")
                prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
                return true
            }
        }
        return false
    }

    @Synchronized
    fun today(): DailyStats {
        val today = dateFormat.format(Date())
        var decisions = 0
        var correct = 0
        var wrong = 0
        var pending = 0
        val rows = readRows()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("date") != today) continue
            decisions++
            when (row.optString("outcome")) {
                "CORRECT" -> correct++
                "WRONG" -> wrong++
                else -> pending++
            }
        }
        return DailyStats(decisions, correct, wrong, pending)
    }

    private fun readRows(): JSONArray = try {
        JSONArray(prefs.getString(KEY_ROWS, "[]") ?: "[]")
    } catch (_: Exception) {
        JSONArray()
    }

    companion object {
        private const val KEY_ROWS = "signal_rows"
    }
}
