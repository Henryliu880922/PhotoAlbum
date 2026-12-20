package com.henryliu.photoalbum

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

/** 人臉偵測方式。 */
enum class FaceDetectMode(val key: String) {
    /** 標準：手機內建偵測，省電、不佔空間，主要偵測正臉 */
    STANDARD("standard"),

    /** 加強：Google Play 服務的 ML Kit，側臉也抓得到 */
    ENHANCED("enhanced");

    companion object {
        fun fromKey(key: String?): FaceDetectMode = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/** 人臉置中的設定值（存在 photo_album_prefs）。 */
object FaceFocusSettings {
    const val KEY_ENABLED = "face_focus_enabled"
    const val KEY_MODE = "face_focus_mode"
}

/**
 * 偵測照片中的人臉位置並快取結果，每張照片每種偵測方式只偵測一次。
 * 全程在本機進行，不會上傳任何照片。
 */
object FaceFocusRepository {
    private const val CACHE_PREFS = "face_focus_cache"
    private const val DETECT_MAX_SIDE = 640
    private const val MAX_FACES = 8

    private val memory = ConcurrentHashMap<String, CachedFocus>()
    private val detectPermits = Semaphore(2) // 同時最多偵測 2 張，避免捲動時拖慢手機

    private val mlKitDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.08f)
                .build()
        )
    }

    private fun cacheKey(uri: Uri, mode: FaceDetectMode) = "${mode.key}|$uri"

    private fun cachePrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)

    /** 只查快取，不偵測（讓畫面一開始就能用已知結果，避免跳動）。 */
    fun peek(uri: Uri, mode: FaceDetectMode): CachedFocus? = memory[cacheKey(uri, mode)]

    suspend fun get(context: Context, uri: Uri, mode: FaceDetectMode): FaceFocus? {
        val key = cacheKey(uri, mode)
        memory[key]?.let { return it.focus }
        val prefs = cachePrefs(context)
        FaceFocusMath.decode(prefs.getString(key, null))?.let {
            memory[key] = it
            return it.focus
        }
        return detectPermits.withPermit {
            memory[key]?.let { return@withPermit it.focus }
            val outcome = withContext(Dispatchers.Default) { detect(context, uri, mode) }
                ?: return@withPermit null // 讀取失敗：不快取，下次再試
            memory[key] = CachedFocus(outcome.focus)
            if (outcome.persist) queueWrite(prefs, key, FaceFocusMath.encode(outcome.focus))
            outcome.focus
        }
    }

    /**
     * 批次寫入快取：SharedPreferences 每次寫入都會重寫整個檔案，
     * 相簿照片很多時逐張寫入會拖慢捲動，因此累積 3 秒再一次寫入。
     */
    private val pendingWrites = ConcurrentHashMap<String, String>()
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flushScheduled = AtomicBoolean(false)

    private fun queueWrite(prefs: SharedPreferences, key: String, value: String) {
        pendingWrites[key] = value
        if (flushScheduled.compareAndSet(false, true)) {
            writeScope.launch {
                delay(3_000)
                flushScheduled.set(false)
                val batch = HashMap(pendingWrites)
                batch.keys.forEach { pendingWrites.remove(it) }
                if (batch.isNotEmpty()) {
                    prefs.edit { batch.forEach { (k, v) -> putString(k, v) } }
                }
            }
        }
    }

    private class DetectOutcome(val focus: FaceFocus?, val persist: Boolean)

    private suspend fun detect(context: Context, uri: Uri, mode: FaceDetectMode): DetectOutcome? {
        val bitmap = loadBitmap(context, uri) ?: return null
        val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        return try {
            when (mode) {
                FaceDetectMode.STANDARD -> DetectOutcome(toFocus(detectStandard(bitmap), aspect), persist = true)
                FaceDetectMode.ENHANCED -> {
                    val faces = detectEnhanced(bitmap)
                    if (faces != null) {
                        DetectOutcome(toFocus(faces, aspect), persist = true)
                    } else {
                        // ML Kit 模型尚未下載完成或無法使用：暫時改用標準偵測，不寫入快取，之後再試加強模式
                        DetectOutcome(toFocus(detectStandard(bitmap), aspect), persist = false)
                    }
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun toFocus(faces: List<NormalizedFaceBox>, aspect: Float): FaceFocus? =
        FaceFocusMath.focusCenter(faces)?.let { (x, y) -> FaceFocus(x, y, aspect) }

    /** 以縮小的尺寸解碼（ImageDecoder 會自動套用 EXIF 旋轉方向）。 */
    private suspend fun loadBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = min(1f, DETECT_MAX_SIDE.toFloat() / max(w, h).toFloat())
                decoder.setTargetSize(max(2, (w * scale).toInt()), max(2, (h * scale).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }

    /** 系統內建 android.media.FaceDetector：需要 RGB_565 格式且寬度為偶數。 */
    private fun detectStandard(source: Bitmap): List<NormalizedFaceBox> {
        val width = source.width and 1.inv()
        val height = source.height
        if (width < 2 || height < 2) return emptyList()
        val rgb565 = createBitmap(width, height, Bitmap.Config.RGB_565)
        return try {
            Canvas(rgb565).drawBitmap(source, 0f, 0f, null)
            val found = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
            val count = FaceDetector(width, height, MAX_FACES).findFaces(rgb565, found)
            val mid = PointF()
            (0 until count).mapNotNull { i ->
                val face = found[i] ?: return@mapNotNull null
                if (face.confidence() < 0.3f) return@mapNotNull null
                face.getMidPoint(mid)
                FaceFocusMath.faceBoxFromEyes(mid.x, mid.y, face.eyesDistance(), width, height)
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            rgb565.recycle()
        }
    }

    /** ML Kit 偵測；模型無法使用時回傳 null。 */
    private suspend fun detectEnhanced(bitmap: Bitmap): List<NormalizedFaceBox>? {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        return suspendCancellableCoroutine { cont ->
            try {
                mlKitDetector.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { faces ->
                        if (cont.isActive) {
                            cont.resume(faces.map { face ->
                                val box = face.boundingBox
                                NormalizedFaceBox(
                                    left = (box.left / w).coerceIn(0f, 1f),
                                    top = (box.top / h).coerceIn(0f, 1f),
                                    right = (box.right / w).coerceIn(0f, 1f),
                                    bottom = (box.bottom / h).coerceIn(0f, 1f)
                                )
                            })
                        }
                    }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }
}

/**
 * 取得照片的人臉焦點；功能關閉或沒有人臉時回傳 null。
 * 第一次需要偵測，之後直接用快取。
 */
@Composable
fun rememberFaceFocus(uri: Uri, enabled: Boolean, mode: FaceDetectMode): FaceFocus? {
    val context = LocalContext.current.applicationContext
    val initial = if (enabled) FaceFocusRepository.peek(uri, mode)?.focus else null
    val state = produceState(initialValue = initial, uri, enabled, mode) {
        value = if (enabled) FaceFocusRepository.get(context, uri, mode) else null
    }
    return state.value
}
