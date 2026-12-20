package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GridColumnUtilsTest {

    @Test
    fun gridColumnOptions_containsTwoThroughEight() {
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8), GRID_COLUMN_OPTIONS)
    }

    @Test
    fun clampGridColumns_respectsBounds() {
        assertEquals(2, clampGridColumns(-5))
        assertEquals(2, clampGridColumns(1))
        assertEquals(5, clampGridColumns(5))
        assertEquals(8, clampGridColumns(8))
        assertEquals(8, clampGridColumns(12))
    }

    @Test
    fun resolvePinchGridColumnStep_handlesThresholdsAndInvalidValues() {
        assertEquals(-1, resolvePinchGridColumnStep(PINCH_ZOOM_IN_THRESHOLD))
        assertEquals(-1, resolvePinchGridColumnStep(1.5f))
        assertEquals(1, resolvePinchGridColumnStep(PINCH_ZOOM_OUT_THRESHOLD))
        assertEquals(1, resolvePinchGridColumnStep(0.6f))
        assertEquals(0, resolvePinchGridColumnStep(1.0f))
        assertEquals(0, resolvePinchGridColumnStep(1.12f))
        assertEquals(0, resolvePinchGridColumnStep(0.90f))
        assertEquals(0, resolvePinchGridColumnStep(0f))
        assertEquals(0, resolvePinchGridColumnStep(-1.2f))
        assertEquals(0, resolvePinchGridColumnStep(Float.NaN))
        assertEquals(0, resolvePinchGridColumnStep(Float.POSITIVE_INFINITY))
    }

    @Test
    fun applyGridColumnStep_clampsAtBoundaries() {
        assertEquals(2, applyGridColumnStep(2, -1))
        assertEquals(3, applyGridColumnStep(4, -1))
        assertEquals(4, applyGridColumnStep(3, 1))
        assertEquals(8, applyGridColumnStep(8, 1))
        assertEquals(7, applyGridColumnStep(8, -1))
    }

    @Test
    fun computePinchPreviewScale_appliesDampingAndBoundaryResistance() {
        assertEquals(1f, computePinchPreviewScale(1f, 4), 0.0001f)
        assertEquals(1f, computePinchPreviewScale(Float.NaN, 4), 0.0001f)
        assertEquals(1f, computePinchPreviewScale(-0.5f, 4), 0.0001f)

        val normalIn = computePinchPreviewScale(1.15f, 4)
        assertTrue(normalIn > 1.05f && normalIn <= 1.16f)

        val normalOut = computePinchPreviewScale(0.86f, 4)
        assertTrue(normalOut < 0.95f && normalOut >= 0.86f)

        // 已達 2 欄仍嘗試放大時啟動阻尼（不超過 1.05）
        assertEquals(1.05f, computePinchPreviewScale(1.8f, 2), 0.0001f)
        // 已達 8 欄仍嘗試縮小時啟動阻尼（不低於 0.95）
        assertEquals(0.95f, computePinchPreviewScale(0.4f, 8), 0.0001f)
    }

    @Test
    fun gridCellSize_roundTripsWithAvailableWidth() {
        // 4 欄、間距 2px、每格 268px → 可用寬度 1078px
        assertEquals(1078f, gridAvailableWidthPx(268f, 4, 2f), 0.001f)
        assertEquals(268f, gridCellSizePx(1078f, 4, 2f), 0.001f)
        // 換成 3 欄：(1078 - 4) / 3
        assertEquals(358f, gridCellSizePx(1078f, 3, 2f), 0.001f)
    }

    @Test
    fun computeAnchoredGridScroll_keepsAnchorPhotoUnderFinger() {
        // 4 欄：每格 268px、列距 270px；第 41 張在第 10 列（頂端 2700px）
        // 手指在 y=1000、照片正中央 → 照片頂端應落在 1000 - 134 = 866px
        val target = computeAnchoredGridScroll(
            anchorItemIndex = 41,
            anchorFractionY = 0.5f,
            fingerYInContentPx = 1000f,
            availableWidthPx = 1078f,
            spacingPx = 2f,
            nextColumns = 4,
            totalItems = 500
        )
        assertEquals(GridScrollTarget(24, 214), target)
        assertEquals(866f, anchorTopOnScreen(41, target, 1078f, 2f, 4), 0.5f)
    }

    @Test
    fun computeAnchoredGridScroll_preservesFingerPositionAcrossColumnCounts() {
        for (cols in MIN_GRID_COLUMNS..MAX_GRID_COLUMNS) {
            for (fraction in listOf(0f, 0.25f, 0.8f, 1f)) {
                val fingerY = 1200f
                val target = computeAnchoredGridScroll(300, fraction, fingerY, 1078f, 2f, cols, 1000)
                val cell = gridCellSizePx(1078f, cols, 2f)
                val expectedTop = fingerY - fraction * cell
                assertEquals(
                    "cols=$cols fraction=$fraction",
                    expectedTop,
                    anchorTopOnScreen(300, target, 1078f, 2f, cols),
                    0.5f
                )
                assertEquals(0, target.index % cols)
            }
        }
    }

    @Test
    fun computeAnchoredGridScroll_clampsNearTopAndInvalidInput() {
        // 第 2 張在第 0 列，手指偏下：不能捲到負值，停在最頂端
        assertEquals(GridScrollTarget(0, 0), computeAnchoredGridScroll(2, 0.5f, 800f, 1078f, 2f, 3, 100))
        assertEquals(GridScrollTarget(0, 0), computeAnchoredGridScroll(10, 0.5f, 100f, 1078f, 2f, 3, 0))
        assertEquals(GridScrollTarget(0, 0), computeAnchoredGridScroll(10, 0.5f, 100f, 0f, 2f, 3, 100))
        // 比例超出範圍會被限制在 0～1，NaN 視為正中央
        assertEquals(
            computeAnchoredGridScroll(300, 1f, 600f, 1078f, 2f, 3, 1000),
            computeAnchoredGridScroll(300, 5f, 600f, 1078f, 2f, 3, 1000)
        )
        assertEquals(
            computeAnchoredGridScroll(300, 0.5f, 600f, 1078f, 2f, 3, 1000),
            computeAnchoredGridScroll(300, Float.NaN, 600f, 1078f, 2f, 3, 1000)
        )
    }

    /** 模擬 LazyVerticalGrid：捲到 target 後，第 [anchor] 張照片頂端在內容區的 Y 座標。 */
    private fun anchorTopOnScreen(anchor: Int, target: GridScrollTarget, width: Float, spacing: Float, cols: Int): Float {
        val pitch = gridCellSizePx(width, cols, spacing) + spacing
        val scrolled = (target.index / cols) * pitch + target.offsetPx
        return (anchor / cols) * pitch - scrolled
    }
}
