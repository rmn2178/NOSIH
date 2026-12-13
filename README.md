# NOSIH — The Personal Intelligence That Grows With You

> **NOSIH Personal Intelligence (NPI)** · **iQOO Builders Cup**  
> *"ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."*

**NOSIH** (`v2.0.0-nosih`, `applicationId = com.nosih.ai`) is a full-scale, privacy-preserving, self-evolving, local-first agentic personal intelligence platform for Android smartphones built for the **iQOO Builders Cup**.

- **Complete 17-Section Project Concept & Traceability Map:** [docs/NOSIH_PROJECT_CONCEPT.md](docs/NOSIH_PROJECT_CONCEPT.md)
- **Master Architecture & Heterogeneous Compute Plan:** [NOSIH_MASTER_PLAN.md](NOSIH_MASTER_PLAN.md)
- **iQOO 16 (`SM8975`) Heterogeneous NPU + GPU + CPU Roofline Analysis:** [docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md](docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md)
- **100%-Coverage Per-File Documentation Catalog:** [docs/file-catalog/INDEX.md](docs/file-catalog/INDEX.md)

## 1. 17-Section NOSIH Personal Intelligence (NPI) Pillars

NOSIH unifies all 17 architectural sections documented in [docs/NOSIH_PROJECT_CONCEPT.md](docs/NOSIH_PROJECT_CONCEPT.md) into a single local-first Android operating layer:

- **Strict Local-First Privacy (3 Operating Modes, 8 Security Controls):** Defaults strictly to `FULLY_OFFLINE` (`LOCAL_PLUS_INTERNET` and `EXTERNAL_API_AUTHORIZED` require explicit user opt-in; zero silent cloud fallback), with AndroidKeyStore AES-256-GCM vaults, banking/UPI hard-locks, global *Pause All Sensors & Agents* kill switch, adapter rollback, and Hard Wipe + SQLite `VACUUM` (`PrivacyGuardian.kt`).
- **8 Specialized Local Model Roles:** Coordinated by `LocalMultiModelOrchestrator` across `MAIN_LLM` (`LFM2.5-8B-A1B Q4_K_M` 8.3B/1.5B MoE + Qwen/Gemma fallbacks), `VISION_VLM`, `OCR_ENGINE`, `SPEECH_TO_TEXT` (offline Sherpa-ONNX), `TEXT_TO_SPEECH`, `EMBEDDING` (128-dim `LocalEmbedder`), `CLASSIFIER`, and `LORA_ADAPTER` (`ModelRegistryManager.kt`).
- **Universal Device Interaction & 7 Sensor Domains:** Camera selfie + document OCR deadline extraction, photo/file search, DND control, and per-sensor privacy boundaries across `MICROPHONE`, `CAMERA`, `LOCATION` (strict opt-in `false` + visible indicator), `ACCELEROMETER`, `GYROSCOPE`, `AMBIENT_LIGHT`, and `BATTERY_THERMAL` (`SensorIntelligenceEngine.kt`, `CameraDocumentIntelligenceEngine.kt`).
- **6-State Persistent Cross-App Agents:** `PENDING`, `RUNNING`, `WAITING_FOR_PERMISSION`, `PAUSED`, `COMPLETED`, `FAILED` with AES-256-GCM encrypted checkpoints, WorkManager crash/reboot recovery, and built-in Message Intelligence, Autonomous Research, and Project Commitment Tracker workflows (`TaskCheckpointStore.kt`, `NosihTaskCoordinator.kt`, `NosihTaskRecoveryWorker.kt`, `MultiStepTaskEngine.kt`).
- **Night Intelligence (8 Tasks + 8 Adaptive Controls + Learning History) & Real C++17 LoRA Fine-Tuning:** Overnight consolidation, encrypted PKG updates, Ebbinghaus decay, PII/OTP-scrubbed dataset generation, frozen-base C++17 LoRA (`q/k/v/o_proj`), holdout/rollback evaluation, eligible task continuation, and transparent `LearningHistorySummary` (`NightEvolutionEngine.kt`, `NightSchedulePolicy.kt`, `NosihFineTuner.java`).
- **Honest Android Integration Boundaries:** Explicit runtime separation between **Level 1 (`LEVEL_1_NOSIH_APK`)** user-authorized public Android APIs (6 mechanisms) and **Level 2 (`LEVEL_2_IQOO_OEM`)** future platform-signed OEM capabilities (3 privileged services) (`AndroidIntegrationBoundary.kt`).
- **10-Step iQOO Builders Cup Live Showcase & Dual-Adapter Proof:** Culminates in `PersonalizedStyleComparisonEngine` training **Persona A (`persona_a_concise.nsl1`)** vs **Persona B (`persona_b_tanglish.nsl1`)** from identical frozen base weights (`BuildersCupDemoOrchestrator.kt`).

## 2. 4-Module Android + Native C++17 + Rust-First Monorepo Architecture

