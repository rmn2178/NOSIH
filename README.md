<p align="center">
  <img src="assets/readme/nosih-hero-banner.png" alt="NOSIH — On-Device Android Personal Intelligence" width="100%" />
</p>

<h1 align="center">NOSIH Personal Intelligence</h1>

<p align="center">
  <strong><em>The Personal Intelligence That Grows With You.</em></strong><br/>
  A sovereign, local-first Android AI operating layer combining 8-role on-device model orchestration, a 6-state persistent background task engine, an AES-256-GCM Personal Knowledge Graph, and a native C++17 LoRA fine-tuning architecture.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-API%2030--37-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 30-37" />
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.5.0" />
  <img src="https://img.shields.io/badge/C%2B%2B17-NDK%2026-00599C?style=flat-square&logo=cplusplus&logoColor=white" alt="C++17 / NDK 26" />
  <img src="https://img.shields.io/badge/Arch-ARM64--v8a-5BE2FF?style=flat-square&logo=arm&logoColor=08090C" alt="ARM64-v8a" />
  <img src="https://img.shields.io/badge/License-MIT%20%2B%20Apache--2.0-8B7CFF?style=flat-square" alt="License: MIT + Apache-2.0" />
  <img src="https://img.shields.io/badge/Unit%20Tests-12%2C327%20Passing-10B981?style=flat-square" alt="12,327 Unit Tests Passing" />
  <img src="https://img.shields.io/badge/Android%20Lint-0%20Errors-10B981?style=flat-square" alt="0 Lint Errors" />
</p>

<p align="center">
  <a href="#project-implementation-status">Implementation Status</a> ·
  <a href="#table-of-contents">Table of Contents</a> ·
  <a href="#obsidian-neural-ui-showcase">UI Showcase</a> ·
  <a href="#core-implemented-pillars">Core Pillars</a> ·
  <a href="#architectural-innovations--planned-roadmap">Roadmap</a> ·
  <a href="#system-architecture--module-reference">Architecture</a> ·
  <a href="#visual-architecture--concept-gallery">Gallery</a> ·
  <a href="#security-audit--verification-scorecard">Verification</a> ·
  <a href="#quick-start-build-test--release-guide">Quick Start</a> ·
  <a href="docs/NOSIH_TECHNICAL_ABSTRACT.md">Technical Abstract</a>
</p>

<p align="center">
  <img src="assets/readme/nosih-neural-pulse.gif" alt="NOSIH Obsidian Neural Telemetry Strip" width="100%" />
</p>

---

## Project Implementation Status

> [!IMPORTANT]
> **Honest Scope & Engineering Status — Read First**
>
> - **✅ Implemented Today (Verified Core)**: The **core on-device AI runtime** (8-role local model orchestration, inference execution, fail-closed `PrivacyGuardian` guardrails, AES-256-GCM vault, native C++17/JNI LoRA operator engine, and Obsidian Neural Jetpack Compose UI) and the **persistent background task execution engine** (canonical 6-state autonomous task coordinator, `NosihTaskService` foreground lifecycle, AES-256-GCM encrypted checkpoints, WorkManager reboot recovery, charging/idle triggers, and `HumanTakeoverController` multi-task approval queue) are **implemented, compiled, and verified** (`12,327` passing unit tests, `0` lint errors, `39/39` NDK 26 C++17 units).
> - **🚧 Planned / Needs Implementation (Ecosystem & Production Rollout)**: The **remaining ecosystem features**—including the full production rollout of overnight Night Intelligence LoRA fine-tuning workflows, additional app playbooks beyond the initial set, expanded external/cloud connectors, OEM `LEVEL_2_IQOO_OEM` hardware integrations, multi-device encrypted sync, and community MiniApp/plugin marketplace experiences—are **scaffolded or designed in the architecture and still need to be built and completed**.

<p align="center">
  <img src="assets/readme/graph-implementation-status.png" alt="NOSIH Project Implementation Status & Roadmap Readiness" width="100%" />
</p>

### Implemented vs. Needs Implementation Matrix

| Subsystem / Capability | Status | Current Reality in Repository | Remaining Work Required |
| :--- | :--- | :--- | :--- |
| **Core On-Device AI Runtime** | `✅ Implemented` | `LocalMultiModelOrchestrator`, `ModelRegistryManager`, `ContextBudgetAdvisor`, SHA-256 `cache_prompt` pinning, Sherpa-ONNX 2.0.3 offline ASR, ML Kit OCR, 128-d `LocalEmbedder` | Expand device-specific GGUF/quantization auto-tuning profiles across wider mid-tier fleet |
| **Persistent Background Task Engine** | `✅ Implemented` | `NosihTaskCoordinator` 6-state machine, `NosihTaskService`, encrypted `NosihTaskCheckpoint`, `NosihTaskRecoveryWorker` reboot recovery, charging/idle triggers, `HumanTakeoverController` | Add long-horizon multi-day workflow templates and richer visual step replay |
| **3-Tier PrivacyGuardian & Vault** | `✅ Implemented` | `FULLY_OFFLINE` strict loopback default, `LOCAL_PLUS_INTERNET`, `EXTERNAL_API_AUTHORIZED`, AndroidKeyStore AES-256-GCM (`SecretBox`), `.nosihbak` backups, Global Kill Switch, Hard Wipe + `VACUUM` | Hardware StrongBox attestation telemetry dashboard & automated audit export |
| **Obsidian Neural UI System** | `✅ Implemented` | Dual-theme Jetpack Compose system (Obsidian Dark + Platinum Light), WCAG AA contrast tokens, lifecycle-paused telemetry, single-process terminal integration | Additional Glance widget variants and accessibility screen-reader refinements |
| **Native C++17 LoRA Operator Engine** | `✅ Implemented` | `:mft-sdk` + `native/mobilefinetuner/operator` (`38` C++17 sources, `20/20` JNI exports, `39/39` NDK 26 units, runtime NEON/DOTPROD dispatch, AdamW, `.nsl1` I/O) | Full device-farm thermal/latency soak telemetry across non-Snapdragon SoCs |
| **Test & Static Analysis Gate** | `✅ Implemented` | `12,327` passing unit tests (`1,409` suites), `0` Android Lint errors, `1,276/1,276` XML/JSON schema checks, `20/20` JNI parity | Expand instrumented UI/on-device benchmark automation in CI |
| **End-to-End Night Training UX** | `🚧 Planned / Needs Implementation` | Core engine (`NightEvolutionEngine`, `NightDatasetBuilder`, `EvolutionEvaluator`, `NightSchedulePolicy`) and native kernels exist | Build full production overnight scheduling UX, user-facing adapter diff inspector, and automated multi-night regression telemetry |
| **Expanded App Playbooks** | `🚧 Planned / Needs Implementation` | Core playbook runner and initial `49` playbook definitions exist in `:nosih-core` | Harden selectors across Android OEM skins, add community playbook authoring & automated UI drift detection |
| **OEM Level-2 Hardware Integration** | `🚧 Planned / Needs Implementation` | Explicit `AndroidIntegrationBoundary` separating `LEVEL_1_NOSIH_APK` from `LEVEL_2_IQOO_OEM` | Requires OEM platform signing keys, vendor Hexagon HTP/Bypass Charging HAL integration, and privileged system hooks |
| **Expanded External / Cloud Connectors** | `🚧 Planned / Needs Implementation` | SSRF-hardened clients (`DirectFetch`, `SkillFetch`, `McpOAuth`, `SlackApi`, `DiscordApi`) and fail-closed guards implemented | Build user-facing OAuth connector hub, token lifecycle management UI, and additional productivity integrations |
| **Plugin & MiniApp Ecosystem** | `🚧 Planned / Needs Implementation` | Sandboxed headless WebView CDP, PRoot Linux runtime, and MiniApp host scaffolding exist | Build signed plugin packaging, permission manifest review UI, and community MiniApp registry |
| **Multi-Device Sync** | `🚧 Planned / Needs Implementation` | Portable encrypted `.nosihbak` manual backup/restore implemented | Build E2EE peer-to-peer / zero-knowledge delta sync across user-owned Android devices |

---

## Table of Contents

