package com.henryliu.photoalbum

import android.content.Context
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WhatsNewTest {

    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("whats_new_test", Context.MODE_PRIVATE)
    private val version = WhatsNew.NOTES_VERSION

    @Before
    fun clear() = prefs.edit(commit = true) { clear() }

    /** 升版時若忘記更新內容，這裡會失敗。 */
    @Test
    fun notesMatchAppVersion() {
        assertEquals("請更新 WhatsNew.NOTES_VERSION 與 whats_new_items", BuildConfig.VERSION_NAME, version)
    }

    @Test
    fun updatedUserSeesNotesOnce() {
        prefs.edit(commit = true) { putBoolean("has_seen_welcome_guide", true) }
        assertTrue(WhatsNew.shouldShow(prefs, version))
        assertTrue("還沒關掉前仍要顯示", WhatsNew.shouldShow(prefs, version))
        WhatsNew.markSeen(prefs, version)
        assertFalse(WhatsNew.shouldShow(prefs, version))
    }

    @Test
    fun showsAgainAfterNextUpdate() {
        prefs.edit(commit = true) { putBoolean("has_seen_welcome_guide", true) }
        WhatsNew.markSeen(prefs, "1.0.0")
        assertTrue(WhatsNew.shouldShow(prefs, version))
    }

    @Test
    fun freshInstallOnlySeesWelcomeGuide() {
        assertFalse(WhatsNew.shouldShow(prefs, version))
        prefs.edit(commit = true) { putBoolean("has_seen_welcome_guide", true) }
        assertFalse(WhatsNew.shouldShow(prefs, version))
    }

    @Test
    fun staleNotesAreNotShown() {
        prefs.edit(commit = true) { putBoolean("has_seen_welcome_guide", true) }
        assertFalse(WhatsNew.shouldShow(prefs, "99.0.0"))
    }

    @Test
    fun backupNeitherExportsNorOverwritesSeenVersion() {
        WhatsNew.markSeen(prefs, version)
        assertFalse(WhatsNew.KEY_SEEN_VERSION in SettingsBackup.collectSettings(prefs, "system"))
        SettingsBackup.apply(prefs, mapOf(WhatsNew.KEY_SEEN_VERSION to "0.0.1"), emptySet())
        assertEquals(version, prefs.getString(WhatsNew.KEY_SEEN_VERSION, null))
    }

    @Test
    @Config(qualifiers = "en")
    fun englishNotesExist() = assertNotes("month")

    @Test
    @Config(qualifiers = "zh-rTW")
    fun chineseNotesExist() = assertNotes("月份")

    private fun assertNotes(keyword: String) {
        val items = app.resources.getStringArray(R.array.whats_new_items)
        assertTrue(items.isNotEmpty() && items.none { it.isBlank() })
        assertTrue(items.joinToString(), items.any { it.contains(keyword, ignoreCase = true) })
    }
}