| Module / Directory | Role & Scope |
| --- | --- |
| **`:app`** (`com.nosih.*`) | Jetpack Compose UI, 6-tab NOSIH Intelligence Hub (`NosihDashboardScreen`), Accessibility + `VirtualDisplay` phone control, SQLite/FTS4 memory (`ChatDbSchema` v10, `31` tables), encrypted Personal Knowledge Graph, `LocalMultiModelOrchestrator`, `PrivacyGuardian`, `SensorIntelligenceEngine`, `AndroidIntegrationBoundary`, `AdaptiveComputeOrchestrator`, `NightEvolutionEngine`, `PersonalizedStyleComparisonEngine`, `BuildersCupDemoOrchestrator`, and `app/src/main/assets/nosih_soc_profiles.json` (`10` calibrated SoC profiles). |
| **`:nosih-core`** (`com.nosih.core.*`) | Pure-Kotlin cross-app `AgentLoop`, `ContextLimits.MOBILE_MOE_16K`, `HistoryPruner`, `ContextCompressor.forMobileMoe16k()`, `ToolDispatcher`, `ConfirmationGate`, `IrreversibleDetector`, `49` app playbooks, route replay, triggers, and OpenTelemetry trace schemas. |
| **`:nosih-engine`** (`com.nosih.engine.*`) | Android execution engine: hidden `VirtualDisplay` (`2→10 FPS` adaptive), headless WebView CDP browser, Linux PRoot sandbox (`rootfs.tar.xz`, `libproot.so`), offline Sherpa-ONNX ASR (`sherpa-onnx-2.0.3-static.aar`), AI phone calls (`NosihInCallService`), MiniApps, MCP server/client, connectors, and `NosihAgentBridge`. |
| **`:mft-sdk`** (`com.nosih.mft.*`) + `native/mobilefinetuner/` | Native C++17 on-device LoRA training, `38` operator sources + `nosih_finetuner_jni.cpp` (**20/20 JNI exports** matched to `NosihFineTuner.java`), ARM64 NEON/AVX2 cache-blocked GEMM (`12.12×–18.52×` faster LoRA steps), big-core `sched_setaffinity` pinning, `PowerMonitor` thermal/battery throttling, and atomic `NSL1` checkpoint export/reload. |
| **`rust/`** (Rust-First Native Workspace) | Zero-dependency Rust 2021 native workspace replacing slow Python runners: **`nosih-audit`** (18 codebase & NPI concept gates), **`nosih-e2e`** (SQLite/KG/RRF/wiring), **`nosih-iqoo16-bench`** (6-gate hardware/concept verify + multi-hour soak + scorer), **`nosih-docgen`** (100%-coverage `docs/file-catalog/INDEX.md`), **`nosih-tools`** (`i18n-check`, `mcp-check`, `plugins-verify`, `release-check`, `logs`, `companion`), and **`nosih-common`**. |
| **`companions/`**, **`plugins/`**, **`eval/`**, **`licenses/`** | Go MCP WebSocket relay (`companions/relay`), Python CLI & Desk UI (`companions/mika`), Feishu connector (`companions/mika-feishu`), installable plugin SDK & packager (`plugins/`), `143` structured evaluation JSON tasks + guide (`eval/`, `144` files), and preserved Apache-2.0/MIT/GPL/LGPL notices (`licenses/`, `THIRD_PARTY_NOTICES.md`). |

## 3. Flagship iQOO 16 (`SM8975`) Heterogeneous NPU + GPU + CPU Optimization & Multi-Hour Soak Support

NOSIH targets **`LiquidAI/LFM2.5-8B-A1B`** (`Q4_K_M` `5.16 GB` / `Q4_0` `4.84 GB`, 8.3B total / 1.5B active MoE, 18 O(1) gated-convolution + 6 GQA layers) with disaggregated **NPU prefill + GPU/Big-Core decode** across **10 calibrated SoC profiles** in `app/src/main/assets/nosih_soc_profiles.json` — led by the flagship **iQOO 16 (`SM8975`, Qualcomm Snapdragon 8 Elite Extreme Gen 6)**:

