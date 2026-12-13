use std::collections::HashSet;
use std::fs;
use std::path::Path;

#[inline]
fn is_word_b(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

fn find_word_bounded(haystack: &str, needle: &str, mut from: usize) -> Option<usize> {
    let hb = haystack.as_bytes();
    let nlen = needle.len();
    while from <= hb.len() {
        let pos = match haystack[from..].find(needle) {
            Some(rel) => from + rel,
            None => return None,
        };
        let left_ok = pos == 0 || !is_word_b(hb[pos - 1]);
        let right_pos = pos + nlen;
        let right_ok = right_pos == hb.len() || !is_word_b(hb[right_pos]);
        if left_ok && right_ok {
            return Some(pos);
        }
        from = pos + 1;
    }
    None
}

fn skip_ws_req(b: &[u8], i: &mut usize) -> bool {
    let s = *i;
    while *i < b.len() && b[*i].is_ascii_whitespace() {
        *i += 1;
    }
    *i > s
}

fn consume_word(b: &[u8], i: &mut usize, kw: &[u8]) -> bool {
    if b[*i..].starts_with(kw) {
        let after = *i + kw.len();
        if after == b.len() || !is_word_b(b[after]) {
            *i = after;
            return true;
        }
    }
    false
}

/// Extracts `private static native [\w\[\]<>$]+ (native\w+)\s*\(`.
fn extract_java_natives(java_src: &str) -> HashSet<String> {
    let mut out = HashSet::new();
    let b = java_src.as_bytes();
    let mut from = 0;
    while let Some(pos) = find_word_bounded(java_src, "private", from) {
        let mut i = pos + "private".len();
        if !skip_ws_req(b, &mut i)
            || !consume_word(b, &mut i, b"static")
            || !skip_ws_req(b, &mut i)
            || !consume_word(b, &mut i, b"native")
            || !skip_ws_req(b, &mut i)
        {
            from = pos + 1;
            continue;
        }
        let ret_start = i;
        while i < b.len()
            && (is_word_b(b[i])
                || b[i] == b'['
                || b[i] == b']'
                || b[i] == b'<'
                || b[i] == b'>'
                || b[i] == b'$')
        {
            i += 1;
        }
        if i == ret_start || !skip_ws_req(b, &mut i) {
            from = pos + 1;
            continue;
        }
        let name_start = i;
        while i < b.len() && is_word_b(b[i]) {
            i += 1;
        }
        let name = &java_src[name_start..i];
        if name.starts_with("native") && name.len() > "native".len() {
            let mut j = i;
            while j < b.len() && b[j].is_ascii_whitespace() {
                j += 1;
            }
            if j < b.len() && b[j] == b'(' {
                out.insert(name.to_string());
            }
        }
        from = i.max(pos + 1);
    }
    out
}

/// Extracts `Java_com_nosih_mft_NosihFineTuner_(native\w+)\s*\(`.
fn extract_cpp_exports(cpp_src: &str) -> HashSet<String> {
    let prefix = "Java_com_nosih_mft_NosihFineTuner_";
    let mut out = HashSet::new();
    let b = cpp_src.as_bytes();
    let mut from = 0;
    while let Some(rel) = cpp_src[from..].find(prefix) {
        let start = from + rel + prefix.len();
        let mut i = start;
        while i < b.len() && is_word_b(b[i]) {
            i += 1;
        }
        let name = &cpp_src[start..i];
        if name.starts_with("native") && name.len() > "native".len() {
            let mut j = i;
            while j < b.len() && b[j].is_ascii_whitespace() {
                j += 1;
            }
            if j < b.len() && b[j] == b'(' {
                out.insert(name.to_string());
            }
        }
        from = i.max(start);
    }
    out
}

#[derive(Debug, Clone)]
pub struct JniParityResult {
    pub java_count: usize,
    pub cpp_count: usize,
}

pub fn test_jni_symbol_parity(repo_root: &Path) -> Result<JniParityResult, String> {
    let java_path = repo_root.join("mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java");
    let cpp_path = repo_root.join("mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp");
    let java_src = fs::read_to_string(&java_path)
        .map_err(|e| format!("Failed to read {}: {}", java_path.display(), e))?;
    let cpp_src = fs::read_to_string(&cpp_path)
        .map_err(|e| format!("Failed to read {}: {}", cpp_path.display(), e))?;

    let java_natives = extract_java_natives(&java_src);
    let cpp_exports = extract_cpp_exports(&cpp_src);

    if java_natives.len() < 17 {
        return Err(format!(
            "Expected >= 17 JNI methods in Java, found {}",
            java_natives.len()
        ));
    }
    if java_natives != cpp_exports {
        let only_java: Vec<&String> = java_natives.difference(&cpp_exports).collect();
        let only_cpp: Vec<&String> = cpp_exports.difference(&java_natives).collect();
        return Err(format!(
            "JNI mismatch! Only in Java: {:?}, Only in C++: {:?}",
            only_java, only_cpp
        ));
    }

    let required = [
        "nativeConfigurePowerMonitor",
        "nativeSuggestThrottleSleepMs",
        "nativeExportTrainableCheckpoint",
        "nativeLoadTrainableCheckpoint",
        "nativeEvaluateLoss",
        "nativeGenerateTokens",
        "nativeLoadTokenizer",
        "nativeTokenize",
        "nativeDetokenize",
    ];
    for req in &required {
        if !java_natives.contains(*req) {
            return Err(format!("Missing required NOSIH JNI method: {}", req));
        }
    }

    Ok(JniParityResult {
        java_count: java_natives.len(),
        cpp_count: cpp_exports.len(),
    })
}

#[derive(Debug, Clone)]
pub struct CmakeWiringResult {
    pub cpp_source_count: usize,
    pub hook_checks_count: usize,
}

pub fn test_cmake_and_deep_runtime_wiring(repo_root: &Path) -> Result<CmakeWiringResult, String> {
    let op_dir = repo_root.join("native/mobilefinetuner/operator");
    let op_cmake = fs::read_to_string(op_dir.join("CMakeLists.txt"))
        .map_err(|e| format!("Failed to read operator/CMakeLists.txt: {}", e))?;

    let marker = "set(FINETUNE_SOURCES";
    let start_pos = op_cmake
        .find(marker)
        .ok_or_else(|| "Could not find FINETUNE_SOURCES in operator/CMakeLists.txt".to_string())?;
    let body_start = start_pos + marker.len();
    let close_rel = op_cmake[body_start..]
        .find(')')
        .ok_or_else(|| "Unclosed set(FINETUNE_SOURCES ...)".to_string())?;
    let block = &op_cmake[body_start..body_start + close_rel];

    let sources: Vec<&str> = block
        .lines()
        .map(|l| l.trim())
        .filter(|l| !l.is_empty() && !l.starts_with('#'))
        .collect();
    let missing_cpp: Vec<&str> = sources
        .iter()
        .copied()
        .filter(|s| !op_dir.join(s).is_file())
        .collect();
    if !missing_cpp.is_empty() {
        return Err(format!(
            "Missing C++ source files listed in operator/CMakeLists.txt: {:?}",
            missing_cpp
        ));
    }

    let settings_gradle = fs::read_to_string(repo_root.join("settings.gradle.kts"))
        .map_err(|e| format!("Failed to read settings.gradle.kts: {}", e))?;
    if !settings_gradle.contains("include(\":app\", \":mft-sdk\", \":nosih-core\", \":nosih-engine\")")
    {
        return Err("settings.gradle.kts missing 4-module include(...)".to_string());
    }

    let app_gradle = fs::read_to_string(repo_root.join("app/build.gradle.kts"))
        .map_err(|e| format!("Failed to read app/build.gradle.kts: {}", e))?;
    for req in &[
        "applicationId = \"com.nosih.ai\"",
        "implementation(project(\":mft-sdk\"))",
        "implementation(project(\":nosih-core\"))",
    ] {
        if !app_gradle.contains(req) {
            return Err(format!("app/build.gradle.kts missing '{}'", req));
        }
    }

    let mut wiring_checks: Vec<(&str, &[&str])> = vec![
        ("app/src/main/java/com/nosih/app/ModelBackend.kt", &["object NosihLocal", "NosihRuntime.localLlmClient"]),
        ("app/src/main/java/com/nosih/app/AgentRunner.kt", &["ModelBackend.NosihLocal", "NosihRuntime.hybridRetriever.retrieve", "NosihRuntime.contextEngine.captureSnapshot", "NosihRuntime.skillRegistry.toPromptHints", "NosihRuntime.actionPolicy.toPromptPolicyDirective", "NosihRuntime.voiceBridge.toPromptLanguageDirective"]),
        ("app/src/main/java/com/nosih/phone/NosihNotificationListener.kt", &["NosihRuntime.privacyGuardian.queryRule", "recordNotificationSignal"]),
        ("app/src/main/java/com/nosih/memory/SqliteMemoryStore.kt", &["NosihRuntime.knowledgeGraph.ingestMemory"]),
        ("app/src/main/java/com/nosih/ui/chat/ChatScreen.kt", &["TelemetryHudBar()"]),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", &["Personal Knowledge Graph (Encrypted Summaries)", "Reusable Multi-Step Agentic Workflows", "12-Point Device Self-Diagnostic Report", "Consolidation Diff", "Per-App Privacy Access Matrix", "VACUUM"]),
        ("app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt", &["generateTokens", "loadTrainableCheckpoint", "invalidateCachedSession", "recordInferenceMetrics"]),
        ("app/src/main/java/com/nosih/evolution/NightLoraTrainer.kt", &["evaluateLoss", "rolledBack", "loadTrainableCheckpoint"]),
        ("app/src/main/java/com/nosih/privacy/EncryptedStorageCodec.kt", &["enc:", "getOrCreateDbPassphrase"]),
        ("app/src/main/java/com/nosih/benchmark/NosihBenchmarkSuite.kt", &["nosih_benchmark_latest.md", "retrievalMrr"]),
        ("app/src/main/java/com/nosih/agent/AgentActionPolicy.kt", &["BLOCK_USER_TAKEOVER_REQUIRED", "toPromptPolicyDirective"]),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", &["executeWorkflow", "BUILT_IN_WORKFLOWS"]),
        ("app/src/main/java/com/nosih/skills/AppSkillRegistry.kt", &["BUILT_IN_SKILLS", "toPromptHints"]),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", &["archiveLatestAdapter", "rollbackToSnapshot"]),
        ("app/src/main/java/com/nosih/diagnostics/DeviceSelfCheckEngine.kt", &["runAllChecks", "SelfCheckReport"]),
        ("app/src/main/java/com/nosih/agent/ProactiveBriefingEngine.kt", &["generateBriefing"]),
        ("app/src/main/java/com/nosih/voice/VoiceAccessibilityBridge.kt", &["SUPPORTED_LANGUAGES", "formatForSpeech"]),
        ("bench/run.py", &["bench"]),
        ("docs/ARCHITECTURE.md", &["OpenPhoneUse"]),
        ("native/mobilefinetuner/examples/gemma_3_270m_lora_finetune/CMakeLists.txt", &["gemma"]),
        ("native/mobilefinetuner/scripts/android/build_mft_sdk_aar.sh", &["mft"]),
        ("native/mobilefinetuner/android-visualizer/README.md", &["Android"]),
        ("nosih-core/build.gradle.kts", &["com.nosih.core.learn.knowledge.KnowledgeIndex", "protobuf"]),
        ("nosih-core/src/main/kotlin/com/nosih/core/tool/ExternalAgentTool.kt", &["interface ExternalAgentTool", "NOSIH_EXTERNAL_CAPABILITY_ID"]),
        ("app/src/main/java/com/nosih/bridge/NosihCoreChatModelBridge.kt", &["StreamingChatModel", "isStrictlyLoopback"]),
        ("app/src/main/java/com/nosih/bridge/NosihCoreToolBridge.kt", &["nosih_pkg_query", "nosih_pkg_remember", "nosih_night_evolution_status"]),
        ("app/src/main/java/com/nosih/vdisplay/NosihVirtualDisplayEngine.kt", &["ImageReader", "DisplayFrameGeometry"]),
        ("app/src/main/java/com/nosih/vdisplay/VirtualScreenPort.kt", &["ScreenPort", "windowsOnAllDisplays", "PrivacyGuardian"]),
        ("app/src/main/java/com/nosih/vdisplay/ScreenSpillGuard.kt", &["OpenedElsewhere", "MainScreenSpill"]),
        ("app/src/main/java/com/nosih/vdisplay/NosihAgentPipOverlay.kt", &["NosihAgentPipOverlay", "virtualScreenTouch"]),
        ("app/src/main/java/com/nosih/taskengine/NosihTaskService.kt", &["FOREGROUND_SERVICE_TYPE_SPECIAL_USE", "ConfirmationNotifier"]),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", &["EncryptedStorageCodec", "recoverAfterProcessRestart"]),
        ("app/src/main/java/com/nosih/taskengine/NosihTaskCoordinator.kt", &["SteerCoordinator", "FollowUpQueue", "resumeTask"]),
        ("app/src/main/java/com/nosih/taskengine/NosihTriggerRuntime.kt", &["EncryptedFileTriggerStore", "NosihTriggerAlarmReceiver"]),
        ("app/src/main/java/com/nosih/takeover/HumanTakeoverController.kt", &["ExecutionSafetyMode", "ConfirmationGate", "IrreversibleDetector"]),
        ("app/src/main/java/com/nosih/takeover/NosihTakeoverActivity.kt", &["EXTRA_REQUEST_ID", "TakeoverScreen"]),
        ("app/src/main/java/com/nosih/pocket/NosihPocketGuard.kt", &["PocketDetector", "CompletionLockGate"]),
        ("app/src/main/java/com/nosih/learn/NosihRouteAndScreenMapStore.kt", &["NosihRouteStore", "NosihScreenMapStore"]),
        ("app/src/main/java/com/nosih/learn/NosihTeachRuntime.kt", &["startTeaching", "stopAndCompileRoute"]),
        ("app/src/main/java/com/nosih/learn/SkillCrystallizationBridge.kt", &["crystallizeCompletedTask", "agent_trajectories.jsonl"]),
        ("app/src/main/java/com/nosih/learn/NosihProactiveTriageStore.kt", &["TopicPool", "ContactPool", "NoticeJournal"]),
        ("app/src/main/java/com/nosih/backup/NosihBackupEngine.kt", &["PBKDF2WithHmacSHA256", "AES/GCM/NoPadding", ".nosihbak"]),
        ("app/src/main/java/com/nosih/ui/NosihAgentControlTab.kt", &["nosihAgentControlTabItems", "AgentControlUiState"]),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", &["coreChatModelBridge", "virtualScreenPort", "taskCoordinator", "triggerRuntime", "teachRuntime", "backupEngine"]),
        ("app/src/main/java/com/nosih/service/NosihAccessibilityService.kt", &["VirtualDisplayEventBus.onAccessibilityEvent", "handoverCounter"]),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", &["extraTrainingSamplesProvider", "trajectorySamples"]),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", &["nosihAgentControlTabItems", "NosihAgentPipOverlay", "com.nosih.engine.ui.MainActivity"]),
        ("app/src/main/java/com/nosih/NosihApp.kt", &["class NosihApp : NosihEngineApp()"]),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", &["NosihAgentBridge.attach"]),
        ("nosih-core/src/main/kotlin/com/nosih/core/device/shell/HelperHandoff.kt", &["com.nosih.engine.shell.HelperMain"]),
        ("nosih-engine/build.gradle.kts", &["namespace = \"com.nosih.engine\"", "project(\":nosih-core\")", "sherpa-onnx-2.0.3-static.aar"]),
        ("nosih-engine/src/main/java/com/nosih/engine/NosihEngineApp.kt", &["open class NosihEngineApp"]),
        ("nosih-engine/src/main/java/com/nosih/engine/nosih/NosihAgentBridge.kt", &["object NosihAgentBridge", "NosihPrivacyGuardedScreenPort"]),
        ("nosih-engine/src/main/java/com/nosih/engine/settings/ProviderModelFactory.kt", &["NosihAgentBridge.shouldPreferLocalModel"]),
        ("nosih-engine/src/main/java/com/nosih/engine/task/TaskEnvironment.kt", &["NosihAgentBridge.resolveLocalModel"]),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPrepStages.kt", &["NosihAgentBridge.resolveLocalModel"]),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunToolStage.kt", &["NosihAgentBridge.externalTools"]),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPhoneStage.kt", &["NosihPrivacyGuardedScreenPort"]),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunTeardown.kt", &["NosihAgentBridge.notifyTaskTrajectoryCompleted"]),
        ("nosih-engine/src/main/aidl/com/nosih/engine/shell/INosihShell.aidl", &["package com.nosih.engine.shell;", "interface INosihShell"]),
        ("nosih-engine/src/main/assets/runtime/rootfs.tar.xz", &[]),
        ("nosih-engine/libs/sherpa-onnx-2.0.3-static.aar", &[]),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libmikarun.so", &[]),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot.so", &[]),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot_loader.so", &[]),
        ("app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt", &["ContextBudgetAdvisor", "optimalContextTokens"]),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", &["SensorIntelligenceEngine", "setAllSensorsPaused"]),
        ("app/src/main/java/com/nosih/vision/CameraDocumentIntelligenceEngine.kt", &["CameraDocumentIntelligenceEngine", "extractDeadlinesAndCommitments"]),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", &["NosihOperatingMode", "FULLY_OFFLINE", "checkOutboundAction"]),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", &["NightSchedulePolicy", "evaluateGate"]),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", &["PersonalizedStyleComparisonEngine", "persona_a_concise.nsl1", "persona_b_tanglish.nsl1"]),
        ("app/src/main/java/com/nosih/taskengine/NosihTaskRecoveryWorker.kt", &["NosihTaskRecoveryWorker"]),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", &["sensorEngine", "cameraDocumentEngine", "styleComparisonEngine", "setOperatingMode"]),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", &["Strict Privacy Operating Modes", "Camera & Document OCR-to-Memory Intelligence", "Two-Device Personalized LoRA Style Comparison"]),
    ];

    if repo_root.join("companions/cli/mika_remote.py").exists() {
        wiring_checks.push(("companions/cli/mika_remote.py", &["com.nosih.ai"]));
    } else {
        wiring_checks.push(("licenses/THIRD_PARTY_NOTICES.md", &["Mika"]));
    }

    for &(rel, needles) in &wiring_checks {
        let p = repo_root.join(rel);
        if !p.is_file() {
            return Err(format!("Missing expected NOSIH module: {}", rel));
        }
        if needles.is_empty() {
            continue;
        }
        let txt = fs::read_to_string(&p)
            .map_err(|e| format!("Failed to read {}: {}", rel, e))?;
        for &needle in needles {
            if !txt.contains(needle) {
                return Err(format!("Missing live hook '{}' in {}", needle, rel));
            }
        }
    }

    Ok(CmakeWiringResult {
        cpp_source_count: sources.len(),
        hook_checks_count: wiring_checks.len(),
    })
}
