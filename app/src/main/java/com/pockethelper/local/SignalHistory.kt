package com.pockethelper.local

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

object SignalHistory {
    private const val KEY = "signal_history_json"
    private const val LIMIT = 200

    @Synchronized
    fun recordPrediction(prefs: SharedPreferences, market: String, decision: String, confidence: Int, trend: String, rationale: String, timestamp: Long) {
        if (decision != "CALL" && decision != "PUT") return
        val rows = read(prefs)
        if ((0 until rows.length()).any { rows.optJSONObject(it)?.optLong("timestamp") == timestamp }) return
        rows.put(JSONObject().apply {
            put("timestamp", timestamp)
            put("market", market)
            put("decision", decision)
            put("confidence", confidence)
            put("trend", trend)
            put("rationale", rationale.take(500))
            put("outcome", "PENDING")
        })
        while (rows.length() > LIMIT) rows.remove(0)
        prefs.edit().putString(KEY, rows.toString()).apply()
    }

    @Synchronized
    fun settleMatured(prefs: SharedPreferences, win: Boolean, now: Long): Long? {
        val rows = read(prefs)
        val cutoff = now - 60_000L
        for (i in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(i) ?: continue
            val stamp = row.optLong("timestamp")
            if (stamp <= cutoff && row.optString("outcome") == "PENDING") {
                row.put("outcome", if (win) "CORRECT" else "WRONG")
                prefs.edit().putString(KEY, rows.toString()).apply()
                return stamp
            }
        }
        return null
    }

    fun summary(prefs: SharedPreferences): String {
        val rows = read(prefs)
        val out = StringBuilder("সিগন্যাল হিস্ট্রি (সর্বশেষ ১০টি)\n")
        for (market in listOf("Normal", "OTC")) {
            var correct = 0; var wrong = 0; var pending = 0
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("market") != market) continue
                when (row.optString("outcome")) {
                    "CORRECT" -> correct++
                    "WRONG" -> wrong++
                    else -> if (row.optString("outcome") == "PENDING") pending++
                }
            }
            val total = correct + wrong
            val pct = if (total == 0) "—" else "${(correct * 100 / total)}%"
            out.append("\n$market: সঠিক $correct • ভুল $wrong • অপেক্ষমাণ $pending • যাচাইকৃত নির্ভুলতা $pct")
        }
        out.append("\n")
        var shown = 0
        for (i in rows.length() - 1 downTo 0) {
            if (shown >= 10) break
            val row = rows.optJSONObject(i) ?: continue
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(row.optLong("timestamp")))
            val result = when (row.optString("outcome")) {
                "CORRECT" -> "সঠিক"; "WRONG" -> "ভুল"; else -> "ফল অপেক্ষমাণ"
            }
            out.append("\n$time • ${row.optString("market")} • ${row.optString("decision")} • $result")
            shown++
        }
        return out.toString()
    }

    private fun read(prefs: SharedPreferences): JSONArray =
        try { JSONArray(prefs.getString(KEY, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
}
