package com.henryliu.photoalbum

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

data class BackupExportResult(
    val favoriteCount: Int,
    /** 已標記最愛但照片已不在裝置上，沒有寫進備份的張數。 */
    val missingFavoriteCount: Int
)

data class BackupRestoreResult(val matchedFavorites: Int, val totalFavorites: Int)

/** 備份與還原的檔案讀寫；檔案位置由使用者在系統檔案選擇器指定，不需要任何額外權限。全部需在背景執行緒呼叫。 */
object SettingsBackupIo {

    @Throws(IOException::class)
    fun export(context: Context, target: Uri, languageTag: String, appVersion: String): BackupExportResult {
        val prefs = context.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
        val favoriteUris = FavoritesStore.load(prefs)
        val favorites = loadDevicePhotos(context, favoriteUris.map(Uri::parse))
            .map { PhotoIdentity(it.name, it.folder, it.sizeBytes, it.takenAt) }
            .distinct()
        val json = SettingsBackup.encode(
            SettingsBackupData(SettingsBackup.collectSettings(prefs, languageTag), favorites),
            appVersion
        )
        // "wt"：覆蓋既有檔案時先清空，避免舊內容殘留在檔尾
        val stream = context.contentResolver.openOutputStream(target, "wt")
            ?: throw IOException("Cannot open $target")
        stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        return BackupExportResult(favorites.size, (favoriteUris.size - favorites.size).coerceAtLeast(0))
    }

    @Throws(IOException::class)
    fun read(context: Context, source: Uri): BackupParseResult {
        val stream = context.contentResolver.openInputStream(source)
            ?: throw IOException("Cannot open $source")
        val bytes = stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                if (out.size() > SettingsBackup.MAX_FILE_BYTES) return BackupParseResult.Invalid
            }
            out.toByteArray()
        }
        return SettingsBackup.parse(String(bytes, Charsets.UTF_8))
    }

    fun restore(context: Context, data: SettingsBackupData): BackupRestoreResult {
        val prefs = context.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE)
        val matched = if (data.favorites.isEmpty()) {
            emptyList()
        } else {
            // 用相簿畫面相同的載入方式，還原的最愛才會和畫面上的照片對得起來
            val photos = try {
                loadDevicePhotos(context, loadMergedPhotoList(context, true, emptySet(), emptySet()))
            } catch (_: SecurityException) {
                emptyList() // 還沒給相片權限：先還原設定，最愛之後可以再還原一次
            }
            matchFavorites(data.favorites, photos).filterNotNull()
        }
        SettingsBackup.apply(prefs, data.settings, matched.map { it.uri }.toSet())
        return BackupRestoreResult(matched.size, data.favorites.size)
    }

    /** 查出照片的檔名、資料夾與大小；已不存在的照片會略過。 */
    @Suppress("DEPRECATION")
    private fun loadDevicePhotos(context: Context, uris: List<Uri>): List<DevicePhoto> {
        val storageRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        val mediaStoreRows = if (uris.any { it.scheme == "content" }) queryMediaStore(context, storageRoot) else emptyMap()
        return uris.mapNotNull { uri ->
            when (uri.scheme) {
                "file" -> {
                    val file = uri.path?.let(::File)?.takeIf { it.isFile } ?: return@mapNotNull null
                    DevicePhoto(
                        uri = uri.toString(),
                        name = file.name,
                        folder = file.parent.orEmpty().removePrefix(storageRoot).trim('/'),
                        sizeBytes = file.length(),
                        readTakenAt = { MediaRepository.readExifTakenText(context, uri) }
                    )
                }
                "content" -> {
                    val id = runCatching { ContentUris.parseId(uri) }.getOrNull()
                    val row = mediaStoreRows[id] ?: return@mapNotNull null
                    DevicePhoto(
                        uri = uri.toString(),
                        name = row.name,
                        folder = row.folder,
                        sizeBytes = row.size,
                        readTakenAt = { MediaRepository.readExifTakenText(context, uri) }
                    )
                }
                else -> null
            }
        }
    }

    private class MediaRow(val name: String, val folder: String, val size: Long)

    @Suppress("DEPRECATION")
    private fun queryMediaStore(context: Context, storageRoot: String): Map<Long, MediaRow> {
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val pathColumn = if (hasRelativePath) MediaStore.Images.Media.RELATIVE_PATH else MediaStore.Images.Media.DATA
        val rows = HashMap<Long, MediaRow>()
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                pathColumn
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1) ?: continue
                val path = cursor.getString(3).orEmpty()
                val folder = if (hasRelativePath) path else File(path).parent.orEmpty().removePrefix(storageRoot)
                rows[cursor.getLong(0)] = MediaRow(name, folder.trim('/'), cursor.getLong(2))
            }
        }
        return rows
    }
}
