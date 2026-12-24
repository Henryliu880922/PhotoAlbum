package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class FestivalCalendarTest {

    // 2026 年：正月初一 = 2/17（除夕 2/16），中秋 = 9/25
    private val lunarNewYear = LocalDate.of(2026, 2, 17)
    private val midAutumn = LocalDate.of(2026, 9, 25)

    /** 測試用農曆換算：只模擬 2026 年春節與中秋前後的農曆日期。 */
    private val fakeLunar = LunarDateConverter { date ->
        val fromNewYear = ChronoUnit.DAYS.between(lunarNewYear, date).toInt()
        val fromMidAutumn = ChronoUnit.DAYS.between(midAutumn, date).toInt()
        when {
            fromNewYear in 0..29 -> LunarDate(1, fromNewYear + 1)
            fromNewYear in -30..-1 -> LunarDate(12, 31 + fromNewYear)
            fromMidAutumn in -14..14 -> LunarDate(8, 15 + fromMidAutumn)
            else -> LunarDate(5, 1)
        }
    }

    private fun festival(y: Int, m: Int, d: Int) =
        FestivalCalendar.festivalOn(LocalDate.of(y, m, d), fakeLunar)

    @Test
    fun christmas_coversDecember1To26() {
        assertNull(festival(2026, 11, 30))
        assertEquals(Festival.CHRISTMAS, festival(2026, 12, 1))
        assertEquals(Festival.CHRISTMAS, festival(2026, 12, 25))
        assertEquals(Festival.CHRISTMAS, festival(2026, 12, 26))
        assertEquals(Festival.NEW_YEAR, festival(2026, 12, 27))
    }

    @Test
    fun newYear_coversDecember27ToJanuary3AcrossYears() {
        for (year in listOf(2026, 2030)) {
            assertEquals(Festival.NEW_YEAR, festival(year, 12, 27))
            assertEquals(Festival.NEW_YEAR, festival(year, 12, 31))
            assertEquals(Festival.NEW_YEAR, festival(year + 1, 1, 1))
            assertEquals(Festival.NEW_YEAR, festival(year + 1, 1, 3))
            assertNull(festival(year + 1, 1, 4))
        }
    }

    @Test
    fun halloween_coversOctober24To31() {
        assertNull(festival(2026, 10, 23))
        assertEquals(Festival.HALLOWEEN, festival(2026, 10, 24))
        assertEquals(Festival.HALLOWEEN, festival(2026, 10, 31))
        assertNull(festival(2026, 11, 1))
    }

    @Test
    fun lunarNewYear_coversSevenDaysBeforeEveToLanternFestival() {
        // 除夕 2/16，前 7 天 = 2/9 開始；元宵（正月十五）= 3/3
        assertNull(festival(2026, 2, 8))
        assertEquals(Festival.LUNAR_NEW_YEAR, festival(2026, 2, 9))
        assertEquals(Festival.LUNAR_NEW_YEAR, festival(2026, 2, 16))
        assertEquals(Festival.LUNAR_NEW_YEAR, festival(2026, 2, 17))
        assertEquals(Festival.LUNAR_NEW_YEAR, festival(2026, 3, 3))
        assertNull(festival(2026, 3, 4))
    }

    @Test
    fun midAutumn_coversThreeDaysBeforeToFestivalDay() {
        assertNull(festival(2026, 9, 21))
        assertEquals(Festival.MID_AUTUMN, festival(2026, 9, 22))
        assertEquals(Festival.MID_AUTUMN, festival(2026, 9, 25))
        assertNull(festival(2026, 9, 26))
    }

    @Test
    fun leapMonth_isNotTreatedAsFestival() {
        val leapEighthMonth = LunarDateConverter { LunarDate(8, 15, isLeapMonth = true) }
        assertNull(FestivalCalendar.festivalOn(LocalDate.of(2026, 7, 1), leapEighthMonth))
    }

    @Test
    fun resolveThemeMode_usesFestivalThemeOnlyWhenEnabled() {
        val christmasDay = LocalDate.of(2026, 12, 25)
        val ordinaryDay = LocalDate.of(2026, 6, 1)
        // 關閉時維持使用者選的主題
        assertEquals(3, FestivalCalendar.resolveThemeMode(3, autoEnabled = false, date = christmasDay, lunar = fakeLunar))
        // 開啟且是節慶 → 節慶主題
        assertEquals(Festival.CHRISTMAS.themeId, FestivalCalendar.resolveThemeMode(3, autoEnabled = true, date = christmasDay, lunar = fakeLunar))
        // 開啟但非節慶 → 換回使用者選的主題
        assertEquals(3, FestivalCalendar.resolveThemeMode(3, autoEnabled = true, date = ordinaryDay, lunar = fakeLunar))
    }

    @Test
    fun festivalThemeIds_matchThemeList() {
        val ids = com.henryliu.photoalbum.ui.theme.ALL_ALBUM_THEMES.map { it.id }.toSet()
        Festival.entries.forEach { assertEquals(true, it.themeId in ids) }
    }
}
