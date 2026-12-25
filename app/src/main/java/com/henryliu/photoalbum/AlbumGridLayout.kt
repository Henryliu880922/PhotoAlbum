package com.henryliu.photoalbum

/** 首頁依月份分組的開關（預設關閉）。 */
const val PREF_GROUP_BY_MONTH = "grid_group_by_month"

/**
 * 首頁「依月份分組」的一組照片。
 *
 * @param firstPhotoIndex 這一組第一張照片在相簿中的索引
 * @param label 標題文字，例如「2025 年 8 月」；照片沒有日期時為 null
 * @param key 格線用的識別值，同一份排列中不會重複
 */
data class MonthSection(val firstPhotoIndex: Int, val label: String?, val key: String)

/**
 * 首頁格線的內容排列。分組時每組照片前面多一個標題項目，所以格線的項目索引和照片索引不同，
 * 兩者一律透過這裡換算；沒有分組時 [sections] 是空的，兩種索引相同。
 */
data class AlbumGridLayout(val photoCount: Int, val sections: List<MonthSection> = emptyList()) {

    val itemCount: Int get() = photoCount + sections.size

    /** 第 [section] 組包含的照片索引。 */
    fun photosIn(section: Int): IntRange =
        sections[section].firstPhotoIndex until (sections.getOrNull(section + 1)?.firstPhotoIndex ?: photoCount)

    /** 照片在格線中的項目索引。 */
    fun itemIndexOfPhoto(photoIndex: Int): Int =
        photoIndex + 1 + lastSectionWhere { _, first -> first <= photoIndex }

    /** 格線項目對應的照片索引；標題項目回傳 null。 */
    fun photoIndexOfItem(itemIndex: Int): Int? {
        val section = lastSectionWhere { s, first -> first + s <= itemIndex }
        if (section >= 0 && sections[section].firstPhotoIndex + section == itemIndex) return null
        return (itemIndex - section - 1).takeIf { it in 0 until photoCount }
    }

    /** 要捲到某張照片時的項目索引：照片在該月第一列時改捲到標題，標題才不會被切掉。 */
    fun scrollIndexForPhoto(photoIndex: Int, columns: Int): Int {
        val item = itemIndexOfPhoto(photoIndex)
        val section = lastSectionWhere { _, first -> first <= photoIndex }
        if (section < 0) return item
        val first = sections[section].firstPhotoIndex
        return if (photoIndex - first < columns) first + section else item
    }

    /** 符合條件的最後一組（條件必須是前面成立、後面不成立）；都不成立時回傳 -1。 */
    private inline fun lastSectionWhere(matches: (section: Int, firstPhotoIndex: Int) -> Boolean): Int {
        var low = 0
        var high = sections.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (matches(mid, sections[mid].firstPhotoIndex)) low = mid + 1 else high = mid
        }
        return low - 1
    }
}

/**
 * 依照片時間分成每月一組。照片本來就照這個時間排序，所以只要月份和前一張不同就開新的一組。
 *
 * @param dateAt 第 N 張照片排序所用的時間，必須和快速捲軸的年月用同一份資料
 */
fun groupPhotosByMonth(
    photoCount: Int,
    formatter: PhotoMonthFormatter,
    dateAt: (Int) -> Long?
): AlbumGridLayout {
    val sections = mutableListOf<MonthSection>()
    val usedKeys = HashMap<String, Int>()
    var previousMonth: Int? = null
    for (index in 0 until photoCount) {
        val date = dateAt(index)
        val month = formatter.monthNumber(date)
        if (index > 0 && month == previousMonth) continue
        previousMonth = month
        // 照片時間剛好在排序後被改掉時，同一個月可能出現兩次；識別值重複會讓格線閃退，所以加上次數
        val base = "month-$month"
        val count = (usedKeys[base] ?: 0) + 1
        usedKeys[base] = count
        sections += MonthSection(index, formatter.format(date), if (count == 1) base else "$base-$count")
    }
    return AlbumGridLayout(photoCount, sections)
}

