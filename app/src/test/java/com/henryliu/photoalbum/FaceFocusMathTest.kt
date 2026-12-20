package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FaceFocusMathTest {

    private val eps = 0.001f

    @Test
    fun focusCenter_mergesAllFaces() {
        assertNull(FaceFocusMath.focusCenter(emptyList()))
        val (x, y) = FaceFocusMath.focusCenter(
            listOf(
                NormalizedFaceBox(0.1f, 0.2f, 0.3f, 0.4f),
                NormalizedFaceBox(0.5f, 0.3f, 0.7f, 0.6f)
            )
        )!!
        assertEquals(0.4f, x, eps) // (0.1 + 0.7) / 2
        assertEquals(0.4f, y, eps) // (0.2 + 0.6) / 2
    }

    @Test
    fun cropBias_portraitPhotoInSquare_movesUpToFaceNearTop() {
        // 直式 3:4 照片放進正方形格子：只看得到 75% 高度，臉在上方 20% 處
        val bias = FaceFocusMath.cropBias(FaceFocus(0.5f, 0.2f, 0.75f), containerAspect = 1f)
        assertEquals(0f, bias.horizontal, eps)
        // 可見範圍 0.75，臉置中需從 -0.175 開始 → 夾到 0（最上方）→ bias = -1
        assertEquals(-1f, bias.vertical, eps)
    }

    @Test
    fun cropBias_faceAlreadyCentered_staysCentered() {
        val bias = FaceFocusMath.cropBias(FaceFocus(0.5f, 0.5f, 0.75f), containerAspect = 1f)
        assertEquals(0f, bias.vertical, eps)
    }

    @Test
    fun cropBias_landscapePhoto_shiftsHorizontally() {
        // 橫式 2:1 照片：看得到一半寬度，臉在 x = 0.6 → 起點 0.35 / 可移動 0.5 → bias = 0.4
        val bias = FaceFocusMath.cropBias(FaceFocus(0.6f, 0.5f, 2f), containerAspect = 1f)
        assertEquals(0.4f, bias.horizontal, eps)
        assertEquals(0f, bias.vertical, eps)
    }

    @Test
    fun cropBias_invalidInput_isCentered() {
        assertEquals(CropBias(0f, 0f), FaceFocusMath.cropBias(FaceFocus(0.2f, 0.2f, 0f), 1f))
        assertEquals(0f, FaceFocusMath.axisBias(Float.NaN, 0.5f), eps)
        assertEquals(0f, FaceFocusMath.axisBias(0.2f, 1f), eps)
    }

    @Test
    fun fitPivot_accountsForLetterbox() {
        // 直式 1:2 照片放進 2:1 橫向畫面：照片寬度只佔 1/4，置中 → 左邊留白 0.375
        val pivot = FaceFocusMath.fitPivot(FaceFocus(0.5f, 0.25f, 0.5f), containerAspect = 2f)
        assertEquals(0.5f, pivot.x, eps)
        assertEquals(0.25f, pivot.y, eps)
        val leftFace = FaceFocusMath.fitPivot(FaceFocus(0f, 0.5f, 0.5f), containerAspect = 2f)
        assertEquals(0.375f, leftFace.x, eps)
        // 橫式 2:1 照片放進 1:2 直向畫面：照片高度只佔 1/4，上方留白 0.375
        val wide = FaceFocusMath.fitPivot(FaceFocus(0.5f, 1f, 2f), containerAspect = 0.5f)
        assertEquals(0.625f, wide.y, eps)
    }

    @Test
    fun faceBoxFromEyes_estimatesWholeFace() {
        val box = FaceFocusMath.faceBoxFromEyes(100f, 100f, 20f, imageWidth = 400, imageHeight = 400)
        assertEquals(76f / 400f, box.left, eps)
        assertEquals(80f / 400f, box.top, eps)
        assertEquals(124f / 400f, box.right, eps)
        assertEquals(132f / 400f, box.bottom, eps)
        // 超出照片邊界時夾在 0～1
        val edge = FaceFocusMath.faceBoxFromEyes(5f, 5f, 20f, imageWidth = 100, imageHeight = 100)
        assertEquals(0f, edge.left, eps)
        assertEquals(0f, edge.top, eps)
    }

    @Test
    fun encodeDecode_roundTrips() {
        val focus = FaceFocus(0.25f, 0.75f, 1.5f)
        assertEquals(CachedFocus(focus), FaceFocusMath.decode(FaceFocusMath.encode(focus)))
        assertEquals(CachedFocus(null), FaceFocusMath.decode(FaceFocusMath.encode(null)))
        assertNull(FaceFocusMath.decode(null))
        assertNull(FaceFocusMath.decode("broken"))
    }
}
