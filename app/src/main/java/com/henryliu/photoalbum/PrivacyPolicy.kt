package com.henryliu.photoalbum

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri

/** 隱私權政策網頁：交給系統的瀏覽器開啟，電子相簿本身不連網，也不需要網路權限。 */
object PrivacyPolicy {
    /** GitHub Pages 的路徑會區分大小寫，「App-policies」的 A 必須大寫，否則會是 404。 */
    const val URL = "https://henryliu880922.github.io/App-policies/photoalbum/"

    fun open(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, URL.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // 手機沒有瀏覽器，或瀏覽器被停用：下面提示
        } catch (_: SecurityException) {
            // 受管理的裝置可能不允許開啟瀏覽器：下面提示
        }
        Toast.makeText(context, R.string.privacy_policy_open_failed, Toast.LENGTH_LONG).show()
    }
}
