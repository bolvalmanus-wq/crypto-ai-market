package com.candlepilot.ai

data class Candle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    /** Candle open time in epoch milliseconds. */
    val timestampMillis: Long
)

enum class Direction { UP, DOWN, WAIT }

data class Signal(
    val direction: Direction,
    val reason: String,
    /** Number of independent checks agreeing; this is not a probability. */
    val agreementCount: Int = 0
)

/** Conservative experimental indicator engine. Input must be real, validated OHLC candles. */
object SignalEngine {
    private const val REQUIRED_CANDLES = 60
    private const val DEFAULT_TIMEFRAME_MS = 60_000L

    fun evaluate(candles: List<Candle>, timeframeMillis: Long = DEFAULT_TIMEFRAME_MS): Signal {
        if (timeframeMillis <= 0L) return Signal(Direction.WAIT, "টাইমফ্রেম সঠিক নয়।")
        if (candles.size < REQUIRED_CANDLES) return Signal(Direction.WAIT, "অন্তত ৬০টি যাচাইকৃত ক্যান্ডেল দরকার।")

        val sample = candles.takeLast(REQUIRED_CANDLES)
        if (sample.any { c ->
                !c.open.isFinite() || !c.high.isFinite() || !c.low.isFinite() || !c.close.isFinite() ||
                    c.open <= 0.0 || c.high <= 0.0 || c.low <= 0.0 || c.close <= 0.0 ||
                    c.high < maxOf(c.open, c.close) || c.low > minOf(c.open, c.close) || c.high < c.low
            }) return Signal(Direction.WAIT, "ক্যান্ডেল ডেটা যাচাই করা যায়নি।")
        if (sample.zipWithNext().any { (a, b) -> b.timestampMillis - a.timestampMillis != timeframeMillis }) {
            return Signal(Direction.WAIT, "ক্যান্ডেলের সময়ে বিরতি বা ডুপ্লিকেট আছে।")
        }

        val closes = sample.map { it.close }
        val last = sample.last()
        val previous = sample[sample.lastIndex - 1]
        val ema9 = ema(closes, 9)
        val ema21 = ema(closes, 21)
        val ema50 = ema(closes, 50)
        val rsi14 = rsi(closes, 14)
        val macdLine = ema(closes, 12) - ema(closes, 26)
        val macdSeries = closes.indices.map { i ->
            val prefix = closes.take(i + 1)
            ema(prefix, 12) - ema(prefix, 26)
        }
        val macdHistogram = macdLine - ema(macdSeries, 9)

        val recent = closes.takeLast(20)
        val middle = recent.average()
        val deviation = kotlin.math.sqrt(recent.map { (it - middle) * (it - middle) }.average())
        val upperBand = middle + 2.0 * deviation
        val lowerBand = middle - 2.0 * deviation

        val bullishBreakout = last.close > last.open && last.close > previous.high
        val bearishBreakout = last.close < last.open && last.close < previous.low
        val pattern = candlestickPattern(previous, last)

        val upChecks = listOf(
            ema9 > ema21 && ema21 > ema50,
            rsi14 in 52.0..68.0,
            macdHistogram > 0.0,
            last.close > middle && last.close < upperBand,
            bullishBreakout,
            pattern == Direction.UP
        ).count { it }
        val downChecks = listOf(
            ema9 < ema21 && ema21 < ema50,
            rsi14 in 32.0..48.0,
            macdHistogram < 0.0,
            last.close < middle && last.close > lowerBand,
            bearishBreakout,
            pattern == Direction.DOWN
        ).count { it }

        return when {
            upChecks >= 5 -> Signal(Direction.UP, "EMA 9/21/50, RSI 14, MACD, Bollinger Bands ও ক্যান্ডেল প্যাটার্নে অন্তত ৫টি bullish যাচাই মিলেছে।", upChecks)
            downChecks >= 5 -> Signal(Direction.DOWN, "EMA 9/21/50, RSI 14, MACD, Bollinger Bands ও ক্যান্ডেল প্যাটার্নে অন্তত ৫টি bearish যাচাই মিলেছে।", downChecks)
            else -> Signal(Direction.WAIT, "ইন্ডিকেটর ও ক্যান্ডেল প্যাটার্নে যথেষ্ট মিল নেই; অপেক্ষা করুন।", maxOf(upChecks, downChecks))
        }
    }

    private fun candlestickPattern(previous: Candle, current: Candle): Direction? {
        val prevBody = kotlin.math.abs(previous.close - previous.open)
        val body = kotlin.math.abs(current.close - current.open)
        val upperWick = current.high - maxOf(current.open, current.close)
        val lowerWick = minOf(current.open, current.close) - current.low
        val bullishEngulfing = previous.close < previous.open && current.close > current.open &&
            current.open <= previous.close && current.close >= previous.open && body >= prevBody
        val bearishEngulfing = previous.close > previous.open && current.close < current.open &&
            current.open >= previous.close && current.close <= previous.open && body >= prevBody
        val hammer = lowerWick >= body * 2.0 && upperWick <= body && current.close > current.open
        val shootingStar = upperWick >= body * 2.0 && lowerWick <= body && current.close < current.open
        return when {
            bullishEngulfing || hammer -> Direction.UP
            bearishEngulfing || shootingStar -> Direction.DOWN
            else -> null
        }
    }

    private fun ema(values: List<Double>, period: Int): Double {
        if (values.isEmpty()) return Double.NaN
        val alpha = 2.0 / (period + 1.0)
        return values.drop(1).fold(values.first()) { previous, value -> alpha * value + (1.0 - alpha) * previous }
    }

    private fun rsi(values: List<Double>, period: Int): Double {
        val changes = values.zipWithNext { a, b -> b - a }.takeLast(period)
        if (changes.size < period) return Double.NaN
        val averageGain = changes.filter { it > 0.0 }.sum() / period
        val averageLoss = -changes.filter { it < 0.0 }.sum() / period
        if (averageLoss == 0.0) return if (averageGain == 0.0) 50.0 else 100.0
        val relativeStrength = averageGain / averageLoss
        return 100.0 - (100.0 / (1.0 + relativeStrength))
    }
}
