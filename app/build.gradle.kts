plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.ksp)
    alias(libs.plugins.google.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hsr.railfocus"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.railfocus.focus"
        minSdk = 31
        targetSdk = 37
        versionCode = 22
        versionName = "4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // minSdk 31 (Android 12+) 真机几乎全部为 arm64-v8a；默认仅打包 arm64-v8a（省 ~33 MB），
        // 如需在 x86_64 模拟器调试可附加 -PincludeEmulatorAbi=true
        ndk {
            abiFilters += if (project.hasProperty("includeEmulatorAbi")) {
                listOf("arm64-v8a", "x86_64")
            } else {
                listOf("arm64-v8a")
            }
        }
    }

    buildTypes {
        debug {
            // 本机联调配合 adb reverse 使用，正式构建始终使用线上地址。
            val debugPort = providers.gradleProperty("debugSyncPort").orNull?.toInt()
            require(debugPort == null || debugPort in 1..65535)
            val syncUrl = debugPort?.let { "http://127.0.0.1:$it" } ?: "http://49.234.37.203:8080"
            buildConfigField("String", "SYNC_BASE_URL", "\"$syncUrl\"")
        }
        release {
            buildConfigField("String", "SYNC_BASE_URL", "\"https://sync.railfocus.cn\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        // 面向直装 APK 分发（GitHub Releases / 本地安装）：启用 ZIP 压缩 native .so 与 .dex，大幅缩减安装包体积
        jniLibs {
            useLegacyPackaging = true
        }
        dex {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
                "DebugProbesKt.bin",
            )
        }
    }
}

// Keep signing secrets out of Gradle and its configuration cache. The signing
// task consumes AGP's unsigned release APK and writes a separate, verified APK.
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val unsignedApks = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)
    val signedApks = layout.buildDirectory.dir("outputs/railfocus/release")
    val script = rootProject.layout.projectDirectory.file("scripts/sign_release.ps1")
    val sdk = androidComponents.sdkComponents.sdkDirectory
    val javaHome = providers.systemProperty("java.home")
    val signRelease = tasks.register<Exec>("signRailFocusRelease") {
        group = "build"
        description = "Sign and verify Rail Focus with the Android 13 signing key rotation."
        inputs.dir(unsignedApks)
        inputs.file(script)
        outputs.dir(signedApks)
        outputs.upToDateWhen { false }
        commandLine(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.asFile, "-ApkDir", unsignedApks.get().asFile,
            "-OutDir", signedApks.get().asFile, "-SdkRoot", sdk.get().asFile,
            "-JavaHome", javaHome.get(),
        )
    }
    val localAppData = providers.environmentVariable("LOCALAPPDATA").orNull
    if (localAppData != null && File(localAppData, "RailFocus/signing").isDirectory) {
        tasks.matching { it.name == "assembleRelease" }.configureEach {
            dependsOn(signRelease)
        }
    }
}

dependencies {
    // Compose BOM
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.ui.text.google.fonts)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.glance.appwidget)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.lunar)
    implementation(libs.androidx.activity.compose)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    // Hilt 生成的 Dagger 组件源码会引用该注解
    compileOnly("com.google.errorprone:error_prone_annotations:2.36.0")

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.playServices)

    // DataStore
    implementation(libs.datastore.preferences)

    // Play Services Location
    implementation(libs.play.services.location)
    implementation(libs.play.services.wearable)
    implementation(project(":wear-sync"))

    // Coil for Compose image loading
    implementation("io.coil-kt:coil-compose:2.7.0")

    // MapLibre GL Native (for free OSM tiles)
    implementation("org.maplibre.gl:android-sdk:13.3.1")

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
