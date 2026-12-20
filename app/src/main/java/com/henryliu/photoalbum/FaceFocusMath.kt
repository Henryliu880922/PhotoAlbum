package com.henryliu.photoalbum

import kotlin.math.max
import kotlin.math.min

/**
 * 一張照片的人臉焦點。
 * centerX / centerY：所有人臉合併範圍的中心，以照片寬高比例表示（0～1，已套用 EXIF 旋轉方向）。
 * imageAspect：照片寬 ÷ 高（已套用 EXIF 旋轉方向）。
 */
data class FaceFocus(val centerX: Float, val centerY: Float, val imageAspect: Float)

/** 人臉範圍，以照片寬高比例表示（0～1）。 */
data class NormalizedFaceBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** 裁切對齊偏移（給 Compose BiasAlignment 用，-1 = 靠左／上，0 = 置中，1 = 靠右／下）。 */
data class CropBias(val horizontal: Float, val vertical: Float)

/** 縮放中心點，以顯示區域寬高比例表示（給 TransformOrigin 用）。 */
data class FocusPivot(val x: Float, val y: Float)

object FaceFocusMath {

    /** 把所有人臉合併成一個範圍，回傳中心點；沒有人臉時回傳 null。 */
    fun focusCenter(faces: List<NormalizedFaceBox>): Pair<Float, Float>? {
        if (faces.isEmpty()) return null
        val left = faces.minOf { it.left }.coerceIn(0f, 1f)
        val top = faces.minOf { it.top }.coerceIn(0f, 1f)
        val right = faces.maxOf { it.right }.coerceIn(0f, 1f)
        val bottom = faces.maxOf { it.bottom }.coerceIn(0f, 1f)
        return ((left + right) / 2f) to ((top + bottom) / 2f)
    }

    /**
     * ContentScale.Crop 裁切時，讓人臉盡量位於畫面中央的對齊偏移。
     * containerAspect：顯示格子的寬 ÷ 高（首頁網格為 1）。
     */
    fun cropBias(focus: FaceFocus, containerAspect: Float): CropBias {
        if (!(focus.imageAspect > 0f) || !(containerAspect > 0f)) return CropBias(0f, 0f)
        return if (focus.imageAspect > containerAspect) {
            // 照片比格子寬：左右被裁切
            CropBias(axisBias(focus.centerX, containerAspect / focus.imageAspect), 0f)
        } else {
            // 照片比格子高：上下被裁切
            CropBias(0f, axisBias(focus.centerY, focus.imageAspect / containerAspect))
        }
    }

    /** visibleFraction：裁切後看得到的比例；回傳 -1～1 的偏移，讓 focus 盡量落在可見範圍中央。 */
    internal fun axisBias(focus: Float, visibleFraction: Float): Float {
        if (focus.isNaN() || visibleFraction >= 1f || visibleFraction <= 0f) return 0f
        val hidden = 1f - visibleFraction
        val start = (focus.coerceIn(0f, 1f) - visibleFraction / 2f).coerceIn(0f, hidden)
        return (start / hidden) * 2f - 1f
    }

    /**
     * ContentScale.Fit 完整顯示時，人臉在顯示區域中的位置（輪播放大運鏡的中心點）。
     * containerAspect：顯示區域的寬 ÷ 高。
     */
    fun fitPivot(focus: FaceFocus, containerAspect: Float): FocusPivot {
        if (!(focus.imageAspect > 0f) || !(containerAspect > 0f)) return FocusPivot(0.5f, 0.5f)
        val x = focus.centerX.coerceIn(0f, 1f)
        val y = focus.centerY.coerceIn(0f, 1f)
        return if (focus.imageAspect > containerAspect) {
            // 照片較寬：上下留邊
            val heightFraction = containerAspect / focus.imageAspect
            FocusPivot(x, (1f - heightFraction) / 2f + y * heightFraction)
        } else {
            // 照片較高：左右留邊
            val widthFraction = focus.imageAspect / containerAspect
            FocusPivot((1f - widthFraction) / 2f + x * widthFraction, y)
        }
    }

    /**
     * 系統內建偵測只回傳兩眼中點與兩眼距離，這裡推估整張臉的範圍
     * （左右約各 1.2 倍眼距，上方 1 倍、下方到下巴約 1.6 倍）。
     */
    fun faceBoxFromEyes(
        midX: Float,
        midY: Float,
        eyesDistance: Float,
        imageWidth: Int,
        imageHeight: Int
    ): NormalizedFaceBox {
        val w = max(1, imageWidth).toFloat()
        val h = max(1, imageHeight).toFloat()
        return NormalizedFaceBox(
            left = max(0f, (midX - eyesDistance * 1.2f) / w),
            top = max(0f, (midY - eyesDistance * 1.0f) / h),
            right = min(1f, (midX + eyesDistance * 1.2f) / w),
            bottom = min(1f, (midY + eyesDistance * 1.6f) / h)
        )
    }

    /** 快取用的文字格式："x,y,aspect"；沒有人臉存成 "none"。 */
    fun encode(focus: FaceFocus?): String =
        focus?.let { "${it.centerX},${it.centerY},${it.imageAspect}" } ?: NONE

    /** 解析快取文字；格式錯誤回傳 null（視為沒有快取）。 */
    fun decode(text: String?): CachedFocus? {
        if (text == null) return null
        if (text == NONE) return CachedFocus(null)
        val parts = text.split(',').mapNotNull { it.toFloatOrNull() }
        if (parts.size != 3) return null
        return CachedFocus(FaceFocus(parts[0], parts[1], parts[2]))
    }

    private const val NONE = "none"
}

/** 快取裡的結果：focus 為 null 代表「已偵測過，沒有人臉」。 */
data class CachedFocus(val focus: FaceFocus?)
