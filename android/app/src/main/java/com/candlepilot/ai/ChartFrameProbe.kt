package com.candlepilot.ai

import android.media.Image
import kotlin.math.max
import kotlin.math.min

/**
 * Estimates candle geometry from a user-approved screen capture.
 * Prices are relative pixel coordinates, never broker/exchange prices.
 *
 * The parser deliberately samples narrow horizontal slices: wide bins can bridge the
 * one- or two-pixel gaps between adjacent candles and merge same-colour candles.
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
        val bin: Int,
        val color: Int,
        val top: Int,
        val bottom: Int,
        val bodyTop: Int,
        val bodyBottom: Int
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

        // Exclude the outer edge, header and bottom controls; these are not chart candles.
        val left = (width * 0.04).toInt()
        val right = (width * 0.98).toInt()
        val top = (height * 0.10).toInt()
        val bottom = (height * 0.90).toInt()
        // 2px at common phone resolutions; unlike 3px+ bins this preserves narrow gaps.
        val binSize = max(2, width / 720)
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

            for (y in top until bottom) {
                for (x in x0 until x1) {
                    val offset = y * rowStride + x * pixelStride
                    if (offset < 0 || offset + 2 >= buffer.limit()) continue
                    val r = buffer.get(offset).toInt() and 0xff
                    val g = buffer.get(offset + 1).toInt() and 0xff
                    val b = buffer.get(offset + 2).toInt() and 0xff
                    when (CandlePixelColor.classify(r, g, b)) {
                        CandlePixelColor.RED -> {
                            redRows[y - top]++
                            redTotal++
                        }
                        CandlePixelColor.GREEN -> {
                            greenRows[y - top]++
                            greenTotal++
                        }
                    }
                }
            }

            val color = when {
                redTotal >= MIN_COLOR_PIXELS && redTotal > greenTotal * COLOR_DOMINANCE -> CandlePixelColor.RED
                greenTotal >= MIN_COLOR_PIXELS && greenTotal > redTotal * COLOR_DOMINANCE -> CandlePixelColor.GREEN
                else -> continue
            }
            val rows = if (color == CandlePixelColor.RED) redRows else greenRows
            val total = if (color == CandlePixelColor.RED) redTotal else greenTotal
            if (total < max(MIN_COLOR_PIXELS, binSize * 2)) continue

            val occupied = rows.indices.filter { rows[it] > 0 }
            if (occupied.size < MIN_VERTICAL_SPAN) continue
            val candleTop = occupied.first()
            val candleBottom = occupied.last()

            // The body occupies more horizontal pixels than a one-pixel wick.
            val bodyThreshold = max(2, (binSize * 0.55).toInt())
            val bodyRows = rows.indices.filter { rows[it] >= bodyThreshold }
            if (bodyRows.isEmpty()) continue
            val bodyTop = bodyRows.first()
            val bodyBottom = bodyRows.last()
            if (bodyBottom - bodyTop < 1 || candleBottom - candleTop < MIN_VERTICAL_SPAN - 1) continue

            parsed.add(
                BinCandle(
                    bin = bin,
                    color = color,
                    top = candleTop + top,
                    bottom = candleBottom + top,
                    bodyTop = bodyTop + top,
                    bodyBottom = bodyBottom + top
                )
            )
            if (color == CandlePixelColor.RED) red++ else green++
        }

        // A candle is a contiguous same-colour run. Narrow bins preserve the blank
        // separators between consecutive candles, including consecutive same-colour bars.
        val groups = ArrayList<MutableList<BinCandle>>()
        for (item in parsed) {
            val lastGroup = groups.lastOrNull()
            if (lastGroup != null &&
                lastGroup.last().color == item.color &&
                item.bin == lastGroup.last().bin + 1
            ) {
                lastGroup.add(item)
            } else {
                groups.add(mutableListOf(item))
            }
        }

        // The right-most detected run is generally the still-forming candle.
        val closedGroups = groups.dropLast(1)
        if (closedGroups.isEmpty()) return Result(red, green, binCount, nowMillis, emptyList())

        // Assign stable, sequential candle-open times to the closed visible bars.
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
            val open = if (color == CandlePixelColor.GREEN) bodyBottom else bodyTop
            val close = if (color == CandlePixelColor.GREEN) bodyTop else bodyBottom
            val timestamp = currentCandleStart - (closedGroups.size - index) * timeframeMillis
            Candle(
                open = open,
                high = max(high, max(open, close)),
                low = min(low, min(open, close)),
                close = close,
                timestampMillis = timestamp
            )
        }.filter { candle ->
            candle.open.isFinite() && candle.close.isFinite() &&
                candle.open > 0.0 && candle.close > 0.0 &&
                candle.high >= max(candle.open, candle.close) &&
                candle.low <= min(candle.open, candle.close) &&
                candle.high > candle.low
        }

        return Result(red, green, binCount, nowMillis, candles)
    }

    private fun priceAt(y: Int, height: Int): Double = (height - y).toDouble() + 1.0

    private const val MIN_CANDLES = 3
    private const val MIN_COLOR_PIXELS = 4
    private const val MIN_VERTICAL_SPAN = 4
    private const val COLOR_DOMINANCE = 1.35
}
