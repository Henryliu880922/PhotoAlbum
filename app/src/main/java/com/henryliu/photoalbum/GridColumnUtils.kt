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

/** 切換欄數後要捲動到的位置：第 [index] 張所在列的頂端再往下捲 [offsetPx]。 */
data class GridScrollTarget(val index: Int, val offsetPx: Int)

/** 依舊版面的格子寬度與欄數，反推格子可用的總寬度（不含左右內距）。 */
fun gridAvailableWidthPx(cellSizePx: Float, columns: Int, spacingPx: Float): Float {
    val cols = clampGridColumns(columns)
    return cellSizePx * cols + spacingPx * (cols - 1)
}

/** 正方形格子在指定欄數下的邊長。 */
fun gridCellSizePx(availableWidthPx: Float, columns: Int, spacingPx: Float): Float {
    val cols = clampGridColumns(columns)
    return ((availableWidthPx - spacingPx * (cols - 1)) / cols).coerceAtLeast(1f)
}

/**
 * 計算切換欄數後的捲動位置，讓手指下那張照片在新版面中仍停在手指位置。
 *
 * @param anchorItemIndex 手指下那張照片在相簿中的索引（不含月份標題）
 * @param anchorFractionY 手指落在那張照片內的垂直比例（0 = 頂端，1 = 底端）
 * @param fingerYInContentPx 手指在格線內容區（扣除上方內距後）的 Y 座標
 * @param totalItems 照片張數
 * @param sections 新版面依月份分組時的各組；沒有分組時是空的
 * @param headerPx 月份標題的高度
 * @return 格線的項目索引與位移；分組時項目索引包含月份標題
 */
fun computeAnchoredGridScroll(
    anchorItemIndex: Int,
    anchorFractionY: Float,
    fingerYInContentPx: Float,
    availableWidthPx: Float,
    spacingPx: Float,
    nextColumns: Int,
    totalItems: Int,
    sections: List<MonthSection> = emptyList(),
    headerPx: Float = 0f
): GridScrollTarget {
    if (totalItems <= 0 || availableWidthPx <= 0f) return GridScrollTarget(0, 0)
    val cols = clampGridColumns(nextColumns)
    val anchor = anchorItemIndex.coerceIn(0, totalItems - 1)
    val fraction = if (anchorFractionY.isFinite()) anchorFractionY.coerceIn(0f, 1f) else 0.5f
    val fingerY = if (fingerYInContentPx.isFinite()) fingerYInContentPx else 0f

    val cell = gridCellSizePx(availableWidthPx, cols, spacingPx)
    val geometry = AlbumGridGeometry(
        layout = AlbumGridLayout(totalItems, sections),
        columns = cols,
        rowPitchPx = cell + spacingPx,
        headerPitchPx = headerPx + spacingPx
    )
    val desiredTopOnScreen = fingerY - fraction * cell
    return geometry.targetAt(geometry.topOfPhoto(anchor) - desiredTopOnScreen)
}

const val PREF_GRID_COLUMNS_PORTRAIT = "grid_columns_portrait"
const val PREF_GRID_COLUMNS_LANDSCAPE = "grid_columns_landscape"
const val DEFAULT_LANDSCAPE_GRID_COLUMNS = 5

fun gridColumnsPrefKeyForOrientation(isLandscape: Boolean): String =
    if (isLandscape) PREF_GRID_COLUMNS_LANDSCAPE else PREF_GRID_COLUMNS_PORTRAIT

fun defaultGridColumnsForOrientation(isLandscape: Boolean): Int =
    if (isLandscape) DEFAULT_LANDSCAPE_GRID_COLUMNS else DEFAULT_GRID_COLUMNS
