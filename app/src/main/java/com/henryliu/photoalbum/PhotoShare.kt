package com.henryliu.photoalbum

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/** 用系統的分享選單把一張照片傳給其他 App；電子相簿本身不連網，也不需要額外權限。 */
object PhotoShare {
    private const val FALLBACK_TYPE = "image/*"

    /**
     * 組出分享用的 Intent；照片已不存在或不在可分享的資料夾時回傳 null。
     * 直接掃描到的 file:// 照片不能直接交給其他 App，要換成只授權這一張的 content:// 位址。
     */
    fun createSendIntent(context: Context, uri: Uri): Intent? {
        val shareUri: Uri
        val type: String?
        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)?.takeIf { it.isFile } ?: return null
            shareUri = try {
                FileProvider.getUriForFile(context, "${context.packageName}.share", file)
            } catch (_: IllegalArgumentException) {
                return null
            }
            type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
        } else {
            shareUri = uri
            type = context.contentResolver.getType(uri)
        }
        return Intent(Intent.ACTION_SEND).apply {
            this.type = type ?: FALLBACK_TYPE
            putExtra(Intent.EXTRA_STREAM, shareUri)
            // 讀取授權是跟著 clipData 走的，接收的 App 才讀得到
            clipData = ClipData.newRawUri(null, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private const val REOPEN_GUARD_MS = 1_000L
    internal var lastOpenedAt: Long? = null

    /** 分享選單要半秒以上才會出現，這段時間再按一次不能又開一層，否則要關好幾次才回得來。 */
    internal fun canOpen(lastOpenedAt: Long?, now: Long): Boolean =
        lastOpenedAt == null || now - lastOpenedAt >= REOPEN_GUARD_MS

    fun share(context: Context, uri: Uri) {
        val now = SystemClock.elapsedRealtime()
        if (!canOpen(lastOpenedAt, now)) return
        lastOpenedAt = now
        try {
            val intent = createSendIntent(context, uri)
            if (intent != null) {
                context.startActivity(Intent.createChooser(intent, null))
                return
            }
        } catch (_: Exception) {
            // 沒有可用的分享選單，或系統拒絕授權這張照片：下面統一提示
        }
        Toast.makeText(context, R.string.share_photo_failed, Toast.LENGTH_LONG).show()
    }
}
