package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** 從設定的「其他 → 關於此程式」實際按下隱私權政策按鈕。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class PrivacyPolicyTest {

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
        WhatsNew.markSeen(prefs)
    }

    private fun tapPrivacyPolicy(label: String) {
        rule.setContent { PhotoAlbumApp() }
        rule.onNodeWithContentDescription(app.getString(R.string.cd_settings)).performClick()
        rule.onNodeWithText(app.getString(SettingsCategory.OTHER.summaryRes)).performScrollTo().performClick()
        rule.onNodeWithText(label).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun assertOpensPolicyPage() {
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://henryliu880922.github.io/App-policies/photoalbum/", intent.dataString)
        // 不指定 App，交給系統預設的瀏覽器
        assertNull(intent.`package`)
        assertNull(intent.component)
    }

    @Test
    fun opensPolicyPageInEnglish() {
        tapPrivacyPolicy("Privacy Policy")
        assertOpensPolicyPage()
    }

    @Test
    @Config(qualifiers = "zh-rTW-w411dp-h891dp")
    fun opensPolicyPageInChinese() {
        tapPrivacyPolicy("隱私權政策")
        assertOpensPolicyPage()
    }

    @Test
    fun showsMessageInsteadOfCrashingWithoutBrowser() {
        // 沒有任何 App 能處理時，讓系統照實丟出 ActivityNotFoundException
        shadowOf(app).checkActivities(true)
        tapPrivacyPolicy("Privacy Policy")
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals(app.getString(R.string.privacy_policy_open_failed), ShadowToast.getTextOfLatestToast())
    }
}
