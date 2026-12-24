package com.henryliu.photoalbum

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 設定用的底部面板，最高只展開到狀態列下緣。
 *
 * 不能直接用預設的 ModalBottomSheet：它會依面板位置增減內容上方的狀態列留白，
 * 當內容高度剛好接近整個螢幕時，留白一變、面板高度和展開位置就跟著變。若這發生在
 * 使用者往上滑的途中，material3 1.5.0 會一直以為動畫還在進行，把之後所有點擊都當成
 * 拖曳吃掉，整個設定頁就點不動。把狀態列留白固定在面板外側，高度便不再隨位置改變。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.windowInsetsPadding(
            BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Top)
        ),
        contentWindowInsets = { BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Bottom) },
        content = content
    )
}
