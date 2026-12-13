# MobileFineTuner SDK & Native C++17 Engine (`mft-sdk/` & `native/mobilefinetuner/`)

[Back to Catalog Index](INDEX.md) | **498 files** | **30 groups** | **146,499 LOC** | **11.09 MB**

## Language Breakdown

| Language | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| C++ | 122 | 51,178 | 1.97 MB |
| C/C++ Header | 82 | 61,296 | 2.15 MB |
| Kotlin | 60 | 11,749 | 528.6 KB |
| Python | 56 | 8,481 | 363.6 KB |
| Markdown | 40 | 5,593 | 262.9 KB |
| Shell | 36 | 2,898 | 85.1 KB |
| XML | 23 | 266 | 10.7 KB |
| CMake | 11 | 1,071 | 41.2 KB |
| Gradle Kotlin DSL | 9 | 488 | 13.6 KB |
| Image Asset (PNG) | 9 | 0 | 2.37 MB |
| VCS / Ignore Config | 7 | 179 | 3.4 KB |
| Font Asset | 6 | 0 | 1.04 MB |
| Java | 6 | 1,656 | 64.6 KB |
| License / Legal | 4 | 448 | 24.3 KB |
| Plain Text | 4 | 196 | 8.8 KB |
| ProGuard | 4 | 4 | 204 B |
| Properties | 4 | 24 | 854 B |
| Mermaid Diagram | 3 | 66 | 4.1 KB |
| Batch Script | 2 | 186 | 5.7 KB |
| Config Template | 2 | 12 | 278 B |
| JAR Archive (.jar) | 2 | 0 | 90.2 KB |
| Log File | 2 | 208 | 9.0 KB |
| Binary Tensor / Model Data | 1 | 0 | 2.00 MB |
| Image Asset (JPEG) | 1 | 0 | 65.4 KB |
| Text / Config | 1 | 220 | 5.1 KB |
| YAML | 1 | 280 | 11.5 KB |

## Package & Subsystem Index

