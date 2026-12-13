# NOSIH PERSONAL INTELLIGENCE — IQOO BUILDERS CUP · TECHNICAL PROJECT PROPOSAL

**Product:** NOSIH Personal Intelligence (NPI) — *The Personal Intelligence That Grows With You* (`v2.0.0-nosih`, `com.nosih.ai`)  
**Flagship Target:** iQOO 16 (`SM8975`, Snapdragon 8 Elite Extreme Gen 6) & Multi-SoC Android Fleet  
**Live Demo Tagline:** *"ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."*

---

## 1. Abstract

NOSIH Personal Intelligence (NPI) is a self-evolving, local-first mobile intelligence operating layer built natively for Android. Rather than treating the smartphone as a thin terminal for stateless cloud APIs, NOSIH orchestrates eight specialized on-device model roles—anchored by the `LFM2.5-8B-A1B` Mixture-of-Experts model (`8.3B` total / `1.5B` active parameters)—alongside an AES-256-GCM encrypted Personal Knowledge Graph (PKG), a 6-state persistent cross-application agent runtime, and a native C++17 LoRA fine-tuning engine (`:mft-sdk`). During daytime use, NOSIH operates under a strict `FULLY_OFFLINE` default mode, unifying voice, camera OCR, sensor telemetry, and cross-app workflows while hard-locking sensitive banking and UPI surfaces. Overnight, while charging and thermally bounded, its Night Intelligence engine consolidates episodic memories, scrubs PII/OTP/IFSC/UPI secrets, and executes `-100`-masked AdamW LoRA updates on frozen base weights with automated holdout validation (`valLossAfter <= valLossBefore * 1.05`) and bit-exact `.nsl1` rollback. Calibrated across 10 SoC profiles led by the iQOO 16 (`SM8975`) via Hexagon HTP prefill, Adreno 850 decode, Oryon big-core pinning, and ADPF thermal pacing, NOSIH turns the smartphone into a sovereign device that builds, secures, and evolves its own private AI.

---

## 2. Problem Statement

Modern smartphone users interact with dozens of isolated applications—messaging, email, calendar, camera, notes, maps, browsers, and financial tools—yet current mobile AI solutions suffer from four structural limitations:

1. **Fragmented App Silos:** Standard assistants cannot reliably coordinate multi-step workflows across heterogeneous apps with persistent state, crash recovery, and human-in-the-loop safety gates.
2. **Cloud Dependency & Privacy Exposure:** Sending personal messages, documents, photos, and behavioral context to external cloud servers introduces latency, connectivity failures, recurring inference costs, and irreversible privacy exposure.
3. **Stateless, Unexplainable Memory:** Existing assistants forget long-term commitments or retrieve opaque snippets without provenance explainability (*"why was this memory used?"*).
4. **Static Pre-Trained Weights:** Even "on-device" AI apps only perform read-only inference on frozen general-purpose weights; they never adapt their own model parameters on-device to a user's personal tone, multilingual patterns (e.g., Tanglish/Hinglish), or recurring workflows.

---

## 3. Proposed Solution

NOSIH introduces a **Self-Evolving Mobile Intelligence Operating Layer** that runs directly on top of Android via user-authorized public APIs (`LEVEL_1_NOSIH_APK`), without modifying the OS or requiring cloud AI APIs for normal operation. It unifies five core capabilities:

