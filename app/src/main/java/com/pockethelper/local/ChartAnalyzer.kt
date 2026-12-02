package com.pockethelper.local

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ChartResult(
    val signal: String, val confidence: Int, val candles: Int,
    val rsi: Double, val fast: Double, val slow: Double,
    val trend: String, val note: String
) {
    fun encode() = listOf(signal, confidence, candles,
        "%.1f".format(java.util.Locale.US, rsi),
        "%.2f".format(java.util.Locale.US, fast),
        "%.2f".format(java.util.Locale.US, slow), trend, note).joinToString("|")
}

object ChartAnalyzer {
    private data class Candle(val high: Int, val low: Int, val closeY: Double, val green: Boolean)

    // Offline pixel heuristic. It is not a trained AI model or guaranteed OHLC reader.
    fun analyze(bitmap: Bitmap): ChartResult {
        val w = bitmap.width; val h = bitmap.height
        if (w < 100 || h < 100) return wait("স্ক্রিনের রেজোলিউশন খুব ছোট।")
        val left = (w * 0.06).toInt(); val right = (w * 0.96).toInt()
        val top = (h * 0.16).toInt(); val bottom = (h * 0.84).toInt()
        val green = IntArray(w); val red = IntArray(w)
        val minY = IntArray(w) { h }; val maxY = IntArray(w) { -1 }
        for (x in left until right step 2) {
            for (y in top until bottom step 2) {
                val c = bitmap.getPixel(x, y)
                val r = (c ushr 16) and 255; val g = (c ushr 8) and 255; val b = c and 255
                val isGreen = g > 105 && g > r * 1.22 && g > b * 1.08
                val isRed = r > 125 && r > g * 1.28 && r > b * 1.18
                if (isGreen || isRed) {
                    if (isGreen) green[x]++ else red[x]++
                    minY[x] = min(minY[x], y); maxY[x] = max(maxY[x], y)
                }
            }
        }
        val found = mutableListOf<Candle>()
        var x = left
        while (x < right) {
            if (green[x] + red[x] < 2) { x += 2; continue }
            var g = 0; var r = 0; var hi = h; var lo = -1; var start = x; var end = x
            while (x < right && green[x] + red[x] >= 2) {
                g += green[x]; r += red[x]
                hi = min(hi, minY[x]); lo = max(lo, maxY[x]); end = x; x += 2
            }
            if (end - start >= 2 && lo - hi >= 3 && g + r >= 5) {
                val up = g > r
                found.add(Candle(hi, lo, if (up) lo.toDouble() else hi.toDouble(), up))
            }
        }
        val candles = found.takeLast(80)
        if (candles.size < 12) return ChartResult("WAIT", 0, candles.size, 50.0, 0.0, 0.0,
            "অজানা", "১২টি পরিষ্কার ক্যান্ডেল শনাক্ত হয়নি। চার্ট বড় করে শুধু ক্যান্ডেল অংশ দেখান।")
        val closes = candles.map { (bottom - it.closeY).coerceAtLeast(0.0) }
        val ef = ema(closes, 5); val es = ema(closes, 12); val rsi = rsi(closes, 14)
        val recent = candles.takeLast(5)
        val ups = recent.count { it.green }; val downs = 5 - ups
        val spread = ef.last() - es.last()
        val momentum = closes.last() - closes[closes.size - 4]
        val bullish = spread > 0 && momentum > 0 && rsi in 52.0..68.0 && ups >= 3
        val bearish = spread < 0 && momentum < 0 && rsi in 32.0..48.0 && downs >= 3
        val strength = abs(spread) / max(1.0, abs(es.last())) * 100.0
        val confidence = min(85, 55 + (strength * 4).toInt() + (abs(momentum) / h * 100).toInt())
        val signal = when {
            bullish && confidence >= 68 -> "CALL"
            bearish && confidence >= 68 -> "PUT"
            else -> "WAIT"
        }
        val trend = if (spread > 0 && momentum > 0) "ঊর্ধ্বমুখী"
            else if (spread < 0 && momentum < 0) "নিম্নমুখী" else "মিশ্র"
        val note = when (signal) {
            "CALL" -> "EMA ও মোমেন্টাম ঊর্ধ্বমুখী; শর্তসাপেক্ষ CALL।"
            "PUT" -> "EMA ও মোমেন্টাম নিম্নমুখী; শর্তসাপেক্ষ PUT।"
            else -> "সূচক একমত নয়; ট্রেড এড়িয়ে WAIT।"
        }
        return ChartResult(signal, if (signal == "WAIT") min(confidence, 67) else confidence,
            candles.size, rsi, ef.last(), es.last(), trend, note)
    }

    private fun ema(v: List<Double>, p: Int): List<Double> {
        val a = 2.0 / (p + 1); var e = v.first()
        return v.map { e = a * it + (1 - a) * e; e }
    }
    private fun rsi(v: List<Double>, p: Int): Double {
        if (v.size <= p) return 50.0
        var gain = 0.0; var loss = 0.0
        for (i in v.size - p until v.size) {
            val d = v[i] - v[i - 1]; if (d >= 0) gain += d else loss -= d
        }
        if (loss == 0.0) return 100.0
        val rs = gain / max(0.000001, loss)
        return 100.0 - 100.0 / (1.0 + rs)
    }
    private fun wait(msg: String) = ChartResult("WAIT", 0, 0, 50.0, 0.0, 0.0, "অজানা", msg)
}