package com.henryliu.photoalbum

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

/**
 * 更新後第一次開啟 App 時顯示這一版的更新內容，每個版本只顯示一次。
 *
 * 出新版時要改兩個地方：[NOTES_VERSION]，以及中英文 strings.xml 的 whats_new_items。
 * 忘記改 [NOTES_VERSION] 的話新版不會顯示更新內容，SettingsSheetTest 會失敗，匯出 AAB 的腳本也會跟著停下來。
 */
object WhatsNew {
    /** whats_new_items 說明的是哪一版；和 App 版號不同時不顯示，避免新版出現舊內容。 */
    const val NOTES_VERSION = "1.3.1"

    /** 看過更新內容的版本。刻意不列入設定備份，換裝置後各自記錄。 */
    const val KEY_SEEN_VERSION = "whats_new_seen_version"

    /**
     * 判斷這次開啟要不要顯示。全新安裝會先看到使用說明，不再疊上更新內容，直接記為已看過；
     * 從沒有這個功能的舊版更新上來時沒有記錄，會顯示。
     */
    fun shouldShow(prefs: SharedPreferences, appVersion: String = BuildConfig.VERSION_NAME): Boolean {
        if (!prefs.getBoolean("has_seen_welcome_guide", false)) {
            markSeen(prefs, appVersion)
            return false
        }
        return appVersion == NOTES_VERSION && prefs.getString(KEY_SEEN_VERSION, null) != appVersion
    }

    fun markSeen(prefs: SharedPreferences, appVersion: String = BuildConfig.VERSION_NAME) {
        prefs.edit { putString(KEY_SEEN_VERSION, appVersion) }
    }
}

@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.whats_new_title, BuildConfig.VERSION_NAME)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                stringArrayResource(R.array.whats_new_items).forEach { item ->
                    Text(text = "• $item", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.whats_new_confirm)) }
        }
    )
}