/**
 * 格線內容的垂直位置換算，長度都是像素；從第一個項目的頂端起算。
 *
 * @param rowPitchPx 一列照片的高度加上列距
 * @param headerPitchPx 月份標題的高度加上列距
 */
class AlbumGridGeometry(
    private val layout: AlbumGridLayout,
    private val columns: Int,
    private val rowPitchPx: Float,
    headerPitchPx: Float
) {
    private val isGrouped = layout.sections.isNotEmpty()
    private val headerPx = if (isGrouped) headerPitchPx else 0f
    // 沒有分組時視為只有一組、沒有標題
    private val groupCount = if (isGrouped) layout.sections.size else 1
    private val tops = FloatArray(groupCount + 1).also { tops ->
        for (group in 0 until groupCount) {
            tops[group + 1] = tops[group] + headerPx + rowsIn(group) * rowPitchPx
        }
    }

    /** 全部內容的高度，包含最後一列後面的列距。 */
    val totalHeightPx: Float = tops[groupCount]

    fun topOfPhoto(photoIndex: Int): Float {
        val group = lastGroupWhere { firstPhotoIn(it) <= photoIndex }
        return tops[group] + headerPx + (photoIndex - firstPhotoIn(group)) / columns * rowPitchPx
    }

    fun topOfItem(itemIndex: Int): Float {
        layout.photoIndexOfItem(itemIndex)?.let { return topOfPhoto(it) }
        return tops[lastGroupWhere { firstPhotoIn(it) + it <= itemIndex }]
    }

    /** 捲動 [scrollPx] 時，最上面那一列的項目索引與已捲過的高度。 */
    fun targetAt(scrollPx: Float): GridScrollTarget {
        if (layout.photoCount <= 0 || rowPitchPx <= 0f) return GridScrollTarget(0, 0)
        val scroll = scrollPx.coerceAtLeast(0f)
        val group = lastGroupWhere { tops[it] <= scroll }
        val inGroup = scroll - tops[group]
        if (inGroup < headerPx) return GridScrollTarget(firstPhotoIn(group) + group, Math.round(inGroup))
        val row = rowAt(group, inGroup)
        val photo = (firstPhotoIn(group) + row * columns).coerceIn(0, layout.photoCount - 1)
        return GridScrollTarget(layout.itemIndexOfPhoto(photo), Math.round(inGroup - headerPx - row * rowPitchPx))
    }

    /** 內容高度 [y] 處那一列的第一張照片；落在標題上時是該組的第一張。 */
    fun photoAt(y: Float): Int {
        if (layout.photoCount <= 0 || rowPitchPx <= 0f) return 0
        val group = lastGroupWhere { tops[it] <= y }
        return (firstPhotoIn(group) + rowAt(group, y - tops[group]) * columns).coerceIn(0, layout.photoCount - 1)
    }

    private fun rowAt(group: Int, inGroupPx: Float): Int =
        ((inGroupPx - headerPx) / rowPitchPx).toInt().coerceIn(0, (rowsIn(group) - 1).coerceAtLeast(0))

    private fun firstPhotoIn(group: Int): Int = if (isGrouped) layout.sections[group].firstPhotoIndex else 0

    private fun rowsIn(group: Int): Int {
        val end = if (group + 1 < groupCount) firstPhotoIn(group + 1) else layout.photoCount
        return ((end - firstPhotoIn(group)).coerceAtLeast(0) + columns - 1) / columns
    }

    /** 符合條件的最後一組，至少回傳第 0 組。 */
    private inline fun lastGroupWhere(matches: (Int) -> Boolean): Int {
        var low = 1
        var high = groupCount
        while (low < high) {
            val mid = (low + high) ushr 1
            if (matches(mid)) low = mid + 1 else high = mid
        }
        return low - 1
    }
}
