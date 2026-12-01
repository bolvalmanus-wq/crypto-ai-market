package com.candlepilot.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class SignalEngineTest {
    @Test
    fun insufficientHistoryAlwaysWaits() {
        val candles = (0 until 20).map { i ->
            Candle(1.0, 1.1, 0.9, 1.0 + i * 0.001, i * 60_000L)
        }
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun malformedOhlcAlwaysWaits() {
        val candles = (0 until 4_000).map { i ->
            Candle(1.0, 0.8, 0.9, 1.0, i * 60_000L)
        }
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun candleTimeGapAlwaysWaits() {
        val candles = (0 until 80).map { i ->
            val timestamp = if (i == 30) i * 60_000L + 1_000L else i * 60_000L
            Candle(1.0, 1.01, 0.99, 1.0, timestamp)
        }
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }

    @Test
    fun nonPositivePricesAlwaysWait() {
        val candles = (0 until 60).map { i ->
            Candle(0.0, 1.0, 0.0, 0.5, i * 60_000L)
        }
        assertEquals(Direction.WAIT, SignalEngine.evaluate(candles).direction)
    }
}