| Group / Package | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| [mft-sdk / Build, Manifest & ProGuard](#mft-sdk--build-manifest--proguard) | 3 | 115 | 3.3 KB |
| [mft-sdk / Instrumented & Unit Tests](#mft-sdk--instrumented--unit-tests) | 1 | 135 | 6.1 KB |
| [mft-sdk / Kotlin Android SDK](#mft-sdk--kotlin-android-sdk) | 1 | 1,068 | 42.8 KB |
| [mft-sdk / Native JNI C++ Bridge](#mft-sdk--native-jni-c-bridge) | 2 | 2,256 | 87.4 KB |
| [native/mobilefinetuner / .github](#nativemobilefinetuner--github) | 1 | 280 | 11.5 KB |
| [native/mobilefinetuner / Root](#nativemobilefinetuner--root) | 6 | 1,175 | 110.6 KB |
| [native/mobilefinetuner / android-visualizer](#nativemobilefinetuner--android-visualizer) | 54 | 6,168 | 2.81 MB |
| [native/mobilefinetuner / docs](#nativemobilefinetuner--docs) | 22 | 3,374 | 161.2 KB |
| [native/mobilefinetuner / examples/checkpoint_resume](#nativemobilefinetuner--examplescheckpointresume) | 190 | 61,138 | 2.96 MB |
| [native/mobilefinetuner / examples/common](#nativemobilefinetuner--examplescommon) | 3 | 594 | 21.5 KB |
| [native/mobilefinetuner / examples/gemma_3_1b_pt_lora_finetune](#nativemobilefinetuner--examplesgemma31bptlorafinetune) | 8 | 1,139 | 48.0 KB |
| [native/mobilefinetuner / examples/gemma_3_270m_lora_finetune](#nativemobilefinetuner--examplesgemma3270mlorafinetune) | 8 | 1,139 | 48.0 KB |
| [native/mobilefinetuner / examples/gpt2_medium_lora_finetune](#nativemobilefinetuner--examplesgpt2mediumlorafinetune) | 10 | 1,341 | 52.9 KB |
| [native/mobilefinetuner / examples/gpt2_small_lora_finetune](#nativemobilefinetuner--examplesgpt2smalllorafinetune) | 11 | 2,244 | 92.4 KB |
| [native/mobilefinetuner / examples/qwen_lora_finetune](#nativemobilefinetuner--examplesqwenlorafinetune) | 8 | 1,451 | 58.5 KB |
| [native/mobilefinetuner / examples/tests](#nativemobilefinetuner--examplestests) | 1 | 49 | 2.1 KB |
| [native/mobilefinetuner / figures](#nativemobilefinetuner--figures) | 9 | 150 | 357.2 KB |
| [native/mobilefinetuner / operator (Root)](#nativemobilefinetuner--operator-root) | 1 | 658 | 26.6 KB |
| [native/mobilefinetuner / operator/cmake](#nativemobilefinetuner--operatorcmake) | 2 | 12 | 278 B |
| [native/mobilefinetuner / operator/finetune_ops/core](#nativemobilefinetuner--operatorfinetuneopscore) | 56 | 16,073 | 575.5 KB |
| [native/mobilefinetuner / operator/finetune_ops/data](#nativemobilefinetuner--operatorfinetuneopsdata) | 4 | 1,758 | 61.6 KB |
| [native/mobilefinetuner / operator/finetune_ops/energy](#nativemobilefinetuner--operatorfinetuneopsenergy) | 3 | 356 | 14.7 KB |
| [native/mobilefinetuner / operator/finetune_ops/graph](#nativemobilefinetuner--operatorfinetuneopsgraph) | 32 | 7,978 | 2.31 MB |
| [native/mobilefinetuner / operator/finetune_ops/memory](#nativemobilefinetuner--operatorfinetuneopsmemory) | 3 | 439 | 14.5 KB |
| [native/mobilefinetuner / operator/finetune_ops/nn](#nativemobilefinetuner--operatorfinetuneopsnn) | 3 | 1,416 | 54.6 KB |
| [native/mobilefinetuner / operator/finetune_ops/optim](#nativemobilefinetuner--operatorfinetuneopsoptim) | 20 | 3,392 | 125.7 KB |
| [native/mobilefinetuner / operator/include](#nativemobilefinetuner--operatorinclude) | 1 | 41 | 1.5 KB |
| [native/mobilefinetuner / operator/scripts](#nativemobilefinetuner--operatorscripts) | 1 | 265 | 9.7 KB |
| [native/mobilefinetuner / operator/third_party](#nativemobilefinetuner--operatorthirdparty) | 3 | 25,550 | 932.3 KB |
| [native/mobilefinetuner / scripts](#nativemobilefinetuner--scripts) | 31 | 4,745 | 157.6 KB |

## Per-File Documentation

### mft-sdk / Build, Manifest & ProGuard

_3 files · 115 LOC · 3.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `mft-sdk/build.gradle.kts` | Gradle Kotlin DSL | 113 / 3.2 KB | `plugin:android.library`, `namespace=com.nosih.mft` | `Gradle` | Gradle module build ('com.nosih.mft') with 0 internal project deps and 0 library dependencies. |
| `mft-sdk/consumer-rules.pro` | ProGuard | 1 / 36 B | `keep:com.nosih.mft.**` | `R8/ProGuard` | ProGuard/R8 obfuscation & keep rules (1 -keep rules, 0 -dontwarn rules). |
| `mft-sdk/src/main/AndroidManifest.xml` | XML | 1 / 72 B | `<manifest>` | `AndroidManifest` | Android manifest declaring 0 permissions, 0 activities, 0 services, 0 receivers, 0 providers. |

### mft-sdk / Instrumented & Unit Tests

_1 file · 135 LOC · 6.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `mft-sdk/src/androidTest/java/com/nosih/mft/NosihFineTunerDeviceSmokeTest.java` | Java | 135 / 6.1 KB | `class NosihFineTunerDeviceSmokeTest`; fn: `nativeLibraryLoads`, `nativeSelfTestRunsOneTrainingStep`, `concurrentSelfTestsUseSerializedNativeRuntime`, `fullClosedLoopLifecycleWorks`, `nativeHardwareProbeAndSimdMicrobenchWork` | `@Test` `Unit Test` | On-device instrumentation smoke suite for NOSIH :mft-sdk (NosihFineTuner). Validates all 20 JNI entrypoints across native library loading, autograd training steps, concurrent seria... |

### mft-sdk / Kotlin Android SDK

_1 file · 1,068 LOC · 42.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java` | Java | 1,068 / 42.8 KB | `class NosihFineTuner`, `class NativeCpuFeatureReport`, `class SimdMicrobenchResult`, `class GenerationResult`, `class PowerPolicyConfig`, `class LoraConfig`, `class TrainerConfig`, `class TrainStepResult`, `class SelfTestResult`; fn: `isNativeLibraryLoaded`, `buildInfo`, `selfTest`, `probeNativeCpuFeatures`, `pinCurrentThreadToBigCores`, `runSimdGemmMicrobench`, `open`, `initLora` (+24 more) | `JNI native` | Java-facing Android SDK for NOSIH's on-device C++17 LoRA fine-tuning &amp; inference engine (:mft-sdk), built on the Apache-2.0 MobileFineTuner C++17 operator core with exact 20/20... |

### mft-sdk / Native JNI C++ Bridge

_2 files · 2,256 LOC · 87.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `mft-sdk/src/main/cpp/CMakeLists.txt` | CMake | 114 / 4.4 KB | `project(nosih_finetuner_android_sdk)`, `lib:nosih_finetuner_jni` | `Android NDK` `C++17` `CMake` | CMake build configuration for 'nosih_finetuner_android_sdk' (1 target). |
| `mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp` | C++ | 2,142 / 83.1 KB | `struct NativeSession`, `class ScopedLocalRef`, `class ScopedUtfChars`, `class ScopedGraphCleaner`, `struct CpuTopologySummary`, `struct BlockQ8_0`; JNI: `Java_com_nosih_mft_NosihFineTuner_nativeBuildInfo`, `Java_com_nosih_mft_NosihFineTuner_nativeSelfTest`, `Java_com_nosih_mft_NosihFineTuner_nativeCreate`, `Java_com_nosih_mft_NosihFineTuner_nativeInitLora`, `Java_com_nosih_mft_NosihFineTuner_nativeCreateTrainer`, `Java_com_nosih_mft_NosihFineTuner_nativeConfigurePowerMonitor`, `Java_com_nosih_mft_NosihFineTuner_nativeSuggestThrottleSleepMs`, `Java_com_nosih_mft_NosihFineTuner_nativeExportTrainableCheckpoint` (+12 more) | `ARM64 NEON` `AVX2` `DotProd` `FP16` `JNI (20 exports)` `sched_setaffinity`; includes: 4 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/tokenizer.h`) | Native JNI bridge exporting 20 Java_* entrypoints into the MobileFineTuner C++17 runtime. |

### native/mobilefinetuner / .github

_1 file · 280 LOC · 11.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/.github/workflows/operator-ci.yml` | YAML | 280 / 11.5 KB | `name`, `on`, `jobs` | - | YAML configuration 'operator-ci' (keys: name, on, jobs). |

### native/mobilefinetuner / Root

_6 files · 1,175 LOC · 110.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/.gitattributes` | VCS / Ignore Config | 25 / 686 B | - | - | Git path attributes and line-ending/LFS rules. |
| `native/mobilefinetuner/.gitignore` | VCS / Ignore Config | 102 / 1.2 KB | - | - | Git ignore rules. |
| `native/mobilefinetuner/.gitmodules` | VCS / Ignore Config | 4 / 122 B | - | - | VCS / Ignore Config — [submodule "MobileRLHF"] |
| `native/mobilefinetuner/LICENSE` | License / Legal | 203 / 11.1 KB | - | - | Software license text (Apache License). |
| `native/mobilefinetuner/README.md` | Markdown | 841 / 32.1 KB | `News`, `Paper`, `Overview`, `Table of Contents`, `Installation & Build`, `Quick Start` (+14 more) | - | MobileFineTuner — **A C++ Framework for Mobile-Native LLM Fine-Tuning** |
| `native/mobilefinetuner/logo.jpg` | Image Asset (JPEG) | 65.4 KB | - | `Binary / Asset` | JPEG photographic/logo image asset. |

### native/mobilefinetuner / android-visualizer

_54 files · 6,168 LOC · 2.81 MB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/android-visualizer/.gitignore` | VCS / Ignore Config | 7 / 71 B | - | - | Git ignore rules. |
| `native/mobilefinetuner/android-visualizer/README.md` | Markdown | 322 / 11.3 KB | `Screenshots`, `Features`, `Log Format Compatibility`, `Requirements`, `Build`, `Deploy to Android Device` (+8 more) | - | MobileFineTuner Android Visualizer — A research-grade Android dashboard for monitoring and visualizing MobileFineTuner runs in real time. It is designed as the compani... |
| `native/mobilefinetuner/android-visualizer/app/build.gradle.kts` | Gradle Kotlin DSL | 88 / 2.6 KB | `namespace=com.mobilefinetuner.visualizer`, `appId=com.mobilefinetuner.visualizer` | `Gradle` | Android application Gradle build ('com.mobilefinetuner.visualizer' / 'com.mobilefinetuner.visualizer') with 0 internal modules and 0 catalog dependencies. |
| `native/mobilefinetuner/android-visualizer/app/proguard-rules.pro` | ProGuard | 1 / 61 B | - | `R8/ProGuard` | ProGuard/R8 shrinking rules (0 -keep, 0 -dontwarn): No custom proguard rules for debug-focused visualizer app.. |
| `native/mobilefinetuner/android-visualizer/app/src/main/AndroidManifest.xml` | XML | 22 / 751 B | `<manifest>`, `activity:MainActivity` | `AndroidManifest` | Android manifest declaring 0 permissions, 1 activity, 0 services, 0 receivers, 0 providers. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/MainActivity.kt` | Kotlin | 25 / 841 B | `class MainActivity`; fn: `onCreate` | - | Kotlin source defining class MainActivity. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/model/TrainingModels.kt` | Kotlin | 95 / 2.0 KB | `enum class RunStatus`, `enum class EventType`, `enum class DashboardTab`, `data class StepMetric`, `data class RssPoint`, `data class RunEvent`, `data class RunSummary`, `data class RunSnapshot`, `data class RunHandle`, `data class DashboardUiState` | - | Kotlin source defining enum class RunStatus, enum class EventType, enum class DashboardTab. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/DashboardScreen.kt` | Kotlin | 1,336 / 56.5 KB | fn: `DashboardScreen` | `@Composable` | Kotlin module providing top-level functions (DashboardScreen). |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/InteractiveSeriesChart.kt` | Kotlin | 464 / 19.2 KB | `data class LineSeries`; fn: `InteractiveMetricLineChart`, `InteractiveComparisonChart`, `point` | `@Composable` | Kotlin source defining data class LineSeries. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MemoryWaterfallChart.kt` | Kotlin | 567 / 23.2 KB | `data class DynamicPhase`; fn: `MemoryWaterfallChart` | `@Composable` | Kotlin source defining data class DynamicPhase. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MetricCard.kt` | Kotlin | 165 / 6.1 KB | fn: `MetricCard` | `@Composable` | Kotlin module providing top-level functions (MetricCard). |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MetricLineChart.kt` | Kotlin | 179 / 6.1 KB | fn: `MetricLineChart`, `point` | `@Composable` | Kotlin module providing top-level functions (MetricLineChart, point). |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/StatusPill.kt` | Kotlin | 48 / 1.7 KB | fn: `StatusPill` | `@Composable` | Kotlin module providing top-level functions (StatusPill). |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/TerminalLogView.kt` | Kotlin | 228 / 9.5 KB | `data class LogChip`; fn: `TerminalLogView` | `@Composable` | Kotlin source defining data class LogChip. |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Color.kt` | Kotlin | 48 / 2.9 KB | - | - | ── iOS System Backgrounds ───────────────────────────────────────────────────── |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Theme.kt` | Kotlin | 73 / 3.3 KB | fn: `MobileFineTunerVisualizerTheme` | `@Composable` | ── iOS-inspired light color scheme (default) ───────────────────────────────── |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Type.kt` | Kotlin | 58 / 1.7 KB | - | - | Kotlin file ('Type.kt'). |
| `native/mobilefinetuner/android-visualizer/app/src/main/java/com/mobilefinetuner/visualizer/viewmodel/ExperimentViewModel.kt` | Kotlin | 442 / 16.6 KB | `class ExperimentViewModel`; fn: `selectTab`, `onDirectoryPicked`, `refreshNow`, `enableDemoMode`, `selectRun`, `selectComparisonRun`, `walk` | `Coroutines` | Kotlin source defining class ExperimentViewModel. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/drawable/ic_launcher_background.xml` | XML | 8 / 296 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/drawable/ic_launcher_foreground.xml` | XML | 27 / 904 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/drawable/ic_launcher_monochrome.xml` | XML | 19 / 678 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/font/jetbrains_mono_regular.ttf` | Font Asset | 263.9 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/font/space_grotesk_regular.ttf` | Font Asset | 133.5 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/font/space_grotesk_semibold.ttf` | Font Asset | 133.5 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/values/strings.xml` | XML | 3 / 77 B | `<resources>` | `Android Resources` | Android XML resources containing 1 strings. |
| `native/mobilefinetuner/android-visualizer/app/src/main/res/values/themes.xml` | XML | 15 / 816 B | `<resources>` | `Android Resources` | Android XML resources containing 2 styles. |
| `native/mobilefinetuner/android-visualizer/build.gradle.kts` | Gradle Kotlin DSL | 5 / 200 B | - | `Gradle` | Gradle Kotlin DSL build script with 0 internal module links and 0 library declarations. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/01_overview.png` | Image Asset (PNG) | 678.7 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/02_waterfall_timeline.png` | Image Asset (PNG) | 235.6 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/03_training_charts.png` | Image Asset (PNG) | 209.7 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/04_versus.png` | Image Asset (PNG) | 520.8 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/05_logs.png` | Image Asset (PNG) | 274.3 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/docs/screenshots/06_runs.png` | Image Asset (PNG) | 159.6 KB | - | `Binary / Asset` | PNG raster image asset (1080x2400 px) for UI/docs/branding. |
| `native/mobilefinetuner/android-visualizer/gradle.properties` | Properties | 5 / 177 B | - | - | Key-value properties configuration (5 lines). |
| `native/mobilefinetuner/android-visualizer/gradle/wrapper/gradle-wrapper.jar` | JAR Archive (.jar) | 45.1 KB | - | `Binary / Asset` `JVM Archive` | Gradle Wrapper bootstrapper JAR archive. |
| `native/mobilefinetuner/android-visualizer/gradle/wrapper/gradle-wrapper.properties` | Properties | 7 / 250 B | - | - | Key-value properties configuration (7 lines). |
| `native/mobilefinetuner/android-visualizer/gradlew` | Shell | 248 / 8.4 KB | fn: `warn`, `die` | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `native/mobilefinetuner/android-visualizer/gradlew.bat` | Batch Script | 93 / 2.8 KB | - | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `native/mobilefinetuner/android-visualizer/lint.xml` | XML | 7 / 229 B | `<lint>` | - | XML document with root '&lt;lint&gt;'. |
| `native/mobilefinetuner/android-visualizer/mft-sdk/build.gradle.kts` | Gradle Kotlin DSL | 105 / 2.7 KB | `namespace=com.mobilefinetuner.sdk` | `Gradle` | Gradle module build ('com.mobilefinetuner.sdk') with 0 internal project deps and 0 library dependencies. |
| `native/mobilefinetuner/android-visualizer/mft-sdk/consumer-rules.pro` | ProGuard | 1 / 46 B | `keep:com.mobilefinetuner.sdk.**` | `R8/ProGuard` | ProGuard/R8 obfuscation & keep rules (1 -keep rules, 0 -dontwarn rules). |
| `native/mobilefinetuner/android-visualizer/mft-sdk/src/androidTest/java/com/mobilefinetuner/sdk/MobileFineTunerDeviceSmokeTest.java` | Java | 50 / 1.8 KB | `class MobileFineTunerDeviceSmokeTest`; fn: `nativeLibraryLoads`, `nativeSelfTestRunsOneTrainingStep`, `concurrentSelfTestsUseSerializedNativeRuntime` | `@Test` `Unit Test` | Java source declaring class MobileFineTunerDeviceSmokeTest. |
| `native/mobilefinetuner/android-visualizer/mft-sdk/src/main/AndroidManifest.xml` | XML | 1 / 72 B | `<manifest>` | `AndroidManifest` | Android manifest declaring 0 permissions, 0 activities, 0 services, 0 receivers, 0 providers. |
| `native/mobilefinetuner/android-visualizer/mft-sdk/src/main/cpp/CMakeLists.txt` | CMake | 34 / 891 B | `project(mobilefinetuner_android_sdk)`, `lib:mobilefinetuner_jni` | `C++17` `CMake` | CMake build configuration for 'mobilefinetuner_android_sdk' (1 target). |
| `native/mobilefinetuner/android-visualizer/mft-sdk/src/main/cpp/mobile_finetuner_jni.cpp` | C++ | 396 / 13.0 KB | `struct NativeSession`; JNI: `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeBuildInfo`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeSelfTest`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeCreate`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeInitLora`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeCreateTrainer`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeTrainStep`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeTrainableTensorCount`, `Java_com_mobilefinetuner_sdk_MobileFineTuner_nativeClose` | `JNI (8 exports)`; includes: 1 (`mobile_finetuner/mobile_finetuner.h`) | Native JNI bridge exporting 8 Java_* entrypoints into the MobileFineTuner C++17 runtime. |
| `native/mobilefinetuner/android-visualizer/mft-sdk/src/main/java/com/mobilefinetuner/sdk/MobileFineTuner.java` | Java | 259 / 8.6 KB | `class MobileFineTuner`, `class LoraConfig`, `class TrainerConfig`, `class TrainStepResult`, `class SelfTestResult`; fn: `buildInfo`, `selfTest`, `open`, `initLora`, `createTrainer`, `trainStep`, `trainableTensorCount`, `close` (+4 more) | `JNI native` | Java-facing Android SDK for MobileFineTuner. |
| `native/mobilefinetuner/android-visualizer/scripts/qa/mobile_device_qa.sh` | Shell | 574 / 15.1 KB | fn: `usage`, `log`, `die`, `warn`, `require_cmd`, `resolve_adb_bin`, `parse_args`, `adb_cmd` (+21 more) | `ADB` | One-click on-device QA runner for MobileFineTuner Visualizer. Build + install APK Launch app and optionally load demo runs |
| `native/mobilefinetuner/android-visualizer/sdk-sample/build.gradle.kts` | Gradle Kotlin DSL | 29 / 564 B | `namespace=com.mobilefinetuner.sdk.sample`, `appId=com.mobilefinetuner.sdk.sample` | `Gradle`; modules: 1 (`:mft-sdk`) | Android application Gradle build ('com.mobilefinetuner.sdk.sample' / 'com.mobilefinetuner.sdk.sample') with 1 internal modules and 0 catalog dependencies. |
| `native/mobilefinetuner/android-visualizer/sdk-sample/src/main/AndroidManifest.xml` | XML | 15 / 552 B | `<manifest>`, `activity:MainActivity` | `AndroidManifest` | Android manifest declaring 0 permissions, 1 activity, 0 services, 0 receivers, 0 providers. |
| `native/mobilefinetuner/android-visualizer/sdk-sample/src/main/java/com/mobilefinetuner/sdk/sample/MainActivity.java` | Java | 60 / 2.0 KB | `class MainActivity` | `JNI native` | Java source declaring class MainActivity. |
| `native/mobilefinetuner/android-visualizer/sdk-sample/src/main/res/values/styles.xml` | XML | 7 / 292 B | `<resources>` | `Android Resources` | Android XML resources containing 1 styles. |
| `native/mobilefinetuner/android-visualizer/settings.gradle.kts` | Gradle Kotlin DSL | 20 / 388 B | - | `Gradle`; modules: 3 (`:app`, `:mft-sdk`, `:sdk-sample`) | Gradle multi-module settings including 3 modules (:app, :mft-sdk, :sdk-sample). |

### native/mobilefinetuner / docs

_22 files · 3,374 LOC · 161.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/docs/ANDROID_SDK.md` | Markdown | 207 / 5.1 KB | `Build`, `Supported ABI`, `Runtime Asset Layout`, `Java API`, `Device Smoke Test`, `Sample App` (+2 more) | - | Android SDK / AAR Packaging — MobileFineTuner ships an Android Library module at: |
| `native/mobilefinetuner/docs/ARCHITECTURE.md` | Markdown | 244 / 9.9 KB | `Design Principles`, `Public Discovery Layer`, `Model Graph Layer`, `Tokenizer Extension Contract`, `Model Extension Contract`, `Why This Is Cleaner Than Per-Directory Hardcoding` (+3 more) | - | MobileFineTuner Architecture — MobileFineTuner uses a PyTorch/Transformers-like asset discovery split, but |
| `native/mobilefinetuner/docs/ENERGY_SCHEDULER.md` | Markdown | 130 / 6.3 KB | `Explicit schedule in the Qwen example`, `Sensor-policy integration for any C++ training loop`, `Tests` | - | Opt-in energy-aware throttling — 'ops::energy::PowerMonitor' suggests idle time between optimizer updates. It is |
| `native/mobilefinetuner/docs/MAC_STABILITY.md` | Markdown | 81 / 4.3 KB | `Native Qwen stability runs on macOS` | - | Native Qwen stability runs on macOS — Build the candidate once. The controller copies that executable into the run |
| `native/mobilefinetuner/docs/MEMORY_OPTIMIZATIONS.md` | Markdown | 156 / 8.2 KB | `Build and validate`, `Model API`, `Existing training CLIs`, `Lower-level contracts` | - | Opt-in memory optimizations — The public Qwen and Gemma C++ models expose three independent switches. All are |
| `native/mobilefinetuner/docs/MEMORY_OPTIMIZATION_VALIDATION.md` | Markdown | 62 / 3.7 KB | `Tested paths`, `Real-weight diagnostic and remaining limitation` | - | Memory feature validation scope — Historical validation snapshot; subsequent architecture/optimization changes and current qualification limits are recorded in [the... |
| `native/mobilefinetuner/docs/MODEL_ASSETS.md` | Markdown | 225 / 6.2 KB | `Recommended Layout`, `Downloading Models`, `Weight File Contract`, `Dataset Layout`, `Validation`, `Runtime Contract` | - | Model And Dataset Assets — MobileFineTuner does not bundle pretrained model weights or benchmark datasets. |
| `native/mobilefinetuner/docs/MODEL_SUPPORT.md` | Markdown | 92 / 5.5 KB | `已覆盖的模型`, `优化能力矩阵`, `其他能力的边界`, `统一能力查询`, `验证证据` | - | 模型与优化支持范围 — 本页描述当前维护的**纯文本 LoRA 训练**接口。模型家族按已实现的架构识别， |
| `native/mobilefinetuner/docs/PUBLIC_API.md` | Markdown | 142 / 7.0 KB | `Stable Auto APIs`, `Opt-in Energy-Aware Throttling`, `Android SDK API`, `Training lifetime and concurrency`, `Capability discovery and managed Qwen loss` | - | MobileFineTuner Public API — MobileFineTuner exposes one supported C++ entrypoint: |
| `native/mobilefinetuner/docs/QWEN_DENSE_SUPPORT.md` | Markdown | 220 / 10.9 KB | `Architecture contract`, `Model-independent LoRA injection within this graph`, `Adapter files and interoperability`, `Example CLI`, `Validation` | - | Qwen text models — The native Qwen decoder supports **Qwen2/Qwen3 dense text and Qwen3.5 hybrid text architectures** |
| `native/mobilefinetuner/docs/quantization/README.md` | Markdown | 270 / 10.4 KB | `Quick start`, `What is and is not quantized`, `Model input and output`, `How the forward works`, `The backward pass`, `Checkpoint format` (+2 more) | - | Q8_0 Quantization for LoRA Fine-Tuning — An opt-in path that stores the **frozen base weights** of 'LoRALinear' as 8-bit |
| `native/mobilefinetuner/docs/quantization/RESULTS.md` | Markdown | 209 / 7.4 KB | `1. Accuracy`, `2. Size`, `3. Speed`, `4. Memory`, `5. Correctness checks`, `6. Reproducing` (+1 more) | - | Q8_0 Quantization — Results — All numbers below were measured on this machine (AMD Ryzen 9 8945HX, x86-64, |
| `native/mobilefinetuner/docs/tensor_iteration_performance.md` | Markdown | 84 / 4.2 KB | `Scope`, `Reproduce`, `Validation boundary` | - | Tensor iteration optimization — - Binary elementwise broadcasting computes aligned source strides once, then |
| `native/mobilefinetuner/docs/validation/ANDROID_20261118.md` | Markdown | 114 / 6.4 KB | `Device and artifacts`, `SDK and executable checks`, `Real Qwen3.5 text execution and snapshot checks`, `Strict adapter diagnostic: not passed`, `Evidence and remaining scope` | - | Initial physical Android validation — 2026-11-18 — For subsequent fixed-point checks and the launched multi-model phone queue, see |
| `native/mobilefinetuner/docs/validation/ANDROID_EXTENDED_20261118.md` | Markdown | 184 / 10.9 KB | `Fixed-point numerical checks: passed`, `Completed native short execution checks`, `Native training acceptance queue: launched, not complete`, `Reproduction and evidence` | - | Extended physical Android validation — 2026-11-18 — This is an incremental record. Queued/running jobs are not completed passes. |
| `native/mobilefinetuner/docs/validation/GEMMA_20261117.md` | Markdown | 73 / 3.8 KB | `Relevant changes`, `Real-weight checks`, `Reproduce` | - | Gemma regression after Qwen/shared-path changes — 2026-11-17 — Historical validation snapshot; subsequent architecture/optimization changes and current qualification limits are rec... |
| `native/mobilefinetuner/docs/validation/MACOS_20261114.md` | Markdown | 172 / 9.1 KB | `Checkout and environment`, `Findings and changes`, `Final checks`, `Reproduction and local evidence`, `Phone handoff` | - | Mac regression — 2026-11-14 — This is the historical regression record before the Qwen adaptation work. |
| `native/mobilefinetuner/docs/validation/OPTIMIZATIONS_20261117.md` | Markdown | 192 / 12.1 KB | `Architecture and correctness changes`, `Small-model acceptance`, `Packaging and integration acceptance`, `Completed real-checkpoint and stability checks — 2026-11-18`, `Reproduce the focused checks` | - | Architecture and optimization integration — 2026-11-17 — For the subsequent combined-profile long runs and Gemma data-reader follow-up, see [the 2026-11-18 record](OPTIMIZED_SOAK_2... |
| `native/mobilefinetuner/docs/validation/OPTIMIZED_SOAK_20261118.md` | Markdown | 132 / 7.8 KB | `Completed Qwen queue`, `Gemma interrupted run and data-reader correction`, `Completed indexed-reader Gemma long runs` | - | Combined-optimization long runs — 2026-11-18 — The execution profile enables streamed attention, activation checkpointing and |
| `native/mobilefinetuner/docs/validation/PR_INTEGRATION_20261117.md` | Markdown | 83 / 5.3 KB | `Corrections made while integrating`, `Acceptance evidence and its limits` | - | PR integration audit — 2026-11-17 — Historical validation snapshot; subsequent architecture/optimization changes and current qualification limits are recorded in [the... |
| `native/mobilefinetuner/docs/validation/QWEN35_20261115.md` | Markdown | 151 / 8.4 KB | `Implemented scope`, `Environment and independent references`, `Numerical checks`, `Official-weight Mac training`, `Regression and packaging`, `Reproduce` | - | Qwen3.5 pure-text validation — 2026-11-15 — Qwen3.5-0.8B pure-text LoRA is implemented locally on top of upstream |
| `native/mobilefinetuner/docs/validation/QWEN_20261115.md` | Markdown | 151 / 8.4 KB | `Result and scope`, `Changes`, `Independent Transformers/PEFT comparisons`, `Real-text training and artifact checks`, `Regression and packaging checks`, `Local evidence and reproduction` | - | Qwen adaptation validation — 2026-11-15 — This is a historical dense-model record. Qwen3.5 was added subsequently; see |

### native/mobilefinetuner / examples/checkpoint_resume

_190 files · 61,138 LOC · 2.96 MB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/checkpoint_resume/.gitattributes` | VCS / Ignore Config | 9 / 601 B | - | - | Git path attributes and line-ending/LFS rules. |
| `native/mobilefinetuner/examples/checkpoint_resume/.gitignore` | VCS / Ignore Config | 23 / 640 B | - | - | Git ignore rules. |
| `native/mobilefinetuner/examples/checkpoint_resume/ANDROID_CONTINUITY.md` | Markdown | 287 / 17.8 KB | `Build and install`, `Use`, `Lifecycle and limits`, `Metrics`, `Validation commands` | - | Android continuity — Independent research app: 'com.mobilefinetuner.continuity', Android 10+ (API 29), |
| `native/mobilefinetuner/examples/checkpoint_resume/CMakeLists.txt` | CMake | 30 / 1.3 KB | `project(mobilefinetuner_checkpoint_resume)`, `exe:mft_qwen_resume`, `exe:mft_gemma_resume`, `lib:mft_owned_process` | `Android NDK` `C++17` `CMake` | CMake build configuration for 'mobilefinetuner_checkpoint_resume' (3 targets). |
| `native/mobilefinetuner/examples/checkpoint_resume/LICENSE` | License / Legal | 203 / 11.1 KB | - | - | Software license text (Apache License). |
| `native/mobilefinetuner/examples/checkpoint_resume/README.md` | Markdown | 181 / 9.9 KB | `What is saved`, `Build`, `Start, suspend, continue`, `Recovery and storage`, `Boundaries`, `Tests and evidence` | - | MobileFineTuner Checkpoint Resume — An opt-in C++ training entry point for Qwen/Gemma LoRA and a standalone Android |
| `native/mobilefinetuner/examples/checkpoint_resume/USER_CONTROLS_VALIDATION.md` | Markdown | 26 / 3.3 KB | `Reproduce the Android controls` | - | User controls: single-emulator release checks — This is the independent continuity entry point, not an upgrade to every historical trainer or SDK API. The scope is same-build CPU..... |
| `native/mobilefinetuner/examples/checkpoint_resume/VM_RELEASE_CHECK.md` | Markdown | 81 / 4.5 KB | `Fixes`, `Reproduce`, `Evidence boundary` | - | Single-emulator Suspend / Resume — Use the [Android guide](ANDROID_CONTINUITY.md) for the APK, input folder, and controls. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/.gitignore` | VCS / Ignore Config | 9 / 110 B | - | - | Git ignore rules. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/README.md` | Markdown | 14 / 891 B | `Android checkpoint and resume example` | - | Android checkpoint and resume example — This standalone arm64 app ('com.mobilefinetuner.continuity', API 29+) starts and |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/build.gradle.kts` | Gradle Kotlin DSL | 106 / 3.5 KB | `namespace=com.mobilefinetuner.visualizer`, `appId=com.mobilefinetuner.continuity` | `Gradle` | Android application Gradle build ('com.mobilefinetuner.continuity' / 'com.mobilefinetuner.visualizer') with 0 internal modules and 0 catalog dependencies. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/proguard-rules.pro` | ProGuard | 1 / 61 B | - | `R8/ProGuard` | ProGuard/R8 shrinking rules (0 -keep, 0 -dontwarn): No custom proguard rules for debug-focused visualizer app.. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/AndroidManifest.xml` | XML | 10 / 563 B | `<manifest>`, `activity:PressureActivity` | `AndroidManifest` | Android manifest declaring 0 permissions, 1 activity, 0 services, 0 receivers, 0 providers. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/ColdStartCheck.kt` | Kotlin | 36 / 1.9 KB | `class ColdStartCheck`; fn: `loadingBudgetFailsOnceAndLongerSliceResumes` | `@Test` `Unit Test` | Explicit opt-in integration test; requires adb-staged full Qwen weights. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/ContinuityTest.kt` | Kotlin | 403 / 22.9 KB | `class ContinuityTest`; fn: `createPairTask`, `resume10AcrossNativeProcesses`, `invalidSamplerFallsBackAndReplaysExactly`, `oneReplayedUpdateCountsEvenAtOldHighWatermark`, `tinyIndividualAndCombinedMemoryModesResumeExactly`, `malformedRowCannotSilentlyShortenTaskDataset`, `resume200AcrossNativeProcesses`, `manualPausePreventsScheduledRun` (+15 more) | `@Test` `Unit Test` | Kotlin source defining class ContinuityTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/CpuContentionPilotTest.kt` | Kotlin | 114 / 5.8 KB | `class CpuContentionPilotTest`; fn: `pinnedTrainerAloneThenWithTwoBoundedCompetitors`, `healthy`, `measure` | `@Test` `Unit Test` | Kotlin source defining class CpuContentionPilotTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/CpuGuardSwitchTest.kt` | Kotlin | 56 / 2.4 KB | `class CpuGuardSwitchTest`; fn: `runtimeSwitchSurvivesRelaunchWithoutEditingTheExperiment`, `open` | `@Test` `Unit Test` | Kotlin source defining class CpuGuardSwitchTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/ExplicitFixture.kt` | Kotlin | 12 / 589 B | fn: `requireExplicitFixture` | `Unit Test` | These routines need staged assets or an external lifecycle driver. Never schedule a boot task as a side effect of ordinary instrumentation discovery. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/FocusControlsUiTest.kt` | Kotlin | 38 / 1.9 KB | `class FocusControlsUiTest`; fn: `focusRequiresConfirmationAndDoesNotRestartWhenEnded` | `@Test` `Unit Test` | Kotlin source defining class FocusControlsUiTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/FullProfileCheck.kt` | Kotlin | 58 / 3.1 KB | `class FullProfileCheck`; fn: `fullProfileCompletesAcrossFiniteSlices`, `execute` | `@Test` `Unit Test` | Explicit opt-in full-model Runner test; staging is not a system-picker test. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/GenerationSchedulingTest.kt` | Kotlin | 85 / 4.2 KB | `class GenerationSchedulingTest`; fn: `clean`, `delayedActivityMutationsCannotReplaceOrCancelNewAutomaticWorker`, `pauseInvalidatesQueuedResumeAndSameGenerationDispatch`, `staleAndUnversionedWorkersExitWithoutAdoptingCurrentGeneration` | `@Test` `Unit Test` | Kotlin source defining class GenerationSchedulingTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/LaunchLeaseRaceTest.kt` | Kotlin | 148 / 6.8 KB | `class LaunchLeaseRaceTest`; fn: `cleanup`, `deniedFinalCheckNeverOpensRunOrLaunches`, `denied`, `pauseThatLosesLaunchWritesFreshMarker`, `idleStatusProbeCannotRejectOwnerOrMakeStartFail`, `pauseBetweenProcessStartAndNativeResumeIsNotConsumedAsStale`, `launch`, `finished` | `@Test` `Unit Test` | Kotlin source defining class LaunchLeaseRaceTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/MemoryHoldStateTest.kt` | Kotlin | 67 / 3.2 KB | `class MemoryHoldStateTest`; fn: `oldPressureCannotCancelNewerStartOrOverrideManualPause`, `pressureIsNotANewerUserIntentAndCannotRescheduleAnOldJob`, `partialFirstAttemptUnderHoldDoesNotPromiseExactResume`, `pressureHoldSurvivesNewControllerAndRetriesOnlyOnExplicitAdmission` | `@Test` `Unit Test` | Kotlin source defining class MemoryHoldStateTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/NativeCheckpointRecoveryTest.kt` | Kotlin | 146 / 7.1 KB | `class NativeCheckpointRecoveryTest`; fn: `onlyInvalidGenerationPermitsNonDestructiveNewTaskAfterNativeVerdict`, `unreadableCurrentWithValidPreviousDoesNotFallback`, `unreadableSoleGenerationDoesNotAuthorizeReset`, `bothInvalidPermitOnlyNonDestructiveNewTaskAndStaleFailureCannotReauthorize`, `invalidCurrentResumesTheRecordedPredecessor`, `temporarilyUnavailableCandidateFilesDoNotAuthorizeReset` | `@Test` `Unit Test` | Kotlin source defining class NativeCheckpointRecoveryTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/NativeOwnedProcessTest.kt` | Kotlin | 116 / 5.2 KB | `class NativeOwnedProcessTest`; fn: `cleanup`, `naturalExitIsCachedAndExecUsesLiteralArgumentsAndManagedEnvironment`, `concurrentExitWaitAndReleaseObserveOneTerminalStatus`, `childBlockedBeforeExecDoesNotHoldFocusOrTaskGate`, `stoppedChildCanBeReleasedWithoutAResumeSignal`, `stopped` | `@Test` `Unit Test` | Kotlin source defining class NativeOwnedProcessTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/PressureActivity.java` | Java | 84 / 3.2 KB | `class PressureActivity` | `Unit Test` | Framework-only: this component runs in the standalone test APK, outside instrumentation. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/PressureContinuityTest.kt` | Kotlin | 269 / 13.7 KB | `class PressureContinuityTest`, `class Pressure`; fn: `grow`, `close`, `realPressureThenManualResumeMatchesBaseline`, `realPressureThenRaggedResumeMatchesSameSchedule`, `task` | `@Test` `Unit Test` | Kotlin source defining class PressureContinuityTest, class Pressure. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/PretrainedParityCheck.kt` | Kotlin | 65 / 4.0 KB | `class PretrainedParityCheck`; fn: `fullQwen10Equals4Plus6`, `create`, `state`, `updates` | `@Test` `Unit Test` | Explicit opt-in: uses full Qwen assets staged by android_cold_start.py. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/RebootSetup.kt` | Kotlin | 20 / 840 B | `class RebootSetup`; fn: `prepare` | `@Test` `Unit Test` | Executed explicitly by tests/android_reboot.py, not named *Test in the regular suite. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/SpecAdmissionTest.kt` | Kotlin | 50 / 2.3 KB | `class SpecAdmissionTest`; fn: `rejectsWrongIntegerTypesFractionsAndOverflow`, `rejectsWrongBooleanAndLearningRateTypes`, `acceptsAbsentOptionsAndGenuineBooleansWithoutRewritingSpec` | `@Test` `Unit Test` | Kotlin source defining class SpecAdmissionTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/TaskFlowTest.kt` | Kotlin | 225 / 12.4 KB | `class TaskFlowTest`; fn: `pauseSupersedesAnAlreadyIssuedButNotAdmittedStart`, `stopObservedBeforeExplicitResumeCannotDisableNewGeneration`, `lastSelectionSurvivesStoreRecreationAndMissingTask`, `repeatedSuspendPollsDoNotRewriteMarkerButRestoreConsumedMarker`, `exportAfterKilledShardSessionSkipsCacheButRetainsState`, `waitingPauseUsesControlNotStaleHistory`, `anotherTasksLeaseDoesNotMakeStaleRunningLive`, `metadataFallbackDoesNotTreatBareLatestAsCheckpoint` (+5 more) | `@Test` `Unit Test` | Kotlin source defining class TaskFlowTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/UiContinuityTest.kt` | Kotlin | 476 / 27.6 KB | `class UiContinuityTest`; fn: `allowNotificationsForUiTests`, `smallerPhysicalBatchSurvivesPressureHoldAndUiRelaunch`, `invalidPhysicalBatchRequestsLeaveAdmissionUntouched`, `rejected`, `rotatingDuringManualAdmissionStillStartsOnce`, `actualUiHandsOffToWorker`, `actualUiSurvivesForegroundProcessDeathWithoutResumeClick`, `actualNotificationPauseDisablesAutomaticContinuation` (+11 more) | `@Test` `Unit Test` | Kotlin source defining class UiContinuityTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/androidTest/java/com/mobilefinetuner/visualizer/continuity/UserStopTest.kt` | Kotlin | 122 / 6.2 KB | `class UserStopTest`; fn: `focusDisarmsAllQueuedWorkEvenAfterExpiryOrEarlyEnd`, `focusReanchorsOnceOnNewBoot`, `releaseNowReplaysCommittedStateExactly`, `focusReleasesLiveChildAndRequiresManualResume` | `@Test` `Unit Test` | Kotlin source defining class UserStopTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/AndroidManifest.xml` | XML | 37 / 1.8 KB | `<manifest>`, `activity:TrainingActivity`, `activity:MainActivity`, `service:TrainingService`, `receiver:TrainingBootReceiver` | `AndroidManifest` | Android manifest declaring 5 permissions, 2 activities, 1 service, 1 receiver, 0 providers. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/assets/licenses/jetbrainsmono-OFL.txt` | Plain Text | 93 / 4.3 KB | - | - | Plain Text — Copyright 2020 The JetBrains Mono Project Authors (https://github.com/JetBrains/JetBrainsMono) |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/assets/licenses/spacegrotesk-OFL.txt` | Plain Text | 93 / 4.3 KB | - | - | Plain Text — Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk) |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/cpp/native_owned_process.cpp` | C++ | 161 / 6.3 KB | `struct Strings`, `struct Entry`, `struct sigaction`; JNI: `Java_com_mobilefinetuner_visualizer_continuity_NativeOwnedProcess_nativeSpawn`, `Java_com_mobilefinetuner_visualizer_continuity_NativeOwnedProcess_nativeCollect` | `JNI (2 exports)` | Native JNI bridge exporting 2 Java_* entrypoints into the MobileFineTuner C++17 runtime. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/MainActivity.kt` | Kotlin | 25 / 841 B | `class MainActivity`; fn: `onCreate` | - | Kotlin source defining class MainActivity. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/ChildScheduler.kt` | Kotlin | 54 / 2.4 KB | `class ChildScheduler`; fn: `read` | - | Created immediately before launch, under the execution lease. Never enumerates system PIDs. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/CpuContentionGuard.kt` | Kotlin | 51 / 1.9 KB | `data class SchedulerTimes`, `class CpuContentionGuard`; fn: `poll`, `observe` | - | Leader-only run-queue delay. Sleeping (including I/O) is not runnable waiting. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/FocusWindow.kt` | Kotlin | 60 / 2.9 KB | `class FocusWindow`, `data class Gate`; fn: `permits`, `withGate`, `start`, `end` | - | App-wide: the epoch also disarms already queued starts after the hour expires. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/GenerationWorkGate.kt` | Kotlin | 23 / 983 B | `data class WorkPolicy`, `object GenerationWorkGate`; fn: `apply` | - | Kotlin source defining data class WorkPolicy, object GenerationWorkGate. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/MemoryGuard.kt` | Kotlin | 28 / 1.1 KB | `class MemoryGuard`; fn: `beforeStart`, `duringTraining` | - | All sizes are MiB. The entry margin avoids restarting right at the yield threshold. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/NativeOwnedProcess.kt` | Kotlin | 61 / 2.8 KB | `class NativeOwnedProcess`; fn: `exitValue`, `terminate`, `waitFor`, `prepare` | `JNI external` | The runner is the sole waiter. No Java Process object/reaper is created for this child. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/TaskStore.kt` | Kotlin | 539 / 30.6 KB | `class TaskStore`; fn: `task`, `list`, `spec`, `lastSelected`, `rememberSelected`, `control`, `canRetryInBackground`, `updateControl` (+34 more) | - | Kotlin source defining class TaskStore. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/TrainingActivity.kt` | Kotlin | 354 / 24.0 KB | `class TrainingActivity`, `data class RuntimeControls`; fn: `onNewIntent`, `onCreate` | - | Kotlin source defining class TrainingActivity, data class RuntimeControls. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/TrainingRunner.kt` | Kotlin | 230 / 14.9 KB | `data class Resources`, `class TrainingRunner`, `enum class Outcome`; fn: `nonMemoryBlock`, `read`, `executionBudgetMs`, `wakeBudgetMs`, `exhaustedWithoutProgress`, `sessionStartUpdate`, `errorTail`, `run` | - | Kotlin source defining data class Resources, class TrainingRunner, enum class Outcome. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/continuity/TrainingService.kt` | Kotlin | 210 / 10.8 KB | `class TrainingBootReceiver`, `object Scheduling`, `class TrainingWorker`, `class TrainingService`; fn: `onReceive`, `tag`, `schedule`, `cancel`, `doWork`, `handoffExpired`, `openTaskIntent`, `onBind` (+2 more) | - | Kotlin source defining class TrainingBootReceiver, object Scheduling, class TrainingWorker. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/data/TrainingLogParser.kt` | Kotlin | 281 / 9.9 KB | `object TrainingLogParser`, `data class ParsedTrainLog`, `data class MutableMetric`; fn: `toImmutable`, `parseTrainLog`, `parseRssCsv`, `parseMetricsNdjson` | - | Kotlin source defining object TrainingLogParser, data class ParsedTrainLog, data class MutableMetric. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/model/TrainingModels.kt` | Kotlin | 92 / 1.9 KB | `enum class RunStatus`, `enum class EventType`, `enum class DashboardTab`, `data class StepMetric`, `data class RssPoint`, `data class RunEvent`, `data class RunSummary`, `data class RunSnapshot`, `data class RunHandle`, `data class DashboardUiState` | - | Kotlin source defining enum class RunStatus, enum class EventType, enum class DashboardTab. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/DashboardScreen.kt` | Kotlin | 1,068 / 45.1 KB | fn: `DashboardScreen` | `@Composable` | Kotlin module providing top-level functions (DashboardScreen). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/InteractiveSeriesChart.kt` | Kotlin | 464 / 19.2 KB | `data class LineSeries`; fn: `InteractiveMetricLineChart`, `InteractiveComparisonChart`, `point` | `@Composable` | Kotlin source defining data class LineSeries. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MemoryWaterfallChart.kt` | Kotlin | 473 / 19.2 KB | `data class DynamicPhase`; fn: `MemoryWaterfallChart` | `@Composable` | Kotlin source defining data class DynamicPhase. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MetricCard.kt` | Kotlin | 165 / 6.1 KB | fn: `MetricCard` | `@Composable` | Kotlin module providing top-level functions (MetricCard). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/MetricLineChart.kt` | Kotlin | 179 / 6.1 KB | fn: `MetricLineChart`, `point` | `@Composable` | Kotlin module providing top-level functions (MetricLineChart, point). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/StatusPill.kt` | Kotlin | 48 / 1.7 KB | fn: `StatusPill` | `@Composable` | Kotlin module providing top-level functions (StatusPill). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/components/TerminalLogView.kt` | Kotlin | 228 / 9.5 KB | `data class LogChip`; fn: `TerminalLogView` | `@Composable` | Kotlin source defining data class LogChip. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Color.kt` | Kotlin | 48 / 2.9 KB | - | - | ── iOS System Backgrounds ───────────────────────────────────────────────────── |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Theme.kt` | Kotlin | 73 / 3.3 KB | fn: `MobileFineTunerVisualizerTheme` | `@Composable` | ── iOS-inspired light color scheme (default) ───────────────────────────────── |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/ui/theme/Type.kt` | Kotlin | 58 / 1.7 KB | - | - | Kotlin file ('Type.kt'). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/java/com/mobilefinetuner/visualizer/viewmodel/ExperimentViewModel.kt` | Kotlin | 402 / 14.7 KB | `class ExperimentViewModel`; fn: `selectTab`, `onDirectoryPicked`, `refreshNow`, `enableDemoMode`, `selectRun`, `walk` | `Coroutines` | Kotlin source defining class ExperimentViewModel. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/drawable/ic_launcher_background.xml` | XML | 8 / 296 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/drawable/ic_launcher_foreground.xml` | XML | 27 / 904 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/drawable/ic_launcher_monochrome.xml` | XML | 19 / 678 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/font/jetbrains_mono_regular.ttf` | Font Asset | 263.9 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/font/space_grotesk_regular.ttf` | Font Asset | 133.5 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/font/space_grotesk_semibold.ttf` | Font Asset | 133.5 KB | - | `Binary / Asset` | TrueType/OpenType typography font file. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/values/strings.xml` | XML | 3 / 77 B | `<resources>` | `Android Resources` | Android XML resources containing 1 strings. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/main/res/values/themes.xml` | XML | 6 / 275 B | `<resources>` | `Android Resources` | Android XML resources containing 1 styles. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/java/com/mobilefinetuner/visualizer/continuity/CpuContentionGuardTest.kt` | Kotlin | 50 / 1.6 KB | `class CpuContentionGuardTest`; fn: `utilizationSleepingAndBurstsAreNotContention`, `requiresThreeSecondsAndUsesLowerContinuationThreshold`, `missingRegressedOrStaleSamplesDiscardHistory` | `@Test` `Unit Test` | Kotlin source defining class CpuContentionGuardTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/java/com/mobilefinetuner/visualizer/continuity/GenerationWorkGateTest.kt` | Kotlin | 58 / 2.5 KB | `class GenerationWorkGateTest`; fn: `inFlightCancelCompletesBeforeNewEnqueueWithoutBlockingControl`, `read`, `sameGenerationPolicyIsRecheckedAfterPause` | `@Test` `Unit Test` | Kotlin source defining class GenerationWorkGateTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/java/com/mobilefinetuner/visualizer/continuity/ResourcePolicyTest.kt` | Kotlin | 73 / 4.1 KB | `class ResourcePolicyTest`; fn: `permitsHealthy`, `rejectsUnplugged`, `allowsExplicitBatteryMode`, `rejectsLowOrUnknownBattery`, `rejectsThermal`, `rejectsMemory`, `rejectsDisk`, `lowMemoryAndHardFloorYieldImmediately` (+8 more) | `@Test` `Unit Test` | Kotlin source defining class ResourcePolicyTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/java/com/mobilefinetuner/visualizer/data/TrainingLogParserTest.kt` | Kotlin | 120 / 4.5 KB | `class TrainingLogParserTest`; fn: `parseGpt2TrainLog_extractsMetricsAndSummary`, `parseGemmaTrainLog_extractsStepFormat`, `parseRssCsv_extractsPoints`, `parseMetricsNdjson_extractsMetrics`, `parseRealGpt2Log_sampleFileMatchesExpectedTailStep`, `parseRealGemmaLog_sampleFileMatchesExpectedTailStep`, `parseRealRssCsv_sampleFileParsesManyPoints` | `@Test` `Unit Test` | Kotlin source defining class TrainingLogParserTest. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/resources/samples/gemma_train.log` | Log File | 56 / 2.7 KB | - | - | Log File — ========== Gemma LoRA 微调 ========== |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/resources/samples/gpt2_train.log` | Log File | 152 / 6.3 KB | - | - | Log File — ========== GPT-2 LoRA Finetune (专业版) ========== |
| `native/mobilefinetuner/examples/checkpoint_resume/android/app/src/test/resources/samples/rss.csv` | Text / Config | 220 / 5.1 KB | - | - | Text / Config — tick,rss_kb,rss_mb,timestamp |
| `native/mobilefinetuner/examples/checkpoint_resume/android/build.gradle.kts` | Gradle Kotlin DSL | 4 / 142 B | - | `Gradle` | Gradle Kotlin DSL build script with 0 internal module links and 0 library declarations. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/gradle.properties` | Properties | 5 / 177 B | - | - | Key-value properties configuration (5 lines). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/gradle/wrapper/gradle-wrapper.jar` | JAR Archive (.jar) | 45.1 KB | - | `Binary / Asset` `JVM Archive` | Gradle Wrapper bootstrapper JAR archive. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/gradle/wrapper/gradle-wrapper.properties` | Properties | 7 / 250 B | - | - | Key-value properties configuration (7 lines). |
| `native/mobilefinetuner/examples/checkpoint_resume/android/gradlew` | Shell | 248 / 8.4 KB | fn: `warn`, `die` | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/gradlew.bat` | Batch Script | 93 / 2.8 KB | - | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/lint.xml` | XML | 7 / 229 B | `<lint>` | - | XML document with root '&lt;lint&gt;'. |
| `native/mobilefinetuner/examples/checkpoint_resume/android/settings.gradle.kts` | Gradle Kotlin DSL | 18 / 345 B | - | `Gradle`; modules: 1 (`:app`) | Gradle multi-module settings including 1 modules (:app). |
| `native/mobilefinetuner/examples/checkpoint_resume/gemma_3_270m_lora_finetune/src/benchmark_memory.cpp` | C++ | 1,072 / 54.5 KB | `struct CliOptions`, `struct FixedBatch`, `struct NoGradGuard`; fn: `main` | `Executable Entrypoint`; includes: 16 (`../../qwen_lora_finetune/src/measurement.h`, `../../qwen_lora_finetune/src/microbatch.h`, `../../qwen_lora_finetune/src/resume_helpers.h`) | C++ defining struct CliOptions, struct FixedBatch, struct NoGradGuard. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/CMakeLists.txt` | CMake | 88 / 3.4 KB | `lib:operators`, `exe:test_${name}` | `CMake` | CMake native build script declaring 2 targets. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/autograd_engine.cpp` | C++ | 416 / 13.4 KB | `struct StageRssRecorder`, `struct BackwardRssScope` | includes: 3 (`autograd_engine.h`, `memory_manager.h`, `ops.h`) | C++ defining struct StageRssRecorder, struct BackwardRssScope. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/autograd_engine.h` | C/C++ Header | 174 / 5.5 KB | `class Edge`, `class Node`, `class Engine`, `struct EngineState` | includes: 2 (`backward_functions.h`, `tensor.h`) | C/C++ Header defining class Edge, class Node, class Engine. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/backward_functions.cpp` | C++ | 1,434 / 53.4 KB | - | includes: 3 (`autograd_engine.h`, `backward_functions.h`, `ops.h`) | C++ file ('backward_functions.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/backward_functions.h` | C/C++ Header | 531 / 15.7 KB | `class BackwardFunction`, `class AddBackward`, `class MulBackward`, `class SubBackward`, `class MatmulBackward`, `class ReluBackward`, `class GeluBackward`, `class SigmoidBackward`, `class TanhBackward`, `class SiLUBackward` (+38 more) | includes: 1 (`tensor.h`) | C/C++ Header defining class BackwardFunction, class AddBackward, class MulBackward. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/checkpoint.cpp` | C++ | 199 / 6.6 KB | `struct ProcessIO`, `class CheckpointBackward` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `checkpoint.h`) | C++ defining struct ProcessIO, class CheckpointBackward. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/checkpoint.h` | C/C++ Header | 46 / 1.3 KB | `struct CheckpointProfileEvent` | includes: 1 (`tensor.h`) | C/C++ Header defining struct CheckpointProfileEvent. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/device.h` | C/C++ Header | 1 / 50 B | - | - | C/C++ Header file ('device.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/dtype.h` | C/C++ Header | 62 / 1.7 KB | `enum class DType`, `struct DTypeUtils` | - | C/C++ Header defining enum class DType, struct DTypeUtils. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/lm_loss.cpp` | C++ | 212 / 8.5 KB | `class LMCrossEntropyBackward` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `lm_loss.h`) | C++ defining class LMCrossEntropyBackward. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/lm_loss.h` | C/C++ Header | 44 / 1.1 KB | - | includes: 1 (`tensor.h`) | C/C++ Header file ('lm_loss.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/logger.cpp` | C++ | 1 / 52 B | - | - | C++ file ('logger.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/logger.h` | C/C++ Header | 226 / 7.6 KB | `enum class LogLevel`, `class Logger`, `class MetricsLogger`, `class LogManager` | - | C/C++ Header defining enum class LogLevel, class Logger, class MetricsLogger. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/memory_efficient_attention.cpp` | C++ | 380 / 15.6 KB | `class MemoryEfficientAttentionBackwardFn` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `memory_efficient_attention.h`) | C++ defining class MemoryEfficientAttentionBackwardFn. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/memory_efficient_attention.h` | C/C++ Header | 81 / 2.7 KB | `struct MemoryEfficientAttentionConfig` | includes: 1 (`tensor.h`) | C/C++ Header defining struct MemoryEfficientAttentionConfig. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/memory_manager.cpp` | C++ | 425 / 13.3 KB | - | includes: 3 (`logger.h`, `memory_manager.h`, `tensor.h`) | C++ file ('memory_manager.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/memory_manager.h` | C/C++ Header | 198 / 5.2 KB | `struct MemoryBlock`, `class MemoryPool`, `class TensorCache`, `class MemoryManager`, `class MemoryGuard`, `class MemoryMonitor` | - | C/C++ Header defining struct MemoryBlock, class MemoryPool, class TensorCache. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/ops.cpp` | C++ | 3,230 / 120.1 KB | - | includes: 3 (`autograd_engine.h`, `backward_functions.h`, `ops.h`) | C++ file ('ops.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/ops.h` | C/C++ Header | 203 / 10.4 KB | - | includes: 1 (`tensor.h`) | C/C++ Header file ('ops.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/phase_probe.cpp` | C++ | 98 / 3.8 KB | - | includes: 1 (`phase_probe.h`) | C++ file ('phase_probe.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/phase_probe.h` | C/C++ Header | 32 / 814 B | `struct IoCounts`, `class PhaseProbe` | includes: 1 (`../../third_party/nlohmann/json.hpp`) | C/C++ Header defining struct IoCounts, class PhaseProbe. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/step_arena.cpp` | C++ | 17 / 309 B | - | includes: 1 (`step_arena.h`) | C++ file ('step_arena.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/step_arena.h` | C/C++ Header | 78 / 1.9 KB | `class StepArena` | - | C/C++ Header defining class StepArena. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/tensor.cpp` | C++ | 919 / 29.6 KB | - | includes: 6 (`../memory/arena_allocator.h`, `autograd_engine.h`, `backward_functions.h`) | C++ file ('tensor.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/tensor.h` | C/C++ Header | 293 / 10.6 KB | `class TensorError`, `class Tensor` | includes: 2 (`device.h`, `dtype.h`) | C/C++ Header defining class TensorError, class Tensor. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/tokenizer_hf.cpp` | C++ | 64 / 1.5 KB | - | includes: 1 (`tokenizer_hf.h`) | C++ file ('tokenizer_hf.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/tokenizer_hf.h` | C/C++ Header | 38 / 833 B | `class HFTokenizer` | - | HuggingFace tokenizers (C++ binding) wrapper |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/training_session.cpp` | C++ | 462 / 28.0 KB | `struct InvalidGeneration`, `struct Fd` | includes: 1 (`training_session.h`) | C++ defining struct InvalidGeneration, struct Fd. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/training_session.h` | C/C++ Header | 97 / 4.0 KB | `struct CheckpointsExhausted`, `struct RestoredState`, `class TrainingSession`, `struct Invocation` | includes: 3 (`../../third_party/nlohmann/json.hpp`, `../optim/adam.h`, `phase_probe.h`) | C/C++ Header defining struct CheckpointsExhausted, struct RestoredState, class TrainingSession. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/utils.cpp` | C++ | 389 / 10.2 KB | `class ThreadPool` | includes: 1 (`utils.h`) | C++ defining class ThreadPool. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/core/utils.h` | C/C++ Header | 1 / 49 B | - | - | C/C++ Header file ('utils.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/data/mmlu_dataset.cpp` | C++ | 500 / 16.8 KB | - | includes: 2 (`../../third_party/nlohmann/json.hpp`, `mmlu_dataset.h`) | C++ file ('mmlu_dataset.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/data/mmlu_dataset.h` | C/C++ Header | 167 / 4.6 KB | `struct MMLUConfig`, `struct MMLUSample`, `struct MMLUBatch`, `class MMLUDataset` | includes: 2 (`../core/tensor.h`, `../core/tokenizer_hf.h`) | C/C++ Header defining struct MMLUConfig, struct MMLUSample, struct MMLUBatch. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/data/wikitext2_dataset.cpp` | C++ | 915 / 34.4 KB | - | includes: 2 (`../../third_party/nlohmann/json.hpp`, `wikitext2_dataset.h`) | C++ file ('wikitext2_dataset.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/data/wikitext2_dataset.h` | C/C++ Header | 176 / 5.9 KB | `struct WT2Config`, `enum class Split`, `struct Batch`, `class WikiText2Dataset`, `struct PretokenizedSplit`, `struct PretokenizedMeta` | includes: 2 (`../core/tensor.h`, `../core/tokenizer_hf.h`) | C/C++ Header defining struct WT2Config, enum class Split, struct Batch. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/gemma_lora_injector.cpp` | C++ | 391 / 14.7 KB | `struct LinearRef`, `struct SliceData` | includes: 2 (`gemma_lora_injector.h`, `safetensors_loader.h`) | C++ defining struct LinearRef, struct SliceData. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/gemma_lora_injector.h` | C/C++ Header | 1 / 64 B | - | - | C/C++ Header file ('gemma_lora_injector.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/gemma_model.cpp` | C++ | 1,244 / 54.8 KB | `struct StageRssRecorder`, `enum class DumpDType` | includes: 6 (`../core/autograd_engine.h`, `../core/checkpoint.h`, `../core/memory_efficient_attention.h`) | C++ defining struct StageRssRecorder, enum class DumpDType. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/gemma_model.h` | C/C++ Header | 202 / 7.3 KB | `struct GemmaTextConfig`, `struct GemmaBlockWeights`, `struct EmbeddingDumpRequest`, `class GemmaModel`, `struct DebugConfig`, `struct RotaryCache` | includes: 3 (`../../opt_ops/sharding/parameter_sharder.h`, `../core/tensor.h`, `../nn/lora_linear.h`) | C/C++ Header defining struct GemmaTextConfig, struct GemmaBlockWeights, struct EmbeddingDumpRequest. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/qwen_lora_saver.cpp` | C++ | 230 / 7.6 KB | `struct SliceData` | includes: 2 (`qwen_lora_saver.h`, `safetensors_loader.h`) | C++ defining struct SliceData. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/qwen_lora_saver.h` | C/C++ Header | 29 / 688 B | `struct QwenLoraMetadata`, `class QwenLoraSaver` | includes: 1 (`qwen_model.h`) | C/C++ Header defining struct QwenLoraMetadata, class QwenLoraSaver. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/qwen_model.cpp` | C++ | 555 / 24.0 KB | - | includes: 6 (`../core/autograd_engine.h`, `../core/checkpoint.h`, `../core/memory_efficient_attention.h`) | C++ file ('qwen_model.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/qwen_model.h` | C/C++ Header | 115 / 3.9 KB | `struct QwenConfig`, `struct QwenBlock`, `class QwenModel` | includes: 3 (`../../opt_ops/sharding/parameter_sharder.h`, `../core/tensor.h`, `../nn/lora_linear.h`) | C/C++ Header defining struct QwenConfig, struct QwenBlock, class QwenModel. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/safetensors_loader.cpp` | C++ | 461 / 18.5 KB | - | includes: 2 (`../core/ops.h`, `safetensors_loader.h`) | C++ file ('safetensors_loader.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/graph/safetensors_loader.h` | C/C++ Header | 135 / 3.8 KB | `struct SafeTensorInfo`, `struct SafeTensorsLoadOptions`, `class SafeTensorsReader`, `class GPT2KeyMapper`, `class GemmaKeyMapper`, `class QwenKeyMapper` | includes: 1 (`../core/tensor.h`) | C/C++ Header defining struct SafeTensorInfo, struct SafeTensorsLoadOptions, class SafeTensorsReader. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/memory/arena_allocator.h` | C/C++ Header | 167 / 3.9 KB | `class StepScratchArena`, `class StaticWeightArena`, `struct WeightBlock`, `class DirectLargeAllocator`, `struct LargeBlock`, `class ArenaManager`, `class StepArenaGuard` | - | C/C++ Header defining class StepScratchArena, class StaticWeightArena, struct WeightBlock. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/nn/lora_linear.cpp` | C++ | 200 / 6.7 KB | - | includes: 2 (`../core/ops.h`, `lora_linear.h`) | C++ file ('lora_linear.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/nn/lora_linear.h` | C/C++ Header | 99 / 2.9 KB | `struct LoRASlice`, `class LoRALinear` | includes: 1 (`../core/tensor.h`) | C/C++ Header defining struct LoRASlice, class LoRALinear. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/adam.cpp` | C++ | 440 / 19.3 KB | - | includes: 3 (`../core/logger.h`, `../memory/arena_allocator.h`, `adam.h`) | C++ file ('adam.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/adam.h` | C/C++ Header | 156 / 5.1 KB | `struct AdamSnapshot`, `struct AdamConfig`, `struct AdamWConfig`, `struct AdamState`, `class Adam`, `class AdamW` | includes: 2 (`../../third_party/nlohmann/json.hpp`, `optimizer.h`) | &lt; First moment decay rate (default: 0.9) |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/adamw.h` | C/C++ Header | 8 / 137 B | - | includes: 1 (`adam.h`) | C/C++ Header file ('adamw.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/gradient_accumulator.h` | C/C++ Header | 56 / 2.1 KB | `class GradientAccumulator` | includes: 2 (`../core/tensor.h`, `../data/wikitext2_dataset.h`) | C/C++ Header defining class GradientAccumulator. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/optimizer.cpp` | C++ | 1 / 56 B | - | - | C++ file ('optimizer.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/optimizer.h` | C/C++ Header | 1 / 54 B | - | - | C/C++ Header file ('optimizer.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/test_phase_probe.cpp` | C++ | 45 / 2.2 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../core/phase_probe.h`, `../core/training_session.h`) | C++ file ('test_phase_probe.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/test_resume_process.cpp` | C++ | 294 / 15.1 KB | `struct Options`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 6 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `../core/ops.h`) | Fresh-process worker for tests/test_resume_process.py. Uses the real tiny Qwen forward/backward path and TrainingSession; no pretrained assets are required. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/test_resume_states.cpp` | C++ | 410 / 20.2 KB | `struct Fixtures`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`../data/mmlu_dataset.h`, `../data/wikitext2_dataset.h`, `adam.h`) | Standalone regression: link this file against operators after core integration. No model, tokenizer download, network, or external dataset is required. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/finetune_ops/optim/test_training_session.cpp` | C++ | 203 / 12.5 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`../core/training_session.h`) | C++ file ('test_training_session.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/opt_ops/sharding/parameter_sharder.cpp` | C++ | 366 / 13.8 KB | - | includes: 1 (`parameter_sharder.h`) | C++ file ('parameter_sharder.cpp'). |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/opt_ops/sharding/parameter_sharder.h` | C/C++ Header | 127 / 4.5 KB | `struct ShardConfig`, `enum class ShardState`, `struct ShardEntry`, `struct ShardStats`, `class ParameterSharder` | includes: 1 (`../../finetune_ops/core/tensor.h`) | C/C++ Header defining struct ShardConfig, enum class ShardState, struct ShardEntry. |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/third_party/nlohmann/LICENSE.MIT` | License / Legal | 21 / 1.1 KB | - | - | License / Legal — MIT License |
| `native/mobilefinetuner/examples/checkpoint_resume/operators/third_party/nlohmann/json.hpp` | C/C++ Header | 25,526 / 931.1 KB | `struct make_void`, `struct nonesuch`, `struct detector`, `struct is_detected_lazy`, `enum class value_t`, `struct position_t`, `struct integer_sequence`, `struct Extend`, `struct Gen`, `struct priority_tag` (+120 more); fn: `main` | `Executable Entrypoint` | \ Note on documentation: The source files contain links to the online * documentation of the public API at https://json.nlohmann.me. This URL * |
| `native/mobilefinetuner/examples/checkpoint_resume/qwen_lora_finetune/src/main.cpp` | C++ | 1,054 / 53.0 KB | `struct CliOptions`, `struct FixedBatch`, `struct NoGradGuard`; fn: `main` | `Executable Entrypoint`; includes: 16 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/checkpoint.h`, `finetune_ops/core/lm_loss.h`) | C++ defining struct CliOptions, struct FixedBatch, struct NoGradGuard. |
| `native/mobilefinetuner/examples/checkpoint_resume/qwen_lora_finetune/src/measurement.h` | C/C++ Header | 46 / 1.3 KB | `struct Usage` | - | C/C++ Header defining struct Usage. |
| `native/mobilefinetuner/examples/checkpoint_resume/qwen_lora_finetune/src/microbatch.h` | C/C++ Header | 36 / 1.3 KB | - | includes: 2 (`finetune_ops/core/lm_loss.h`, `finetune_ops/optim/gradient_accumulator.h`) | C/C++ Header file ('microbatch.h'). |
| `native/mobilefinetuner/examples/checkpoint_resume/qwen_lora_finetune/src/resume_helpers.h` | C/C++ Header | 288 / 13.9 KB | `struct TrainerState` | includes: 3 (`finetune_ops/core/training_session.h`, `finetune_ops/data/wikitext2_dataset.h`, `finetune_ops/nn/lora_linear.h`) | C/C++ Header defining struct TrainerState. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_cold_start.py` | Python | 47 / 2.4 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | Explicit full-model load-budget regression on a test emulator, not an accuracy benchmark. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_full_profile.py` | Python | 127 / 7.1 KB | fn: `validate_records`, `main` | `CLI Entrypoint` `CLI Tool` | Stage and execute the opt-in full Qwen Runner test on a disposable emulator. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_microbatch_demo.py` | Python | 122 / 6.6 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | 50-update native Android demo, using the packaged (random, tiny) Qwen fixture. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_model_pair.py` | Python | 67 / 3.5 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | One controlled native-only Android training pair; keep all attempts on failure. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_native_probe.py` | Python | 143 / 7.1 KB | fn: `probe_metadata`, `collect_evidence`, `observed_state`, `outcome_matches`, `main` | `CLI Entrypoint` `CLI Tool` | Bounded native-only emulator probe; not an Android UI/Worker acceptance test. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_reboot.py` | Python | 188 / 9.7 KB | fn: `visible_node`, `checkbox_for_label`, `main` | `CLI Entrypoint` `CLI Tool` | Reboot an explicitly selected test emulator, retaining and verifying its task. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_saf_two_steps.py` | Python | 129 / 5.3 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | Verify a 1+1 manual pause with a prepared two-step folder on a disposable API35 emulator. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/android_ui_step.py` | Python | 54 / 2.2 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | Record observed UI actions on a disposable emulator; never edit private task data. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/audit_android_records.py` | Python | 56 / 2.8 KB | fn: `audit` | `CLI Entrypoint` `CLI Tool` | Read-only parity/finite check of exported full-Qwen Android test records. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/audit_resume_results.py` | Python | 63 / 3.1 KB | fn: `audit`, `main` | `CLI Entrypoint` `CLI Tool` | Recheck retained pretrained pairs, including validation PPL and immutable best weights. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/cli_resume_contract.py` | Python | 116 / 6.7 KB | `class ResumeContract` | `CLI Entrypoint` `Python Test` | Source-level integration guardrails; real numerical coverage is in run_real_resume.py. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/compare_archived_runs.py` | Python | 77 / 3.9 KB | fn: `state`, `archived_best`, `compare`, `main` | `CLI Entrypoint` `CLI Tool` | Compare committed numeric state in pulled native runs without rewriting paths. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/elastic_adam_diagnostic.py` | Python | 61 / 3.1 KB | fn: `coordinate`, `explain` | `CLI Entrypoint` `CLI Tool` | Explain failed elastic adapter coordinates using retained F32 checkpoint payloads. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/elastic_operator_probe.py` | Python | 69 / 3.2 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | Localize batch-size dependence before any resume/epoch transition. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/matched_shape_resume.py` | Python | 103 / 5.9 KB | fn: `experiment` | `CLI Entrypoint` `CLI Tool` | Compare one extra cold restart, holding the checkpoint and all batch shapes fixed. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/measure_resume_phases.py` | Python | 66 / 3.6 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | Sequential three-repeat phase measurements on pretrained PIQA fixtures. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/microbatch_admission.py` | Python | 72 / 3.5 KB | fn: `check` | `CLI Entrypoint` `CLI Tool` | Exercise native rejection and checkpoint fallback on a disposable Qwen run. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/profile_resume_batches.py` | Python | 62 / 3.0 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` | One paired host diagnostic: fork one committed update and run the same next update. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/run_real_resume.py` | Python | 137 / 7.5 KB | fn: `load_state`, `updates`, `main` | `CLI Entrypoint` `CLI Tool` | Fresh-process resume parity on local pretrained models, not a quality benchmark. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_android_full_profile.py` | Python | 254 / 12.2 KB | `class AndroidFullProfileTests`; fn: `archive_bytes` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (1 functions). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_android_probe.py` | Python | 74 / 3.5 KB | `class AndroidProbeTests` | `CLI Entrypoint` `CLI Tool` `Python Test` | Python automated test/audit suite (0 functions). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_android_reboot_ui.py` | Python | 38 / 1.7 KB | `class CheckboxLookupTest`; fn: `node` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (1 functions). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_elastic_microbatch.py` | Python | 221 / 11.0 KB | fn: `fixture`, `lines`, `only`, `values`, `compare_tensors`, `run`, `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Host regression: four fresh processes per arm; numerical, not bitwise, parity. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_legacy_continuity.py` | Python | 247 / 12.5 KB | fn: `require`, `write_json`, `stamp`, `strict_pairs`, `adapter`, `common_arguments`, `printed_trace`, `verify` (+1 more) | `CLI Entrypoint` `CLI Tool` `Python Test` | Bounded actual-Qwen comparison of no-session versus session training. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_native_lifecycle.py` | Python | 107 / 5.5 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Exercise real CLI pause requests/signals and cold continuation against a reference. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_phase_metrics.py` | Python | 46 / 2.0 KB | `class PhaseMetricsTest` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (0 functions). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_prepare_android_task.py` | Python | 50 / 2.1 KB | `class PrepareTests` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (0 functions). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_qwen_base_admission.py` | Python | 83 / 4.4 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Behavioral Qwen session admission and unchanged-math regression (tiny fixture). |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_resume_admission.py` | Python | 50 / 2.1 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Run admission checks against a completed real-model parity fixture. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_resume_control.py` | Python | 516 / 25.7 KB | `class ResumeControlTests` | `CLI Entrypoint` `Python Test` | Temporary fixtures for the stdlib local checkpoint controller/exporter. |
| `native/mobilefinetuner/examples/checkpoint_resume/tests/test_resume_process.py` | Python | 370 / 20.5 KB | `class Driver`; fn: `require`, `read_json`, `write_json`, `sha256`, `tensor_payloads`, `equal_tensor_files`, `sessions`, `committed_updates` (+8 more) | `CLI Entrypoint` `CLI Tool` `Python Test` | Real-Qwen cold-resume regression, using only Python's standard library. |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/README.md` | Markdown | 117 / 7.4 KB | `Metrics and lineage`, `Offline Android import folder` | - | Local checkpoint control — Python 3.9+; standard library only. These tools do not modify model code, launch a |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/effective_metrics.py` | Python | 361 / 16.4 KB | `class RunError`; fn: `_reject_constant`, `_parse_float`, `_object`, `parse_json`, `read_object`, `integer`, `component`, `schema_one` (+8 more) | `CLI Entrypoint` `CLI Tool` | Read-only, manifest-authoritative effective update exporter (stdlib only). |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/make_android_fixture.py` | Python | 50 / 2.5 KB | fn: `main` | `CLI Entrypoint` | Generate a small deterministic random Qwen test model; not benchmark data. |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/phase_metrics.py` | Python | 53 / 2.6 KB | fn: `records`, `main` | `CLI Entrypoint` `CLI Tool` | Export measured checkpoint phases, without confusing logical I/O with disk I/O. |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/prepare_android_task.py` | Python | 82 / 3.9 KB | fn: `validate_data`, `prepare`, `main` | `CLI Entrypoint` `CLI Tool` | Prepare an offline SAF import folder; never downloads weights or tokenizes data. |
| `native/mobilefinetuner/examples/checkpoint_resume/tools/resume_control.py` | Python | 130 / 6.4 KB | fn: `request_suspend`, `_control_value`, `resume_run`, `main` | `CLI Entrypoint` `CLI Tool` | Local checkpoint controller. No daemon, network access, or shell execution. |

### native/mobilefinetuner / examples/common

_3 files · 594 LOC · 21.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/common/gemma/eval_mmlu_gemma.cpp` | C++ | 281 / 11.4 KB | `struct Args`, `struct MCQItem`, `struct Report`; fn: `main` | `Executable Entrypoint`; includes: 5 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/ops.h`, `finetune_ops/core/tokenizer_gemma.h`) | C++ defining struct Args, struct MCQItem, struct Report. |
| `native/mobilefinetuner/examples/common/mmlu/mmlu_runner.cpp` | C++ | 257 / 8.5 KB | - | includes: 2 (`finetune_ops/core/ops.h`, `mmlu_runner.h`) | C++ file ('mmlu_runner.cpp'). |
| `native/mobilefinetuner/examples/common/mmlu/mmlu_runner.h` | C/C++ Header | 56 / 1.6 KB | `struct MCQItem`, `struct SubjectReport`, `struct MMLUResult`, `class MMLURunner` | includes: 2 (`finetune_ops/core/tokenizer_bpe.h`, `finetune_ops/graph/gpt2_model.h`) | C/C++ Header defining struct MCQItem, struct SubjectReport, struct MMLUResult. |

### native/mobilefinetuner / examples/gemma_3_1b_pt_lora_finetune

_8 files · 1,139 LOC · 48.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/CMakeLists.txt` | CMake | 21 / 692 B | `project(gemma_3_1b_pt_lora_finetune_cli)`, `exe:train`, `exe:eval_mmlu_gemma` | `C++17` `CMake` | CMake build configuration for 'gemma_3_1b_pt_lora_finetune_cli' (2 targets). |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/README.md` | Markdown | 26 / 1.2 KB | `DEV 验证` | - | DEV 验证 — 以下脚本封装了从数据准备到开始 LoRA 微调与评测的最小可运行流程（基于 Gemma 3 1B PT 权重）。 |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/build.sh` | Shell | 9 / 276 B | - | `Native Build` | Automation shell script ('build.sh'). |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/prepare_data.py` | Python | 90 / 2.8 KB | fn: `parse_csv`, `build_ids_mask` | - | Python module (0 classes, 2 functions). |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/run_eval.sh` | Shell | 33 / 1.0 KB | - | - | Use local C++ evaluation binary (Gemma) |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/run_prepare_data.sh` | Shell | 8 / 277 B | - | - | Automation shell script ('run_prepare_data.sh'). |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/run_train.sh` | Shell | 85 / 2.2 KB | - | - | Use local C++ binary built in this directory |
| `native/mobilefinetuner/examples/gemma_3_1b_pt_lora_finetune/src/main.cpp` | C++ | 867 / 39.6 KB | `enum class DumpDType`, `struct CliOptions`; fn: `main` | `Executable Entrypoint`; includes: 9 (`finetune_ops/core/lm_loss.h`, `finetune_ops/core/ops.h`, `finetune_ops/core/tokenizer_gemma.h`) | C++ defining enum class DumpDType, struct CliOptions. |

### native/mobilefinetuner / examples/gemma_3_270m_lora_finetune

_8 files · 1,139 LOC · 48.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/CMakeLists.txt` | CMake | 21 / 691 B | `project(gemma_3_270m_lora_finetune_cli)`, `exe:train`, `exe:eval_mmlu_gemma` | `C++17` `CMake` | CMake build configuration for 'gemma_3_270m_lora_finetune_cli' (2 targets). |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/README.md` | Markdown | 26 / 1.2 KB | `DEV 验证` | - | DEV 验证 — 以下脚本封装了从数据准备到开始 LoRA 微调与评测的最小可运行流程（基于 Gemma 3 270M 权重）。 |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/build.sh` | Shell | 9 / 276 B | - | `Native Build` | Automation shell script ('build.sh'). |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/prepare_data.py` | Python | 90 / 2.8 KB | fn: `parse_csv`, `build_ids_mask` | - | Python module (0 classes, 2 functions). |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/run_eval.sh` | Shell | 33 / 1.0 KB | - | - | Use local C++ evaluation binary (Gemma) |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/run_prepare_data.sh` | Shell | 8 / 278 B | - | - | Automation shell script ('run_prepare_data.sh'). |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/run_train.sh` | Shell | 85 / 2.2 KB | - | - | Use local C++ binary built in this directory |
| `native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/src/main.cpp` | C++ | 867 / 39.6 KB | `enum class DumpDType`, `struct CliOptions`; fn: `main` | `Executable Entrypoint`; includes: 9 (`finetune_ops/core/lm_loss.h`, `finetune_ops/core/ops.h`, `finetune_ops/core/tokenizer_gemma.h`) | C++ defining enum class DumpDType, struct CliOptions. |

### native/mobilefinetuner / examples/gpt2_medium_lora_finetune

_10 files · 1,341 LOC · 52.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/CMakeLists.txt` | CMake | 31 / 945 B | `project(gpt2_medium_lora_finetune_cli)`, `exe:train`, `exe:eval_mmlu`, `exe:eval_ppl` | `C++17` `CMake` | CMake build configuration for 'gpt2_medium_lora_finetune_cli' (3 targets). |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/README.md` | Markdown | 26 / 1.2 KB | `DEV 验证` | - | DEV 验证 — 以下脚本封装了从数据准备到开始 LoRA 微调与评测的最小可运行流程（基于 GPT-2 Medium 权重）。 |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/build.sh` | Shell | 9 / 276 B | - | `Native Build` | Automation shell script ('build.sh'). |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/prepare_data.py` | Python | 88 / 2.8 KB | fn: `parse_csv`, `build_ids_mask` | - | Python module (0 classes, 2 functions). |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/run_eval.sh` | Shell | 37 / 1.2 KB | - | - | Use local C++ evaluation binary built in this directory |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/run_prepare_data.sh` | Shell | 8 / 280 B | - | - | Automation shell script ('run_prepare_data.sh'). |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/run_train.sh` | Shell | 86 / 2.3 KB | - | - | Use local C++ binary built in this directory |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/src/eval_mmlu.cpp` | C++ | 148 / 5.6 KB | `struct Args`; fn: `main` | `Executable Entrypoint`; includes: 7 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/tokenizer_bpe.h`, `finetune_ops/graph/gpt2_model.h`) | C++ defining struct Args. |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/src/eval_ppl.cpp` | C++ | 243 / 9.3 KB | `struct Args`; fn: `main` | `Executable Entrypoint`; includes: 8 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/tokenizer_bpe.h`) | C++ defining struct Args. |
| `native/mobilefinetuner/examples/gpt2_medium_lora_finetune/src/main.cpp` | C++ | 665 / 29.0 KB | `struct CmdArgs`; fn: `main` | `Executable Entrypoint`; includes: 12 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_manager.h`) | C++ defining struct CmdArgs. |

### native/mobilefinetuner / examples/gpt2_small_lora_finetune

_11 files · 2,244 LOC · 92.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/CMakeLists.txt` | CMake | 38 / 1.1 KB | `project(gpt2_small_lora_finetune_cli)`, `exe:train`, `exe:eval_mmlu`, `exe:eval_ppl`, `exe:train_full` | `C++17` `CMake` | CMake build configuration for 'gpt2_small_lora_finetune_cli' (4 targets). |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/README.md` | Markdown | 26 / 1.2 KB | `DEV 验证` | - | DEV 验证 — 以下脚本封装了从数据准备到开始 LoRA 微调与评测的最小可运行流程（基于 GPT-2 small 分词器与权重）。 |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/build.sh` | Shell | 9 / 276 B | - | `Native Build` | Automation shell script ('build.sh'). |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/prepare_data.py` | Python | 88 / 2.8 KB | fn: `parse_csv`, `build_ids_mask` | - | Python module (0 classes, 2 functions). |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/run_eval.sh` | Shell | 36 / 1.1 KB | - | - | Use local C++ evaluation binary built in this directory |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/run_prepare_data.sh` | Shell | 8 / 266 B | - | - | Automation shell script ('run_prepare_data.sh'). |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/run_train.sh` | Shell | 86 / 2.3 KB | - | - | Use local C++ binary built in this directory |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/src/eval_mmlu.cpp` | C++ | 153 / 5.8 KB | `struct Args`; fn: `main` | `Executable Entrypoint`; includes: 7 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/tokenizer_bpe.h`, `finetune_ops/graph/gpt2_model.h`) | C++ defining struct Args. |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/src/eval_ppl.cpp` | C++ | 243 / 9.3 KB | `struct Args`; fn: `main` | `Executable Entrypoint`; includes: 8 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/tokenizer_bpe.h`) | C++ defining struct Args. |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/src/main.cpp` | C++ | 968 / 44.0 KB | `struct CmdArgs`; fn: `main` | `Executable Entrypoint`; includes: 13 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_manager.h`) | C++ defining struct CmdArgs. |
| `native/mobilefinetuner/examples/gpt2_small_lora_finetune/src/main_full.cpp` | C++ | 589 / 24.2 KB | `struct CmdArgs`, `struct Entry`, `struct NoGradGuard`; fn: `main` | `Executable Entrypoint`; includes: 9 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_manager.h`) | C++ defining struct CmdArgs, struct Entry, struct NoGradGuard. |

### native/mobilefinetuner / examples/qwen_lora_finetune

_8 files · 1,451 LOC · 58.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/qwen_lora_finetune/CMakeLists.txt` | CMake | 31 / 1002 B | `project(QwenLoRAUnified)`, `exe:train_wikitext`, `exe:train_mmlu` | `C++17` `CMake` | CMake build configuration for 'QwenLoRAUnified' (2 targets). |
| `native/mobilefinetuner/examples/qwen_lora_finetune/build.sh` | Shell | 7 / 118 B | - | `Native Build` | Automation shell script ('build.sh'). |
| `native/mobilefinetuner/examples/qwen_lora_finetune/run_mmlu.sh` | Shell | 49 / 1.4 KB | - | `Native Build` | Automation shell script ('run_mmlu.sh'). |
| `native/mobilefinetuner/examples/qwen_lora_finetune/run_qnli.sh` | Shell | 83 / 2.4 KB | - | `Native Build` | Automation shell script ('run_qnli.sh'). |
| `native/mobilefinetuner/examples/qwen_lora_finetune/run_wikitext.sh` | Shell | 66 / 1.9 KB | - | `Native Build` | Automation shell script ('run_wikitext.sh'). |
| `native/mobilefinetuner/examples/qwen_lora_finetune/src/mmlu_main.cpp` | C++ | 471 / 18.1 KB | `struct Args`, `class Logger`; fn: `main` | `Executable Entrypoint`; includes: 10 (`finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_manager.h`, `finetune_ops/core/ops.h`) | C++ defining struct Args, class Logger. |
| `native/mobilefinetuner/examples/qwen_lora_finetune/src/qwen_training_utils.h` | C/C++ Header | 108 / 5.0 KB | `struct QwenExecutionOptions` | includes: 3 (`finetune_ops/graph/model_registry.h`, `finetune_ops/graph/qwen_model.h`, `finetune_ops/graph/safetensors_loader.h`) | C/C++ Header defining struct QwenExecutionOptions. |
| `native/mobilefinetuner/examples/qwen_lora_finetune/src/wikitext_main.cpp` | C++ | 636 / 28.7 KB | `struct Args`, `struct StabilityStats`; fn: `main` | `Executable Entrypoint`; includes: 11 (`finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_manager.h`, `finetune_ops/core/ops.h`) | C++ defining struct Args, struct StabilityStats. |

### native/mobilefinetuner / examples/tests

_1 file · 49 LOC · 2.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/examples/tests/test_memory_options.py` | Python | 49 / 2.1 KB | `class MemoryOptions` | `CLI Entrypoint` `Python Test` | Validate memory options without loading any model or dataset assets. |

### native/mobilefinetuner / figures

_9 files · 150 LOC · 357.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/figures/mf-execution-contracts.md` | Markdown | 26 / 1.5 KB | `MF 执行合约与职责边界` | - | MF 执行合约与职责边界 — 模型图声明结构，共享运行时执行计算与训练。Qwen 的权重清单统一驱动加载、LoRA 与内存策略；GPT-2、Gemma 使用各自模型图。 |
| `native/mobilefinetuner/figures/mf-execution-contracts.mmd` | Mermaid Diagram | 20 / 1.3 KB | - | - | Mermaid architecture/flow diagram (20 lines). |
| `native/mobilefinetuner/figures/mf-execution-contracts.png` | Image Asset (PNG) | 116.3 KB | - | `Binary / Asset` | PNG raster image asset (911x1600 px) for UI/docs/branding. |
| `native/mobilefinetuner/figures/mf-qwen35-text-architecture.md` | Markdown | 29 / 1.6 KB | `Qwen3.5-0.8B 纯文本训练结构` | - | Qwen3.5-0.8B 纯文本训练结构 — 本图的层数与排列对应官方 0.8B 配置。每层只执行配置选定的一个 mixer；18 个线性注意力层与 6 个全注意力层交替组成 24 层 decoder。残差分支已标出。基础权重冻结，LoRA 可注入两类 mixer 和 MLP 的线性投影。 |
| `native/mobilefinetuner/figures/mf-qwen35-text-architecture.mmd` | Mermaid Diagram | 23 / 1.3 KB | - | - | Mermaid architecture/flow diagram (23 lines). |
| `native/mobilefinetuner/figures/mf-qwen35-text-architecture.png` | Image Asset (PNG) | 137.9 KB | - | `Binary / Asset` | PNG raster image asset (814x1800 px) for UI/docs/branding. |
| `native/mobilefinetuner/figures/mf-system-architecture.md` | Markdown | 29 / 1.8 KB | `MF 当前系统架构` | - | MF 当前系统架构 — 基于当前本地代码。箭头表示调用、资源输入或训练产物；CLI 可直接使用模型类，Android SDK 通过 JNI 进入 Auto API。CPU/BLAS 为当前执行路径。量化、重算、卸载等功能按模型分别实现，不能据此认定所有组合均受支持。 |
| `native/mobilefinetuner/figures/mf-system-architecture.mmd` | Mermaid Diagram | 23 / 1.5 KB | - | - | Mermaid architecture/flow diagram (23 lines). |
| `native/mobilefinetuner/figures/mf-system-architecture.png` | Image Asset (PNG) | 93.9 KB | - | `Binary / Asset` | PNG raster image asset (1800x335 px) for UI/docs/branding. |

### native/mobilefinetuner / operator (Root)

_1 file · 658 LOC · 26.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/CMakeLists.txt` | CMake | 658 / 26.6 KB | `project(Operators)`, `lib:operators`, `lib:MobileFineTuner::operators`, `exe:test_streaming_attention`, `exe:test_${memory_test}`, `exe:test_power_monitor`, `exe:test_gemma_trainer`, `exe:test_qwen_architecture`, `exe:test_qwen35_ops`, `exe:test_qwen_hf_parity` (+36 more) | `C++17` `CMake` | CMake build configuration for 'Operators' (45 targets). |

### native/mobilefinetuner / operator/cmake

_2 files · 12 LOC · 278 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/cmake/MobileFineTunerConfig.cmake.in` | Config Template | 6 / 142 B | - | - | Config Template — @PACKAGE_INIT@ |
| `native/mobilefinetuner/operator/cmake/OperatorsConfig.cmake.in` | Config Template | 6 / 136 B | - | - | Config Template — @PACKAGE_INIT@ |

### native/mobilefinetuner / operator/finetune_ops/core

_56 files · 16,073 LOC · 575.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/core/autograd_engine.cpp` | C++ | 369 / 12.6 KB | - | includes: 2 (`autograd_engine.h`, `ops.h`) | C++ file ('autograd_engine.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/autograd_engine.h` | C/C++ Header | 186 / 5.9 KB | `class Edge`, `class Node`, `class Engine`, `struct EngineState`, `struct DependencyCapture`, `class GradModeGuard` | includes: 2 (`backward_functions.h`, `tensor.h`) | C/C++ Header defining class Edge, class Node, class Engine. |
| `native/mobilefinetuner/operator/finetune_ops/core/backward_functions.cpp` | C++ | 1,261 / 46.9 KB | - | includes: 2 (`backward_functions.h`, `ops.h`) | C++ file ('backward_functions.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/backward_functions.h` | C/C++ Header | 483 / 14.3 KB | `class BackwardFunction`, `class AddBackward`, `class MulBackward`, `class SubBackward`, `class MatmulBackward`, `class ReluBackward`, `class GeluBackward`, `class SigmoidBackward`, `class TanhBackward`, `class SiLUBackward` (+33 more) | includes: 1 (`tensor.h`) | C/C++ Header defining class BackwardFunction, class AddBackward, class MulBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/checkpoint.cpp` | C++ | 120 / 4.7 KB | `class NestedState`, `class CheckpointBackward` | includes: 2 (`autograd_engine.h`, `checkpoint.h`) | C++ defining class NestedState, class CheckpointBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/checkpoint.h` | C/C++ Header | 19 / 913 B | - | includes: 1 (`tensor.h`) | C/C++ Header file ('checkpoint.h'). |
| `native/mobilefinetuner/operator/finetune_ops/core/device.h` | C/C++ Header | 98 / 2.3 KB | `enum class DeviceType`, `class Device`, `class DeviceManager` | - | C/C++ Header defining enum class DeviceType, class Device, class DeviceManager. |
| `native/mobilefinetuner/operator/finetune_ops/core/dtype.h` | C/C++ Header | 161 / 5.0 KB | `enum class DType`, `struct DTypeUtils` | - | C/C++ Header defining enum class DType, struct DTypeUtils. |
| `native/mobilefinetuner/operator/finetune_ops/core/lm_loss.cpp` | C++ | 515 / 20.0 KB | `struct ValidShiftedLabel`, `class LMCrossEntropyBackward`, `class SelectedTokenLMCrossEntropyBackward` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `lm_loss.h`) | C++ defining struct ValidShiftedLabel, class LMCrossEntropyBackward, class SelectedTokenLMCrossEntropyBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/lm_loss.h` | C/C++ Header | 79 / 2.9 KB | - | includes: 1 (`tensor.h`) | C/C++ Header file ('lm_loss.h'). |
| `native/mobilefinetuner/operator/finetune_ops/core/logger.cpp` | C++ | 8 / 143 B | - | includes: 1 (`logger.h`) | C++ file ('logger.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/logger.h` | C/C++ Header | 226 / 7.6 KB | `enum class LogLevel`, `class Logger`, `class MetricsLogger`, `class LogManager` | - | C/C++ Header defining enum class LogLevel, class Logger, class MetricsLogger. |
| `native/mobilefinetuner/operator/finetune_ops/core/memory_efficient_attention.cpp` | C++ | 185 / 8.4 KB | `class StreamingBackward` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `memory_efficient_attention.h`) | C++ defining class StreamingBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/memory_efficient_attention.h` | C/C++ Header | 88 / 2.9 KB | `struct MemoryEfficientAttentionConfig` | includes: 1 (`tensor.h`) | C/C++ Header defining struct MemoryEfficientAttentionConfig. |
| `native/mobilefinetuner/operator/finetune_ops/core/memory_manager.cpp` | C++ | 409 / 12.6 KB | - | includes: 3 (`logger.h`, `memory_manager.h`, `tensor.h`) | C++ file ('memory_manager.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/memory_manager.h` | C/C++ Header | 213 / 5.6 KB | `struct MemoryBlock`, `class MemoryPool`, `class TensorCache`, `class MemoryManager`, `class MemoryGuard`, `class MemoryMonitor` | - | C/C++ Header defining struct MemoryBlock, class MemoryPool, class TensorCache. |
| `native/mobilefinetuner/operator/finetune_ops/core/ops.cpp` | C++ | 3,571 / 135.5 KB | - | `ARM64 NEON` `AVX2`; includes: 4 (`autograd_engine.h`, `backward_functions.h`, `ops.h`) | C++ file ('ops.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/ops.h` | C/C++ Header | 191 / 9.6 KB | - | includes: 1 (`tensor.h`) | C/C++ Header file ('ops.h'). |
| `native/mobilefinetuner/operator/finetune_ops/core/performance_monitor.cpp` | C++ | 90 / 3.4 KB | - | includes: 2 (`memory_manager.h`, `performance_monitor.h`) | C++ file ('performance_monitor.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/performance_monitor.h` | C/C++ Header | 70 / 2.0 KB | `struct MemorySnapshot`, `class PerformanceMonitor` | - | C/C++ Header defining struct MemorySnapshot, class PerformanceMonitor. |
| `native/mobilefinetuner/operator/finetune_ops/core/quant_io.cpp` | C++ | 183 / 5.8 KB | - | includes: 1 (`quant_io.h`) | C++ file ('quant_io.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/quant_io.h` | C/C++ Header | 54 / 1.6 KB | `struct QuantTensor` | includes: 1 (`quant_ops.h`) | C/C++ Header defining struct QuantTensor. |
| `native/mobilefinetuner/operator/finetune_ops/core/quant_ops.h` | C/C++ Header | 541 / 24.5 KB | `struct block_q8_0` | `ARM64 NEON` `AVX2` `DotProd`; includes: 1 (`dtype.h`) | C/C++ Header defining struct block_q8_0. |
| `native/mobilefinetuner/operator/finetune_ops/core/qwen35_ops.cpp` | C++ | 303 / 13.9 KB | `struct ConvBackward`, `struct RotaryBackward`, `struct DeltaBackward` | includes: 4 (`autograd_engine.h`, `backward_functions.h`, `ops.h`) | C++ defining struct ConvBackward, struct RotaryBackward, struct DeltaBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/qwen35_ops.h` | C/C++ Header | 11 / 587 B | - | includes: 1 (`tensor.h`) | C/C++ Header file ('qwen35_ops.h'). |
| `native/mobilefinetuner/operator/finetune_ops/core/step_arena.cpp` | C++ | 18 / 325 B | - | includes: 1 (`step_arena.h`) | C++ file ('step_arena.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/step_arena.h` | C/C++ Header | 80 / 1.8 KB | `class StepArena` | - | [Documentation available in English] |
| `native/mobilefinetuner/operator/finetune_ops/core/tensor.cpp` | C++ | 809 / 24.9 KB | - | includes: 7 (`../memory/arena_allocator.h`, `autograd_engine.h`, `backward_functions.h`) | C++ file ('tensor.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/tensor.h` | C/C++ Header | 269 / 9.5 KB | `class TensorError`, `class Tensor` | includes: 2 (`device.h`, `dtype.h`) | C/C++ Header defining class TensorError, class Tensor. |
| `native/mobilefinetuner/operator/finetune_ops/core/tensor_copy.h` | C/C++ Header | 55 / 1.8 KB | - | - | C/C++ Header file ('tensor_copy.h'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_activation_checkpoint.cpp` | C++ | 213 / 8.8 KB | `class FailingBackward`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`autograd_engine.h`, `checkpoint.h`, `ops.h`) | C++ defining class FailingBackward. |
| `native/mobilefinetuner/operator/finetune_ops/core/test_apply_rope_layout.cpp` | C++ | 52 / 1.7 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`ops.h`) | C++ file ('test_apply_rope_layout.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_autograd_leaf_accum.cpp` | C++ | 57 / 1.5 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`ops.h`) | C++ file ('test_autograd_leaf_accum.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_dtype_mixed_precision.cpp` | C++ | 312 / 12.6 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 4 (`finetune_ops/core/lm_loss.h`, `finetune_ops/core/ops.h`, `finetune_ops/core/tensor.h`) | C++ file ('test_dtype_mixed_precision.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_lm_loss_large_vocab.cpp` | C++ | 44 / 1.8 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`autograd_engine.h`, `lm_loss.h`, `ops.h`) | C++ file ('test_lm_loss_large_vocab.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_memory_efficient_attention_grad.cpp` | C++ | 116 / 3.8 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`autograd_engine.h`, `memory_efficient_attention.h`, `ops.h`) | C++ file ('test_memory_efficient_attention_grad.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_model_memory_optimizations.cpp` | C++ | 226 / 11.9 KB | `struct Observation`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 7 (`../graph/gemma_lora_injector.h`, `../graph/gemma_model.h`, `../graph/qwen_model.h`) | C++ defining struct Observation. |
| `native/mobilefinetuner/operator/finetune_ops/core/test_parameter_offload.cpp` | C++ | 141 / 6.5 KB | `struct TemporaryDirectory`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`../memory/parameter_sharder.h`) | C++ defining struct TemporaryDirectory. |
| `native/mobilefinetuner/operator/finetune_ops/core/test_qwen35_ops.cpp` | C++ | 81 / 3.2 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`autograd_engine.h`, `ops.h`, `qwen35_ops.h`) | C++ file ('test_qwen35_ops.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_reshape_autograd.cpp` | C++ | 76 / 4.0 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`finetune_ops/core/ops.h`, `finetune_ops/nn/lora_linear.h`) | C++ file ('test_reshape_autograd.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_selected_token_lm_loss.cpp` | C++ | 162 / 6.8 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`lm_loss.h`, `ops.h`) | C++ file ('test_selected_token_lm_loss.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_streaming_attention.cpp` | C++ | 106 / 5.6 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 4 (`autograd_engine.h`, `checkpoint.h`, `memory_efficient_attention.h`) | C++ file ('test_streaming_attention.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_tensor_slice.cpp` | C++ | 88 / 2.6 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`ops.h`) | C++ file ('test_tensor_slice.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_tokenizer_factory.cpp` | C++ | 198 / 7.7 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`tokenizer.h`) | C++ file ('test_tokenizer_factory.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_tokenizer_gemma.cpp` | C++ | 92 / 3.0 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`tokenizer_gemma.h`) | C++ file ('test_tokenizer_gemma.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/test_tokenizer_hf_golden.cpp` | C++ | 264 / 9.1 KB | `struct GoldenCase`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`tokenizer.h`) | C++ defining struct GoldenCase. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer.cpp` | C++ | 497 / 15.1 KB | `class GPT2BPEAdapter`, `class QwenBPEAdapter`, `class GemmaTokenizerAdapter` | includes: 3 (`tokenizer.h`, `tokenizer_bpe.h`, `tokenizer_gemma.h`) | C++ defining class GPT2BPEAdapter, class QwenBPEAdapter, class GemmaTokenizerAdapter. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer.h` | C/C++ Header | 123 / 3.9 KB | `struct hash_pair`, `struct EncodedInput`, `struct TokenizerSpecialTokens`, `class Tokenizer`, `class GPT2Tokenizer`, `class SimpleTokenizer`, `struct TokenizerLoadOptions`, `class TokenizerFactory` | - | C/C++ Header defining struct hash_pair, struct EncodedInput, struct TokenizerSpecialTokens. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_bpe.cpp` | C++ | 1,169 / 37.3 KB | `struct AddedTokenInfo`, `struct Utf8Char` | includes: 1 (`tokenizer_bpe.h`) | C++ defining struct AddedTokenInfo, struct Utf8Char. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_bpe.h` | C/C++ Header | 261 / 9.4 KB | `struct BPEConfig`, `class GPT2BPETokenizer`, `struct QwenTokenizerConfig`, `class QwenBPETokenizer`, `struct Segment` | - | C/C++ Header defining struct BPEConfig, class GPT2BPETokenizer, struct QwenTokenizerConfig. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_gemma.cpp` | C++ | 417 / 12.7 KB | - | includes: 1 (`tokenizer_gemma.h`) | C++ file ('tokenizer_gemma.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_gemma.h` | C/C++ Header | 90 / 2.7 KB | `struct GemmaTokenizerConfig`, `class GemmaTokenizer` | includes: 1 (`tokenizer.h`) | C/C++ Header defining struct GemmaTokenizerConfig, class GemmaTokenizer. |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_hf.cpp` | C++ | 64 / 1.5 KB | - | includes: 1 (`tokenizer_hf.h`) | C++ file ('tokenizer_hf.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/core/tokenizer_hf.h` | C/C++ Header | 38 / 833 B | `class HFTokenizer` | - | HuggingFace tokenizers (C++ binding) wrapper |
| `native/mobilefinetuner/operator/finetune_ops/core/utils.cpp` | C++ | 399 / 10.7 KB | `class ThreadPool` | includes: 1 (`utils.h`) | C++ defining class ThreadPool. |
| `native/mobilefinetuner/operator/finetune_ops/core/utils.h` | C/C++ Header | 122 / 3.0 KB | `class Random`, `class Timer`, `class Error`, `class ShapeError`, `class ThreadPool` | includes: 1 (`tensor.h`) | C/C++ Header defining class Random, class Timer, class Error. |

### native/mobilefinetuner / operator/finetune_ops/data

_4 files · 1,758 LOC · 61.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/data/mmlu_dataset.cpp` | C++ | 500 / 16.8 KB | - | includes: 2 (`../../third_party/nlohmann/json.hpp`, `mmlu_dataset.h`) | C++ file ('mmlu_dataset.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/data/mmlu_dataset.h` | C/C++ Header | 167 / 4.6 KB | `struct MMLUConfig`, `struct MMLUSample`, `struct MMLUBatch`, `class MMLUDataset` | includes: 2 (`../core/tensor.h`, `../core/tokenizer_hf.h`) | C/C++ Header defining struct MMLUConfig, struct MMLUSample, struct MMLUBatch. |
| `native/mobilefinetuner/operator/finetune_ops/data/wikitext2_dataset.cpp` | C++ | 915 / 34.4 KB | - | includes: 2 (`../../third_party/nlohmann/json.hpp`, `wikitext2_dataset.h`) | C++ file ('wikitext2_dataset.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/data/wikitext2_dataset.h` | C/C++ Header | 176 / 5.9 KB | `struct WT2Config`, `enum class Split`, `struct Batch`, `class WikiText2Dataset`, `struct PretokenizedSplit`, `struct PretokenizedMeta` | includes: 2 (`../core/tensor.h`, `../core/tokenizer_hf.h`) | C/C++ Header defining struct WT2Config, enum class Split, struct Batch. |

### native/mobilefinetuner / operator/finetune_ops/energy

_3 files · 356 LOC · 14.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/energy/power_monitor.cpp` | C++ | 160 / 6.3 KB | - | includes: 1 (`power_monitor.h`) | C++ file ('power_monitor.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/energy/power_monitor.h` | C/C++ Header | 62 / 2.2 KB | `struct PowerConfig`, `struct StepSleep`, `class PowerMonitor` | - | Public, model-independent update throttling. |
| `native/mobilefinetuner/operator/finetune_ops/energy/test_power_monitor.cpp` | C++ | 134 / 6.2 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`mobile_finetuner/mobile_finetuner.h`) | C++ file ('test_power_monitor.cpp'). |

### native/mobilefinetuner / operator/finetune_ops/graph

_32 files · 7,978 LOC · 2.31 MB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/graph/CMakeLists.txt` | CMake | 5 / 272 B | - | `CMake` | CMake native build script declaring 0 targets. |
| `native/mobilefinetuner/operator/finetune_ops/graph/auto_model.cpp` | C++ | 239 / 8.4 KB | - | includes: 2 (`../core/memory_manager.h`, `auto_model.h`) | C++ file ('auto_model.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/auto_model.h` | C/C++ Header | 81 / 2.1 KB | `struct AutoModelLoadOptions`, `struct AutoLoraConfig`, `class AutoModelForCausalLM` | includes: 8 (`../core/tensor.h`, `gemma_lora_injector.h`, `gemma_model.h`) | C/C++ Header defining struct AutoModelLoadOptions, struct AutoLoraConfig, class AutoModelForCausalLM. |
| `native/mobilefinetuner/operator/finetune_ops/graph/frozen_model_offload.h` | C/C++ Header | 59 / 2.6 KB | `class FrozenModelOffload`, `class OffloadLinearLease` | includes: 2 (`../memory/parameter_sharder.h`, `../nn/lora_linear.h`) | C/C++ Header defining class FrozenModelOffload, class OffloadLinearLease. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gemma_lora_injector.cpp` | C++ | 402 / 15.8 KB | `struct LinearRef`, `struct LoadedSlice` | includes: 2 (`gemma_lora_injector.h`, `lora_saver.h`) | C++ defining struct LinearRef, struct LoadedSlice. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gemma_lora_injector.h` | C/C++ Header | 60 / 1.4 KB | `struct GemmaLoraSpec`, `class GemmaLoraInjector` | includes: 1 (`gemma_model.h`) | C/C++ Header defining struct GemmaLoraSpec, class GemmaLoraInjector. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gemma_model.cpp` | C++ | 1,016 / 45.3 KB | `enum class DumpDType` | includes: 4 (`../core/checkpoint.h`, `../core/memory_efficient_attention.h`, `../core/ops.h`) | C++ defining enum class DumpDType. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gemma_model.h` | C/C++ Header | 182 / 6.3 KB | `struct GemmaTextConfig`, `struct GemmaBlockWeights`, `struct EmbeddingDumpRequest`, `class GemmaModel`, `struct DebugConfig`, `struct RotaryCache` | includes: 3 (`../core/tensor.h`, `../nn/lora_linear.h`, `frozen_model_offload.h`) | C/C++ Header defining struct GemmaTextConfig, struct GemmaBlockWeights, struct EmbeddingDumpRequest. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gpt2_model.cpp` | C++ | 792 / 31.2 KB | `enum class DumpDType` | includes: 3 (`../core/memory_efficient_attention.h`, `../core/ops.h`, `gpt2_model.h`) | C++ defining enum class DumpDType. |
| `native/mobilefinetuner/operator/finetune_ops/graph/gpt2_model.h` | C/C++ Header | 183 / 5.6 KB | `struct GPT2BlockWeights`, `struct GPT2Config`, `class GPT2Model` | includes: 2 (`../core/tensor.h`, `../nn/lora_linear.h`) | C/C++ Header defining struct GPT2BlockWeights, struct GPT2Config, class GPT2Model. |
| `native/mobilefinetuner/operator/finetune_ops/graph/lora_injector.cpp` | C++ | 486 / 17.7 KB | - | includes: 3 (`../core/ops.h`, `lora_injector.h`, `lora_saver.h`) | C++ file ('lora_injector.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/lora_injector.h` | C/C++ Header | 198 / 5.3 KB | `enum class LoraTarget`, `struct LoraSpec`, `struct LoraState`, `class LoraInjector`, `struct Hook` | includes: 2 (`../core/tensor.h`, `gpt2_model.h`) | C/C++ Header defining enum class LoraTarget, struct LoraSpec, struct LoraState. |
| `native/mobilefinetuner/operator/finetune_ops/graph/lora_saver.cpp` | C++ | 454 / 16.1 KB | - | includes: 2 (`lora_saver.h`, `safetensors_loader.h`) | C++ file ('lora_saver.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/lora_saver.h` | C/C++ Header | 48 / 1.4 KB | `struct LoRAState`, `class LoraSaver` | includes: 3 (`../core/tensor.h`, `gpt2_model.h`, `lora_injector.h`) | C/C++ Header defining struct LoRAState, class LoraSaver. |
| `native/mobilefinetuner/operator/finetune_ops/graph/model_registry.cpp` | C++ | 160 / 5.4 KB | - | includes: 3 (`../../third_party/nlohmann/json.hpp`, `model_registry.h`, `qwen_model.h`) | C++ file ('model_registry.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/model_registry.h` | C/C++ Header | 59 / 1.5 KB | `enum class ModelFamily`, `struct ModelTrainingCapabilities`, `struct ModelAssetPaths`, `struct ModelArchitectureSpec`, `class ModelRegistry` | - | C/C++ Header defining enum class ModelFamily, struct ModelTrainingCapabilities, struct ModelAssetPaths. |
| `native/mobilefinetuner/operator/finetune_ops/graph/qwen_adapter.cpp` | C++ | 217 / 10.7 KB | - | includes: 3 (`../../third_party/nlohmann/json.hpp`, `qwen_model.h`, `safetensors_loader.h`) | C++ file ('qwen_adapter.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/qwen_model.cpp` | C++ | 880 / 39.8 KB | - | includes: 9 (`../../third_party/nlohmann/json.hpp`, `../core/checkpoint.h`, `../core/lm_loss.h`) | C++ file ('qwen_model.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/qwen_model.h` | C/C++ Header | 184 / 7.2 KB | `struct QwenConfig`, `struct QwenBlock`, `class QwenModel`, `enum class WeightInitialization`, `struct LinearModule` | includes: 3 (`../core/tensor.h`, `../nn/lora_linear.h`, `frozen_model_offload.h`) | C/C++ Header defining struct QwenConfig, struct QwenBlock, class QwenModel. |
| `native/mobilefinetuner/operator/finetune_ops/graph/safetensors_loader.cpp` | C++ | 587 / 24.3 KB | - | includes: 4 (`../../third_party/nlohmann/json.hpp`, `../core/ops.h`, `qwen_model.h`) | C++ file ('safetensors_loader.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/safetensors_loader.h` | C/C++ Header | 173 / 5.3 KB | `struct SafeTensorInfo`, `struct SafeTensorsLoadOptions`, `class SafeTensorsReader`, `class SafeTensorsModelReader`, `class GPT2KeyMapper`, `class GemmaKeyMapper`, `class QwenKeyMapper` | includes: 1 (`../core/tensor.h`) | C/C++ Header defining struct SafeTensorInfo, struct SafeTensorsLoadOptions, class SafeTensorsReader. |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_auto_model.cpp` | C++ | 216 / 8.8 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../optim/auto_trainer.h`, `auto_model.h`) | C++ file ('test_auto_model.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_gemma_config.cpp` | C++ | 45 / 1.6 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`gemma_model.h`, `safetensors_loader.h`) | C++ file ('test_gemma_config.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_gemma_forward.cpp` | C++ | 142 / 4.4 KB | `struct GemmaGoldenSample`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`../core/tokenizer_gemma.h`, `gemma_model.h`, `safetensors_loader.h`) | C++ defining struct GemmaGoldenSample. |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_gemma_lora_roundtrip.cpp` | C++ | 106 / 3.1 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 1 (`gemma_lora_injector.h`) | C++ file ('test_gemma_lora_roundtrip.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_lora_roundtrip.cpp` | C++ | 106 / 3.0 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`gpt2_model.h`, `lora_injector.h`) | C++ file ('test_lora_roundtrip.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_model_registry.cpp` | C++ | 169 / 7.2 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`gemma_model.h`, `model_registry.h`, `qwen_model.h`) | C++ file ('test_model_registry.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_qwen_architecture.cpp` | C++ | 323 / 15.3 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 4 (`../../third_party/nlohmann/json.hpp`, `../core/autograd_engine.h`, `../core/ops.h`) | C++ file ('test_qwen_architecture.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_qwen_hf_parity.cpp` | C++ | 284 / 13.9 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 7 (`../../third_party/nlohmann/json.hpp`, `../core/autograd_engine.h`, `../core/lm_loss.h`) | C++ file ('test_qwen_hf_parity.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/test_qwen_reshape_fd.cpp` | C++ | 112 / 5.7 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/ops.h`, `finetune_ops/graph/qwen_model.h`) | C++ file ('test_qwen_reshape_fd.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/graph/testdata/README.md` | Markdown | 10 / 466 B | `Graph Test Fixtures` | - | Graph Test Fixtures — This directory contains small deterministic fixtures used by C++ graph tests. |
| `native/mobilefinetuner/operator/finetune_ops/graph/testdata/gemma_forward_golden.bin` | Binary Tensor / Model Data | 2.00 MB | - | `Binary / Asset` `Model / Tensor Data` | Binary model weights, golden tensor fixture, or serialized ML artifact. |

### native/mobilefinetuner / operator/finetune_ops/memory

_3 files · 439 LOC · 14.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/memory/arena_allocator.h` | C/C++ Header | 167 / 3.9 KB | `class StepScratchArena`, `class StaticWeightArena`, `struct WeightBlock`, `class DirectLargeAllocator`, `struct LargeBlock`, `class ArenaManager`, `class StepArenaGuard` | - | C/C++ Header defining class StepScratchArena, class StaticWeightArena, struct WeightBlock. |
| `native/mobilefinetuner/operator/finetune_ops/memory/parameter_sharder.cpp` | C++ | 195 / 8.0 KB | - | includes: 1 (`parameter_sharder.h`) | C++ file ('parameter_sharder.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/memory/parameter_sharder.h` | C/C++ Header | 77 / 2.5 KB | `struct ShardConfig`, `struct ShardStats`, `class ParameterSharder`, `struct Entry` | includes: 1 (`../core/tensor.h`) | C/C++ Header defining struct ShardConfig, struct ShardStats, class ParameterSharder. |

### native/mobilefinetuner / operator/finetune_ops/nn

_3 files · 1,416 LOC · 54.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/nn/lora_linear.cpp` | C++ | 1,032 / 41.5 KB | `struct AddColumnsBackward`, `struct EffectiveLoraShape`, `struct LoRADeltaBackward`, `struct QuantBaseMatmulBackward` | `ARM64 NEON`; includes: 5 (`../core/autograd_engine.h`, `../core/backward_functions.h`, `../core/ops.h`) | C++ defining struct AddColumnsBackward, struct EffectiveLoraShape, struct LoRADeltaBackward. |
| `native/mobilefinetuner/operator/finetune_ops/nn/lora_linear.h` | C/C++ Header | 161 / 5.7 KB | `struct LoRASlice`, `class LoRALinear` | includes: 2 (`../core/quant_ops.h`, `../core/tensor.h`) | C/C++ Header defining struct LoRASlice, class LoRALinear. |
| `native/mobilefinetuner/operator/finetune_ops/nn/test_lora_linear.cpp` | C++ | 223 / 7.4 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`../core/autograd_engine.h`, `../core/ops.h`, `lora_linear.h`) | C++ file ('test_lora_linear.cpp'). |

### native/mobilefinetuner / operator/finetune_ops/optim

_20 files · 3,392 LOC · 125.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/finetune_ops/optim/adam.cpp` | C++ | 364 / 14.2 KB | - | `ARM64 NEON`; includes: 3 (`../core/logger.h`, `../memory/arena_allocator.h`, `adam.h`) | C++ file ('adam.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/adam.h` | C/C++ Header | 106 / 3.4 KB | `struct AdamConfig`, `struct AdamState`, `class Adam` | includes: 1 (`optimizer.h`) | &lt; First moment decay rate (default: 0.9) |
| `native/mobilefinetuner/operator/finetune_ops/optim/auto_trainer.cpp` | C++ | 71 / 2.7 KB | - | includes: 3 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `auto_trainer.h`) | C++ file ('auto_trainer.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/auto_trainer.h` | C/C++ Header | 38 / 853 B | `struct AutoTrainerConfig`, `struct AutoTrainStepResult`, `class AutoTrainer` | includes: 3 (`../core/tensor.h`, `../graph/auto_model.h`, `adam.h`) | C/C++ Header defining struct AutoTrainerConfig, struct AutoTrainStepResult, class AutoTrainer. |
| `native/mobilefinetuner/operator/finetune_ops/optim/gemma_trainer.cpp` | C++ | 305 / 12.2 KB | - | includes: 8 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `../core/logger.h`) | C++ file ('gemma_trainer.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/gemma_trainer.h` | C/C++ Header | 90 / 2.3 KB | `struct GemmaTrainerConfig`, `class GemmaLoRATrainer` | includes: 4 (`../core/tensor.h`, `../graph/gemma_lora_injector.h`, `../graph/gemma_model.h`) | C/C++ Header defining struct GemmaTrainerConfig, class GemmaLoRATrainer. |
| `native/mobilefinetuner/operator/finetune_ops/optim/optimizer.cpp` | C++ | 97 / 3.5 KB | - | `ARM64 NEON`; includes: 1 (`optimizer.h`) | C++ file ('optimizer.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/optimizer.h` | C/C++ Header | 105 / 3.3 KB | `struct OptimizerConfig`, `struct OptimizerState`, `class Optimizer` | includes: 1 (`../core/tensor.h`) | &lt; Learning rate for parameter updates |
| `native/mobilefinetuner/operator/finetune_ops/optim/smoke_utils.h` | C/C++ Header | 198 / 6.7 KB | - | includes: 5 (`../core/lm_loss.h`, `../core/memory_manager.h`, `../graph/gemma_model.h`) | C/C++ Header file ('smoke_utils.h'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_attention_single_layer_backward.cpp` | C++ | 317 / 13.8 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../core/autograd_engine.h`, `../core/ops.h`) | C++ file ('test_attention_single_layer_backward.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_gemma_trainer.cpp` | C++ | 160 / 6.4 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 5 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `../core/ops.h`) | C++ file ('test_gemma_trainer.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_gpt2_lora_two_step_smoke.cpp` | C++ | 239 / 8.0 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 6 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `../core/memory_manager.h`) | C++ file ('test_gpt2_lora_two_step_smoke.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_optimizer_grad_norm.cpp` | C++ | 37 / 1.3 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../core/ops.h`, `adam.h`) | C++ file ('test_optimizer_grad_norm.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_qkt_softmax_grad.cpp` | C++ | 285 / 10.5 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../core/autograd_engine.h`, `../core/ops.h`) | C++ file ('test_qkt_softmax_grad.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_qwen_head.cpp` | C++ | 61 / 2.7 KB | `struct Result`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/ops.h`) | C++ defining struct Result. |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_repeat_kv_softmax_grad.cpp` | C++ | 225 / 9.4 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`../core/autograd_engine.h`, `../core/ops.h`) | C++ file ('test_repeat_kv_softmax_grad.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_rmsnorm_unit.cpp` | C++ | 142 / 4.7 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 3 (`../core/autograd_engine.h`, `../core/ops.h`, `../core/tensor.h`) | C++ file ('test_rmsnorm_unit.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/test_tensor_iteration.cpp` | C++ | 179 / 7.7 KB | fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 2 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/ops.h`) | C++ file ('test_tensor_iteration.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/trainer.cpp` | C++ | 280 / 10.0 KB | - | includes: 8 (`../core/autograd_engine.h`, `../core/lm_loss.h`, `../core/logger.h`) | C++ file ('trainer.cpp'). |
| `native/mobilefinetuner/operator/finetune_ops/optim/trainer.h` | C/C++ Header | 93 / 2.0 KB | `struct TrainerConfig`, `class LoRATrainer` | includes: 4 (`../core/tensor.h`, `../graph/gpt2_model.h`, `../graph/lora_injector.h`) | C/C++ Header defining struct TrainerConfig, class LoRATrainer. |

### native/mobilefinetuner / operator/include

_1 file · 41 LOC · 1.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/include/mobile_finetuner/mobile_finetuner.h` | C/C++ Header | 41 / 1.5 KB | - | includes: 24 (`finetune_ops/core/dtype.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/memory_efficient_attention.h`) | C/C++ Header file ('mobile_finetuner.h'). |

### native/mobilefinetuner / operator/scripts

_1 file · 265 LOC · 9.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/scripts/generate_gemma_golden.py` | Python | 265 / 9.7 KB | `class GemmaReferenceModel`; fn: `load_config`, `load_safetensors_snapshot`, `rms_norm`, `rotate_half`, `apply_rotary_pos_emb`, `build_rope`, `build_mask`, `save_binary` (+1 more) | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (9 top-level functions). |

### native/mobilefinetuner / operator/third_party

_3 files · 25,550 LOC · 932.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/operator/third_party/nlohmann/LICENSE.MIT` | License / Legal | 21 / 1.0 KB | - | - | License / Legal — MIT License |
| `native/mobilefinetuner/operator/third_party/nlohmann/README.md` | Markdown | 3 / 186 B | - | - | nlohmann/json v3.12.0, vendored single header. |
| `native/mobilefinetuner/operator/third_party/nlohmann/json.hpp` | C/C++ Header | 25,526 / 931.1 KB | `struct make_void`, `struct nonesuch`, `struct detector`, `struct is_detected_lazy`, `enum class value_t`, `struct position_t`, `struct integer_sequence`, `struct Extend`, `struct Gen`, `struct priority_tag` (+120 more); fn: `main` | `Executable Entrypoint` | \ Note on documentation: The source files contain links to the online * documentation of the public API at https://json.nlohmann.me. This URL * |

### native/mobilefinetuner / scripts

_31 files · 4,745 LOC · 157.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `native/mobilefinetuner/scripts/README.md` | Markdown | 149 / 4.1 KB | `Directory Structure`, `Maintained Scripts` | - | Scripts Directory — This directory keeps the maintained helper scripts that match the current |
| `native/mobilefinetuner/scripts/android/adb_resource_monitor.sh` | Shell | 104 / 2.9 KB | - | - | Automation shell script ('adb_resource_monitor.sh'). |
| `native/mobilefinetuner/scripts/android/android_env.sh` | Shell | 85 / 2.2 KB | fn: `mf_android_host_tag`, `mf_android_resolve_ndk`, `mf_android_resolve_llvm_prebuilt`, `mf_android_resolve_adb` | `ADB` `Native Build` | Automation shell script ('android_env.sh'). |
| `native/mobilefinetuner/scripts/android/build_mft_sdk_aar.sh` | Shell | 22 / 665 B | - | - | Automation shell script ('build_mft_sdk_aar.sh'). |
| `native/mobilefinetuner/scripts/android/build_qwen_android.sh` | Shell | 26 / 717 B | - | `Native Build` | Automation shell script ('build_qwen_android.sh'). |
| `native/mobilefinetuner/scripts/android/proc_mem_monitor.cpp` | C++ | 192 / 5.8 KB | `struct Args`; fn: `main` | `Executable Entrypoint` | C++ defining struct Args. |
| `native/mobilefinetuner/scripts/android/publish_mft_sdk_local.sh` | Shell | 23 / 782 B | - | - | Automation shell script ('publish_mft_sdk_local.sh'). |
| `native/mobilefinetuner/scripts/android/run_mft_sdk_device_smoke.sh` | Shell | 81 / 2.5 KB | fn: `run_with_timeout` | - | Automation shell script ('run_mft_sdk_device_smoke.sh'). |
| `native/mobilefinetuner/scripts/android/run_qwen_qnli_native_phone.sh` | Shell | 140 / 5.7 KB | - | - | Automation shell script ('run_qwen_qnli_native_phone.sh'). |
| `native/mobilefinetuner/scripts/android/stage_qwen_qnli_phone_assets.sh` | Shell | 31 / 1.0 KB | - | - | Automation shell script ('stage_qwen_qnli_phone_assets.sh'). |
| `native/mobilefinetuner/scripts/asset_paths.py` | Python | 131 / 4.6 KB | fn: `repo_root_from`, `_env_path`, `_first_dir_with_files`, `_has_model_weights`, `_first_model_dir`, `resolve_wikitext_dir`, `resolve_mmlu_dir`, `resolve_model_dir` | - | Python module (0 classes, 8 functions). |
| `native/mobilefinetuner/scripts/check_local_assets.sh` | Shell | 46 / 1.6 KB | fn: `report` | - | Automation shell script ('check_local_assets.sh'). |
| `native/mobilefinetuner/scripts/check_release_tree.sh` | Shell | 240 / 7.0 KB | fn: `say`, `check_no_personal_paths`, `check_no_archived_experiment_surface`, `check_large_source_files`, `check_package_files`, `check_no_generated_caches`, `check_no_stale_operator_api`, `check_shell_syntax` | `Native Build` | Automation shell script ('check_release_tree.sh'). |
| `native/mobilefinetuner/scripts/compare_qwen_profile_snapshots.py` | Python | 149 / 6.0 KB | fn: `load`, `floats`, `main` | `CLI Entrypoint` `CLI Tool` | Compare pre-update tensors at exactly the same Qwen parameter/input point. |
| `native/mobilefinetuner/scripts/generate_qwen_hf_fixtures.py` | Python | 393 / 14.6 KB | fn: `generate`, `main` | `CLI Entrypoint` `CLI Tool` | Generate independent Transformers/PEFT references for the native Qwen graph. |
| `native/mobilefinetuner/scripts/generate_tokenizer_hf_golden_fixtures.py` | Python | 218 / 6.8 KB | fn: `env_path`, `model_root`, `has_required_files`, `candidates_for`, `resolve_tokenizer_dir`, `default_cases`, `config_model_type`, `load_hf_tokenizer` (+2 more) | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (10 top-level functions). |
| `native/mobilefinetuner/scripts/lib/asset_paths.sh` | Shell | 214 / 4.7 KB | fn: `mf_dir_has_files`, `mf_dir_has_model_weights`, `mf_print_candidates`, `mf_resolve_existing_dir`, `mf_wikitext_candidates`, `mf_mmlu_candidates`, `mf_model_candidates`, `mf_emit_model_root_candidates` (+3 more) | - | Automation shell script ('asset_paths.sh'). |
| `native/mobilefinetuner/scripts/plot_loss_curve.py` | Python | 120 / 3.6 KB | fn: `parse_log`, `plot_loss_curve`, `main` | `CLI Entrypoint` | Parse training log and plot loss curve Usage: python plot_loss_curve.py &lt;log_file&gt; [output_image] |
| `native/mobilefinetuner/scripts/prepare_arcc_jsonl.py` | Python | 132 / 4.0 KB | fn: `parse_args`, `normalize_example`, `build_record`, `write_split`, `main` | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (5 top-level functions). |
| `native/mobilefinetuner/scripts/prepare_mcq_jsonl.py` | Python | 237 / 7.1 KB | fn: `parse_args`, `task_spec`, `normalize_arc`, `normalize_hellaswag`, `normalize_piqa`, `normalize_mmlu`, `normalize_example`, `build_record` (+3 more) | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (11 top-level functions). |
| `native/mobilefinetuner/scripts/prepare_qnli_jsonl.py` | Python | 251 / 8.3 KB | `class SplitStats`; fn: `md5sum`, `download_qnli`, `extract_qnli`, `truncate_pair`, `build_record`, `iter_tsv_rows`, `convert_split`, `main` | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (8 top-level functions). |
| `native/mobilefinetuner/scripts/pretokenize_wikitext2_gemma.py` | Python | 129 / 4.6 KB | fn: `read_lines`, `pack_tokens`, `resolve_pad_id`, `main` | `CLI Entrypoint` `CLI Tool` | Offline tokenize WikiText-2 with the HF Gemma tokenizer into a single int32 stream. Writes &lt;output_dir&gt;/wt2_gemma_tokens.bin and &lt;output_dir&gt;/meta.json. |
| `native/mobilefinetuner/scripts/requirements-qwen-validation.txt` | Plain Text | 5 / 86 B | - | - | Plain Text — torch==2.10.0 |
| `native/mobilefinetuner/scripts/requirements-qwen35-validation.txt` | Plain Text | 5 / 85 B | - | - | Plain Text — torch==2.10.0 |
| `native/mobilefinetuner/scripts/run_qwen_mac_stability.py` | Python | 745 / 26.4 KB | fn: `parse_args`, `expected_adapters`, `sha256_file`, `on_stop`, `stop_requested`, `write_report`, `atomic`, `record` (+7 more) | `CLI Entrypoint` `CLI Tool` | Run serial native Qwen stability checks on macOS, with pinned binary and reports. |
| `native/mobilefinetuner/scripts/run_training_real_assets.sh` | Shell | 36 / 1.1 KB | fn: `run_case` | - | Automation shell script ('run_training_real_assets.sh'). |
| `native/mobilefinetuner/scripts/run_training_smoke.sh` | Shell | 26 / 869 B | fn: `run_case` | - | Automation shell script ('run_training_smoke.sh'). |
| `native/mobilefinetuner/scripts/test_energy_scheduler.py` | Python | 54 / 3.0 KB | fn: `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Check Qwen scheduler integration with synthetic weights, no external assets. |
| `native/mobilefinetuner/scripts/test_qwen_execution_options.py` | Python | 258 / 9.6 KB | fn: `load_adapter`, `check_close`, `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Validate shared Qwen execution controls; optional generated tiny Qwen3.5 assets. |
| `native/mobilefinetuner/scripts/test_qwen_mac_stability.py` | Python | 166 / 5.8 KB | fn: `wait_status`, `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Exercise the detached macOS stability controller with a tiny native model. |
| `native/mobilefinetuner/scripts/test_qwen_training_cli.py` | Python | 337 / 10.9 KB | fn: `write_model`, `read_csv`, `test_mmlu`, `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Hermetic Qwen CLI checks using tiny deterministic weights; no HF/network needed. |

