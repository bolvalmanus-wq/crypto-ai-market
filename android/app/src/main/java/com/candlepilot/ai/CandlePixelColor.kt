package com.candlepilot.ai

/** Small, deterministic RGB-to-candle-color classifier. */
internal object CandlePixelColor {
    const val NONE = 0
    const val RED = 1
    const val GREEN = 2

    fun classify(r: Int, g: Int, b: Int): Int {
        val maximum = maxOf(r, g, b)
        val minimum = minOf(r, g, b)
        val delta = maximum - minimum
        if (maximum < 70 || delta < 38) return NONE

        val saturation = delta.toDouble() / maximum.toDouble()
        if (saturation < 0.34) return NONE

        val hue = when (maximum) {
            r -> 60.0 * (((g - b).toDouble() / delta).let { if (it < 0.0) it + 6.0 else it })
            g -> 60.0 * ((b - r).toDouble() / delta + 2.0)
            else -> 60.0 * ((r - g).toDouble() / delta + 4.0)
        }

        return when {
            hue < 18.0 || hue >= 342.0 -> RED
            hue in 78.0..170.0 -> GREEN
            else -> NONE
        }
    }
}
