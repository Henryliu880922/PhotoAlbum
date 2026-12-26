package com.henryliu.photoalbum

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 檢視照片時的手勢：真實手指點按會微微移動，仍要算點擊；明顯滑動才換照片。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h914dp-port")
class ViewerTapTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var index by mutableIntStateOf(5)
    private var toggles = 0
    private var exits = 0

    @Before
    fun showViewer() {
        rule.setContent {
            SlideshowViewer(
                photoUris = List(10) { Uri.parse("file:///missing/$it.jpg") },
                currentIndex = index,
                isSlideshowRunning = false,
                showOverlay = true,
                onToggleOverlay = { toggles++ },
                onChangeIndex = { index = it },
                onExitViewer = { exits++ }
            )
        }
        rule.waitForIdle()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onRoot().performTouchInput(block)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun slightlyMovingTapStillCounts() {
        touch {
            down(center)
            moveBy(Offset(2f, 1f))
            moveBy(Offset(1f, 2f))
            up()
        }
        assertEquals(1, toggles)
        assertEquals(5, index)
    }

    @Test
    fun slightlyMovingLongPressStillExits() {
        touch {
            down(center)
            moveBy(Offset(2f, 1f))
            advanceEventTime(1_000)
            moveBy(Offset(1f, 0f))
            up()
        }
        assertEquals(1, exits)
    }

    @Test
    fun swipeChangesPhotoWithoutTapping() {
        touch {
            down(center)
            repeat(10) { moveBy(Offset(-20f, 0f)) }
            up()
        }
        assertEquals(6, index)
        assertEquals(0, toggles)
    }
}
