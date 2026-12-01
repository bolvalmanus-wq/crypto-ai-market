package com.candlepilot.ai

import android.media.Image
import kotlin.math.max

/**
 * Lightweight visual probe for the user-approved screen capture.
 *
 * It only counts red/green candle-like pixel columns in the central chart
 * region. It deliberately does NOT fabricate OHLC prices, timestamps, or
 * trading signals from pixels.
 */
object ChartFrameProbe {
    data class Result(
        val redColumns: Int,
        val greenColumns: Int,
        val sampledColumns: Int,
        val capturedAtMillis: Long
    ) {
        val candleLikeColumns: Int get() = redColumns + greenColumns
        val hasChartLikeContent: Boolean get() = candleLikeColumns >= 5
    }

    fun inspect(image: Image, nowMillis: Long = System.currentTimeMillis()): Result {
        val plane = image.planes.firstOrNull()
            ?: return Result(0, 0, 0, nowMillis)
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0 || pixelStride < 4) {
            return Result(0, 0, 0, nowMillis)
        }

        // Ignore most app chrome: inspect the central chart area only.
        val left = (width * 0.12).toInt()
        val right = (width * 0.90).toInt()
        val top = (height * 0.18).toInt()
        val bottom = (height * 0.84).toInt()
        val binSize = max(2, width / 240)
        val redBins = BooleanArray((right - left) / binSize + 1)
        val greenBins = BooleanArray(redBins.size)
        val redCounts = IntArray(redBins.size)
        val greenCounts = IntArray(greenBins.size)

        // Sample every second pixel to keep the foreground service inexpensive.
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val offset = y * rowStride + x * pixelStride
                if (offset >= 0 && offset + 2 < buffer.limit()) {
                    val r = buffer.get(offset).toInt() and 0xff
                    val g = buffer.get(offset + 1).toInt() and 0xff
                    val b = buffer.get(offset + 2).toInt() and 0xff
                    val bin = ((x - left) / binSize).coerceIn(0, redBins.lastIndex)
                    // Saturated candle colors, excluding grey/white grid lines.
                    if (r > 145 && r > g * 1.28 && r > b * 1.12) redCounts[bin]++
                    if (g > 115 && g > r * 1.18 && g > b * 1.08) greenCounts[bin]++
                }
                x += 2
            }
            y += 2
        }

        var red = 0
        var green = 0
        for (i in redCounts.indices) {
            if (redCounts[i] >= 3) red++
            if (greenCounts[i] >= 3) green++
        }
        return Result(red, green, redCounts.size, nowMillis)
    }
}
