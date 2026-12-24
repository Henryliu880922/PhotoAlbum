package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NewYearCountdownTest {

    private fun countdown(text: String) =
        newYearMomentAt(LocalDateTime.parse(text)) as NewYearMoment.Countdown

    @Test
    fun countdownStartsAtSixPmOnNewYearsEve() {
        assertNull(newYearMomentAt(LocalDateTime.parse("2026-12-31T17:59:59")))
        assertNull(newYearMomentAt(LocalDateTime.parse("2026-12-30T23:00:00")))
        val start = countdown("2026-12-31T18:00:00")
        assertEquals(2027, start.year)
        assertEquals("06:00:00", start.clockText)
        assertFalse(start.isFinalSeconds)
    }

    @Test
    fun finalTenSecondsNeverShowZero() {
        assertFalse(countdown("2026-12-31T23:59:49").isFinalSeconds)
        assertTrue(countdown("2026-12-31T23:59:50").isFinalSeconds)
        // 計時稍微晚了幾毫秒，數字仍然正確
        assertEquals(10L, countdown("2026-12-31T23:59:50.004").secondsLeft)
        assertEquals(1L, countdown("2026-12-31T23:59:59.999").secondsLeft)
    }

    @Test
    fun greetingShowsForThirtyMinutesAfterMidnight() {
        assertEquals(NewYearMoment.Celebrate(2027), newYearMomentAt(LocalDateTime.parse("2027-01-01T00:00:00")))
        assertEquals(NewYearMoment.Celebrate(2027), newYearMomentAt(LocalDateTime.parse("2027-01-01T00:29:59")))
        assertNull(newYearMomentAt(LocalDateTime.parse("2027-01-01T00:30:00")))
    }

    @Test
    fun yearIsNotHardCoded() {
        assertEquals(2031, countdown("2030-12-31T20:00:00").year)
        assertEquals(NewYearMoment.Celebrate(2031), newYearMomentAt(LocalDateTime.parse("2031-01-01T00:10:00")))
    }
}
