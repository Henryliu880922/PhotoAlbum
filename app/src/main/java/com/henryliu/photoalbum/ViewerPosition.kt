package com.henryliu.photoalbum

/**
 * 檢視器是怎麼進去的：決定目前位置要記在哪一個記憶位置。
 * - BROWSE：點縮圖進去（中途按播放也仍記在瀏覽位置）
 * - PLAY：按播放鍵／充電自動輪播進去（中途暫停、手動滑也仍記在播放位置）
 * - PLAYLIST：播放清單有設定條件時的輪播
 */
enum class ViewerSession { BROWSE, PLAY, PLAYLIST }

object ViewerPositionStore {
    /** 播放位置沿用舊的共用 key，舊版記憶的位置因此自動歸給播放（螢幕保護程式也讀這個）。 */
    const val KEY_PLAY_INDEX = "last_viewer_index"
    const val KEY_BROWSE_INDEX = "last_browse_index"
    const val KEY_BROWSE_URI = "last_browse_uri"
    /** 重開 App 時捲回上次瀏覽的照片（預設關閉）。 */
    const val KEY_RESTORE_BROWSE = "restore_browse_position"

    fun indexKeyFor(session: ViewerSession): String = when (session) {
        ViewerSession.BROWSE -> KEY_BROWSE_INDEX
        ViewerSession.PLAY -> KEY_PLAY_INDEX
        ViewerSession.PLAYLIST -> SlideshowPlaylistStore.KEY_LAST_INDEX
    }

    /**
     * 算出重開 App 時要捲回的格狀索引：優先找上次瀏覽的那張照片（相簿內容增減後仍準確），
     * 找不到時退回記住的索引；清單為空或沒有瀏覽記錄時回傳 null。
     */
    fun resolveBrowseRestoreIndex(uris: List<String>, savedUri: String?, savedIndex: Int): Int? {
        if (uris.isEmpty()) return null
        if (savedUri != null) {
            val found = uris.indexOf(savedUri)
            if (found >= 0) return found
        }
        if (savedUri == null && savedIndex <= 0) return null
        return savedIndex.coerceIn(0, uris.lastIndex)
    }

    /**
     * 上次播放到的照片在相簿畫面中的索引（給「跳到播放位置」用）。
     * 播放清單啟用時（playlistUris 非 null）以清單中的那張照片到相簿裡找；
     * 否則播放位置就是相簿索引。沒有播放記錄（索引 0）或找不到時回傳 null。
     */
    fun resolvePlayPositionInAlbum(
        albumUris: List<String>,
        playlistUris: List<String>?,
        playlistIndex: Int,
        playIndex: Int
    ): Int? {
        if (albumUris.isEmpty()) return null
        if (playlistUris != null) {
            if (playlistIndex <= 0) return null
            val uri = playlistUris.getOrNull(playlistIndex) ?: return null
            return albumUris.indexOf(uri).takeIf { it >= 0 }
        }
        if (playIndex <= 0 || playIndex > albumUris.lastIndex) return null
        return playIndex
    }
}
