package com.henryliu.photoalbum

const val MIN_GRID_COLUMNS = 2
const val MAX_GRID_COLUMNS = 8
const val DEFAULT_GRID_COLUMNS = 3
val GRID_COLUMN_OPTIONS: List<Int> = (MIN_GRID_COLUMNS..MAX_GRID_COLUMNS).toList()

// 雙指縮放累計比例門檻（1.22 與 0.82 互為倒數，張開與捏合手感對稱）
const val PINCH_ZOOM_IN_THRESHOLD = 1.22f
const val PINCH_ZOOM_OUT_THRESHOLD = 0.82f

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
