plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

import java.util.Properties

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

val patchedUxPlay = layout.buildDirectory.dir("patched-uxplay")

val allAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")

android {
    namespace = "io.github.ahyaniayas.anginscreen"
    compileSdk = 37
    ndkVersion = "27.0.12077973"

    if (localProps.containsKey("storeFile")) {
        signingConfigs {
            create("release") {
                storeFile = file(localProps.getProperty("storeFile"))
                storePassword = localProps.getProperty("storePassword")
                keyAlias = localProps.getProperty("keyAlias")
                keyPassword = localProps.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.ahyaniayas.anginscreen"
        minSdk = 23
        targetSdk = 37
        versionCode = 14
        versionName = "0.1.13"

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_shared"
                arguments += "-DANGIN_UXPLAY_DIR=${patchedUxPlay.get().asFile.absolutePath}"
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        debug {
            ndk { abiFilters += allAbis }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            ndk { abiFilters += allAbis }
        }
        // debuggable build with HWASan (arm64) + UBSan in native code
        create("sanitize") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            ndk {
                abiFilters.clear()
                abiFilters += "arm64-v8a"
            }
            externalNativeBuild {
                cmake { arguments += "-DSANITIZE=ON" }
            }
        }
    }

    // Compress the native libraries so one APK can serve all supported TV processors.
    packaging {
        jniLibs.useLegacyPackaging = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        prefab = true
    }
}

abstract class PrepareListenAssets : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val senderFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copySender() {
        val directory = output.dir("listen").get().asFile
        senderFiles.forEach { source -> source.copyTo(directory.resolve(source.name), overwrite = true) }
    }
}

val prepareListenAssets by tasks.registering(PrepareListenAssets::class) {
    senderFiles.from(rootProject.fileTree("listen") {
        include("index.html", "sender.js", "capture.js", "style.css")
    })
    output.set(layout.buildDirectory.dir("generated/listen-assets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(prepareListenAssets, PrepareListenAssets::output)
}

val uxPlayPatches = file("src/main/cpp/patches/UxPlay")
val prepareUxPlay by tasks.registering(Sync::class) {
    from("src/main/cpp/third_party/UxPlay") {
        exclude(".git", ".github/**")
    }
    into(patchedUxPlay)
    inputs.dir(uxPlayPatches)
    doLast {
        check(destinationDir.resolve("lib/raop.c").isFile) {
            "UxPlay is missing. Run git submodule update --init --recursive."
        }
        uxPlayPatches.listFiles { file -> file.extension == "patch" }!!.sorted().forEach { patch ->
            val process = ProcessBuilder("git", "apply", "--unidiff-zero", patch.absolutePath)
                .directory(destinationDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["GIT_CEILING_DIRECTORIES"] = destinationDir.parentFile.absolutePath
                }
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            check(process.waitFor() == 0) { "Could not apply ${patch.name}: $output" }
        }
    }
}

tasks.configureEach {
    if (name.startsWith("configureCMake")) dependsOn(prepareUxPlay)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.datastore.prefs)
    implementation(libs.androidx.media)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui.compose.material3)
    implementation(libs.media3.transformer)
    implementation(libs.kotlinx.coroutines)
    implementation(libs.oboe)
    implementation("com.google.zxing:core:3.5.4")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.83")

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
