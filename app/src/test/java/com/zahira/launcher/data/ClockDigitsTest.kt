package com.zahira.launcher.data
import org.junit.Assert.*
import org.junit.Test
class ClockDigitsTest {
    @Test fun exactZeroPaddedSeconds() {
        val b = CharArray(8)
        assertEquals(8, ClockDigits.fill(b, 0, 3, 5, true))
        assertEquals("00:03:05", String(b))
        assertEquals(8, ClockDigits.fill(b, 23, 59, 59, true))
        assertEquals("23:59:59", String(b))
    }
    @Test fun minuteOnlyUsesFiveCharacters() {
        val b = CharArray(5)
        assertEquals(5, ClockDigits.fill(b, 9, 8, 7, false))
        assertEquals("09:08", String(b))
    }
}
