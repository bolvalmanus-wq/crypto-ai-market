package com.candlepilot.ai

data class Candle(val open: Double, val high: Double, val low: Double, val close: Double, val timestampMillis: Long)
enum class Direction { UP, DOWN, WAIT }
data class Signal(val direction: Direction, val reason: String, val confidence: Int? = null)

/** Experimental rule engine. Requires validated OHLC candles; never fabricates market data. */
object SignalEngine {
    fun evaluate(candles: List<Candle>): Signal {
        if (candles.size < 60) return Signal(Direction.WAIT, "অন্তত ৬০টি যাচাইকৃত ক্যান্ডেল দরকার।")
        val sample = candles.takeLast(60)
        if (sample.any { !it.open.isFinite() || !it.high.isFinite() || !it.low.isFinite() || !it.close.isFinite() ||
                    it.high < maxOf(it.open, it.close) || it.low > minOf(it.open, it.close) || it.high < it.low }) {
            return Signal(Direction.WAIT, "ক্যান্ডেল ডেটা যাচাই করা যায়নি।")
        }
        val closes = sample.map { it.close }
        val e9 = ema(closes, 9); val e21 = ema(closes, 21); val e50 = ema(closes, 50)
        val r = rsi(closes, 14)
        val macd = ema(closes, 12) - ema(closes, 26)
        val prior = sample[sample.lastIndex - 1]
        val last = sample.last()
        val bullBreak = last.close > last.open && last.close > prior.high
        val bearBreak = last.close < last.open && last.close < prior.low
        val up = listOf(e9 > e21 && e21 > e50, r in 52.0..68.0, macd > 0, bullBreak).count { it }
        val down = listOf(e9 < e21 && e21 < e50, r in 32.0..48.0, macd < 0, bearBreak).count { it }
        return when {
            up == 4 -> Signal(Direction.UP, "ট্রেন্ড, মোমেন্টাম ও ক্যান্ডেল একই দিকে মিলেছে।", 4)
            down == 4 -> Signal(Direction.DOWN, "ট্রেন্ড, মোমেন্টাম ও ক্যান্ডেল একই দিকে মিলেছে।", 4)
            else -> Signal(Direction.WAIT, "ইন্ডিকেটরগুলো একমত নয়; অপেক্ষা করাই ভালো।")
        }
    }
    private fun ema(v: List<Double>, p: Int): Double {
        val a = 2.0 / (p + 1.0)
        return v.drop(1).fold(v.first()) { acc, x -> a * x + (1 - a) * acc }
    }
    private fun rsi(v: List<Double>, p: Int): Double {
        val d = v.zipWithNext { x, y -> y - x }.takeLast(p)
        val gain = d.filter { it > 0 }.sum() / p
        val loss = -d.filter { it < 0 }.sum() / p
        if (loss == 0.0) return 100.0
        val rs = gain / loss
        return 100.0 - 100.0 / (1.0 + rs)
    }
}
