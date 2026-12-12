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
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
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
    val filePaths: List<String>
)

internal fun scanDirectMediaSnapshot(
    sortNewestFirst: Boolean,
    selectedFolder: String?,
    hiddenFolders: Set<String> = emptySet()
): DirectMediaSnapshot {
    val externalRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
    val allImageFiles = mutableListOf<File>()
    val folderSet = sortedSetOf<String>()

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
                val parentPath = file.parentFile?.absolutePath ?: ""
                val relativeFolder = if (parentPath.startsWith(externalRoot)) {
                    parentPath.removePrefix(externalRoot)
                } else {
                    file.parentFile?.name ?: ""
                }
                if (relativeFolder.isNotEmpty()) {
                    folderSet.add(relativeFolder)
                }
            }
    }

    val filteredFiles = if (selectedFolder == null) {
        if (hiddenFolders.isEmpty()) {
            allImageFiles
        } else {
            allImageFiles.filter { file ->
                val parentPath = file.parentFile?.absolutePath ?: ""
                val relativeFolder = if (parentPath.startsWith(externalRoot)) {
                    parentPath.removePrefix(externalRoot)
                } else {
                    file.parentFile?.name ?: ""
                }
                relativeFolder !in hiddenFolders
            }
        }
    } else {
        allImageFiles.filter { file ->
            val parentPath = file.parentFile?.absolutePath ?: ""
            val relativeFolder = if (parentPath.startsWith(externalRoot)) {
                parentPath.removePrefix(externalRoot)
            } else {
                file.parentFile?.name ?: ""
            }
            relativeFolder == selectedFolder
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
        filePaths = allImageFiles.map { it.absolutePath }
    )
}

