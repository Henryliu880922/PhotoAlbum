package com.henryliu.photoalbum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val MILLIS_PER_DAY = 86_400_000L

/** DatePicker 使用 UTC 午夜的毫秒值；轉成 LocalDate.toEpochDay 存檔。 */
private fun utcMillisToEpochDay(millis: Long): Long = Math.floorDiv(millis, MILLIS_PER_DAY)
private fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SlideshowPlaylistSettings(
    config: SlideshowPlaylistConfig,
    onConfigChange: (SlideshowPlaylistConfig) -> Unit,
    folderList: List<String>,
    folderPhotoCounts: Map<String, Int>,
    totalVisiblePhotoCount: Int,
    matchingCount: Int?
) {
    var showFolderDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy/MM/dd") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.playlist_section_title),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = stringResource(R.string.playlist_section_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = stringResource(R.string.playlist_source_label),
            style = MaterialTheme.typography.bodyMedium
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaylistSource.entries.forEach { source ->
                FilterChip(
                    selected = config.source == source,
                    onClick = { onConfigChange(config.copy(source = source)) },
                    label = {
                        Text(
                            stringResource(
                                when (source) {
                                    PlaylistSource.FOLLOW_ALBUM -> R.string.playlist_source_album
                                    PlaylistSource.FAVORITES -> R.string.playlist_source_favorites
                                    PlaylistSource.FOLDERS -> R.string.playlist_source_folders
                                }
                            )
                        )
                    }
                )
            }
        }
        if (config.source == PlaylistSource.FOLDERS) {
            val folderSummary = if (config.folders.isEmpty()) {
                stringResource(R.string.playlist_all_folders)
            } else {
                config.folders.sorted().joinToString("、") { it.substringAfterLast("/") }
            }
            OutlinedButton(
                onClick = { showFolderDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.playlist_choose_folders, folderSummary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = stringResource(R.string.playlist_date_label),
            style = MaterialTheme.typography.bodyMedium
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaylistDateRange.entries.forEach { range ->
                FilterChip(
                    selected = config.dateRange == range,
                    onClick = {
                        onConfigChange(config.copy(dateRange = range))
                        if (range == PlaylistDateRange.CUSTOM && config.customStartEpochDay == null) {
                            showDateDialog = true
                        }
                    },
                    label = {
                        Text(
                            stringResource(
                                when (range) {
                                    PlaylistDateRange.ANY -> R.string.playlist_date_any
                                    PlaylistDateRange.LAST_7_DAYS -> R.string.playlist_date_7
                                    PlaylistDateRange.LAST_30_DAYS -> R.string.playlist_date_30
                                    PlaylistDateRange.LAST_YEAR -> R.string.playlist_date_year
                                    PlaylistDateRange.CUSTOM -> R.string.playlist_date_custom
                                }
                            )
                        )
                    }
                )
            }
        }
        if (config.dateRange == PlaylistDateRange.CUSTOM) {
            val start = config.customStartEpochDay
            val end = config.customEndEpochDay ?: start
            OutlinedButton(
                onClick = { showDateDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (start != null && end != null) {
                        stringResource(
                            R.string.playlist_date_range_format,
                            LocalDate.ofEpochDay(minOf(start, end)).format(dateFormatter),
                            LocalDate.ofEpochDay(maxOf(start, end)).format(dateFormatter)
                        )
                    } else {
                        stringResource(R.string.playlist_pick_date_range)
                    }
                )
            }
        }

        if (config.isActive) {
            Text(
                text = if (matchingCount == null) {
                    stringResource(R.string.playlist_counting)
                } else {
                    stringResource(R.string.playlist_matching_count, matchingCount)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (matchingCount == 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
    }

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text(stringResource(R.string.playlist_folders_dialog_title)) },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    HierarchicalFolderSelector(
                        visibleFolders = folderList,
                        selectedFolders = config.folders,
                        folderPhotoCounts = folderPhotoCounts,
                        totalVisiblePhotoCount = totalVisiblePhotoCount,
                        onSelectAll = { onConfigChange(config.copy(folders = emptySet())) },
                        onToggleFolder = { chosen ->
                            onConfigChange(config.copy(folders = toggleFolderSelection(config.folders, chosen)))
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderDialog = false }) {
                    Text(stringResource(R.string.playlist_dialog_done))
                }
            }
        )
    }

    if (showDateDialog) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = config.customStartEpochDay?.let(::epochDayToUtcMillis),
            initialSelectedEndDateMillis = config.customEndEpochDay?.let(::epochDayToUtcMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDateDialog = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        val startMillis = pickerState.selectedStartDateMillis
                        if (startMillis != null) {
                            val startDay = utcMillisToEpochDay(startMillis)
                            val endDay = pickerState.selectedEndDateMillis?.let(::utcMillisToEpochDay) ?: startDay
                            onConfigChange(
                                config.copy(
                                    dateRange = PlaylistDateRange.CUSTOM,
                                    customStartEpochDay = startDay,
                                    customEndEpochDay = endDay
                                )
                            )
                        }
                        showDateDialog = false
                    }
                ) {
                    Text(stringResource(R.string.playlist_dialog_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateDialog = false }) {
                    Text(stringResource(R.string.playlist_dialog_cancel))
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
