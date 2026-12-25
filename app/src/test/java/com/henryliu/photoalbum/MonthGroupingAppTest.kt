package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.content.edit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** 組出整個 App 畫面，確認月份標題、開關與捲動位置。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp")
class MonthGroupingAppTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
    private val folder = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MonthGroups"
    )

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        prefs.edit(commit = true) {
            clear()
            putBoolean("has_seen_welcome_guide", true)
            putString("app_language", "zh-TW")
        }
        WhatsNew.markSeen(prefs)
        RuntimeEnvironment.setFontScale(1.5f)
        // 200 張，每張相隔 3 天，最新的是 2025 年 8 月 15 日；8 月有 5 張
        folder.mkdirs()
        val newest = ZonedDateTime.of(2025, 8, 15, 12, 0, 0, 0, ZoneId.systemDefault())
        repeat(200) { i ->
            File(folder, "p$i.jpg").apply {
                writeText("x")
                setLastModified(newest.minusDays(i * 3L).toInstant().toEpochMilli())
            }
        }
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private val grid get() = rule.onNode(hasScrollToIndexAction())

    private fun showApp() {
        rule.setContent { PhotoAlbumApp() }
        rule.waitUntil(10_000) { runCatching { grid.assertExists() }.isSuccess }
        rule.waitForIdle()
    }

    private fun openDisplaySettings() {
        rule.onNodeWithContentDescription(app.getString(R.string.cd_settings)).performClick()
        rule.onNodeWithText(app.getString(R.string.settings_cat_display_summary)).performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** 開關在標題右邊同一列，依高度找最近的那一個。 */
    private fun toggleGrouping() {
        val title = rule.onNodeWithText(app.getString(R.string.group_by_month_title)).performScrollTo()
        val rowCenter = title.fetchSemanticsNode().boundsInRoot.center.y
        val switches = rule.onAllNodes(isToggleable())
        val index = switches.fetchSemanticsNodes().withIndex()
            .minBy { (_, node) -> abs(node.boundsInRoot.center.y - rowCenter) }.index
        switches[index].performClick()
        rule.waitForIdle()
    }

    private fun monthNodes(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun headingsAreOffByDefaultAndAppearAtTheTopWhenTurnedOn() {
        showApp()
        assertEquals(0, monthNodes("2025 年 8 月"))
        openDisplaySettings()
        toggleGrouping()
        assertTrue(prefs.getBoolean(PREF_GROUP_BY_MONTH, false))
        rule.onNodeWithText("2025 年 8 月").assertIsDisplayed()
        rule.onNodeWithText("2025 年 7 月").assertIsDisplayed()
        toggleGrouping()
        assertEquals(0, monthNodes("2025 年 8 月"))
    }

    @Test
    fun jumpToPlayPositionShowsThatMonth() {
        prefs.edit(commit = true) {
            putBoolean(PREF_GROUP_BY_MONTH, true)
            // 第 101 張是 2025-08-15 往前 300 天，即 2024-10-19
            putInt(ViewerPositionStore.KEY_PLAY_INDEX, 100)
        }
        showApp()
        rule.onNodeWithContentDescription(app.getString(R.string.cd_jump_to_play_position)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("2024 年 9 月").assertIsDisplayed()
        assertEquals(0, monthNodes("2025 年 8 月"))
    }

    @Test
    fun fastScrollReachesTheLastMonthAndLabelMatchesItsHeading() {
        prefs.edit(commit = true) { putBoolean(PREF_GROUP_BY_MONTH, true) }
        showApp()
        rule.mainClock.autoAdvance = false
        grid.performTouchInput { swipeUp(startY = centerY, endY = centerY - 150f, durationMillis = 300) }
        rule.mainClock.advanceTimeBy(300)
        val handle = rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG)
        handle.performTouchInput {
            down(center)
            repeat(50) { moveBy(Offset(0f, 100f)) }
        }
        rule.mainClock.advanceTimeBy(600)
        // 第 200 張是 2025-08-15 往前 597 天：一個是標題，一個是捲軸標籤
        assertEquals(2, monthNodes("2023 年 12 月"))
        handle.performTouchInput { repeat(80) { moveBy(Offset(0f, -100f)) } }
        rule.mainClock.advanceTimeBy(600)
        assertEquals(2, monthNodes("2025 年 8 月"))
        handle.performTouchInput { up() }
    }
}
