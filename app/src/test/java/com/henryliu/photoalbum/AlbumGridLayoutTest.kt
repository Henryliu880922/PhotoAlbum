package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AlbumGridLayoutTest {

    private val zone = ZoneId.of("Asia/Taipei")
    private val formatter = PhotoMonthFormatter("yyyy 年 M 月", zone)

    private fun millis(year: Int, month: Int, day: Int = 15) =
        ZonedDateTime.of(year, month, day, 12, 0, 0, 0, zone).toInstant().toEpochMilli()

    /** 每組張數刻意有滿列、不滿列與只有一張。 */
    private val sizes = listOf(7, 1, 30, 12, 3, 50, 2, 41)
    private val grouped = sizes.flatMapIndexed { i, count -> List(count) { millis(2025, 12 - i) } }
        .let { dates -> groupPhotosByMonth(dates.size, formatter) { dates[it] } }

    /** 逐項模擬 LazyVerticalGrid 的排列，回傳每個項目頂端的位置。 */
    private fun simulatedTops(columns: Int, pitch: Float, headerPitch: Float): List<Float> {
        val tops = mutableListOf<Float>()
        var y = 0f
        sizes.forEach { count ->
            tops += y
            y += headerPitch
            repeat(count) { tops += y + it / columns * pitch }
            y += ((count + columns - 1) / columns) * pitch
        }
        return tops
    }

    @Test
    fun groupsConsecutivePhotosOfTheSameMonth() {
        assertEquals(sizes.runningFold(0, Int::plus).dropLast(1), grouped.sections.map { it.firstPhotoIndex })
        assertEquals("2025 年 12 月", grouped.sections.first().label)
        assertEquals("2025 年 5 月", grouped.sections.last().label)
        assertEquals(0 until 7, grouped.photosIn(0))
        assertEquals(105 until 146, grouped.photosIn(7))
        assertTrue(groupPhotosByMonth(0, formatter) { null }.sections.isEmpty())
    }

    @Test
    fun sameMonthOfAnotherYearAndUnknownDatesGetTheirOwnGroup() {
        val dates = listOf(millis(2025, 8), millis(2024, 8), null, null)
        val sections = groupPhotosByMonth(dates.size, formatter) { dates[it] }.sections
        assertEquals(listOf("2025 年 8 月", "2024 年 8 月", null), sections.map { it.label })
    }

    @Test
    fun repeatedMonthNeverProducesDuplicateKeys() {
        val dates = listOf(millis(2025, 8), millis(2025, 7), millis(2025, 8), millis(2025, 7))
        val keys = groupPhotosByMonth(dates.size, formatter) { dates[it] }.sections.map { it.key }
        assertEquals(4, keys.toSet().size)
    }

    @Test
    fun photoAndItemIndicesRoundTrip() {
        val items = (0 until grouped.photoCount).map(grouped::itemIndexOfPhoto)
        items.forEachIndexed { photo, item -> assertEquals(photo, grouped.photoIndexOfItem(item)) }
        val headers = (0 until grouped.itemCount) - items.toSet()
        assertEquals(sizes.size, headers.size)
        headers.forEach { assertNull(grouped.photoIndexOfItem(it)) }

        val plain = AlbumGridLayout(10)
        assertEquals(6, plain.itemIndexOfPhoto(6))
        assertEquals(6, plain.photoIndexOfItem(6))
        assertNull(plain.photoIndexOfItem(10))
        assertEquals(6, plain.scrollIndexForPhoto(6, 3))
    }

    @Test
    fun scrollingToFirstRowOfAMonthKeepsItsHeading() {
        assertEquals(0, grouped.scrollIndexForPhoto(2, 3))
        assertEquals(grouped.itemIndexOfPhoto(3), grouped.scrollIndexForPhoto(3, 3))
        // 第 2 組只有一張，標題在第 8 項
        assertEquals(8, grouped.scrollIndexForPhoto(7, 3))
    }

    @Test
    fun geometryMatchesTheGridForEveryColumnCount() {
        GRID_COLUMN_OPTIONS.forEach { columns ->
            val tops = simulatedTops(columns, pitch = 102f, headerPitch = 46f)
            val geometry = AlbumGridGeometry(grouped, columns, rowPitchPx = 102f, headerPitchPx = 46f)
            tops.forEachIndexed { item, top -> assertEquals("cols=$columns item=$item", top, geometry.topOfItem(item), 0.01f) }
            var y = 0f
            while (y < geometry.totalHeightPx) {
                val target = geometry.targetAt(y)
                assertEquals("cols=$columns y=$y", y, tops[target.index] + target.offsetPx, 0.51f)
                y += 17f
            }
        }
    }

    @Test
    fun pinchKeepsThePhotoUnderTheFinger() {
        GRID_COLUMN_OPTIONS.forEach { columns ->
            val target = computeAnchoredGridScroll(
                anchorItemIndex = 130, anchorFractionY = 0.3f, fingerYInContentPx = 500f, availableWidthPx = 1078f,
                spacingPx = 2f, nextColumns = columns, totalItems = grouped.photoCount,
                sections = grouped.sections, headerPx = 44f
            )
            val cell = gridCellSizePx(1078f, columns, 2f)
            val tops = simulatedTops(columns, cell + 2f, 46f)
            val photoTop = tops[grouped.itemIndexOfPhoto(130)] - tops[target.index] - target.offsetPx
            assertEquals("cols=$columns", 500f - 0.3f * cell, photoTop, 0.51f)
        }
    }

    @Test
    fun fastScrollCoversBothEndsAndLabelsFollowTheHeadings() {
        val metrics = GridFastScrollMetrics(
            totalItems = grouped.photoCount, columns = 3, rowPitchPx = 102f, spacingPx = 2f, viewportPx = 600f,
            sections = grouped.sections, headerPx = 44f
        )
        for (step in 0..50) {
            val fraction = step / 50f
            val target = metrics.targetAt(fraction)
            assertEquals(fraction, metrics.fractionAt(target.index, target.offsetPx), 0.001f)
        }
        val labels = (0..1000).map { metrics.labelIndexAt(it / 1000f) }
        assertEquals(0, labels.first())
        assertEquals(labels.sorted(), labels)
        assertTrue(labels.last() in grouped.photosIn(sizes.lastIndex))
    }
}