@Composable
private fun ThemedTopBarButton(
    visuals: com.henryliu.photoalbum.ui.theme.AlbumThemeVisuals,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(visuals.topBarBtnCornerRadius)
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

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("KotlinConstantConditions")
@Composable
fun PhotoAlbumApp() {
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

    key(selectedLangTag) {
        // --- 讀取已儲存的設定值與上次播放位置 ---
        var gridColumns by remember { mutableIntStateOf(prefs.getInt("grid_columns", 3)) }
        var sortNewestFirst by remember { mutableStateOf(prefs.getBoolean("sort_newest_first", true)) }
        var selectedFolder by remember { mutableStateOf(prefs.getString("selected_folder", null)) }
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
        var keepScreenOn by remember { mutableStateOf(prefs.getBoolean("keep_screen_on", true)) }
        var showPhotoInfo by remember { mutableStateOf(prefs.getBoolean("show_photo_info", true)) }
        var autoStartOnCharge by remember { mutableStateOf(prefs.getBoolean("auto_start_on_charge", false)) }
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
        var showWelcomeGuide by remember {
            mutableStateOf(!prefs.getBoolean("has_seen_welcome_guide", false))
        }
        var savedLastIndex by remember { mutableIntStateOf(prefs.getInt("last_viewer_index", 0)) }

        fun saveInt(key: String, value: Int) = prefs.edit { putInt(key, value) }
        fun saveBoolean(key: String, value: Boolean) = prefs.edit { putBoolean(key, value) }
        fun saveString(key: String, value: String?) = prefs.edit { putString(key, value) }

        val useDarkTheme = when (themeMode) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }

        PhotoAlbumTheme(themeMode = themeMode, darkTheme = useDarkTheme) {
            val albumVisuals = LocalAlbumVisuals.current
            var photoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
            var folderList by remember { mutableStateOf<List<String>>(emptyList()) }
            var showSettings by remember { mutableStateOf(false) }
            var showThemeStore by remember { mutableStateOf(false) }

            var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
            var isSlideshowRunning by rememberSaveable { mutableStateOf(false) }
            var showViewerOverlay by rememberSaveable { mutableStateOf(true) }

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
                    savedLastIndex = newIndex
                    saveInt("last_viewer_index", newIndex)
                }
            }

            // GitHub 更新檢查狀態
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var updateStatusMessage by remember { mutableStateOf<String?>(null) }
            var availableRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
            var isDownloadingApk by remember { mutableStateOf(false) }
            var downloadProgress by remember { mutableIntStateOf(0) }

            @SuppressLint("SourceLockedOrientationActivity")
            DisposableEffect(viewerIndex, keepScreenOn) {
                val activity = context as? Activity
                val window = activity?.window
                if (viewerIndex != null) {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    if (keepScreenOn) {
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


            val (_, isDeviceCharging) = rememberBatteryStatus()
            var wasCharging by remember { mutableStateOf(isDeviceCharging) }
            LaunchedEffect(isDeviceCharging, autoStartOnCharge, photoUris.size) {
                if (autoStartOnCharge && isDeviceCharging && !wasCharging && viewerIndex == null && photoUris.isNotEmpty()) {
                    val resumeIdx = savedLastIndex.coerceIn(0, photoUris.lastIndex)
                    updateViewerIndex(resumeIdx)
                    isSlideshowRunning = true
                    showViewerOverlay = true
                }
                wasCharging = isDeviceCharging
            }

            LaunchedEffect(isSlideshowRunning, viewerIndex, slideshowSeconds, photoUris.size, isNightSleepActive) {
                if (isSlideshowRunning && !isNightSleepActive && viewerIndex != null && photoUris.isNotEmpty()) {
                    delay(slideshowSeconds.seconds)
                    updateViewerIndex(((viewerIndex ?: 0) + 1) % photoUris.size)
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
                    val snapshot = withContext(Dispatchers.IO) {
                        scanDirectMediaSnapshot(sortNewestFirst, selectedFolder, currentHidden)
                    }
                    val msFolders = withContext(Dispatchers.IO) {
                        MediaRepository.loadImageFolders(context)
                    }

                    val allFolders = (snapshot.folders + msFolders).distinct().sorted()
                    if (allFolders != allDetectedFolders) {
                        allDetectedFolders = allFolders
                    }

                    val visibleFolders = allFolders.filter { it !in currentHidden }
                    if (visibleFolders != folderList) {
                        folderList = visibleFolders
                    }

                    val effectiveSelected = if (selectedFolder != null && selectedFolder !in visibleFolders) {
                        selectedFolder = null
                        saveString("selected_folder", null)
                        null
                    } else {
                        selectedFolder
                    }

                    val directUris = if (effectiveSelected != selectedFolder) {
                        withContext(Dispatchers.IO) {
                            scanDirectMediaSnapshot(sortNewestFirst, effectiveSelected, currentHidden).uris
                        }
                    } else {
                        snapshot.uris
                    }

                    val mediaStoreUris = withContext(Dispatchers.IO) {
                        if (effectiveSelected != null) {
                            MediaRepository.loadDeviceImages(context, sortNewestFirst, effectiveSelected)
                        } else if (currentHidden.isEmpty()) {
                            MediaRepository.loadDeviceImages(context, sortNewestFirst, null)
                        } else {
                            visibleFolders.flatMap { folder ->
                                MediaRepository.loadDeviceImages(context, sortNewestFirst, folder)
                            }.distinct()
                        }
                    }

                    val finalUris = when {
                        directUris.size >= mediaStoreUris.size && directUris.isNotEmpty() -> directUris
                        mediaStoreUris.isNotEmpty() -> mediaStoreUris
                        else -> directUris
                    }

                    if (finalUris != photoUris) {
                        photoUris = finalUris
                    }

                    if (savedLastIndex >= finalUris.size) {
                        savedLastIndex = 0
                        saveInt("last_viewer_index", 0)
                    }
                    val currentIdx = viewerIndex
                    if (currentIdx != null) {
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

            LaunchedEffect(hasPermission, sortNewestFirst, selectedFolder, hiddenFolders) {
                if (hasPermission) {
                    refreshMediaLibrary(syncSystemMediaStore = true)
                } else {
                    permissionLauncher.launch(permissions)
                }
            }

            DisposableEffect(hasPermission, sortNewestFirst, selectedFolder, lifecycleOwner) {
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
                                val titlePrefix = selectedFolder?.substringAfterLast("/")
                                    ?: stringResource(R.string.all_photos)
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
                                if (photoUris.isNotEmpty()) {
                                    ThemedTopBarButton(
                                        visuals = albumVisuals,
                                        onClick = {
                                            val resumeIdx = savedLastIndex.coerceIn(0, photoUris.lastIndex)
                                            updateViewerIndex(resumeIdx)
                                            isSlideshowRunning = true
                                            showViewerOverlay = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_resume_slideshow),
                                            tint = btnIconTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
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
                                    onClick = { showThemeStore = true }
                                ) {
                                    Canvas(modifier = Modifier.size(20.dp)) {
                                        drawCircle(color = btnIconTint.copy(alpha = 0.22f), radius = size.minDimension / 2f)
                                        drawCircle(color = Color(0xFFFF8A65), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.35f, size.height * 0.36f))
                                        drawCircle(color = Color(0xFF81C784), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.65f, size.height * 0.36f))
                                        drawCircle(color = Color(0xFF64B5F6), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.35f, size.height * 0.65f))
                                        drawCircle(color = Color(0xFFFFD54F), radius = 2.4.dp.toPx(), center = Offset(size.width * 0.65f, size.height * 0.65f))
                                    }
                                }
                                ThemedTopBarButton(
                                    visuals = albumVisuals,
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
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                contentPadding = innerPadding,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    photoUris,
                                    key = { _, uri -> uri.toString() }) { index, uri ->
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clickable {
                                                isSlideshowRunning = false
                                                updateViewerIndex(index)
                                                showViewerOverlay = true
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showSettings) {
                    ModalBottomSheet(
                        onDismissRequest = { showSettings = false }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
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

                            // 區塊 1：資料夾來源
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.section_folder_source),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedFolder == null,
                                        onClick = {
                                            selectedFolder = null
                                    saveHiddenFolders(emptySet())
                                    showHiddenFoldersManager = false
                                            saveString("selected_folder", null)
                                            savedLastIndex = 0
                                            saveInt("last_viewer_index", 0)
                                        },
                                        label = { Text(stringResource(R.string.all_folders)) }
                                    )
                                    folderList.forEach { folderPath ->
                                        FilterChip(
                                            selected = selectedFolder == folderPath,
                                            onClick = {
                                                selectedFolder = folderPath
                                                saveString("selected_folder", folderPath)
                                                savedLastIndex = 0
                                                saveInt("last_viewer_index", 0)
                                            },
                                            label = { Text(folderPath) }
                                        )
                                    }
                                }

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
                                                savedLastIndex = 0
                                                saveInt("last_viewer_index", 0)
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
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            allDetectedFolders.forEach { folderPath ->
                                                val isHidden = folderPath in hiddenFolders
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            val next = if (isHidden) {
                                                                hiddenFolders - folderPath
                                                            } else {
                                                                hiddenFolders + folderPath
                                                            }
                                                            saveHiddenFolders(next)
                                                            savedLastIndex = 0
                                                            saveInt("last_viewer_index", 0)
                                                        }
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = folderPath,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = if (isHidden) {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Switch(
                                                        checked = isHidden,
                                                        onCheckedChange = { checked ->
                                                            val next = if (checked) {
                                                                hiddenFolders + folderPath
                                                            } else {
                                                                hiddenFolders - folderPath
                                                            }
                                                            saveHiddenFolders(next)
                                                            savedLastIndex = 0
                                                            saveInt("last_viewer_index", 0)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            // 區塊 2：版面與排序
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.section_grid_columns),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(2, 3, 4).forEach { count ->
                                        FilterChip(
                                            selected = gridColumns == count,
                                            onClick = {
                                                gridColumns = count
                                                saveInt("grid_columns", count)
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

                            HorizontalDivider()

                            // 區塊 3：幻燈片輪播設定
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                            HorizontalDivider()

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


                            HorizontalDivider()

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
                                val startFormatted = String.format(
                                    java.util.Locale.getDefault(),
                                    "%02d:%02d",
                                    nightSleepStartHour,
                                    nightSleepStartMinute
                                )
                                val endFormatted = String.format(
                                    java.util.Locale.getDefault(),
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

                            if (photoUris.isNotEmpty() && savedLastIndex > 0) {
                                OutlinedButton(
                                    onClick = {
                                        savedLastIndex = 0
                                        saveInt("last_viewer_index", 0)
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

                            HorizontalDivider()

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

                            HorizontalDivider()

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
                                    gridColumns = 3
                                    sortNewestFirst = true
                                    selectedFolder = null
                                    slideshowSeconds = 5
                                    keepScreenOn = true
                                    showPhotoInfo = true
                                    autoStartOnCharge = false
                                    nightSleepEnabled = false
                                    nightSleepStartHour = 23
                                    nightSleepStartMinute = 0
                                    nightSleepEndHour = 7
                                    nightSleepEndMinute = 0
                                    nightSleepShowClock = true
                                    themeMode = 0
                                    savedLastIndex = 0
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

                            HorizontalDivider()

                            // 區塊 6：APP 資訊與 GitHub 線上下載更新
                            val versionName = BuildConfig.VERSION_NAME
                            val buildNumber = BuildConfig.BUILD_NUMBER.toLong()
                            val formattedCurrentVersion = if (BuildConfig.ENABLE_SELF_UPDATE) {
                                AppUpdater.formatDisplayVersion(
                                    rawVersionOrTag = versionName,
                                    fallbackBuild = buildNumber
                                )
                            } else {
                                versionName
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(if (BuildConfig.ENABLE_SELF_UPDATE) R.string.section_about_app else R.string.about_app_title),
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
                                                text = stringResource(R.string.version_name_format, formattedCurrentVersion),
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
                            }

                            if (BuildConfig.ENABLE_SELF_UPDATE) {
                                val strUpdateConnecting = stringResource(R.string.update_connecting)
                                val strUpdateFetchFailed = stringResource(R.string.update_fetch_failed)
                                val strUpdateFoundFormat = stringResource(R.string.update_found_format)
                                val strUpdateUpToDateFormat =
                                    stringResource(R.string.update_up_to_date_format)
                                val strUpdateDownloadFailedFormat =
                                    stringResource(R.string.update_download_failed_format)

                                FilledTonalButton(
                                    onClick = {
                                        if (isCheckingUpdate || isDownloadingApk) return@FilledTonalButton
                                        isCheckingUpdate = true
                                        updateStatusMessage = strUpdateConnecting
                                        coroutineScope.launch {
                                            val release = AppUpdater.fetchLatestGitHubRelease()
                                            isCheckingUpdate = false
                                            if (release == null) {
                                                updateStatusMessage = strUpdateFetchFailed
                                            } else {
                                                val formattedRemoteTag = "v" + AppUpdater.formatDisplayVersion(
                                                    rawVersionOrTag = release.tagName,
                                                    fallbackBuild = 1L
                                                )
                                                if (AppUpdater.isNewerVersion(
                                                        release.tagName,
                                                        versionName,
                                                        buildNumber
                                                    )
                                                ) {
                                                    availableRelease = release
                                                    updateStatusMessage =
                                                        String.format(strUpdateFoundFormat, formattedRemoteTag)
                                                } else {
                                                    availableRelease = null
                                                    updateStatusMessage = String.format(
                                                        strUpdateUpToDateFormat,
                                                        formattedRemoteTag
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isCheckingUpdate && !isDownloadingApk,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (isCheckingUpdate) {
                                            stringResource(R.string.checking_update)
                                        } else {
                                            stringResource(R.string.check_github_update)
                                        }
                                    )
                                }

                                updateStatusMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                availableRelease?.let { release ->
                                    val formattedRemoteTag = "v" + AppUpdater.formatDisplayVersion(
                                        rawVersionOrTag = release.tagName,
                                        fallbackBuild = 1L
                                    )
                                    Button(
                                        onClick = {
                                            if (isDownloadingApk) return@Button
                                            isDownloadingApk = true
                                            downloadProgress = 0
                                            coroutineScope.launch {
                                                AppUpdater.downloadAndInstallApk(
                                                    context = context,
                                                    apkUrl = release.apkDownloadUrl,
                                                    fileName = release.apkFileName,
                                                    onProgress = { pct -> downloadProgress = pct },
                                                    onError = { err ->
                                                        isDownloadingApk = false
                                                        updateStatusMessage = String.format(
                                                            strUpdateDownloadFailedFormat,
                                                            err
                                                        )
                                                    }
                                                )
                                                isDownloadingApk = false
                                            }
                                        },
                                        enabled = !isDownloadingApk,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (isDownloadingApk) {
                                                stringResource(
                                                    R.string.downloading_update_format,
                                                    downloadProgress
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.download_and_install_format,
                                                    formattedRemoteTag
                                                )
                                            }
                                        )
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
                        onDismiss = { showThemeStore = false }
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
                var wasRunningBeforeZoom by remember { mutableStateOf(false) }
                viewerIndex?.let { currentIndex ->
                    if (photoUris.isNotEmpty() && currentIndex in photoUris.indices) {
                        SlideshowViewer(
                            photoUris = photoUris,
                            currentIndex = currentIndex,
                            isSlideshowRunning = isSlideshowRunning,
                            showOverlay = showViewerOverlay,
                            onToggleOverlay = { showViewerOverlay = !showViewerOverlay },
                            onChangeIndex = { nextIdx -> updateViewerIndex(nextIdx) },
                            onExitViewer = {
                                wasRunningBeforeZoom = false
                                isSlideshowRunning = false
                                viewerIndex = null
                            },
                            isNightSleepActive = isNightSleepActive,
                            showNightSleepClock = nightSleepShowClock,
                            showPhotoInfo = showPhotoInfo,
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