- **Local Multi-Model Intelligence:** Coordinated execution of 8 specialized local model roles (`MAIN_LLM`, `VISION_VLM`, `OCR_ENGINE`, `SPEECH_TO_TEXT`, `TEXT_TO_SPEECH`, `EMBEDDING`, `CLASSIFIER`, `LORA_ADAPTER`).
- **Universal Device & Sensor Interaction:** Natural-language control of camera capture, document OCR deadline extraction, local files, photos, Do Not Disturb, and 7 hardware/system sensor domains with strict opt-in privacy indicators.
- **Persistent Personal Understanding:** SQLite v10 (`31` tables, WAL + MMap + FTS4) combined with 128-dimensional embeddings and an encrypted 2-hop Personal Knowledge Graph fused via Reciprocal Rank Fusion (RRF).
- **Autonomous Cross-App Persistent Agents:** A canonical 6-state machine (`PENDING`, `RUNNING`, `WAITING_FOR_PERMISSION`, `PAUSED`, `COMPLETED`, `FAILED`) backed by encrypted checkpoints, WorkManager reboot recovery, `49` app playbooks, and fail-closed confirmation gates.
- **On-Device Model Evolution (Night Intelligence):** Overnight C++17 SIMD LoRA fine-tuning from PII-scrubbed user corrections and style signals, governed by thermal/energy budgets, holdout regression guards, and atomic `.nsl1` adapter promotion.

---

## 4. Core System Modules (4.1–4.11)

### 4.1 Multi-Model Local Orchestration (`LocalMultiModelOrchestrator`, `ModelRegistryManager`)
Coordinates all eight `SpecializedModelRole` slots on-device. The flagship `MAIN_LLM` targets `LFM2.5-8B-A1B Q4_K_M` (`16,384` optimal / `32,768` max context) with `QWEN_2_5_1_5B_Q4` and `GEMMA_3_1B_Q4` fallbacks, paired with `ContextBudgetAdvisor` and SHA-256 `cache_prompt` prefix pinning.

### 4.2 Universal Smartphone Interaction & 7 Sensor Domains (`SensorIntelligenceEngine`, `CameraDocumentIntelligenceEngine`)
Governs seven `SensorKind` domains: strict opt-in (`false` by default with visible indicator) for `MICROPHONE`, `CAMERA`, and `LOCATION`, plus telemetry for `ACCELEROMETER`, `GYROSCOPE`, `AMBIENT_LIGHT`, and `BATTERY_THERMAL`. Integrates `CameraWorkflowBridge` and on-device ML Kit OCR to extract structured deadlines and amounts into `ReminderProposal`s while blocking IFSC/UPI secrets.

### 4.3 Cross-App Agent Core & Execution Engine (`:nosih-core`, `:nosih-engine`, `MultiStepTaskEngine`)
Implements a pure-Kotlin, prefix-cache anchored `AgentLoop`, `ToolDispatcher`, `ConfirmationGate`, `IrreversibleDetector`, and `49` app playbooks. `:nosih-engine` provides an adaptive `2→10 FPS` hidden `VirtualDisplay`, headless WebView CDP browser, Linux PRoot sandbox, and built-in workflows (`builtin_message_intelligence`, `builtin_autonomous_research`, `builtin_project_commitment_tracker`) with UPI/banking hard-locks.

### 4.4 Persistent Long-Running Task Engine (`NosihTaskCoordinator`, `TaskCheckpointStore`)
Enforces the canonical 6-state machine (`PENDING`, `RUNNING`, `WAITING_FOR_PERMISSION`, `PAUSED`, `COMPLETED`, `FAILED`) with `canTransitionTo()` validation. `NosihTaskCheckpoint` records are encrypted with AES-256-GCM and recovered across process death or device reboots via `NosihTaskRecoveryWorker` and `NosihTaskService`.

### 4.5 Personal Memory & Encrypted Knowledge Graph (`SqliteMemoryStore`, `SqliteKnowledgeGraphStore`, `HybridMemoryRetriever`)
Backed by SQLite v10 (`31` tables, WAL, MMap, FTS4). `LocalEmbedder` computes zero-allocation 128-d FNV-1a cosine vectors; `kg_nodes.summary` is encrypted via `enc:` AES-256-GCM; and `HybridMemoryRetriever` fuses FTS4 lexical hits, dense vector similarity, and 2-hop BFS graph traversal using RRF ($k=60$) with *"why was this memory used?"* provenance (`MemoryUsageExplanation`).

