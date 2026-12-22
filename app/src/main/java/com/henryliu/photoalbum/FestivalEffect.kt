package com.henryliu.photoalbum

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** 輪播時疊在照片上的節慶動態效果，跟著目前套用的節慶主題決定。 */
enum class FestivalEffect(
    val festival: Festival,
    /** 每多少平方 dp 放一個粒子，再限制在 [minCount]～[maxCount]，手機與平板的疏密才會接近。 */
    private val areaPerParticle: Float,
    private val minCount: Int,
    private val maxCount: Int
) {
    /** 聖誕：飄雪 */
    SNOW(Festival.CHRISTMAS, 6_000f, 36, 90),

    /** 新春：落花與金粉 */
    PETALS(Festival.LUNAR_NEW_YEAR, 10_000f, 22, 56),

    /** 中秋：天燈緩緩升空 */
    LANTERNS(Festival.MID_AUTUMN, 45_000f, 6, 14),

    /** 萬聖：蝙蝠飛過 */
    BATS(Festival.HALLOWEEN, 60_000f, 5, 10);

    fun particleCount(widthDp: Float, heightDp: Float): Int =
        (widthDp * heightDp / areaPerParticle).toInt().coerceIn(minCount, maxCount)

    companion object {
        const val PREF_KEY = "festival_effect_enabled"

        /** 開關開啟且實際套用的是節慶主題（手動或自動切換）才有效果，否則為 null。 */
        fun forTheme(enabled: Boolean, effectiveThemeMode: Int): FestivalEffect? =
            if (enabled) entries.firstOrNull { it.festival.themeId == effectiveThemeMode } else null
    }
}

/**
 * 某一刻的粒子狀態。
 * travel：沿移動方向走了多少（0 = 剛進畫面，1 = 完全離開）；lateral：垂直於移動方向的位置（0～1）。
 */
data class FestivalParticle(
    val travel: Float,
    val lateral: Float,
    val swayDp: Float,
    val sizeDp: Float,
    val alpha: Float,
    val rotationDegrees: Float,
    /** -1～1 的週期值：花瓣翻面、蝙蝠拍翅、天燈燭光使用。 */
    val flutter: Float,
    val variant: Int
)

/** 固定可重現的亂數（0 以上、小於 1），同樣的輸入每次結果相同。 */
internal fun particleNoise(index: Int, salt: Int, cycle: Long = 0L): Float {
    var h = index * 73_856_093L + salt * 19_349_663L + cycle * 83_492_791L
    h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
    h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
    h = h xor (h ushr 31)
    return (h and 0xFFFFFF).toFloat() / 0x1000000
}

/** 以 Double 計算週期，連續播放好幾天也不會因精度不足而卡頓。 */
private fun wave(seconds: Double, periodSeconds: Double, phase: Float): Float {
    val turns = seconds / periodSeconds + phase
    return sin((turns - floor(turns)) * 2 * PI).toFloat()
}

/** 粒子位置完全由時間算出，不需要保存狀態；每走完一輪就換一個新的位置重新進場。 */
fun festivalParticleAt(effect: FestivalEffect, index: Int, seconds: Double): FestivalParticle {
    fun fixed(salt: Int) = particleNoise(index, salt)

    // 景深：0 = 遠（小、慢、淡），1 = 近（大、快、清楚）
    val depth = fixed(1)
    val durationSeconds = when (effect) {
        FestivalEffect.SNOW -> 18.0 - 8.0 * depth
        FestivalEffect.PETALS -> 17.0 - 6.0 * depth
        FestivalEffect.LANTERNS -> 42.0 - 14.0 * depth
        FestivalEffect.BATS -> 15.0 - 6.0 * depth
    }
    val progress = seconds / durationSeconds + fixed(2)
    val cycle = floor(progress).toLong()
    val travel = (progress - floor(progress)).toFloat().coerceIn(0f, 1f)
    val lateral = particleNoise(index, 3, cycle)
    val phase = fixed(4)

    return when (effect) {
        FestivalEffect.SNOW -> FestivalParticle(
            travel = travel,
            lateral = lateral,
            swayDp = 14f * wave(seconds, 5.0 + 3.0 * phase, phase),
            sizeDp = 3f + 6f * depth,
            alpha = 0.45f + 0.45f * depth,
            rotationDegrees = 0f,
            flutter = 0f,
            variant = 0
        )
        FestivalEffect.PETALS -> FestivalParticle(
            travel = travel,
            lateral = lateral,
            swayDp = 26f * wave(seconds, 6.0 + 3.0 * phase, phase),
            // 每 4 個有 1 個是金粉，其餘是花瓣
            sizeDp = if (index % 4 == 3) 3f + 2f * depth else 11f + 8f * depth,
            alpha = 0.6f + 0.3f * depth,
            rotationDegrees = 360f * phase + 70f * wave(seconds, 7.0, phase),
            flutter = wave(seconds, 3.5 + 2.0 * depth, phase),
            variant = index % 4
        )
        FestivalEffect.LANTERNS -> FestivalParticle(
            travel = travel,
            lateral = lateral,
            swayDp = 12f * wave(seconds, 11.0 + 4.0 * phase, phase),
            sizeDp = 22f + 24f * depth,
            alpha = 0.55f + 0.35f * depth,
            rotationDegrees = 4f * wave(seconds, 9.0, phase),
            flutter = wave(seconds, 2.6 + phase, phase),
            variant = 0
        )
        FestivalEffect.BATS -> FestivalParticle(
            travel = travel,
            // 集中在畫面上方三分之二，比較不擋照片主體
            lateral = 0.06f + 0.6f * lateral,
            swayDp = 22f * wave(seconds, 3.2 + phase, phase),
            sizeDp = 26f + 24f * depth,
            alpha = 0.65f + 0.25f * depth,
            rotationDegrees = 8f * wave(seconds, 3.2 + phase, phase + 0.25f),
            flutter = wave(seconds, 0.55 + 0.25 * (1f - depth), phase),
            // 每輪隨機決定由左往右（0）或由右往左（1）
            variant = if (particleNoise(index, 5, cycle) < 0.5f) 0 else 1
        )
    }
}