1. [Project Implementation Status](#project-implementation-status)
2. [Vision & Design Philosophy](#vision--design-philosophy)
3. [Obsidian Neural UI Showcase](#obsidian-neural-ui-showcase)
4. [Core Implemented Pillars](#core-implemented-pillars)
   - [4.1 Core AI Runtime & 8-Role Model Orchestration](#41-core-ai-runtime--8-role-model-orchestration)
   - [4.2 Persistent Background Task Engine](#42-persistent-background-task-engine)
   - [4.3 3-Tier PrivacyGuardian & Cryptographic Vault](#43-3-tier-privacyguardian--cryptographic-vault)
5. [Architectural Innovations & Planned Roadmap](#architectural-innovations--planned-roadmap)
   - [5.1 Hybrid Memory & 2-Hop Personal Knowledge Graph](#51-hybrid-memory--2-hop-personal-knowledge-graph)
   - [5.2 Night Intelligence & Native C++17 On-Device LoRA Engine](#52-night-intelligence--native-c17-on-device-lora-engine)
   - [5.3 Heterogeneous Mobile Compute Scheduling](#53-heterogeneous-mobile-compute-scheduling)
   - [5.4 Autonomous Sandbox, MCP, & Security Hardening](#54-autonomous-sandbox-mcp--security-hardening)
6. [System Architecture & Module Reference](#system-architecture--module-reference)
7. [Visual Architecture & Concept Gallery](#visual-architecture--concept-gallery)
8. [Security, Audit & Verification Scorecard](#security-audit--verification-scorecard)
9. [Quick Start, Build, Test & Release Guide](#quick-start-build-test--release-guide)
10. [Contributing & Feature Roadmap](#contributing--feature-roadmap)
11. [License & Third-Party Attributions](#license--third-party-attributions)

---

## Vision & Design Philosophy

Modern smartphones hold the richest private context of a user's daily life—messages, schedules, documents, photos, notes, and personal routines—yet nearly every mainstream mobile assistant treats the handset as a stateless dumb terminal for remote cloud APIs. Sending sensitive context off-device introduces network latency, recurring inference bills, broken offline workflows, and irreversible privacy leakage.

**NOSIH Personal Intelligence (NPI)** flips that paradigm around four non-negotiable engineering principles:

1. **Local-First Sovereignty by Default (`✅ Implemented`)**: NOSIH boots in strict `FULLY_OFFLINE` mode. A fail-closed OkHttp interceptor blocks non-loopback network egress unless the user explicitly elevates to `LOCAL_PLUS_INTERNET` or `EXTERNAL_API_AUTHORIZED`. There is **zero silent cloud fallback** when local compute is busy or offline.
2. **Persistent, Recoverable Agency (`✅ Implemented`)**: Real mobile tasks span minutes or hours across app switches, lock screens, and process kills. Rather than single-turn chat replies, NOSIH persists task state in an AES-256-GCM encrypted 6-state machine with automatic WorkManager reboot recovery and a human-in-the-loop takeover queue for irreversible actions.
3. **Play Protect & Public-API Honesty (`✅ Implemented`)**: NOSIH operates strictly inside documented, user-authorized Android public API boundaries (`LEVEL_1_NOSIH_APK`)—no hidden private API reflection, no silent accessibility abuse, and no invasive background surveillance. Privileged OEM hooks (`LEVEL_2_IQOO_OEM`) are explicitly quarantined behind a separate architectural boundary (`🚧 Planned / Needs Implementation`).
4. **Obsidian Neural Visual Craft & Power Discipline (`✅ Implemented`)**: Every screen is built in Jetpack Compose for AMOLED legibility, WCAG AA contrast, zero offscreen animation drain, and lifecycle-paused telemetry.

### Architectural Differentiation

| Dimension | Cloud AI Assistants | Basic On-Device LLM Apps | NOSIH Personal Intelligence (NPI) |
| :--- | :--- | :--- | :--- |
| **Default Execution** | Cloud-mandatory | Local inference only | **Strict `FULLY_OFFLINE` default** (`✅ Implemented`); zero silent cloud fallback |
| **Background Agency** | Limited OS intents | Single-turn chat only | **6-state persistent task engine**, encrypted checkpoints & WorkManager recovery (`✅ Implemented`) |
| **Memory Architecture** | Server-side logs | Flat vector/text chunks | **SQLite v10 + FTS4 + 128-d + 2-hop AES-256-GCM PKG** via RRF (`k=60`) with provenance (`✅ Implemented`) |
| **Model Adaptation** | Static global weights | Frozen base weights | **Native C++17 LoRA engine (`:mft-sdk`)** (`✅ Native Implemented`; overnight UX `🚧 Planned`) |
| **Hardware Utilization** | Server GPU clusters | Generic CPU threads | **10 SoC profiles, `Q8_0` KV, ADPF thermal pacing** (`✅ Core`; OEM Level-2 `🚧 Planned`) |
| **Integration Honesty** | Opaque permissions | Unscoped overlays | **Explicit `LEVEL_1_NOSIH_APK` vs. `LEVEL_2_IQOO_OEM` boundary** (`✅ Implemented`) |

---

## Obsidian Neural UI Showcase

<p align="center">
  <img src="assets/readme/nosih-ui-showcase.png" alt="NOSIH Obsidian Neural 3-Phone Showcase — PrivacyGuardian, Assistant Core, and Night Intelligence" width="100%" />
</p>

NOSIH ships with the **Obsidian Neural** Jetpack Compose design system (`✅ Implemented`), engineered for flagship AMOLED displays, daylight clarity, and strict battery discipline across both dark and light themes.

### Design Token System (Obsidian Dark vs. Platinum Light)

| Semantic Role | Obsidian Dark (`Default`) | Platinum Light (`Daytime`) | Usage & Component Binding |
| :--- | :--- | :--- | :--- |
| **Canvas Background** | `#08090C` | `#F4F6FA` | Primary viewport backdrop; true-black-adjacent AMOLED power savings |
| **Elevated Card / Squircle** | `#101218` | `#FFFFFF` | Task cards, model status tiles, PrivacyGuardian mode selectors |
| **Hairline Border / Divider** | `#262D3D` | `#DCE3EE` | `1dp` metallic card contours, table separators, pill outlines |
| **Primary Typography** | `#F2F5FA` | `#0F172A` | Headlines, assistant responses, active task titles (`> 14:1` contrast) |
| **Secondary / Metadata Text** | `#9AA6BA` | `#475569` | Timestamps, token budgets, provenance tags (WCAG AA verified) |
| **Ice-Cyan Accent** | `#5BE2FF` | `#0284C7` | Active local inference, streaming tokens, FTS4/RRF memory retrieval |
| **Neural Violet Accent** | `#8B7CFF` | `#6D28D9` | Night Intelligence, LoRA adapter status, heterogeneous compute pills |
| **Verified Emerald** | `#10B981` | `#059669` | `FULLY_OFFLINE` lock badge, AES-256-GCM vault verified, passing gates |
| **Caution Amber / Alert Coral** | `#F59E0B` / `#FF6B7A` | `#D97706` / `#DC2626` | `WAITING_FOR_PERMISSION` prompts, UPI hard-lock warnings, thermal ceilings |

### UX & Power Engineering Highlights (`✅ Implemented`)

- **WCAG AA Contrast Verification**: All foreground/background pairs across dark and light themes—including muted captions, pill badges, and confirmation gates—meet or exceed WCAG 2.1 AA contrast ratios (`>= 4.5:1` for normal text, `>= 3.0:1` for large text and UI controls).
- **Zero Offscreen Animation Drain**: Pulsing inference indicators, neural telemetry strips, and progress rings automatically pause via Compose lifecycle observers (`LifecycleEventEffect`) whenever a screen moves offscreen or the device locks.
- **Single-Process Terminal Integration**: Built-in PRoot Linux sandbox and diagnostic console views render inside the app's unified single-process Compose surface without spawning redundant heavyweight UI processes, preserving RAM for the `MAIN_LLM` KV cache.
- **Glance Home-Screen Widgets**: Lightweight Jetpack Glance surfaces display active background task status, quick voice capture, and live `PrivacyGuardian` mode locks without waking the main inference runtime.

---

## Core Implemented Pillars

This section details the **core subsystems implemented and verified today** across `:app`, `:nosih-core`, `:nosih-engine`, and `:mft-sdk`.

### 4.1 Core AI Runtime & 8-Role Model Orchestration

**Status:** `✅ Implemented` (`LocalMultiModelOrchestrator`, `ModelRegistryManager`, `ContextBudgetAdvisor`)

NOSIH coordinates eight specialized on-device model roles under a unified RAM and context budget. Rather than loading one monolithic model for every modality, `LocalMultiModelOrchestrator` dynamically loads, pins, or evicts specialized engines based on active task requirements and available memory.

| Model Role (`SpecializedModelRole`) | Primary / Runtime Target | Quantization / Footprint | Key Capabilities & Fallback Path |
| :--- | :--- | :--- | :--- |
| **`MAIN_LLM`** | **`LFM2.5-8B-A1B Q4_K_M`** MoE (`8.3B` total / `1.5B` active) | `Q4_K_M` weights + `Q8_0` KV (`102 MiB` @ 16k) | Primary reasoning, tool calling, and multi-step planning (`16,384` optimal / `32,768` max context); automatic **`Qwen2.5-1.5B-Q4`** and **`Gemma-3-1B-Q4`** fallbacks on memory-constrained devices |
| **`VISION_VLM`** | On-device multimodal VLM | Quantized vision encoder + projector | Screen understanding, camera visual Q&A, and UI state grounding |
| **`OCR_ENGINE`** | On-device ML Kit OCR | Bundled offline recognizer | Offline document, receipt, bill, and exam-deadline extraction into `ReminderProposal`s with IFSC/UPI secret blocking |
| **`SPEECH_TO_TEXT`** | **Sherpa-ONNX 2.0.3** (`sherpa-onnx-2.0.3-static.aar`) | Thread-capped int8 ONNX | Fully offline streaming ASR with barge-in across 9+ languages (`en-IN`, `ta-IN`, `hi-IN`, `te-IN`, `kn-IN`, `ko-KR`, `zh-CN`, `ja-JP`, `es-ES`) |
| **`TEXT_TO_SPEECH`** | Local neural / Android TTS | Low-latency PCM pipeline | Spoken assistant replies, hands-free briefings, and conversational voice continuity |
| **`EMBEDDING`** | `LocalEmbedder` (128-d FNV-1a) | Zero-allocation Kotlin | Deterministic 128-dimensional dense vectors for hybrid memory cosine similarity |
| **`CLASSIFIER`** | Local intent & safety classifier | Lightweight local scorer | Proactive message triage, irreversible-action screening, and tool-routing classification |
| **`LORA_ADAPTER`** | `.nsl1` personalized adapter | Low-rank `r/α` delta weights | Hot-swappable adapter slot for frozen-base personalization (`q/k/v/o_proj`); runtime loader implemented, full overnight UX on roadmap (`🚧 Planned`) |

#### SHA-256 `cache_prompt` Prefix Pinning & KV Cache Efficiency

Multi-turn agent loops repeatedly send the same system prompt, tool definitions, and pinned user profile. `LocalMultiModelOrchestrator` hashes the static prompt prefix with **SHA-256** and pins the corresponding KV state (`cache_prompt`), skipping redundant prefill compute on every subsequent turn. Pairing `Q4_K_M` MoE weights (`8.3B` total / `1.5B` active parameters—`81.9%` sparse activation) with **`Q8_0` quantized KV cache** cuts context RAM in half compared to FP16:

<p align="center">
  <img src="assets/gif_01_hero_neural_silicon.gif" alt="NOSIH Silicon Engine — On-Device Throughput & Zero-Cloud Telemetry" width="100%" />
</p>

| Sparse MoE Token Routing (`8.3B` Total / `1.5B` Active) | `GpuKvCacheOptimizer` Memory & Decode (`FP16` vs `Q8_0` / `Q4_0`) |
| :---: | :---: |
| <img src="assets/gif_02_moe_sparse_routing.gif" alt="Sparse Mixture-of-Experts Token Routing" width="100%" /> | <img src="assets/gif_03_kv_cache_compression.gif" alt="KV Cache Quantization and Memory Scaling" width="100%" /> |

<p align="center">
  <img src="assets/readme/graph-kv-memory-scaling.png" alt="Context Window vs KV Cache Memory Footprint (FP16 vs Q8_0)" width="100%" />
</p>

<details>
<summary><strong>Deep Dive: ContextBudgetAdvisor, 7 Sensor Domains & Offline Multilingual Voice</strong></summary>

1. **Deterministic 4-Stage Context Compaction (`ContextBudgetAdvisor`)**:
   - **Pinned System + Tool Schema**: Reserved first and anchored via SHA-256 prefix hash.
   - **Retrieved Hybrid Memory**: Top-K RRF results bounded to a strict token slice with `MemoryUsageExplanation` provenance attached.
   - **Active Task Checkpoint State**: Compact structured summary of completed steps and pending tool outputs.
   - **Rolling Conversation Window**: Older turns summarized or pruned cleanly when crossing the `16,384`-token optimal watermark (`102 MiB` in `Q8_0` KV mode).

2. **7 Opt-In Sensor & Document Intelligence Domains (`SensorIntelligenceEngine`, `CameraDocumentIntelligenceEngine`)**:
   - **Strict Opt-In Privacy Domains** (`false` by default, visible hardware indicator): `MICROPHONE`, `CAMERA`, `LOCATION`.
   - **Context Telemetry Domains**: `ACCELEROMETER`, `GYROSCOPE`, `AMBIENT_LIGHT`, `BATTERY_THERMAL`.
   - **`CameraWorkflowBridge` + Offline ML Kit OCR**: Extracts structured dates, exam schedules, bills, and amounts into actionable `ReminderProposal`s while actively stripping IFSC codes and UPI secrets before persistence.

3. **Offline Multilingual Voice Companion (`SherpaOnnxBackend`, `VoiceAccessibilityBridge`, `NosihVoiceService`)**:
   - Bundled `sherpa-onnx-2.0.3-static.aar` runs thread-capped offline ASR with instant barge-in across `en-IN`, `ta-IN` (Tanglish), `hi-IN` (Hinglish), `te-IN`, `kn-IN`, `ko-KR`, `zh-CN`, `ja-JP`, and `es-ES`—requiring zero cloud speech APIs.

</details>

---

### 4.2 Persistent Background Task Engine

**Status:** `✅ Implemented` (`NosihTaskCoordinator`, `NosihTaskService`, `TaskCheckpointStore`, `NosihTaskRecoveryWorker`, `HumanTakeoverController`)

NOSIH's background task engine turns multi-step agent goals into durable, inspectable, crash-recoverable workflows. Every task is governed by a canonical **6-state finite state machine** validated via `canTransitionTo()`:

```mermaid
stateDiagram-v2
    [*] --> PENDING : "Task Enqueued (User / Trigger)"
    PENDING --> RUNNING : "Slot Acquired (NosihTaskCoordinator)"
    PENDING --> FAILED : "Validation / Guardrail Rejected"

    RUNNING --> WAITING_FOR_PERMISSION : "IrreversibleDetector / ConfirmationGate"
    RUNNING --> PAUSED : "User Pause / Thermal / Battery Guard"
    RUNNING --> COMPLETED : "All Steps Verified"
    RUNNING --> FAILED : "Unrecoverable Error / Max Retries"

    WAITING_FOR_PERMISSION --> RUNNING : "User Approved (HumanTakeoverController)"
    WAITING_FOR_PERMISSION --> FAILED : "User Denied / Timeout"
    WAITING_FOR_PERMISSION --> PAUSED : "Deferred to Queue"

    PAUSED --> RUNNING : "Resumed / WorkManager Reboot Recovery"
    PAUSED --> FAILED : "Cancelled by User"

    COMPLETED --> [*]
    FAILED --> [*]
```

<p align="center">
  <img src="assets/gif_09_agent_state_machine.gif" alt="Persistent 6-State AgentLoop & TaskCheckpointStore Crash Recovery" width="100%" />
</p>

#### Core Background Execution Components (`✅ Implemented`)

| Component | Lifecycle Responsibility | Fault-Tolerance & Safety Mechanism |
| :--- | :--- | :--- |
| **`NosihTaskCoordinator`** | Enforces canonical 6-state transitions (`canTransitionTo()`) and manages concurrent execution slots | Prevents a stalled or waiting task from starving interactive chat or high-priority workflows |
| **`NosihTaskService`** | Android foreground service hosting active background execution | Live step notification, instant pause/cancel actions, clean stop when active slot count hits `0` |
| **`TaskCheckpointStore`** | Persists `NosihTaskCheckpoint` snapshots after every tool execution step | Encrypted at rest via AndroidKeyStore AES-256-GCM (`EncryptedStorageCodec`) |
| **`NosihTaskRecoveryWorker`** | WorkManager recovery worker triggered after process death or device reboot | Scans unfinished checkpoints, restores `PAUSED` / interrupted tasks safely without duplicate side effects |
| **Trigger & Guard Engine** | Evaluates charging, idle, battery threshold, and thermal headroom triggers | Defers non-urgent background work when device temperature or battery crosses safety limits |
| **`HumanTakeoverController`** | Multi-task approval queue for actions flagged by `IrreversibleDetector` + `ConfirmationGate` | Suspends task in `WAITING_FOR_PERMISSION`; hard-locks UPI/banking surfaces against autonomous submission |

<details>
<summary><strong>Deep Dive: Crash Recovery & Idempotent Step Replay Flow</strong></summary>

1. Before each tool call inside `AgentLoop`, `NosihTaskCoordinator` writes an encrypted `NosihTaskCheckpoint` containing the current `taskId`, `state`, `stepIndex`, serialized tool arguments, and idempotency key.
2. If Android's Low Memory Killer (`LMK`) reclaims the process or the device reboots mid-run, `NosihTaskRecoveryWorker` executes on restart, decrypts pending checkpoints via `SecretBox`, and re-enqueues recoverable tasks into `PENDING` → `RUNNING`.
3. Any step flagged by `IrreversibleDetector` (messaging send, email dispatch, payment/UPI flow, destructive file write) is never auto-replayed after a crash; it routes straight to `WAITING_FOR_PERMISSION` in `HumanTakeoverController` for explicit human review.

</details>

---

### 4.3 3-Tier PrivacyGuardian & Cryptographic Vault

**Status:** `✅ Implemented` (`PrivacyGuardian`, `SecretBox`, `EncryptedStorageCodec`, `.nosihbak` Backup/Restore)

<p align="center">
  <img src="assets/readme/nosih-privacy-modes.gif" alt="PrivacyGuardian 3-Mode Sovereignty Matrix" width="100%" />
</p>

`PrivacyGuardian` sits in front of every network client, model invocation, and storage write. It enforces **fail-closed** boundaries: if a mode check fails, an interceptor throws, or a permission is missing, the request is **blocked**—never silently routed to a cloud fallback.

#### Operating Mode Comparison

| Capability / Boundary | `FULLY_OFFLINE` (`Strict Default`) | `LOCAL_PLUS_INTERNET` | `EXTERNAL_API_AUTHORIZED` |
| :--- | :--- | :--- | :--- |
| **LLM Reasoning & Tool Planning** | 100% On-Device (`MAIN_LLM`) | 100% On-Device (`MAIN_LLM`) | On-device primary + user-authorized external APIs |
| **Voice ASR & Document OCR** | 100% On-Device (Sherpa-ONNX + ML Kit) | 100% On-Device | 100% On-Device |
| **Memory, PKG & LoRA Adapters** | 100% On-Device (AES-256-GCM) | 100% On-Device (AES-256-GCM) | 100% On-Device (never synced to third-party LLMs) |
| **OkHttp Network Egress** | **Loopback-only (`127.0.0.1` / `::1`)** | Scoped SSRF-hardened web retrieval | Explicit per-endpoint opt-in + instant revocation |
| **Silent Cloud Fallback** | **Forbidden (Fail-Closed)** | **Forbidden (Fail-Closed)** | **Forbidden (Explicit Opt-In Only)** |

#### Fail-Closed Request Routing Sequence

```mermaid
sequenceDiagram
    autonumber
    participant User as "User / AgentLoop"
    participant PG as "PrivacyGuardian Policy Engine"
    participant Net as "Fail-Closed OkHttp Interceptor"
    participant Local as "On-Device Runtime (Loopback / JNI)"
    participant Ext as "SSRF-Hardened External Client"

    User->>PG: "Submit Tool / Inference Request"
    PG->>PG: "Evaluate Mode + AppAccessRule + Kill Switch"
    alt "Global Kill Switch Active"
        PG-->>User: "BLOCKED (Immediate Halt)"
    else "Mode == FULLY_OFFLINE (Default)"
        PG->>Net: "Route Locally"
        Net->>Net: "Assert Destination == Loopback Only"
        alt "Non-Loopback Host Detected"
            Net-->>User: "SECURITY EXCEPTION (Fail-Closed)"
        else "Local Runtime / Loopback"
            Net->>Local: "Execute 100% On-Device"
            Local-->>User: "Verified Local Response"
        end
    else "Mode == LOCAL_PLUS_INTERNET or EXTERNAL_API_AUTHORIZED"
        PG->>Ext: "Verify Allowlist + SSRF Private-IP Block"
        alt "Private IP / Metadata / Disallowed Scheme"
            Ext-->>User: "SSRF BLOCKED (Fail-Closed)"
        else "Authorized Public Endpoint"
            Ext-->>User: "Sanitized External Payload"
        end
    end
```

#### Cryptographic Vault, Portable Backups & Honest Android Integration Boundaries (`✅ Implemented`)

| Hardware KeyStore AES-256-GCM Vault (`SecretBox`) | Safety Synapse Gate (`ConfirmationGate` & UPI Hard-Lock) |
| :---: | :---: |
| <img src="assets/img_07_keystore_privacy_vault.jpg" alt="AndroidKeyStore AES-256-GCM Cryptographic Privacy Vault" width="100%" /> | <img src="assets/img_12_safety_synapse_gate.jpg" alt="IrreversibleDetector and ConfirmationGate Safety Barrier" width="100%" /> |

- **AndroidKeyStore AES-256-GCM Vault (`SecretBox`, `EncryptedStorageCodec`)**: Encrypts API tokens, task checkpoints, trigger payloads, and Personal Knowledge Graph summaries (`kg_nodes.summary` stored as `enc:` ciphertext) with hardware-backed keys.
- **Portable `.nosihbak` Backups**: Exports a password-protected, portable archive that unwraps hardware-bound `learn/*`, `triggers`, and `checkpoints` alongside complete, un-truncated Knowledge Graph snapshots—enabling clean migration to a new Android device without leaving data stranded in a hardware keystore.
- **Per-App Access Control (`AppAccessRule`)**: Fine-grained allow/deny policies controlling which installed apps the agent may read or automate.
- **Global Kill Switch & Hard Wipe + `VACUUM`**: One-tap Global Kill Switch halts all active agents and triggers immediately; Hard Wipe securely destroys keys, drops encrypted tables, and executes SQLite `VACUUM` to eliminate freed-page forensic remnants.

| Integration Tier (`AndroidIntegrationBoundary`) | Status | Scope & Mechanism |
| :--- | :--- | :--- |
| **`LEVEL_1_NOSIH_APK`** | `✅ Implemented` | 6 standard, user-authorized public Android APIs (Accessibility, Notification Listener, Foreground Service, WorkManager, Storage Access Framework, ADPF) — Play Protect clean |
| **`LEVEL_2_IQOO_OEM`** | `🚧 Planned / Needs Implementation` | 3 future platform-signed OEM capabilities (privileged Hexagon HTP scheduling, Bypass Charging HAL telemetry, deep system-level power governor) |

---

## Architectural Innovations & Planned Roadmap

NOSIH's repository contains deep architectural foundations for long-term personal intelligence. Below, each subsystem clearly distinguishes what is **`✅ Implemented` in code today** from what is **`🚧 Planned / Needs Implementation`** to reach full production maturity.

### 5.1 Hybrid Memory & 2-Hop Personal Knowledge Graph

**Foundations:** `✅ Implemented` (`SqliteMemoryStore`, `SqliteKnowledgeGraphStore`, `HybridMemoryRetriever`, `LocalEmbedder`)  
**Multi-Device Sync & Visual Graph Explorer UX:** `🚧 Planned / Needs Implementation`

NOSIH stores personal context in an **SQLite v10** database spanning **`31` normalized tables** configured with **WAL** (Write-Ahead Logging), **MMap** I/O, and **FTS4** full-text search indexes. Rather than relying on brittle single-vector search, `HybridMemoryRetriever` fuses three complementary signals via **Reciprocal Rank Fusion (`RRF`, $k = 60$)**:

$$\text{RRF}(d) = \sum_{i \in \{\text{FTS4},\,\text{Dense},\,\text{PKG}\}} \frac{w_i}{60 + \text{rank}_i(d)}$$

1. **SQLite FTS4 Lexical Retrieval**: High-precision exact-match lookup for names, dates, invoice IDs, and domain terms.
2. **128-d FNV-1a `LocalEmbedder` Semantic Cosine**: Zero-allocation local dense embeddings for paraphrased recall without running an external embedding server.
3. **2-Hop BFS Encrypted PKG Traversal**: Traverses relationships across `kg_nodes` and `kg_edges` (where `kg_nodes.summary` is stored as AES-256-GCM `enc:` ciphertext) to surface indirectly linked commitments, people, and preferences.

<p align="center">
  <img src="assets/gif_10_knowledge_graph_6d.gif" alt="6-Dimensional Personal Knowledge Graph & Hybrid RRF Retrieval" width="100%" />
</p>

<p align="center">
  <img src="assets/readme/graph-memory-rrf-pipeline.png" alt="Hybrid Memory & 2-Hop Encrypted PKG Reciprocal Rank Fusion (k=60)" width="100%" />
</p>

- **Explainable Provenance (`MemoryUsageExplanation`)**: Every retrieved memory carries a structured score breakdown showing lexical, semantic, and 2-hop graph contributions so the user can always inspect *"why was this memory used?"*.
- **Overnight Hygiene (`🚧 Full UX Planned`)**: Ebbinghaus memory decay, near-duplicate consolidation, and FTS4 index compression are designed to run during overnight maintenance windows.

<details>
<summary><strong>Deep Dive: SQLite v10 Encrypted PKG & Provenance Structure</strong></summary>

- **Ciphertext-at-Rest (`enc:`)**: `kg_nodes.summary` is encrypted via `SecretBox` AES-256-GCM before hitting disk; graph edge traversal operates on normalized structural keys while decrypting summaries only for the final top-K candidates in memory.
- **Zero-Allocation Dense Vectors**: `LocalEmbedder` projects token n-grams via deterministic FNV-1a hashing into a compact 128-dimensional normalized vector—delivering sub-millisecond cosine similarity on mid-tier ARM CPUs with zero external model overhead.
- **Provenance Payload (`MemoryUsageExplanation`)**: Exposes `lexicalRank`, `semanticRank`, `graphHopDistance`, `fusedRrfScore`, and `sourceTimestamp` directly to the UI and audit logs.

</details>

---

### 5.2 Night Intelligence & Native C++17 On-Device LoRA Engine

**Native C++17 SIMD Engine & JNI Bridge (`:mft-sdk`):** `✅ Implemented` (`38` C++17 operator sources, `20/20` JNI exports, `39/39` NDK 26 units, `0` warnings)  
**End-to-End Production Overnight Training UX & Multi-Night Fleet Rollout:** `🚧 Planned / Needs Implementation`

<p align="center">
  <img src="assets/readme/nosih-lora-pipeline.gif" alt="Night Intelligence On-Device LoRA Fine-Tuning Pipeline" width="100%" />
</p>

Instead of relying solely on prompt stuffing, NOSIH's architecture supports genuine gradient-based parameter adaptation on-device via `:mft-sdk` (`libnosih_finetuner_jni.so`):

- **Runtime ARM64 ISA Dispatch**: Uses Linux `getauxval` detection at startup to select between **ARMv8.0-A NEON** (universal compatibility) and **ARMv8.2+ `DOTPROD` (`SDOT`)** L1 cache-blocked GEMM kernels, targeting **`12.12×–18.52×`** faster LoRA projection steps over naive C++ baselines (operator-level architectural targets from [`docs/NOSIH_TECHNICAL_ABSTRACT.md`](docs/NOSIH_TECHNICAL_ABSTRACT.md)).
- **Frozen-Base Decoupled AdamW**: Keeps `Q8_0` base weights immutable and read-only while updating low-rank `r/α` LoRA adapters on `q_proj`, `k_proj`, `v_proj`, and `o_proj` using `-100`-masked cross-entropy loss.
- **PII Scrubbing & Regression Gates**: `NightDatasetBuilder` strips **PII, OTPs, IFSC codes, and UPI secrets** prior to training. `EvolutionEvaluator` validates candidate adapters against a held-out split (**`valLossAfter <= valLossBefore * 1.05`**) and `Recall@5` checks before atomic, **bit-exact `.nsl1` promotion or automatic rollback**.
- **8 Overnight Safety Guardrails (`NightSchedulePolicy`)**: `22:00–06:00` window, charging + idle (or Bypass Charging), `39.0°C` nominal thermal ceiling (`40.5°C` hard cutoff), `120 mAh` energy budget, `256 MB` storage cap, Wi-Fi-only retrieval, and instant global pause.

| Night Evolution — On-Device C++17 LoRA (`q/k/v/o_proj`) | Four-Layer On-Device Neuroplasticity (`L1–L4`) |
| :---: | :---: |
| <img src="assets/gif_05_night_evolution_lora.gif" alt="Night Evolution On-Device C++17 LoRA Fine-Tuning" width="100%" /> | <img src="assets/gif_11_four_layer_learning.gif" alt="Four-Layer On-Device Neuroplasticity Architecture" width="100%" /> |

<p align="center">
  <img src="assets/readme/graph-lora-speedup.png" alt="Native C++17 LoRA Engine: ARM64 SIMD Speedup & Overnight Safety Envelope" width="100%" />
</p>

#### 8-Stage Night Intelligence Architecture (`NightEvolutionEngine`)

| Stage | Subsystem | Status | Function & Guardrail |
| :--- | :--- | :--- | :--- |
| **1. Memory Consolidation** | `NightEvolutionEngine` | `✅ Core` / `🚧 UX` | Deduplicates daytime episodic notes and merges overlapping commitments |
| **2. Encrypted PKG Update** | `SqliteKnowledgeGraphStore` | `✅ Core` / `🚧 UX` | Updates `kg_nodes` / `kg_edges` with AES-256-GCM `enc:` summaries |
| **3. Ebbinghaus Decay & FTS4** | `SqliteMemoryStore` | `✅ Core` / `🚧 UX` | Applies recency/salience decay and compacts FTS4 segments |
| **4. PII-Scrubbed Dataset** | `NightDatasetBuilder` | `✅ Core` / `🚧 UX` | Strips PII, OTPs, IFSC codes, and UPI secrets before gradient updates |
| **5. Native C++17 LoRA Step** | `:mft-sdk` (`NightLoraTrainer`) | `✅ Native Engine` | Runs `-100`-masked cross-entropy + decoupled AdamW on frozen `Q8_0` base |
| **6. Holdout & Recall Gate** | `EvolutionEvaluator` | `✅ Core` / `🚧 UX` | Enforces `valLossAfter <= valLossBefore * 1.05` and `Recall@5` stability |
| **7. Atomic `.nsl1` Swap** | `AdapterPromotionManager` | `✅ Native I/O` / `🚧 UX` | Bit-exact `.nsl1` promotion with SHA-256 verification or instant rollback |
| **8. Task Continuation** | `NosihTaskCoordinator` | `✅ Implemented` | Resumes eligible charging/idle background tasks within energy cap |

> [!NOTE]
> While the native C++17 operator kernels (`:mft-sdk`), JNI bridge (`20/20` exports), and core Kotlin orchestration classes (`NightEvolutionEngine`, `NightDatasetBuilder`, `EvolutionEvaluator`) are built and unit-tested, **end-to-end consumer overnight training workflows, adapter diff inspection UI, and real-device multi-night soak verification remain `🚧 Planned / Needs Implementation`**.

<details>
<summary><strong>Deep Dive: Native :mft-sdk C++17 Operator Graph & Dual-Adapter Personalization</strong></summary>

- **Native Build Surface**: `:mft-sdk` compiles `38` C++17 operator sources inside `native/mobilefinetuner/operator/` plus the JNI bridge into `libnosih_finetuner_jni.so` (`39/39` translation units compiled with NDK `26.1.10909125` and `0` warnings).
- **20/20 JNI Parity**: Every native entrypoint declared in `NosihFineTuner.java` maps 1-to-1 to `nosih_finetuner_jni.cpp` for tensor allocation, forward/backward LoRA passes, `-100`-masked cross-entropy loss, decoupled AdamW updates, `PowerMonitor` throttling, and bit-exact `.nsl1` serialization.
- **Dual-Adapter Validation Concept (`PersonalizedStyleComparisonEngine`)**: Designed to train two independent `.nsl1` adapters (`persona_a_concise.nsl1` and `persona_b_tanglish.nsl1`) from identical frozen base weights, verifying distinct SHA-256 checksums, measurable holdout loss specialization, and instant bit-exact rollback whenever validation loss exceeds `1.05×` baseline.

</details>

---

### 5.3 Heterogeneous Mobile Compute Scheduling

**10 SoC Profiles & Adaptive Scheduler Core:** `✅ Implemented` (`nosih_soc_profiles.json`, `AdaptiveComputeOrchestrator`, `AdpfThermalPerformanceBridge`)  
**OEM `LEVEL_2_IQOO_OEM` Privileged HAL & Bypass Charging Hooks:** `🚧 Planned / Needs Implementation`

Mobile AI workloads have asymmetric compute profiles: prompt prefill is compute-bound (matrix-matrix), token decode is memory-bandwidth-bound (matrix-vector), and overnight LoRA updates are thermally bound. NOSIH calibrates execution across **10 SoC profiles** led by the flagship **Snapdragon 8 Elite Extreme Gen 6 (`SM8975`)**:

| 10-SoC Calibrated Telemetry Race (`nosih_soc_profiles.json`) | 12-Hour Thermal Soak & ADPF Governor (`AdpfThermalPerformanceBridge`) |
| :---: | :---: |
| <img src="assets/gif_04_soc_bandwidth_bench.gif" alt="10-SoC Calibrated Telemetry Race" width="100%" /> | <img src="assets/gif_06_adpf_thermal_soak.gif" alt="12-Hour Thermal Soak and ADPF Governor" width="100%" /> |

<p align="center">
  <img src="assets/readme/graph-soc-compute-radar.png" alt="Heterogeneous Mobile Compute: Silicon Tiers & Stage Assignment" width="100%" />
</p>

| Compute Stage | Flagship `SM8975` Assignment | Mid-Tier / Baseline Fallback | Thermal & Power Control |
| :--- | :--- | :--- | :--- |
| **Prompt Prefill** | Hexagon HTP v81+ dual-session / Adreno 850 | ARMv8.2+ `DOTPROD` / GPU OpenCL | Batched prefill with ADPF hints |
| **Token Decode** | Oryon `2+3+3` big-core pinning (`--cpu-mask 0xFC`) | Big-cluster CPU pinning | `Q8_0` KV cache (`102 MiB` @ 16k) |
| **Vision & OCR** | Adreno 850 Matrix ALU / NPU | ML Kit on-device delegate | Lazy load + immediate release |
| **Night LoRA Training** | L1 cache-blocked ARM64 NEON / `SDOT` | ARMv8.0-A NEON fallback | Dynamic ADPF thermal tiering |

#### Adaptive Overnight Thermal Tiers (`AdpfThermalPerformanceBridge`)

| Thermal Tier | Trigger Condition | Compute Pacing Behavior |
| :--- | :--- | :--- |
| **`TURBO_NIGHT`** | Bypass Charging active + SoC `< 36.0°C` | Full L1-blocked NEON/SDOT batch throughput |
| **`BALANCED_NIGHT`** | Standard AC charging + SoC `36.0°C–38.0°C` | Nominal step cadence with ADPF `PerformanceHintManager` |
| **`ECO_CONSOLIDATION`** | SoC `38.0°C–39.0°C` or low energy headroom | Memory/PKG consolidation only; pauses heavy GEMM steps |
| **`THERMAL_GUARD`** | SoC `>= 39.0°C` (`40.5°C` hard stop) | Immediate suspension of training & background inference until cooled |

---

### 5.4 Autonomous Sandbox, MCP, & Security Hardening

**Sandbox Core & SSRF/SQL/Shell Guards:** `✅ Implemented` (`:nosih-engine` + `:nosih-core`)  
**Expanded App Playbooks, Cloud Connector Hub & Plugin Marketplace:** `🚧 Planned / Needs Implementation`

To execute real cross-app and developer workflows safely without exposing the host OS or private LAN, NOSIH combines isolated runtimes with defense-in-depth input/network validators:

| Off-Screen `VirtualDisplay` vs. Foreground Bot | 5-Rung Execution Ladder (*Stop at the First Rung That Holds*) |
| :---: | :---: |
| <img src="assets/gif_07_virtual_display_vs_bot.gif" alt="VirtualDisplay Off-Screen Automation vs Foreground Bot" width="100%" /> | <img src="assets/gif_08_execution_ladder.gif" alt="NOSIH 5-Rung Execution Ladder" width="100%" /> |

| Security / Sandbox Component | Module | Status | Threat Model & Hardening Mitigation |
| :--- | :--- | :--- | :--- |
| **Hidden `VirtualDisplay` (`2→10 FPS`)** | `:nosih-engine` | `✅ Implemented` | Offscreen UI automation without hijacking the foreground screen |
| **Headless WebView CDP** | `:nosih-engine` | `✅ Implemented` | Isolated DOM inspection & form automation with cookie/origin isolation |
| **`RootfsExtractor` & `SandboxTree`** | `:nosih-engine` | `✅ Implemented` | PRoot Linux sandbox (`rootfs.tar.xz`) with zip/tar slip & path-traversal prevention |
| **`DirectFetch` & `SkillFetch`** | `:nosih-engine` | `✅ Implemented` | SSRF-hardened HTTP clients blocking RFC-1918 private IPs, loopback pivots, and `169.254.169.254` metadata |
| **`McpOAuth`, `SlackApi`, `DiscordApi`** | `:nosih-engine` | `✅ Guards Implemented` / `🚧 Hub Planned` | Strict HTTPS + SSRF validation + `PrivacyGuardian` mode enforcement before egress |
| **`ReadOnlySql`** | `:nosih-core` | `✅ Implemented` | Enforces read-only SQLite execution paths for analytical/diagnostic queries |
| **`RootCommandClass`** | `:nosih-core` | `✅ Implemented` | Classifies and blocks destructive or privilege-escalating shell commands inside sandboxes |
| **`IrreversibleDetector` + `ConfirmationGate`** | `:nosih-core` | `✅ Implemented` | Hard-locks UPI/banking surfaces and routes irreversible side effects to `HumanTakeoverController` |
| **Play Protect Permission Hygiene** | `:app` | `✅ Implemented` | Clean `LEVEL_1_NOSIH_APK` manifest declarations with zero hidden reflection or covert telemetry |

---

## System Architecture & Module Reference

<p align="center">
  <img src="assets/img_13_system_architecture.png" alt="NOSIH End-to-End Local-First System Architecture" width="100%" />
</p>

```mermaid
flowchart TB
    subgraph UI["Obsidian Neural UI & Voice (:app)"]
        Compose["Jetpack Compose UI (Obsidian Dark / Platinum Light)"]
        Voice["Sherpa-ONNX 2.0.3 Offline ASR & Local TTS"]
        PG["PrivacyGuardian (FULLY_OFFLINE Strict Default)"]
    end

    subgraph Core["Core AI Runtime & Persistent Task Engine (:nosih-core + :app)"]
        Orch["LocalMultiModelOrchestrator (8 Model Roles + SHA-256 Prefix Cache)"]
        TaskEng["NosihTaskCoordinator (6-State Machine + WorkManager Recovery)"]
        Takeover["HumanTakeoverController & ConfirmationGate (UPI Hard-Lock)"]
        Mem["HybridMemoryRetriever (SQLite v10 / FTS4 + 128-d + 2-Hop Encrypted PKG)"]
    end

    subgraph Runtime["Execution Sandbox & Playbooks (:nosih-engine)"]
        VDisp["Hidden VirtualDisplay & App Playbooks"]
        WebCDP["Headless WebView CDP & MiniApp Host"]
        PRoot["Linux PRoot Sandbox (RootfsExtractor) & SSRF-Hardened MCP / OAuth"]
    end

    subgraph Native["Native C++17 LoRA Engine & Night Intelligence (:mft-sdk)"]
        Night["NightEvolutionEngine (PII/OTP/UPI Scrub + Holdout <= 1.05x)"]
        MFT["NosihFineTuner JNI (20 Exports -> 38 C++17 Operator Sources)"]
        SIMD["ARM64 NEON / DOTPROD L1-Blocked GEMM & Bit-Exact .nsl1 Swap"]
    end

    Compose --> PG
    Voice --> PG
    PG --> Orch
    Orch <--> Mem
    Orch --> TaskEng
    TaskEng <--> Takeover
    TaskEng --> VDisp
    TaskEng --> WebCDP
    TaskEng --> PRoot
    Mem --> Night
    Night --> MFT
    MFT --> SIMD
    SIMD -. "Atomic .nsl1 Adapter (Planned UX)" .-> Orch
```

### 4-Module Repository Breakdown

| Module / Path | Language & Toolchain | Status | Core Responsibilities |
| :--- | :--- | :--- | :--- |
| **`:app`** (`com.nosih.ai`) | Kotlin 2.5.0 · Jetpack Compose · Android SDK 37 | `✅ Core Implemented` / `🚧 UX Roadmap` | Main Android app, Obsidian Neural UI, `PrivacyGuardian`, `LocalMultiModelOrchestrator`, `NosihTaskCoordinator`, `NosihTaskService`, `HumanTakeoverController`, SQLite v10 + AES-256-GCM PKG, `.nosihbak` backups, `NightEvolutionEngine`, Glance widgets |
| **`:nosih-engine`** (`com.nosih.engine`) | Kotlin · Android NDK · Sherpa-ONNX 2.0.3 | `✅ Core Implemented` / `🚧 Ecosystem Roadmap` | Background execution runtime: hidden `VirtualDisplay`, Accessibility & `INosihShell` bridges, headless WebView CDP, Linux PRoot sandbox (`RootfsExtractor`, `SandboxTree`), offline Sherpa-ONNX voice engine, SSRF-hardened MCP/OAuth/Slack/Discord clients, MiniApp host |
| **`:nosih-core`** (`com.nosih.core`) | Pure Kotlin (JVM) | `✅ Implemented` | Platform-independent `AgentLoop`, `ToolDispatcher`, `ConfirmationGate`, `IrreversibleDetector`, `ReadOnlySql`, `RootCommandClass`, SHA-256 prompt prefix-cache anchoring, and initial `49` app playbook definitions |
| **`:mft-sdk`** + **`native/mobilefinetuner/operator`** | Java/Kotlin JNI · C++17 · NDK 26 · CMake 3.22.1 | `✅ Native Engine Implemented` | Native on-device LoRA fine-tuning SDK (`libnosih_finetuner_jni.so`): `20` JNI exports, `38` C++17 operator sources, runtime ARM64 NEON/SDOT dispatch, L1 cache-blocked GEMM, AdamW, `PowerMonitor`, `.nsl1` checkpoint serialization |

### Clean Repository Directory Tree

The tree below reflects the exact directories present in this repository (clean source tree with zero build artifacts):

```text
nosih/
├── .github/                          # CI, release-check, release, labeler, pages workflows & templates
│   ├── ISSUE_TEMPLATE/               # Bug report, feature request, and failed task templates
│   ├── scripts/                      # Release & badge helper scripts
│   └── workflows/                    # GitHub Actions CI/CD pipelines
├── app/                              # :app Android application module (com.nosih.ai)
│   ├── src/main/                     # Obsidian Neural UI, AI runtime, Task Engine, PrivacyGuardian, Vault
│   ├── src/test/                     # 1,809 passing JVM/Android unit tests
│   ├── build.gradle.kts              # compileSdk 37, targetSdk 36, minSdk 30
│   ├── lint.xml                      # Strict Android Lint rules (0 errors)
│   └── proguard-rules.pro            # R8 / ProGuard keep rules
├── assets/                           # Brand logos, animated telemetry GIFs, concept art & README charts
│   ├── logo-dark.png                 # Obsidian Dark icon
│   ├── logo-light.png                # Platinum Light icon
│   ├── gif_01..12_*.gif              # 12 animated architecture, MoE, KV, SoC, LoRA & audit GIFs
│   ├── img_01..15_*.{jpg,png}        # 15 high-res silicon cortex, vault, sandbox & architecture visuals
│   └── readme/                       # 11 visual assets (5 banners/GIFs + 6 Obsidian Neural graphs)
├── docs/                             # Architecture & technical specification documents
│   └── NOSIH_TECHNICAL_ABSTRACT.md   # Full 11-module proposal, benchmarks & differentiation
├── gradle/                           # Gradle 9.9.3 wrapper & version catalog (libs.versions.toml)
├── licenses/                         # Upstream license texts (GPL-2.0, GPL-3.0, LGPL-3.0, notices)
├── mft-sdk/                          # :mft-sdk Android JNI wrapper for native C++17 LoRA engine
│   └── src/                          # NosihFineTuner.java, JNI bridge, and androidTest suite
├── native/                           # Native C++17 MobileFineTuner operator source tree
│   └── mobilefinetuner/
│       ├── LICENSE                   # Apache-2.0 license for MobileFineTuner
│       └── operator/                 # 38 C++17 SIMD operator sources & CMakeLists.txt
├── nosih-core/                       # :nosih-core Pure Kotlin agent loop, guards & playbooks
│   └── src/                          # main/, test/ (5,404 passing tests), testFixtures/
├── nosih-engine/                     # :nosih-engine Sandbox, VirtualDisplay, CDP, PRoot, Voice
│   ├── libs/                         # Bundled sherpa-onnx-2.0.3-static.aar
│   └── src/                          # main/, test/ (5,114 passing tests), androidTest/
├── build.gradle.kts                  # Root Gradle plugin configuration
├── gradle.properties                 # JVM memory, Kotlin, and AndroidX build flags
├── gradlew / gradlew.bat             # Gradle 9.9.3 wrapper executables
├── settings.gradle.kts               # 4-module workspace definition
├── LICENSE                           # Root MIT License
├── LICENSE-MOBILEFINETUNER           # Apache-2.0 License (MobileFineTuner)
├── SECURITY.md                       # Vulnerability disclosure & security policy
└── THIRD_PARTY_NOTICES.md            # Complete third-party attribution ledger
```

---

## Visual Architecture & Concept Gallery

A visual tour of NOSIH's local-first silicon runtime, neuroplastic memory layers, off-screen `VirtualDisplay` isolation, acoustic voice pipeline, and sandboxed MiniApp architecture.

<p align="center">
  <img src="assets/img_01_hero_silicon_cortex.jpg" alt="NOSIH Silicon Cortex — Local-First Neural Intelligence" width="100%" />
</p>

| Silicon Die Floorplan (`SM8975` Heterogeneous Compute) | Sparse MoE Neural Pathways (`8.3B` Total / `1.5B` Active) | Synaptic Memory Web (2-Hop Encrypted PKG) |
| :---: | :---: | :---: |
| <img src="assets/img_02_silicon_die_floorplan.jpg" alt="Silicon Die Floorplan for Heterogeneous Mobile AI" width="100%" /> | <img src="assets/img_03_moe_neural_pathways.jpg" alt="Sparse Mixture-of-Experts Neural Pathways" width="100%" /> | <img src="assets/img_04_synaptic_memory_web.jpg" alt="Synaptic Personal Knowledge Graph Memory Web" width="100%" /> |
| **Sleep Consolidation Cortex (`NightEvolutionEngine`)** | **Off-Screen `VirtualDisplay` Glass Layer** | **Offline Voice Acoustic Cortex (`Sherpa-ONNX 2.0.3`)** |
| <img src="assets/img_05_sleep_consolidation_cortex.jpg" alt="Overnight Sleep Consolidation Cortex" width="100%" /> | <img src="assets/img_06_virtual_display_glass.jpg" alt="Off-Screen VirtualDisplay Glass Execution Layer" width="100%" /> | <img src="assets/img_08_voice_acoustic_cortex.jpg" alt="Offline Multilingual Voice Acoustic Cortex" width="100%" /> |
| **Thermal Vapor Chamber (`ADPF` Thermal Guard)** | **Teach & Replay Circuit (Playbook Automation)** | **Health Rhythm Biochip (Opt-In Telemetry)** |
| <img src="assets/img_09_thermal_vapor_chamber.jpg" alt="Smartphone Thermal Vapor Chamber & ADPF Cooling" width="100%" /> | <img src="assets/img_10_teach_replay_circuit.jpg" alt="Teach-Once Replay Automation Circuit" width="100%" /> | <img src="assets/img_11_health_rhythm_biochip.jpg" alt="Opt-In Health Rhythm Biochip Telemetry" width="100%" /> |
| **Edge Capsule Presence (Ambient Assistant Surface)** | **MiniApp Sandbox Prism (Isolated WebView / PRoot)** | **Hardware KeyStore Vault (`AES-256-GCM`)** |
| <img src="assets/img_14_edge_capsule_presence.jpg" alt="Edge Capsule Ambient Presence on Smartphone Bezel" width="100%" /> | <img src="assets/img_15_miniapp_sandbox_prism.jpg" alt="Isolated MiniApp Sandbox Prisms" width="100%" /> | <img src="assets/img_07_keystore_privacy_vault.jpg" alt="Hardware KeyStore AES-256-GCM Privacy Vault" width="100%" /> |

---

## Security, Audit & Verification Scorecard

Every core engineering claim in NOSIH is backed by automated unit tests, native NDK compilation checks, JNI symbol parity verification, and strict Android Lint gates.

<p align="center">
  <img src="assets/gif_12_rust_audit_terminal.gif" alt="NOSIH Verification Suite — Zero-Cloud Audit Terminal" width="100%" />
</p>

<p align="center">
  <img src="assets/readme/graph-verification-suite.png" alt="Verified Engineering Quality Gate & Build Scorecard" width="100%" />
</p>

| Verification Gate | Command / Scope | Verified Result |
| :--- | :--- | :--- |
| **`:nosih-core` Unit Tests** | `./gradlew :nosih-core:test` | **5,404 passing** · `0` failures |
| **`:nosih-engine` Unit Tests** | `./gradlew :nosih-engine:testDebugUnitTest` | **5,114 passing** · `0` failures |
| **`:app` Unit Tests** | `./gradlew :app:testDebugUnitTest` | **1,809 passing** · `0` failures |
| **Combined Unit Test Total** | All 3 Kotlin/Android modules (`1,409` suites) | **12,327 / 12,327 passing (100%)** |
| **Android Static Analysis** | `./gradlew :app:lintDebug` | **0 lint errors** |
| **Native C++17 NDK Build** | `:mft-sdk:externalNativeBuildDebug` (`arm64-v8a`, NDK `26.1.10909125`) | **39 / 39 C++17 translation units** · `0` warnings |
| **JNI Symbol Parity** | `NosihFineTuner.java` ↔ `nosih_finetuner_jni.cpp` | **20 / 20 matched JNI exports** |
| **Resource & Schema Integrity** | XML layouts, manifests, JSON SoC profiles & configs | **1,276 / 1,276 valid** |
| **Play Protect & Privacy Audit** | `FULLY_OFFLINE` loopback guard, SSRF blocklist, UPI hard-locks | Verified clean `LEVEL_1_NOSIH_APK` surface |

---

## Quick Start, Build, Test & Release Guide

### Prerequisites

| Tool / SDK | Required Version | Notes |
| :--- | :--- | :--- |
| **JDK** | `17` (Temurin / Corretto / OpenJDK) | Required for Gradle `9.9.3` & Kotlin `2.5.0` |
| **Android SDK** | `compileSdk = 37`, `targetSdk = 36`, `minSdk = 30` | Install via Android Studio SDK Manager or `sdkmanager` |
| **Android NDK** | `26.1.10909125` | Compiles `:mft-sdk` (`libnosih_finetuner_jni.so` for `arm64-v8a`) |
| **CMake** | `3.22.1` | Required by `:mft-sdk` native C++17 build |
| **Gradle** | `9.9.3` | Bundled via `./gradlew` wrapper (no global install needed) |

### Clone, Test & Build Commands

```bash
# 1. Verify Gradle wrapper & environment
./gradlew --version

# 2. Run the complete unit test suite (12,327 tests across 1,409 suites)
./gradlew :nosih-core:test :app:testDebugUnitTest :nosih-engine:testDebugUnitTest

# 3. Run Android Lint static analysis (0 errors)
./gradlew :app:lintDebug

# 4. Compile native C++17 LoRA operators (:mft-sdk, arm64-v8a)
./gradlew :mft-sdk:externalNativeBuildDebug

# 5. Build a Debug APK (bundles native libraries & Sherpa-ONNX AAR automatically)
./gradlew :app:assembleDebug
```

### Signed Release APK Setup (Recommended for Play Protect Installation)

```bash
export RELEASE_STORE_FILE=/absolute/path/to/release.keystore
export RELEASE_STORE_PASSWORD=your_keystore_password
export RELEASE_KEY_ALIAS=your_key_alias
export RELEASE_KEY_PASSWORD=your_key_password

./gradlew :app:assembleRelease
```

### Installing & Verifying on an ARM64 Android Device (ADB)

```bash
# Install the compiled Debug or Signed Release APK on a connected ARM64 device
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Verify native library packaging (libnosih_finetuner_jni.so + Sherpa-ONNX)
unzip -l app/build/outputs/apk/debug/app-debug.apk | grep -E "lib/arm64-v8a/.*\.so"

# Inspect live NOSIH runtime & PrivacyGuardian logs (zero PII logged)
adb logcat -s NosihOrchestrator NosihTaskCoordinator PrivacyGuardian
```

### Pre-Release Verification Checklist

- [ ] `./gradlew :nosih-core:test :app:testDebugUnitTest :nosih-engine:testDebugUnitTest` passes with `0` failures (`12,327` tests).
- [ ] `./gradlew :app:lintDebug` reports `0` errors.
- [ ] `./gradlew :mft-sdk:externalNativeBuildDebug` compiles all `39/39` C++17 units cleanly for `arm64-v8a`.
- [ ] `PrivacyGuardian` defaults to `FULLY_OFFLINE` on fresh install with zero external egress on boot.
- [ ] `.nosihbak` export/import round-trip decrypts cleanly on a clean app data wipe.

<details>
<summary><strong>Troubleshooting Common Build Issues</strong></summary>

- **NDK version mismatch (`No version of NDK matched 26.1.10909125`)**: Install the exact side-by-side NDK via `sdkmanager "ndk;26.1.10909125" "cmake;3.22.1"`.
- **Gradle daemon out-of-memory during full multi-module test runs**: Increase heap in `gradle.properties` (e.g., `org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g`) or run modules individually (`:nosih-core:test`, then `:nosih-engine:testDebugUnitTest`, then `:app:testDebugUnitTest`).
- **Windows line endings on `gradlew`**: Run `chmod +x gradlew` on Linux/macOS or use `gradlew.bat` on Windows.
- **Play Protect warning on debug builds**: Debug APKs use an ephemeral debug keystore; always test real-device installs with a consistently signed release APK via `:app:assembleRelease`.

</details>

---

## Contributing & Feature Roadmap

NOSIH welcomes contributors focused on turning the verified core runtime and background task engine into a complete personal intelligence ecosystem. Please review [`SECURITY.md`](SECURITY.md) before reporting vulnerabilities and [`docs/NOSIH_TECHNICAL_ABSTRACT.md`](docs/NOSIH_TECHNICAL_ABSTRACT.md) for the full 11-module architectural specification.

### What Needs to Be Built Next (`🚧 Priority Roadmap`)

- [ ] **End-to-End Night Intelligence UX (`🚧 Planned`)**: Complete the user-facing overnight scheduling dashboard, live thermal/energy telemetry charts, holdout loss diff viewer, and one-tap `.nsl1` adapter rollback UI.
- [ ] **Expanded App Playbooks & Selector Resilience (`🚧 Planned`)**: Build additional cross-app playbooks beyond the initial `49` definitions and add automated UI-tree drift detection across Pixel, Samsung One UI, and OriginOS/FuntouchOS skins.
- [ ] **External / Cloud Connector Hub (`🚧 Planned`)**: Wrap existing SSRF-hardened `McpOAuth`, `SlackApi`, and `DiscordApi` clients in a unified OAuth management UI with per-connector scopes and instant token revocation.
- [ ] **OEM `LEVEL_2_IQOO_OEM` Hardware Integrations (`🚧 Planned`)**: Partner-signed hooks for direct Hexagon HTP dual-session scheduling, Bypass Charging telemetry, and privileged system-level thermal governors.
- [ ] **Community MiniApp & Plugin Marketplace (`🚧 Planned`)**: Signed plugin manifest specification, permission review sheet, and sandboxed local discovery registry.
- [ ] **Zero-Knowledge Multi-Device Sync (`🚧 Planned`)**: End-to-end encrypted delta sync across user-owned Android devices building on the `.nosihbak` cryptographic container format.

---

## License & Third-Party Attributions

- **Root Project License**: [**MIT License**](LICENSE) — Copyright (c) 2026 NOSIH.
- **Integrated Apache-2.0 Components**:
  - **MobileFineTuner** (C++17 on-device LoRA operator graph and training runtime in `:mft-sdk` and `native/mobilefinetuner/operator`) — licensed under **Apache-2.0**; see [`LICENSE-MOBILEFINETUNER`](LICENSE-MOBILEFINETUNER) and [`native/mobilefinetuner/LICENSE`](native/mobilefinetuner/LICENSE).
  - **Mika** (agent core & Android runtime components refactored into `:nosih-core` and `:nosih-engine`) — licensed under **Apache-2.0**.
- **Third-Party Notices & Bundled Dependencies**: Full upstream attributions, Sherpa-ONNX notices, and dependency license texts are documented in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and the [`licenses/`](licenses/) directory.
