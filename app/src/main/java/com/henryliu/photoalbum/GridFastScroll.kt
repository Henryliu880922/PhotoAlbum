package com.henryliu.photoalbum

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * 首頁格線的快速捲動換算；所有長度都是像素。
 *
 * @param totalItems 照片張數，不含月份標題
 * @param rowPitchPx 一列的高度加上列距
 * @param viewportPx 扣除上下內距後，看得到照片的高度
 * @param sections 依月份分組時的各組；沒有分組時是空的
 * @param headerPx 月份標題的高度
 */
data class GridFastScrollMetrics(
    val totalItems: Int,
    val columns: Int,
    val rowPitchPx: Float,
    val spacingPx: Float,
    val viewportPx: Float,
    val sections: List<MonthSection> = emptyList(),
    val headerPx: Float = 0f
) {
    private val geometry =
        AlbumGridGeometry(AlbumGridLayout(totalItems, sections), columns, rowPitchPx, headerPx + spacingPx)

    /** 從最頂端捲到最底端的總距離。 */
    val maxScrollPx: Float = (geometry.totalHeightPx - spacingPx - viewportPx).coerceAtLeast(0f)

    /** 內容超過兩個畫面高才值得顯示快速捲軸。 */
    val isUseful: Boolean = viewportPx > 0f && maxScrollPx >= viewportPx

    /** 目前捲動位置佔全部的比例（0 = 最頂端，1 = 最底端）。 */
    fun fractionAt(firstVisibleIndex: Int, firstVisibleOffsetPx: Int): Float {
        if (maxScrollPx <= 0f) return 0f
        return ((geometry.topOfItem(firstVisibleIndex) + firstVisibleOffsetPx) / maxScrollPx).coerceIn(0f, 1f)
    }

    /** 捲軸拖到 [fraction] 時，格線要捲到的位置。 */
    fun targetAt(fraction: Float): GridScrollTarget = geometry.targetAt(fraction.coerceIn(0f, 1f) * maxScrollPx)

    /**
     * 捲軸在 [fraction] 時，用哪一張照片的日期當年月標籤：最頂端是第一張，最底端是最後一張。
     * 分組時改用畫面上同一高度的那一組，標籤才會和看到的月份標題一致。
     */
    fun labelIndexAt(fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        if (sections.isNotEmpty()) return geometry.photoAt(f * (geometry.totalHeightPx - spacingPx))
        return (f * totalItems).toInt().coerceIn(0, (totalItems - 1).coerceAtLeast(0))
    }
}

/** 把照片時間轉成年月文字；[pattern] 來自字串資源，中英文介面各用自己的寫法。 */
class PhotoMonthFormatter(pattern: String, private val zone: ZoneId = ZoneId.systemDefault()) {
    // 月份名稱只有英文寫法用得到，中文寫法全是數字，所以固定用英文 Locale
    private val formatter = DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH)

    fun format(epochMillis: Long?): String? = localDateTime(epochMillis)?.let(formatter::format)

    /** 同一個月的照片得到相同的數字，用來分組；沒有日期時為 null。 */
    fun monthNumber(epochMillis: Long?): Int? = localDateTime(epochMillis)?.let { it.year * 12 + it.monthValue - 1 }

    private fun localDateTime(epochMillis: Long?): ZonedDateTime? {
        if (epochMillis == null || epochMillis <= 0L) return null
        return Instant.ofEpochMilli(epochMillis).atZone(zone)
    }
}
