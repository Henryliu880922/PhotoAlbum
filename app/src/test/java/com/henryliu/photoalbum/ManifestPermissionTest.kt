package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** App 只能要求讀取照片的權限；不小心加入網路等其他權限時，這裡會失敗。 */
class ManifestPermissionTest {

    @Test
    fun manifestRequestsOnlyPhotoPermissions() {
        val manifestFile = File("src/main/AndroidManifest.xml").let {
            if (it.exists()) it else File("app/src/main/AndroidManifest.xml")
        }
        val permissions = Regex("android\\.permission\\.(\\w+)\"").findAll(
            manifestFile.readText().substringBefore("<application")
        ).map { it.groupValues[1] }.toSet()
        assertEquals(
            setOf("READ_MEDIA_IMAGES", "READ_MEDIA_VISUAL_USER_SELECTED", "READ_EXTERNAL_STORAGE"), permissions
        )
    }
}
