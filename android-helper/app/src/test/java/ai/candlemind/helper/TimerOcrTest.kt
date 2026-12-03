package ai.candlemind.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerOcrTest {
    @Test
    fun parsesTwentyFiveSecondMinuteCountdown() {
        assertEquals(25, TimerOcr.parse("00:25"))
        assertEquals(25, TimerOcr.parse("0:25"))
    }

    @Test
    fun parsesOneMinuteBoundary() {
        assertEquals(60, TimerOcr.parse("01:00"))
        assertEquals(60, TimerOcr.parse("1:00"))
    }

    @Test
    fun rejectsNonCountdownClockValues() {
        assertNull(TimerOcr.parse("12:34"))
        assertNull(TimerOcr.parse("09:59"))
        assertNull(TimerOcr.parse("00:61"))
        assertNull(TimerOcr.parse("No timer visible"))
    }
}
