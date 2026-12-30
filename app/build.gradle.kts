import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.ksp)
    alias(libs.plugins.google.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// 仅在构建时读取，开发机可用 local.properties，CI 可用同名环境变量。
val localMapConfig = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
        ?.let { load(it.reader()) }
}
fun mapSetting(name: String): String = providers.gradleProperty(name)
    .orElse(providers.environmentVariable(name))
    .orNull?.trim() ?: localMapConfig.getProperty(name, "").trim()

val amapKey = mapSetting("AMAP_ANDROID_KEY")

fun mapStyleId(name: String): String {
    val id = mapSetting(name)
    require(id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) { "Invalid $name" }
    return "\"$id\""
}

android {
    namespace = "com.hsr.railfocus"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.railfocus.focus"
        manifestPlaceholders["amapAndroidKey"] = amapKey
        buildConfigField("boolean", "AMAP_CONFIGURED", amapKey.isNotBlank().toString())
        buildConfigField("String", "AMAP_DAY_STYLE_ID", mapStyleId("AMAP_DAY_STYLE_ID"))
        buildConfigField("String", "AMAP_NIGHT_STYLE_ID", mapStyleId("AMAP_NIGHT_STYLE_ID"))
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
    // Package the original Ogg loops directly from the versioned user sound pack.
    sourceSets.getByName("main").assets.srcDir(rootProject.file("soundpacks/rail-ambience"))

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

    // 高德 3D 地图。定位仍由现有系统服务提供。
    implementation("com.amap.api:3dmap-location-search:11.3.300_loc11.3.300_sea9.8.1")

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
