package com.henryliu.photoalbum

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.service.dreams.DreamService
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.henryliu.photoalbum.ui.theme.PhotoAlbumTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

class PhotoDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    private var skipPlayback = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true

        val prefs = getSharedPreferences("photo_album_prefs", MODE_PRIVATE)
        skipPlayback = SlideshowAutoStop.shouldSkipDream(
            prefs, SlideshowAutoStop.screenTimeoutMs(this), System.currentTimeMillis()
        )
        // 剛剛才定時停止：不再播放，onDreamingStarted 會立刻結束，讓螢幕關掉
        if (skipPlayback) {
            isScreenBright = false
            setContentView(View(this).apply { setBackgroundColor(android.graphics.Color.BLACK) })
            return
        }
        isScreenBright = true

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@PhotoDreamService)
            setViewTreeSavedStateRegistryOwner(this@PhotoDreamService)
            setContent {
                DreamSlideshowContent(onExitDream = { finish() }, onAutoStop = { finishAndSleep() })
            }
        }
        setContentView(composeView)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        if (skipPlayback) finishAndSleep()
    }

    /** 自動停止：先放掉螢幕恆亮再結束，系統沒有其他理由保持亮著時就會關閉螢幕。 */
    private fun finishAndSleep() {
        isScreenBright = false
        finish()
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }
}

