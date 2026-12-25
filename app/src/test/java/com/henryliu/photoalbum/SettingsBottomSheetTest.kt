package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
import org.robolectric.annotation.GraphicsMode

/**
 * 1.2.5 的問題：內容高度剛好接近全螢幕時，往上滑一次之後設定頁就完全點不動。
 * 必須有狀態列高度、真的送出觸控事件，而且滑到一半就放手，才會重現。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h914dp-420dpi")
class SettingsBottomSheetTest {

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
        showSystemBars()
    }

    /** Robolectric 預設沒有狀態列；控制它的類別不是公開的，只能用反射。 */
    private fun showSystemBars() {
        val type = Class.forName("org.robolectric.shadows.SystemUi")
        fun constant(name: String) = type.getDeclaredField(name).apply { isAccessible = true }.get(null)
        val systemUi = type.getDeclaredMethod("systemUiForDefaultDisplay").apply { isAccessible = true }.invoke(null)
        type.declaredMethods.first { it.name == "setBehavior" }.apply { isAccessible = true }
            .invoke(systemUi, constant("STANDARD_STATUS_BAR"), constant("THREE_BUTTON_NAVIGATION"))
    }

    @Suppress("UNCHECKED_CAST")
    private fun topWindow(): View {
        val type = Class.forName("android.view.WindowManagerGlobal")
        val views = type.getDeclaredField("mViews").apply { isAccessible = true }
            .get(type.getMethod("getInstance").invoke(null)) as List<View>
        return views.last()
    }

    private fun touch(points: List<Pair<Float, Float>>, stepMs: Long) {
        val start = SystemClock.uptimeMillis()
        points.forEachIndexed { i, (x, y) ->
            val action = when (i) {
                0 -> MotionEvent.ACTION_DOWN
                points.lastIndex -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            rule.runOnUiThread {
                topWindow().dispatchTouchEvent(MotionEvent.obtain(start, start + i * stepMs, action, x, y, 0))
            }
            rule.mainClock.advanceTimeBy(stepMs)
        }
        rule.waitForIdle()
    }

    private fun swipeUp() {
        val height = topWindow().height
        touch((0..10).map { 400f to height * (0.9f - it * 0.04f) }, 8)
    }

    private fun tap(x: Float, y: Float) = touch(listOf(x to y, x to y), 80)

    @Test
    fun staysTappableAfterSwipingUpAtAnyContentHeight() {
        var contentHeight by mutableIntStateOf(0)
        var clicks = 0
        rule.setContent {
            key(contentHeight) {
                if (contentHeight > 0) {
                    SettingsBottomSheet(onDismissRequest = {}) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            Box(Modifier.fillMaxWidth().height(contentHeight.dp).clickable { clicks++ })
                        }
                    }
                }
            }
        }
        val dead = (700..900 step 5).filter { height ->
            contentHeight = height
            rule.waitForIdle()
            swipeUp()
            clicks = 0
            tap(540f, topWindow().height * 0.6f)
            clicks != 1
        }
        assertEquals("往上滑後點不動的內容高度", emptyList<Int>(), dead)
    }

    private fun categoryOpensAfterSwipingUp(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent { PhotoAlbumApp() }
        rule.onNodeWithContentDescription(app.getString(R.string.cd_settings)).performClick()
        rule.waitForIdle()
        swipeUp()
        val summary = app.getString(SettingsCategory.FRAME.summaryRes)
        val bounds = rule.onAllNodesWithText(summary).fetchSemanticsNodes().single().boundsInWindow
        tap(bounds.center.x, bounds.center.y)
        assertEquals(0, rule.onAllNodesWithText(summary).fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h740dp-420dpi")
    fun categoryOpensOnSmallPhone() = categoryOpensAfterSwipingUp(1f)

    @Test
    @Config(qualifiers = "zh-rTW-w411dp-h935dp-420dpi")
    fun categoryOpensWithLargeFont() = categoryOpensAfterSwipingUp(1.5f)
}