| Hardware Dimension | iQOO 16 (`SM8975`) Flagship Configuration in NOSIH |
| --- | --- |
| **SoC & Cooling** | 2nm TSMC **Snapdragon 8 Elite Extreme Gen 6 (`SM8975`)**, iQOO Q4 supercomputing chip, **8.5K VC Ice Dome Cooling**, `12/16 GB` LPDDR5X Ultra Pro (`102.4 GB/s`), UFS 4.1, Android 17 / OriginOS 7. |
| **NPU Prefill** | **Hexagon HTP v81+ with Element Accelerator** (`+50%` shared memory, `+35%` perf, `+33%` perf/W) using dual virtual sessions (`--device HTP0:0,HTP0:1`) to avoid the 3.5 GB VA cliff — calibrated at **`1,180.0 tok/s`** prefill on `LFM2.5-8B-A1B` (`5,755 tok/s` 3B dense). |
| **GPU & CPU Decode** | **Adreno 850** (`2× Matrix ALU cores`, `18 MB GMEM`, Vulkan 1.4 / OpenCL 3.0 FP) paired with **All-Big-Core 2+3+3 Oryon** (`2× 5.01 GHz` Prime + `3× 4.03 GHz` Perf + `3× 3.74 GHz` Mid) pinning `6` decode threads (`--cpu-mask 0xFC`) while reserving `2× 3.74 GHz` cores for Android 17 UI — calibrated at **`62.0 tok/s`** sustained decode with optional `LFM2.5-8B-A1B-DSpark-Q4_K_M` (`191 MB`) speculative drafting. |
| **KV-Cache & Prefix Reuse** | `-fa on -ctk q8_0 -ctv q8_0 --cache-reuse 256` holds 16,384-token KV cache to **`102.0 MiB`** (`-46.9%` vs FP16; `54.0 MiB` in `q4_0`), paired with `PromptPrefixCacheManager` SHA-256 prefix pinning. |
| **Multi-Hour Sustained Soak** | Exploits iQOO 16's **`8,400 mAh` battery + 100W wired / 40W wireless + Bypass Charging** and **Android ADPF** (`adpf_target_work_duration_ns = 16,000,000 ns`, `40.5°C` soft throttle / `43.5°C` hard cutoff) for continuous multi-hour agentic and overnight `NSL1` LoRA soak sessions without battery heat-soak or thermal collapse. |

Additional calibrated profiles include **iQOO 15 (`SM8850`, `890 / 54 tok/s`)**, **iQOO 13 (`SM8750`, `650 / 42 tok/s`)**, **iQOO 16s (`SM8735`, `480 / 35 tok/s`)**, **iQOO 12 (`SM8650`, `460 / 34 tok/s`)**, **Dimensity 9400 (`MT6991`, `580 / 40 tok/s`)**, **iQOO Neo 9S Pro+ (`MT6989`, `410 / 31 tok/s`)**, **iQOO Z9 Turbo (`SM8635`, `310 / 26 tok/s`)**, **Snapdragon 7+ Gen 3 (`SM7675`, `260 / 22 tok/s`)**, and **`GENERIC_8GB_ARM64` (`145 / 16.5 tok/s`)**.

## 4. Building Locally (Android Studio / Gradle / NDK)

Requires **JDK 17**, **Android SDK 37** (`compileSdk = 37`, `targetSdk = 36`, `minSdk = 30`), **NDK `26.1.10909125`**, and **CMake `3.22.1`**:

```bash
./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest :mft-sdk:assembleDebug :app:assembleDebug
```

Push a local model directory (`LFM2.5-8B-A1B` GGUF or Gemma-3 / Qwen safetensors) onto your Android device:

```bash
adb shell mkdir -p /sdcard/Android/data/com.nosih.ai/files/nosih/models/active
adb push ./LFM2.5-8B-A1B-Q4_K_M.gguf /sdcard/Android/data/com.nosih.ai/files/nosih/models/active/
```

## 5. Automated Verification Suites

```bash
# 1. Rust-first native audit, E2E, iQOO 16 verify/soak bench, tools & docgen (0 warnings)
RUSTFLAGS="-D warnings" cargo test --manifest-path rust/Cargo.toml --workspace --offline
RUSTFLAGS="-D warnings" cargo build --manifest-path rust/Cargo.toml --workspace --release --offline
./rust/target/release/nosih-audit
./rust/target/release/nosih-e2e
./rust/target/release/nosih-iqoo16-bench verify
./rust/target/release/nosih-iqoo16-bench soak --hours 4 --mode matrix --dry-run
./rust/target/release/nosih-tools i18n-check && ./rust/target/release/nosih-tools mcp-check && ./rust/target/release/nosih-tools plugins-verify && ./rust/target/release/nosih-tools release-check

# 2. Companion, Plugin, Bench & Tooling Python unit test suites
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s plugins -p "test_*.py" -v
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s companions/mika/tests -p "test_*.py" -v
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="companions/mika-feishu/src:companions/mika/scripts" python3 -m unittest discover -s companions/mika-feishu/tests -p "test_*.py" -v
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s bench -p "test_bench.py" -v

# 3. Legacy Python verification reference runners
PYTHONDONTWRITEBYTECODE=1 python3 tests/python/audit_nosih_codebase.py
PYTHONDONTWRITEBYTECODE=1 python3 tests/python/test_nosih_e2e.py
PYTHONDONTWRITEBYTECODE=1 python3 tests/python/test_heterogeneous_perf.py
```

See **`TEST_REPORT.md`** for full verification results, native C++17 SIMD/LoRA benchmarks, iQOO 16 (`SM8975`) calibrated envelopes, and companion/plugin test logs. See **`THIRD_PARTY_NOTICES.md`** and **`licenses/THIRD_PARTY_NOTICES.md`** for preserved Apache-2.0, MIT, GPL, and LGPL attributions.
