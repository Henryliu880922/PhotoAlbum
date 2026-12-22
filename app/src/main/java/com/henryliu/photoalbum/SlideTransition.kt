package com.henryliu.photoalbum

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.net.Uri

/**
 * 換照片時的轉場特效（類似簡報的切換動畫）。
 * FADE 是原本的淡入淡出，也是預設值，既有使用者不會感覺到變化。
 */
enum class SlideTransition(val key: String, val labelRes: Int) {
    FADE("fade", R.string.transition_fade),
    PUSH("push", R.string.transition_push),
    PUSH_UP("push_up", R.string.transition_push_up),
    COVER("cover", R.string.transition_cover),
    ZOOM("zoom", R.string.transition_zoom),
    RANDOM("random", R.string.transition_random);

    companion object {
        const val PREF_KEY = "slideshow_transition"

        fun fromKey(key: String?): SlideTransition = entries.firstOrNull { it.key == key } ?: FADE

        /** 隨機模式依照片序號挑一種實際特效（同一張每次一樣，不會挑到 RANDOM 本身）。 */
        fun resolve(selected: SlideTransition, index: Int): SlideTransition {
            if (selected != RANDOM) return selected
            val pool = entries.filter { it != RANDOM }
            return pool[Math.floorMod(index * 7 + 3, pool.size)]
        }

        /** 判斷是往後一張（true）還是往前一張：環狀清單中從最後一張跳回第一張也算往後。 */
        fun isForward(fromIndex: Int, toIndex: Int, total: Int): Boolean {
            if (total <= 1) return true
            if (fromIndex == total - 1 && toIndex == 0) return true
            if (fromIndex == 0 && toIndex == total - 1) return false
            return toIndex >= fromIndex
        }
    }
}

/** 輪播畫面中的一張照片：序號用來決定轉場方向與隨機特效。 */
data class SlideFrame(val uri: Uri, val index: Int)

private const val TRANSITION_MS = 800

/** 依特效與方向產生 AnimatedContent 用的轉場。 */
fun AnimatedContentTransitionScope<SlideFrame>.slideTransform(
    selected: SlideTransition,
    total: Int
): ContentTransform {
    val effect = SlideTransition.resolve(selected, targetState.index)
    val dir = if (SlideTransition.isForward(initialState.index, targetState.index, total)) 1 else -1
    val spec = tween<Float>(TRANSITION_MS, easing = FastOutSlowInEasing)
    val offsetSpec = tween<androidx.compose.ui.unit.IntOffset>(TRANSITION_MS, easing = FastOutSlowInEasing)
    return when (effect) {
        SlideTransition.FADE, SlideTransition.RANDOM ->
            fadeIn(spec) togetherWith fadeOut(spec)
        SlideTransition.PUSH ->
            slideInHorizontally(offsetSpec) { it * dir } togetherWith
                slideOutHorizontally(offsetSpec) { -it * dir }
        SlideTransition.PUSH_UP ->
            slideInVertically(offsetSpec) { it * dir } togetherWith
                slideOutVertically(offsetSpec) { -it * dir }
        SlideTransition.COVER ->
            // 新照片從側邊滑入蓋住舊照片，舊照片原地慢慢變暗淡出
            slideInHorizontally(offsetSpec) { it * dir } togetherWith
                fadeOut(tween(TRANSITION_MS, delayMillis = TRANSITION_MS / 2))
        SlideTransition.ZOOM ->
            (scaleIn(spec, initialScale = 0.85f) + fadeIn(spec)) togetherWith
                (scaleOut(spec, targetScale = 1.15f) + fadeOut(spec))
    }
}