/** 約 30fps 就夠順，舊平板長時間播放也比較省電。 */
private const val MIN_FRAME_INTERVAL_NANOS = 30_000_000L

/**
 * 全螢幕節慶動態層：只負責繪製，不攔截任何觸控。
 * 時間只在繪製階段讀取，所以每一格只重畫這一層，不會讓照片或資訊列重組。
 */
@Composable
fun FestivalEffectLayer(effect: FestivalEffect, modifier: Modifier = Modifier) {
    var seconds by remember(effect) { mutableDoubleStateOf(0.0) }
    LaunchedEffect(effect) {
        var startNanos = -1L
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNanos < 0L) startNanos = now
                if (now - lastNanos >= MIN_FRAME_INTERVAL_NANOS) {
                    lastNanos = now
                    seconds = (now - startNanos) / 1_000_000_000.0
                }
            }
        }
    }

    val shapes = remember { FestivalShapes() }
    Canvas(modifier) {
        val count = effect.particleCount(size.width / density, size.height / density)
        val now = seconds
        repeat(count) { index ->
            drawFestivalParticle(effect, festivalParticleAt(effect, index, now), shapes)
        }
    }
}

private fun DrawScope.drawFestivalParticle(
    effect: FestivalEffect,
    particle: FestivalParticle,
    shapes: FestivalShapes
) {
    val s = particle.sizeDp.dp.toPx()
    val sway = particle.swayDp.dp.toPx()
    // 進出場都多留一段距離，圖形才不會在邊緣突然出現或消失
    val margin = s * 2f
    fun along(length: Float) = -margin + particle.travel * (length + margin * 2f)

    val x: Float
    val y: Float
    when (effect) {
        FestivalEffect.SNOW, FestivalEffect.PETALS -> {
            x = particle.lateral * size.width + sway
            y = along(size.height)
        }
        FestivalEffect.LANTERNS -> {
            x = particle.lateral * size.width + sway
            y = size.height - along(size.height)
        }
        FestivalEffect.BATS -> {
            val forward = along(size.width)
            x = if (particle.variant == 0) forward else size.width - forward
            y = particle.lateral * size.height + sway
        }
    }

    if (effect == FestivalEffect.SNOW) {
        // 淡淡的外圈讓雪花在偏亮的照片上也看得到
        drawCircle(SnowShade, radius = s * 0.72f, center = Offset(x, y), alpha = particle.alpha * 0.25f)
        drawCircle(Color.White, radius = s * 0.5f, center = Offset(x, y), alpha = particle.alpha)
        return
    }

    // 以下圖形都以「1 = 粒子大小」的單位座標預先建好，繪製時再平移、旋轉、放大
    withTransform({
        translate(x, y)
        rotate(particle.rotationDegrees, Offset.Zero)
        scale(s, s, Offset.Zero)
    }) {
        when (effect) {
            FestivalEffect.PETALS -> if (particle.variant == 3) {
                drawCircle(GoldDust, radius = 0.5f, center = Offset.Zero, alpha = particle.alpha)
            } else {
                // 橫向壓縮模擬花瓣翻面
                scale(0.45f + 0.55f * kotlin.math.abs(particle.flutter), 1f) {
                    drawPath(shapes.petal, PetalColors[particle.variant], alpha = particle.alpha)
                }
            }
            FestivalEffect.LANTERNS -> {
                val glow = 0.8f + 0.2f * particle.flutter
                drawCircle(shapes.lanternGlow, radius = 1.4f, center = Offset.Zero, alpha = particle.alpha * 0.55f * glow)
                drawPath(shapes.lanternBody, shapes.lanternFill, alpha = particle.alpha)
                drawOval(
                    LanternFlame,
                    topLeft = Offset(-0.24f, 0.38f),
                    size = Size(0.48f, 0.16f),
                    alpha = particle.alpha * glow
                )
            }
            FestivalEffect.BATS -> {
                // 拍翅：翅膀上下伸縮，身體大小不變
                scale(1f, 0.65f + 0.45f * particle.flutter) {
                    drawPath(shapes.batWings, BatEdge, alpha = particle.alpha * 0.6f, style = shapes.batOutline)
                    drawPath(shapes.batWings, BatBody, alpha = particle.alpha)
                }
                drawPath(shapes.batBody, BatBody, alpha = particle.alpha)
            }
            FestivalEffect.SNOW -> Unit
        }
    }
}

