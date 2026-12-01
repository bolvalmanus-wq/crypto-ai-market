package com.pocketcandle.ai

import android.media.Image
import kotlin.math.max

data class CandleCandidate(
    val xCenter: Int,
    val top: Int,
    val bottom: Int,
    val direction: String,
    val strength: Int
)

object CandleVision {
    // Initial Pocket Option portrait-layout chart window. Calibration will be exposed in-app.
    fun detect(image: Image): List<CandleCandidate> {
        val plane = image.planes.firstOrNull() ?: return emptyList()
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        val left = (width * 0.035f).toInt()
        val right = (width * 0.985f).toInt()
        val top = (height * 0.105f).toInt()
        val bottom = (height * 0.755f).toInt()
        val green = IntArray(width)
        val red = IntArray(width)
        val greenTop = IntArray(width) { height }
        val greenBottom = IntArray(width) { -1 }
        val redTop = IntArray(width) { height }
        val redBottom = IntArray(width) { -1 }

        for (y in top until bottom step 2) {
            for (x in left until right step 2) {
                val offset = y * rowStride + x * pixelStride
                if (offset + 2 >= buffer.limit()) continue
                val r = buffer.get(offset).toInt() and 0xff
                val g = buffer.get(offset + 1).toInt() and 0xff
                val b = buffer.get(offset + 2).toInt() and 0xff
                if (g > 95 && g > r * 1.28 && g > b * 1.12) {
                    green[x] += 1
                    greenTop[x] = minOf(greenTop[x], y)
                    greenBottom[x] = max(greenBottom[x], y)
                } else if (r > 115 && r > g * 1.25 && r > b * 1.12) {
                    red[x] += 1
                    redTop[x] = minOf(redTop[x], y)
                    redBottom[x] = max(redBottom[x], y)
                }
            }
        }

        data class Column(val x: Int, val direction: String, val top: Int, val bottom: Int, val score: Int)
        val columns = ArrayList<Column>()
        for (x in left until right) {
            val g = green[x]
            val r = red[x]
            if (max(g, r) < 2) continue
            if (g >= r * 1.35 && g >= 2) columns.add(Column(x, "GREEN", greenTop[x], greenBottom[x], g))
            else if (r >= g * 1.35 && r >= 2) columns.add(Column(x, "RED", redTop[x], redBottom[x], r))
        }

        val result = ArrayList<CandleCandidate>()
        var i = 0
        while (i < columns.size) {
            val first = columns[i]
            var last = first
            var j = i + 1
            var count = first.score
            var minY = first.top
            var maxY = first.bottom
            while (j < columns.size && columns[j].direction == first.direction && columns[j].x - last.x <= 4) {
                last = columns[j]
                count += last.score
                minY = minOf(minY, last.top)
                maxY = maxOf(maxY, last.bottom)
                j++
            }
            if (last.x - first.x >= 2 && maxY - minY >= 5) {
                result.add(CandleCandidate((first.x + last.x) / 2, minY, maxY, first.direction, count))
            }
            i = j
        }
        return result.takeLast(30)
    }
}