@Composable
internal fun DreamSlideshowContent(onExitDream: () -> Unit, onAutoStop: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("photo_album_prefs", Context.MODE_PRIVATE) }

    val sortNewestFirst = remember { prefs.getBoolean("sort_newest_first", true) }
    val selectedFolders = remember {
        resolveSavedSelectedFolders(
            hasSavedSetKey = prefs.contains("selected_folders"),
            savedSet = prefs.getStringSet("selected_folders", emptySet()),
            legacySingle = prefs.getString("selected_folder", null)
        )
    }
    val hiddenFolders = remember {
        prefs.getStringSet("hidden_folders", emptySet())?.toSet() ?: emptySet()
    }
    val slideshowSeconds = remember { prefs.getInt("slideshow_seconds", 5) }
    val slideshowShuffle = remember { prefs.getBoolean("slideshow_shuffle", false) }
    val showPhotoInfo = remember { prefs.getBoolean("show_photo_info", true) }
    val slideTransition = remember { SlideTransition.fromKey(prefs.getString(SlideTransition.PREF_KEY, null)) }
    val nightSleepEnabled = remember { prefs.getBoolean("night_sleep_enabled", false) }
    val nightSleepStartHour = remember { prefs.getInt("night_sleep_start_hour", 23) }
    val nightSleepStartMinute = remember { prefs.getInt("night_sleep_start_minute", 0) }
    val nightSleepEndHour = remember { prefs.getInt("night_sleep_end_hour", 7) }
    val nightSleepEndMinute = remember { prefs.getInt("night_sleep_end_minute", 0) }
    val nightSleepShowClock = remember { prefs.getBoolean("night_sleep_show_clock", true) }
    val selectedThemeMode = remember { prefs.getInt("theme_mode", 0) }
    val festivalAutoEnabled = remember { prefs.getBoolean("festival_auto_theme", false) }
    val today by rememberToday()
    // 螢幕保護程式可能整晚開著，過午夜時依日期重新判斷節慶主題
    val themeMode = remember(today) {
        FestivalCalendar.resolveThemeMode(selectedThemeMode, festivalAutoEnabled, today)
    }

    val festivalEffectEnabled = remember { prefs.getBoolean(FestivalEffect.PREF_KEY, false) }
    val seasonEffectEnabled = remember { prefs.getBoolean(Season.PREF_KEY, false) }
    val effectIntensity = remember { EffectIntensity.fromKey(prefs.getString(EffectIntensity.PREF_KEY, null)) }
    val season = remember(today) { Season.on(today) }

    val ambientBrightnessEnabled = remember { prefs.getBoolean(AmbientBrightness.PREF_KEY, false) }

    val startedAt = remember { SystemClock.elapsedRealtime() }
    SlideshowAutoStopEffect(
        startedAt = startedAt,
        timerMinutes = remember { prefs.getInt(SlideshowAutoStop.KEY_TIMER_MINUTES, 0) },
        stopOnLowBattery = remember { prefs.getBoolean(SlideshowAutoStop.KEY_LOW_BATTERY, false) },
        battery = rememberBatteryStatus(),
        onStop = { reason ->
            if (reason == AutoStopReason.TIMER) SlideshowAutoStop.markTimerStopped(prefs)
            onAutoStop()
        }
    )

    val isNightSleepActive = rememberIsNightSleepActive(
        enabled = nightSleepEnabled,
        startHour = nightSleepStartHour,
        startMinute = nightSleepStartMinute,
        endHour = nightSleepEndHour,
        endMinute = nightSleepEndMinute
    )

    val useDarkTheme = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }

    var photoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var showOverlay by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val direct = scanDirectMediaSnapshot(sortNewestFirst, selectedFolders, hiddenFolders).uris
            if (direct.isNotEmpty()) {
                direct
            } else {
                MediaRepository.loadDeviceImages(context, sortNewestFirst, selectedFolders, hiddenFolders)
            }
        }
        val playlistConfig = SlideshowPlaylistStore.load(prefs)
        val playlist = if (playlistConfig.isActive) {
            withContext(Dispatchers.IO) {
                buildSlideshowPlaylist(
                    context = context,
                    config = playlistConfig,
                    albumUris = loaded,
                    favoriteUris = FavoritesStore.load(prefs),
                    hiddenFolders = hiddenFolders,
                    sortNewestFirst = sortNewestFirst
                )
            }
        } else {
            loaded
        }
        photoUris = playlist
        val savedIdx = if (playlistConfig.isActive) {
            prefs.getInt(SlideshowPlaylistStore.KEY_LAST_INDEX, 0)
        } else {
            prefs.getInt(ViewerPositionStore.KEY_PLAY_INDEX, 0)
        }
        if (playlist.isNotEmpty()) {
            currentIndex = savedIdx.coerceIn(0, playlist.lastIndex)
        }
    }

    LaunchedEffect(photoUris.size, slideshowSeconds, isNightSleepActive, slideshowShuffle) {
        if (!isNightSleepActive && photoUris.size > 1) {
            val recentIndices = ArrayDeque<Int>()
            val maxRecent = (photoUris.size / 2).coerceAtMost(10)
            while (true) {
                delay(slideshowSeconds.seconds)
                if (slideshowShuffle) {
                    recentIndices.addLast(currentIndex)
                    while (recentIndices.size > maxRecent) recentIndices.removeFirst()
                }
                currentIndex = pickNextSlideshowIndex(
                    currentIndex = currentIndex,
                    totalCount = photoUris.size,
                    order = if (slideshowShuffle) SlideshowOrder.SHUFFLE else SlideshowOrder.SEQUENTIAL,
                    recentIndices = recentIndices
                )
            }
        }
    }

    PhotoAlbumTheme(themeMode = themeMode, darkTheme = useDarkTheme) {
        if (photoUris.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.empty_folder_message),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            SlideshowViewer(
                photoUris = photoUris,
                currentIndex = currentIndex,
                isSlideshowRunning = true,
                showOverlay = showOverlay,
                onToggleOverlay = { showOverlay = !showOverlay },
                onChangeIndex = { nextIdx -> currentIndex = nextIdx },
                onExitViewer = onExitDream,
                isNightSleepActive = isNightSleepActive,
                showNightSleepClock = nightSleepShowClock,
                showPhotoInfo = showPhotoInfo,
                transition = slideTransition,
                festivalEffect = FestivalEffect.resolve(
                    festivalEnabled = festivalEffectEnabled,
                    seasonEnabled = seasonEffectEnabled,
                    effectiveThemeMode = themeMode,
                    season = season
                ),
                effectIntensity = effectIntensity,
                ambientBrightnessEnabled = ambientBrightnessEnabled
            )
        }
    }
}
