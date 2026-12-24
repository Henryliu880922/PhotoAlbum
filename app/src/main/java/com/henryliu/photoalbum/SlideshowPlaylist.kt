package com.henryliu.photoalbum

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import java.time.LocalDate
import java.time.ZoneId

/**
 * 輪播播放清單：按「播放」開始輪播（含充電自動輪播與螢幕保護程式）時，
 * 只播放符合來源與拍攝日期條件的照片；點相簿縮圖檢視不受影響。
 */
enum class PlaylistSource(val id: Int) {
    /** 跟隨相簿畫面目前顯示的照片（含資料夾與最愛篩選）。 */
    FOLLOW_ALBUM(0),
    /** 所有資料夾中標記為最愛的照片。 */
    FAVORITES(1),
    /** 播放清單專用的資料夾選擇（與相簿畫面的資料夾篩選互相獨立）。 */
    FOLDERS(2);

    companion object {
        fun fromId(id: Int): PlaylistSource = entries.firstOrNull { it.id == id } ?: FOLLOW_ALBUM
    }
}

enum class PlaylistDateRange(val id: Int, val recentDays: Int?) {
    ANY(0, null),
    LAST_7_DAYS(1, 7),
    LAST_30_DAYS(2, 30),
    LAST_YEAR(3, 365),
    CUSTOM(4, null);

    companion object {
        fun fromId(id: Int): PlaylistDateRange = entries.firstOrNull { it.id == id } ?: ANY
    }
}

data class SlideshowPlaylistConfig(
    val source: PlaylistSource = PlaylistSource.FOLLOW_ALBUM,
    val folders: Set<String> = emptySet(),
    val dateRange: PlaylistDateRange = PlaylistDateRange.ANY,
    /** 自訂區間起訖日（LocalDate.toEpochDay），含當天。 */
    val customStartEpochDay: Long? = null,
    val customEndEpochDay: Long? = null
) {
    /** 是否有任何條件與「直接播放相簿畫面」不同。 */
    val isActive: Boolean
        get() = source != PlaylistSource.FOLLOW_ALBUM || dateRange != PlaylistDateRange.ANY
}

/**
 * 依日期條件算出允許的時間範圍（epoch 毫秒，含兩端）；回傳 null 代表不篩選日期。
 * 「最近 N 天」包含今天，從 N-1 天前的 00:00 起算。
 */
fun resolvePlaylistDateWindow(
    config: SlideshowPlaylistConfig,
    today: LocalDate,
    zone: ZoneId
): LongRange? {
    fun startOf(day: LocalDate): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()
    return when (config.dateRange) {
        PlaylistDateRange.ANY -> null
        PlaylistDateRange.CUSTOM -> {
            val startDay = config.customStartEpochDay ?: return null
            val endDay = config.customEndEpochDay ?: startDay
            val (from, to) = if (startDay <= endDay) startDay to endDay else endDay to startDay
            startOf(LocalDate.ofEpochDay(from))..(startOf(LocalDate.ofEpochDay(to).plusDays(1)) - 1)
        }
        else -> {
            val days = config.dateRange.recentDays ?: return null
            startOf(today.minusDays((days - 1).toLong()))..Long.MAX_VALUE
        }
    }
}

/** 解析 EXIF 日期字串「yyyy:MM:dd HH:mm:ss」為 epoch 毫秒；格式不符或為 0000 佔位值時回傳 null。 */
fun parseExifDateTime(raw: String?, zone: ZoneId): Long? {
    val text = raw?.trim()?.takeIf { it.length >= 19 } ?: return null
    return try {
        val local = java.time.LocalDateTime.parse(
            text.substring(0, 19),
            java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
        )
        if (local.year < 1900) null else local.atZone(zone).toInstant().toEpochMilli()
    } catch (_: Exception) {
        null
    }
}

/**
 * 依來源（最愛）與日期範圍篩選；資料夾來源在載入階段已處理，這裡不再過濾。
 * 日期未知的照片在有日期條件時會被排除。
 */
fun <T> filterPlaylistItems(
    items: List<T>,
    keyOf: (T) -> String,
    source: PlaylistSource,
    favoriteKeys: Set<String>,
    dateWindow: LongRange?,
    dateOf: (T) -> Long?
): List<T> {
    return items.filter { item ->
        if (source == PlaylistSource.FAVORITES && keyOf(item) !in favoriteKeys) return@filter false
        if (dateWindow != null) {
            val date = dateOf(item) ?: return@filter false
            if (date !in dateWindow) return@filter false
        }
        true
    }
}

