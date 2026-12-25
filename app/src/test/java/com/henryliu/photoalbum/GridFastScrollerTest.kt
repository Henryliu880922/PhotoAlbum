package com.henryliu.photoalbum

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class GridFastScrollerTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val state = LazyGridState()
    private var clicked = -1

    private fun showGrid(count: Int) {
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    state = state,
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(top = 80.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize().testTag("grid")
                ) {
                    items(count) { index -> Box(Modifier.aspectRatio(1f).clickable { clicked = index }) }
                }
                GridFastScroller(
                    gridState = state,
                    columns = 3,
                    hidden = false,
                    labelAt = { "photo $it" },
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
        rule.waitForIdle()
    }

    /** 輕推格線讓捲軸出現；之後時間由測試控制，捲軸才不會先消失。 */
    private fun revealHandle() {
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("grid").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 150f, durationMillis = 300)
        }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG).assertExists()
    }

    @Test
    fun draggingHandleReachesBothEndsAndShowsLabel() {
        showGrid(1000)
        rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG).assertDoesNotExist()
        revealHandle()

        val handle = rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG)
        handle.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, 100f)) }
        }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("photo 999").assertExists()
        assertFalse(state.canScrollForward)

        handle.performTouchInput { repeat(40) { moveBy(Offset(0f, -100f)) } }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("photo 0").assertExists()
        assertFalse(state.canScrollBackward)

        handle.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(3000)
        rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG).assertDoesNotExist()
    }

    @Test
    fun horizontalSwipeOnHandleDoesNotScroll() {
        showGrid(1000)
        revealHandle()
        rule.mainClock.advanceTimeBy(500)
        val before = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-30f, 0f)) }
            up()
        }
        rule.mainClock.advanceTimeBy(100)
        assertEquals(before, state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
    }

    @Test
    fun rightColumnStaysClickableWhenHandleIsHidden() {
        showGrid(1000)
        rule.onNodeWithTag("grid").performTouchInput {
            down(Offset(right - 5f, 100.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(2, clicked)
    }

    @Test
    fun shortAlbumNeverShowsHandle() {
        showGrid(24)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("grid").performTouchInput { swipeUp(durationMillis = 300) }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag(FAST_SCROLL_HANDLE_TAG).assertDoesNotExist()
    }

    @Test
    fun sortDatesUseFileModifiedAndMediaStoreAddedTimes() {
        Robolectric.setupContentProvider(FakeMediaProvider::class.java, MediaStore.AUTHORITY)
        val file = File.createTempFile("photo", ".jpg")
        try {
            assertTrue(file.setLastModified(1_754_000_000_000L))
            val fileUri = Uri.fromFile(file)
            val known = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "7")
            val unknown = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "8")
            assertEquals(
                mapOf(fileUri.toString() to 1_754_000_000_000L, known.toString() to 1_700_000_000_000L),
                MediaRepository.loadSortDates(RuntimeEnvironment.getApplication(), listOf(fileUri, known, unknown))
            )
        } finally {
            file.delete()
        }
    }

    class FakeMediaProvider : ContentProvider() {
        override fun onCreate() = true
        override fun query(
            uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?
        ): Cursor = MatrixCursor(arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)).apply {
            addRow(arrayOf<Any>(7L, 1_700_000_000L))
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
    }
}
