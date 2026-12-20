package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SlideshowPlaylistTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val today = LocalDate.of(2026, 12, 20)

    private fun millis(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun defaultConfigIsInactive() {
        assertFalse(SlideshowPlaylistConfig().isActive)
        assertTrue(SlideshowPlaylistConfig(source = PlaylistSource.FAVORITES).isActive)
        assertTrue(SlideshowPlaylistConfig(dateRange = PlaylistDateRange.LAST_7_DAYS).isActive)
    }

    @Test
    fun unknownIdsFallBackToDefaults() {
        assertEquals(PlaylistSource.FOLLOW_ALBUM, PlaylistSource.fromId(99))
        assertEquals(PlaylistDateRange.ANY, PlaylistDateRange.fromId(-1))
    }

    @Test
    fun anyRangeHasNoWindow() {
        assertNull(resolvePlaylistDateWindow(SlideshowPlaylistConfig(), today, zone))
    }

    @Test
    fun last7DaysIncludesTodayAndSixDaysBefore() {
        val window = resolvePlaylistDateWindow(
            SlideshowPlaylistConfig(dateRange = PlaylistDateRange.LAST_7_DAYS), today, zone
        )!!
        assertTrue(millis(today) in window)
        assertTrue(millis(today.minusDays(6), hour = 0) in window)
        assertFalse(millis(today.minusDays(7), hour = 23) in window)
    }

    @Test
    fun customRangeIsInclusiveAndOrderIndependent() {
        val start = LocalDate.of(2026, 1, 1)
        val end = LocalDate.of(2026, 3, 31)
        val window = resolvePlaylistDateWindow(
            SlideshowPlaylistConfig(
                dateRange = PlaylistDateRange.CUSTOM,
                customStartEpochDay = end.toEpochDay(),
                customEndEpochDay = start.toEpochDay()
            ),
            today,
            zone
        )!!
        assertTrue(millis(start, hour = 0) in window)
        assertTrue(end.atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli() in window)
        assertFalse(millis(LocalDate.of(2025, 12, 31), hour = 23) in window)
        assertFalse(millis(LocalDate.of(2026, 4, 1), hour = 0) in window)
    }

    @Test
    fun customRangeWithoutDatesDoesNotFilter() {
        assertNull(
            resolvePlaylistDateWindow(
                SlideshowPlaylistConfig(dateRange = PlaylistDateRange.CUSTOM), today, zone
            )
        )
    }

    @Test
    fun filterKeepsFavoritesWithinDateWindow() {
        val dates = mapOf(
            "a" to millis(today),
            "b" to millis(today.minusDays(3)),
            "c" to millis(today.minusDays(40)),
            "d" to millis(today)
        )
        val window = resolvePlaylistDateWindow(
            SlideshowPlaylistConfig(dateRange = PlaylistDateRange.LAST_30_DAYS), today, zone
        )
        val result = filterPlaylistItems(
            items = listOf("a", "b", "c", "d", "e"),
            keyOf = { it },
            source = PlaylistSource.FAVORITES,
            favoriteKeys = setOf("a", "c", "e"),
            dateWindow = window,
            dateOf = { dates[it] }
        )
        // c 超出 30 天、e 沒有日期、b/d 不是最愛
        assertEquals(listOf("a"), result)
    }

    @Test
    fun exifDateUsesDeviceZoneAndRejectsInvalid() {
        assertEquals(
            millis(LocalDate.of(2025, 6, 15), hour = 10),
            parseExifDateTime("2025:06:15 10:00:00", zone)
        )
        assertNull(parseExifDateTime("0000:00:00 00:00:00", zone))
        assertNull(parseExifDateTime("2025-06-15", zone))
        assertNull(parseExifDateTime(null, zone))
    }

    @Test
    fun filterWithoutConditionsKeepsOrder() {
        val items = listOf("x", "y", "z")
        val result = filterPlaylistItems(
            items = items,
            keyOf = { it },
            source = PlaylistSource.FOLDERS,
            favoriteKeys = emptySet(),
            dateWindow = null,
            dateOf = { null }
        )
        assertEquals(items, result)
    }
}
