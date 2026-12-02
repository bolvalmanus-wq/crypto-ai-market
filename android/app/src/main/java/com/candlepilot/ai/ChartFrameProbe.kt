package com.candlepilot.ai

import android.media.Image
import kotlin.math.max
import kotlin.math.min

/** Estimates candle geometry from the user-approved screen capture.
 * Values are chart-pixel coordinates, NOT exchange prices. Ambiguous frames must WAIT.
 */
object ChartFrameProbe {
    data class Result(
        val redColumns: Int,
        val greenColumns: Int,
        val sampledColumns: Int,
        val capturedAtMillis: Long,
        val candles: List<Candle>
    ) {
        val candleLikeColumns: Int get() = redColumns + greenColumns
        val hasChartLikeContent: Boolean get() = candles.size >= MIN_CANDLES
    }

    private data class BinCandle(
        val bin: Int, val color: Int, val top: Int, val bottom: Int,
        val bodyTop: Int, val bodyBottom: Int
    )

    fun inspect(
        image: Image,
        nowMillis: Long = System.currentTimeMillis(),
        timeframeMillis: Long = 60_000L
    ): Result {
        val empty = Result(0, 0, 0, nowMillis, emptyList())
        val plane = image.planes.firstOrNull() ?: return empty
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0 || pixelStride < 4 || timeframeMillis <= 0L) return empty

        val left = (width * 0.10).toInt()
        val right = (width * 0.94).toInt()
        val top = (height * 0.16).toInt()
        val bottom = (height * 0.82).toInt()
        val binSize = max(3, width / 180)
        val binCount = (right - left) / binSize
        if (binCount < MIN_CANDLES) return empty

        val parsed = ArrayList<BinCandle>()
        var red = 0
        var green = 0
        for (bin in 0 until binCount) {
            val x0 = left + bin * binSize
            val x1 = min(right, x0 + binSize)
            val redRows = IntArray(bottom - top)
            val greenRows = IntArray(bottom - top)
            var redTotal = 0
            var greenTotal = 0
            var y = top
            while (y < bottom) {
                var x = x0
                while (x < x1) {
                    val offset = y * rowStride + x * pixelStride
                    if (offset >= 0 && offset + 2 < buffer.limit()) {
                        val r = buffer.get(offset).toInt() and 0xff
                        val g = buffer.get(offset + 1).toInt() and 0xff
                        val b = buffer.get(offset + 2).toInt() and 0xff
                        if (r > 145 && r > g * 1.28 && r > b * 1.12) {
                            redRows[y - top]++
                            redTotal++
                        } else if (g > 115 && g > r * 1.18 && g > b * 1.08) {
                            greenRows[y - top]++
                            greenTotal++
                        }
                    }
                    x++
                }
                y++
            }

            val color = if (redTotal > greenTotal) RED else GREEN
            val rows = if (color == RED) redRows else greenRows
            val total = if (color == RED) redTotal else greenTotal
            if (total < max(5, binSize * 2)) continue
            val occupied = rows.indices.filter { rows[it] > 0 }
            if (occupied.size < 3) continue
            val candleTop = occupied.first()
            val candleBottom = occupied.last()
            val bodyThreshold = max(2, binSize / 3)
            val bodyRows = rows.indices.filter { rows[it] >= bodyThreshold }
            val bodyTop = bodyRows.firstOrNull() ?: candleTop
            val bodyBottom = bodyRows.lastOrNull() ?: candleBottom
            if (bodyBottom - bodyTop < 1 || candleBottom - candleTop < 2) continue

            parsed.add(BinCandle(
                bin, color, candleTop + top, candleBottom + top,
                bodyTop + top, bodyBottom + top
            ))
            if (color == RED) red++ else green++
        }

        // Merge adjacent horizontal bins belonging to the same candle body.
        val groups = ArrayList<MutableList<BinCandle>>()
        for (item in parsed) {
            val lastGroup = groups.lastOrNull()
            if (lastGroup != null && lastGroup.last().color == item.color &&
                item.bin <= lastGroup.last().bin + 1) {
                lastGroup.add(item)
            } else {
                groups.add(mutableListOf(item))
            }
        }
        // Omit the right-most group because it is usually still forming.
        val closedGroups = groups.dropLast(1)
        // Anchor candle timestamps to timeframe boundaries; do not slide on every scan.
        val currentCandleStart = nowMillis - (nowMillis % timeframeMillis)
        val candles = closedGroups.mapIndexed { index, group ->
            val color = group.first().color
            val topY = group.minOf { it.top }
            val bottomY = group.maxOf { it.bottom }
            val bodyTopY = group.minOf { it.bodyTop }
            val bodyBottomY = group.maxOf { it.bodyBottom }
            val high = priceAt(topY, height)
            val low = priceAt(bottomY, height)
            val bodyTop = priceAt(bodyTopY, height)
            val bodyBottom = priceAt(bodyBottomY, height)
            val open = if (color == GREEN) bodyBottom else bodyTop
            val close = if (color == GREEN) bodyTop else bodyBottom
            val timestamp = currentCandleStart - (closedGroups.size - index) * timeframeMillis
            Candle(
                open = open,
                high = max(high, max(open, close)),
                low = min(low, min(open, close)),
                close = close,
                timestampMillis = timestamp
            )
        }.filter { it.open > 0.0 && it.high >= max(it.open, it.close) && it.low <= min(it.open, it.close) }

        return Result(red, green, binCount, nowMillis, candles)
    }

    private fun priceAt(y: Int, height: Int): Double = (height - y).toDouble() + 1.0
    private const val RED = 1
    private const val GREEN = 2
    private const val MIN_CANDLES = 50
}
