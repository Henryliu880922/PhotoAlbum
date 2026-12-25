package com.henryliu.photoalbum

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** 輪播自動停止的原因。 */
enum class AutoStopReason(val messageRes: Int) {
    TIMER(R.string.auto_stop_message_timer),
    LOW_BATTERY(R.string.auto_stop_message_low_battery)
}

/** 定時停止與低電量停止的規則，App 內輪播和螢幕保護程式共用。 */
object SlideshowAutoStop {
    /** 播放幾分鐘後停止；0 = 不停止（預設）。 */
    const val KEY_TIMER_MINUTES = "slideshow_stop_timer_minutes"
    const val KEY_LOW_BATTERY = "slideshow_stop_low_battery"

    /** 上次因為時間到而停止的時刻，不列入備份。 */
    const val KEY_TIMER_STOPPED_AT = "slideshow_timer_stopped_at"

    val TIMER_OPTIONS = listOf(0, 30, 60, 120)
    const val LOW_BATTERY_PERCENT = 20

    /** 系統從閒置到啟動螢幕保護程式之間多留的時間。 */
    private const val DREAM_START_MARGIN_MS = 60_000L
    private const val MAX_SCREEN_TIMEOUT_MS = 30 * 60_000L

    /** 有插電就不算低電量，即使充電太慢或系統限制充電上限而沒有真的在充。 */
    fun isLowBattery(battery: BatteryStatus): Boolean =
        !battery.isPlugged && battery.level < LOW_BATTERY_PERCENT

    /** 離停止還有多久；時間都用開機後經過的毫秒，不受使用者調整時鐘影響。 */
    fun remainingMillis(startedAt: Long, timerMinutes: Int, now: Long): Long {
        // 現在比開始時間還早，代表中間重開過機，直接視為時間到
        if (now < startedAt) return 0L
        return (startedAt + timerMinutes * 60_000L - now).coerceAtLeast(0L)
    }

    fun markTimerStopped(prefs: SharedPreferences, nowWallClock: Long = System.currentTimeMillis()) =
        prefs.edit { putLong(KEY_TIMER_STOPPED_AT, nowWallClock) }

    fun clearTimerStopped(prefs: SharedPreferences) = prefs.edit { remove(KEY_TIMER_STOPPED_AT) }

    /**
     * 定時停止後螢幕閒置，充電中的裝置會接著啟動螢幕保護程式，等於又播一輪。
     * 在螢幕逾時加一分鐘內啟動的，視為停止後的接續，不再播放；更晚啟動的照常播放。
     */
    fun shouldSkipDream(prefs: SharedPreferences, screenTimeoutMs: Long, nowWallClock: Long): Boolean {
        val stoppedAt = prefs.getLong(KEY_TIMER_STOPPED_AT, 0L)
        if (stoppedAt <= 0L) return false
        val window = screenTimeoutMs.coerceIn(0L, MAX_SCREEN_TIMEOUT_MS) + DREAM_START_MARGIN_MS
        return nowWallClock - stoppedAt in 0L..window
    }

    fun screenTimeoutMs(context: Context): Long =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000).toLong()
}

/**
 * 輪播期間監看時間與電量，該停止時呼叫 [onStop]。
 *
 * @param startedAt 這次輪播開始的時刻（SystemClock.elapsedRealtime）；null 表示沒有在輪播
 */
@Composable
internal fun SlideshowAutoStopEffect(
    startedAt: Long?,
    timerMinutes: Int,
    stopOnLowBattery: Boolean,
    battery: BatteryStatus,
    onStop: (AutoStopReason) -> Unit
) {
    val currentOnStop by rememberUpdatedState(onStop)
    LaunchedEffect(startedAt, timerMinutes) {
        if (startedAt == null || timerMinutes <= 0) return@LaunchedEffect
        while (true) {
            val remaining = SlideshowAutoStop.remainingMillis(startedAt, timerMinutes, SystemClock.elapsedRealtime())
            if (remaining <= 0L) break
            // delay 在裝置休眠時不計時，所以分段等待並重新對時
            delay(remaining.coerceAtMost(30_000L).milliseconds)
        }
        currentOnStop(AutoStopReason.TIMER)
    }
    val lowBattery = stopOnLowBattery && SlideshowAutoStop.isLowBattery(battery)
    LaunchedEffect(startedAt, lowBattery) {
        if (startedAt != null && lowBattery) currentOnStop(AutoStopReason.LOW_BATTERY)
    }
}

/** 設定「相框模式」中的定時停止與低電量停止。 */
@Composable
internal fun SlideshowAutoStopSettings(
    timerMinutes: Int,
    onTimerMinutesChange: (Int) -> Unit,
    stopOnLowBattery: Boolean,
    onStopOnLowBatteryChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.stop_timer_title),
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SlideshowAutoStop.TIMER_OPTIONS.forEach { minutes ->
                FilterChip(
                    selected = timerMinutes == minutes,
                    onClick = { onTimerMinutesChange(minutes) },
                    label = {
                        Text(
                            when {
                                minutes == 0 -> stringResource(R.string.stop_timer_off)
                                minutes < 60 -> stringResource(R.string.stop_timer_minutes_format, minutes)
                                else -> stringResource(R.string.stop_timer_hours_format, minutes / 60)
                            }
                        )
                    }
                )
            }
        }
        Text(
            text = stringResource(R.string.stop_timer_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    SettingsSwitchRow(
        title = stringResource(R.string.stop_low_battery_title),
        description = stringResource(R.string.stop_low_battery_desc),
        checked = stopOnLowBattery,
        onCheckedChange = onStopOnLowBatteryChange
    )
}

/** 設定頁的一列開關：標題、說明，右側是開關。 */
@Composable
internal fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
