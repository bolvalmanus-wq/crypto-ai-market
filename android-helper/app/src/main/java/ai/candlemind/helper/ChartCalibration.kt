package ai.candlemind.helper

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Experimental screen-to-OHLC reader for conventional green-up/red-down candle charts.
 * It requires a user-calibrated plot rectangle and two price-axis anchors. It intentionally
 * refuses low-confidence frames instead of guessing when the chart theme/layout is unknown.
 */
object ChartCalibration {
    data class Result(val candles: List<Map<String, Any>>, val confidence: Double, val reason: String)

    fun extract(
        bitmap: Bitmap,
        leftFraction: Float,
        topFraction: Float,
        rightFraction: Float,
        bottomFraction: Float,
        topPrice: Double,
        bottomPrice: Double,
        capturedAtMs: Long,
        secondsToClose: Int
    ): Result {
        if (leftFraction !in 0f..1f || rightFraction !in 0f..1f ||
            topFraction !in 0f..1f || bottomFraction !in 0f..1f ||
            rightFraction - leftFraction < 0.2f || bottomFraction - topFraction < 0.15f ||
            !topPrice.isFinite() || !bottomPrice.isFinite() || topPrice <= bottomPrice ||
            secondsToClose !in 20..30) return Result(emptyList(), 0.0, "CALIBRATION_OR_T_MINUS_INVALID")

        val left = (bitmap.width * leftFraction).toInt().coerceIn(0, bitmap.width - 1)
        val right = (bitmap.width * rightFraction).toInt().coerceIn(left + 1, bitmap.width)
        val top = (bitmap.height * topFraction).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (bitmap.height * bottomFraction).toInt().coerceIn(top + 1, bitmap.height)
        val width = right - left
        val height = bottom - top
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, left, top, width, height)

        fun isBullish(color: Int): Boolean {
            val r = (color shr 16) and 255; val g = (color shr 8) and 255; val b = color and 255
            return g >= 75 && g > r * 1.22 && g > b * 0.88
        }
        fun isBearish(color: Int): Boolean {
            val r = (color shr 16) and 255; val g = (color shr 8) and 255; val b = color and 255
            return r >= 85 && r > g * 1.22 && r > b * 1.12
        }

        val active = BooleanArray(width)
        val bullCounts = IntArray(width)
        val bearCounts = IntArray(width)
        for (x in 0 until width) {
            var bull = 0; var bear = 0
            for (y in 0 until height) {
                val c = pixels[y * width + x]
                if (isBullish(c)) bull++
                if (isBearish(c)) bear++
            }
            bullCounts[x] = bull; bearCounts[x] = bear
            active[x] = max(bull, bear) >= 2
        }

        val spans = mutableListOf<Pair<Int, Int>>()
        var x = 0
        while (x < width) {
            if (!active[x]) { x++; continue }
            val start = x
            var last = x
            var gap = 0
            x++
            while (x < width && gap == 0) {
                if (active[x]) { last = x; gap = 0 } else gap++
                x++
            }
            if (last - start + 1 in 2..28) spans.add(start to last)
        }
        if (spans.size < 35) return Result(emptyList(), 0.0, "FEWER_THAN_35_CANDLES_DETECTED")

        val candles = mutableListOf<Pair<Int, Map<String, Any>>>()
        var accepted = 0
        for ((sx, ex) in spans) {
            var bull = 0; var bear = 0
            val rowCounts = IntArray(height)
            var minY = height; var maxY = -1
            for (cx in sx..ex) {
                bull += bullCounts[cx]; bear += bearCounts[cx]
                for (cy in 0 until height) {
                    val c = pixels[cy * width + cx]
                    if (isBullish(c) || isBearish(c)) {
                        rowCounts[cy]++
                        minY = min(minY, cy); maxY = max(maxY, cy)
                    }
                }
            }
            if (maxY - minY < 3 || bull + bear < 8 || max(bull, bear).toDouble() / (bull + bear) < 0.62) continue
            val dominantBull = bull > bear
            val peak = rowCounts.maxOrNull() ?: 0
            if (peak < 2) continue
            val bodyRows = (0 until height).filter { rowCounts[it] >= max(2, (peak * 0.52).toInt()) }
            if (bodyRows.isEmpty()) continue
            val bodyTop = bodyRows.minOrNull()!!.toDouble()
            val bodyBottom = bodyRows.maxOrNull()!!.toDouble()
            val toPrice: (Double) -> Double = { py ->
                topPrice - (py / (height - 1).coerceAtLeast(1)) * (topPrice - bottomPrice)
            }
            val high = toPrice(minY.toDouble())
            val low = toPrice(maxY.toDouble())
            val open = if (dominantBull) toPrice(bodyBottom) else toPrice(bodyTop)
            val close = if (dominantBull) toPrice(bodyTop) else toPrice(bodyBottom)
            if (high < max(open, close) || low > min(open, close) || high <= low) continue
            candles.add(((sx + ex) / 2) to mapOf(
                "open" to open, "high" to high, "low" to low, "close" to close, "volume" to 0
            ))
            accepted++
        }
        if (candles.size < 35) return Result(emptyList(), 0.0, "CANDLE_COLOR_OR_GEOMETRY_CONFIDENCE_LOW")
        val selected = candles.takeLast(80)
        val centers = selected.map { it.first }
        val spacings = centers.zipWithNext { a, b -> (b - a).toDouble() }.filter { it > 0 }.sorted()
        if (spacings.isEmpty()) return Result(emptyList(), 0.0, "CANDLE_SPACING_NOT_DETECTED")
        val medianSpacing = spacings[spacings.size / 2]
        val barIndexes = mutableListOf<Int>()
        var barIndex = 0
        barIndexes.add(barIndex)
        for (i in 1 until centers.size) {
            val ratio = (centers[i] - centers[i - 1]) / medianSpacing
            val steps = kotlin.math.round(ratio).toInt()
            if (steps !in 1..1 || kotlin.math.abs(ratio - steps) > 0.28) {
                return Result(emptyList(), 0.0, "CANDLE_SPACING_OR_MISSING_BAR_UNCERTAIN")
            }
            barIndex += steps
            barIndexes.add(barIndex)
        }
        val currentStart = capturedAtMs - (60 - secondsToClose) * 1000L
        val ordered = selected.mapIndexed { index, pair ->
            pair.second + ("timestamp" to (currentStart - (barIndexes.last() - barIndexes[index]) * 60_000L))
        }
        val confidence = (accepted.toDouble() / spans.size).coerceIn(0.0, 1.0)
        return Result(ordered, confidence, "SCREEN_OHLC_ESTIMATE_REQUIRES_LIVE_VALIDATION")
    }
}