### 4.6 Native C++17 LoRA Fine-Tuning SDK (`:mft-sdk`, `native/mobilefinetuner/`)
Exposes 20/20 matched JNI methods (`NosihFineTuner.java` ↔ `nosih_finetuner_jni.cpp`) over `38` C++17 operator sources. Features L1 cache-blocked ARM64 NEON/AVX2 GEMM (`12.12×–18.52×` faster LoRA steps), frozen-base LoRA injection on `q/k/v/o_proj`, `-100`-masked cross-entropy LM loss, AdamW optimization, `PowerMonitor` throttling, and bit-exact `.nsl1` checkpoint serialization.

### 4.7 Night Intelligence & Adaptive Scheduling (`NightEvolutionEngine`, `NightSchedulePolicy`, `EvolutionEvaluator`)
Executes 8 Night Intelligence tasks: (1) memory consolidation & dedup, (2) encrypted PKG update, (3) Ebbinghaus decay & FTS4 compression, (4) PII/OTP/IFSC/UPI-scrubbed dataset generation (`NightDatasetBuilder`), (5) native C++17 LoRA training (`NightLoraTrainer`), (6) holdout & `Recall@5` evaluation, (7) atomic `.nsl1` deployment with rollback guard, and (8) eligible long-running task continuation. Controlled by 8 adaptive policies (charge-only/charge-and-idle triggers, `22:00–06:00` window, Wi-Fi-only retrieval, `120 mAh` energy cap, `39.0°C`/`40.5°C` thermal ceiling, `256 MB` storage cap, global pause) and surfaced via `LearningHistorySummary`.

### 4.8 Conversational Voice Companion (`VoiceAccessibilityBridge`, `SherpaOnnxBackend`, `NosihVoiceService`)
Provides offline, thread-capped Sherpa-ONNX speech recognition (`sherpa-onnx-2.0.3-static.aar`), local neural/Android TTS, barge-in interruption, and multi-turn conversational continuity across 9+ Indian and global languages (`en-IN`, `ta-IN` Tanglish, `hi-IN` Hinglish, `te-IN`, `kn-IN`, `ko-KR`, `zh-CN`, `ja-JP`, `es-ES`).

### 4.9 Heterogeneous NPU+GPU+CPU Compute & ADPF Thermal Pacing (`AdaptiveComputeOrchestrator`, `NpuAcceleratorBackend`, `GpuKvCacheOptimizer`, `AdpfThermalPerformanceBridge`)
Auto-calibrates via 10 SoC profiles (`nosih_soc_profiles.json`) led by **iQOO 16 (`SM8975`)**. Disaggregates Hexagon HTP v81+ dual-session prefill from Adreno 850 Matrix ALU (Vulkan 1.4/OpenCL 3.0) and Oryon `2+3+3` big-core decode (`--cpu-mask 0xFC`), reduces KV cache memory with `q8_0` (`102 MiB` @ 16k), and dynamically selects between `TURBO_NIGHT`, `BALANCED_NIGHT`, `ECO_CONSOLIDATION`, and `THERMAL_GUARD` tiers using Bypass Charging and ADPF `PerformanceHintManager`.

### 4.10 Strict Privacy Guardian & Honest Android Integration Boundaries (`PrivacyGuardian`, `AndroidIntegrationBoundary`)
Enforces 3 strict operating modes (`FULLY_OFFLINE` strict default, `LOCAL_PLUS_INTERNET`, `EXTERNAL_API_AUTHORIZED`) with zero silent cloud fallback, 8 security controls (per-app `AppAccessRule`, AndroidKeyStore AES-256-GCM vault, global kill switch, Hard Wipe + SQLite `VACUUM`), and an explicit runtime boundary between `LEVEL_1_NOSIH_APK` (6 public user-authorized mechanisms) and `LEVEL_2_IQOO_OEM` (3 future platform-signed OEM capabilities).

