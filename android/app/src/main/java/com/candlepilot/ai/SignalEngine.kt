package com.candlepilot.ai

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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

/**
 * Conservative experimental technical-analysis engine.
 * It only evaluates complete, validated OHLC candles; it does not fetch market data.
 */
object SignalEngine {
    private const val REQUIRED_CANDLES = 20
    private const val DEFAULT_TIMEFRAME_MS = 60_000L

    fun evaluate(candles: List<Candle>, timeframeMillis: Long = DEFAULT_TIMEFRAME_MS): Signal {
        if (timeframeMillis <= 0L) return wait("টাইমফ্রেম সঠিক নয়।")
        if (candles.size < REQUIRED_CANDLES) return wait("কমপক্ষে ২০টি ধারাবাহিক ক্যান্ডেল দরকার।")

        val sample = candles.takeLast(REQUIRED_CANDLES)
        if (sample.any { c ->
                !c.open.isFinite() || !c.high.isFinite() || !c.low.isFinite() || !c.close.isFinite() ||
                    c.open <= 0.0 || c.high <= 0.0 || c.low <= 0.0 || c.close <= 0.0 ||
                    c.high < max(c.open, c.close) || c.low > min(c.open, c.close) || c.high < c.low
            }) return wait("ক্যান্ডেল ডেটা যাচাই করা যায়নি।")
        if (sample.zipWithNext().any { (a, b) -> b.timestampMillis - a.timestampMillis != timeframeMillis }) {
            return wait("ক্যান্ডেলের সময়ে বিরতি বা ডুপ্লিকেট আছে।")
        }

        val closes = sample.map { it.close }
        val last = sample.last()
        val previous = sample[sample.lastIndex - 1]
        val ema9 = ema(closes, 9)
        val ema21 = ema(closes, 21)
        val ema50 = ema(closes, 50)
        val rsi14 = rsi(closes, 14)
        val fastEmaSeries = emaSeries(closes, 12)
        val slowEmaSeries = emaSeries(closes, 26)
        val macdValues = closes.indices.map { fastEmaSeries[it] - slowEmaSeries[it] }
        val macdLine = macdValues.last()
        val macdSignal = ema(macdValues, 9)
        val macdHistogram = macdLine - macdSignal

        val recent20 = sample.takeLast(20)
        val middle = recent20.map { it.close }.average()
        val deviation = sqrt(recent20.map { (it.close - middle) * (it.close - middle) }.average())
        val upperBand = middle + 2.0 * deviation
        val lowerBand = middle - 2.0 * deviation

        val trend = directionalMovement(sample, 14)
        val atr = averageTrueRange(sample, 14)
        val atrPercent = if (last.close > 0.0) atr / last.close * 100.0 else 0.0
        val stochastic = stochasticK(sample, 14)
        val support = sample.takeLast(30).minOf { it.low }
        val resistance = sample.takeLast(30).maxOf { it.high }
        val range = resistance - support
        val nearSupport = range > 0.0 && (last.close - support) / range < 0.12
        val nearResistance = range > 0.0 && (resistance - last.close) / range < 0.12
        val pattern = candlestickPattern(previous, last)

        // Candle-body pressure proxy, not exchange volume or order-book flow.
        val bodyTotal = sample.sumOf { abs(it.close - it.open) }.coerceAtLeast(1e-12)
        val buyerPressure = sample.filter { it.close > it.open }.sumOf { abs(it.close - it.open) } / bodyTotal * 100.0
        val sellerPressure = 100.0 - buyerPressure

        // Avoid dead markets and abnormal spikes; thresholds are heuristic, not universal.
        // Keep a directional bias available in quiet/high-volatility conditions.
        // Weak or noisy setups are labelled LOW CONFIDENCE in the floating UI.

        val upChecks = listOf(
            ema9 > ema21 && ema21 > ema50,                         // trend alignment
            rsi14 in 52.0..70.0,                                   // momentum
            macdHistogram > 0.0 && macdLine > 0.0,                 // MACD confirmation
            last.close > middle && last.close < upperBand,         // Bollinger position
            trend.adx >= 18.0 && trend.plusDi > trend.minusDi,     // trend strength/direction
            stochastic in 50.0..85.0,                              // stochastic momentum
            last.close > previous.high,                            // candle breakout
            pattern == Direction.UP,                               // price action
            !nearResistance,                                      // room to resistance
            buyerPressure >= 55.0                                 // candle-body buyer pressure proxy
        ).count { it }

        val downChecks = listOf(
            ema9 < ema21 && ema21 < ema50,
            rsi14 in 30.0..48.0,
            macdHistogram < 0.0 && macdLine < 0.0,
            last.close < middle && last.close > lowerBand,
            trend.adx >= 18.0 && trend.minusDi > trend.plusDi,
            stochastic in 15.0..50.0,
            last.close < previous.low,
            pattern == Direction.DOWN,
            !nearSupport,
            sellerPressure >= 55.0                                // candle-body seller pressure proxy
        ).count { it }

        val trendStrong = trend.adx >= 18.0
        return when {
            upChecks >= 6 && upChecks - downChecks >= 3 && trendStrong && !nearResistance ->
                Signal(Direction.UP, "BUYER PRESSURE ${buyerPressure.toInt()}% • EMA/RSI/MACD/ADX/DMI/Stochastic ও price action bullish ($upChecks/10)।", upChecks)
            downChecks >= 6 && downChecks - upChecks >= 3 && trendStrong && !nearSupport ->
                Signal(Direction.DOWN, "SELLER PRESSURE ${sellerPressure.toInt()}% • EMA/RSI/MACD/ADX/DMI/Stochastic ও price action bearish ($downChecks/10)।", downChecks)
            else -> {
                val fallbackDirection = when {
                    upChecks > downChecks -> Direction.UP
                    downChecks > upChecks -> Direction.DOWN
                    ema9 > ema21 && last.close >= previous.close -> Direction.UP
                    ema9 < ema21 && last.close <= previous.close -> Direction.DOWN
                    last.close >= last.open -> Direction.UP
                    else -> Direction.DOWN
                }
                Signal(
                    fallbackDirection,
                    "প্রাথমিক দিক: confirmation কম; confidence কম • Buyer ${buyerPressure.toInt()}% / Seller ${sellerPressure.toInt()}% (UP $upChecks/10, DOWN $downChecks/10)।",
                    max(upChecks, downChecks)
                )
            }
        }
    }

