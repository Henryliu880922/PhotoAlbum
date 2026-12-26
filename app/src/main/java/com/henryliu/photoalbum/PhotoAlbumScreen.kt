package com.henryliu.photoalbum

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.henryliu.photoalbum.ui.theme.ALL_ALBUM_THEMES
import com.henryliu.photoalbum.ui.theme.LocalAlbumVisuals
import com.henryliu.photoalbum.ui.theme.PhotoAlbumTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import com.henryliu.photoalbum.BuildConfig

@Suppress("DEPRECATION")
private fun applyAppLanguage(context: Context, langTag: String) {
    val targetLocale = if (langTag == "system") {
        Resources.getSystem().configuration.locales[0]
    } else {
        Locale.forLanguageTag(langTag)
    }
    Locale.setDefault(targetLocale)
    val res = context.resources
    val config = Configuration(res.configuration)
    config.setLocale(targetLocale)
    res.updateConfiguration(config, res.displayMetrics)
}

@Suppress("SpellCheckingInspection")
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")

private fun getMonitoredRootDirs(): List<File> {
    return listOfNotNull(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    ).filter { it.exists() && it.isDirectory }
}

private fun collectAllWatchableDirs(): List<File> {
    val dirs = mutableListOf<File>()
    for (root in getMonitoredRootDirs()) {
        root.walkTopDown()
            .maxDepth(4)
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .forEach { dirs.add(it) }
    }
    return dirs
}

internal data class DirectMediaSnapshot(
    val uris: List<Uri>,
    val folders: List<String>,
    val filePaths: List<String>,
    val directFolderCounts: Map<String, Int> = emptyMap()
)

internal fun scanDirectMediaSnapshot(
    sortNewestFirst: Boolean,
    selectedFolder: String?,
    hiddenFolders: Set<String> = emptySet()
): DirectMediaSnapshot {
    return scanDirectMediaSnapshot(
        sortNewestFirst = sortNewestFirst,
        selectedFolders = setOfNotNull(selectedFolder),
        hiddenFolders = hiddenFolders
    )
}

internal fun scanDirectMediaSnapshot(
    sortNewestFirst: Boolean,
    selectedFolders: Set<String> = emptySet(),
    hiddenFolders: Set<String> = emptySet()
): DirectMediaSnapshot {
    val externalRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
    val allImageFiles = mutableListOf<File>()
    val folderSet = sortedSetOf<String>()
    val directFolderCounts = mutableMapOf<String, Int>()

    fun resolveRelativeFolder(file: File): String {
        val parentPath = file.parentFile?.absolutePath ?: ""
        return if (parentPath.startsWith(externalRoot)) {
            parentPath.removePrefix(externalRoot).trimEnd('/')
        } else {
            (file.parentFile?.name ?: "").trimEnd('/')
        }
    }

    for (root in getMonitoredRootDirs()) {
        root.walkTopDown()
            .maxDepth(4)
            .filter { file ->
                file.isFile &&
                        !file.name.startsWith(".") &&
                        file.length() > 0L &&
                        file.extension.lowercase(Locale.ROOT) in IMAGE_EXTENSIONS
            }
            .forEach { file ->
                allImageFiles.add(file)
                val relativeFolder = resolveRelativeFolder(file)
                directFolderCounts[relativeFolder] = (directFolderCounts[relativeFolder] ?: 0) + 1
                if (relativeFolder.isNotEmpty()) {
                    folderSet.addAll(expandAncestorPaths(listOf(relativeFolder)))
                }
            }
    }

    val filteredFiles = allImageFiles.filter { file ->
        val relativeFolder = resolveRelativeFolder(file)
        if (relativeFolder.isNotEmpty() && isPathHidden(relativeFolder, hiddenFolders)) {
            false
        } else {
            isPathSelected(relativeFolder, selectedFolders)
        }
    }

    val sortedFiles = if (sortNewestFirst) {
        filteredFiles.sortedByDescending { it.lastModified() }
    } else {
        filteredFiles.sortedBy { it.lastModified() }
    }

    return DirectMediaSnapshot(
        uris = sortedFiles.map { Uri.fromFile(it) },
        folders = folderSet.toList(),
        filePaths = allImageFiles.map { it.absolutePath },
        directFolderCounts = directFolderCounts
    )
}

/** 設定頁的類別（第一層）。 */
enum class SettingsCategory(val titleRes: Int, val summaryRes: Int) {
    SOURCE(R.string.settings_cat_source, R.string.settings_cat_source_summary),
    DISPLAY(R.string.settings_cat_display, R.string.settings_cat_display_summary),
    SLIDESHOW(R.string.settings_cat_slideshow, R.string.settings_cat_slideshow_summary),
    FRAME(R.string.settings_cat_frame, R.string.settings_cat_frame_summary),
    APPEARANCE(R.string.settings_cat_appearance, R.string.settings_cat_appearance_summary),
    OTHER(R.string.settings_cat_other, R.string.settings_cat_other_summary)
}

/** 設定第一層的類別列：標題、包含哪些設定的摘要，點了進入該類別。 */
@Composable
private fun SettingsCategoryRow(title: String, summary: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 設定第二層的標題列：返回鍵 + 類別名稱。 */
@Composable
private fun SettingsCategoryTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_settings_back)
            )
        }
        Text(text = title, style = MaterialTheme.typography.titleLarge)
    }
}

