package com.henryliu.photoalbum

import android.content.SharedPreferences
import androidx.core.content.edit
import com.henryliu.photoalbum.ui.theme.ALL_ALBUM_THEMES
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 最愛照片的識別資料。換裝置後照片的 MediaStore 編號（甚至路徑）都會變，
 * 所以備份檔記的是檔名、資料夾、大小與拍攝時間，還原時再用這些資料找回照片。
 */
data class PhotoIdentity(
    val name: String,
    /** 相對於儲存空間根目錄的資料夾，例如 DCIM/Camera。 */
    val folder: String,
    val sizeBytes: Long,
    /** EXIF 原始拍攝時間字串；直接比對字串，不受裝置時區影響。沒有 EXIF 時為 null。 */
    val takenAt: String?
)

data class SettingsBackupData(
    val settings: Map<String, Any>,
    val favorites: List<PhotoIdentity>
)

/** 備份檔的讀取結果。 */
sealed interface BackupParseResult {
    data class Success(val data: SettingsBackupData) : BackupParseResult
    /** 不是本 App 的備份檔，或內容損毀。 */
    data object Invalid : BackupParseResult
    /** 由較新版本的 App 匯出，格式這一版看不懂。 */
    data object TooNew : BackupParseResult
}

/**
 * 設定與最愛的備份格式（JSON）。只處理白名單內的設定，且逐項檢查型別與範圍，
 * 避免損毀或被改過的檔案寫入會讓 App 閃退的值。
 */
object SettingsBackup {
    const val FORMAT = "photoalbum-backup"
    const val SCHEMA_VERSION = 1
    const val KEY_APP_LANGUAGE = "app_language"
    /** 備份檔大小上限，避免誤選大檔案時耗盡記憶體。 */
    const val MAX_FILE_BYTES = 8 * 1024 * 1024

    private const val MAX_EPOCH_DAY = 365_000L

    private val asBoolean: (Any) -> Any? = { it as? Boolean }
    private val asString: (Any) -> Any? = { it as? String }

    private fun asInt(valid: (Int) -> Boolean): (Any) -> Any? = { raw ->
        when (raw) {
            is Int -> raw
            is Long -> raw.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
            else -> null
        }?.takeIf(valid)
    }

