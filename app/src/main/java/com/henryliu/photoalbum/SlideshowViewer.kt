package com.henryliu.photoalbum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import android.service.dreams.DreamService
import android.view.Window
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import coil.compose.AsyncImage
import com.henryliu.photoalbum.ui.theme.LocalAlbumVisuals
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/**
 * @param isCharging 正在充電或已充飽
 * @param isPlugged 有接電源；充電太慢或系統限制充電上限時，可能有插電但沒有在充電
 */
data class BatteryStatus(val level: Int = 100, val isCharging: Boolean = false, val isPlugged: Boolean = false) {

    /** 依系統的電量廣播更新；廣播裡沒有電量時沿用原本的值。 */
    fun updatedBy(intent: Intent): BatteryStatus {
        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return BatteryStatus(
            level = if (rawLevel >= 0 && scale > 0) (rawLevel * 100) / scale else level,
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL,
            isPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        )
    }
}

@Composable
fun rememberBatteryStatus(): BatteryStatus {
    val context = LocalContext.current
    var battery by remember { mutableStateOf(BatteryStatus()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                intent ?: return
                battery = battery.updatedBy(intent)
            }
        }
        val stickyIntent = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (stickyIntent != null) battery = battery.updatedBy(stickyIntent)
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }
    return battery
}

@Composable
fun rememberCurrentDateTimeString(): String {
    val formatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()) }
    var dateTimeText by remember { mutableStateOf(formatter.format(Date())) }

    LaunchedEffect(Unit) {
        while (true) {
            dateTimeText = formatter.format(Date())
            delay(1.seconds)
        }
    }
    return dateTimeText
}

fun isWithinNightSleepWindow(
    enabled: Boolean,
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
    calendar: java.util.Calendar = java.util.Calendar.getInstance()
): Boolean {
    if (!enabled) return false
    val nowMinutes = calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
        calendar.get(java.util.Calendar.MINUTE)
    val startMinutes = startHour * 60 + startMinute
    val endMinutes = endHour * 60 + endMinute
    if (startMinutes == endMinutes) return false
    return if (startMinutes < endMinutes) {
        nowMinutes in startMinutes until endMinutes
    } else {
        nowMinutes >= startMinutes || nowMinutes < endMinutes
    }
}

@Composable
fun rememberIsNightSleepActive(
    enabled: Boolean,
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int
): Boolean {
    var isSleeping by remember(enabled, startHour, startMinute, endHour, endMinute) {
        mutableStateOf(
            isWithinNightSleepWindow(enabled, startHour, startMinute, endHour, endMinute)
        )
    }
    LaunchedEffect(enabled, startHour, startMinute, endHour, endMinute) {
        if (!enabled) {
            isSleeping = false
            return@LaunchedEffect
        }
        while (true) {
            isSleeping = isWithinNightSleepWindow(enabled, startHour, startMinute, endHour, endMinute)
            delay(5.seconds)
        }
    }
    return isSleeping
}

private fun Window.setScreenBrightness(value: Float) {
    val lp = attributes
    if (lp.screenBrightness == value) return
    lp.screenBrightness = value
    attributes = lp
}

