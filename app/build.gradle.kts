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
            versionCode = 7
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
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.ui.test.junit4.android)
    testImplementation(libs.androidx.ui.test.manifest)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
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
    mergedLibsDir.set(layout.buildDirectory.dir("intermediates/merged_native_libs/playRelease/mergePlayReleaseNativeLibs/out/lib"))
    tempDir.set(layout.buildDirectory.dir("intermediates/auto_debug_symbols/playRelease"))
    symOutDir.set(layout.buildDirectory.dir("outputs/native-debug-symbols/playRelease"))
}

tasks.matching { it.name == "extractPlayReleaseNativeDebugMetadata" }.configureEach {
    finalizedBy(packagePlayPrebuiltSymbols)
}


val playAabOutput = layout.buildDirectory.file("outputs/bundle/playRelease/app-play-release.aab")
val playSymZipFile = layout.buildDirectory.file("outputs/native-debug-symbols/playRelease/native-debug-symbols.zip")
val playMetaTmpDir = layout.buildDirectory.dir("tmp/aab_meta_inject")

tasks.matching { it.name == "bundlePlayRelease" }.configureEach {
    dependsOn(tasks.matching { it.name.contains("PlayRelease") && (it.name.contains("DebugSymbols", ignoreCase = true) || it.name.contains("NativeSymbols", ignoreCase = true) || it.name.contains("NativeDebug", ignoreCase = true)) })
    val aabProvider = playAabOutput
    val symZipProvider = playSymZipFile
    val tmpProvider = playMetaTmpDir
    val ksPropsFile = rootProject.file("keystore.properties")
    val androidExt = project.extensions.getByType(com.android.build.api.dsl.ApplicationExtension::class.java)
    val playSigning = androidExt.signingConfigs.findByName("play") ?: androidExt.signingConfigs.findByName("release")
    val storeFileVal = playSigning?.storeFile
    val storePassVal = playSigning?.storePassword
    val keyAliasVal = playSigning?.keyAlias
    val keyPassVal = playSigning?.keyPassword ?: storePassVal

    doLast {
        val aabFile = aabProvider.get().asFile
        val symZip = symZipProvider.get().asFile
        if (!aabFile.exists()) throw GradleException("AAB not found: ${aabFile.absolutePath}")
        if (!symZip.exists()) throw GradleException("Native debug symbols zip not found: ${symZip.absolutePath}")

        val metaRoot = tmpProvider.get().asFile
        metaRoot.deleteRecursively()
        val targetDir = File(metaRoot, "BUNDLE-METADATA/com.android.tools.build.debugsymbols")
        targetDir.mkdirs()

        val unzipProc = ProcessBuilder("unzip", "-q", symZip.absolutePath, "-d", targetDir.absolutePath)
            .redirectErrorStream(true)
            .start()
        val unzipOut = unzipProc.inputStream.bufferedReader().readText()
        if (unzipProc.waitFor() != 0) {
            throw GradleException("Failed to unzip debugsymbols: $unzipOut")
        }

        // 移除舊簽章目錄 META-INF/*.SF, *.RSA, *.DSA, *.EC 與 MANIFEST.MF 避免重簽衝突
        ProcessBuilder("zip", "-d", "-q", aabFile.absolutePath, "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/*.EC", "META-INF/MANIFEST.MF")
            .redirectErrorStream(true)
            .start()
            .waitFor()

        val zipProc = ProcessBuilder("zip", "-r", "-q", aabFile.absolutePath, "BUNDLE-METADATA")
            .directory(metaRoot)
            .redirectErrorStream(true)
            .start()
        val zipOut = zipProc.inputStream.bufferedReader().readText()
        if (zipProc.waitFor() != 0) {
            throw GradleException("Failed to inject debugsymbols into AAB: $zipOut")
        }

        // 使用專案設定的 Play Keystore 重新簽署 AAB
        if (storeFileVal == null || !storeFileVal.exists() || storePassVal.isNullOrEmpty() || keyAliasVal.isNullOrEmpty()) {
            throw GradleException("Play signingConfig missing or keystore not found: ${storeFileVal?.absolutePath}")
        }
        val signProc = ProcessBuilder(
            "jarsigner",
            "-sigalg", "SHA256withRSA",
            "-digestalg", "SHA-256",
            "-keystore", storeFileVal.absolutePath,
            "-storepass", storePassVal,
            "-keypass", keyPassVal ?: storePassVal,
            aabFile.absolutePath,
            keyAliasVal
        ).redirectErrorStream(true).start()
        val signOut = signProc.inputStream.bufferedReader().readText()
        if (signProc.waitFor() != 0) {
            throw GradleException("Failed to re-sign AAB after injecting debugsymbols: $signOut")
        }
    }
}
