package com.henryliu.photoalbum

import kotlin.random.Random

enum class SlideshowOrder { SEQUENTIAL, SHUFFLE }

data class SleepWindow(
    val startMinutes: Int, // 0..1439，例如 23:30 = 1410
    val endMinutes: Int,   // 0..1439，例如 06:30 = 390
    val chargingOnly: Boolean = false
)

fun isMinuteInSleepWindow(nowMinutes: Int, window: SleepWindow, isCharging: Boolean): Boolean {
    if (window.chargingOnly && !isCharging) return false
    val m = ((nowMinutes % 1440) + 1440) % 1440
    val s = ((window.startMinutes % 1440) + 1440) % 1440
    val e = ((window.endMinutes % 1440) + 1440) % 1440
    if (s == e) return false
    return if (s < e) m in s until e else (m >= s || m < e)
}

fun isAnySleepWindowActive(
    nowMinutes: Int,
    windows: List<SleepWindow>,
    isCharging: Boolean
): Boolean = windows.any { isMinuteInSleepWindow(nowMinutes, it, isCharging) }

fun pickNextSlideshowIndex(
    currentIndex: Int,
    totalCount: Int,
    order: SlideshowOrder,
    recentIndices: Collection<Int> = emptyList(),
    random: Random = Random.Default
): Int {
    if (totalCount <= 1) return 0
    if (order == SlideshowOrder.SEQUENTIAL) return (currentIndex + 1) % totalCount
    val excluded = recentIndices.toMutableSet().apply { add(currentIndex) }
    val candidates = (0 until totalCount).filter { it !in excluded }
    val pool = candidates.ifEmpty { (0 until totalCount).filter { it != currentIndex } }
    return pool[random.nextInt(pool.size)]
}
