/**
 * Gradle Android library build configuration for NOSIH `:mft-sdk` (`com.nosih:nosih-finetuner-android`).
 *
 * Packages `NosihFineTuner.java` (20/20 JNI contract) together with `libnosih_finetuner_jni.so`
 * built via CMake/NDK (`arm64-v8a`, C++17, `c++_shared`). Supports optional `-DNOSIH_TARGET_SOC=SM8975`
 * tuning for iQOO 16 (Snapdragon 8 Elite Extreme Gen 6, Oryon 2+3+3 @ 5.01 GHz) alongside the
 * universal portable `armv8.2-a+dotprod+fp16` Android baseline.
 */
import org.gradle.api.publish.maven.MavenPublication

plugins {
    alias(libs.plugins.android.library)
    id("maven-publish")
}

group = "com.nosih"
version = providers.gradleProperty("MFT_SDK_VERSION").orElse("0.1.0-nosih").get()

android {
    namespace = "com.nosih.mft"
    compileSdk = 37
    ndkVersion = "26.1.10909125"

    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        consumerProguardFiles("consumer-rules.pro")

        ndk {
            abiFilters += "arm64-v8a"
        }

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared"
                )
                cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        disable += setOf("ThreadConstraint")
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}

publishing {
    repositories {
        maven {
            name = "localRelease"
            url = uri(layout.buildDirectory.dir("repo"))
        }
    }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = project.group.toString()
                artifactId = "nosih-finetuner-android"
                version = project.version.toString()

                pom {
                    name.set("NOSIH Native FineTuner Android SDK")
                    description.set("Android AAR wrapper for the MobileFineTuner native C++17 LoRA fine-tuning and PowerMonitor core.")
                    url.set("https://github.com/mobilefinetuner/MobileFineTuner")
                    licenses {
                        license {
                            name.set("Apache License 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        }
                    }
                    developers {
                        developer {
                            id.set("mobilefinetuner")
                            name.set("MobileFineTuner")
                        }
                    }
                }
            }
        }
    }
}
