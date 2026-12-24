package com.henryliu.photoalbum

import com.henryliu.photoalbum.ui.theme.ALL_ALBUM_THEMES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FestivalEffectTest {

    @Test
    fun effectFollowsFestivalThemeAndSwitch() {
        assertEquals(FestivalEffect.SNOW, FestivalEffect.forTheme(true, Festival.CHRISTMAS.themeId))
        assertEquals(FestivalEffect.PETALS, FestivalEffect.forTheme(true, Festival.LUNAR_NEW_YEAR.themeId))
        assertEquals(FestivalEffect.LANTERNS, FestivalEffect.forTheme(true, Festival.MID_AUTUMN.themeId))
        assertEquals(FestivalEffect.BATS, FestivalEffect.forTheme(true, Festival.HALLOWEEN.themeId))
        assertEquals(FestivalEffect.FIREWORKS, FestivalEffect.forTheme(true, Festival.NEW_YEAR.themeId))
        // 開關關閉時，任何主題都沒有效果
        ALL_ALBUM_THEMES.forEach { assertNull(FestivalEffect.forTheme(false, it.id)) }
        // 一般主題即使開關開啟也沒有效果
        val festivalIds = Festival.entries.map { it.themeId }
        ALL_ALBUM_THEMES.filter { it.id !in festivalIds }
            .forEach { assertNull(FestivalEffect.forTheme(true, it.id)) }
    }

    @Test
    fun everyFestivalHasExactlyOneEffect() {
        val festivals = FestivalEffect.entries.mapNotNull { it.festival }
        assertEquals(Festival.entries.toSet(), festivals.toSet())
        assertEquals(Festival.entries.size, festivals.size)
    }

    @Test
    fun particleCountGrowsWithScreenButStaysBounded() {
        FestivalEffect.entries.forEach { effect ->
            val phone = effect.particleCount(360f, 800f)
            val tablet = effect.particleCount(1280f, 800f)
            val huge = effect.particleCount(4000f, 3000f)
            assertTrue(phone in 1..tablet)
            assertTrue(tablet <= huge)
            assertTrue(huge <= 90)
            // 版面還沒量好（大小為 0）時也不能出錯
            assertTrue(effect.particleCount(0f, 0f) > 0)
        }
    }

    @Test
    fun particlesStayInRangeEvenAfterDaysOfPlayback() {
        val threeDays = 3 * 24 * 3600.0
        FestivalEffect.entries.forEach { effect ->
            for (start in listOf(0.0, threeDays)) {
                for (step in 0 until 300) {
                    val p = festivalParticleAt(effect, step % 40, start + step * 0.37)
                    assertTrue(p.travel in 0f..1f)
                    assertTrue(p.lateral in 0f..1f)
                    assertTrue(p.heightRatio in 0f..1f)
                    assertTrue(p.alpha in 0f..1f)
                    assertTrue(p.flutter in -1f..1f)
                    assertTrue(p.sizeDp > 0f)
                }
            }
        }
    }

    @Test
    fun particlesMoveSmoothlyBetweenFrames() {
        val threeDays = 3 * 24 * 3600.0
        FestivalEffect.entries.forEach { effect ->
            repeat(20) { index ->
                val a = festivalParticleAt(effect, index, threeDays)
                val b = festivalParticleAt(effect, index, threeDays + 0.033)
                // 剛好重新進場的那一格除外，其他時候每格只前進一點點
                if (b.travel >= a.travel) {
                    assertTrue(b.travel > a.travel)
                    assertTrue(b.travel - a.travel < 0.01f)
                    assertEquals(a.lateral, b.lateral, 0f)
                    assertTrue(abs(b.swayDp - a.swayDp) < 3f)
                }
            }
        }
    }

    @Test
    fun noiseIsRepeatableAndSpreadOut() {
        assertEquals(particleNoise(5, 3, 9L), particleNoise(5, 3, 9L), 0f)
        assertNotEquals(particleNoise(5, 3, 9L), particleNoise(5, 3, 10L))
        val values = (0 until 400).map { particleNoise(it, 3) }
        assertTrue(values.all { it >= 0f && it < 1f })
        // 分布大致平均，不會全部擠在畫面同一側
        (0 until 4).forEach { quarter ->
            val n = values.count { (it * 4).toInt() == quarter }
            assertTrue("quarter $quarter has $n", n in 60..140)
        }
    }
}
