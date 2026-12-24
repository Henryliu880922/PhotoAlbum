package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonEffectTest {

    private fun season(month: Int, southern: Boolean = false) =
        Season.on(LocalDate.of(2027, month, 15), southern)

    @Test
    fun northernSeasonsFollowMonths() {
        (3..5).forEach { assertEquals(Season.SPRING, season(it)) }
        (6..8).forEach { assertEquals(Season.SUMMER, season(it)) }
        (9..11).forEach { assertEquals(Season.AUTUMN, season(it)) }
        listOf(12, 1, 2).forEach { assertEquals(Season.WINTER, season(it)) }
    }

    @Test
    fun southernSeasonsAreReversed() {
        (3..5).forEach { assertEquals(Season.AUTUMN, season(it, southern = true)) }
        (6..8).forEach { assertEquals(Season.WINTER, season(it, southern = true)) }
        (9..11).forEach { assertEquals(Season.SPRING, season(it, southern = true)) }
        listOf(12, 1, 2).forEach { assertEquals(Season.SUMMER, season(it, southern = true)) }
    }

    @Test
    fun hemisphereComesFromTimeZone() {
        listOf("Australia/Sydney", "Pacific/Auckland", "America/Argentina/Cordoba", "Africa/Johannesburg")
            .forEach { assertTrue(it, Season.isSouthernHemisphere(it)) }
        listOf("Asia/Taipei", "America/New_York", "Europe/London", "America/Toronto", "UTC")
            .forEach { assertFalse(it, Season.isSouthernHemisphere(it)) }
    }

    @Test
    fun festivalEffectWinsOverSeason() {
        val christmas = Festival.CHRISTMAS.themeId
        val newYear = Festival.NEW_YEAR.themeId
        fun resolve(festival: Boolean, season: Boolean, theme: Int) =
            FestivalEffect.resolve(festival, season, theme, Season.SUMMER)

        assertEquals(FestivalEffect.FIREWORKS, resolve(festival = true, season = true, theme = newYear))
        // 一般主題或節慶效果關閉時，改用四季效果
        assertEquals(FestivalEffect.FIREFLIES, resolve(festival = true, season = true, theme = 3))
        assertEquals(FestivalEffect.FIREFLIES, resolve(festival = false, season = true, theme = christmas))
        // 兩個開關都關閉（預設）時沒有任何效果
        assertNull(resolve(festival = false, season = false, theme = newYear))
        assertNull(resolve(festival = true, season = false, theme = 3))
    }

    @Test
    fun intensityScalesParticleCount() {
        FestivalEffect.entries.forEach { effect ->
            val low = effect.particleCount(360f, 800f, EffectIntensity.LOW)
            val medium = effect.particleCount(360f, 800f, EffectIntensity.MEDIUM)
            val high = effect.particleCount(360f, 800f, EffectIntensity.HIGH)
            assertTrue("$effect $low $medium $high", low in 1 until medium && medium < high)
            // 預設的「中」與舊版數量相同
            assertEquals(effect.particleCount(360f, 800f), medium)
        }
    }

    @Test
    fun intensityFallsBackToMedium() {
        EffectIntensity.entries.forEach { assertEquals(it, EffectIntensity.fromKey(it.key)) }
        assertEquals(EffectIntensity.MEDIUM, EffectIntensity.fromKey(null))
        assertEquals(EffectIntensity.MEDIUM, EffectIntensity.fromKey("unknown"))
    }
}
