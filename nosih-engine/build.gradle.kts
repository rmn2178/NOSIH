plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Build short commit hash for diagnostics / About screen; defaults to "dev" outside git.
val gitHash: String = runCatching {
    providers.exec { commandLine("git", "rev-parse", "--short=7", "HEAD") }.standardOutput.asText.get().trim()
}.getOrNull()?.takeIf { it.isNotEmpty() } ?: "dev"

android {
    namespace = "com.nosih.engine"
    compileSdk = 37

    defaultConfig {
        minSdk = 30
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")

        buildConfigField("String", "APPLICATION_ID", "\"com.nosih.ai\"")
        buildConfigField("String", "VERSION_NAME", "\"2.0.0-nosih\"")
        buildConfigField("int", "VERSION_CODE", "13")
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        buildConfigField("boolean", "BETA", "true")
        buildConfigField("boolean", "ADB_LOGS", "false")
    }

    packaging {
        jniLibs {
            // Offline STT (sherpa-onnx AAR) targets arm64-v8a; strip other ABIs for sherpa/onnxruntime only.
            excludes += listOf("armeabi-v7a", "x86", "x86_64").flatMap { abi ->
                listOf("lib/$abi/libsherpa-onnx*.so", "lib/$abi/libonnxruntime*.so")
            }
        }
    }

    androidResources {
        noCompress += "xz"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("androidTest").assets.srcDir(rootProject.file("eval/tasks"))

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    lint {
        baseline = file("lint-baseline.xml")
        lintConfig = file("lint.xml")
        disable += setOf("ThreadConstraint", "ProduceStateDoesNotAssignValue")
    }
}

dependencies {
    implementation(project(":nosih-core"))
    implementation(libs.protobuf.lite)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.window)
    implementation(libs.androidx.webkit)
    implementation(libs.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.xz)
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.haze)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.zxing.core)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(files("libs/sherpa-onnx-2.0.3-static.aar"))

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(testFixtures(project(":nosih-core")))

    androidTestImplementation(testFixtures(project(":nosih-core")))
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.junit)
}

