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
    val pending: Int = 0,
    val draw: Int = 0
) {
    val accuracy: Int
        get() = if (correct + wrong == 0) 0 else (correct * 100.0 / (correct + wrong)).toInt()
}

data class SignalRecord(
    val id: Long,
    val date: String,
    val time: String,
    val direction: String,
    val instrument: String,
    val timeframe: String,
    val confidenceChecks: Int,
    val estimatedPrice: Double,
    val stakeUsd: Double,
    val outcome: String
)

/** On-device journal. Outcomes are never inferred from a forecast; user confirms them. */
class SignalStatsStore(context: Context) {
    private val prefs = context.getSharedPreferences("candlepilot_signal_stats", Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun recordSignal(
        direction: String,
        instrument: String = "Unknown",
        timeframe: String = "M1",
        confidenceChecks: Int = 0,
        estimatedPrice: Double = 0.0,
        stakeUsd: Double = 0.0
    ) {
        if (direction != "UP" && direction != "DOWN") return
        val now = Date()
        val rows = readRows()
        rows.put(JSONObject().apply {
            put("id", now.time)
            put("date", dateFormat.format(now))
            put("time", timeFormat.format(now))
            put("timestamp", now.time)
            put("direction", direction)
            put("instrument", instrument)
            put("timeframe", timeframe)
            put("confidenceChecks", confidenceChecks.coerceIn(0, 10))
            put("estimatedPrice", estimatedPrice)
            put("stakeUsd", stakeUsd.coerceAtLeast(0.0))
            put("outcome", "PENDING")
        })
        prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
    }

    @Synchronized
    fun markLatestPending(outcome: String): Boolean {
        if (outcome !in setOf("CORRECT", "WRONG", "DRAW")) return false
        val rows = readRows()
        val today = dateFormat.format(Date())
        for (i in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("date") == today && row.optString("outcome") == "PENDING") {
                row.put("outcome", outcome)
                prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
                return true
            }
        }
        return false
    }

    @Synchronized
    fun today(): DailyStats {
        val today = dateFormat.format(Date())
        val rows = readRows()
        var decisions = 0
        var correct = 0
        var wrong = 0
        var pending = 0
        var draw = 0
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("date") != today) continue
            decisions++
            when (row.optString("outcome")) {
                "CORRECT" -> correct++
                "WRONG" -> wrong++
                "DRAW" -> draw++
                else -> pending++
            }
        }
        return DailyStats(decisions, correct, wrong, pending, draw)
    }

    @Synchronized
    fun history(limit: Int = 100): List<SignalRecord> {
        val rows = readRows()
        val result = ArrayList<SignalRecord>()
        for (i in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(i) ?: continue
            result.add(SignalRecord(
                id = row.optLong("id", row.optLong("timestamp")),
                date = row.optString("date"),
                time = row.optString("time"),
                direction = row.optString("direction"),
                instrument = row.optString("instrument", "Unknown"),
                timeframe = row.optString("timeframe", "M1"),
                confidenceChecks = row.optInt("confidenceChecks"),
                estimatedPrice = row.optDouble("estimatedPrice"),
                stakeUsd = row.optDouble("stakeUsd"),
                outcome = row.optString("outcome", "PENDING")
            ))
            if (result.size >= limit) break
        }
        return result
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
