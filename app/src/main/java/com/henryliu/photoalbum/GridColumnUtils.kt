package com.henryliu.photoalbum

const val MIN_GRID_COLUMNS = 2
const val MAX_GRID_COLUMNS = 8
const val DEFAULT_GRID_COLUMNS = 3
val GRID_COLUMN_OPTIONS: List<Int> = (MIN_GRID_COLUMNS..MAX_GRID_COLUMNS).toList()

// 雙指縮放累計比例門檻（1.18 與 0.85 互為倒數，張開與捏合手感對稱）
const val PINCH_ZOOM_IN_THRESHOLD = 1.18f
const val PINCH_ZOOM_OUT_THRESHOLD = 0.85f

fun clampGridColumns(columns: Int): Int =
    columns.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)

fun resolvePinchGridColumnStep(accumulatedZoom: Float): Int {
    if (!accumulatedZoom.isFinite() || accumulatedZoom <= 0f) return 0
    return when {
        accumulatedZoom >= PINCH_ZOOM_IN_THRESHOLD -> -1 // 雙指張開放大：減少欄數（縮圖變大）
        accumulatedZoom <= PINCH_ZOOM_OUT_THRESHOLD -> 1 // 雙指捏合縮小：增加欄數（顯示更多張）
        else -> 0
    }
}

fun applyGridColumnStep(currentColumns: Int, step: Int): Int =
    clampGridColumns(clampGridColumns(currentColumns) + step)

fun computePinchPreviewScale(accumulatedZoom: Float, currentColumns: Int): Float {
    if (!accumulatedZoom.isFinite() || accumulatedZoom <= 0f) return 1f
    val clampedCols = clampGridColumns(currentColumns)
    val delta = accumulatedZoom - 1f
    val atMinBound = clampedCols <= MIN_GRID_COLUMNS && delta > 0f
    val atMaxBound = clampedCols >= MAX_GRID_COLUMNS && delta < 0f
    return if (atMinBound || atMaxBound) {
        (1f + delta * 0.18f).coerceIn(0.95f, 1.05f)
    } else {
        (1f + delta * 0.65f).coerceIn(0.86f, 1.16f)
    }
}

fun computeAnchoredGridTopIndex(
    anchorItemIndex: Int,
    anchorItemTopPx: Int,
    viewportWidthPx: Int,
    nextColumns: Int,
    totalItems: Int
): Int {
    if (totalItems <= 0 || anchorItemIndex <= 0) return 0
    val clampedAnchor = anchorItemIndex.coerceIn(0, totalItems - 1)
    val safeCols = clampGridColumns(nextColumns)
    if (viewportWidthPx <= 0 || anchorItemTopPx <= 0) return clampedAnchor
    val approxRowHeightPx = (viewportWidthPx.toFloat() / safeCols).coerceAtLeast(1f)
    val rowsAbove = (anchorItemTopPx / approxRowHeightPx).toInt().coerceAtLeast(0)
    return (clampedAnchor - rowsAbove * safeCols).coerceIn(0, totalItems - 1)
}

const val PREF_GRID_COLUMNS_PORTRAIT = "grid_columns_portrait"
const val PREF_GRID_COLUMNS_LANDSCAPE = "grid_columns_landscape"
const val DEFAULT_LANDSCAPE_GRID_COLUMNS = 5

fun gridColumnsPrefKeyForOrientation(isLandscape: Boolean): String =
    if (isLandscape) PREF_GRID_COLUMNS_LANDSCAPE else PREF_GRID_COLUMNS_PORTRAIT

fun defaultGridColumnsForOrientation(isLandscape: Boolean): Int =
    if (isLandscape) DEFAULT_LANDSCAPE_GRID_COLUMNS else DEFAULT_GRID_COLUMNS
