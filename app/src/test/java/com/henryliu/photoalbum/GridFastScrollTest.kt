package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class GridFastScrollTest {

    // 100 張、3 欄 = 34 列；每列 100 + 2，畫面高 600
    private val metrics = GridFastScrollMetrics(
        totalItems = 100, columns = 3, rowPitchPx = 102f, spacingPx = 2f, viewportPx = 600f
    )

    @Test
    fun maxScrollExcludesTrailingSpacingAndViewport() {
        assertEquals(34 * 102f - 2f - 600f, metrics.maxScrollPx, 0.01f)
        assertTrue(metrics.isUseful)
    }

    @Test
    fun shortOrEmptyAlbumHidesScroller() {
        assertFalse(metrics.copy(totalItems = 18).isUseful)
        val empty = metrics.copy(totalItems = 0)
        assertFalse(empty.isUseful)
        assertEquals(GridScrollTarget(0, 0), empty.targetAt(1f))
        assertEquals(0, empty.labelIndexAt(1f))
    }

    @Test
    fun targetAndFractionRoundTripForEveryColumnCount() {
        GRID_COLUMN_OPTIONS.forEach { columns ->
            val m = metrics.copy(totalItems = 1000, columns = columns)
            for (step in 0..20) {
                val fraction = step / 20f
                val target = m.targetAt(fraction)
                assertEquals(0, target.index % columns)
                assertEquals(fraction, m.fractionAt(target.index, target.offsetPx), 0.001f)
            }
        }
    }

    @Test
    fun outOfRangeFractionIsClamped() {
        assertEquals(metrics.targetAt(0f), metrics.targetAt(-3f))
        assertEquals(metrics.targetAt(1f), metrics.targetAt(5f))
    }

    @Test
    fun labelCoversFirstToLastPhotoInOrder() {
        val indices = (0..1000).map { metrics.labelIndexAt(it / 1000f) }
        assertEquals(0, indices.first())
        assertEquals(99, indices.last())
        assertEquals(indices.sorted(), indices)
    }

    @Test
    fun monthTextFollowsPatternAndTimeZone() {
        val taipei = ZoneId.of("Asia/Taipei")
        val millis = ZonedDateTime.of(2025, 8, 1, 0, 30, 0, 0, taipei).toInstant().toEpochMilli()
        assertEquals("2025 年 8 月", PhotoMonthFormatter("yyyy 年 M 月", taipei).format(millis))
        assertEquals("Aug 2025", PhotoMonthFormatter("MMM yyyy", taipei).format(millis))
        assertEquals("Jul 2025", PhotoMonthFormatter("MMM yyyy", ZoneId.of("UTC")).format(millis))
    }

    @Test
    fun missingDateHasNoMonthText() {
        val formatter = PhotoMonthFormatter("MMM yyyy")
        assertNull(formatter.format(null))
        assertNull(formatter.format(0L))
    }
}
