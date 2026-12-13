//! High-speed zero-dependency Rust port of `tests/python/test_heterogeneous_perf.py`.
//! Validates heterogeneous compute assets, `nosih_soc_profiles.json` (7–12 SoC profiles
//! including `SM8975` iQOO 16, `SM8850` iQOO 15, `SM8735` iQOO 16s), exact
//! `LFM2.5-8B-A1B` KV-cache quantization & LPDDR5X / LPDDR5X Ultra Pro decode bandwidth math,
//! 20/20 JNI symbol parity, and runtime performance hooks.

use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::time::Instant;

use crate::json::{self, JsonValue};

const SOC_PROFILES_CANDIDATES: &[&str] = &[
    "app/src/main/assets/nosih_soc_profiles.json",
    "app/src/main/res/raw/nosih_soc_profiles.json",
    "nosih-core/src/main/resources/nosih_soc_profiles.json",
];

#[derive(Debug, Clone)]
pub struct GateResult {
    pub name: String,
    pub passed: bool,
    pub message: String,
    pub elapsed_ms: f64,
}

#[derive(Debug, Clone)]
pub struct VerifySummary {
    pub gates: Vec<GateResult>,
    pub total_elapsed_ms: f64,
}

impl VerifySummary {
    pub fn all_passed(&self) -> bool {
        self.gates.iter().all(|g| g.passed)
    }
}

#[derive(Debug, Clone)]
pub struct KvBandwidthRow {
    pub ctx_tokens: usize,
    pub fp16_kv_mb: f64,
    pub q8_kv_mb: f64,
    pub q4_kv_mb: f64,
    pub fp16_tps: f64,
    pub q8_tps: f64,
    pub q4_tps: f64,
}

#[derive(Debug, Clone)]
pub struct SocValidationMeta {
    pub profile_count: usize,
    pub validated_numeric_fields: usize,
    pub detected_iqoo_socs: Vec<String>,
    pub sm8975_peak_bw_gbps: Option<f64>,
}

