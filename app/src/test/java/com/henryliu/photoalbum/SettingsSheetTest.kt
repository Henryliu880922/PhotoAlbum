package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 實際組出整個 App 畫面，確認更新後設定面板點得動。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class SettingsSheetTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        prefs.edit(commit = true) {
            clear()
            putBoolean("has_seen_welcome_guide", true)
        }
    }

    private fun text(id: Int, vararg args: Any) = app.getString(id, *args)

    private fun openEveryCategory() {
        rule.onNodeWithContentDescription(text(R.string.cd_settings)).performClick()
        SettingsCategory.entries.forEach { category ->
            rule.onNodeWithText(text(category.summaryRes)).performScrollTo().performClick()
            rule.waitForIdle()
            assertEquals(category.name, 0, rule.onAllNodesWithText(text(category.summaryRes)).fetchSemanticsNodes().size)
            rule.onNodeWithContentDescription(text(R.string.cd_settings_back)).performScrollTo().performClick()
        }
    }

    @Test
    fun settingsWorkAfterDismissingWhatsNew() {
        rule.setContent { PhotoAlbumApp() }
        rule.onNodeWithText(text(R.string.whats_new_confirm)).assertIsDisplayed().performClick()
        rule.onNodeWithText(text(R.string.whats_new_confirm)).assertDoesNotExist()
        openEveryCategory()
    }

    @Test
    fun settingsWorkWhenWhatsNewAlreadySeen() {
        WhatsNew.markSeen(prefs)
        rule.setContent { PhotoAlbumApp() }
        openEveryCategory()
    }
}