object SlideshowPlaylistStore {
    private const val KEY_SOURCE = "playlist_source"
    internal const val KEY_FOLDERS = "playlist_folders"
    private const val KEY_DATE_RANGE = "playlist_date_range"
    private const val KEY_CUSTOM_START = "playlist_custom_start_day"
    private const val KEY_CUSTOM_END = "playlist_custom_end_day"
    const val KEY_LAST_INDEX = "playlist_last_index"

    /** 備份與還原用的 key，依型別分組。 */
    internal val BACKUP_INT_KEYS = listOf(KEY_SOURCE, KEY_DATE_RANGE)
    internal val BACKUP_DAY_KEYS = listOf(KEY_CUSTOM_START, KEY_CUSTOM_END)

    fun load(prefs: SharedPreferences): SlideshowPlaylistConfig = SlideshowPlaylistConfig(
        source = PlaylistSource.fromId(prefs.getInt(KEY_SOURCE, 0)),
        folders = prefs.getStringSet(KEY_FOLDERS, emptySet())?.toSet() ?: emptySet(),
        dateRange = PlaylistDateRange.fromId(prefs.getInt(KEY_DATE_RANGE, 0)),
        customStartEpochDay = if (prefs.contains(KEY_CUSTOM_START)) prefs.getLong(KEY_CUSTOM_START, 0L) else null,
        customEndEpochDay = if (prefs.contains(KEY_CUSTOM_END)) prefs.getLong(KEY_CUSTOM_END, 0L) else null
    )

    fun save(prefs: SharedPreferences, config: SlideshowPlaylistConfig) {
        prefs.edit {
            putInt(KEY_SOURCE, config.source.id)
            putStringSet(KEY_FOLDERS, config.folders)
            putInt(KEY_DATE_RANGE, config.dateRange.id)
            config.customStartEpochDay?.let { putLong(KEY_CUSTOM_START, it) } ?: remove(KEY_CUSTOM_START)
            config.customEndEpochDay?.let { putLong(KEY_CUSTOM_END, it) } ?: remove(KEY_CUSTOM_END)
            putInt(KEY_LAST_INDEX, 0)
        }
    }

    fun reset(prefs: SharedPreferences) {
        prefs.edit {
            remove(KEY_SOURCE)
            remove(KEY_FOLDERS)
            remove(KEY_DATE_RANGE)
            remove(KEY_CUSTOM_START)
            remove(KEY_CUSTOM_END)
            remove(KEY_LAST_INDEX)
        }
    }
}

/** 與相簿畫面相同的合併載入：直接掃描與 MediaStore 取張數較多者。 */
internal fun loadMergedPhotoList(
    context: Context,
    sortNewestFirst: Boolean,
    selectedFolders: Set<String>,
    hiddenFolders: Set<String>
): List<Uri> {
    val direct = scanDirectMediaSnapshot(sortNewestFirst, selectedFolders, hiddenFolders).uris
    val mediaStore = MediaRepository.loadDeviceImages(context, sortNewestFirst, selectedFolders, hiddenFolders)
    return when {
        direct.size >= mediaStore.size && direct.isNotEmpty() -> direct
        mediaStore.isNotEmpty() -> mediaStore
        else -> direct
    }
}

/**
 * 建立實際輪播用的照片清單（需在背景執行緒呼叫）。
 * @param albumUris 相簿畫面目前顯示的照片，來源為「跟隨相簿」時使用。
 */
internal fun buildSlideshowPlaylist(
    context: Context,
    config: SlideshowPlaylistConfig,
    albumUris: List<Uri>,
    favoriteUris: Set<String>,
    hiddenFolders: Set<String>,
    sortNewestFirst: Boolean
): List<Uri> {
    if (!config.isActive) return albumUris
    val base = when (config.source) {
        PlaylistSource.FOLLOW_ALBUM -> albumUris
        PlaylistSource.FAVORITES -> loadMergedPhotoList(context, sortNewestFirst, emptySet(), hiddenFolders)
        PlaylistSource.FOLDERS -> loadMergedPhotoList(
            context,
            sortNewestFirst,
            normalizeSelectedFolders(config.folders),
            hiddenFolders
        )
    }
    val window = resolvePlaylistDateWindow(config, LocalDate.now(), ZoneId.systemDefault())
    val dates = if (window != null) MediaRepository.loadPhotoDates(context, base) else emptyMap()
    return filterPlaylistItems(
        items = base,
        keyOf = { it.toString() },
        source = config.source,
        favoriteKeys = favoriteUris,
        dateWindow = window,
        dateOf = { dates[it.toString()] }
    )
}
