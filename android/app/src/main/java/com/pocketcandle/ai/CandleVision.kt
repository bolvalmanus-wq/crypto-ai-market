package com.pocketcandle.ai

import android.media.Image
import kotlin.math.max

/**
 * Screen-image candle candidate detector.
 *
 * This is deterministic computer vision, not a trained neural network and not broker OHLC.
 * It only reports coloured candle-like shapes inside the chart viewport.
 */
data class CandleCandidate(
    val xCenter: Int,
    val top: Int,
    val bottom: Int,
    val direction: String,
    val strength: Int
)

object CandleVision {
    private const val LEFT_FRACTION = 0.035f
    private const val RIGHT_FRACTION = 0.985f
    private const val TOP_FRACTION = 0.16f
    private const val BOTTOM_FRACTION = 0.79f
    private const val SAMPLE_STEP = 2
    private const val MAX_CANDLE_WIDTH = 26
    private const val MAX_COLUMN_GAP = 4

    private data class Column(
        val x: Int,
        val direction: String,
        val top: Int,
        val bottom: Int,
        val pixels: Int
    )

    fun detect(image: Image): List<CandleCandidate> {
        val plane = image.planes.firstOrNull() ?: return emptyList()
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        if (width < 100 || height < 100 || pixelStride < 3) return emptyList()

        val left = (width * LEFT_FRACTION).toInt().coerceAtLeast(0)
        val right = (width * RIGHT_FRACTION).toInt().coerceAtMost(width)
        val top = (height * TOP_FRACTION).toInt().coerceAtLeast(0)
        val bottom = (height * BOTTOM_FRACTION).toInt().coerceAtMost(height)
        val columns = ArrayList<Column>()

        // Scan vertically sampled pixels per x-column. The RGB tests deliberately require
        // saturation and channel dominance so neutral grid lines/text are less likely to pass.
        for (x in left until right step SAMPLE_STEP) {
            var greenCount = 0
            var redCount = 0
            var greenTop = height
            var greenBottom = -1
            var redTop = height
            var redBottom = -1

            for (y in top until bottom step SAMPLE_STEP) {
                val offset = y * rowStride + x * pixelStride
                if (offset + 2 >= buffer.limit()) continue
                val r = buffer.get(offset).toInt() and 0xff
                val g = buffer.get(offset + 1).toInt() and 0xff
                val b = buffer.get(offset + 2).toInt() and 0xff
                val maxChannel = max(r, max(g, b))
                val minChannel = minOf(r, g, b)
                val saturated = maxChannel - minChannel > 48
                if (!saturated || maxChannel < 90) continue

                if (g > r * 1.22f && g > b * 1.10f) {
                    greenCount++
                    greenTop = minOf(greenTop, y)
                    greenBottom = max(greenBottom, y)
                } else if (r > g * 1.22f && r > b * 1.10f) {
                    redCount++
                    redTop = minOf(redTop, y)
                    redBottom = max(redBottom, y)
                }
            }

            val greenWins = greenCount >= 3 && greenCount >= redCount * 1.45f
            val redWins = redCount >= 3 && redCount >= greenCount * 1.45f
            when {
                greenWins && greenBottom - greenTop >= 8 ->
                    columns.add(Column(x, "GREEN", greenTop, greenBottom, greenCount))
                redWins && redBottom - redTop >= 8 ->
                    columns.add(Column(x, "RED", redTop, redBottom, redCount))
            }
        }

        // Merge neighbouring coloured columns into candle-shaped candidates. A maximum
        // width prevents adjacent candles/large UI decorations from becoming one object.
        val result = ArrayList<CandleCandidate>()
        var i = 0
        while (i < columns.size) {
            val first = columns[i]
            var last = first
            var j = i + 1
            var score = first.pixels
            var minY = first.top
            var maxY = first.bottom
            while (j < columns.size) {
                val next = columns[j]
                val gap = next.x - last.x
                val proposedWidth = next.x - first.x + SAMPLE_STEP
                if (next.direction != first.direction ||
                    gap > MAX_COLUMN_GAP + SAMPLE_STEP ||
                    proposedWidth > MAX_CANDLE_WIDTH) break
                last = next
                score += next.pixels
                minY = minOf(minY, next.top)
                maxY = max(maxY, next.bottom)
                j++
            }
            val candidateWidth = last.x - first.x + SAMPLE_STEP
            val candidateHeight = maxY - minY
            if (candidateWidth in 3..MAX_CANDLE_WIDTH && candidateHeight >= 9 && score >= 7) {
                result.add(
                    CandleCandidate(
                        xCenter = (first.x + last.x) / 2,
                        top = minY,
                        bottom = maxY,
                        direction = first.direction,
                        strength = score
                    )
                )
            }
            i = max(j, i + 1)
        }
        return result.takeLast(60)
    }
}