    private data class Dmi(val adx: Double, val plusDi: Double, val minusDi: Double)

    private fun directionalMovement(candles: List<Candle>, period: Int): Dmi {
        val moves = candles.zipWithNext().map { (a, b) ->
            val up = b.high - a.high
            val down = a.low - b.low
            val plus = if (up > down && up > 0.0) up else 0.0
            val minus = if (down > up && down > 0.0) down else 0.0
            Triple(plus, minus, trueRange(a, b))
        }.takeLast(period * 2)
        if (moves.size < period) return Dmi(0.0, 0.0, 0.0)

        fun diFor(window: List<Triple<Double, Double, Double>>): Pair<Double, Double> {
            val trSum = window.sumOf { it.third }
            if (trSum <= 0.0) return 0.0 to 0.0
            return (window.sumOf { it.first } / trSum * 100.0) to
                (window.sumOf { it.second } / trSum * 100.0)
        }
        val latestWindow = moves.takeLast(period)
        val (plusDi, minusDi) = diFor(latestWindow)
        val dxValues = (period - 1 until moves.size).map { end ->
            val (plus, minus) = diFor(moves.subList(end - period + 1, end + 1))
            if (plus + minus == 0.0) 0.0 else abs(plus - minus) / (plus + minus) * 100.0
        }
        // Short-history ADX estimate: mean of the available rolling DX values.
        val adx = if (dxValues.isEmpty()) 0.0 else dxValues.average()
        return Dmi(adx, plusDi, minusDi)
    }

    private fun averageTrueRange(candles: List<Candle>, period: Int): Double {
        val values = candles.zipWithNext().map { (a, b) -> trueRange(a, b) }.takeLast(period)
        return if (values.isEmpty()) 0.0 else values.average()
    }

    private fun trueRange(previous: Candle, current: Candle): Double =
        max(current.high - current.low, max(abs(current.high - previous.close), abs(current.low - previous.close)))

    private fun stochasticK(candles: List<Candle>, period: Int): Double {
        val window = candles.takeLast(period)
        val highest = window.maxOf { it.high }
        val lowest = window.minOf { it.low }
        return if (highest <= lowest) 50.0 else (window.last().close - lowest) / (highest - lowest) * 100.0
    }

    private fun candlestickPattern(previous: Candle, current: Candle): Direction? {
        val previousBody = abs(previous.close - previous.open)
        val body = max(abs(current.close - current.open), 1e-12)
        val upperWick = current.high - max(current.open, current.close)
        val lowerWick = min(current.open, current.close) - current.low
        val bullishEngulfing = previous.close < previous.open && current.close > current.open &&
            current.open <= previous.close && current.close >= previous.open && body >= previousBody
        val bearishEngulfing = previous.close > previous.open && current.close < current.open &&
            current.open >= previous.close && current.close <= previous.open && body >= previousBody
        val hammer = lowerWick >= body * 2.0 && upperWick <= body && current.close > current.open
        val shootingStar = upperWick >= body * 2.0 && lowerWick <= body && current.close < current.open
        return when {
            bullishEngulfing || hammer -> Direction.UP
            bearishEngulfing || shootingStar -> Direction.DOWN
            else -> null
        }
    }

    private fun emaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val alpha = 2.0 / (period + 1.0)
        val output = ArrayList<Double>(values.size)
        var current = values.first()
        output.add(current)
        for (value in values.drop(1)) {
            current = alpha * value + (1.0 - alpha) * current
            output.add(current)
        }
        return output
    }

    private fun ema(values: List<Double>, period: Int): Double =
        emaSeries(values, period).lastOrNull() ?: Double.NaN

    private fun rsi(values: List<Double>, period: Int): Double {
        val changes = values.zipWithNext { a, b -> b - a }.takeLast(period)
        if (changes.size < period) return Double.NaN
        val averageGain = changes.filter { it > 0.0 }.sum() / period
        val averageLoss = -changes.filter { it < 0.0 }.sum() / period
        if (averageLoss == 0.0) return if (averageGain == 0.0) 50.0 else 100.0
        val relativeStrength = averageGain / averageLoss
        return 100.0 - (100.0 / (1.0 + relativeStrength))
    }

    private fun wait(reason: String) = Signal(Direction.WAIT, reason)
}
