package com.pocketcandle.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SignalRecord(val id: String, val timestamp: Long, val decision: String, val asset: String, val outcome: String)

object SignalLedger {
    private const val PREFS = "pocket_candle_ledger"
    private const val KEY = "records"

    @Synchronized fun add(context: Context, timestamp: Long, decision: String, asset: String) {
        if (decision !in setOf("LONG", "SHORT", "WAIT")) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rows = JSONArray(prefs.getString(KEY, "[]"))
        val id = "$timestamp:$asset:$decision"
        if ((0 until rows.length()).any { rows.optJSONObject(it)?.optString("id") == id }) return
        rows.put(JSONObject().put("id", id).put("timestamp", timestamp)
            .put("decision", decision).put("asset", asset).put("outcome", "UNRESOLVED"))
        while (rows.length() > 2000) rows.remove(0)
        prefs.edit().putString(KEY, rows.toString()).apply()
    }

    @Synchronized fun all(context: Context): List<SignalRecord> {
        val rows = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        return (0 until rows.length()).mapNotNull { i -> runCatching {
            val o = rows.getJSONObject(i)
            SignalRecord(o.getString("id"), o.getLong("timestamp"), o.getString("decision"),
                o.optString("asset", ""), o.optString("outcome", "UNRESOLVED"))
        }.getOrNull() }.sortedByDescending { it.timestamp }
    }

    fun dailySummary(context: Context, day: String): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val records = all(context).filter { fmt.format(Date(it.timestamp)) == day }
        val scored = records.filter { it.decision != "WAIT" }
        val correct = scored.count { it.outcome == "CORRECT" }
        val wrong = scored.count { it.outcome == "WRONG" }
        val pending = scored.size - correct - wrong
        val accuracy = if (correct + wrong == 0) "—" else "${correct * 100 / (correct + wrong)}%"
        return "তারিখ: $day\nমোট সংকেত: ${records.size}\nLONG: ${records.count { it.decision == "LONG" }}  SHORT: ${records.count { it.decision == "SHORT" }}\nসঠিক: $correct  ভুল: $wrong  অপেক্ষমাণ: $pending\nযাচাইকৃত সঠিকতার হার: $accuracy\nWAIT ফলাফলে গণনা হয় না।"
    }
}
