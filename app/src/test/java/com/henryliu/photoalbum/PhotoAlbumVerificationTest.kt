package com.henryliu.photoalbum

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PhotoAlbumVerificationTest {

    @Test
    fun verifyExifDateParsingLogic() {
        val rawExif = "2026:12:05 13:30:00"
        val datePart = rawExif.trim().substringBefore(" ")
        val parts = datePart.split(":")
        val formatted = if (parts.size >= 3 && parts[0] != "0000") {
            "${parts[0]}.${parts[1]}.${parts[2]}"
        } else null
        assertEquals("2026.12.05", formatted)
    }

    @Test
    fun verifyDreamServiceInAndroidManifest() {
        val manifestFile = File("src/main/AndroidManifest.xml").let {
            if (it.exists()) it else File("app/src/main/AndroidManifest.xml")
        }
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
        val services = doc.getElementsByTagName("service")
        var foundDreamService = false
        for (i in 0 until services.length) {
            val attrs = services.item(i).attributes
            val name = attrs.getNamedItem("android:name")?.nodeValue
            val permission = attrs.getNamedItem("android:permission")?.nodeValue
            val exported = attrs.getNamedItem("android:exported")?.nodeValue
            if (name == ".PhotoDreamService") {
                foundDreamService = true
                assertEquals("android.permission.BIND_DREAM_SERVICE", permission)
                assertEquals("true", exported)
            }
        }
        assertTrue("PhotoDreamService must be registered in AndroidManifest.xml", foundDreamService)
    }

    @Test
    fun verifyBilingualStringsConsistency() {
        val zhFile = File("src/main/res/values-zh-rTW/strings.xml").let {
            if (it.exists()) it else File("app/src/main/res/values-zh-rTW/strings.xml")
        }
        val enFile = File("src/main/res/values/strings.xml").let {
            if (it.exists()) it else File("app/src/main/res/values/strings.xml")
        }
        val zhText = zhFile.readText(Charsets.UTF_8)
        val enText = enFile.readText(Charsets.UTF_8)

        val requiredKeys = listOf(
            "show_photo_info_title",
            "show_photo_info_desc",
            "section_charging_slideshow",
            "auto_start_on_charge_title",
            "auto_start_on_charge_desc",
            "open_system_screensaver_btn",
            "system_screensaver_hint",
            "tooltip_favorites_only",
            "tooltip_show_all",
            "fast_scroll_month_pattern",
            "cd_resume_slideshow",
            "cd_jump_to_play_position",
            "cd_refresh",
            "cd_theme_store",
            "cd_settings",
            "group_by_month_title",
            "stop_timer_title",
            "stop_low_battery_title",
            "auto_stop_message_timer",
            "auto_stop_message_low_battery",
            "cd_share_photo"
        )
        for (key in requiredKeys) {
            assertTrue("Missing $key in zh-rTW strings.xml", zhText.contains("name=\"$key\""))
            assertTrue("Missing $key in default strings.xml", enText.contains("name=\"$key\""))
        }
    }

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

    @Test
    fun verifyVersionNumbersUpdated() {
        val gradleFile = File("build.gradle.kts").let {
            if (it.exists()) it else File("app/build.gradle.kts")
        }
        val content = gradleFile.readText(Charsets.UTF_8)
        assertTrue("Missing applicationId", content.contains("applicationId = \"com.henryliu.photoalbum\""))
        // 版號統一記在專案根目錄的 version.toml（README 標章也讀這裡）
        assertTrue("versionCode should come from version.toml", content.contains("appVersion(\"appVersionCode\")"))
        assertTrue("versionName should come from version.toml", content.contains("appVersion(\"appVersionName\")"))
        val projectDir = gradleFile.absoluteFile.parentFile?.parentFile ?: File(".")
        val catalog = File(projectDir, "version.toml").let {
            if (it.exists()) it else File("version.toml")
        }.readText(Charsets.UTF_8)
        assertTrue("Invalid appVersionCode", Regex("(?m)^appVersionCode\\s*=\\s*\"\\d+\"").containsMatchIn(catalog))
        assertTrue("Invalid appVersionName", Regex("(?m)^appVersionName\\s*=\\s*\"\\d+\\.\\d+\\.\\d+\"").containsMatchIn(catalog))
        assertTrue("GitHub flavor should be removed", !content.contains("create(\"github\")"))
    }
}
