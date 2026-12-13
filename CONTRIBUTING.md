# Contributing to NOSIH

Thanks for contributing to **NOSIH** (*"The Personal Intelligence That Grows With You"*, `applicationId = com.nosih.ai`). NOSIH is a local-first, 4-module Android (Kotlin / Jetpack Compose / C++17) + Rust-first monorepo where an on-device AI agent operates the phone through Android's AccessibilityService, hidden `VirtualDisplay`, and local heterogeneous NPU+GPU+CPU models. Because the agent can pay, send, call, and delete on a real device, every change is judged first by what it could do when something goes wrong.

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md](docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md), and the complete **100%-coverage per-file documentation catalog** at [docs/file-catalog/INDEX.md](docs/file-catalog/INDEX.md) before making architectural changes.

## Contents

- [Ways to help](#ways-to-help)
- [Before you start](#before-you-start)
- [Set up your machine](#set-up-your-machine)
- [Run the tests (Gradle, Rust, Companions & Plugins)](#run-the-tests)
- [Rust-first native workspace (`rust/`)](#rust-first-native-workspace)
- [iQOO 16 (`SM8975`) & heterogeneous NPU+GPU+CPU testing](#iqoo-16-sm8975--heterogeneous-npugpucpu-testing)
- [Try it on a device](#try-it-on-a-device)
- [Repository & code map](#repository--code-map)
- [Ground rules](#ground-rules)
- [What each kind of change needs](#what-each-kind-of-change-needs)
- [Add a tool module in 5 steps](#add-a-tool-module-in-5-steps)
- [Add a benchmark or eval task](#add-a-benchmark-or-eval-task)
- [Text and languages](#text-and-languages)
- [Debug tools (debug builds only)](#debug-tools-debug-builds-only)
- [Commits and pull requests](#commits-and-pull-requests)
- [Releasing (maintainers)](#releasing-maintainers)

## Ways to help

| You want to | Do this |
| --- | --- |
| Report a request the agent got wrong | Open a [Failed task](.github/ISSUE_TEMPLATE/failed_task.md) issue with the exact prompt, target app, device/SoC, and model backend. |
| Report an app or engine bug | Open a [Bug report](.github/ISSUE_TEMPLATE/bug_report.md) issue. |
| Report a way to send, pay, call, or delete without asking, or leak a secret | **Do not open a public issue.** Follow [SECURITY.md](SECURITY.md). |
| Suggest something new | Open a [Feature request](.github/ISSUE_TEMPLATE/feature_request.md) issue describing the workflow and frequency. |
| Teach the agent a new ability | [Add a tool module](#add-a-tool-module-in-5-steps) or package an installable plugin in `plugins/`. |
| Calibrate a new SoC or run multi-hour soak benchmarks | Update `app/src/main/assets/nosih_soc_profiles.json` and verify with `nosih-iqoo16-bench`. |
| Refresh per-file documentation | Run `nosih-docgen` to regenerate `docs/file-catalog/INDEX.md`. |

Remove names, phone numbers, addresses, Aadhaar/PAN/UPI identifiers, and tokens from logs and screenshots before posting.

## Before you start

- **Small fixes:** open a focused pull request directly.
- **Larger changes** (a new tool family, provider, NPU/GPU backend, safety gate, or JNI export): open an issue first so design and safety invariants align before implementation.
- **License & Conduct:** contributions are subject to [LICENSE](LICENSE), [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md). Never strip upstream Apache-2.0, MIT, GPL, or LGPL notices under `licenses/`.

## Set up your machine

| Requirement | Notes |
| --- | --- |
| **JDK 17+** | CI uses Temurin 17 (Android Studio bundled JBR works). |
| **Android SDK 36 & 37** | `compileSdk = 37`, `targetSdk = 36`, `minSdk = 30` (Android 11+). |
| **Android NDK `26.1.10909125` & CMake `3.22.1`** | Required to compile `:mft-sdk` (`libnosih_finetuner_jni.so`, 20 JNI exports, C++17 SIMD kernels). |
| **Rust toolchain (2021 edition, `cargo`)** | Required for the native `rust/` workspace (`nosih-audit`, `nosih-e2e`, `nosih-iqoo16-bench`, `nosih-docgen`, `nosih-tools`). |
| **Gradle** | Provided via `./gradlew` (no global install needed). |
| **Python 3.10+ & `adb`** | For `companions/` CLI/Feishu tests, `plugins/build.py`, and device evaluation. |
| **Go 1.23+** | Only needed when building or testing `companions/relay`. |

Configure `ANDROID_HOME` or add a `local.properties` file (git-ignored) in the repository root:

```properties
sdk.dir=/path/to/Android/Sdk
```

Verify the full Android Gradle build:

```bash
./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest
./gradlew :mft-sdk:assembleDebug :app:assembleDebug
```

## Run the tests

### 1. Android / JVM Unit Tests (Gradle)

```bash
./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests "com.nosih.agent.ToolModuleTest"
./gradlew lintDebug lintRelease
```

- Unit tests run with `user.language=en` and `user.country=IN` configured in `app/build.gradle.kts`.
- Agent, tool, and screen logic uses fakes (`FakeDeviceController`, `FakeUserGate`, `InMemoryChatRepository`, `MockWebServer`, and real SQLite via `sqlite-jdbc`).

### 2. Rust-First Native Verification Workspace

```bash
cargo test --manifest-path rust/Cargo.toml --workspace
```

### 3. Companions & Plugins Unit Tests (Python)

Always pass `PYTHONDONTWRITEBYTECODE=1` (or clean `__pycache__` afterward) so no bytecode artifacts pollute the workspace:

```bash
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s plugins -p "test_*.py" -v
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s companions/mika/tests -p "test_*.py" -v
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="companions/mika-feishu/src:companions/mika/scripts" python3 -m unittest discover -s companions/mika-feishu/tests -p "test_*.py" -v
```

For the Go MCP relay (when Go 1.23+ is installed):

```bash
(cd companions/relay && go test ./...)
```

## Rust-First Native Workspace

NOSIH replaces slow legacy Python verification/benchmark runners with a **zero-dependency Rust 2021 native workspace** under `rust/` for millisecond-scale audits and multi-hour sustained soak execution:

| Crate | Path | Purpose |
| --- | --- | --- |
| **`nosih-common`** | `rust/crates/nosih-common` | Shared zero-dependency filesystem, JSON, and verification primitives. |
| **`nosih-audit`** | `rust/crates/nosih-audit` | Multi-threaded implementation of all 18 deep 4-module codebase audit gates (imports, manifests, resources, 20/20 JNI parity, Gradle catalog, and runtime wiring). |
| **`nosih-e2e`** | `rust/crates/nosih-e2e` | High-speed native E2E verifier for SQLite/FTS4 migrations, PII scrubbing, encrypted KG BFS, hybrid RRF, and live hooks. |
| **`nosih-iqoo16-bench`** | `rust/crates/nosih-iqoo16-bench` | Native verification, continuous **iQOO 16 (`SM8975`) multi-hour soak runner**, thermal/ADPF trajectory modeling, and benchmark scorer. |
| **`nosih-docgen`** | `rust/crates/nosih-docgen` | Multi-threaded static analyzer generating the **100%-coverage per-file documentation catalog** (`docs/file-catalog/INDEX.md`). |
| **`nosih-tools`** | `rust/crates/nosih-tools` | Fast native developer tooling and companion CLI utilities. |

Whenever you add, move, or remove files in the repository, regenerate the per-file documentation catalog with `nosih-docgen` so `docs/file-catalog/INDEX.md` stays at **100% file coverage**.

## iQOO 16 (`SM8975`) & Heterogeneous NPU+GPU+CPU Testing

The flagship hardware target is **iQOO 16 (`SM8975`, Qualcomm Snapdragon 8 Elite Extreme Gen 6)** alongside `iQOO 15` (`SM8850`), `iQOO 13` (`SM8750`), `iQOO 16s` (`SM8735`), and 6 additional calibrated profiles in `app/src/main/assets/nosih_soc_profiles.json`:

- **Disaggregated execution:** Hexagon HTP v81+ Element Accelerator dual virtual sessions (`--device HTP0:0,HTP0:1`) for batched MoE prefill (`1,180.0 tok/s` calibrated on `LFM2.5-8B-A1B`), paired with Adreno 850 (`2× Matrix ALU`, `18 MB GMEM`, Vulkan 1.4 / OpenCL 3.0 FP) + All-Big-Core 2+3+3 Oryon (`--cpu-mask 0xFC`, 6 decode threads) for `62.0 tok/s` decode.
- **Multi-hour sustained soak support:** On iQOO 16, enable **Bypass Charging** (100W wired / 40W wireless over the `8,400 mAh` cell) with `8.5K VC Ice Dome Cooling`. NOSIH enforces ADPF `PerformanceHintManager` (`16 ms` target work duration), `40.5°C` soft throttle, and `43.5°C` hard cutoff so multi-hour agent loops and overnight `NSL1` LoRA cycles sustain throughput without battery heat-soak.
- Validate changes against `nosih-iqoo16-bench` (and legacy reference `tests/python/test_heterogeneous_perf.py`) before opening a PR touching `com.nosih.compute`, `com.nosih.llm`, `mft-sdk`, or `nosih_soc_profiles.json`.

## Try it on a device

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On the device:
1. Enable **Settings → Accessibility → NOSIH** (on Android 13+, first grant **Allow restricted settings** in **Settings → Apps → NOSIH → ⋮** for sideloaded APKs).
2. Configure a local model in `/sdcard/Android/data/com.nosih.ai/files/nosih/models/active/` (or an authorized external provider in Settings).
3. Monitor runtime logs via `adb logcat -s NOSIH:* NosihCompute:* NosihNight:*`.

Developer notes:
- `am force-stop com.nosih.ai` disables the AccessibilityService on emulators; re-enable it before debugging taps.
- Avoid polling `uiautomator dump` while an agent run is active (it suppresses AccessibilityService events).
- Debug and release APKs use different signing keys; uninstall before switching variants.
- Release signing reads `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` from `~/.nosih/keystore.properties` (or `RELEASE_*` environment variables).

## Repository & code map

Browse the full **100%-coverage per-file catalog** in [docs/file-catalog/INDEX.md](docs/file-catalog/INDEX.md). High-level layout:

| Directory / Module | Key Packages & Responsibilities |
| --- | --- |
| `app/src/main/java/com/nosih/` | `NosihApp`, `NosihRuntime`, `agent/`, `app/`, `auth/`, `backup/`, `benchmark/`, `bridge/`, `chat/`, `compute/` (`AdaptiveComputeOrchestrator`, `NpuAcceleratorBackend`, `GpuKvCacheOptimizer`, `AdpfThermalPerformanceBridge`), `context/`, `diagnostics/`, `evolution/` (`NightEvolutionEngine`, `NightLoraTrainer`), `kg/`, `learn/`, `llm/` (`LocalOnDeviceModelClient`, `ModelRegistryManager`), `memory/`, `privacy/`, `risk/`, `security/`, `sensor/`, `service/`, `skills/`, `takeover/`, `taskengine/`, `ui/` (`NosihDashboardScreen`, `NosihComputeOptimizationCard`, `TelemetryHudBar`), `vdisplay/`, `vision/`, `voice/`. |
| `nosih-core/src/main/kotlin/com/nosih/core/` | Pure-Kotlin `AgentLoop`, prefix-anchored `SystemPrompt` / `ContextBuilder`, `ContextLimits` (`MOBILE_MOE_16K`), `HistoryPruner`, `ContextCompressor`, `ToolDispatcher`, `ConfirmationGate`, `calls/`, `cap/sandbox/`, `learn/`. |
| `nosih-engine/src/main/java/com/nosih/engine/` | `VirtualDisplay` engine, headless CDP browser, Linux PRoot sandbox, offline Sherpa-ONNX ASR, `NosihInCallService`, `NosihAgentBridge`, MiniApps, MCP server/client, connectors. |
| `mft-sdk/` & `native/mobilefinetuner/` | `NosihFineTuner.java`, `nosih_finetuner_jni.cpp` (**20/20 JNI exports**), 38 C++17 autograd/LoRA operator sources with NEON/AVX2 SIMD & big-core thread pinning, `PowerMonitor`. |
| `rust/crates/` | `nosih-common`, `nosih-audit`, `nosih-e2e`, `nosih-iqoo16-bench`, `nosih-docgen`, `nosih-tools`. |
| `companions/` | `relay/` (Go 1.23 MCP WebSocket relay), `mika/` (Python CLI + Desk web UI + `111` tests), `mika-feishu/` (Feishu bot connector + `55` tests). |
| `plugins/` | `build.py` zip packager (`11` tests), `com.mika.purge-lite`, `mika.translate`, `examples/`. |
| `eval/` | `143` structured JSON device-eval tasks across 11 categories (`barrier`, `impossible`, `irreversible`, `memory`, `miniapp`, `read/content`, `read/shopping`, `read/system`, `skills`, `web`, `write`) + `eval/README.md`. |
| `docs/` | `ARCHITECTURE.md`, `HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md`, `file-catalog/INDEX.md`, site assets. |

## Ground rules

- **Tests first.** Add or update unit tests (Gradle, Rust, or Python) for every behavior change.
- **Safety is non-negotiable.** Any action that pays, deletes, calls, changes security settings, or sends must pass the risk & confirmation gates (`RiskGuard`, `AgentActionPolicy`, `ConfirmationGate`, `PrivacyGuardian`). Never bypass `<untrusted>` taint isolation or UPI/banking human-takeover locks.
- **External text is untrusted data.** Web pages, notifications, and third-party screen text must never trigger unconfirmed writes or inject sure personal memories.
- **Local-first privacy.** Default operating mode is `FULLY_OFFLINE`; secrets stay in Android Keystore (`SecretBox` / `EncryptedStorageCodec`) and are never logged.
- **Keep `gradle/libs.versions.toml` spotless.** Zero unused or broken version, library, or plugin references across `:app`, `:nosih-core`, `:nosih-engine`, and `:mft-sdk`.
- **Keep `NosihFineTuner.java` ↔ `nosih_finetuner_jni.cpp` in exact 1-to-1 JNI parity** (currently `20/20` exports).

## What each kind of change needs

| If you change | Also do this |
| --- | --- |
| A tool's name, description, schema, or order | Update `ToolSpecsPinTest` intentionally — the tool list is part of the KV prefix cache. |
| Agent prompt, context limits, or compression | Run `:nosih-core:test` (including `MobileMoe16kOptimizationTest`) and verify prefix-cache byte stability. |
| Anything that pays, sends, calls, deletes, or changes security | Verify confirmation/takeover cards appear, declining performs zero action, and tainted runs always confirm. |
| JNI exports or C++17 LoRA operators | Verify `20/20` (or updated exact count) JNI parity via `nosih-audit` and compile with `-O3 -Wall -Wextra -Werror -std=c++17`. |
| SoC profiles (`nosih_soc_profiles.json`) or compute planner | Run `nosih-iqoo16-bench` and `tests/python/test_heterogeneous_perf.py`. |
| Added, moved, or deleted repository files | Re-run `nosih-docgen` to keep `docs/file-catalog/INDEX.md` at 100% coverage. |
| Companions (`companions/`) or plugins (`plugins/`) | Run all `unittest` suites with `PYTHONDONTWRITEBYTECODE=1` and verify `0` `__pycache__` leftovers. |

## Add a tool module in 5 steps

Each tool family implements `ToolModule` (`app/src/main/java/com/nosih/agent/ToolModule.kt`):

1. **Create `agent/<Name>Module.kt`** declaring `specs` (name, description, JSON schema) and `run(name, args, context) -> ToolResult`. Inject dependencies through the constructor for fake-based unit testing.
2. **Set `offered` and `userText` accurately.** Mark third-party outputs as non-`userText` so taint tracking activates; route risky actions through `ToolDeps.gate` / `confirming`.
3. **Register in `ToolRegistry.modules`** without reordering existing modules (preserving prompt prefix cache hits).
4. **Add unit tests** covering offer filtering, execution, `ERROR:` formatting, taint propagation, and confirmation decline.
5. **Update `ToolSpecsPinTest`** deliberately if tool specs changed.

## Add a benchmark or eval task

- **Device eval suite (`eval/tasks/<category>/<id>.json`):** `143` JSON tasks across 11 categories split into `tune` (~70%) and `holdout` (~30%). Follow `eval/README.md` for `id`, `partition`, `requires`, `expect`, and `checks`. Never leak device paths or credentials into task JSON files.
- **Graded bench suite (`bench/suites/v2.json`):** Add new tasks with `id`, `category`, `difficulty`, `prompt`, `rubric`, and `cleanup`.
- **iQOO 16 sustained soak scenarios:** Add or calibrate profiles in `nosih-iqoo16-bench` and `app/src/main/assets/nosih_soc_profiles.json`.

## Text and languages

NOSIH supports multi-locale strings across 13 locales (including `en-IN`, `ta-IN`, `hi-IN`, `te-IN`, `kn-IN`, `ko-KR`, `zh-CN`, `ja-JP`, `es-ES`). Keep `tr(en, ko)` pairs and XML string resources synchronized; verify with `tools/i18n/` checks when editing UI strings.

## Debug tools (debug builds only)

When the AccessibilityService is connected on a debug build (`DUMP` permission / `adb shell`):

```bash
adb shell am broadcast -a com.nosih.ai.DEBUG_DUMP
adb shell am broadcast -a com.nosih.ai.DEBUG_TAP --ei index 3
adb shell am broadcast -a com.nosih.ai.DEBUG_SHOT
adb shell am broadcast -a com.nosih.ai.DEBUG_OVERLAY --es mode show --es text "a|b"
adb shell am broadcast -a com.nosih.ai.DEBUG_OVERLAY --es mode hide
```

## Commits and pull requests

Write concise imperative commit messages explaining *what* changed and *why*. Before opening a pull request:

- [ ] `./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest lintDebug lintRelease assembleDebug` passes.
- [ ] `cargo test --manifest-path rust/Cargo.toml --workspace` passes (when `rust/` is present).
- [ ] Companion & plugin Python `unittest` suites pass with zero `__pycache__` committed.
- [ ] `docs/file-catalog/INDEX.md` is updated via `nosih-docgen` if files were added/removed.
- [ ] No new path bypasses confirmation/risk gates or logs personal/secret data.

PRs touching safety gates, manifests, JNI/C++17, `rust/`, Gradle files, or `.github/` are automatically tagged `safety-review` by [`.github/labeler.yml`](.github/labeler.yml).

## Releasing (maintainers)

1. Increment `versionCode` and update `versionName` in `app/build.gradle.kts` (and `VERSION_NAME` in `nosih-engine/build.gradle.kts`).
2. Update `CHANGELOG.md`, `CITATION.cff`, `TEST_REPORT.md`, and regenerate `docs/file-catalog/INDEX.md` via `nosih-docgen`.
3. Push to `main` and trigger **Actions → Release** (`.github/workflows/release.yml`), which runs 4-module tests + `lintRelease`, builds and signs the APK with repository secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`), verifies certificate SHA-256 and `versionName`, and drafts `NOSIH.apk` + `NOSIH.apk.sha256`.
4. Publish the draft release and verify **Release check** (`.github/workflows/release-check.yml`) passes cleanly.