/** 首頁上方的圖示按鈕；長按時在按鈕下方顯示 [label] 提示泡泡，放開後自動消失，不觸發點擊。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemedTopBarButton(
    visuals: com.henryliu.photoalbum.ui.theme.AlbumThemeVisuals,
    label: String,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(visuals.topBarBtnCornerRadius)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            PlainTooltip(
                maxWidth = 280.dp,
                // 提示會疊在照片上，底色用不透明才看得清楚
                containerColor = visuals.overlayBadgeBg.copy(alpha = 1f),
                contentColor = visuals.overlayBadgeText
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        },
        state = rememberTooltipState()
    ) {
        if (visuals.topBarBtnStyleId == 0) {
            IconButton(onClick = onClick) {
                Box(contentAlignment = Alignment.Center, content = content)
            }
        } else {
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(38.dp)
                    .clip(shape)
                    .background(visuals.topBarBtnBg)
                    .border(
                        width = if (visuals.topBarBtnStyleId == 4) 1.5.dp else 1.2.dp,
                        color = visuals.topBarBtnBorder,
                        shape = shape
                    )
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                // 復古底片主題加上上下底片齒孔裝飾點
                if (visuals.topBarBtnStyleId == 3) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val holeColor = visuals.topBarBtnBorder.copy(alpha = 0.65f)
                        val r = 1.3.dp.toPx()
                        listOf(0.28f, 0.5f, 0.72f).forEach { rx ->
                            drawCircle(holeColor, r, Offset(size.width * rx, 3.2.dp.toPx()))
                            drawCircle(holeColor, r, Offset(size.width * rx, size.height - 3.2.dp.toPx()))
                        }
                    }
                }
                // 暖木主題加上內層細木框裝飾線
                if (visuals.topBarBtnStyleId == 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .border(
                                width = 0.6.dp,
                                color = visuals.topBarBtnBorder.copy(alpha = 0.45f),
                                shape = RoundedCornerShape((visuals.topBarBtnCornerRadius - 2.dp).coerceAtLeast(2.dp))
                            )
                    )
                }
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("KotlinConstantConditions")
@Composable
fun PhotoAlbumApp(
    externalImageUri: Uri? = null,
    onConsumeExternalImageUri: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE) }

    // --- 讀取已儲存的語系並即時套用 ---
    var selectedLangTag by remember {
        val currentLocales = AppCompatDelegate.getApplicationLocales()
        val initialTag = when {
            currentLocales.isEmpty -> prefs.getString("app_language", "system") ?: "system"
            currentLocales.toLanguageTags().startsWith("zh", ignoreCase = true) -> "zh-TW"
            currentLocales.toLanguageTags().startsWith("en", ignoreCase = true) -> "en"
            else -> "system"
        }
        applyAppLanguage(context, initialTag)
        mutableStateOf(initialTag)
    }

    // 還原備份後加 1，讓底下所有設定重新從儲存的值讀取
    var settingsGeneration by remember { mutableIntStateOf(0) }
    val backupController = rememberSettingsBackupController(
        languageTag = selectedLangTag,
        onRestored = {
            val restoredTag = prefs.getString(SettingsBackup.KEY_APP_LANGUAGE, "system") ?: "system"
            if (restoredTag != selectedLangTag) {
                applyAppLanguage(context, restoredTag)
                selectedLangTag = restoredTag
                AppCompatDelegate.setApplicationLocales(
                    if (restoredTag == "system") LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(restoredTag)
                )
            }
            settingsGeneration++
        }
    )

    key(selectedLangTag, settingsGeneration) {
        // --- 讀取已儲存的設定值與上次播放位置 ---
        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
        val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val gridColumnsPrefKey = gridColumnsPrefKeyForOrientation(isLandscape)
        val defaultColsForOrientation = defaultGridColumnsForOrientation(isLandscape)
        var gridColumns by remember(gridColumnsPrefKey) {
            val saved = if (prefs.contains(gridColumnsPrefKey)) {
                prefs.getInt(gridColumnsPrefKey, defaultColsForOrientation)
            } else {
                prefs.getInt("grid_columns", defaultColsForOrientation)
            }
            mutableIntStateOf(clampGridColumns(saved))
        }
        var showGridColumnsBadge by remember { mutableStateOf(false) }
        var gridBadgeTrigger by remember { mutableIntStateOf(0) }
        var isPinchingGrid by remember { mutableStateOf(false) }
        var pinchPreviewScale by remember { mutableFloatStateOf(1f) }
        var pinchTransformOrigin by remember { mutableStateOf(TransformOrigin.Center) }
        var gridContainerSize by remember { mutableStateOf(IntSize.Zero) }
        var pendingGridScroll: GridScrollTarget? by remember { mutableStateOf(null) }
        val gridState = rememberLazyGridState()
        val currentGridColumns by rememberUpdatedState(gridColumns)
        val gridSpacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { 2.dp.toPx() }

        LaunchedEffect(gridBadgeTrigger, isPinchingGrid) {
            if (isPinchingGrid) {
                showGridColumnsBadge = true
            } else if (showGridColumnsBadge || gridBadgeTrigger > 0) {
                showGridColumnsBadge = true
                kotlinx.coroutines.delay(950L)
                showGridColumnsBadge = false
            }
        }
        LaunchedEffect(gridColumns, pendingGridScroll) {
            val target = pendingGridScroll ?: return@LaunchedEffect
            gridState.scrollToItem(target.index, target.offsetPx)
            pendingGridScroll = null
        }

        var groupByMonth by remember { mutableStateOf(prefs.getBoolean(PREF_GROUP_BY_MONTH, false)) }
        var sortNewestFirst by remember { mutableStateOf(prefs.getBoolean("sort_newest_first", true)) }
        var selectedFolders by remember {
            mutableStateOf(
                resolveSavedSelectedFolders(
                    hasSavedSetKey = prefs.contains("selected_folders"),
                    savedSet = prefs.getStringSet("selected_folders", emptySet()),
                    legacySingle = prefs.getString("selected_folder", null)
                )
            )
        }
        var visibleFolderPhotoCounts by remember { mutableStateOf(emptyMap<String, Int>()) }
        var allFolderPhotoCounts by remember { mutableStateOf(emptyMap<String, Int>()) }
        var totalVisiblePhotoCount by remember { mutableIntStateOf(0) }

        fun saveSelectedFolders(updated: Set<String>) {
            val normalized = normalizeSelectedFolders(updated)
            selectedFolders = normalized
            prefs.edit {
                putStringSet("selected_folders", normalized)
                remove("selected_folder")
            }
        }
        var hiddenFolders by remember {
            mutableStateOf(prefs.getStringSet("hidden_folders", emptySet())?.toSet() ?: emptySet())
        }
        var allDetectedFolders by remember { mutableStateOf<List<String>>(emptyList()) }
        var showHiddenFoldersManager by remember { mutableStateOf(false) }

        fun saveHiddenFolders(updated: Set<String>) {
            hiddenFolders = updated
            prefs.edit { putStringSet("hidden_folders", updated) }
        }
        var slideshowSeconds by remember { mutableIntStateOf(prefs.getInt("slideshow_seconds", 5)) }
        var slideshowShuffle by remember { mutableStateOf(prefs.getBoolean("slideshow_shuffle", false)) }
        val recentShuffleIndices = remember { ArrayDeque<Int>() }
        var keepScreenOn by remember { mutableStateOf(prefs.getBoolean("keep_screen_on", true)) }
        var showPhotoInfo by remember { mutableStateOf(prefs.getBoolean("show_photo_info", true)) }
        var slideTransition by remember {
            mutableStateOf(SlideTransition.fromKey(prefs.getString(SlideTransition.PREF_KEY, null)))
        }
        var autoStartOnCharge by remember { mutableStateOf(prefs.getBoolean("auto_start_on_charge", false)) }
        var stopTimerMinutes by remember { mutableIntStateOf(prefs.getInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 0)) }
        var stopOnLowBattery by remember { mutableStateOf(prefs.getBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, false)) }
        var ambientBrightnessEnabled by remember {
            mutableStateOf(prefs.getBoolean(AmbientBrightness.PREF_KEY, false))
        }
        var nightSleepEnabled by remember { mutableStateOf(prefs.getBoolean("night_sleep_enabled", false)) }
        var nightSleepStartHour by remember { mutableIntStateOf(prefs.getInt("night_sleep_start_hour", 23)) }
        var nightSleepStartMinute by remember { mutableIntStateOf(prefs.getInt("night_sleep_start_minute", 0)) }
        var nightSleepEndHour by remember { mutableIntStateOf(prefs.getInt("night_sleep_end_hour", 7)) }
        var nightSleepEndMinute by remember { mutableIntStateOf(prefs.getInt("night_sleep_end_minute", 0)) }
        var nightSleepShowClock by remember { mutableStateOf(prefs.getBoolean("night_sleep_show_clock", true)) }
        val isNightSleepActive = rememberIsNightSleepActive(
            enabled = nightSleepEnabled,
            startHour = nightSleepStartHour,
            startMinute = nightSleepStartMinute,
            endHour = nightSleepEndHour,
            endMinute = nightSleepEndMinute
        )
        var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) }
        var festivalAutoEnabled by remember { mutableStateOf(prefs.getBoolean("festival_auto_theme", false)) }
        var festivalEffectEnabled by remember { mutableStateOf(prefs.getBoolean(FestivalEffect.PREF_KEY, false)) }
        var seasonEffectEnabled by remember { mutableStateOf(prefs.getBoolean(Season.PREF_KEY, false)) }
        var effectIntensity by remember {
            mutableStateOf(EffectIntensity.fromKey(prefs.getString(EffectIntensity.PREF_KEY, null)))
        }
        val today by rememberToday()
        val season = remember(today) { Season.on(today) }
        // 實際套用的主題：開啟節慶自動切換且今天是節慶時改用節慶主題，否則維持使用者選的主題
        val effectiveThemeMode = remember(themeMode, festivalAutoEnabled, today) {
            FestivalCalendar.resolveThemeMode(themeMode, festivalAutoEnabled, today)
        }
        var showWelcomeGuide by remember {
            mutableStateOf(!prefs.getBoolean("has_seen_welcome_guide", false))
        }
        var showWhatsNew by remember { mutableStateOf(WhatsNew.shouldShow(prefs)) }
        // 播放位置（按播放鍵輪播）與瀏覽位置（點縮圖檢視）分開記憶，互不覆蓋
        var savedLastIndex by remember { mutableIntStateOf(prefs.getInt(ViewerPositionStore.KEY_PLAY_INDEX, 0)) }
        var savedBrowseIndex by remember { mutableIntStateOf(prefs.getInt(ViewerPositionStore.KEY_BROWSE_INDEX, 0)) }
        var restoreBrowseEnabled by remember {
            mutableStateOf(prefs.getBoolean(ViewerPositionStore.KEY_RESTORE_BROWSE, false))
        }

        fun saveInt(key: String, value: Int) = prefs.edit { putInt(key, value) }
        fun saveBoolean(key: String, value: Boolean) = prefs.edit { putBoolean(key, value) }
        fun saveString(key: String, value: String?) = prefs.edit { putString(key, value) }

        /** 相簿內容（資料夾選擇／隱藏）改變時，播放與瀏覽位置都歸零。 */
        fun resetSavedPositions() {
            savedLastIndex = 0
            savedBrowseIndex = 0
            prefs.edit {
                putInt(ViewerPositionStore.KEY_PLAY_INDEX, 0)
                putInt(ViewerPositionStore.KEY_BROWSE_INDEX, 0)
                remove(ViewerPositionStore.KEY_BROWSE_URI)
            }
        }

        val useDarkTheme = when (effectiveThemeMode) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }

        PhotoAlbumTheme(themeMode = effectiveThemeMode, darkTheme = useDarkTheme) {
            val albumVisuals = LocalAlbumVisuals.current
            var photoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
            var favoriteUris by remember { mutableStateOf(FavoritesStore.load(prefs)) }
            var showFavoritesOnly by rememberSaveable { mutableStateOf(false) }
            val displayedPhotoUris = remember(photoUris, favoriteUris, showFavoritesOnly) {
                if (showFavoritesOnly) photoUris.filter { it.toString() in favoriteUris } else photoUris
            }
            // 快速捲軸與月份分組的年月：用格線實際排序的時間，年月才會照順序變化；和 photoUris 一起更新
            var photoSortDates by remember { mutableStateOf(emptyMap<String, Long>()) }
            val photoMonthPattern = stringResource(R.string.fast_scroll_month_pattern)
            val photoMonthFormatter = remember(photoMonthPattern) { PhotoMonthFormatter(photoMonthPattern) }
            fun albumGridFor(grouped: Boolean): AlbumGridLayout =
                if (grouped) {
                    groupPhotosByMonth(displayedPhotoUris.size, photoMonthFormatter) { index ->
                        photoSortDates[displayedPhotoUris[index].toString()]
                    }
                } else {
                    AlbumGridLayout(displayedPhotoUris.size)
                }
            val albumGrid = remember(displayedPhotoUris, photoSortDates, photoMonthFormatter, groupByMonth) {
                albumGridFor(groupByMonth)
            }
            // 標題高度固定並跟著系統字體放大，捲動位置才算得準
            val monthHeaderStyle = MaterialTheme.typography.titleMedium
            val monthHeaderHeight: Dp
            val monthHeaderPx: Int
            with(androidx.compose.ui.platform.LocalDensity.current) {
                monthHeaderHeight = monthHeaderStyle.lineHeight.toDp() + 20.dp
                monthHeaderPx = monthHeaderHeight.roundToPx()
            }

            val gridHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            val currentOnPinchGridStep by rememberUpdatedState({ step: Int, centroid: Offset ->
                val nextColumns = applyGridColumnStep(gridColumns, step)
                if (nextColumns != gridColumns) {
                    val layoutInfo = gridState.layoutInfo
                    val totalItems = albumGrid.photoCount
                    // 只拿照片當基準，月份標題不算
                    val visibleItems = layoutInfo.visibleItemsInfo.filter { albumGrid.photoIndexOfItem(it.index) != null }
                    if (totalItems > 0 && visibleItems.isNotEmpty()) {
                        val topPaddingPx = layoutInfo.beforeContentPadding.toFloat()
                        // 手指在格線內容區的位置（預覽縮放會移動畫面，先換算回未縮放的版面座標）
                        val fingerX: Float
                        val fingerY: Float
                        if (centroid != Offset.Unspecified) {
                            val scale = pinchPreviewScale.takeIf { it.isFinite() && it > 0f } ?: 1f
                            val pivotX = pinchTransformOrigin.pivotFractionX * gridContainerSize.width
                            val pivotY = pinchTransformOrigin.pivotFractionY * gridContainerSize.height
                            fingerX = pivotX + (centroid.x - pivotX) / scale
                            fingerY = pivotY + (centroid.y - pivotY) / scale - topPaddingPx
                        } else {
                            fingerX = layoutInfo.viewportSize.width / 2f
                            fingerY = layoutInfo.viewportSize.height / 2f - topPaddingPx
                        }
                        val anchorItem = visibleItems.firstOrNull { item ->
                            val left = item.offset.x.toFloat()
                            val top = item.offset.y.toFloat()
                            fingerX >= left && fingerX <= left + item.size.width &&
                                fingerY >= top && fingerY <= top + item.size.height
                        } ?: visibleItems.minByOrNull { item ->
                            val dx = item.offset.x + item.size.width / 2f - fingerX
                            val dy = item.offset.y + item.size.height / 2f - fingerY
                            dx * dx + dy * dy
                        }
                        val anchorPhoto = anchorItem?.let { albumGrid.photoIndexOfItem(it.index) }
                        if (anchorItem != null && anchorPhoto != null && anchorItem.size.height > 0) {
                            // 手指在標題或空白處時，改以最近那張照片的邊緣為準，照片才會留在原位
                            val anchorY = fingerY.coerceIn(
                                anchorItem.offset.y.toFloat(), (anchorItem.offset.y + anchorItem.size.height).toFloat()
                            )
                            pendingGridScroll = computeAnchoredGridScroll(
                                anchorItemIndex = anchorPhoto,
                                anchorFractionY = (anchorY - anchorItem.offset.y) / anchorItem.size.height,
                                fingerYInContentPx = anchorY,
                                availableWidthPx = gridAvailableWidthPx(
                                    cellSizePx = anchorItem.size.width.toFloat(),
                                    columns = gridColumns,
                                    spacingPx = gridSpacingPx
                                ),
                                spacingPx = gridSpacingPx,
                                nextColumns = nextColumns,
                                totalItems = totalItems,
                                sections = albumGrid.sections,
                                headerPx = monthHeaderPx.toFloat()
                            )
                        }
                    }
                    gridColumns = nextColumns
                    prefs.edit { putInt(gridColumnsPrefKey, nextColumns) }
                    gridHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    gridBadgeTrigger++
                }
            })

            /** 開關月份分組；標題會增減格線內容，所以讓目前最上面那張照片留在原位。 */
            fun updateGroupByMonth(enabled: Boolean) {
                val top = gridState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                    albumGrid.photoIndexOfItem(item.index)?.let { item to it }
                }
                pendingGridScroll = if (top == null || !gridState.canScrollBackward) {
                    GridScrollTarget(0, 0)
                } else {
                    val (item, photoIndex) = top
                    computeAnchoredGridScroll(
                        anchorItemIndex = photoIndex,
                        anchorFractionY = 0f,
                        fingerYInContentPx = item.offset.y.toFloat(),
                        availableWidthPx = gridAvailableWidthPx(item.size.width.toFloat(), gridColumns, gridSpacingPx),
                        spacingPx = gridSpacingPx,
                        nextColumns = gridColumns,
                        totalItems = displayedPhotoUris.size,
                        sections = albumGridFor(enabled).sections,
                        headerPx = monthHeaderPx.toFloat()
                    )
                }
                groupByMonth = enabled
                saveBoolean(PREF_GROUP_BY_MONTH, enabled)
            }
            var folderList by remember { mutableStateOf<List<String>>(emptyList()) }
            var showSettings by remember { mutableStateOf(false) }
            var showThemeStore by remember { mutableStateOf(false) }

            var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
            var isSlideshowRunning by rememberSaveable { mutableStateOf(false) }
            var showViewerOverlay by rememberSaveable { mutableStateOf(true) }
            // 輪播中放大照片會先暫停，縮回原大小再繼續
            var wasRunningBeforeZoom by remember { mutableStateOf(false) }
            // 這次輪播開始的時刻，定時停止從這裡算起；放大暫停時仍繼續計時，沒有在輪播時為 null
            var slideshowStartedAt by rememberSaveable { mutableStateOf<Long?>(null) }
            // 自動停止後照片留在畫面上，但不再保持螢幕恆亮；離開檢視或繼續播放時清除
            var autoStopReason by rememberSaveable { mutableStateOf<AutoStopReason?>(null) }

            // 輪播播放清單：按播放鍵／充電自動輪播時改播 playlistUris，點縮圖檢視仍用相簿畫面清單
            var playlistConfig by remember { mutableStateOf(SlideshowPlaylistStore.load(prefs)) }
            var playlistUris by remember { mutableStateOf<List<Uri>?>(null) } // null = 尚未計算完成
            var viewerUsesPlaylist by rememberSaveable { mutableStateOf(false) }
            // 檢視器是否由點縮圖進入：是的話位置記在瀏覽位置，否則記在播放位置
            var viewerIsBrowsing by rememberSaveable { mutableStateOf(false) }
            val viewerPhotoUris = if (viewerUsesPlaylist) playlistUris.orEmpty() else displayedPhotoUris

            var savedPlaylistIndex by remember { mutableIntStateOf(prefs.getInt(SlideshowPlaylistStore.KEY_LAST_INDEX, 0)) }

            fun updatePlaylistConfig(next: SlideshowPlaylistConfig) {
                if (next == playlistConfig) return
                playlistConfig = next
                SlideshowPlaylistStore.save(prefs, next)
                savedPlaylistIndex = 0
            }

            val view = LocalView.current
            val backgroundColor = MaterialTheme.colorScheme.background
            val isLightStatusBars = viewerIndex == null && albumVisuals.topBarContainer.luminance() > 0.5f
            val isLightNavigationBars = viewerIndex == null && backgroundColor.luminance() > 0.5f
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (context as? Activity)?.window ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = isLightStatusBars
                    controller.isAppearanceLightNavigationBars = isLightNavigationBars
                }
            }

            fun updateViewerIndex(newIndex: Int?) {
                viewerIndex = newIndex
                if (newIndex != null) {
                    when {
                        viewerUsesPlaylist -> {
                            savedPlaylistIndex = newIndex
                            saveInt(SlideshowPlaylistStore.KEY_LAST_INDEX, newIndex)
                        }
                        viewerIsBrowsing -> {
                            savedBrowseIndex = newIndex
                            val uri = displayedPhotoUris.getOrNull(newIndex)?.toString()
                            prefs.edit {
                                putInt(ViewerPositionStore.KEY_BROWSE_INDEX, newIndex)
                                if (uri != null) putString(ViewerPositionStore.KEY_BROWSE_URI, uri)
                            }
                        }
                        else -> {
                            savedLastIndex = newIndex
                            saveInt(ViewerPositionStore.KEY_PLAY_INDEX, newIndex)
                        }
                    }
                }
            }

            /** 進入播放狀態，並重新計算定時停止。 */
            fun runSlideshow() {
                isSlideshowRunning = true
                showViewerOverlay = true
                slideshowStartedAt = SystemClock.elapsedRealtime()
                autoStopReason = null
                SlideshowAutoStop.clearTimerStopped(prefs)
            }

            /** 開始輪播：播放清單有設定條件時播放清單，否則從相簿畫面上次位置接續。 */
            fun startSlideshow() {
                if (playlistConfig.isActive) {
                    val list = playlistUris ?: return
                    if (list.isEmpty()) {
                        Toast.makeText(context, R.string.playlist_empty_toast, Toast.LENGTH_LONG).show()
                        return
                    }
                    viewerUsesPlaylist = true
                    viewerIsBrowsing = false
                    val resumeIdx = prefs.getInt(SlideshowPlaylistStore.KEY_LAST_INDEX, 0)
                        .coerceIn(0, list.lastIndex)
                    updateViewerIndex(resumeIdx)
                } else {
                    if (displayedPhotoUris.isEmpty()) return
                    viewerUsesPlaylist = false
                    viewerIsBrowsing = false
                    updateViewerIndex(savedLastIndex.coerceIn(0, displayedPhotoUris.lastIndex))
                }
                recentShuffleIndices.clear()
                runSlideshow()
            }

            /** 從相簿畫面指定的照片開始輪播（長按縮圖），記為播放位置。 */
            fun startSlideshowFrom(index: Int) {
                if (index !in displayedPhotoUris.indices) return
                viewerUsesPlaylist = false
                viewerIsBrowsing = false
                updateViewerIndex(index)
                recentShuffleIndices.clear()
                runSlideshow()
            }

            // 上次播放到的照片在相簿畫面中的位置；沒有播放記錄或該照片不在目前相簿畫面時為 null
            val playPositionGridIndex = remember(
                playlistConfig, playlistUris, savedPlaylistIndex, savedLastIndex, displayedPhotoUris
            ) {
                ViewerPositionStore.resolvePlayPositionInAlbum(
                    albumUris = displayedPhotoUris.map { it.toString() },
                    playlistUris = if (playlistConfig.isActive) playlistUris.orEmpty().map { it.toString() } else null,
                    playlistIndex = savedPlaylistIndex,
                    playIndex = savedLastIndex
                )
            }

            // 重開 App 時捲回上次瀏覽的照片（設定開關，預設關閉）；只在第一次載入到照片時執行一次
            var browseRestoreDone by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(displayedPhotoUris.isNotEmpty()) {
                if (browseRestoreDone || displayedPhotoUris.isEmpty()) return@LaunchedEffect
                browseRestoreDone = true
                if (!restoreBrowseEnabled) return@LaunchedEffect
                val target = ViewerPositionStore.resolveBrowseRestoreIndex(
                    uris = displayedPhotoUris.map { it.toString() },
                    savedUri = prefs.getString(ViewerPositionStore.KEY_BROWSE_URI, null),
                    savedIndex = savedBrowseIndex
                ) ?: return@LaunchedEffect
                pendingGridScroll = GridScrollTarget(albumGrid.scrollIndexForPhoto(target, gridColumns), 0)
            }


            @SuppressLint("SourceLockedOrientationActivity")
            DisposableEffect(viewerIndex, keepScreenOn, autoStopReason) {
                val activity = context as? Activity
                val window = activity?.window
                if (viewerIndex != null) {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    if (keepScreenOn && autoStopReason == null) {
                        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                } else {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }


            val battery = rememberBatteryStatus()
            val isDeviceCharging = battery.isCharging
            var wasCharging by remember { mutableStateOf(isDeviceCharging) }
            LaunchedEffect(isDeviceCharging, autoStartOnCharge, photoUris.size) {
                if (autoStartOnCharge && isDeviceCharging && !wasCharging && viewerIndex == null && photoUris.isNotEmpty()) {
                    startSlideshow()
                } else if (autoStartOnCharge && isDeviceCharging && !wasCharging && autoStopReason == AutoStopReason.LOW_BATTERY) {
                    // 因為沒電而停在照片畫面，插上電就接著播
                    runSlideshow()
                }
                wasCharging = isDeviceCharging
            }

            LaunchedEffect(viewerIndex == null) {
                if (viewerIndex == null) {
                    slideshowStartedAt = null
                    autoStopReason = null
                }
            }
            SlideshowAutoStopEffect(
                startedAt = slideshowStartedAt,
                timerMinutes = stopTimerMinutes,
                stopOnLowBattery = stopOnLowBattery,
                battery = battery,
                onStop = { reason ->
                    // 離開檢視的同一刻也可能觸發，沒有在輪播就不處理
                    if (slideshowStartedAt != null && viewerIndex != null) {
                        slideshowStartedAt = null
                        isSlideshowRunning = false
                        wasRunningBeforeZoom = false
                        autoStopReason = reason
                        showViewerOverlay = true
                        if (reason == AutoStopReason.TIMER) SlideshowAutoStop.markTimerStopped(prefs)
                    }
                }
            )

            LaunchedEffect(isSlideshowRunning, viewerIndex, slideshowSeconds, viewerPhotoUris.size, isNightSleepActive, slideshowShuffle) {
                if (isSlideshowRunning && !isNightSleepActive && viewerIndex != null && viewerPhotoUris.isNotEmpty()) {
                    delay(slideshowSeconds.seconds)
                    val cur = (viewerIndex ?: 0).coerceIn(0, viewerPhotoUris.lastIndex)
                    val maxRecent = (viewerPhotoUris.size / 2).coerceAtMost(10)
                    if (slideshowShuffle) {
                        recentShuffleIndices.addLast(cur)
                        while (recentShuffleIndices.size > maxRecent) recentShuffleIndices.removeFirst()
                    }
                    val nextIdx = pickNextSlideshowIndex(
                        currentIndex = cur,
                        totalCount = viewerPhotoUris.size,
                        order = if (slideshowShuffle) SlideshowOrder.SHUFFLE else SlideshowOrder.SEQUENTIAL,
                        recentIndices = recentShuffleIndices
                    )
                    updateViewerIndex(nextIdx)
                }
            }

            val permissions = remember {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )

                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES
                    )

                    else -> arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    )
                }
            }

            var hasPermission by remember {
                mutableStateOf(
                    permissions.any {
                        ContextCompat.checkSelfPermission(
                            context,
                            it
                        ) == PackageManager.PERMISSION_GRANTED
                    }
                )
            }

            fun refreshMediaLibrary(syncSystemMediaStore: Boolean = false) {
                if (!hasPermission) return
                coroutineScope.launch {
                    val currentHidden = hiddenFolders
                    val currentSelected = selectedFolders
                    val snapshot = withContext(Dispatchers.IO) {
                        scanDirectMediaSnapshot(sortNewestFirst, currentSelected, currentHidden)
                    }
                    val msDirectCounts = withContext(Dispatchers.IO) {
                        MediaRepository.loadImageFolderDirectCounts(context)
                    }
                    val msFolders = expandAncestorPaths(msDirectCounts.keys.filter { it.isNotBlank() })

                    val allFolders = expandAncestorPaths(snapshot.folders + msFolders)
                    if (allFolders != allDetectedFolders) {
                        allDetectedFolders = allFolders
                    }

                    val visibleFolders = allFolders.filterNot { isPathHidden(it, currentHidden) }
                    if (visibleFolders != folderList) {
                        folderList = visibleFolders
                    }

                    val mergedDirectCounts = when {
                        snapshot.directFolderCounts.values.sum() >= msDirectCounts.values.sum() &&
                            snapshot.directFolderCounts.isNotEmpty() -> snapshot.directFolderCounts
                        msDirectCounts.isNotEmpty() -> msDirectCounts
                        else -> snapshot.directFolderCounts
                    }
                    val nextAllCounts = aggregateFolderPhotoCounts(mergedDirectCounts, emptySet())
                    if (nextAllCounts != allFolderPhotoCounts) {
                        allFolderPhotoCounts = nextAllCounts
                    }
                    val nextVisibleCounts = aggregateFolderPhotoCounts(mergedDirectCounts, currentHidden)
                    if (nextVisibleCounts != visibleFolderPhotoCounts) {
                        visibleFolderPhotoCounts = nextVisibleCounts
                    }
                    val nextTotalVisible = calculateTotalVisiblePhotoCount(mergedDirectCounts, currentHidden)
                    if (nextTotalVisible != totalVisiblePhotoCount) {
                        totalVisiblePhotoCount = nextTotalVisible
                    }

                    val prunedSelected = normalizeSelectedFolders(currentSelected.filter { it in visibleFolders })
                    val effectiveSelected = if (prunedSelected != currentSelected) {
                        saveSelectedFolders(prunedSelected)
                        prunedSelected
                    } else {
                        currentSelected
                    }

                    val directUris = if (effectiveSelected != currentSelected) {
                        withContext(Dispatchers.IO) {
                            scanDirectMediaSnapshot(sortNewestFirst, effectiveSelected, currentHidden).uris
                        }
                    } else {
                        snapshot.uris
                    }

                    val mediaStoreUris = withContext(Dispatchers.IO) {
                        MediaRepository.loadDeviceImages(
                            context = context,
                            newestFirst = sortNewestFirst,
                            selectedFolders = effectiveSelected,
                            hiddenFolders = currentHidden
                        )
                    }

                    val finalUris = when {
                        directUris.size >= mediaStoreUris.size && directUris.isNotEmpty() -> directUris
                        mediaStoreUris.isNotEmpty() -> mediaStoreUris
                        else -> directUris
                    }

                    if (finalUris != photoUris) {
                        // 時間和照片清單同時換上，分組標題才不會先閃一下「日期不明」
                        val sortDates = withContext(Dispatchers.IO) { MediaRepository.loadSortDates(context, finalUris) }
                        photoSortDates = sortDates
                        photoUris = finalUris
                    }

                    if (savedLastIndex >= finalUris.size) {
                        savedLastIndex = 0
                        saveInt(ViewerPositionStore.KEY_PLAY_INDEX, 0)
                    }
                    if (savedBrowseIndex >= finalUris.size) {
                        savedBrowseIndex = 0
                        saveInt(ViewerPositionStore.KEY_BROWSE_INDEX, 0)
                    }
                    val currentIdx = viewerIndex
                    if (currentIdx != null && !viewerUsesPlaylist) {
                        if (finalUris.isEmpty()) {
                            isSlideshowRunning = false
                            viewerIndex = null
                        } else if (currentIdx >= finalUris.size) {
                            updateViewerIndex(finalUris.lastIndex)
                        }
                    }

                    if (syncSystemMediaStore && snapshot.filePaths.isNotEmpty()) {
                        MediaScannerConnection.scanFile(
                            context,
                            snapshot.filePaths.toTypedArray(),
                            null,
                            null
                        )
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                hasPermission = result.values.any { it }
                if (hasPermission) {
                    refreshMediaLibrary(syncSystemMediaStore = true)
                }
            }

            LaunchedEffect(hasPermission, sortNewestFirst, selectedFolders, hiddenFolders) {
                if (hasPermission) {
                    refreshMediaLibrary(syncSystemMediaStore = true)
                } else {
                    permissionLauncher.launch(permissions)
                }
            }

            // 播放清單內容隨設定、相簿內容與最愛變動重新計算（背景執行緒）
            LaunchedEffect(hasPermission, playlistConfig, displayedPhotoUris, favoriteUris, hiddenFolders, sortNewestFirst) {
                val config = playlistConfig
                if (!config.isActive) {
                    playlistUris = displayedPhotoUris
                    return@LaunchedEffect
                }
                if (!hasPermission) {
                    playlistUris = emptyList()
                    return@LaunchedEffect
                }
                val albumSnapshot = displayedPhotoUris
                val favoritesSnapshot = favoriteUris
                val hiddenSnapshot = hiddenFolders
                val sortSnapshot = sortNewestFirst
                playlistUris = withContext(Dispatchers.IO) {
                    buildSlideshowPlaylist(
                        context = context,
                        config = config,
                        albumUris = albumSnapshot,
                        favoriteUris = favoritesSnapshot,
                        hiddenFolders = hiddenSnapshot,
                        sortNewestFirst = sortSnapshot
                    )
                }
            }

            // 播放清單在輪播中縮減（例如取消最愛）時，修正目前索引或結束輪播
            LaunchedEffect(viewerUsesPlaylist, viewerPhotoUris.size) {
                val idx = viewerIndex ?: return@LaunchedEffect
                if (!viewerUsesPlaylist || playlistUris == null) return@LaunchedEffect
                if (viewerPhotoUris.isEmpty()) {
                    isSlideshowRunning = false
                    viewerUsesPlaylist = false
                    viewerIndex = null
                } else if (idx > viewerPhotoUris.lastIndex) {
                    updateViewerIndex(viewerPhotoUris.lastIndex)
                }
            }

            DisposableEffect(hasPermission, sortNewestFirst, selectedFolders, lifecycleOwner) {
                val mainHandler = Handler(Looper.getMainLooper())
                val fastRefreshRunnable = Runnable {
                    refreshMediaLibrary(syncSystemMediaStore = true)
                }
                val midRefreshRunnable = Runnable {
                    refreshMediaLibrary(syncSystemMediaStore = true)
                }
                val settleRefreshRunnable = Runnable {
                    refreshMediaLibrary(syncSystemMediaStore = false)
                }

                fun scheduleInstantRefresh() {
                    mainHandler.removeCallbacks(fastRefreshRunnable)
                    mainHandler.removeCallbacks(midRefreshRunnable)
                    mainHandler.removeCallbacks(settleRefreshRunnable)
                    mainHandler.postDelayed(fastRefreshRunnable, 80L)
                    mainHandler.postDelayed(midRefreshRunnable, 600L)
                    mainHandler.postDelayed(settleRefreshRunnable, 1800L)
                }

                val watchMask = FileObserver.CLOSE_WRITE or
                        FileObserver.MOVED_TO or
                        FileObserver.MOVED_FROM or
                        FileObserver.DELETE or
                        FileObserver.CREATE

                val legacyObservers = mutableListOf<FileObserver>()
                var multiDirObserver: FileObserver? = null

                if (hasPermission) {
                    val watchDirs = collectAllWatchableDirs()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (watchDirs.isNotEmpty()) {
                            multiDirObserver = object : FileObserver(watchDirs, watchMask) {
                                override fun onEvent(event: Int, path: String?) {
                                    if (path != null && !path.startsWith(".")) {
                                        scheduleInstantRefresh()
                                    }
                                }
                            }.apply { startWatching() }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        watchDirs.forEach { dir ->
                            val observer = object : FileObserver(dir.absolutePath, watchMask) {
                                override fun onEvent(event: Int, path: String?) {
                                    if (path != null && !path.startsWith(".")) {
                                        scheduleInstantRefresh()
                                    }
                                }
                            }
                            observer.startWatching()
                            legacyObservers.add(observer)
                        }
                    }
                }

                val contentObserver = object : ContentObserver(mainHandler) {
                    override fun onChange(selfChange: Boolean) {
                        scheduleInstantRefresh()
                    }
                }
                val lifecycleObserver = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        refreshMediaLibrary(syncSystemMediaStore = true)
                    }
                }

                if (hasPermission) {
                    context.contentResolver.registerContentObserver(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        true,
                        contentObserver
                    )
                }
                lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

                onDispose {
                    mainHandler.removeCallbacks(fastRefreshRunnable)
                    mainHandler.removeCallbacks(midRefreshRunnable)
                    mainHandler.removeCallbacks(settleRefreshRunnable)
                    multiDirObserver?.stopWatching()
                    legacyObservers.forEach { it.stopWatching() }
                    context.contentResolver.unregisterContentObserver(contentObserver)
                    lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                }
            }

            BackHandler(enabled = viewerIndex != null) {
                isSlideshowRunning = false
                viewerUsesPlaylist = false
                viewerIndex = null
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(albumVisuals.screenGradientTop, albumVisuals.screenGradientBottom)
                        )
                    )
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        TopAppBar(
                            windowInsets = WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            ),
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = albumVisuals.topBarContainer,
                                titleContentColor = albumVisuals.topBarContent,
                                actionIconContentColor = albumVisuals.topBarContent
                            ),
                            title = {
                                val titlePrefix = when (selectedFolders.size) {
                                    0 -> stringResource(R.string.all_photos)
                                    1 -> selectedFolders.first().substringAfterLast("/")
                                    else -> stringResource(R.string.selected_folders_title_format, selectedFolders.size)
                                }
                                Text(
                                    stringResource(
                                        R.string.photo_count_format,
                                        titlePrefix,
                                        photoUris.size
                                    )
                                )
                            },
                            actions = {
                                val btnIconTint = if (albumVisuals.topBarBtnStyleId == 0) {
                                    albumVisuals.topBarContent
                                } else {
                                    albumVisuals.topBarBtnAccent
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
                                    label = stringResource(
                                        if (showFavoritesOnly) R.string.tooltip_show_all else R.string.tooltip_favorites_only
                                    ),
                                    onClick = {
                                        showFavoritesOnly = !showFavoritesOnly
                                        viewerIndex = null
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (showFavoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = stringResource(R.string.cd_favorites_filter),
                                        tint = if (showFavoritesOnly) Color(0xFFFF5A79) else btnIconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (displayedPhotoUris.isNotEmpty() || playlistConfig.isActive) {
                                    ThemedTopBarButton(
                                        visuals = albumVisuals,
                                        label = stringResource(R.string.cd_resume_slideshow),
                                        onClick = { startSlideshow() }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_resume_slideshow),
                                            tint = btnIconTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (playPositionGridIndex != null) {
                                    ThemedTopBarButton(
                                        visuals = albumVisuals,
                                        label = stringResource(R.string.cd_jump_to_play_position),
                                        onClick = {
                                            pendingGridScroll = GridScrollTarget(
                                                albumGrid.scrollIndexForPhoto(playPositionGridIndex, gridColumns), 0
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = stringResource(R.string.cd_jump_to_play_position),
                                            tint = btnIconTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
                                    label = stringResource(R.string.cd_refresh),
                                    onClick = {
                                        if (hasPermission) {
                                            refreshMediaLibrary(syncSystemMediaStore = true)
                                        } else {
                                            permissionLauncher.launch(permissions)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh),
                                        tint = btnIconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
                                    label = stringResource(R.string.cd_theme_store),
                                    onClick = { showThemeStore = true }
                                ) {
                                    Canvas(
                                        modifier = Modifier.size(20.dp),
                                        contentDescription = stringResource(R.string.cd_theme_store)
                                    ) {
                                        drawCircle(color = btnIconTint.copy(alpha = 0.22f), radius = size.minDimension / 2f)
                                        drawCircle(color = Color(0xFFFF8A65), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.35f, size.height * 0.36f))
                                        drawCircle(color = Color(0xFF81C784), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.65f, size.height * 0.36f))
                                        drawCircle(color = Color(0xFF64B5F6), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.35f, size.height * 0.65f))
                                        drawCircle(color = Color(0xFFFFD54F), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.65f, size.height * 0.65f))
                                    }
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
                                    label = stringResource(R.string.cd_settings),
                                    onClick = { showSettings = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = stringResource(R.string.cd_settings),
                                        tint = btnIconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    when {
                        !hasPermission -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(stringResource(R.string.permission_required_message))
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { permissionLauncher.launch(permissions) }) {
                                    Text(stringResource(R.string.grant_permission))
                                }
                            }
                        }

                        photoUris.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(stringResource(R.string.empty_folder_message))
                            }
                        }

                        else -> {
                            val animatedPinchScale by animateFloatAsState(
                                targetValue = pinchPreviewScale,
                                animationSpec = if (isPinchingGrid) {
                                    snap()
                                } else {
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                },
                                label = "GridPinchPreviewScale"
                            )
                            val safeSides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
                            val ltr = androidx.compose.ui.unit.LayoutDirection.Ltr
                            val gridContentPadding = PaddingValues(
                                start = maxOf(innerPadding.calculateLeftPadding(ltr), safeSides.calculateLeftPadding(ltr)),
                                end = maxOf(innerPadding.calculateRightPadding(ltr), safeSides.calculateRightPadding(ltr)),
                                top = innerPadding.calculateTopPadding(),
                                bottom = innerPadding.calculateBottomPadding()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .onSizeChanged { gridContainerSize = it }
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial
                                            )
                                            var zoomAccumulated = 1f
                                            var isPinching = false
                                            var hasOrigin = false
                                            try {
                                                do {
                                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                                    val pressedCount = event.changes.count { it.pressed }
                                                    if (pressedCount >= 2) {
                                                        if (!isPinching) {
                                                            isPinching = true
                                                            isPinchingGrid = true
                                                        }
                                                        val centroid = event.calculateCentroid(useCurrent = true)
                                                        if (!hasOrigin && centroid != Offset.Unspecified && gridContainerSize.width > 0 && gridContainerSize.height > 0) {
                                                            pinchTransformOrigin = TransformOrigin(
                                                                // 以手指位置為縮放中心，預覽時手指下的照片不會偏移
                                                                pivotFractionX = (centroid.x / gridContainerSize.width.toFloat()).coerceIn(0f, 1f),
                                                                pivotFractionY = (centroid.y / gridContainerSize.height.toFloat()).coerceIn(0f, 1f)
                                                            )
                                                            hasOrigin = true
                                                        }
                                                        val zoomChange = event.calculateZoom()
                                                        if (zoomChange.isFinite() && zoomChange > 0f && zoomChange != 1f) {
                                                            zoomAccumulated *= zoomChange
                                                            val step = resolvePinchGridColumnStep(zoomAccumulated)
                                                            if (step != 0) {
                                                                currentOnPinchGridStep(step, centroid)
                                                                zoomAccumulated = 1f
                                                                hasOrigin = false
                                                                pinchPreviewScale = 1f
                                                            } else {
                                                                pinchPreviewScale = computePinchPreviewScale(
                                                                    accumulatedZoom = zoomAccumulated,
                                                                    currentColumns = currentGridColumns
                                                                )
                                                            }
                                                        }
                                                        event.changes.forEach { it.consume() }
                                                    } else if (isPinching) {
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                } while (event.changes.any { it.pressed })
                                            } finally {
                                                if (isPinching) {
                                                    isPinchingGrid = false
                                                    pinchPreviewScale = 1f
                                                }
                                            }
                                        }
                                    }
                            ) {
                                LazyVerticalGrid(
                                    state = gridState,
                                    columns = GridCells.Fixed(gridColumns),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = animatedPinchScale
                                            scaleY = animatedPinchScale
                                            transformOrigin = pinchTransformOrigin
                                        }
                                ) {
                                    fun photoItems(photos: IntRange) = items(
                                        count = photos.last - photos.first + 1,
                                        key = { displayedPhotoUris[photos.first + it].toString() },
                                        contentType = { "photo" }
                                    ) { offset ->
                                        val index = photos.first + offset
                                        AsyncImage(
                                            model = displayedPhotoUris[index],
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .animateItem()
                                                .aspectRatio(1f)
                                                .combinedClickable(
                                                    onClick = {
                                                        isSlideshowRunning = false
                                                        viewerUsesPlaylist = false
                                                        viewerIsBrowsing = true
                                                        updateViewerIndex(index)
                                                        showViewerOverlay = true
                                                    },
                                                    onLongClick = {
                                                        gridHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                        startSlideshowFrom(index)
                                                    },
                                                    onLongClickLabel = stringResource(R.string.cd_play_from_here)
                                                )
                                        )
                                    }

                                    if (albumGrid.sections.isEmpty()) {
                                        photoItems(displayedPhotoUris.indices)
                                    }
                                    albumGrid.sections.forEachIndexed { i, section ->
                                        item(
                                            key = section.key,
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "month"
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.CenterStart,
                                                modifier = Modifier
                                                    .animateItem()
                                                    .height(monthHeaderHeight)
                                                    .padding(horizontal = 12.dp)
                                            ) {
                                                Text(
                                                    text = section.label ?: stringResource(R.string.month_unknown),
                                                    style = monthHeaderStyle,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    modifier = Modifier.semantics { heading() }
                                                )
                                            }
                                        }
                                        photoItems(albumGrid.photosIn(i))
                                    }
                                }

                                GridFastScroller(
                                    gridState = gridState,
                                    columns = gridColumns,
                                    hidden = isPinchingGrid,
                                    sections = albumGrid.sections,
                                    headerPx = monthHeaderPx,
                                    labelAt = { index ->
                                        photoMonthFormatter.format(
                                            displayedPhotoUris.getOrNull(index)?.let { photoSortDates[it.toString()] }
                                        )
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(end = gridContentPadding.calculateRightPadding(ltr))
                                )

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isPinchingGrid || showGridColumnsBadge,
                                    enter = androidx.compose.animation.fadeIn(),
                                    exit = androidx.compose.animation.fadeOut(),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = innerPadding.calculateTopPadding() + 16.dp)
                                ) {
                                    Surface(
                                        color = albumVisuals.overlayBadgeBg,
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                                        tonalElevation = 4.dp
                                    ) {
                                        Text(
                                            text = stringResource(R.string.columns_format, gridColumns),
                                            color = albumVisuals.overlayBadgeText,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showSettings) {
                    // 設定分兩層：先列出 6 個類別，點進類別才顯示該類的詳細設定
                    var settingsCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
                    val settingsScroll = remember(settingsCategory) { ScrollState(0) }
                    SettingsBottomSheet(
                        onDismissRequest = { showSettings = false }
                    ) {
                        // 在類別內按返回鍵先回到類別列表，而不是直接關閉設定
                        BackHandler(enabled = settingsCategory != null) { settingsCategory = null }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(settingsScroll)
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (settingsCategory == null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_title),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = stringResource(R.string.auto_saved),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                SettingsCategory.entries.forEach { category ->
                                    SettingsCategoryRow(
                                        title = stringResource(category.titleRes),
                                        summary = stringResource(category.summaryRes),
                                        onClick = { settingsCategory = category }
                                    )
                                }
                            } else {
                                SettingsCategoryTopBar(
                                    title = stringResource(settingsCategory!!.titleRes),
                                    onBack = { settingsCategory = null }
                                )
                            }

                            if (settingsCategory == SettingsCategory.SOURCE) {
                                // 區塊 1：資料夾來源
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_folder_source),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    HierarchicalFolderSelector(
                                        visibleFolders = folderList,
                                        selectedFolders = selectedFolders,
                                        folderPhotoCounts = visibleFolderPhotoCounts,
                                        totalVisiblePhotoCount = totalVisiblePhotoCount,
                                        onSelectAll = {
                                            saveSelectedFolders(emptySet())
                                            resetSavedPositions()
                                        },
                                        onToggleFolder = { chosen ->
                                            saveSelectedFolders(toggleFolderSelection(selectedFolders, chosen))
                                            resetSavedPositions()
                                        }
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = stringResource(R.string.hidden_folders_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stringResource(R.string.hidden_folders_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { showHiddenFoldersManager = !showHiddenFoldersManager },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (showHiddenFoldersManager) {
                                                    stringResource(R.string.hidden_folders_collapse_btn)
                                                } else {
                                                    stringResource(R.string.hidden_folders_manage_btn, hiddenFolders.size)
                                                }
                                            )
                                        }
                                        if (hiddenFolders.isNotEmpty()) {
                                            TextButton(
                                                onClick = {
                                                    saveHiddenFolders(emptySet())
                                                    resetSavedPositions()
                                                }
                                            ) {
                                                Text(stringResource(R.string.hidden_folders_restore_all))
                                            }
                                        }
                                    }

                                    if (showHiddenFoldersManager) {
                                        if (allDetectedFolders.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.hidden_folders_empty),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            HierarchicalHiddenFolderList(
                                                allFolders = allDetectedFolders,
                                                hiddenFolders = hiddenFolders,
                                                folderPhotoCounts = allFolderPhotoCounts,
                                                onToggleHidden = { folderPath, hide ->
                                                    val next = if (hide) hiddenFolders + folderPath else hiddenFolders - folderPath
                                                    saveHiddenFolders(next)
                                                    resetSavedPositions()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (settingsCategory == SettingsCategory.DISPLAY) {
                                // 區塊 2：版面與排序
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_grid_columns),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GRID_COLUMN_OPTIONS.forEach { count ->
                                            FilterChip(
                                                selected = gridColumns == count,
                                                onClick = {
                                                    gridColumns = count
                                                    saveInt(gridColumnsPrefKey, count)
                                                },
                                                label = {
                                                    Text(
                                                        stringResource(
                                                            R.string.columns_format,
                                                            count
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.grid_pinch_zoom_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_sort_order),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = sortNewestFirst,
                                            onClick = {
                                                sortNewestFirst = true
                                                saveBoolean("sort_newest_first", true)
                                            },
                                            label = { Text(stringResource(R.string.sort_newest_first)) }
                                        )
                                        FilterChip(
                                            selected = !sortNewestFirst,
                                            onClick = {
                                                sortNewestFirst = false
                                                saveBoolean("sort_newest_first", false)
                                            },
                                            label = { Text(stringResource(R.string.sort_oldest_first)) }
                                        )
                                    }
                                }

                                SettingsSwitchRow(
                                    title = stringResource(R.string.group_by_month_title),
                                    description = stringResource(R.string.group_by_month_desc),
                                    checked = groupByMonth,
                                    onCheckedChange = { updateGroupByMonth(it) }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.restore_browse_title),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = stringResource(R.string.restore_browse_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = restoreBrowseEnabled,
                                        onCheckedChange = {
                                            restoreBrowseEnabled = it
                                            saveBoolean(ViewerPositionStore.KEY_RESTORE_BROWSE, it)
                                        }
                                    )
                                }

                                if (photoUris.isNotEmpty() && savedBrowseIndex > 0) {
                                    OutlinedButton(
                                        onClick = {
                                            savedBrowseIndex = 0
                                            prefs.edit {
                                                putInt(ViewerPositionStore.KEY_BROWSE_INDEX, 0)
                                                remove(ViewerPositionStore.KEY_BROWSE_URI)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.reset_browse_position_format,
                                                savedBrowseIndex + 1
                                            )
                                        )
                                    }
                                }
                            }

                            if (settingsCategory == SettingsCategory.SLIDESHOW) {
                                // 區塊 3：幻燈片輪播設定
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.slideshow_shuffle_label),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Switch(
                                            checked = slideshowShuffle,
                                            onCheckedChange = { checked ->
                                                slideshowShuffle = checked
                                                recentShuffleIndices.clear()
                                                prefs.edit { putBoolean("slideshow_shuffle", checked) }
                                            }
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.section_slideshow_interval),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(3, 5, 10, 30).forEach { sec ->
                                            FilterChip(
                                                selected = slideshowSeconds == sec,
                                                onClick = {
                                                    slideshowSeconds = sec
                                                    saveInt("slideshow_seconds", sec)
                                                },
                                                label = {
                                                    Text(
                                                        stringResource(
                                                            R.string.seconds_format,
                                                            sec
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }

                                // 換場特效：類似簡報的切換動畫（預設淡入淡出，與原本相同）
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_slide_transition),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SlideTransition.entries.forEach { effect ->
                                            FilterChip(
                                                selected = slideTransition == effect,
                                                onClick = {
                                                    slideTransition = effect
                                                    saveString(SlideTransition.PREF_KEY, effect.key)
                                                },
                                                label = { Text(stringResource(effect.labelRes)) }
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.section_slide_transition_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                SlideshowPlaylistSettings(
                                    config = playlistConfig,
                                    onConfigChange = { updatePlaylistConfig(it) },
                                    folderList = folderList,
                                    folderPhotoCounts = visibleFolderPhotoCounts,
                                    totalVisiblePhotoCount = totalVisiblePhotoCount,
                                    matchingCount = playlistUris?.size
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.show_photo_info_title),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = stringResource(R.string.show_photo_info_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = showPhotoInfo,
                                        onCheckedChange = {
                                            showPhotoInfo = it
                                            saveBoolean("show_photo_info", it)
                                        }
                                    )
                                }

                                if (photoUris.isNotEmpty() && savedLastIndex > 0) {
                                    OutlinedButton(
                                        onClick = {
                                            savedLastIndex = 0
                                            saveInt(ViewerPositionStore.KEY_PLAY_INDEX, 0)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.reset_last_position_format,
                                                savedLastIndex + 1
                                            )
                                        )
                                    }
                                }
                            }

                            if (settingsCategory == SettingsCategory.FRAME) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.keep_screen_on_title),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = stringResource(R.string.keep_screen_on_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = keepScreenOn,
                                        onCheckedChange = {
                                            keepScreenOn = it
                                            saveBoolean("keep_screen_on", it)
                                        }
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_charging_slideshow),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.auto_start_on_charge_title),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = stringResource(R.string.auto_start_on_charge_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = autoStartOnCharge,
                                            onCheckedChange = {
                                                autoStartOnCharge = it
                                                saveBoolean("auto_start_on_charge", it)
                                            }
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val dreamIntent = Intent(Settings.ACTION_DREAM_SETTINGS)
                                            val fallbackIntent = Intent(Settings.ACTION_DISPLAY_SETTINGS)
                                            try {
                                                context.startActivity(dreamIntent)
                                            } catch (_: Exception) {
                                                try {
                                                    context.startActivity(fallbackIntent)
                                                } catch (_: Exception) {
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.open_system_screensaver_btn))
                                    }
                                    Text(
                                        text = stringResource(R.string.system_screensaver_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                SlideshowAutoStopSettings(
                                    timerMinutes = stopTimerMinutes,
                                    onTimerMinutesChange = {
                                        stopTimerMinutes = it
                                        saveInt(SlideshowAutoStop.KEY_TIMER_MINUTES, it)
                                    },
                                    stopOnLowBattery = stopOnLowBattery,
                                    onStopOnLowBatteryChange = {
                                        stopOnLowBattery = it
                                        saveBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, it)
                                    }
                                )

                                AmbientBrightnessSetting(
                                    enabled = ambientBrightnessEnabled,
                                    onEnabledChange = {
                                        ambientBrightnessEnabled = it
                                        saveBoolean(AmbientBrightness.PREF_KEY, it)
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.night_sleep_title),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = stringResource(R.string.night_sleep_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = nightSleepEnabled,
                                        onCheckedChange = {
                                            nightSleepEnabled = it
                                            saveBoolean("night_sleep_enabled", it)
                                        }
                                    )
                                }

                                if (nightSleepEnabled) {
                                    // 從 Compose 的 Configuration 讀語系，切換語言時會即時重組
                                    val timeLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales.get(0)
                                    val startFormatted = String.format(
                                        timeLocale,
                                        "%02d:%02d",
                                        nightSleepStartHour,
                                        nightSleepStartMinute
                                    )
                                    val endFormatted = String.format(
                                        timeLocale,
                                        "%02d:%02d",
                                        nightSleepEndHour,
                                        nightSleepEndMinute
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                android.app.TimePickerDialog(
                                                    context,
                                                    { _, h, m ->
                                                        nightSleepStartHour = h
                                                        nightSleepStartMinute = m
                                                        saveInt("night_sleep_start_hour", h)
                                                        saveInt("night_sleep_start_minute", m)
                                                    },
                                                    nightSleepStartHour,
                                                    nightSleepStartMinute,
                                                    true
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(stringResource(R.string.night_sleep_start_label, startFormatted))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                android.app.TimePickerDialog(
                                                    context,
                                                    { _, h, m ->
                                                        nightSleepEndHour = h
                                                        nightSleepEndMinute = m
                                                        saveInt("night_sleep_end_hour", h)
                                                        saveInt("night_sleep_end_minute", m)
                                                    },
                                                    nightSleepEndHour,
                                                    nightSleepEndMinute,
                                                    true
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(stringResource(R.string.night_sleep_end_label, endFormatted))
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.night_sleep_clock_title),
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = stringResource(R.string.night_sleep_clock_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = nightSleepShowClock,
                                            onCheckedChange = {
                                                nightSleepShowClock = it
                                                saveBoolean("night_sleep_show_clock", it)
                                            }
                                        )
                                    }
                                }
                            }

                            if (settingsCategory == SettingsCategory.APPEARANCE) {
                                // 區塊 4：外觀主題（LINE 風格色票預覽卡片 + 主題小舖入口）
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.section_theme),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                showSettings = false
                                                showThemeStore = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.theme_store_title) + " ›",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ALL_ALBUM_THEMES.forEach { spec ->
                                            val isSelected = themeMode == spec.id
                                            Surface(
                                                onClick = {
                                                    themeMode = spec.id
                                                    saveInt("theme_mode", spec.id)
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier
                                                    .width(92.dp)
                                                    .border(
                                                        width = if (isSelected) 2.5.dp else 1.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(44.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(spec.previewBg)
                                                            .border(1.dp, Color.Gray.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(13.dp)
                                                                .background(spec.previewHeader)
                                                        )
                                                        Row(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomCenter)
                                                                .padding(bottom = 5.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(15.dp)
                                                                    .clip(RoundedCornerShape(3.dp))
                                                                    .background(spec.previewAccent.copy(alpha = 0.8f))
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(15.dp)
                                                                    .clip(RoundedCornerShape(3.dp))
                                                                    .background(spec.previewAccent.copy(alpha = 0.45f))
                                                            )
                                                        }
                                                        if (isSelected) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .padding(3.dp)
                                                                    .size(16.dp)
                                                                    .clip(CircleShape)
                                                                    .background(MaterialTheme.colorScheme.primary),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                                    modifier = Modifier.size(11.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = stringResource(spec.nameRes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 區塊 4-2：應用程式語言（即時無閃爍切換）
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_language),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val langOptions = listOf(
                                            "system" to stringResource(R.string.lang_system),
                                            "zh-TW" to stringResource(R.string.lang_zh_tw),
                                            "en" to stringResource(R.string.lang_en)
                                        )
                                        langOptions.forEach { (tag, label) ->
                                            FilterChip(
                                                selected = selectedLangTag == tag,
                                                onClick = {
                                                    if (selectedLangTag != tag) {
                                                        applyAppLanguage(context, tag)
                                                        selectedLangTag = tag
                                                        saveString("app_language", tag)
                                                        val localeList = if (tag == "system") {
                                                            LocaleListCompat.getEmptyLocaleList()
                                                        } else {
                                                            LocaleListCompat.forLanguageTags(tag)
                                                        }
                                                        AppCompatDelegate.setApplicationLocales(localeList)
                                                    }
                                                },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (settingsCategory == SettingsCategory.OTHER) {
                                SettingsBackupSection(backupController)

                                // 區塊 5：權限與重置管理
                                OutlinedButton(
                                    onClick = {
                                        showSettings = false
                                        showWelcomeGuide = true
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.view_welcome_guide_btn))
                                }

                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.manage_permissions_system))
                                }

                                TextButton(
                                    onClick = {
                                        prefs.edit { clear() }
                                        gridColumns = defaultColsForOrientation
                                        sortNewestFirst = true
                                        selectedFolders = emptySet()
                                        slideshowSeconds = 5
                                        slideshowShuffle = false
                                        recentShuffleIndices.clear()
                                        favoriteUris = emptySet()
                                        showFavoritesOnly = false
                                        playlistConfig = SlideshowPlaylistConfig()
                                        keepScreenOn = true
                                        showPhotoInfo = true
                                        slideTransition = SlideTransition.FADE
                                        autoStartOnCharge = false
                                        stopTimerMinutes = 0
                                        stopOnLowBattery = false
                                        groupByMonth = false
                                        ambientBrightnessEnabled = false
                                        nightSleepEnabled = false
                                        nightSleepStartHour = 23
                                        nightSleepStartMinute = 0
                                        nightSleepEndHour = 7
                                        nightSleepEndMinute = 0
                                        nightSleepShowClock = true
                                        themeMode = 0
                                        festivalAutoEnabled = false
                                        festivalEffectEnabled = false
                                        seasonEffectEnabled = false
                                        effectIntensity = EffectIntensity.MEDIUM
                                        savedLastIndex = 0
                                        savedBrowseIndex = 0
                                        restoreBrowseEnabled = false
                                        applyAppLanguage(context, "system")
                                        selectedLangTag = "system"
                                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.reset_all_settings),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                // 區塊 6：APP 資訊
                                val versionName = BuildConfig.VERSION_NAME
                                val buildNumber = BuildConfig.BUILD_NUMBER.toLong()

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.about_app_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.app_name),
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Text(
                                                    text = if (buildNumber >= 2L) {
                                                        "v$versionName (Build $buildNumber)"
                                                    } else {
                                                        "v$versionName"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.version_name_format, versionName),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (buildNumber >= 2L) {
                                                    Text(
                                                        text = stringResource(R.string.build_number_format, buildNumber),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = stringResource(R.string.developer_info),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { PrivacyPolicy.open(context) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.privacy_policy))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }

                // LINE 風格主題小舖全螢幕頁面
                if (showThemeStore) {
                    ThemeStoreScreen(
                        currentThemeMode = themeMode,
                        onApplyTheme = { newMode ->
                            themeMode = newMode
                            saveInt("theme_mode", newMode)
                        },
                        festivalAutoEnabled = festivalAutoEnabled,
                        activeFestivalThemeId = remember(today) { FestivalCalendar.festivalOn(today)?.themeId },
                        onFestivalAutoChange = { enabled ->
                            festivalAutoEnabled = enabled
                            saveBoolean("festival_auto_theme", enabled)
                        },
                        festivalEffectEnabled = festivalEffectEnabled,
                        onFestivalEffectChange = { enabled ->
                            festivalEffectEnabled = enabled
                            saveBoolean(FestivalEffect.PREF_KEY, enabled)
                        },
                        season = season,
                        seasonEffectEnabled = seasonEffectEnabled,
                        onSeasonEffectChange = { enabled ->
                            seasonEffectEnabled = enabled
                            saveBoolean(Season.PREF_KEY, enabled)
                        },
                        effectIntensity = effectIntensity,
                        onEffectIntensityChange = { intensity ->
                            effectIntensity = intensity
                            saveString(EffectIntensity.PREF_KEY, intensity.key)
                        },
                        onDismiss = { showThemeStore = false }
                    )
                }

                SettingsBackupDialogs(backupController)

                // 更新後第一次開啟：顯示這一版的更新內容。輪播或檢視照片時先不顯示，回到相簿才出現
                if (showWhatsNew && !showWelcomeGuide && viewerIndex == null && externalImageUri == null) {
                    WhatsNewDialog(
                        onDismiss = {
                            showWhatsNew = false
                            WhatsNew.markSeen(prefs)
                        }
                    )
                }

                // 首次開啟使用說明導覽對話框
                if (showWelcomeGuide) {
                    AlertDialog(
                        onDismissRequest = {
                            showWelcomeGuide = false
                            saveBoolean("has_seen_welcome_guide", true)
                        },
                        title = {
                            Text(
                                text = stringResource(R.string.welcome_guide_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.welcome_guide_body),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showWelcomeGuide = false
                                    saveBoolean("has_seen_welcome_guide", true)
                                }
                            ) {
                                Text(stringResource(R.string.welcome_guide_confirm))
                            }
                        }
                    )
                }

                // 全螢幕無縫大圖與輪播檢視層
                externalImageUri?.let { extUri ->
                    SlideshowViewer(
                        photoUris = listOf(extUri),
                        currentIndex = 0,
                        isSlideshowRunning = false,
                        showOverlay = showViewerOverlay,
                        onToggleOverlay = { showViewerOverlay = !showViewerOverlay },
                        onChangeIndex = {},
                        onExitViewer = onConsumeExternalImageUri,
                        showPhotoInfo = showPhotoInfo
                    )
                }

                viewerIndex?.let { currentIndex ->
                    if (viewerPhotoUris.isNotEmpty() && currentIndex in viewerPhotoUris.indices) {
                        val currentUriStr = viewerPhotoUris[currentIndex].toString()
                        SlideshowViewer(
                            photoUris = viewerPhotoUris,
                            isFavorite = currentUriStr in favoriteUris,
                            onToggleFavorite = {
                                favoriteUris = FavoritesStore.toggle(prefs, currentUriStr)
                            },
                            currentIndex = currentIndex,
                            isSlideshowRunning = isSlideshowRunning,
                            showOverlay = showViewerOverlay,
                            onToggleOverlay = { showViewerOverlay = !showViewerOverlay },
                            onChangeIndex = { nextIdx -> updateViewerIndex(nextIdx) },
                            onExitViewer = {
                                wasRunningBeforeZoom = false
                                isSlideshowRunning = false
                                viewerUsesPlaylist = false
                                viewerIndex = null
                            },
                            isNightSleepActive = isNightSleepActive,
                            showNightSleepClock = nightSleepShowClock,
                            showPhotoInfo = showPhotoInfo,
                            transition = slideTransition,
                            festivalEffect = FestivalEffect.resolve(
                                festivalEnabled = festivalEffectEnabled,
                                seasonEnabled = seasonEffectEnabled,
                                effectiveThemeMode = effectiveThemeMode,
                                season = season
                            ),
                            effectIntensity = effectIntensity,
                            ambientBrightnessEnabled = ambientBrightnessEnabled,
                            onShare = { uri ->
                                // 分享選單正在蓋上來時畫面仍收得到點擊，已經不在最前面就不再開
                                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    PhotoShare.share(context, uri)
                                }
                            },
                            autoStopReason = autoStopReason,
                            onResumeSlideshow = { runSlideshow() },
                            onZoomStateChanged = { zoomed ->
                                if (zoomed) {
                                    if (isSlideshowRunning) {
                                        wasRunningBeforeZoom = true
                                        isSlideshowRunning = false
                                    }
                                } else if (wasRunningBeforeZoom) {
                                    wasRunningBeforeZoom = false
                                    isSlideshowRunning = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