private inline fun DrawScope.scale(x: Float, y: Float, block: DrawScope.() -> Unit) =
    withTransform({ scale(x, y, Offset.Zero) }, block)

private val SnowShade = Color(0xFF5B7893)
private val GoldDust = Color(0xFFFFD56B)
private val PetalColors = listOf(Color(0xFFFF8FA8), Color(0xFFE8475F), Color(0xFFFFC2CF))
private val LanternFlame = Color(0xFFFFF3B8)
private val BatBody = Color(0xFF21142F)

// 蝙蝠本身很暗，加一圈紫邊才不會在照片上下的黑邊裡消失
private val BatEdge = Color(0xFFB794F6)

/** 預先建好的單位圖形，避免每一格重新配置。 */
private class FestivalShapes {
    val petal = Path().apply {
        moveTo(0f, 0.5f)
        cubicTo(-0.55f, 0.15f, -0.4f, -0.45f, -0.1f, -0.5f)
        lineTo(0f, -0.38f)
        lineTo(0.1f, -0.5f)
        cubicTo(0.4f, -0.45f, 0.55f, 0.15f, 0f, 0.5f)
        close()
    }

    val lanternBody = Path().apply {
        moveTo(-0.28f, 0.5f)
        cubicTo(-0.42f, 0.1f, -0.5f, -0.2f, -0.4f, -0.42f)
        cubicTo(-0.3f, -0.6f, 0.3f, -0.6f, 0.4f, -0.42f)
        cubicTo(0.5f, -0.2f, 0.42f, 0.1f, 0.28f, 0.5f)
        close()
    }
    val lanternFill = Brush.verticalGradient(
        colors = listOf(Color(0xFFE8622C), Color(0xFFFF9A3D), Color(0xFFFFD978)),
        startY = -0.55f,
        endY = 0.5f
    )
    val lanternGlow = Brush.radialGradient(
        colors = listOf(Color(0xFFFFB347), Color(0x00FFB347)),
        center = Offset.Zero,
        radius = 1.4f
    )

    val batWings = Path().apply {
        moveTo(0f, -0.1f)
        cubicTo(-0.15f, -0.2f, -0.3f, -0.32f, -0.5f, -0.28f)
        cubicTo(-0.46f, -0.14f, -0.47f, 0f, -0.5f, 0.12f)
        cubicTo(-0.42f, 0.03f, -0.34f, 0.03f, -0.29f, 0.14f)
        cubicTo(-0.22f, 0.04f, -0.13f, 0.05f, 0f, 0.2f)
        cubicTo(0.13f, 0.05f, 0.22f, 0.04f, 0.29f, 0.14f)
        cubicTo(0.34f, 0.03f, 0.42f, 0.03f, 0.5f, 0.12f)
        cubicTo(0.47f, 0f, 0.46f, -0.14f, 0.5f, -0.28f)
        cubicTo(0.3f, -0.32f, 0.15f, -0.2f, 0f, -0.1f)
        close()
    }
    val batBody = Path().apply {
        moveTo(-0.08f, -0.24f)
        lineTo(-0.03f, -0.16f)
        lineTo(0.03f, -0.16f)
        lineTo(0.08f, -0.24f)
        cubicTo(0.11f, -0.05f, 0.08f, 0.15f, 0f, 0.24f)
        cubicTo(-0.08f, 0.15f, -0.11f, -0.05f, -0.08f, -0.24f)
        close()
    }
    val batOutline = Stroke(width = 0.05f)
}
