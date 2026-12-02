package com.candlepilot.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SignalEngineTest {
    private fun risingCandles(count: Int): List<Candle> =
        (0 until count).map { i ->
            val close = 1.0 + i * 0.002
            Candle(close - 0.001, close + 0.001, close - 0.002, close, i * 60_000L)
        }

    @Test
    fun fewerThanThreeVisibleCandlesWait() {
        assertEquals(Direction.WAIT, SignalEngine.evaluate(risingCandles(2)).direction)
    }

    @Test
    fun threeVisibleCandlesCanBeEvaluatedWithLowConfidence() {
        val signal = SignalEngine.evaluate(risingCandles(3))
        assertNotEquals(Direction.WAIT, signal.direction)
        org.junit.Assert.assertTrue(signal.reason.contains("LOW CONFIDENCE"))
    }

    @Test
    fun zoomedSmallVisibleWindowDoesNotRequireThirtyCandles() {
        assertNotEquals(Direction.WAIT, SignalEngine.evaluate(risingCandles(8)).direction)
    }

    @Test
    fun malformedOhlcAlwaysWaits() {
        val candles = risingCandles(50).toMutableList()
        candles[25] = Candle(1.0, 0.8, 0.9, 1.0, 25 * 60_000L)
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun candleTimeGapAlwaysWaits() {
        val candles = risingCandles(50).toMutableList()
        candles[25] = candles[25].copy(timestampMillis = 25 * 60_000L + 1_000L)
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun duplicateTimestampAlwaysWaits() {
        val candles = risingCandles(50).toMutableList()
        candles[25] = candles[25].copy(timestampMillis = candles[24].timestampMillis)
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun nonPositivePricesAlwaysWait() {
        val candles = risingCandles(50).toMutableList()
        candles[25] = Candle(0.0, 1.0, 0.0, 0.5, 25 * 60_000L)
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }
}