/// Runs the complete NOSIH heterogeneous compute verification suite against `repo_root`.
pub fn run_verify(repo_root: &Path) -> VerifySummary {
    let total_start = Instant::now();
    println!("=== NOSIH Heterogeneous Compute (NPU+GPU+CPU) Rust Verification Suite ===");
    println!("Repository: {}", repo_root.display());

    let mut gates = Vec::new();

    // Gate 1: Required heterogeneous files
    let g1_start = Instant::now();
    match verify_required_files(repo_root) {
        Ok(msg) => gates.push(GateResult {
            name: "Required Files".to_string(),
            passed: true,
            message: msg,
            elapsed_ms: g1_start.elapsed().as_secs_f64() * 1000.0,
        }),
        Err(err) => {
            eprintln!("[FAIL] Required Files: {}", err);
            gates.push(GateResult {
                name: "Required Files".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g1_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    // Gate 2: SoC Profiles Schema
    let g2_start = Instant::now();
    let mut sm8975_bw_opt: Option<f64> = None;
    match verify_soc_profiles_json(repo_root) {
        Ok(meta) => {
            sm8975_bw_opt = meta.sm8975_peak_bw_gbps;
            gates.push(GateResult {
                name: "SoC Profiles Schema".to_string(),
                passed: true,
                message: format!(
                    "{} profiles, {} numeric envelopes verified",
                    meta.profile_count, meta.validated_numeric_fields
                ),
                elapsed_ms: g2_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
        Err(err) => {
            eprintln!("[FAIL] SoC Profiles Schema: {}", err);
            gates.push(GateResult {
                name: "SoC Profiles Schema".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g2_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    // Gate 3: KV-Cache & MoE LPDDR5X / LPDDR5X Ultra Pro Bandwidth Math
    let g3_start = Instant::now();
    match verify_kv_cache_and_moe_bandwidth_math(sm8975_bw_opt) {
        Ok(msg) => gates.push(GateResult {
            name: "KV-Cache & MoE Bandwidth Math".to_string(),
            passed: true,
            message: msg,
            elapsed_ms: g3_start.elapsed().as_secs_f64() * 1000.0,
        }),
        Err(err) => {
            eprintln!("[FAIL] KV-Cache & MoE Bandwidth Math: {}", err);
            gates.push(GateResult {
                name: "KV-Cache & MoE Bandwidth Math".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g3_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    // Gate 4: 20/20 JNI Symbol Parity
    let g4_start = Instant::now();
    match verify_jni_20_parity(repo_root) {
        Ok(msg) => gates.push(GateResult {
            name: "20/20 JNI Symbol Parity".to_string(),
            passed: true,
            message: msg,
            elapsed_ms: g4_start.elapsed().as_secs_f64() * 1000.0,
        }),
        Err(err) => {
            eprintln!("[FAIL] 20/20 JNI Symbol Parity: {}", err);
            gates.push(GateResult {
                name: "20/20 JNI Symbol Parity".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g4_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    // Gate 5: Runtime Performance Hooks
    let g5_start = Instant::now();
    match verify_runtime_performance_hooks(repo_root) {
        Ok(msg) => gates.push(GateResult {
            name: "SQLite WAL/MMap, onTrimMemory & cache_prompt Hooks".to_string(),
            passed: true,
            message: msg,
            elapsed_ms: g5_start.elapsed().as_secs_f64() * 1000.0,
        }),
        Err(err) => {
            eprintln!(
                "[FAIL] SQLite WAL/MMap, onTrimMemory & cache_prompt Hooks: {}",
                err
            );
            gates.push(GateResult {
                name: "SQLite WAL/MMap, onTrimMemory & cache_prompt Hooks".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g5_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    // Gate 6: NOSIH Project Concept Pillars (Privacy, 8 Models, 7 Sensors, 6 States, Night, Dual-Adapter, OEM Boundary)
    let g6_start = Instant::now();
    match verify_nosih_concept_pillars(repo_root) {
        Ok(msg) => gates.push(GateResult {
            name: "NOSIH Project Concept Pillars".to_string(),
            passed: true,
            message: msg,
            elapsed_ms: g6_start.elapsed().as_secs_f64() * 1000.0,
        }),
        Err(err) => {
            eprintln!("[FAIL] NOSIH Project Concept Pillars: {}", err);
            gates.push(GateResult {
                name: "NOSIH Project Concept Pillars".to_string(),
                passed: false,
                message: err,
                elapsed_ms: g6_start.elapsed().as_secs_f64() * 1000.0,
            });
        }
    }

    let total_elapsed_ms = total_start.elapsed().as_secs_f64() * 1000.0;
    let summary = VerifySummary {
        gates,
        total_elapsed_ms,
    };

    let failed = summary.gates.iter().filter(|g| !g.passed).count();
    if failed > 0 {
        eprintln!(
            "\n=== FAILED ({}/{} gates failed in {:.2} ms) ===",
            failed,
            summary.gates.len(),
            summary.total_elapsed_ms
        );
    } else {
        println!(
            "\n=== ALL {}/{} HETEROGENEOUS COMPUTE VERIFICATION CHECKS PASSED ({:.2} ms) ===",
            summary.gates.len(),
            summary.gates.len(),
            summary.total_elapsed_ms
        );
    }
    summary
}

pub fn locate_file(repo_root: &Path, filename: &str, preferred_relpaths: &[&str]) -> Option<PathBuf> {
    for rel in preferred_relpaths {
        let candidate = repo_root.join(rel);
        if candidate.is_file() {
            return Some(candidate);
        }
    }
    walk_find_file(repo_root, filename)
}

fn walk_find_file(dir: &Path, filename: &str) -> Option<PathBuf> {
    let entries = match fs::read_dir(dir) {
        Ok(rd) => rd,
        Err(_) => return None,
    };
    for entry in entries.flatten() {
        let path = entry.path();
        let file_name = match path.file_name().and_then(|s| s.to_str()) {
            Some(name) => name,
            None => continue,
        };
        if path.is_dir() {
            if file_name == ".git" || file_name == "build" || file_name == "target" || file_name == ".gradle" {
                continue;
            }
            if let Some(found) = walk_find_file(&path, filename) {
                return Some(found);
            }
        } else if file_name == filename {
            return Some(path);
        }
    }
    None
}

pub fn verify_required_files(repo_root: &Path) -> Result<String, String> {
    let specs: &[(&str, &[&str])] = &[
        (
            "NpuAcceleratorBackend.kt",
            &["app/src/main/java/com/nosih/compute/NpuAcceleratorBackend.kt"],
        ),
        (
            "GpuKvCacheOptimizer.kt",
            &[
                "app/src/main/java/com/nosih/llm/GpuKvCacheOptimizer.kt",
                "app/src/main/java/com/nosih/compute/GpuKvCacheOptimizer.kt",
            ],
        ),
        (
            "AdpfThermalPerformanceBridge.kt",
            &[
                "app/src/main/java/com/nosih/taskengine/AdpfThermalPerformanceBridge.kt",
                "app/src/main/java/com/nosih/compute/AdpfThermalPerformanceBridge.kt",
            ],
        ),
        (
            "NosihComputeOptimizationCard.kt",
            &["app/src/main/java/com/nosih/ui/NosihComputeOptimizationCard.kt"],
        ),
        ("nosih_soc_profiles.json", SOC_PROFILES_CANDIDATES),
        (
            "HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
            &[
                "docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
                "HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
            ],
        ),
    ];

    let mut found: Vec<(&str, PathBuf, u64)> = Vec::new();
    let mut missing: Vec<&str> = Vec::new();

    for &(name, candidates) in specs {
        match locate_file(repo_root, name, candidates) {
            None => missing.push(name),
            Some(path) => {
                let len = fs::metadata(&path)
                    .map(|m| m.len())
                    .map_err(|e| format!("Failed to stat {}: {}", path.display(), e))?;
                if len == 0 {
                    return Err(format!("Required file is empty: {}", path.display()));
                }
                found.push((name, path, len));
            }
        }
    }

    if !missing.is_empty() {
        return Err(format!(
            "Missing required heterogeneous optimization files: {}",
            missing.join(", ")
        ));
    }

    println!(
        "[PASS] All {}/{} heterogeneous compute optimization files verified",
        found.len(),
        specs.len()
    );
    for (name, path, len) in &found {
        let rel = path.strip_prefix(repo_root).unwrap_or(path.as_path());
        println!("       - {} -> {} ({} bytes)", name, rel.display(), len);
    }

    Ok(format!("{}/{} files verified", found.len(), specs.len()))
}

fn extract_profile_entries<'a>(payload: &'a JsonValue) -> Vec<&'a BTreeMap<String, JsonValue>> {
    if let Some(arr) = payload.as_array() {
        return arr.iter().filter_map(JsonValue::as_object).collect();
    }
    if let Some(obj) = payload.as_object() {
        for key in &["profiles", "soc_profiles", "socProfiles", "socs", "devices"] {
            if let Some(val) = obj.get(*key) {
                if let Some(arr) = val.as_array() {
                    return arr.iter().filter_map(JsonValue::as_object).collect();
                }
                if let Some(inner) = val.as_object() {
                    return inner.values().filter_map(JsonValue::as_object).collect();
                }
            }
        }
        let dict_vals: Vec<_> = obj.values().filter_map(JsonValue::as_object).collect();
        if !dict_vals.is_empty() {
            return dict_vals;
        }
    }
    Vec::new()
}

pub fn verify_soc_profiles_json(repo_root: &Path) -> Result<SocValidationMeta, String> {
    let soc_profiles_path = locate_file(repo_root, "nosih_soc_profiles.json", SOC_PROFILES_CANDIDATES)
        .ok_or_else(|| "nosih_soc_profiles.json not found".to_string())?;

    let raw = fs::read_to_string(&soc_profiles_path)
        .map_err(|e| format!("Failed to read {}: {}", soc_profiles_path.display(), e))?;
    let data = json::parse(&raw)
        .map_err(|e| format!("Failed to parse nosih_soc_profiles.json: {}", e))?;

    let profiles = extract_profile_entries(&data);
    if profiles.len() < 3 {
        return Err(format!(
            "Expected >= 3 SoC profiles in nosih_soc_profiles.json, found {}",
            profiles.len()
        ));
    }

    let blob_lower = raw.to_ascii_lowercase();
    for family in &["iqoo", "snapdragon", "dimensity"] {
        if !blob_lower.contains(family) {
            return Err(format!(
                "nosih_soc_profiles.json must include realistic '{}' profile coverage",
                family
            ));
        }
    }

    // Realistic numeric hardware envelope rules (supports 7–12 profiles including SM8975 iQOO 16,
    // SM8850 iQOO 15, SM8735 iQOO 16s, SM8750 iQOO 13, Dimensity 9400/9500, etc.)
    let range_rules: &[(&[&str], f64, f64, &str)] = &[
        (&["npu_tops", "npuTops", "tops"], 4.0, 200.0, "NPU TOPS"),
        (
            &[
                "mem_bandwidth_gbps",
                "memory_bandwidth_gbps",
                "memoryBandwidthGbps",
                "bandwidth_gbps",
                "dramBandwidthGbps",
            ],
            15.0,
            160.0,
            "DRAM bandwidth GB/s",
        ),
        (
            &[
                "ram_gb",
                "ramGb",
                "min_ram_gb",
                "minRamGb",
                "recommended_ram_gb",
            ],
            4.0,
            24.0,
            "RAM GB",
        ),
        (
            &[
                "recommended_gpu_layers",
                "gpu_offload_layers",
                "gpuOffloadLayers",
                "gpu_layers",
                "gpuLayers",
                "recommendedGpuLayers",
            ],
            0.0,
            128.0,
            "GPU offload layers (-ngl)",
        ),
        (
            &[
                "big_core_threads",
                "big_core_count",
                "bigCoreCount",
                "performance_cores",
                "perfCores",
                "threads",
                "recommended_threads",
                "recommendedThreads",
            ],
            1.0,
            16.0,
            "CPU thread/core count",
        ),
        (
            &[
                "target_decode_tps",
                "estimated_decode_tps",
                "estimatedDecodeTps",
                "decode_tps",
                "decodeTps",
            ],
            5.0,
            120.0,
            "Decode tok/s",
        ),
        (
            &[
                "target_prefill_tps",
                "estimated_prefill_tps",
                "estimatedPrefillTps",
                "prefill_tps",
                "prefillTps",
            ],
            20.0,
            2500.0,
            "Prefill tok/s",
        ),
        (
            &[
                "thermal_throttle_c",
                "thermal_hard_cutoff_c",
                "thermal_cutoff_c",
                "thermalCutoffC",
                "max_temp_c",
                "maxTempC",
                "soft_throttle_c",
                "thermal_limit_c",
            ],
            34.0,
            55.0,
            "Thermal threshold C",
        ),
    ];

    let mut validated_numeric_fields: usize = 0;
    let mut detected_iqoo_socs: Vec<String> = Vec::new();
    let mut sm8975_peak_bw_gbps: Option<f64> = None;

    for (idx, entry) in profiles.iter().enumerate() {
        let has_non_empty_str = entry
            .values()
            .any(|v| v.as_str().map(|s| !s.trim().is_empty()).unwrap_or(false));
        if !has_non_empty_str {
            return Err(format!(
                "Profile #{} in nosih_soc_profiles.json has no non-empty identifier/name fields",
                idx
            ));
        }

        // Flatten 1 level of nested sub-objects for envelope validation
        let mut flat: BTreeMap<&str, &JsonValue> = BTreeMap::new();
        for (k, v) in *entry {
            flat.insert(k.as_str(), v);
            if let Some(sub) = v.as_object() {
                for (sk, sv) in sub {
                    flat.insert(sk.as_str(), sv);
                }
            }
        }

        // Track known iQOO flagship/series SoC IDs
        if let Some(soc_id) = flat.get("soc_id").and_then(|v| v.as_str()) {
            let is_known_iqoo = matches!(
                soc_id,
                "SM8975" | "SM8850" | "SM8750" | "SM8735" | "SM8650" | "SM8635" | "MT6991" | "MT6989"
            ) || flat
                .get("reference_devices")
                .and_then(|v| v.as_array())
                .map(|arr| {
                    arr.iter().any(|d| {
                        d.as_str()
                            .map(|s| s.to_ascii_lowercase().contains("iqoo"))
                            .unwrap_or(false)
                    })
                })
                .unwrap_or(false);
            if is_known_iqoo {
                detected_iqoo_socs.push(soc_id.to_string());
            }
            if soc_id == "SM8975" {
                if let Some(bw) = flat.get("memory_bandwidth_gbps").and_then(|v| v.as_f64()) {
                    sm8975_peak_bw_gbps = Some(bw);
                }
            }
        }

        for &(aliases, lo, hi, desc) in range_rules {
            for &k in aliases {
                if let Some(val) = flat.get(k).and_then(|v| v.as_f64()) {
                    if val < lo || val > hi {
                        return Err(format!(
                            "Profile #{} field '{}' ({}) = {} outside realistic range [{}, {}]",
                            idx, k, desc, val, lo, hi
                        ));
                    }
                    validated_numeric_fields += 1;
                }
            }
        }

        // Validate thermal_throttle_c < thermal_hard_cutoff_c when both exist
        if let (Some(soft), Some(hard)) = (
            flat.get("thermal_throttle_c").and_then(|v| v.as_f64()),
            flat.get("thermal_hard_cutoff_c").and_then(|v| v.as_f64()),
        ) {
            if soft >= hard {
                return Err(format!(
                    "Profile #{} thermal_throttle_c ({}) must be < thermal_hard_cutoff_c ({})",
                    idx, soft, hard
                ));
            }
        }

        // Validate NPU/GPU/CPU split percentages sum to 100 when present
        let split_keys = [
            ("npu_percent", "gpu_percent", "cpu_percent"),
            ("npuPercent", "gpuPercent", "cpuPercent"),
            ("npu_split", "gpu_split", "cpu_split"),
        ];
        for &(kn, kg, kc) in &split_keys {
            if let (Some(vn), Some(vg), Some(vc)) = (
                flat.get(kn).and_then(|v| v.as_i64()),
                flat.get(kg).and_then(|v| v.as_i64()),
                flat.get(kc).and_then(|v| v.as_i64()),
            ) {
                let total = vn + vg + vc;
                if total != 100 {
                    return Err(format!(
                        "Profile #{} split ({},{},{}) sums to {}, expected 100",
                        idx, kn, kg, kc, total
                    ));
                }
            }
        }
    }

    if validated_numeric_fields < 3 {
        return Err(format!(
            "Expected realistic numeric hardware specs in nosih_soc_profiles.json, validated only {}",
            validated_numeric_fields
        ));
    }

    // Cross-check target_flagship_model KV byte constants
    if let Some(flagship) = data.get("target_flagship_model").and_then(JsonValue::as_object) {
        if let (Some(fp16_b), Some(q8_b), Some(q4_b)) = (
            flagship.get("kv_bytes_per_token_fp16").and_then(JsonValue::as_f64),
            flagship.get("kv_bytes_per_token_q8_0").and_then(JsonValue::as_f64),
            flagship.get("kv_bytes_per_token_q4_0").and_then(JsonValue::as_f64),
        ) {
            let q8_sav = (1.0 - q8_b / fp16_b) * 100.0;
            let q4_sav = (1.0 - q4_b / fp16_b) * 100.0;
            if !(46.5..=50.5).contains(&q8_sav) {
                return Err(format!(
                    "target_flagship_model Q8_0 KV savings {:.2}% outside expected ~47-50%",
                    q8_sav
                ));
            }
            if !(71.0..=73.0).contains(&q4_sav) {
                return Err(format!(
                    "target_flagship_model Q4_0 KV savings {:.2}% outside expected ~72%",
                    q4_sav
                ));
            }
        }
    }

    let fleet_note = if (7..=12).contains(&profiles.len()) {
        "within 7-12 fleet target"
    } else {
        "custom fleet count"
    };

    println!(
        "[PASS] nosih_soc_profiles.json schema validated ({} profiles [{}], iQOO/Snapdragon/Dimensity present, {} numeric envelopes verified)",
        profiles.len(),
        fleet_note,
        validated_numeric_fields
    );
    if !detected_iqoo_socs.is_empty() {
        println!(
            "       - iQOO-relevant SoC profiles detected: {}",
            detected_iqoo_socs.join(", ")
        );
    }

    Ok(SocValidationMeta {
        profile_count: profiles.len(),
        validated_numeric_fields,
        detected_iqoo_socs,
        sm8975_peak_bw_gbps,
    })
}

/// Computes `LFM2.5-8B-A1B Q4_K_M` KV-cache sizes & decode throughput across 4k/8k/16k/32k contexts.
pub fn compute_lfm25_decode_model(effective_bw_gbps: f64) -> Result<Vec<KvBandwidthRow>, String> {
    // 2 (K & V) * 6 GQA layers * 8 KV heads * 64 head_dim = 6,144 elements / token
    let gqa_layers: usize = 6;
    let num_kv_heads: usize = 8;
    let head_dim: usize = 64;
    let elements_per_tok: f64 = (2 * gqa_layers * num_kv_heads * head_dim) as f64;

    let bpe_fp16: f64 = 2.0; // 12,288 B/tok
    let bpe_q8: f64 = 34.0 / 32.0; // 6,528 B/tok (-46.875%)
    let bpe_q4: f64 = 18.0 / 32.0; // 3,456 B/tok (-71.875%)

    if (elements_per_tok * bpe_fp16) as u64 != 12_288 {
        return Err("FP16 KV bytes/token mismatch (expected 12,288)".to_string());
    }
    if (elements_per_tok * bpe_q8) as u64 != 6_528 {
        return Err("Q8_0 KV bytes/token mismatch (expected 6,528)".to_string());
    }
    if (elements_per_tok * bpe_q4) as u64 != 3_456 {
        return Err("Q4_0 KV bytes/token mismatch (expected 3,456)".to_string());
    }

    let active_weights_gb: f64 = 1085.0 / 1024.0;
    let contexts: [usize; 4] = [4096, 8192, 16384, 32768];
    let mut rows = Vec::with_capacity(contexts.len());

    let mut prev_fp16_tps: Option<f64> = None;
    for &ctx in &contexts {
        let ctx_f = ctx as f64;
        let fp16_bytes = elements_per_tok * ctx_f * bpe_fp16;
        let q8_bytes = elements_per_tok * ctx_f * bpe_q8;
        let q4_bytes = elements_per_tok * ctx_f * bpe_q4;

        let mib = 1024.0_f64 * 1024.0_f64;
        let gib = mib * 1024.0_f64;

        let fp16_kv_mb = fp16_bytes / mib;
        let q8_kv_mb = q8_bytes / mib;
        let q4_kv_mb = q4_bytes / mib;

        let fp16_tps = effective_bw_gbps / (active_weights_gb + fp16_bytes / gib);
        let q8_tps = effective_bw_gbps / (active_weights_gb + q8_bytes / gib);
        let q4_tps = effective_bw_gbps / (active_weights_gb + q4_bytes / gib);

        let q8_savings = (1.0 - q8_kv_mb / fp16_kv_mb) * 100.0;
        let q4_savings = (1.0 - q4_kv_mb / fp16_kv_mb) * 100.0;

        if !(46.5..=50.5).contains(&q8_savings) {
            return Err(format!(
                "Unexpected Q8_0 KV savings {:.2}% at ctx={}",
                q8_savings, ctx
            ));
        }
        if !(71.0..=73.0).contains(&q4_savings) {
            return Err(format!(
                "Unexpected Q4_0 KV savings {:.2}% at ctx={}",
                q4_savings, ctx
            ));
        }
        if !(q4_tps > q8_tps && q8_tps > fp16_tps) {
            return Err(format!(
                "Expected Q4_0 > Q8_0 > FP16 decode tok/s at ctx={}",
                ctx
            ));
        }
        if let Some(prev) = prev_fp16_tps {
            if fp16_tps >= prev {
                return Err(
                    "Decode tok/s should decrease monotonically as KV cache grows".to_string(),
                );
            }
        }
        prev_fp16_tps = Some(fp16_tps);

        rows.push(KvBandwidthRow {
            ctx_tokens: ctx,
            fp16_kv_mb,
            q8_kv_mb,
            q4_kv_mb,
            fp16_tps,
            q8_tps,
            q4_tps,
        });
    }

    Ok(rows)
}

pub fn verify_kv_cache_and_moe_bandwidth_math(sm8975_peak_bw_gbps: Option<f64>) -> Result<String, String> {
    // 1. Baseline SM8750 (iQOO 13) LPDDR5X: 84.8 GB/s peak @ ~62% efficiency -> 52.6 GB/s
    let baseline_rows = compute_lfm25_decode_model(52.6)?;
    for row in &baseline_rows {
        if row.ctx_tokens <= 16384 && row.q8_tps < 35.0 {
            return Err(format!(
                "Expected >= 35 tok/s flagship MoE sweet spot at {} ctx, got {:.1}",
                row.ctx_tokens, row.q8_tps
            ));
        }
    }

    // 2. Flagship SM8975 (iQOO 16) LPDDR5X Ultra Pro: 102.4 GB/s peak (or profile override) @ 65% efficiency
    let ultra_pro_peak = sm8975_peak_bw_gbps.unwrap_or(102.4);
    let ultra_pro_eff = ultra_pro_peak * 0.65;
    let iqoo16_rows = compute_lfm25_decode_model(ultra_pro_eff)?;
    for (base, ultra) in baseline_rows.iter().zip(iqoo16_rows.iter()) {
        if ultra.q8_tps <= base.q8_tps {
            return Err(format!(
                "Expected SM8975 LPDDR5X Ultra Pro tok/s ({:.1}) > SM8750 baseline ({:.1}) at ctx={}",
                ultra.q8_tps, base.q8_tps, base.ctx_tokens
            ));
        }
    }

    println!("[INFO] LFM2.5-8B-A1B Q4_K_M (1.5B active, 6 GQA + 18 LIV) KV-Cache & LPDDR5X Decode Model:");
    println!("       [SM8750 iQOO 13 Baseline: 84.8 GB/s LPDDR5X -> 52.6 GB/s effective]");
    println!("       Ctx   | FP16 KV (MB) | Q8_0 KV (MB) | Q4_0 KV (MB) | FP16 tok/s | Q8_0 tok/s | Q4_0 tok/s");
    for r in &baseline_rows {
        println!(
            "       {:2}k   | {:12.1} | {:12.1} | {:12.1} | {:10.1} | {:10.1} | {:10.1}",
            r.ctx_tokens / 1024,
            r.fp16_kv_mb,
            r.q8_kv_mb,
            r.q4_kv_mb,
            r.fp16_tps,
            r.q8_tps,
            r.q4_tps
        );
    }
    println!(
        "       [SM8975 iQOO 16 Flagship: {:.1} GB/s LPDDR5X Ultra Pro -> {:.2} GB/s effective]",
        ultra_pro_peak, ultra_pro_eff
    );
    println!("       Ctx   | FP16 KV (MB) | Q8_0 KV (MB) | Q4_0 KV (MB) | FP16 tok/s | Q8_0 tok/s | Q4_0 tok/s");
    for r in &iqoo16_rows {
        println!(
            "       {:2}k   | {:12.1} | {:12.1} | {:12.1} | {:10.1} | {:10.1} | {:10.1}",
            r.ctx_tokens / 1024,
            r.fp16_kv_mb,
            r.q8_kv_mb,
            r.q4_kv_mb,
            r.fp16_tps,
            r.q8_tps,
            r.q4_tps
        );
    }
    println!("[PASS] KV-cache quantization (-46.9% Q8_0, -71.9% Q4_0) & LPDDR5X / Ultra Pro MoE bandwidth math verified");

    Ok("KV quantization & LPDDR5X / Ultra Pro decode model verified across 4k-32k".to_string())
}

fn is_ident_char(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

fn is_java_type_char(b: u8) -> bool {
    b.is_ascii_alphanumeric() || matches!(b, b'_' | b'[' | b']' | b'<' | b'>' | b'$')
}

/// Zero-dependency extractor for Java `(private|public|protected)? static native <type> (native\w+)\s*\(`.
pub fn extract_java_native_methods(java_src: &str) -> BTreeSet<String> {
    let mut methods = BTreeSet::new();
    let bytes = java_src.as_bytes();
    let len = bytes.len();
    let mut i = 0;

    while i < len {
        // Find word "static"
        if bytes[i..].starts_with(b"static")
            && (i == 0 || !is_ident_char(bytes[i - 1]))
            && (i + 6 == len || !is_ident_char(bytes[i + 6]))
        {
            let mut j = i + 6;
            while j < len && bytes[j].is_ascii_whitespace() {
                j += 1;
            }
            if bytes[j..].starts_with(b"native")
                && (j + 6 < len && bytes[j + 6].is_ascii_whitespace())
            {
                j += 6;
                while j < len && bytes[j].is_ascii_whitespace() {
                    j += 1;
                }
                // Return type token
                let type_start = j;
                while j < len && is_java_type_char(bytes[j]) {
                    j += 1;
                }
                if j > type_start {
                    while j < len && bytes[j].is_ascii_whitespace() {
                        j += 1;
                    }
                    // Method name starting with "native"
                    if bytes[j..].starts_with(b"native") {
                        let name_start = j;
                        while j < len && is_ident_char(bytes[j]) {
                            j += 1;
                        }
                        let name_end = j;
                        while j < len && bytes[j].is_ascii_whitespace() {
                            j += 1;
                        }
                        if j < len && bytes[j] == b'(' {
                            if let Ok(name) = std::str::from_utf8(&bytes[name_start..name_end]) {
                                methods.insert(name.to_string());
                            }
                        }
                    }
                }
            }
            i += 6;
        } else {
            i += 1;
        }
    }
    methods
}

/// Zero-dependency extractor for C++ `Java_com_nosih_mft_NosihFineTuner_(native\w+)\s*\(`.
pub fn extract_cpp_jni_exports(cpp_src: &str) -> BTreeSet<String> {
    let prefix = b"Java_com_nosih_mft_NosihFineTuner_";
    let mut methods = BTreeSet::new();
    let bytes = cpp_src.as_bytes();
    let len = bytes.len();
    let mut i = 0;

    while i + prefix.len() < len {
        if bytes[i..].starts_with(prefix) {
            let mut j = i + prefix.len();
            if bytes[j..].starts_with(b"native") {
                let name_start = j;
                while j < len && is_ident_char(bytes[j]) {
                    j += 1;
                }
                let name_end = j;
                while j < len && bytes[j].is_ascii_whitespace() {
                    j += 1;
                }
                if j < len && bytes[j] == b'(' {
                    if let Ok(name) = std::str::from_utf8(&bytes[name_start..name_end]) {
                        methods.insert(name.to_string());
                    }
                }
            }
            i += prefix.len();
        } else {
            i += 1;
        }
    }
    methods
}

pub fn verify_jni_20_parity(repo_root: &Path) -> Result<String, String> {
    let java_path = repo_root.join("mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java");
    let cpp_path = repo_root.join("mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp");
    if !java_path.is_file() {
        return Err(format!("Missing {}", java_path.display()));
    }
    if !cpp_path.is_file() {
        return Err(format!("Missing {}", cpp_path.display()));
    }

    let java_src = fs::read_to_string(&java_path)
        .map_err(|e| format!("Failed reading {}: {}", java_path.display(), e))?;
    let cpp_src = fs::read_to_string(&cpp_path)
        .map_err(|e| format!("Failed reading {}: {}", cpp_path.display(), e))?;

    let java_natives = extract_java_native_methods(&java_src);
    let cpp_exports = extract_cpp_jni_exports(&cpp_src);

    if java_natives.len() < 20 {
        return Err(format!(
            "Expected >= 20 JNI methods in NosihFineTuner.java, found {}: {:?}",
            java_natives.len(),
            java_natives
        ));
    }

    if java_natives != cpp_exports {
        let only_java: Vec<&String> = java_natives.difference(&cpp_exports).collect();
        let only_cpp: Vec<&String> = cpp_exports.difference(&java_natives).collect();
        return Err(format!(
            "JNI symbol mismatch! Only in Java: {:?}, Only in C++: {:?}",
            only_java, only_cpp
        ));
    }

    println!(
        "[PASS] Full {}/{} JNI symbol parity verified (NosihFineTuner.java <-> nosih_finetuner_jni.cpp)",
        java_natives.len(),
        cpp_exports.len()
    );
    Ok(format!("{}/{} JNI parity", java_natives.len(), cpp_exports.len()))
}

fn contains_token_seq_ci(haystack: &str, tokens: &[&str]) -> bool {
    let lower = haystack.to_ascii_lowercase();
    let bytes = lower.as_bytes();
    let first = tokens[0].as_bytes();
    let mut pos = 0;

    while pos + first.len() <= bytes.len() {
        if let Some(rel) = lower[pos..].find(tokens[0]) {
            let mut idx = pos + rel + first.len();
            let mut matched = true;
            for &tok in &tokens[1..] {
                while idx < bytes.len() && bytes[idx].is_ascii_whitespace() {
                    idx += 1;
                }
                if !bytes[idx..].starts_with(tok.as_bytes()) {
                    matched = false;
                    break;
                }
                idx += tok.len();
            }
            if matched {
                return true;
            }
            pos = pos + rel + 1;
        } else {
            break;
        }
    }
    false
}

pub fn verify_runtime_performance_hooks(repo_root: &Path) -> Result<String, String> {
    // 1. ChatDb.kt: SQLite WAL + PRAGMA mmap_size
    let chat_db_path = repo_root.join("app/src/main/java/com/nosih/chat/ChatDb.kt");
    if !chat_db_path.is_file() {
        return Err("Missing ChatDb.kt".to_string());
    }
    let chat_db_src = fs::read_to_string(&chat_db_path)
        .map_err(|e| format!("Failed reading ChatDb.kt: {}", e))?;
    let has_wal = chat_db_src.contains("enableWriteAheadLogging")
        || chat_db_src.contains("setWriteAheadLoggingEnabled")
        || contains_token_seq_ci(&chat_db_src, &["journal_mode", "=", "wal"]);
    let has_mmap = contains_token_seq_ci(&chat_db_src, &["pragma", "mmap_size"]);
    if !has_wal {
        return Err(
            "ChatDb.kt must enable SQLite WAL (enableWriteAheadLogging or PRAGMA journal_mode=WAL)"
                .to_string(),
        );
    }
    if !has_mmap {
        return Err(
            "ChatDb.kt must configure PRAGMA mmap_size for zero-copy read speed".to_string(),
        );
    }

    // 2. NosihApp.kt: override fun onTrimMemory(
    let app_path = repo_root.join("app/src/main/java/com/nosih/NosihApp.kt");
    if !app_path.is_file() {
        return Err("Missing NosihApp.kt".to_string());
    }
    let app_src = fs::read_to_string(&app_path)
        .map_err(|e| format!("Failed reading NosihApp.kt: {}", e))?;
    if !contains_token_seq_ci(&app_src, &["override", "fun", "ontrimmemory", "("]) {
        return Err(
            "NosihApp.kt must override onTrimMemory(level: Int) to release caches under Android memory pressure"
                .to_string(),
        );
    }

    // 3. LocalOnDeviceModelClient.kt: cache_prompt
    let llm_path = repo_root.join("app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt");
    if !llm_path.is_file() {
        return Err("Missing LocalOnDeviceModelClient.kt".to_string());
    }
    let llm_src = fs::read_to_string(&llm_path)
        .map_err(|e| format!("Failed reading LocalOnDeviceModelClient.kt: {}", e))?;
    if !llm_src.contains("cache_prompt") {
        return Err(
            "LocalOnDeviceModelClient.kt must send 'cache_prompt' to enable llama.cpp KV prefix-cache reuse"
                .to_string(),
        );
    }

    println!(
        "[PASS] Runtime performance hooks verified: ChatDb.kt (WAL + mmap_size), NosihApp.kt (onTrimMemory), LocalOnDeviceModelClient.kt (cache_prompt)"
    );
    Ok("ChatDb.kt, NosihApp.kt, LocalOnDeviceModelClient.kt verified".to_string())
}

/// Validates all 8 NOSIH Project Concept architectural pillars and traceability documentation:
/// 3 Privacy Modes (`FULLY_OFFLINE` default), 8 Specialized Model roles, 7 Sensor domains,
/// 6 Persistent Agent states, 8 Night Intelligence tasks & Adaptive Scheduling controls,
/// Learning History, Dual-Adapter Personalization Demo, Level 1 APK vs Level 2 iQOO OEM boundary,
/// and `docs/NOSIH_PROJECT_CONCEPT.md`.
pub fn verify_nosih_concept_pillars(repo_root: &Path) -> Result<String, String> {
    let pillar_specs: &[(&str, &str, &[&str])] = &[
        (
            "3 Privacy Modes (FULLY_OFFLINE default)",
            "app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt",
            &[
                "enum class NosihOperatingMode",
                "FULLY_OFFLINE",
                "LOCAL_PLUS_INTERNET",
                "EXTERNAL_API_AUTHORIZED",
                "NosihOperatingMode.FULLY_OFFLINE.name",
            ],
        ),
        (
            "8 Specialized Model Roles",
            "app/src/main/java/com/nosih/llm/ModelRegistryManager.kt",
            &[
                "enum class SpecializedModelRole",
                "MAIN_LLM",
                "VISION_VLM",
                "OCR_ENGINE",
                "SPEECH_TO_TEXT",
                "TEXT_TO_SPEECH",
                "EMBEDDING",
                "CLASSIFIER",
                "LORA_ADAPTER",
            ],
        ),
        (
            "7 Sensor Domains",
            "app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt",
            &[
                "enum class SensorKind",
                "MICROPHONE",
                "CAMERA",
                "ACCELEROMETER",
                "GYROSCOPE",
                "AMBIENT_LIGHT",
                "LOCATION",
                "BATTERY_THERMAL",
            ],
        ),
        (
            "6 Persistent Agent States",
            "app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt",
            &[
                "enum class PersistentTaskState",
                "PENDING",
                "RUNNING",
                "WAITING_FOR_PERMISSION",
                "PAUSED",
                "COMPLETED",
                "FAILED",
            ],
        ),
        (
            "8 Adaptive Night Scheduling Controls",
            "app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt",
            &[
                "CHARGE_ONLY",
                "CHARGE_AND_IDLE",
                "windowStartHour",
                "windowEndHour",
                "wifiOnlyWebRetrieval",
                "maxEnergyBudgetMah",
                "maxTempCelsius",
                "maxStorageAllocationMb",
                "pauseAllLearning",
            ],
        ),
        (
            "8 Night Intelligence Tasks & Learning History",
            "app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt",
            &[
                "onContinueEligibleTasks",
                "data class LearningHistorySummary",
                "fun learningHistorySummary",
            ],
        ),
        (
            "Dual-Adapter Personalization Demo",
            "app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt",
            &[
                "CONCISE_EXECUTIVE_ENGLISH",
                "DETAILED_TAMIL_ENGLISH",
                "persona_a_concise.nsl1",
                "persona_b_tanglish.nsl1",
                "fun toMarkdownSummary",
            ],
        ),
        (
            "Level 1 APK vs Level 2 iQOO OEM Boundary",
            "app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt",
            &[
                "enum class IntegrationTier",
                "LEVEL_1_NOSIH_APK",
                "LEVEL_2_IQOO_OEM",
                "fun level1Capabilities",
                "fun level2OemCapabilities",
                "fun auditCapabilities",
            ],
        ),
        (
            "10-Step Builders Cup Demo & Concept Doc",
            "docs/NOSIH_PROJECT_CONCEPT.md",
            &[
                "ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE.",
                "FULLY_OFFLINE",
                "LEVEL_1_NOSIH_APK",
                "LEVEL_2_IQOO_OEM",
                "persona_a_concise.nsl1",
                "persona_b_tanglish.nsl1",
            ],
        ),
    ];

    let mut total_tokens = 0usize;
    let mut failures: Vec<String> = Vec::new();
    for &(pillar, rel, needles) in pillar_specs {
        let full_path = repo_root.join(rel);
        let content = match fs::read_to_string(&full_path) {
            Ok(c) => c,
            Err(e) => {
                failures.push(format!("{}: cannot read {} ({})", pillar, rel, e));
                continue;
            }
        };
        for &needle in needles {
            total_tokens += 1;
            if !content.contains(needle) {
                failures.push(format!("{}: missing '{}' in {}", pillar, needle, rel));
            }
        }
    }

    if !failures.is_empty() {
        return Err(failures.join("; "));
    }

    println!(
        "[PASS] NOSIH Project Concept Pillars verified ({}/{} pillars, {} contract tokens matched)",
        pillar_specs.len(),
        pillar_specs.len(),
        total_tokens
    );
    Ok(format!(
        "{}/{} pillars, {} contract tokens verified",
        pillar_specs.len(),
        pillar_specs.len(),
        total_tokens
    ))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn kv_bandwidth_math_matches_python_reference() {
        let rows = compute_lfm25_decode_model(52.6).expect("valid baseline model");
        assert_eq!(rows.len(), 4);
        assert!((rows[0].fp16_kv_mb - 48.0).abs() < 1e-6);
        assert!((rows[0].q8_kv_mb - 25.5).abs() < 1e-6);
        assert!((rows[0].q4_kv_mb - 13.5).abs() < 1e-6);
        assert!((rows[2].q8_kv_mb - 102.0).abs() < 1e-6);
        assert!((rows[3].fp16_kv_mb - 384.0).abs() < 1e-6);
        assert!((rows[2].q8_tps - 45.4).abs() < 0.1);
    }

    #[test]
    fn jni_extractors_match_java_and_cpp() {
        let java = r#"
            private static native String nativeBuildInfo();
            public static native double[] nativeGenerateTokens(long h, int[] ids);
            static native void nativeClose(long handle);
        "#;
        let cpp = r#"
            JNIEXPORT jstring JNICALL Java_com_nosih_mft_NosihFineTuner_nativeBuildInfo(JNIEnv* env, jclass) {}
            JNIEXPORT jdoubleArray JNICALL Java_com_nosih_mft_NosihFineTuner_nativeGenerateTokens(
                JNIEnv* env, jclass) {}
            JNIEXPORT void JNICALL Java_com_nosih_mft_NosihFineTuner_nativeClose(JNIEnv* env, jclass, jlong h) {}
        "#;
        let j = extract_java_native_methods(java);
        let c = extract_cpp_jni_exports(cpp);
        assert_eq!(j.len(), 3);
        assert_eq!(j, c);
    }

    #[test]
    fn token_sequence_matcher_handles_whitespace_and_case() {
        assert!(contains_token_seq_ci(
            "db.rawQuery(\"PRAGMA   mmap_size=67108864\", null)",
            &["pragma", "mmap_size"]
        ));
        assert!(contains_token_seq_ci(
            "override  fun\nonTrimMemory (level: Int)",
            &["override", "fun", "ontrimmemory", "("]
        ));
    }

    #[test]
    fn concept_pillars_gate_rejects_empty_repo() {
        let tmp = std::env::temp_dir().join("nosih_empty_pillars_test");
        let _ = fs::remove_dir_all(&tmp);
        fs::create_dir_all(&tmp).unwrap();
        let err = verify_nosih_concept_pillars(&tmp).unwrap_err();
        assert!(err.contains("PrivacyGuardian.kt"));
        assert!(err.contains("AndroidIntegrationBoundary.kt"));
        let _ = fs::remove_dir_all(&tmp);
    }
}
