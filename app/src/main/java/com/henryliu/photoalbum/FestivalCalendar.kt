package com.henryliu.photoalbum

import android.icu.util.ChineseCalendar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** 節慶與其對應的主題 id（見 ui/theme/Theme.kt 的 ALL_ALBUM_THEMES）。 */
enum class Festival(val themeId: Int) {
    CHRISTMAS(7),
    LUNAR_NEW_YEAR(8),
    MID_AUTUMN(9),
    HALLOWEEN(10),
    NEW_YEAR(11)
}

/** 農曆日期：month 為 1～12（正月 = 1），isLeapMonth 表示閏月。 */
data class LunarDate(val month: Int, val day: Int, val isLeapMonth: Boolean = false)

fun interface LunarDateConverter {
    fun toLunar(date: LocalDate): LunarDate
}

/** 使用系統內建的 ICU 農曆曆法離線換算，不需要網路。 */
object IcuLunarDateConverter : LunarDateConverter {
    override fun toLunar(date: LocalDate): LunarDate {
        val calendar = ChineseCalendar(android.icu.util.TimeZone.getTimeZone("UTC"))
        // 取當天中午（UTC），避免時區換日造成前後一天的誤差
        calendar.timeInMillis = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return LunarDate(
            month = calendar.get(ChineseCalendar.MONTH) + 1,
            day = calendar.get(ChineseCalendar.DAY_OF_MONTH),
            isLeapMonth = calendar.get(ChineseCalendar.IS_LEAP_MONTH) == 1
        )
    }
}

object FestivalCalendar {
    /** 聖誕節：12/1～12/26 */
    private fun isChristmasSeason(date: LocalDate): Boolean =
        date.monthValue == 12 && date.dayOfMonth in 1..26

    /** 萬聖節：10/24～10/31 */
    private fun isHalloweenSeason(date: LocalDate): Boolean =
        date.monthValue == 10 && date.dayOfMonth in 24..31

    /** 跨年：12/27～1/3（接在聖誕節之後；農曆新年最早 1/13 才開始，不會重疊） */
    private fun isNewYearSeason(date: LocalDate): Boolean =
        (date.monthValue == 12 && date.dayOfMonth >= 27) || (date.monthValue == 1 && date.dayOfMonth <= 3)

    /** 農曆新年：除夕前 7 天～元宵節（正月十五） */
    private fun isLunarNewYearSeason(date: LocalDate, lunar: LunarDateConverter): Boolean {
        val today = lunar.toLunar(date)
        if (!today.isLeapMonth && today.month == 1 && today.day in 1..15) return true
        // 往後 8 天內遇到正月初一 → 今天落在「除夕與除夕前 7 天」
        return (1..8L).any { offset ->
            val ahead = lunar.toLunar(date.plusDays(offset))
            !ahead.isLeapMonth && ahead.month == 1 && ahead.day == 1
        }
    }

    /** 中秋節：中秋前 3 天～中秋當天（八月十五） */
    private fun isMidAutumnSeason(date: LocalDate, lunar: LunarDateConverter): Boolean {
        val today = lunar.toLunar(date)
        return !today.isLeapMonth && today.month == 8 && today.day in 12..15
    }

    fun festivalOn(date: LocalDate, lunar: LunarDateConverter = IcuLunarDateConverter): Festival? = when {
        isChristmasSeason(date) -> Festival.CHRISTMAS
        isNewYearSeason(date) -> Festival.NEW_YEAR
        isHalloweenSeason(date) -> Festival.HALLOWEEN
        isLunarNewYearSeason(date, lunar) -> Festival.LUNAR_NEW_YEAR
        isMidAutumnSeason(date, lunar) -> Festival.MID_AUTUMN
        else -> null
    }

    /**
     * 決定實際要套用的主題：開啟自動切換且今天是節慶時用節慶主題，
     * 否則維持使用者自己選的主題（節慶結束後自動換回）。
     */
    fun resolveThemeMode(
        selectedThemeMode: Int,
        autoEnabled: Boolean,
        date: LocalDate,
        lunar: LunarDateConverter = IcuLunarDateConverter
    ): Int {
        if (!autoEnabled) return selectedThemeMode
        return festivalOn(date, lunar)?.themeId ?: selectedThemeMode
    }
}

/** 目前日期；過午夜會自動更新，讓長時間開著的相框也能準時換上或換下節慶主題。 */
@Composable
fun rememberToday(): State<LocalDate> = produceState(initialValue = LocalDate.now()) {
    while (true) {
        val now = LocalDateTime.now()
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
        delay(Duration.between(now, nextMidnight).toMillis().coerceAtLeast(0L) + 1_000L)
        value = LocalDate.now()
    }
}
