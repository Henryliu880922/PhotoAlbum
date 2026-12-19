package com.henryliu.photoalbum

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PhotoMetadata(
    val fileName: String? = null,
    val dateText: String? = null,
    val dateTimeFull: String? = null,
    val cameraModel: String? = null,
    val exposureSummary: String? = null,
    val resolutionText: String? = null,
    val fileSizeText: String? = null,
    val folderText: String? = null
)

object MediaRepository {

    fun getCurrentVersionName(context: Context): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    fun getAppVersionInfo(context: Context): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val versionName = packageInfo.versionName ?: "1.0.0"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            "v$versionName (Build $versionCode)"
        } catch (_: Exception) {
            "v1.0.0"
        }
    }

    @Suppress("DEPRECATION")
    fun loadImageFolderDirectCounts(context: Context): Map<String, Int> {
        val directCounts = linkedMapOf<String, Int>()
        val isAndroid10Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val columnName = if (isAndroid10Plus) {
            MediaStore.Images.Media.RELATIVE_PATH
        } else {
            MediaStore.Images.Media.DATA
        }

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(columnName),
            null,
            null,
            null
        )?.use { cursor ->
            val colIndex = cursor.getColumnIndexOrThrow(columnName)
            while (cursor.moveToNext()) {
                val rawValue = cursor.getString(colIndex) ?: continue
                val relativeFolder = if (isAndroid10Plus) {
                    rawValue.trim('/')
                } else {
                    val parentDir = File(rawValue).parent ?: continue
                    parentDir.replaceFirst(Regex("^/storage/emulated/\\d+/"), "").trim('/')
                }
                directCounts[relativeFolder] = (directCounts[relativeFolder] ?: 0) + 1
            }
        }
        return directCounts
    }

    fun loadImageFolders(context: Context): List<String> {
        return expandAncestorPaths(loadImageFolderDirectCounts(context).keys.filter { it.isNotBlank() })
    }

    @Suppress("DEPRECATION")
    fun loadDeviceImages(
        context: Context,
        newestFirst: Boolean,
        selectedFolders: Set<String>,
        hiddenFolders: Set<String> = emptySet()
    ): List<Uri> {
        val imageList = mutableListOf<Uri>()
        val isAndroid10Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val pathColumn = if (isAndroid10Plus) {
            MediaStore.Images.Media.RELATIVE_PATH
        } else {
            MediaStore.Images.Media.DATA
        }
        val normalizedSelected = normalizeSelectedFolders(selectedFolders)
        val needPathColumn = normalizedSelected.isNotEmpty() || hiddenFolders.isNotEmpty()
        val projection = if (needPathColumn) {
            arrayOf(MediaStore.Images.Media._ID, pathColumn)
        } else {
            arrayOf(MediaStore.Images.Media._ID)
        }
        val orderDirection = if (newestFirst) "DESC" else "ASC"
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} $orderDirection"

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val pathColIndex = if (needPathColumn) cursor.getColumnIndex(pathColumn) else -1
            while (cursor.moveToNext()) {
                if (pathColIndex >= 0) {
                    val rawPath = cursor.getString(pathColIndex)
                    val relativeFolder = if (rawPath != null) {
                        if (isAndroid10Plus) rawPath.trim('/')
                        else File(rawPath).parent?.replaceFirst(Regex("^/storage/emulated/\\d+/"), "")?.trim('/') ?: ""
                    } else ""
                    if (relativeFolder.isNotEmpty() && isPathHidden(relativeFolder, hiddenFolders)) continue
                    if (normalizedSelected.isNotEmpty() && !isPathSelected(relativeFolder, normalizedSelected)) continue
                }
                val id = cursor.getLong(idColumn)
                imageList.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
            }
        }
        return imageList
    }

    fun loadDeviceImages(
        context: Context,
        newestFirst: Boolean,
        folderPath: String?,
        hiddenFolders: Set<String> = emptySet()
    ): List<Uri> {
        return loadDeviceImages(
            context = context,
            newestFirst = newestFirst,
            selectedFolders = setOfNotNull(folderPath),
            hiddenFolders = hiddenFolders
        )
    }

    private fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.2f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    private fun formatExposureTime(raw: String?): String? {
        val sec = raw?.toDoubleOrNull() ?: return null
        if (sec <= 0.0) return null
        return if (sec >= 1.0) {
            if (sec % 1.0 == 0.0) "${sec.toInt()}s" else String.format(Locale.US, "%.1fs", sec)
        } else {
            val denom = Math.round(1.0 / sec)
            if (denom > 0) "1/${denom}s" else null
        }
    }

    fun loadPhotoMetadata(context: Context, uri: Uri): PhotoMetadata {
        var fileName: String? = null
        var dateText: String? = null
        var dateTimeFull: String? = null
        var cameraModel: String? = null
        var exposureSummary: String? = null
        var widthPx = 0
        var heightPx = 0
        var sizeBytes = 0L
        var folderText: String? = null

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!rawDate.isNullOrBlank()) {
                    val trimmed = rawDate.trim()
                    val datePart = trimmed.substringBefore(" ")
                    val timePart = trimmed.substringAfter(" ", "").take(5)
                    val parts = datePart.split(":")
                    if (parts.size >= 3 && parts[0] != "0000") {
                        dateText = "${parts[0]}.${parts[1]}.${parts[2]}"
                        dateTimeFull = if (timePart.isNotBlank()) "$dateText $timePart" else dateText
                    }
                }
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                if (!model.isNullOrBlank()) {
                    cameraModel = if (!make.isNullOrBlank() && !model.startsWith(make, ignoreCase = true)) {
                        "$make $model"
                    } else {
                        model
                    }
                }

                val fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.toDoubleOrNull()
                val shutter = formatExposureTime(exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME))
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?: exif.getAttribute("ISOSpeedRatings")
                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)

                val camParams = buildList {
                    if (focal > 0.0) add(String.format(Locale.US, "%.0fmm", focal))
                    if (fNumber != null && fNumber > 0.0) add(String.format(Locale.US, "f/%.1f", fNumber))
                    if (!shutter.isNullOrBlank()) add(shutter)
                    if (!iso.isNullOrBlank()) add("ISO $iso")
                }
                if (camParams.isNotEmpty()) {
                    exposureSummary = camParams.joinToString(" · ")
                }

                widthPx = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                heightPx = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            }
        } catch (_: Exception) {
        }

        if (uri.scheme == "file") {
            uri.path?.let { path ->
                val f = File(path)
                fileName = f.name
                sizeBytes = f.length()
                folderText = f.parentFile?.name
                if (dateText == null && f.lastModified() > 0L) {
                    val d = Date(f.lastModified())
                    dateText = SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(d)
                    dateTimeFull = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).format(d)
                }
            }
        } else {
            try {
                val cols = mutableListOf(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.SIZE,
                    MediaStore.Images.Media.WIDTH,
                    MediaStore.Images.Media.HEIGHT,
                    MediaStore.Images.Media.DATE_TAKEN,
                    MediaStore.Images.Media.DATE_MODIFIED
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cols.add(MediaStore.Images.Media.RELATIVE_PATH)
                }
                context.contentResolver.query(
                    uri,
                    cols.toTypedArray(),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                        val wIdx = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                        val hIdx = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                        val takenIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                        val modIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)

                        if (nameIdx >= 0) fileName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                        if (widthPx <= 0 && wIdx >= 0) widthPx = cursor.getInt(wIdx)
                        if (heightPx <= 0 && hIdx >= 0) heightPx = cursor.getInt(hIdx)

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val relIdx = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                            if (relIdx >= 0) {
                                folderText = cursor.getString(relIdx)?.trimEnd('/')
                            }
                        }

                        if (dateText == null) {
                            val takenMillis = if (takenIdx >= 0) cursor.getLong(takenIdx) else 0L
                            val modSec = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                            val finalMillis = when {
                                takenMillis > 0L -> takenMillis
                                modSec > 0L -> modSec * 1000L
                                else -> 0L
                            }
                            if (finalMillis > 0L) {
                                val d = Date(finalMillis)
                                dateText = SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(d)
                                dateTimeFull = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).format(d)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (widthPx <= 0 || heightPx <= 0) {
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeStream(input, null, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        widthPx = opts.outWidth
                        heightPx = opts.outHeight
                    }
                }
            } catch (_: Exception) {
            }
        }

        val resolutionText = if (widthPx > 0 && heightPx > 0) "${widthPx} × ${heightPx}" else null
        val fileSizeText = formatByteSize(sizeBytes).takeIf { it.isNotEmpty() }

        return PhotoMetadata(
            fileName = fileName ?: uri.lastPathSegment,
            dateText = dateText,
            dateTimeFull = dateTimeFull ?: dateText,
            cameraModel = cameraModel,
            exposureSummary = exposureSummary,
            resolutionText = resolutionText,
            fileSizeText = fileSizeText,
            folderText = folderText
        )
    }
}
