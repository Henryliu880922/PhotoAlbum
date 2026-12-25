package com.henryliu.photoalbum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.henryliu.photoalbum.ui.theme.LocalAlbumVisuals
import kotlinx.coroutines.delay

internal const val FAST_SCROLL_HANDLE_TAG = "grid_fast_scroll_handle"
private const val FAST_SCROLL_HIDE_DELAY_MS = 1500L
private val HANDLE_HEIGHT = 56.dp

/**
 * 首頁格線右側的快速捲軸：捲動時出現，停下來一會兒後消失；按住上下拖曳可快速捲動，並顯示所在年月。
 *
 * 只有捲軸看得到時，捲軸本身那一小塊才接收觸控，其餘位置的縮圖點擊與長按不受影響。
 * 不排除系統手勢，所以從右側邊緣橫滑仍是返回；捲軸只認上下拖曳。
 *
 * @param sections 依月份分組時的各組，要和格線目前的內容一致
 * @param headerPx 月份標題的高度（像素）
 * @param labelAt 第 N 張照片的年月文字；沒有日期時回傳 null，就不顯示標籤
 */
@Composable
internal fun GridFastScroller(
    gridState: LazyGridState,
    columns: Int,
    hidden: Boolean,
    labelAt: (Int) -> String?,
    modifier: Modifier = Modifier,
    sections: List<MonthSection> = emptyList(),
    headerPx: Int = 0
) {
    val currentColumns by rememberUpdatedState(columns)
    val currentSections by rememberUpdatedState(sections)
    val currentHeaderPx by rememberUpdatedState(headerPx)
    val metrics by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val layout = AlbumGridLayout(
                photoCount = (info.totalItemsCount - currentSections.size).coerceAtLeast(0),
                sections = currentSections
            )
            // 月份標題的高度和照片不同，只量照片
            val cellPx = info.visibleItemsInfo
                .filter { layout.photoIndexOfItem(it.index) != null }
                .maxOfOrNull { it.size.height } ?: 0
            GridFastScrollMetrics(
                totalItems = layout.photoCount,
                columns = currentColumns,
                rowPitchPx = (cellPx + info.mainAxisItemSpacing).toFloat(),
                spacingPx = info.mainAxisItemSpacing.toFloat(),
                viewportPx = (info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding).toFloat(),
                sections = currentSections,
                headerPx = currentHeaderPx.toFloat()
            )
        }
    }
    if (metrics.isUseful) {
        GridFastScrollerContent(gridState, { metrics }, hidden, labelAt, modifier)
    }
}

@Composable
private fun GridFastScrollerContent(
    gridState: LazyGridState,
    metrics: () -> GridFastScrollMetrics,
    hidden: Boolean,
    labelAt: (Int) -> String?,
    modifier: Modifier
) {
    val visuals = LocalAlbumVisuals.current
    val handleHeightPx = with(LocalDensity.current) { HANDLE_HEIGHT.toPx() }
    val currentLabelAt by rememberUpdatedState(labelAt)

    var isDragging by remember { mutableStateOf(false) }
    // 手指拖到的位置；不限制在軌道內，拖過頭再拉回來時捲軸才會對準手指
    var dragPx by remember { mutableFloatStateOf(0f) }
    var recentlyActive by remember { mutableStateOf(false) }

    fun travelPx() = (metrics().viewportPx - handleHeightPx).coerceAtLeast(1f)
    fun fraction() = if (isDragging) {
        (dragPx / travelPx()).coerceIn(0f, 1f)
    } else {
        metrics().fractionAt(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
    }

    val isActive = isDragging || gridState.isScrollInProgress
    LaunchedEffect(isActive) {
        if (isActive) {
            recentlyActive = true
        } else {
            delay(FAST_SCROLL_HIDE_DELAY_MS)
            recentlyActive = false
        }
    }
    val label by remember { derivedStateOf { currentLabelAt(metrics().labelIndexAt(fraction())) } }

    AnimatedVisibility(
        visible = !hidden && recentlyActive,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.offset {
            IntOffset(0, gridState.layoutInfo.beforeContentPadding + (fraction() * travelPx()).toInt())
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(HANDLE_HEIGHT)
        ) {
            AnimatedVisibility(visible = isDragging && label != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    // 標籤疊在照片上，底色用不透明才看得清楚；字體放大時可以比捲軸高
                    color = visuals.overlayBadgeBg.copy(alpha = 1f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.wrapContentHeight(unbounded = true)
                ) {
                    Text(
                        text = label.orEmpty(),
                        color = visuals.overlayBadgeText,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .testTag(FAST_SCROLL_HANDLE_TAG)
                    .size(width = 48.dp, height = HANDLE_HEIGHT)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            dragPx += delta
                            val target = metrics().targetAt(fraction())
                            gridState.requestScrollToItem(target.index, target.offsetPx)
                        },
                        onDragStarted = {
                            dragPx = fraction() * travelPx()
                            isDragging = true
                        },
                        onDragStopped = { isDragging = false }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .width(if (isDragging) 12.dp else 8.dp)
                        .height(HANDLE_HEIGHT)
                        .background(visuals.overlayBadgeBg.copy(alpha = 1f), CircleShape)
                        .border(1.dp, visuals.overlayBadgeText.copy(alpha = 0.7f), CircleShape)
                )
            }
        }
    }
}
