package com.henryliu.photoalbum

import android.content.SharedPreferences
import androidx.core.content.edit

object FavoritesStore {
    internal const val KEY_FAVORITE_URIS = "favorite_photo_uris"

    fun load(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_FAVORITE_URIS, emptySet())?.toSet() ?: emptySet()

    fun toggle(prefs: SharedPreferences, uriString: String): Set<String> {
        val next = load(prefs).toMutableSet()
        if (!next.add(uriString)) {
            next.remove(uriString)
        }
        prefs.edit { putStringSet(KEY_FAVORITE_URIS, next) }
        return next
    }
}
