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

// App 版號記在專案根目錄的 version.toml（README 的 Google Play 標章也讀這個檔）
val versionToml: String = providers
    .fileContents(rootProject.layout.projectDirectory.file("version.toml"))
    .asText
    .get()

fun appVersion(key: String): String =
    Regex("""(?m)^$key\s*=\s*"([^"]+)"""").find(versionToml)?.groupValues?.get(1)
        ?: error("version.toml 缺少 $key")

android {
    namespace = "com.henryliu.photoalbum"
    ndkVersion = "30.0.16248370"
    // Compose BOM 2026.12.00 要求 compileSdk 至少 37.1（只影響編譯可用的 API，不影響 targetSdk/minSdk）
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.henryliu.photoalbum"
        minSdk = 28
        targetSdk = 37
        versionCode = appVersion("appVersionCode").toInt()
        versionName = appVersion("appVersionName")
        resValue("string", "app_name", "電子相簿")
        buildConfigField("int", "BUILD_NUMBER", "1")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        resValues = true
        compose = true
        buildConfig = true
    }

    signingConfigs {
        create("release") {
            // 本機 Android Studio 環境
            val storePath = localProps.getProperty("RELEASE_STORE_FILE") ?: "release.jks"
            storeFile = rootProject.file(storePath)
            storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD") ?: ""
            keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS") ?: "photoalbum"
            keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD") ?: ""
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
            // Robolectric 會載入原生函式庫，新版 JDK 需明確允許；只影響單元測試，不影響 App
            all { it.jvmArgs("--enable-native-access=ALL-UNNAMED") }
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
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.ui.test.junit4.android)
    testImplementation(libs.androidx.ui.test.manifest)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// 自動為預編譯原生函式庫（如 libandroidx.graphics.path.so）產生偵錯符號並包入 Play AAB（相容 Gradle 9 Configuration Cache）
abstract class PackagePrebuiltNativeSymbolsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val ndkDir: DirectoryProperty

    @get:InputDirectory
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val mergedLibsDir: DirectoryProperty

    @get:OutputDirectory
    abstract val tempDir: DirectoryProperty

    @get:OutputDirectory
    abstract val symOutDir: DirectoryProperty

    @TaskAction
    fun run() {
        val ndk = ndkDir.get().asFile
        val objcopy = ndk.walkTopDown().firstOrNull { it.name == "llvm-objcopy" || it.name == "llvm-objcopy.exe" } ?: return
        val libsDir = mergedLibsDir.orNull?.asFile ?: return
        if (!libsDir.exists()) return

        val workDir = tempDir.get().asFile
        workDir.deleteRecursively()
        libsDir.walkTopDown().filter { it.isFile && it.extension == "so" }.forEach { soFile ->
            val rel = soFile.relativeTo(libsDir).parentFile
            val targetDir = File(workDir, rel.path)
            targetDir.mkdirs()
            val symFile = File(targetDir, "${soFile.name}.sym")
            val proc = ProcessBuilder(
                objcopy.absolutePath,
                "--only-keep-debug",
                soFile.absolutePath,
                symFile.absolutePath
            ).redirectErrorStream(true).start()
            val exitCode = proc.waitFor()
            if (exitCode != 0) {
                throw GradleException("llvm-objcopy failed ($exitCode): ${proc.inputStream.bufferedReader().readText()}")
            }
        }

        val outDir = symOutDir.get().asFile
        outDir.mkdirs()
        val outZip = File(outDir, "native-debug-symbols.zip")
        outZip.delete()
        val archDirs = workDir.listFiles()?.filter { it.isDirectory }?.map { it.name } ?: emptyList()
        if (archDirs.isNotEmpty()) {
            val zipProc = ProcessBuilder(
                listOf("zip", "-r", outZip.absolutePath) + archDirs
            ).directory(workDir).redirectErrorStream(true).start()
            val zipExit = zipProc.waitFor()
            if (zipExit != 0) {
                throw GradleException("zip failed ($zipExit): ${zipProc.inputStream.bufferedReader().readText()}")
            }
        }
    }
}

val packagePlayPrebuiltSymbols = tasks.register<PackagePrebuiltNativeSymbolsTask>("packagePlayPrebuiltNativeSymbols") {
    group = "build"
    description = "Generates and packages native debug symbols (.sym) for prebuilt libraries into Play AAB."
    ndkDir.set(androidComponents.sdkComponents.ndkDirectory)
    mergedLibsDir.set(layout.buildDirectory.dir("intermediates/merged_native_libs/release/mergeReleaseNativeLibs/out/lib"))
    tempDir.set(layout.buildDirectory.dir("intermediates/auto_debug_symbols/release"))
    symOutDir.set(layout.buildDirectory.dir("outputs/native-debug-symbols/release"))
}

tasks.matching { it.name == "extractReleaseNativeDebugMetadata" }.configureEach {
    finalizedBy(packagePlayPrebuiltSymbols)
}

// Android Studio 的「Generate Signed App Bundle」會多跑這個 task，並讀取上面產生的 native-debug-symbols.zip。
// 只宣告先後順序，避免 Gradle 因缺少相依宣告而中斷匯出。
tasks.matching { it.name == "redirectIdeBundleOutputsRelease" }.configureEach {
    mustRunAfter(packagePlayPrebuiltSymbols)
}