    private val asEpochDay: (Any) -> Any? = { raw ->
        when (raw) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> null
        }?.takeIf { it in -MAX_EPOCH_DAY..MAX_EPOCH_DAY }
    }

    private val asStringSet: (Any) -> Any? = { raw ->
        when (raw) {
            is JSONArray -> (0 until raw.length()).mapNotNull { raw.opt(it) as? String }.toSet()
            is Set<*> -> raw.filterIsInstance<String>().toSet()
            else -> null
        }
    }

    /**
     * 會備份的設定。新增設定時要一併加到這裡。
     * 刻意不含：播放與瀏覽位置（換裝置後照片順序不同）、已看過使用說明、最愛（另外處理）。
     */
    private val decoders: Map<String, (Any) -> Any?> = mapOf(
        "grid_columns" to asInt { it in MIN_GRID_COLUMNS..MAX_GRID_COLUMNS },
        PREF_GRID_COLUMNS_PORTRAIT to asInt { it in MIN_GRID_COLUMNS..MAX_GRID_COLUMNS },
        PREF_GRID_COLUMNS_LANDSCAPE to asInt { it in MIN_GRID_COLUMNS..MAX_GRID_COLUMNS },
        "sort_newest_first" to asBoolean,
        ViewerPositionStore.KEY_RESTORE_BROWSE to asBoolean,
        PREF_GROUP_BY_MONTH to asBoolean,
        "selected_folders" to asStringSet,
        "selected_folder" to asString,
        "hidden_folders" to asStringSet,
        "slideshow_seconds" to asInt { it in 1..3600 },
        "slideshow_shuffle" to asBoolean,
        "show_photo_info" to asBoolean,
        SlideTransition.PREF_KEY to asString,
        "keep_screen_on" to asBoolean,
        "auto_start_on_charge" to asBoolean,
        SlideshowAutoStop.KEY_TIMER_MINUTES to asInt { it in SlideshowAutoStop.TIMER_OPTIONS },
        SlideshowAutoStop.KEY_LOW_BATTERY to asBoolean,
        AmbientBrightness.PREF_KEY to asBoolean,
        "night_sleep_enabled" to asBoolean,
        "night_sleep_start_hour" to asInt { it in 0..23 },
        "night_sleep_start_minute" to asInt { it in 0..59 },
        "night_sleep_end_hour" to asInt { it in 0..23 },
        "night_sleep_end_minute" to asInt { it in 0..59 },
        "night_sleep_show_clock" to asBoolean,
        "theme_mode" to asInt { id -> ALL_ALBUM_THEMES.any { it.id == id } },
        "festival_auto_theme" to asBoolean,
        FestivalEffect.PREF_KEY to asBoolean,
        Season.PREF_KEY to asBoolean,
        EffectIntensity.PREF_KEY to asString,
        KEY_APP_LANGUAGE to { raw -> (raw as? String)?.takeIf { it in setOf("system", "zh-TW", "en") } }
    ) + SlideshowPlaylistStore.BACKUP_INT_KEYS.associateWith { asInt { it >= 0 } } +
        SlideshowPlaylistStore.BACKUP_DAY_KEYS.associateWith { asEpochDay } +
        mapOf(SlideshowPlaylistStore.KEY_FOLDERS to asStringSet)

    /** 還原後要歸零的位置：照片清單已經不同，舊索引沒有意義。 */
    private val positionKeys = listOf(
        ViewerPositionStore.KEY_PLAY_INDEX,
        ViewerPositionStore.KEY_BROWSE_INDEX,
        ViewerPositionStore.KEY_BROWSE_URI,
        SlideshowPlaylistStore.KEY_LAST_INDEX
    )

    /** 取出目前的設定；沒改過的項目不會列出，還原時會回到預設值。 */
    fun collectSettings(prefs: SharedPreferences, languageTag: String): Map<String, Any> {
        val all = prefs.all
        return decoders.mapNotNull { (key, decode) ->
            all[key]?.let(decode)?.let { key to it }
        }.toMap() + (KEY_APP_LANGUAGE to languageTag)
    }

    fun encode(data: SettingsBackupData, appVersion: String): String {
        val settings = JSONObject()
        data.settings.toSortedMap().forEach { (key, value) ->
            settings.put(key, if (value is Set<*>) JSONArray(value.map { it.toString() }.sorted()) else value)
        }
        val favorites = JSONArray()
        data.favorites.forEach { photo ->
            favorites.put(
                JSONObject()
                    .put("name", photo.name)
                    .put("folder", photo.folder)
                    .put("size", photo.sizeBytes)
                    .apply { photo.takenAt?.let { put("taken", it) } }
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("schema", SCHEMA_VERSION)
            .put("appVersion", appVersion)
            .put("settings", settings)
            .put("favorites", favorites)
            .toString(2)
    }

    fun parse(text: String): BackupParseResult {
        val root = try {
            JSONObject(text.removePrefix("\uFEFF"))
        } catch (_: JSONException) {
            return BackupParseResult.Invalid
        }
        if (root.optString("format") != FORMAT) return BackupParseResult.Invalid
        val schema = root.optInt("schema", 0)
        if (schema > SCHEMA_VERSION) return BackupParseResult.TooNew
        val rawSettings = root.optJSONObject("settings")
        if (schema < 1 || rawSettings == null) return BackupParseResult.Invalid

        val settings = decoders.mapNotNull { (key, decode) ->
            rawSettings.opt(key)?.let(decode)?.let { key to it }
        }.toMap()
        val rawFavorites = root.optJSONArray("favorites") ?: JSONArray()
        val favorites = (0 until rawFavorites.length()).mapNotNull { i ->
            val item = rawFavorites.optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PhotoIdentity(
                name = name,
                folder = item.optString("folder"),
                sizeBytes = item.optLong("size", 0L),
                takenAt = item.optString("taken").takeIf { it.isNotBlank() }
            )
        }
        return BackupParseResult.Success(SettingsBackupData(settings, favorites))
    }

    /**
     * 一次寫入還原結果。設定以備份檔為準（備份檔沒有的項目回到預設值）；
     * 最愛則和裝置上現有的合併，不會刪掉原本標記的照片。
     */
    fun apply(prefs: SharedPreferences, settings: Map<String, Any>, matchedFavoriteUris: Set<String>) {
        val favorites = FavoritesStore.load(prefs) + matchedFavoriteUris
        prefs.edit(commit = true) {
            (decoders.keys + positionKeys).forEach { remove(it) }
            settings.filterKeys { it in decoders }.forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            putStringSet(FavoritesStore.KEY_FAVORITE_URIS, favorites)
        }
    }
}

/** 裝置上的一張照片；拍攝時間要開檔讀 EXIF，所以只在需要時才讀。 */
class DevicePhoto(
    val uri: String,
    val name: String,
    val folder: String,
    val sizeBytes: Long,
    readTakenAt: () -> String?
) {
    val takenAt: String? by lazy(LazyThreadSafetyMode.NONE, readTakenAt)
}

/**
 * 在裝置照片中找出備份的最愛，回傳每一筆對到的照片（對不到為 null）。依序比對：
 * 1. 檔名與大小都相同（有多張時優先同資料夾，再來是拍攝時間相同）
 * 2. 檔名與拍攝時間相同（傳輸時被重新壓縮，大小改變）
 * 3. 大小與拍攝時間相同（檔案被改名）
 */
fun matchFavorites(favorites: List<PhotoIdentity>, photos: List<DevicePhoto>): List<DevicePhoto?> {
    val byName = photos.groupBy { it.name.lowercase() }
    val bySize = photos.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }

    fun List<DevicePhoto>.best(target: PhotoIdentity): DevicePhoto? =
        if (size <= 1) {
            firstOrNull()
        } else {
            firstOrNull { it.folder.equals(target.folder, ignoreCase = true) }
                ?: firstOrNull { target.takenAt != null && it.takenAt == target.takenAt }
                ?: first()
        }

    return favorites.map { target ->
        val sameName = byName[target.name.lowercase()].orEmpty()
        sameName.filter { target.sizeBytes > 0L && it.sizeBytes == target.sizeBytes }.best(target)
            ?: target.takenAt?.let { taken ->
                sameName.filter { it.takenAt == taken }.best(target)
                    ?: bySize[target.sizeBytes].orEmpty().filter { it.takenAt == taken }.best(target)
            }
    }
}
