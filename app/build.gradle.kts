import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

android {
    namespace = "com.nosih"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nosih.ai"
        minSdk = 30
        targetSdk = 36
        versionCode = 13
        versionName = "2.0.0-nosih"
    }

    val releaseKeys = Properties().apply {
        val file = File(System.getProperty("user.home"), ".nosih/keystore.properties")
        if (file.isFile) file.inputStream().use { load(it) }
        mapOf(
            "storeFile" to "RELEASE_STORE_FILE",
            "storePassword" to "RELEASE_STORE_PASSWORD",
            "keyAlias" to "RELEASE_KEY_ALIAS",
            "keyPassword" to "RELEASE_KEY_PASSWORD",
        ).forEach { (key, env) -> System.getenv(env)?.takeIf { it.isNotEmpty() }?.let { setProperty(key, it) } }
    }
    signingConfigs {
        val storeFilePath = releaseKeys.getProperty("storeFile")?.takeIf { it.isNotBlank() }
        val storePass = releaseKeys.getProperty("storePassword")?.takeIf { it.isNotBlank() }
        val alias = releaseKeys.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
        val keyPass = releaseKeys.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
        if (storeFilePath != null && storePass != null && alias != null && keyPass != null) {
            create("release") {
                storeFile = file(storeFilePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        }
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.all {
            it.systemProperty("user.language", "ko")
            it.systemProperty("user.country", "KR")
        }
    }

    // Required by :nosih-engine Linux PRoot sandbox (libmikarun.so, libproot.so, libproot_loader.so)
    // and arm64-v8a offline Sherpa-ONNX ASR runtime so native binaries unpack to nativeLibraryDir.
    packaging {
        dex { useLegacyPackaging = true }
        jniLibs {
            useLegacyPackaging = true
            excludes += listOf("armeabi-v7a", "x86", "x86_64").flatMap { abi ->
                listOf("lib/$abi/libsherpa-onnx*.so", "lib/$abi/libonnxruntime*.so")
            }
        }
    }

    // Keep bundled Linux PRoot sandbox rootfs.tar.xz uncompressed inside the APK.
    androidResources {
        noCompress += "xz"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        lintConfig = file("lint.xml")
        disable += setOf("ThreadConstraint", "ProduceStateDoesNotAssignValue")
        checkReleaseBuilds = true
        abortOnError = true
    }
}

dependencies {
    // NOSIH Night Evolution on-device C++17 LoRA fine-tuning SDK (MobileFineTuner)
    implementation(project(":mft-sdk"))
    // NOSIH pure-Kotlin cross-app AgentLoop, Safety, Triggers, Route Replay & Skill core (:nosih-core)
    implementation(project(":nosih-core"))
    // Complete NOSIH Android Agent module (VirtualDisplay, Headless CDP Browser, Linux PRoot Sandbox,
    // Offline Sherpa-ONNX Voice, AI Phone Calls, Capsule, MiniApps, MCP, WeChat/Telegram/Slack/Discord)
    implementation(project(":nosih-engine"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.text.google.fonts)
    implementation(libs.activity.compose)
    implementation(libs.fragment)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.datastore.preferences)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.service)
    implementation(libs.savedstate)
    implementation(libs.exifinterface)
    implementation(libs.osmdroid)
    implementation(libs.window)
    implementation(libs.play.services.location)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.work.runtime)
    implementation(libs.anthropic.java)
    implementation(libs.kotlin.reflect)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.sqlite.jdbc)
}