@Composable
fun SlideshowViewer(
    photoUris: List<Uri>,
    currentIndex: Int,
    isSlideshowRunning: Boolean,
    showOverlay: Boolean,
    onToggleOverlay: () -> Unit,
    onChangeIndex: (Int) -> Unit,
    onExitViewer: () -> Unit,
    isNightSleepActive: Boolean = false,
    showNightSleepClock: Boolean = true,
    showPhotoInfo: Boolean = true,
    onZoomStateChanged: (Boolean) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    transition: SlideTransition = SlideTransition.FADE,
    festivalEffect: FestivalEffect? = null,
    effectIntensity: EffectIntensity = EffectIntensity.MEDIUM,
    ambientBrightnessEnabled: Boolean = false,
    onShare: ((Uri) -> Unit)? = null,
    autoStopReason: AutoStopReason? = null,
    onResumeSlideshow: () -> Unit = {}
) {
    val context = LocalContext.current
    val albumVisuals = LocalAlbumVisuals.current
    val currentUri = photoUris.getOrNull(currentIndex) ?: return

    var tempWakeUntilMillis by remember { mutableLongStateOf(0L) }
    var isTempAwake by remember { mutableStateOf(false) }

    LaunchedEffect(tempWakeUntilMillis, isNightSleepActive) {
        if (!isNightSleepActive) {
            isTempAwake = false
            tempWakeUntilMillis = 0L
            return@LaunchedEffect
        }
        val remaining = tempWakeUntilMillis - System.currentTimeMillis()
        if (remaining > 0L) {
            isTempAwake = true
            delay(remaining)
        }
        isTempAwake = false
    }

    val effectiveNightSleep = isNightSleepActive && !isTempAwake

    val view = LocalView.current
    val ambientLevel = rememberAmbientLevel(ambientBrightnessEnabled)
    // 螢幕保護程式的視窗只在開啟「依環境光調整亮度」時才控制，關閉時維持原本行為
    val brightnessWindow = remember(view, ambientBrightnessEnabled) {
        (view.context as? Activity)?.window
            ?: (view.context as? DreamService)?.window?.takeIf { ambientBrightnessEnabled }
    }
    val windowBrightness = AmbientBrightness.resolveWindowBrightness(
        isNightSleeping = effectiveNightSleep,
        ambientBrightness = ambientLevel.windowBrightness
    )
    LaunchedEffect(brightnessWindow, windowBrightness) {
        brightnessWindow?.setScreenBrightness(windowBrightness)
    }
    DisposableEffect(brightnessWindow) {
        onDispose { brightnessWindow?.setScreenBrightness(AmbientBrightness.FOLLOW_SYSTEM) }
    }

    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(currentIndex, photoUris.size) {
        if (photoUris.size > 1) {
            val nextUri = photoUris[(currentIndex + 1) % photoUris.size]
            val preloadRequest = ImageRequest.Builder(context)
                .data(nextUri)
                .size(1920, 1920)
                .scale(Scale.FIT)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build()
            context.imageLoader.enqueue(preloadRequest)
        }
    }

    val battery = rememberBatteryStatus()
    val (batteryLevel, isCharging) = battery
    val currentDateTime = rememberCurrentDateTimeString()
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var userScale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var userOffset by remember(currentIndex) { mutableStateOf(Offset.Zero) }
    val isZoomed = userScale > 1.01f

    val latestOnZoomStateChanged by rememberUpdatedState(onZoomStateChanged)
    LaunchedEffect(isZoomed) {
        latestOnZoomStateChanged(isZoomed)
    }

    fun clampZoomOffset(raw: Offset, scale: Float): Offset {
        if (scale <= 1.01f || containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
        val maxX = (containerSize.width * (scale - 1f)) / 2f
        val maxY = (containerSize.height * (scale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    val shouldShowPhotoDetails = showPhotoInfo && !isSlideshowRunning && !isZoomed
    val photoMetadata by produceState<PhotoMetadata?>(
        initialValue = null,
        key1 = currentUri,
        key2 = shouldShowPhotoDetails
    ) {
        value = if (shouldShowPhotoDetails) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                MediaRepository.loadPhotoMetadata(context, currentUri)
            }
        } else {
            null
        }
    }

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    // OLED 螢幕防烙印保護：每 45 秒微幅移動靜態資訊列與外框 (±6dp)，並在閒置 3 分鐘後自動降低資訊列亮度
    var burnInStep by remember { mutableIntStateOf(0) }
    var idleTickCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isSlideshowRunning, showOverlay) {
        while (true) {
            delay(45.seconds)
            burnInStep = (burnInStep + 1) % 8
            if (isSlideshowRunning && showOverlay) {
                idleTickCount += 1
            } else {
                idleTickCount = 0
            }
        }
    }

    val shiftOffsets = remember {
        listOf(
            0f to 0f,
            4f to 3f,
            6f to 0f,
            4f to -4f,
            0f to -6f,
            -4f to -3f,
            -6f to 0f,
            -4f to 4f
        )
    }
    val (targetShiftX, targetShiftY) = shiftOffsets[burnInStep]
    val pixelShiftX by animateFloatAsState(
        targetValue = targetShiftX,
        animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        label = "OledPixelShiftX"
    )
    val pixelShiftY by animateFloatAsState(
        targetValue = targetShiftY,
        animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        label = "OledPixelShiftY"
    )
    val overlayDimAlpha by animateFloatAsState(
        targetValue = if (isSlideshowRunning && idleTickCount >= 4) AmbientBrightness.idleOverlayAlpha(ambientLevel.ratio) else 1.0f,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "OledOverlayDimAlpha"
    )

    val frameBorderModifier = if (albumVisuals.slideshowFrameBorderWidth > 0.dp) {
        Modifier.border(albumVisuals.slideshowFrameBorderWidth, albumVisuals.slideshowFrameBorderColor)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(frameBorderModifier)
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(currentIndex, photoUris.size) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        idleTickCount = 0
                        if (userScale > 1.01f) {
                            userScale = 1f
                            userOffset = Offset.Zero
                        } else {
                            val targetScale = 2.5f
                            val centerX = containerSize.width / 2f
                            val centerY = containerSize.height / 2f
                            val rawOffset = Offset(
                                x = (centerX - tapOffset.x) * (targetScale - 1f),
                                y = (centerY - tapOffset.y) * (targetScale - 1f)
                            )
                            userScale = targetScale
                            userOffset = clampZoomOffset(rawOffset, targetScale)
                        }
                    },
                    onTap = {
                        idleTickCount = 0
                        onToggleOverlay()
                    },
                    onLongPress = {
                        onExitViewer()
                    }
                )
            }
            .pointerInput(currentIndex, photoUris.size) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    idleTickCount = 0
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    var didPinch = false
                    // 手指點按時難免微微移動；超過系統的滑動門檻才算拖曳，否則點擊與長按會被當成滑動而沒反應
                    var totalPan = Offset.Zero
                    var isDragging = false

                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || zoomChange != 1f) {
                            didPinch = true
                            val newScale = (userScale * zoomChange).coerceIn(1f, 5f)
                            val newOffset = if (newScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                clampZoomOffset(userOffset + panChange, newScale)
                            }
                            userScale = newScale
                            userOffset = newOffset
                            event.changes.forEach { it.consume() }
                        } else if (pressedCount == 1 && panChange != Offset.Zero) {
                            totalPan += panChange
                            if (!isDragging && totalPan.getDistance() > viewConfiguration.touchSlop) isDragging = true
                            if (!isDragging) {
                                // 還在點按範圍內，留給點擊與長按判斷
                            } else if (userScale > 1.01f) {
                                userOffset = clampZoomOffset(userOffset + panChange, userScale)
                                event.changes.forEach { it.consume() }
                            } else if (!didPinch) {
                                dragOffsetX = totalPan.x
                                dragOffsetY = totalPan.y
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (!didPinch && userScale <= 1.01f) {
                        val threshold = 80f
                        val total = photoUris.size
                        if (total > 1) {
                            when {
                                dragOffsetX < -threshold || dragOffsetY < -threshold -> {
                                    onChangeIndex((currentIndex + 1) % total)
                                }
                                dragOffsetX > threshold || dragOffsetY > threshold -> {
                                    onChangeIndex((currentIndex - 1 + total) % total)
                                }
                            }
                        }
                    }
                    if (userScale <= 1.01f) {
                        userScale = 1f
                        userOffset = Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // 換照片的轉場特效（預設淡入淡出，可在設定的「幻燈片輪播」選擇推入、覆蓋、縮放等）
        AnimatedContent(
            targetState = SlideFrame(currentUri, currentIndex),
            transitionSpec = { slideTransform(transition, photoUris.size) },
            contentKey = { it.uri },
            modifier = Modifier.fillMaxSize(),
            label = "PhotoTransition"
        ) { frame ->
            val targetUri = frame.uri
            var startKenBurns by remember(targetUri) { mutableStateOf(false) }

            LaunchedEffect(targetUri, isSlideshowRunning) {
                startKenBurns = isSlideshowRunning
            }

            val scale by animateFloatAsState(
                targetValue = if (startKenBurns && isSlideshowRunning) 1.08f else 1.0f,
                animationSpec = tween(durationMillis = 6000, easing = FastOutSlowInEasing),
                label = "KenBurnsScale"
            )

            val panDirection = remember(targetUri) {
                if (targetUri.hashCode() % 2 == 0) 1f else -1f
            }
            val translationX by animateFloatAsState(
                targetValue = if (startKenBurns && isSlideshowRunning) 18f * panDirection else 0f,
                animationSpec = tween(durationMillis = 6000, easing = FastOutSlowInEasing),
                label = "KenBurnsPanX"
            )

            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(targetUri)
                    .size(1920, 1920)
                    .scale(Scale.FIT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build(),
                contentDescription = stringResource(R.string.cd_fullscreen_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val effectiveScale = if (isZoomed) userScale else scale
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                        this.translationX = if (isZoomed) userOffset.x else translationX
                        this.translationY = if (isZoomed) userOffset.y else 0f
                    }
            )
        }

        val activeEffect = festivalEffect.takeIf { isSlideshowRunning && !effectiveNightSleep }
        // 跨年夜倒數與零點祝賀，只在煙火效果播放時計時
        val newYearMoment = if (activeEffect == FestivalEffect.FIREWORKS) rememberNewYearMoment().value else null

        // 動態效果：蓋在照片上、資訊列下；只在輪播時出現，暫停、放大檢視與夜間休眠時淡出並停止繪製
        Crossfade(
            targetState = activeEffect,
            animationSpec = tween(durationMillis = 800),
            modifier = Modifier.fillMaxSize(),
            label = "FestivalEffect"
        ) { effect ->
            if (effect != null) {
                FestivalEffectLayer(
                    effect = effect,
                    modifier = Modifier.fillMaxSize(),
                    // 零點後的慶祝時段一律放最多煙火
                    intensity = if (newYearMoment is NewYearMoment.Celebrate) EffectIntensity.HIGH else effectIntensity
                )
            }
        }

        newYearMoment?.let { moment ->
            NewYearOverlay(
                moment = moment,
                modifier = Modifier.graphicsLayer {
                    this.translationX = pixelShiftX.dp.toPx()
                    this.translationY = pixelShiftY.dp.toPx()
                }
            )
        }

        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = overlayDimAlpha
                        translationX = pixelShiftX.dp.toPx()
                        translationY = pixelShiftY.dp.toPx()
                    }
            ) {
                Surface(
                    color = albumVisuals.overlayBadgeBg,
                    border = if (albumVisuals.overlayBadgeBorder != Color.Transparent) BorderStroke(1.dp, albumVisuals.overlayBadgeBorder) else null,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(16.dp)
                ) {
                    Text(
                        text = currentDateTime,
                        color = albumVisuals.overlayBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    color = albumVisuals.overlayBadgeBg,
                    border = if (albumVisuals.overlayBadgeBorder != Color.Transparent) BorderStroke(1.dp, albumVisuals.overlayBadgeBorder) else null,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(16.dp)
                ) {
                    Text(
                        text = if (isCharging) "⚡ $batteryLevel%" else "🔋 $batteryLevel%",
                        color = if (batteryLevel <= 20 && !isCharging) {
                            Color(0xFFFF6B6B)
                        } else {
                            Color.White.copy(alpha = 0.9f)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }


                if (autoStopReason != null) {
                    AutoStopNotice(
                        reason = autoStopReason,
                        canResume = autoStopReason != AutoStopReason.LOW_BATTERY || !SlideshowAutoStop.isLowBattery(battery),
                        onResume = onResumeSlideshow,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // 底部資訊區：照片資訊在上，狀態說明與操作按鈕同一列，按鈕才不會往上疊到照片
                BoxWithConstraints(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                ) {
                    val isWide = ViewerBottomBar.isWide(maxWidth)
                    val sideMargin = if (isWide) 24.dp else 16.dp
                    val actionCount = listOfNotNull(onShare, onToggleFavorite).size
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = sideMargin, end = sideMargin, bottom = if (actionCount > 0) 20.dp else 24.dp)
                    ) {
                        if (shouldShowPhotoDetails && photoMetadata != null) {
                            val meta = photoMetadata!!
                            val specLine = listOfNotNull(meta.resolutionText, meta.fileSizeText)
                                .filter { it.isNotBlank() }
                                .joinToString("  •  ")
                            val cameraLine = listOfNotNull(meta.cameraModel, meta.exposureSummary)
                                .filter { it.isNotBlank() }
                                .joinToString("  •  ")

                            Surface(
                                color = albumVisuals.overlayBadgeBg.copy(alpha = 0.88f),
                                border = if (albumVisuals.overlayBadgeBorder != Color.Transparent) {
                                    BorderStroke(1.dp, albumVisuals.overlayBadgeBorder)
                                } else {
                                    BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .widthIn(max = 360.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    meta.fileName?.takeIf { it.isNotBlank() }?.let { name ->
                                        Text(
                                            text = "📄 $name",
                                            color = albumVisuals.overlayBadgeText,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    meta.dateTimeFull?.takeIf { it.isNotBlank() }?.let { dt ->
                                        Text(
                                            text = "🕒 $dt",
                                            color = albumVisuals.overlayBadgeText.copy(alpha = 0.9f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    if (specLine.isNotEmpty()) {
                                        Text(
                                            text = "📐 $specLine",
                                            color = albumVisuals.overlayBadgeText.copy(alpha = 0.9f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    if (cameraLine.isNotEmpty()) {
                                        Text(
                                            text = "📷 $cameraLine",
                                            color = albumVisuals.overlayBadgeText.copy(alpha = 0.9f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    meta.folderText?.takeIf { it.isNotBlank() }?.let { folder ->
                                        Text(
                                            text = "📁 $folder",
                                            color = albumVisuals.overlayBadgeText.copy(alpha = 0.78f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // 平板與橫放時左側留出和按鈕一樣的寬度，狀態說明才會在畫面正中央
                            if (isWide && actionCount > 0) {
                                Spacer(modifier = Modifier.width(ViewerBottomBar.actionsWidth(actionCount)))
                            }
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                                Surface(
                                    color = albumVisuals.overlayBadgeBg,
                                    border = if (albumVisuals.overlayBadgeBorder != Color.Transparent) BorderStroke(1.dp, albumVisuals.overlayBadgeBorder) else null,
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text(
                                        text = ViewerBottomBar.keepWordsTogether(
                                            stringResource(
                                                if (isSlideshowRunning) R.string.viewer_status_running_format else R.string.viewer_status_paused_format,
                                                currentIndex + 1,
                                                photoUris.size
                                            )
                                        ),
                                        color = albumVisuals.overlayBadgeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (actionCount > 0) {
                                Surface(
                                    color = albumVisuals.overlayBadgeBg,
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Row {
                                        if (onShare != null) {
                                            IconButton(
                                                onClick = { onShare(currentUri) },
                                                modifier = Modifier.size(ViewerBottomBar.ButtonSize)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = stringResource(R.string.cd_share_photo),
                                                    tint = albumVisuals.overlayBadgeText
                                                )
                                            }
                                        }
                                        if (onToggleFavorite != null) {
                                            IconButton(
                                                onClick = onToggleFavorite,
                                                modifier = Modifier.size(ViewerBottomBar.ButtonSize)
                                            ) {
                                                Icon(
                                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                    contentDescription = stringResource(R.string.cd_toggle_favorite),
                                                    tint = if (isFavorite) Color(0xFFFF5A79) else albumVisuals.overlayBadgeText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 夜間定時休眠純黑保護層（點擊可暫時喚醒 15 秒，長按退出全螢幕）
        AnimatedVisibility(
            visible = effectiveNightSleep,
            enter = fadeIn(animationSpec = tween(600)),
            exit = fadeOut(animationSpec = tween(400)),
            modifier = Modifier.fillMaxSize()
        ) {
            val nightClockFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
            var nightClockText by remember { mutableStateOf(nightClockFormatter.format(Date())) }
            LaunchedEffect(Unit) {
                while (true) {
                    nightClockText = nightClockFormatter.format(Date())
                    delay(5.seconds)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            tempWakeUntilMillis = System.currentTimeMillis() + 15_000L
                        },
                        onLongClick = onExitViewer
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (showNightSleepClock) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            translationX = pixelShiftX.dp.toPx()
                            translationY = pixelShiftY.dp.toPx()
                        }
                    ) {
                        Text(
                            text = nightClockText,
                            color = Color.White,
                            style = MaterialTheme.typography.displayLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.night_sleep_active_hint),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

/** 檢視照片時底部那一列的尺寸：直放手機把空間留給說明文字，平板與橫放則讓說明置中。 */
internal object ViewerBottomBar {
    val ButtonSize = 48.dp
    private val WideMinWidth = 600.dp

    fun isWide(width: Dp): Boolean = width >= WideMinWidth

    fun actionsWidth(count: Int): Dp = ButtonSize * count

    /** 大字體時說明會折成兩行；中文字之間加上不可斷行的零寬字元，只在空白處折行，不會拆開「長按返回」。 */
    fun keepWordsTogether(text: String): String =
        text.replace(Regex("(?<=\\p{IsHan})(?=\\p{IsHan})"), "\u2060")
}

/** 輪播自動停止後的說明；跟著資訊列一起，點一下畫面就會隱藏。 */
@Composable
private fun AutoStopNotice(
    reason: AutoStopReason,
    canResume: Boolean,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albumVisuals = LocalAlbumVisuals.current
    Surface(
        color = albumVisuals.overlayBadgeBg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.padding(24.dp).widthIn(max = 360.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = stringResource(reason.messageRes),
                color = albumVisuals.overlayBadgeText,
                style = MaterialTheme.typography.bodyLarge
            )
            if (canResume) {
                Button(onClick = onResume) { Text(stringResource(R.string.auto_stop_resume)) }
            }
        }
    }
}
