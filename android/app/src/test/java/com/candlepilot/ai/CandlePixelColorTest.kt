package com.candlepilot.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class CandlePixelColorTest {
    @Test
    fun recognizesCommonRedAndGreenCandlePalettes() {
        assertEquals(CandlePixelColor.RED, CandlePixelColor.classify(234, 65, 75))
        assertEquals(CandlePixelColor.RED, CandlePixelColor.classify(255, 0, 0))
        assertEquals(CandlePixelColor.GREEN, CandlePixelColor.classify(15, 170, 95))
        assertEquals(CandlePixelColor.GREEN, CandlePixelColor.classify(0, 200, 80))
    }

    @Test
    fun ignoresNeutralGridAndBackgroundPixels() {
        assertEquals(CandlePixelColor.NONE, CandlePixelColor.classify(120, 120, 120))
        assertEquals(CandlePixelColor.NONE, CandlePixelColor.classify(25, 30, 40))
        assertEquals(CandlePixelColor.NONE, CandlePixelColor.classify(60, 90, 150))
    }
}
