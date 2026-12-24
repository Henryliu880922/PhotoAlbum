package com.henryliu.photoalbum

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val TAG = "SettingsBackup"

internal sealed interface BackupDialog {
    data class ConfirmRestore(val data: SettingsBackupData) : BackupDialog
    data class Exported(val result: BackupExportResult) : BackupDialog
    data class Restored(val result: BackupRestoreResult) : BackupDialog
    data class Error(val messageRes: Int) : BackupDialog
}

/** 備份與還原的狀態；要放在會因還原而重建的內容之外，結果訊息才不會跟著消失。 */
internal class SettingsBackupController {
    var isBusy by mutableStateOf(false)
    var dialog by mutableStateOf<BackupDialog?>(null)
    var onExport: () -> Unit = {}
    var onPickFile: () -> Unit = {}
    var onConfirmRestore: (SettingsBackupData) -> Unit = {}
}

@Composable
internal fun rememberSettingsBackupController(
    languageTag: String,
    onRestored: () -> Unit
): SettingsBackupController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { SettingsBackupController() }
    val currentLanguageTag by rememberUpdatedState(languageTag)
    val currentOnRestored by rememberUpdatedState(onRestored)

    fun runTask(errorRes: Int, task: suspend () -> Unit) {
        if (controller.isBusy) return
        controller.isBusy = true
        scope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Backup task failed", e)
                controller.dialog = BackupDialog.Error(errorRes)
            } finally {
                controller.isBusy = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { target: Uri? ->
        if (target != null) {
            runTask(R.string.backup_export_failed) {
                val result = withContext(Dispatchers.IO) {
                    SettingsBackupIo.export(context, target, currentLanguageTag, BuildConfig.VERSION_NAME)
                }
                controller.dialog = BackupDialog.Exported(result)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { source: Uri? ->
        if (source != null) {
            runTask(R.string.backup_read_failed) {
                val parsed = withContext(Dispatchers.IO) { SettingsBackupIo.read(context, source) }
                controller.dialog = when (parsed) {
                    is BackupParseResult.Success -> BackupDialog.ConfirmRestore(parsed.data)
                    BackupParseResult.Invalid -> BackupDialog.Error(R.string.backup_invalid_file)
                    BackupParseResult.TooNew -> BackupDialog.Error(R.string.backup_too_new)
                }
            }
        }
    }

    controller.onExport = {
        val date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        try {
            exportLauncher.launch("photoalbum-backup-$date.json")
        } catch (_: android.content.ActivityNotFoundException) {
            controller.dialog = BackupDialog.Error(R.string.backup_no_file_picker)
        }
    }
    controller.onPickFile = {
        try {
            // 有些檔案管理員不認得 .json 的類型，所以不限類型，讀取時再檢查內容
            importLauncher.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            controller.dialog = BackupDialog.Error(R.string.backup_no_file_picker)
        }
    }
    controller.onConfirmRestore = { data ->
        controller.dialog = null
        runTask(R.string.backup_restore_failed) {
            val result = withContext(Dispatchers.IO) { SettingsBackupIo.restore(context, data) }
            currentOnRestored()
            controller.dialog = BackupDialog.Restored(result)
        }
    }
    return controller
}

/** 設定「其他」類別中的備份與還原區塊。 */
@Composable
internal fun SettingsBackupSection(controller: SettingsBackupController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.backup_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.backup_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { controller.onExport() },
                enabled = !controller.isBusy,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.backup_export_btn)) }
            OutlinedButton(
                onClick = { controller.onPickFile() },
                enabled = !controller.isBusy,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.backup_import_btn)) }
        }
        if (controller.isBusy) {
            Text(
                text = stringResource(R.string.backup_working),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun SettingsBackupDialogs(controller: SettingsBackupController) {
    val dialog = controller.dialog ?: return
    val dismiss = { controller.dialog = null }
    val title: Int
    val body: String
    when (dialog) {
        is BackupDialog.ConfirmRestore -> {
            title = R.string.backup_confirm_title
            body = stringResource(R.string.backup_confirm_body, dialog.data.favorites.size)
        }
        is BackupDialog.Exported -> {
            title = R.string.backup_exported_title
            val missing = dialog.result.missingFavoriteCount
            body = stringResource(R.string.backup_exported_body, dialog.result.favoriteCount) +
                if (missing > 0) "\n\n" + stringResource(R.string.backup_exported_missing, missing) else ""
        }
        is BackupDialog.Restored -> {
            title = R.string.backup_restored_title
            val result = dialog.result
            val unmatched = result.totalFavorites - result.matchedFavorites
            body = stringResource(R.string.backup_restored_body, result.matchedFavorites, result.totalFavorites) +
                if (unmatched > 0) "\n\n" + stringResource(R.string.backup_restored_unmatched, unmatched) else ""
        }
        is BackupDialog.Error -> {
            title = R.string.backup_error_title
            body = stringResource(dialog.messageRes)
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(title)) },
        text = { Text(body) },
        confirmButton = {
            if (dialog is BackupDialog.ConfirmRestore) {
                Button(onClick = { controller.onConfirmRestore(dialog.data) }) {
                    Text(stringResource(R.string.backup_confirm_btn))
                }
            } else {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.backup_ok)) }
            }
        },
        dismissButton = if (dialog is BackupDialog.ConfirmRestore) {
            { TextButton(onClick = dismiss) { Text(stringResource(R.string.playlist_dialog_cancel)) } }
        } else {
            null
        }
    )
}