### 4.11 Dual-Adapter Personalization & Rust Verification Workspace (`PersonalizedStyleComparisonEngine`, `BuildersCupDemoOrchestrator`, `rust/crates/`)
Includes the 10-step iQOO Builders Cup live demo orchestrator and Demo #10 (`PersonalizedStyleComparisonEngine`), proving measurable style divergence between `persona_a_concise.nsl1` and `persona_b_tanglish.nsl1` trained from identical frozen base weights. Verified by a 6-crate pure-`std` Rust 2021 workspace (`nosih-audit` 18 gates, `nosih-e2e`, `nosih-iqoo16-bench` 6 verify gates + multi-hour soak, `nosih-docgen`, `nosih-tools`, `nosih-common`).

---

## 5. System Execution Workflow

1. **Daytime Interactive Loop:** User speaks or types a request (`en-IN`, `ta-IN`, `hi-IN`, etc.) → `SherpaOnnxBackend` / `VoiceAccessibilityBridge` transcribes locally → `HybridMemoryRetriever` queries SQLite FTS4 + 128-d vectors + 2-hop encrypted PKG via RRF → `LocalMultiModelOrchestrator` runs `MAIN_LLM` (with active `.nsl1` LoRA adapter) using SHA-256 `cache_prompt` pinning → `NosihTaskCoordinator` executes cross-app steps inside `VirtualDisplay` / Accessibility with `ConfirmationGate` checks and encrypted 6-state checkpoints.
2. **Overnight Night Intelligence Loop:** `NightEvolutionWorker` checks `NightSchedulePolicy` (charging/Bypass Charging, idle, thermal headroom, energy/storage caps) → `NightEvolutionEngine` consolidates memories, updates encrypted PKG, applies Ebbinghaus decay → `NightDatasetBuilder` scrubs PII/OTP/IFSC/UPI secrets → `NightLoraTrainer` invokes `:mft-sdk` C++17 AdamW LoRA training → `EvolutionEvaluator` verifies holdout loss (`valLossAfter <= valLossBefore * 1.05`) → atomically promotes `.nsl1` adapter or rolls back, then continues eligible background tasks.

---

## 6. Proposed Technology Stack

| Layer | Technologies & Components |
| --- | --- |
| **Application & UI** | Kotlin, Jetpack Compose, Material 3, Android SDK 37 (`compileSdk = 37`, `targetSdk = 36`, `minSdk = 30`) |
| **On-Device AI Models** | `LFM2.5-8B-A1B` (`Q4_K_M` MoE), `Qwen2.5-1.5B-Q4`, `Gemma-3-1B-Q4`, Sherpa-ONNX 2.0.3 ASR, ML Kit OCR, 128-d `LocalEmbedder` |
| **Native Training & Compute** | C++17, Android NDK `26.1.10909125`, CMake `3.22.1`, ARM64 NEON/DotProd & AVX2 GEMM, Hexagon HTP, Vulkan 1.4 / OpenCL 3.0, ADPF |
| **Storage & Security** | SQLite v10 (`31` tables, WAL, MMap, FTS4), AndroidKeyStore AES-256-GCM (`SecretBox`, `EncryptedStorageCodec`), WorkManager |
| **Verification & Tooling** | 6-crate Rust 2021 workspace (`nosih-audit`, `nosih-e2e`, `nosih-iqoo16-bench`, `nosih-docgen`, `nosih-tools`, `nosih-common`), Python/Go companions |

---

## 7. Innovation & Differentiation

### Technical Distinctions

