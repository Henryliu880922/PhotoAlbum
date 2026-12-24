package com.henryliu.photoalbum

import java.time.LocalDate
import java.time.ZoneId

/** 四季動態效果：不需要套用節慶主題，依目前月份決定輪播時的動畫。 */
enum class Season(val effect: FestivalEffect) {
    SPRING(FestivalEffect.SAKURA),
    SUMMER(FestivalEffect.FIREFLIES),
    AUTUMN(FestivalEffect.LEAVES),
    WINTER(FestivalEffect.SNOW);

    companion object {
        const val PREF_KEY = "season_effect_enabled"

        /** 北半球 3～5 月為春天，依序每三個月一季；南半球相反。 */
        fun on(date: LocalDate, southernHemisphere: Boolean = isSouthernHemisphere()): Season {
            val month = if (southernHemisphere) (date.monthValue + 5) % 12 + 1 else date.monthValue
            return when (month) {
                in 3..5 -> SPRING
                in 6..8 -> SUMMER
                in 9..11 -> AUTUMN
                else -> WINTER
            }
        }

        /** 只看系統時區名稱判斷南北半球，不需要定位權限也不需要網路。 */
        fun isSouthernHemisphere(zoneId: String = ZoneId.systemDefault().id): Boolean =
            zoneId in SOUTHERN_ZONES || SOUTHERN_ZONE_PREFIXES.any { zoneId.startsWith(it) }

        private val SOUTHERN_ZONE_PREFIXES = listOf("Australia/", "Antarctica/", "America/Argentina/")
        private val SOUTHERN_ZONES = setOf(
            "Pacific/Auckland", "Pacific/Chatham", "NZ",
            "America/Buenos_Aires", "America/Sao_Paulo", "America/Montevideo", "America/Asuncion",
            "America/Santiago", "America/Punta_Arenas", "America/La_Paz", "America/Lima",
            "Africa/Johannesburg", "Africa/Maseru", "Africa/Mbabane", "Africa/Maputo",
            "Africa/Harare", "Africa/Gaborone", "Africa/Windhoek"
        )
    }
}

/** 動態效果的數量多寡；MEDIUM 與 v1.2.3 的數量相同。 */
enum class EffectIntensity(val key: String, val factor: Float) {
    LOW("low", 0.5f),
    MEDIUM("medium", 1f),
    HIGH("high", 1.6f);

    companion object {
        const val PREF_KEY = "effect_intensity"

        fun fromKey(key: String?): EffectIntensity = entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}
