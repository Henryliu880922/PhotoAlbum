package com.henryliu.photoalbum

import android.content.Context
import androidx.core.content.edit

/** 清掉已移除功能留下的資料（人臉置中的開關、偵測方式與偵測結果快取）。 */
object LegacyDataCleanup {
    private const val FACE_FOCUS_CACHE_PREFS = "face_focus_cache"
    private val REMOVED_KEYS = listOf("face_focus_enabled", "face_focus_mode")

    fun run(context: Context) {
        val prefs = context.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
        if (REMOVED_KEYS.any { prefs.contains(it) }) {
            prefs.edit { REMOVED_KEYS.forEach { remove(it) } }
        }
        context.deleteSharedPreferences(FACE_FOCUS_CACHE_PREFS)
    }
}
