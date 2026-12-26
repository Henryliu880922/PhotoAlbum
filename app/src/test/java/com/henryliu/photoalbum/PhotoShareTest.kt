package com.henryliu.photoalbum

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoShareTest {

    private val app = RuntimeEnvironment.getApplication()
    // Robolectric 的 getExternalStoragePublicDirectory 不在儲存空間根目錄下，和實機不同，所以自己組路徑
    @Suppress("DEPRECATION")
    private val pictures = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_PICTURES)
    private val photo = File(pictures, "Share/照片 1.JPG")

    /** FileProvider 會記住第一次用到的資料夾位置，但 Robolectric 每項測試的儲存空間位置都不同。 */
    @Before
    fun clearFileProviderCache() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
        PhotoShare.lastOpenedAt = null
    }

    @After
    fun tearDown() {
        photo.parentFile?.deleteRecursively()
    }

    private fun createPhoto() = photo.apply {
        parentFile?.mkdirs()
        writeText("photo-bytes")
    }

    @Test
    fun scannedFileIsSharedAsReadableContentUri() {
        val intent = PhotoShare.createSendIntent(app, Uri.fromFile(createPhoto()))!!
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("content", shared.scheme)
        assertEquals("${app.packageName}.share", shared.authority)
        assertEquals(shared, intent.clipData?.getItemAt(0)?.uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("photo-bytes", app.contentResolver.openInputStream(shared)!!.reader().use { it.readText() })
    }

    @Test
    fun missingOrOutsideFilesAreNotShared() {
        assertNull(PhotoShare.createSendIntent(app, Uri.fromFile(File(pictures, "gone.jpg"))))
        val private = File(app.filesDir, "private.jpg").apply { writeText("x") }
        assertNull(PhotoShare.createSendIntent(app, Uri.fromFile(private)))
    }

    @Test
    fun shareOpensTheSystemChooser() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        PhotoShare.share(activity, Uri.fromFile(createPhoto()))
        val chooser = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
    }

    @Test
    fun repeatedTapsOpenOnlyOneChooser() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val uri = Uri.fromFile(createPhoto())
        repeat(3) { PhotoShare.share(activity, uri) }
        assertNotNull(shadowOf(activity).nextStartedActivity)
        assertNull(shadowOf(activity).nextStartedActivity)

        // 關掉選單後可以再分享一次
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        PhotoShare.share(activity, uri)
        assertNotNull(shadowOf(activity).nextStartedActivity)
    }
}
