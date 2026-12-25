package com.henryliu.photoalbum

import android.content.Context
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsBackupTest {

    private val prefs = RuntimeEnvironment.getApplication()
        .getSharedPreferences("backup_test", Context.MODE_PRIVATE)

    @Before
    fun clear() = prefs.edit(commit = true) { clear() }

    private fun parsed(text: String) = (SettingsBackup.parse(text) as BackupParseResult.Success).data

    @Test
    fun roundTripKeepsSettingsAndFavorites() {
        val playlist = SlideshowPlaylistConfig(
            source = PlaylistSource.FOLDERS,
            folders = setOf("DCIM/旅行"),
            dateRange = PlaylistDateRange.CUSTOM,
            customStartEpochDay = 20_000L,
            customEndEpochDay = 20_100L
        )
        prefs.edit(commit = true) {
            putStringSet("hidden_folders", setOf("Pictures/Screenshots", "Download"))
            putInt("slideshow_seconds", 30)
            putBoolean(AmbientBrightness.PREF_KEY, true)
            putBoolean(PREF_GROUP_BY_MONTH, true)
            putInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 120)
            putBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, true)
            putInt("theme_mode", 7)
            putString(SlideTransition.PREF_KEY, "zoom")
        }
        SlideshowPlaylistStore.save(prefs, playlist)
        val favorites = listOf(
            PhotoIdentity("IMG_1.jpg", "DCIM/Camera", 5_000_000_000L, "2026:12:01 10:00:00"),
            PhotoIdentity("照片.png", "Download", 12L, null)
        )
        val text = SettingsBackup.encode(
            SettingsBackupData(SettingsBackup.collectSettings(prefs, "en"), favorites), "1.2.5"
        )

        prefs.edit(commit = true) { clear() }
        val data = parsed(text)
        assertEquals(favorites, data.favorites)
        SettingsBackup.apply(prefs, data.settings, setOf("content://a/1"))

        assertEquals(setOf("Pictures/Screenshots", "Download"), prefs.getStringSet("hidden_folders", null))
        assertEquals(30, prefs.getInt("slideshow_seconds", 5))
        assertTrue(prefs.getBoolean(AmbientBrightness.PREF_KEY, false))
        assertTrue(prefs.getBoolean(PREF_GROUP_BY_MONTH, false))
        assertEquals(120, prefs.getInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 0))
        assertTrue(prefs.getBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, false))
        assertEquals(7, prefs.getInt("theme_mode", 0))
        assertEquals("zoom", prefs.getString(SlideTransition.PREF_KEY, null))
        assertEquals("en", prefs.getString("app_language", null))
        assertEquals(playlist, SlideshowPlaylistStore.load(prefs))
        assertEquals(setOf("content://a/1"), FavoritesStore.load(prefs))
    }

    @Test
    fun applyResetsMissingSettingsAndPositionsButKeepsFavorites() {
        prefs.edit(commit = true) {
            putBoolean("slideshow_shuffle", true)
            putInt(ViewerPositionStore.KEY_PLAY_INDEX, 42)
            putBoolean("has_seen_welcome_guide", true)
        }
        FavoritesStore.toggle(prefs, "file:///old.jpg")
        SettingsBackup.apply(prefs, mapOf("slideshow_seconds" to 10), setOf("file:///new.jpg"))
        assertFalse(prefs.contains("slideshow_shuffle"))
        assertFalse(prefs.contains(ViewerPositionStore.KEY_PLAY_INDEX))
        assertTrue(prefs.getBoolean("has_seen_welcome_guide", false))
        assertEquals(setOf("file:///old.jpg", "file:///new.jpg"), FavoritesStore.load(prefs))
    }

    @Test
    fun positionsAndFavoriteUrisAreNotExported() {
        prefs.edit(commit = true) { putInt(ViewerPositionStore.KEY_PLAY_INDEX, 42) }
        SlideshowAutoStop.markTimerStopped(prefs)
        FavoritesStore.toggle(prefs, "content://a/1")
        assertEquals(setOf("app_language"), SettingsBackup.collectSettings(prefs, "system").keys)
    }

    @Test
    fun rejectsBadFiles() {
        listOf("", "not json", "[]", "{}", """{"format":"other","schema":1,"settings":{}}""",
            """{"format":"photoalbum-backup","schema":1}""").forEach {
            assertEquals(it, BackupParseResult.Invalid, SettingsBackup.parse(it))
        }
        assertEquals(
            BackupParseResult.TooNew,
            SettingsBackup.parse("""{"format":"photoalbum-backup","schema":99,"settings":{}}""")
        )
    }

    @Test
    fun dropsUnknownWrongTypeAndOutOfRangeValues() {
        val data = parsed(
            """{"format":"photoalbum-backup","schema":1,"settings":{
              "slideshow_seconds":0,"slideshow_stop_timer_minutes":45,"night_sleep_start_hour":24,"theme_mode":999,"grid_columns_portrait":50,
              "sort_newest_first":"yes","hidden_folders":"DCIM","playlist_custom_start_day":99999999999,
              "app_language":"xx","unknown_key":1,"slideshow_shuffle":true},
              "favorites":[{"folder":"x"},"bad",{"name":"a.jpg"}]}"""
        )
        assertEquals(mapOf<String, Any>("slideshow_shuffle" to true), data.settings)
        assertEquals(listOf(PhotoIdentity("a.jpg", "", 0L, null)), data.favorites)
    }

    private fun photo(uri: String, name: String, folder: String, size: Long, taken: String? = null) =
        DevicePhoto(uri, name, folder, size) { taken }

    private fun match(target: PhotoIdentity, vararg photos: DevicePhoto) =
        matchFavorites(listOf(target), photos.toList()).single()?.uri

    @Test
    fun matchesByNameAndSizeThenFolder() {
        val target = PhotoIdentity("IMG_1.JPG", "DCIM/Camera", 100L, null)
        assertEquals("b", match(target, photo("a", "IMG_1.jpg", "DCIM/Camera", 99L), photo("b", "img_1.jpg", "Pictures", 100L)))
        assertEquals("b", match(target, photo("a", "IMG_1.JPG", "Pictures", 100L), photo("b", "IMG_1.JPG", "DCIM/Camera", 100L)))
    }

    @Test
    fun matchesByCaptureTimeWhenResizedOrRenamed() {
        val taken = "2026:12:01 10:00:00"
        val target = PhotoIdentity("IMG_1.jpg", "DCIM/Camera", 100L, taken)
        assertEquals("a", match(target, photo("a", "IMG_1.jpg", "Download", 50L, taken)))
        assertEquals("a", match(target, photo("a", "holiday.jpg", "Download", 100L, taken)))
    }

    @Test
    fun doesNotGuessWhenOnlyTheNameMatches() {
        val target = PhotoIdentity("IMG_1.jpg", "DCIM/Camera", 100L, null)
        assertNull(match(target, photo("a", "IMG_1.jpg", "DCIM/Camera", 50L, "2020:01:01 00:00:00")))
        assertNull(match(target))
    }
}
