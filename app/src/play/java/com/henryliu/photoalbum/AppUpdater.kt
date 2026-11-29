package com.henryliu.photoalbum

import android.content.Context

data class GitHubReleaseInfo(
    val tagName: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

object AppUpdater {
    fun formatDisplayVersion(rawVersionOrTag: String, fallbackBuild: Long = 1L): String {
        val cleaned = rawVersionOrTag.removePrefix("v").removePrefix("V").trim()
        return if (cleaned.contains("-b")) cleaned else "$cleaned-b$fallbackBuild"
    }

    fun isNewerVersion(
        remoteTag: String,
        currentVersionName: String,
        currentBuildNumber: Long
    ): Boolean = false

    suspend fun fetchLatestGitHubRelease(): GitHubReleaseInfo? = null

    suspend fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        fileName: String,
        onProgress: ((Int) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {}
}
