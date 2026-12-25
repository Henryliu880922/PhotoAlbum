package com.henryliu.photoalbum

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Environment
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.edit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp")
class SlideshowAutoStopTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
    private val folder = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "AutoStop"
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
        folder.mkdirs()
        repeat(5) { File(folder, "p$it.jpg").writeText("x") }
        setBattery(level = 80, plugged = false)
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun setBattery(level: Int, plugged: Boolean) {
        @Suppress("DEPRECATION")
        app.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, level)
                .putExtra(BatteryManager.EXTRA_SCALE, 100)
                .putExtra(BatteryManager.EXTRA_PLUGGED, if (plugged) BatteryManager.BATTERY_PLUGGED_AC else 0)
                .putExtra(
                    BatteryManager.EXTRA_STATUS,
                    if (plugged) BatteryManager.BATTERY_STATUS_CHARGING else BatteryManager.BATTERY_STATUS_DISCHARGING
                )
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun startSlideshow() {
        rule.setContent { PhotoAlbumApp() }
        rule.waitUntil(10_000) { runCatching { rule.onNode(hasScrollToIndexAction()).assertExists() }.isSuccess }
        rule.waitForIdle()
        // 緩慢運鏡比換片間隔長，輪播時動畫不會停，所以改成手動推進時鐘
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription(app.getString(R.string.cd_resume_slideshow)).performClick()
        settle()
    }

    /** 先讓畫面收到剛改變的狀態（例如電量）再推進時鐘，否則時鐘可能先跑完，畫面還沒更新。 */
    private fun settle() {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    /** 監看用開機時間，等待用測試時鐘，兩個一起往前。 */
    private fun passMinutes(minutes: Long) {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))
        rule.mainClock.advanceTimeBy(31_000)
        rule.waitForIdle()
    }

    private fun screenKeptOn() =
        rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    private fun message(reason: AutoStopReason) = rule.onNodeWithText(app.getString(reason.messageRes))

    @Test
    fun timerStopsPlaybackAndLetsTheScreenTurnOff() {
        prefs.edit(commit = true) { putInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 30) }
        startSlideshow()
        passMinutes(28)
        message(AutoStopReason.TIMER).assertDoesNotExist()
        assertTrue(screenKeptOn())

        passMinutes(3)
        message(AutoStopReason.TIMER).assertIsDisplayed()
        assertFalse(screenKeptOn())
        assertTrue(prefs.contains(SlideshowAutoStop.KEY_TIMER_STOPPED_AT))
        val stoppedIndex = prefs.getInt(ViewerPositionStore.KEY_PLAY_INDEX, -1)
        passMinutes(1)
        assertEquals(stoppedIndex, prefs.getInt(ViewerPositionStore.KEY_PLAY_INDEX, -1))

        // 繼續播放會重新計時，並恢復螢幕恆亮
        rule.onNodeWithText(app.getString(R.string.auto_stop_resume)).performClick()
        settle()
        message(AutoStopReason.TIMER).assertDoesNotExist()
        assertTrue(screenKeptOn())
        assertFalse(prefs.contains(SlideshowAutoStop.KEY_TIMER_STOPPED_AT))
        passMinutes(28)
        message(AutoStopReason.TIMER).assertDoesNotExist()
    }

    @Test
    fun nothingStopsWhenBothSettingsAreOff() {
        startSlideshow()
        setBattery(level = 5, plugged = false)
        passMinutes(300)
        message(AutoStopReason.TIMER).assertDoesNotExist()
        message(AutoStopReason.LOW_BATTERY).assertDoesNotExist()
        assertTrue(screenKeptOn())
    }

    @Test
    fun lowBatteryStopsAndPluggingInContinues() {
        prefs.edit(commit = true) {
            putBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, true)
            putBoolean("auto_start_on_charge", true)
        }
        startSlideshow()
        setBattery(level = 20, plugged = false)
        settle()
        message(AutoStopReason.LOW_BATTERY).assertDoesNotExist()
        setBattery(level = 19, plugged = false)
        settle()
        message(AutoStopReason.LOW_BATTERY).assertIsDisplayed()
        rule.onNodeWithText(app.getString(R.string.auto_stop_resume)).assertDoesNotExist()
        assertFalse(screenKeptOn())

        setBattery(level = 19, plugged = true)
        settle()
        message(AutoStopReason.LOW_BATTERY).assertDoesNotExist()
        assertTrue(screenKeptOn())
    }

    @Test
    fun screensaverEndsWhenTimeIsUp() {
        prefs.edit(commit = true) { putInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 60) }
        var stops = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { DreamSlideshowContent(onExitDream = {}, onAutoStop = { stops++ }) }
        settle()
        passMinutes(58)
        assertEquals(0, stops)
        passMinutes(3)
        assertEquals(1, stops)
        assertTrue(prefs.contains(SlideshowAutoStop.KEY_TIMER_STOPPED_AT))
    }

    @Test
    fun screensaverEndsOnLowBatteryWithoutBlockingTheNextOne() {
        prefs.edit(commit = true) { putBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, true) }
        var stops = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { DreamSlideshowContent(onExitDream = {}, onAutoStop = { stops++ }) }
        settle()
        assertEquals(0, stops)
        setBattery(level = 10, plugged = false)
        settle()
        assertEquals(1, stops)
        assertFalse(prefs.contains(SlideshowAutoStop.KEY_TIMER_STOPPED_AT))
    }

    @Test
    fun screensaverIsSkippedOnlyRightAfterATimerStop() {
        val stoppedAt = 1_000_000_000L
        fun skip(afterMs: Long, timeoutMs: Long = 60_000L) =
            SlideshowAutoStop.shouldSkipDream(prefs, timeoutMs, stoppedAt + afterMs)
        assertFalse(skip(0))
        SlideshowAutoStop.markTimerStopped(prefs, stoppedAt)
        assertTrue(skip(61_000))
        assertFalse(skip(121_000))
        assertTrue(skip(121_000, timeoutMs = 600_000L))
        assertFalse(skip(-1))
        // 螢幕設為永不關閉時，不能因此一直擋掉螢幕保護程式
        assertFalse(skip(3 * 3_600_000L, timeoutMs = Int.MAX_VALUE.toLong()))
        SlideshowAutoStop.clearTimerStopped(prefs)
        assertFalse(skip(61_000))
    }

    @Test
    fun remainingTimeAndBatteryRules() {
        assertEquals(30 * 60_000L, SlideshowAutoStop.remainingMillis(5_000L, 30, 5_000L))
        assertEquals(0L, SlideshowAutoStop.remainingMillis(5_000L, 30, 5_000L + 31 * 60_000L))
        assertEquals(0L, SlideshowAutoStop.remainingMillis(SystemClock.elapsedRealtime() + 1, 30, 0L))
        assertTrue(SlideshowAutoStop.isLowBattery(BatteryStatus(level = 19)))
        assertFalse(SlideshowAutoStop.isLowBattery(BatteryStatus(level = 20)))
        // 插著電但充電太慢或系統限制充電時，不算低電量
        assertFalse(SlideshowAutoStop.isLowBattery(BatteryStatus(level = 5, isCharging = false, isPlugged = true)))
    }
}
