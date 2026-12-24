package com.henryliu.photoalbum

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds

/**
 * 依環境光調整亮度：房間變暗時，把全螢幕檢視的亮度從系統設定的亮度往下調；
 * 光線充足時維持系統亮度，永遠不會比使用者設定的更亮。
 */
object AmbientBrightness {
    const val PREF_KEY = "ambient_brightness_enabled"

    /** 視窗不覆寫亮度，完全照系統設定。 */
    const val FOLLOW_SYSTEM = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    /** 夜間休眠時的視窗亮度（原本就是這個值）。 */
    const val NIGHT_SLEEP_BRIGHTNESS = 0.01f

    /** 達到這個照度（一般開燈的室內）就不調暗。 */
    private const val BRIGHT_ROOM_LUX = 150f
    private const val DARKEST_RATIO = 0.08f
    /** 比夜間休眠稍亮，全暗的房間仍看得到照片。 */
    private const val MIN_BRIGHTNESS = 0.02f

    /** 依照度算出要保留系統亮度的多少比例；人眼對亮度的感受接近對數，所以用對數換算。 */
    fun ratioFor(lux: Float): Float {
        if (!lux.isFinite() || lux >= BRIGHT_ROOM_LUX) return 1f
        val t = ln(lux.coerceAtLeast(0f) + 1f) / ln(BRIGHT_ROOM_LUX + 1f)
        return DARKEST_RATIO + (1f - DARKEST_RATIO) * t.pow(1.5f)
    }

    /** 依比例與系統亮度（0～1）算出視窗亮度；不需要調暗時回傳 [FOLLOW_SYSTEM]。 */
    fun windowBrightness(ratio: Float, systemBrightness: Float): Float {
        if (ratio >= 0.98f) return FOLLOW_SYSTEM
        val dimmed = (systemBrightness * ratio).coerceAtLeast(MIN_BRIGHTNESS)
        return if (dimmed >= systemBrightness) FOLLOW_SYSTEM else dimmed
    }

    /** 最後要套用的視窗亮度：夜間休眠優先，其次才是環境光。 */
    fun resolveWindowBrightness(isNightSleeping: Boolean, ambientBrightness: Float): Float =
        if (isNightSleeping) NIGHT_SLEEP_BRIGHTNESS else ambientBrightness

    /**
     * 閒置 3 分鐘後資訊列的不透明度。螢幕已因環境光變暗時少降一點，
     * 避免兩種調暗疊加後時鐘看不清楚。
     */
    fun idleOverlayAlpha(ratio: Float): Float = 0.45f + (1f - ratio.coerceIn(0f, 1f)) * 0.35f

    /** 平滑感測值，避免有人走過或照片換亮時忽明忽暗。 */
    fun smooth(previousRatio: Float?, targetRatio: Float): Float {
        if (previousRatio == null) return targetRatio
        if (abs(targetRatio - previousRatio) < 0.01f) return targetRatio
        return previousRatio + (targetRatio - previousRatio) * 0.12f
    }

    fun hasLightSensor(context: Context): Boolean = lightSensor(context) != null

    /** 系統的自動調整亮度開啟時已經會依環境光變化，不再疊加，避免重複變暗。 */
    fun isSystemAutoBrightnessOn(context: Context): Boolean = Settings.System.getInt(
        context.contentResolver,
        Settings.System.SCREEN_BRIGHTNESS_MODE,
        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
    ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

    /** 系統亮度 0～1；少數機型的數值範圍超過 255，超過時視為 1。 */
    internal fun systemBrightness(context: Context): Float =
        (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
            .coerceIn(0f, 1f)

    internal fun lightSensor(context: Context): Sensor? =
        (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.getDefaultSensor(Sensor.TYPE_LIGHT)
}

/** [ratio] 為保留系統亮度的比例（1 = 沒有調暗），[windowBrightness] 為要套用到視窗的值。 */
data class AmbientLevel(
    val ratio: Float = 1f,
    val windowBrightness: Float = AmbientBrightness.FOLLOW_SYSTEM
)

/** 開啟時持續讀取光線感測器；畫面不在前景、關閉開關或沒有感測器時不會註冊感測器。 */
@Composable
fun rememberAmbientLevel(enabled: Boolean): AmbientLevel {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var level by remember { mutableStateOf(AmbientLevel()) }

    LaunchedEffect(enabled, lifecycleOwner) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = AmbientBrightness.lightSensor(context)
        if (!enabled || sensorManager == null || sensor == null) {
            level = AmbientLevel()
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lux: Float? = null
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    lux = event.values.firstOrNull()
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            try {
                var ratio: Float? = null
                while (true) {
                    val currentLux = lux
                    if (currentLux != null) {
                        val next = AmbientBrightness.smooth(ratio, AmbientBrightness.ratioFor(currentLux))
                        ratio = next
                        level = if (AmbientBrightness.isSystemAutoBrightnessOn(context)) {
                            AmbientLevel()
                        } else {
                            AmbientLevel(
                                next,
                                AmbientBrightness.windowBrightness(next, AmbientBrightness.systemBrightness(context))
                            )
                        }
                    }
                    delay(500.milliseconds)
                }
            } finally {
                sensorManager.unregisterListener(listener)
            }
        }
    }
    return level
}

/** 設定「相框模式」中的開關；沒有光線感測器時停用並說明原因。 */
@Composable
internal fun AmbientBrightnessSetting(enabled: Boolean, onEnabledChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val hasSensor = remember { AmbientBrightness.hasLightSensor(context) }
    val systemHandlesIt = hasSensor && enabled && AmbientBrightness.isSystemAutoBrightnessOn(context)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ambient_brightness_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(
                    if (hasSensor) R.string.ambient_brightness_desc else R.string.ambient_brightness_no_sensor
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (systemHandlesIt) {
                Text(
                    text = stringResource(R.string.ambient_brightness_system_auto),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Switch(checked = enabled && hasSensor, onCheckedChange = onEnabledChange, enabled = hasSensor)
    }
}
