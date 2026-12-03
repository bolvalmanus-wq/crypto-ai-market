package ai.candlemind.helper

/**
 * Extracts a visible minute-candle countdown from OCR text.
 * Heuristic parser only; chart layout-specific calibration and live-device validation remain required.
 */
object TimerOcr {
    private val clockPattern = Regex("(?<!\\d)([0-5]?\\d)\\s*[:：.]\\s*([0-5]\\d)(?!\\d)")

    fun parse(text: String): Int? {
        val candidates = clockPattern.findAll(text).mapNotNull { match ->
            val minutes = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val seconds = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (minutes !in 0..1 || seconds !in 0..59) return@mapNotNull null
            minutes * 60 + seconds
        }.toList()
        // Countdown for a one-minute candle typically displays 00:00..01:00.
        return candidates.firstOrNull { it in 0..60 }
    }
}
