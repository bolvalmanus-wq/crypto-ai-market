package com.candlepilot.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MIN_ADAPTIVE_SAMPLE = 30

data class DailyStats(
    val decisions: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    val pending: Int = 0,
    val draw: Int = 0
) {
    val accuracy: Int
        get() = if (correct + wrong == 0) 0 else (correct * 100.0 / (correct + wrong)).toInt()
    val resolved: Int get() = correct + wrong + draw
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

data class AdaptivePerformance(
    val instrument: String,
    val timeframe: String,
    val direction: String,
    val resolved: Int,
    val correct: Int,
    val wrong: Int
) {
    val accuracy: Int get() = if (resolved == 0) 0 else correct * 100 / resolved
    /** Evidence is deliberately withheld for small samples. */
    val isMature: Boolean get() = resolved >= MIN_ADAPTIVE_SAMPLE
}

/** On-device signal journal. Outcomes are never inferred from a forecast. */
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
            put("instrument", instrument.trim().ifBlank { "Unknown" })
            put("timeframe", timeframe)
            put("confidenceChecks", confidenceChecks.coerceIn(0, 10))
            put("estimatedPrice", estimatedPrice.takeIf { it.isFinite() } ?: 0.0)
            put("stakeUsd", stakeUsd.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0)
            put("outcome", "PENDING")
        })
        // Bound local storage; newest 5,000 signals are retained.
        while (rows.length() > MAX_ROWS) rows.remove(0)
        prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
    }

    @Synchronized
    fun markLatestPending(outcome: String): Boolean {
        if (outcome !in setOf("CORRECT", "WRONG", "DRAW")) return false
        val rows = readRows()
        for (i in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("outcome") == "PENDING") {
                row.put("outcome", outcome)
                prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
                return true
            }
        }
        return false
    }

    @Synchronized fun today(): DailyStats = statsSince(startOfDay())
    @Synchronized fun thisWeek(): DailyStats = statsSince(startOfWeek())
    @Synchronized fun thisMonth(): DailyStats = statsSince(startOfMonth())
    @Synchronized fun pendingCount(): Int {
        val rows = readRows()
        var count = 0
        for (i in 0 until rows.length()) if (rows.optJSONObject(i)?.optString("outcome") == "PENDING") count++
        return count
    }

    @Synchronized
    fun adaptivePerformance(): List<AdaptivePerformance> {
        val groups = linkedMapOf<String, MutableList<Int>>()
        val rows = readRows()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val outcome = row.optString("outcome")
            if (outcome != "CORRECT" && outcome != "WRONG") continue
            val instrument = row.optString("instrument", "Unknown")
            val timeframe = row.optString("timeframe", "M1")
            val direction = row.optString("direction")
            val key = "$instrument\u0000$timeframe\u0000$direction"
            val counts = groups.getOrPut(key) { mutableListOf(0, 0) }
            counts[0]++
            if (outcome == "CORRECT") counts[1]++
        }
        return groups.map { (key, counts) ->
            val parts = key.split('\u0000')
            AdaptivePerformance(parts[0], parts[1], parts[2], counts[0], counts[1], counts[0] - counts[1])
        }.sortedWith(compareByDescending<AdaptivePerformance> { it.resolved }.thenBy { it.instrument })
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

    private fun statsSince(startMillis: Long): DailyStats {
        val rows = readRows()
        var decisions = 0; var correct = 0; var wrong = 0; var pending = 0; var draw = 0
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optLong("timestamp", 0L) < startMillis) continue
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

    private fun calendarStart(field: Int, amount: Int = 0): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = System.currentTimeMillis()
        calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
        if (field == Calendar.DAY_OF_WEEK) {
            val offset = (calendar.get(Calendar.DAY_OF_WEEK) - calendar.firstDayOfWeek + 7) % 7
            calendar.add(Calendar.DAY_OF_YEAR, -offset)
        } else if (field == Calendar.DAY_OF_MONTH) {
            calendar.set(Calendar.DAY_OF_MONTH, 1)
        } else {
            calendar.add(field, amount)
        }
        return calendar.timeInMillis
    }
    private fun startOfDay() = calendarStart(Calendar.DAY_OF_YEAR, 0)
    private fun startOfWeek() = calendarStart(Calendar.DAY_OF_WEEK)
    private fun startOfMonth() = calendarStart(Calendar.DAY_OF_MONTH)

    private fun readRows(): JSONArray = try {
        JSONArray(prefs.getString(KEY_ROWS, "[]") ?: "[]")
    } catch (_: Exception) { JSONArray() }

    companion object {
        private const val KEY_ROWS = "signal_rows"
        private const val MAX_ROWS = 5_000
    }
}
