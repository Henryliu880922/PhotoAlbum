package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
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
        assertEquals(0, resolvePinchGridColumnStep(1.15f))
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
}
