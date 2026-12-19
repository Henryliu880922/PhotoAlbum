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
    fun computeAnchoredGridTopIndex_keepsTargetNearSameVerticalPosition() {
        assertEquals(0, computeAnchoredGridTopIndex(0, 0, 1080, 6, 500))
        assertEquals(0, computeAnchoredGridTopIndex(10, 200, 1080, 6, 0))

        // 1080px 寬、6 欄時每列約 180px；原本在第 900px（約第 5 列）的第 100 張，頂部應對齊到第 70 張
        assertEquals(70, computeAnchoredGridTopIndex(100, 900, 1080, 6, 500))

        // 接近頂部時不低於 0
        assertEquals(0, computeAnchoredGridTopIndex(5, 400, 1080, 6, 500))
    }
}
