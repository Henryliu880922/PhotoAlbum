package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientBrightnessTest {

    @Test
    fun brightRoomFollowsSystem() {
        listOf(150f, 500f, 40_000f, Float.NaN).forEach { lux ->
            assertEquals(1f, AmbientBrightness.ratioFor(lux), 0f)
        }
        assertEquals(AmbientBrightness.FOLLOW_SYSTEM, AmbientBrightness.windowBrightness(1f, 0.6f), 0f)
    }

    @Test
    fun darkerRoomIsNeverBrighter() {
        val ratios = listOf(0f, 1f, 5f, 20f, 50f, 100f, 149f, 150f).map(AmbientBrightness::ratioFor)
        assertEquals(ratios.sorted(), ratios)
        assertTrue(ratios.first() > 0f)
    }

    @Test
    fun neverExceedsSystemBrightness() {
        for (system in listOf(0f, 0.01f, 0.02f, 0.1f, 0.5f, 1f)) {
            for (lux in listOf(0f, 3f, 30f, 140f)) {
                val value = AmbientBrightness.windowBrightness(AmbientBrightness.ratioFor(lux), system)
                assertTrue("system=$system lux=$lux value=$value",
                    value == AmbientBrightness.FOLLOW_SYSTEM || (value < system && value >= 0.02f))
            }
        }
    }

    @Test
    fun nightSleepTakesPriority() {
        assertEquals(0.01f, AmbientBrightness.resolveWindowBrightness(true, 0.3f), 0f)
        assertEquals(0.3f, AmbientBrightness.resolveWindowBrightness(false, 0.3f), 0f)
        // 關閉功能時與原本行為相同
        assertEquals(-1f, AmbientBrightness.resolveWindowBrightness(false, AmbientLevel().windowBrightness), 0f)
    }

    @Test
    fun idleOverlayKeepsOriginalDimmingWhenOff() {
        assertEquals(0.45f, AmbientBrightness.idleOverlayAlpha(AmbientLevel().ratio), 0.0001f)
        assertTrue(AmbientBrightness.idleOverlayAlpha(0.08f) in 0.7f..0.8f)
    }

    @Test
    fun smoothingConvergesWithoutOvershoot() {
        assertEquals(0.4f, AmbientBrightness.smooth(null, 0.4f), 0f)
        var value = 1f
        repeat(60) {
            val next = AmbientBrightness.smooth(value, 0.1f)
            assertTrue(next in 0.1f..value)
            value = next
        }
        assertEquals(0.1f, value, 0.0001f)
    }
}
