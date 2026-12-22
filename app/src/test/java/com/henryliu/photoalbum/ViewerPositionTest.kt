package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerPositionTest {

    @Test
    fun eachSessionHasItsOwnKey() {
        val keys = ViewerSession.entries.map { ViewerPositionStore.indexKeyFor(it) }
        assertEquals(keys.size, keys.toSet().size)
        assertNotEquals(
            ViewerPositionStore.indexKeyFor(ViewerSession.BROWSE),
            ViewerPositionStore.indexKeyFor(ViewerSession.PLAY)
        )
    }

    @Test
    fun legacySharedKeyMigratesToPlay() {
        // 舊版共用的 last_viewer_index 直接成為播放位置
        assertEquals("last_viewer_index", ViewerPositionStore.indexKeyFor(ViewerSession.PLAY))
        assertEquals("playlist_last_index", ViewerPositionStore.indexKeyFor(ViewerSession.PLAYLIST))
    }

    @Test
    fun restorePrefersSavedUri() {
        val uris = listOf("a", "b", "c", "d")
        assertEquals(2, ViewerPositionStore.resolveBrowseRestoreIndex(uris, "c", 0))
        // 前面新增照片導致索引偏移時，仍找得到同一張
        assertEquals(3, ViewerPositionStore.resolveBrowseRestoreIndex(listOf("new") + uris, "c", 2))
    }

    @Test
    fun restoreFallsBackToIndexWhenUriMissing() {
        val uris = listOf("a", "b", "c")
        assertEquals(1, ViewerPositionStore.resolveBrowseRestoreIndex(uris, "gone", 1))
        assertEquals(2, ViewerPositionStore.resolveBrowseRestoreIndex(uris, "gone", 99))
    }

    @Test
    fun restoreReturnsNullWithoutHistoryOrPhotos() {
        assertNull(ViewerPositionStore.resolveBrowseRestoreIndex(listOf("a"), null, 0))
        assertNull(ViewerPositionStore.resolveBrowseRestoreIndex(emptyList(), "a", 3))
    }

    @Test
    fun playPositionUsesAlbumIndexWithoutPlaylist() {
        val album = listOf("a", "b", "c")
        assertEquals(2, ViewerPositionStore.resolvePlayPositionInAlbum(album, null, 0, 2))
        assertNull(ViewerPositionStore.resolvePlayPositionInAlbum(album, null, 0, 0))
        assertNull(ViewerPositionStore.resolvePlayPositionInAlbum(album, null, 0, 5))
    }

    @Test
    fun playPositionFindsPlaylistPhotoInAlbum() {
        val album = listOf("a", "b", "c", "d")
        val playlist = listOf("b", "d")
        assertEquals(3, ViewerPositionStore.resolvePlayPositionInAlbum(album, playlist, 1, 0))
        assertNull(ViewerPositionStore.resolvePlayPositionInAlbum(album, playlist, 0, 2))
        assertNull(ViewerPositionStore.resolvePlayPositionInAlbum(listOf("a"), playlist, 1, 0))
    }
}
