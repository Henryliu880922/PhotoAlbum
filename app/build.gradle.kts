import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.henryliu.photoalbum"
    ndkVersion = "30.0.16248370"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.henryliu.photoalbum"
        minSdk = 26
        targetSdk = 37
        versionCode = 20
        versionName = "1.2.3"
        buildConfigField("int", "BUILD_NUMBER", "1")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    lint {
        disable += "RequestInstallPackagesPolicy"
    }

    buildFeatures {
        resValues = true
        compose = true
        buildConfig = true
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            applicationIdSuffix = ".github"
            resValue("string", "app_name", "電子相簿 (GitHub)")
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "true")
        }
        create("play") {
            dimension = "distribution"
            versionCode = 6
            versionName = "1.0.6"
            resValue("string", "app_name", "電子相簿")
            buildConfigField("int", "BUILD_NUMBER", "1")
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "false")
        }
    }

    signingConfigs {
        create("release") {
            val envKeystore = System.getenv("KEYSTORE_FILE")
            if (!envKeystore.isNullOrEmpty()) {
                // GitHub Actions 環境
                storeFile = file(envKeystore)
                storePassword = System.getenv("KEY_STORE_PASSWORD")
                keyAlias = System.getenv("ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            } else {
                // 本機 Android Studio 環境
                val storePath = localProps.getProperty("RELEASE_STORE_FILE") ?: "release.jks"
                storeFile = rootProject.file(storePath)
                storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS") ?: "photoalbum"
                keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD") ?: ""
            }
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            ndk {
                debugSymbolLevel = "FULL"
            }
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.coil.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.exifinterface)
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4-android:1.7.8")
    testImplementation("androidx.compose.ui:ui-test-manifest:1.7.8")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// 自動為預編譯原生函式庫（如 libandroidx.graphics.path.so）產生偵錯符號並包入 Play AAB
tasks.matching { it.name == "extractPlayReleaseNativeDebugMetadata" }.configureEach {
    doLast {
        val ndkDir = android.ndkDirectory
        val objcopy = ndkDir.walkTopDown().firstOrNull { it.name == "llvm-objcopy" || it.name == "llvm-objcopy.exe" }
        val mergedLibsDir = layout.buildDirectory.dir("intermediates/merged_native_libs/playRelease/mergePlayReleaseNativeLibs/out/lib").get().asFile
        val symOutDir = layout.buildDirectory.dir("outputs/native-debug-symbols/playRelease").get().asFile
        if (objcopy != null && mergedLibsDir.exists()) {
            val tempDir = layout.buildDirectory.dir("intermediates/auto_debug_symbols/playRelease").get().asFile
            tempDir.deleteRecursively()
            mergedLibsDir.walkTopDown().filter { it.isFile && it.extension == "so" }.forEach { soFile ->
                val rel = soFile.relativeTo(mergedLibsDir).parentFile
                val targetDir = File(tempDir, rel.path)
                targetDir.mkdirs()
                val symFile = File(targetDir, "${soFile.name}.sym")
                exec {
                    commandLine(objcopy.absolutePath, "--only-keep-debug", soFile.absolutePath, symFile.absolutePath)
                }
            }
            symOutDir.mkdirs()
            val outZip = File(symOutDir, "native-debug-symbols.zip")
            ant.withGroovyBuilder {
                "zip"("destfile" to outZip.absolutePath, "basedir" to tempDir.absolutePath)
            }
        }
    }
}