| Dimension | Cloud AI Assistants | Basic On-Device LLM Apps | NOSIH Personal Intelligence (NPI) |
| --- | --- | --- | --- |
| **Default Execution** | Cloud-mandatory | Local inference only | **Strict `FULLY_OFFLINE` default**; zero silent cloud fallback |
| **Model Adaptation** | Static global weights | Frozen base weights | **Real on-device C++17 LoRA fine-tuning (`.nsl1`)** with rollback |
| **Memory Architecture** | Server-side session logs | Flat vector/text chunks | **AES-256-GCM encrypted PKG + FTS4 + 128-d RRF** with provenance |
| **Cross-App Agency** | Limited OS intents | Single-turn chat only | **6-state persistent agents**, `VirtualDisplay`, 49 playbooks, hard-locks |
| **Hardware Utilization** | Server GPU cluster | Generic CPU/GPU thread | **Heterogeneous NPU+GPU+CPU**, `q8_0` KV, Bypass Charging, ADPF |
| **Integration Honesty** | Opaque permissions | Unscoped overlays | **Explicit `LEVEL_1_NOSIH_APK` vs `LEVEL_2_IQOO_OEM` boundary** |

### LoRA Fine-Tuning Milestone Note

NOSIH moves beyond prompt-only personalization or retrieval-augmented generation (RAG) by executing genuine gradient-based parameter adaptation on the user's smartphone. Using `:mft-sdk` and 38 C++17 operator sources, `NightLoraTrainer` freezes the base transformer weights and trains lightweight low-rank adapter matrices (`q_proj`, `k_proj`, `v_proj`, `o_proj`) with `-100`-masked cross-entropy loss and AdamW updates. In Demo #10 (`PersonalizedStyleComparisonEngine`), two independent adapters (`persona_a_concise.nsl1` and `persona_b_tanglish.nsl1`) trained from the exact same frozen base model produce distinct SHA-256 checksums, measurable holdout loss specialization, and divergent response styles—while `EvolutionEvaluator` guarantees bit-exact rollback if any regression exceeds `1.05×` baseline validation loss.

---

## 8. Expected Outcomes

- **Sovereign Privacy:** 100% of reasoning, memory indexing, voice transcription, and LoRA weight updates run locally by default with zero external network calls.
- **Accelerated Native Training & Inference:** L1 cache-blocked SIMD kernels deliver `12.12×–18.52×` faster LoRA training steps, while `q8_0` KV quantization (`102 MiB` @ 16k) and SHA-256 prefix caching sustain responsive multi-turn context.
- **Thermally Bounded Endurance:** ADPF pacing and Bypass Charging enable multi-hour overnight consolidation and training without thermal throttling or battery degradation.
- **Verified Engineering Integrity:** Continuous enforcement across 18 static audit gates (`nosih-audit`), native SQLite/KG/RRF E2E checks (`nosih-e2e`), and 6 iQOO 16 hardware/concept gates (`nosih-iqoo16-bench`).

---

## 9. Real-World Applications

- **Multilingual Daily Productivity:** Voice-first briefings, message triage, and commitment tracking across English, Tanglish (`ta-IN`), Hinglish (`hi-IN`), and 6+ additional languages.
- **Document & Deadline Automation:** Instant offline OCR extraction of exam schedules, event badges, receipts, and bills into structured reminders while blocking financial/UPI secrets.
- **Privacy-Critical Research & Fieldwork:** Offline autonomous research, route replay, and local document synthesis in connectivity-constrained or air-gapped environments.
- **Flagship OEM AI Differentiation:** Ready-to-benchmark reference architecture for next-generation Snapdragon 8 Elite Extreme Gen 6 (`SM8975`) devices like the iQOO 16.

---

## 10. Conclusion

NOSIH Personal Intelligence redefines the relationship between user, operating system, and artificial intelligence. By combining strict local-first privacy, 6-state persistent cross-app agents, an encrypted Personal Knowledge Graph, heterogeneous NPU+GPU+CPU orchestration, and genuine on-device C++17 LoRA fine-tuning, NOSIH proves that a flagship smartphone no longer merely runs an AI—it safely develops and evolves its own personal intelligence.

---

**Keywords:** On-Device AI, Personal Intelligence, LoRA Fine-Tuning, MobileFineTuner, Heterogeneous Computing, NPU/GPU/CPU, iQOO 16 (`SM8975`), Personal Knowledge Graph, Persistent Agents, Local-First Privacy, Night Intelligence, Android, C++17 SIMD, Rust Verification.
