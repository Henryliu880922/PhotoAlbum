package com.henryliu.photoalbum

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SlideshowScheduleUtilsTest {
    @Test
    fun sleepWindowHandlesOvernightAndCharging() {
        val overnight = SleepWindow(startMinutes = 23 * 60, endMinutes = 7 * 60, chargingOnly = true)
        assertTrue(isMinuteInSleepWindow(23 * 60 + 30, overnight, isCharging = true))
        assertTrue(isMinuteInSleepWindow(6 * 60 + 59, overnight, isCharging = true))
        assertFalse(isMinuteInSleepWindow(23 * 60 + 30, overnight, isCharging = false))
        assertFalse(isMinuteInSleepWindow(12 * 60, overnight, isCharging = true))
    }

    @Test
    fun shuffleAvoidsCurrentAndRecentIndices() {
        val next = pickNextSlideshowIndex(
            currentIndex = 0,
            totalCount = 5,
            order = SlideshowOrder.SHUFFLE,
            recentIndices = listOf(1, 2, 3),
            random = Random(42)
        )
        assertNotEquals(0, next)
        assertTrue(next == 4)
    }
}
