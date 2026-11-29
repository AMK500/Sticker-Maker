plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.amk.stickermaker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.amk.stickermaker"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // WhatsApp Sticker Provider Authority
        buildConfigField("String", "CONTENT_PROVIDER_AUTHORITY", "\"com.amk.stickermaker.stickercontentprovider\"")
    }

    signingConfigs {
        create("stickerRelease") {
            storeFile = file("sticker-release.jks")
            storePassword = "stickermaker2026"
            keyAlias = "stickermaker"
            keyPassword = "stickermaker2026"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("stickerRelease")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("stickerRelease")
        }
    }

    applicationVariants.all {
        val variant = this
        variant.outputs.all {
            val output = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
            val isRelease = variant.buildType.name == "release"
            val fileName = if (isRelease) {
                "StickerMaker-v${variant.versionName}.apk"
            } else {
                "StickerMaker-v${variant.versionName}-debug.apk"
            }
            output?.outputFileName = fileName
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose Material 3 & UI
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Coroutines & Serialization
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Image & Video Loading (Coil)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.video)

    // Media3 (Video playback and processing)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.media3.common)
}

// Automatically copy every built APK directly to root /apk folder
tasks.register("copyApkToOutput") {
    doLast {
        val destFolder = file("${rootDir}/apk")
        if (!destFolder.exists()) destFolder.mkdirs()

        val buildDir = layout.buildDirectory.asFile.get()
        val apkTree = fileTree("${buildDir}/outputs/apk") {
            include("**/*.apk")
        }

        apkTree.forEach { apkFile ->
            val isRelease = apkFile.name.contains("release", ignoreCase = true)
            val targetName = if (isRelease) {
                "StickerMaker-v${android.defaultConfig.versionName}.apk"
            } else {
                "StickerMaker-v${android.defaultConfig.versionName}-debug.apk"
            }
            val targetFile = File(destFolder, targetName)
            apkFile.copyTo(targetFile, overwrite = true)
            println(">>> [AUTO-COPY] APK ready at: ${targetFile.absolutePath}")
        }
    }
}

tasks.matching { it.name.startsWith("assemble") }.configureEach {
    finalizedBy("copyApkToOutput")
}

