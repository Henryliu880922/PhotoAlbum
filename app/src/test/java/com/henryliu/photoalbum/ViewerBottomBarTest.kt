package com.henryliu.photoalbum

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 檢視照片時底部的說明、分享與最愛按鈕：在手機與平板上都不能互相重疊，也不能往上佔用照片。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerBottomBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var shared = 0
    private var favorited = 0

    private fun checkLayout(fontScale: Float, centered: Boolean) {
        rule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale)
            ) {
                SlideshowViewer(
                    photoUris = List(1247) { Uri.parse("file:///missing/$it.jpg") },
                    currentIndex = 17,
                    isSlideshowRunning = false,
                    showOverlay = true,
                    onToggleOverlay = {},
                    onChangeIndex = {},
                    onExitViewer = {},
                    onToggleFavorite = { favorited++ },
                    onShare = { shared++ }
                )
            }
        }
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val status = rule.onNodeWithText("18 / 1247", substring = true).getUnclippedBoundsInRoot()
        val share = rule.onNodeWithContentDescription("Share photo").getUnclippedBoundsInRoot()
        val favorite = rule.onNodeWithContentDescription("Toggle favorite").getUnclippedBoundsInRoot()

        assertEquals("分享與最愛在同一列", favorite.top.value, share.top.value, 0.5f)
        assertTrue("分享在最愛左邊且不重疊", share.right <= favorite.left)
        assertTrue("說明不蓋到分享按鈕：$status / $share", status.right <= share.left)
        assertTrue("按鈕只佔最底下一列：$share / $root", share.top >= root.height - 80.dp)
        assertTrue("按鈕沒有超出畫面", favorite.right <= root.width && status.left >= 0.dp)
        if (centered) {
            assertEquals("說明在正中央", root.width.value / 2, (status.left + status.right).value / 2, 1f)
        }

        rule.onNodeWithContentDescription("Share photo").performClick()
        rule.onNodeWithContentDescription("Toggle favorite").performClick()
        assertEquals(1, shared)
        assertEquals(1, favorited)
    }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-port")
    fun phone() = checkLayout(fontScale = 1f, centered = false)

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-port")
    fun phoneWithLargeFont() = checkLayout(fontScale = 1.5f, centered = false)

    @Test
    @Config(qualifiers = "en-w914dp-h411dp-land")
    fun phoneLandscapeWithLargeFont() = checkLayout(fontScale = 1.5f, centered = true)

    @Test
    @Config(qualifiers = "en-w800dp-h1280dp-port")
    fun tabletWithLargeFont() = checkLayout(fontScale = 1.5f, centered = true)

    @Test
    @Config(qualifiers = "en-w1280dp-h800dp-land")
    fun tabletLandscape() = checkLayout(fontScale = 1f, centered = true)

    @Test
    fun statusWrapsOnlyAtSpaces() {
        assertEquals("1 / 9 · 長\u2060按 · Tap", ViewerBottomBar.keepWordsTogether("1 / 9 · 長按 · Tap"))
    }
}
