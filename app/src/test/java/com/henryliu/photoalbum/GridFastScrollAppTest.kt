package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.content.edit
import org.junit.After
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

/** 組出整個 App 畫面，確認拖曳捲軸時顯示的年月和首頁排序一致。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp")
class GridFastScrollAppTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = RuntimeEnvironment.getApplication()
    private val folder = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "FastScroll"
    )

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        val prefs = app.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
        prefs.edit(commit = true) {
            clear()
            putBoolean("has_seen_welcome_guide", true)
            putString("app_language", "zh-TW")
        }
        WhatsNew.markSeen(prefs)
        // 200 張，每張相隔 3 天，最新的是 2025 年 8 月 15 日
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

    @Test
    fun labelShowsNewestMonthAtTopAndOldestAtBottom() {
        RuntimeEnvironment.setFontScale(1.5f)
        rule.setContent { PhotoAlbumApp() }
        val grid = rule.onNode(hasScrollToIndexAction())
        rule.waitUntil(10_000) { runCatching { grid.assertExists() }.isSuccess }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        grid.performTouchInput { swipeUp(startY = centerY, endY = centerY - 150f, durationMillis = 300) }
        rule.mainClock.advanceTimeBy(300)
        val handle = rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG)
        handle.performTouchInput {
            down(center)
            repeat(30) { moveBy(Offset(0f, -100f)) }
        }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("2025 年 8 月").assertExists()

        handle.performTouchInput { repeat(50) { moveBy(Offset(0f, 100f)) } }
        rule.mainClock.advanceTimeBy(300)
        // 第 200 張是 2025-08-15 往前 597 天
        rule.onNodeWithText("2023 年 12 月").assertExists()
        handle.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(3000)
        assert(rule.onAllNodesWithTag(FAST_SCROLL_HANDLE_TAG).fetchSemanticsNodes().isEmpty())
    }
}
