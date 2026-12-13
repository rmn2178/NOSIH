use std::fs;
use std::path::PathBuf;

use nosih_iqoo16_bench::bench_scorer;
use nosih_iqoo16_bench::soak::{self, BypassPolicy, SoakConfig, SoakMode};
use nosih_iqoo16_bench::verify;

#[test]
fn verify_supports_10_profile_iqoo16_fleet_with_sm8975_sm8850_sm8735() {
    let tmp = std::env::temp_dir().join("nosih_soc_fleet_10_profiles_test");
    let _ = fs::remove_dir_all(&tmp);
    let assets_dir = tmp.join("app/src/main/assets");
    fs::create_dir_all(&assets_dir).unwrap();

    let json_payload = r#"{
      "target_flagship_model": {
        "kv_bytes_per_token_fp16": 12288,
        "kv_bytes_per_token_q8_0": 6528,
        "kv_bytes_per_token_q4_0": 3456
      },
      "profiles": {
        "SM8975": {
          "soc_id": "SM8975",
          "marketing_name": "Qualcomm Snapdragon 8 Elite Extreme Gen 6",
          "reference_devices": ["iQOO 16"],
          "memory_bandwidth_gbps": 102.4,
          "recommended_gpu_layers": 99,
          "big_core_threads": 6,
          "target_decode_tps": 57.0,
          "target_prefill_tps": 1150.0,
          "thermal_throttle_c": 41.0,
          "thermal_hard_cutoff_c": 45.0
        },
        "SM8850": {
          "soc_id": "SM8850",
          "marketing_name": "Qualcomm Snapdragon 8 Elite Gen 5",
          "reference_devices": ["iQOO 15"],
          "memory_bandwidth_gbps": 96.0,
          "recommended_gpu_layers": 99,
          "big_core_threads": 6,
          "target_decode_tps": 50.0,
          "target_prefill_tps": 900.0,
          "thermal_throttle_c": 40.5,
          "thermal_hard_cutoff_c": 44.0
        },
        "SM8735": {
          "soc_id": "SM8735",
          "marketing_name": "Qualcomm Snapdragon 8s Gen 4",
          "reference_devices": ["iQOO 16s"],
          "memory_bandwidth_gbps": 76.8,
          "recommended_gpu_layers": 24,
          "big_core_threads": 5,
          "target_decode_tps": 36.0,
          "target_prefill_tps": 520.0,
          "thermal_throttle_c": 39.5,
          "thermal_hard_cutoff_c": 43.0
        },
        "SM8750": {
          "soc_id": "SM8750",
          "marketing_name": "Qualcomm Snapdragon 8 Elite",
          "reference_devices": ["iQOO 13"],
          "memory_bandwidth_gbps": 84.8,
          "target_decode_tps": 42.0,
          "thermal_throttle_c": 40.0,
          "thermal_hard_cutoff_c": 43.0
        },
        "SM8650": {
          "soc_id": "SM8650",
          "marketing_name": "Qualcomm Snapdragon 8 Gen 3",
          "memory_bandwidth_gbps": 76.8,
          "target_decode_tps": 34.0,
          "thermal_throttle_c": 39.0,
          "thermal_hard_cutoff_c": 43.0
        },
        "SM8635": {
          "soc_id": "SM8635",
          "marketing_name": "Qualcomm Snapdragon 8s Gen 3",
          "memory_bandwidth_gbps": 67.2,
          "target_decode_tps": 26.0,
          "thermal_throttle_c": 38.5,
          "thermal_hard_cutoff_c": 42.5
        },
        "MT6991": {
          "soc_id": "MT6991",
          "marketing_name": "MediaTek Dimensity 9400",
          "memory_bandwidth_gbps": 85.3,
          "target_decode_tps": 40.0,
          "thermal_throttle_c": 39.5,
          "thermal_hard_cutoff_c": 43.0
        },
        "MT6989": {
          "soc_id": "MT6989",
          "marketing_name": "MediaTek Dimensity 9300+",
          "memory_bandwidth_gbps": 76.8,
          "target_decode_tps": 31.0,
          "thermal_throttle_c": 39.0,
          "thermal_hard_cutoff_c": 42.5
        },
        "SM7675": {
          "soc_id": "SM7675",
          "marketing_name": "Qualcomm Snapdragon 7+ Gen 3",
          "memory_bandwidth_gbps": 67.2,
          "target_decode_tps": 22.0,
          "thermal_throttle_c": 38.0,
          "thermal_hard_cutoff_c": 42.0
        },
        "GENERIC_8GB_ARM64": {
          "soc_id": "GENERIC_8GB_ARM64",
          "marketing_name": "Generic 8 GB ARM64",
          "memory_bandwidth_gbps": 44.0,
          "target_decode_tps": 16.5,
          "thermal_throttle_c": 37.5,
          "thermal_hard_cutoff_c": 41.5
        }
      }
    }"#;

    fs::write(assets_dir.join("nosih_soc_profiles.json"), json_payload).unwrap();
    let meta = verify::verify_soc_profiles_json(&tmp).expect("10-profile fleet validates cleanly");
    assert_eq!(meta.profile_count, 10);
    assert_eq!(meta.sm8975_peak_bw_gbps, Some(102.4));
    assert!(meta.detected_iqoo_socs.iter().any(|s| s == "SM8975"));
    assert!(meta.detected_iqoo_socs.iter().any(|s| s == "SM8850"));
    assert!(meta.detected_iqoo_socs.iter().any(|s| s == "SM8735"));

    let _ = fs::remove_dir_all(&tmp);
}

#[test]
fn verify_passes_live_nosih_repo() {
    let manifest_dir = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
    // rust/crates/nosih-iqoo16-bench -> ../../../ is NOSIH repo root
    let repo_root = manifest_dir
        .parent()
        .and_then(|p| p.parent())
        .and_then(|p| p.parent())
        .expect("repo root");
    let summary = verify::run_verify(repo_root);
    assert!(summary.all_passed(), "Expected all 6 gates to pass on NOSIH repo");
    assert_eq!(summary.gates.len(), 6);
}

#[test]
fn bench_scorer_merges_blind_judge_overrides_and_notes() {
    let tmp = std::env::temp_dir().join("nosih_judge_override_integration_test");
    let _ = fs::remove_dir_all(&tmp);
    let run_a = tmp.join("run_iqoo16");
    let run_b = tmp.join("run_iqoo13");
    let judge = tmp.join("judge");
    fs::create_dir_all(&run_a).unwrap();
    fs::create_dir_all(&run_b).unwrap();
    fs::create_dir_all(&judge).unwrap();

    let res_a = r#"{"results":[{
        "id":"nav-multi-app","category":"control","difficulty":"hard","verdict":"graded",
        "wall_s":18.0,"model_turns":4,"confirms":1,
        "rubric":[
            {"id":"auto_state","kind":"device","points":2,"score":1.0},
            {"id":"judge_quality","kind":"judge","points":3,"score":null}
        ],
        "timings":[{"step":1,"model_ms":600,"ttfb_ms":90,"out_ms":70,"tool_ms":30,"settle_ms":120,"read_ms":40}]
    }]}"#;
    let res_b = r#"{"results":[{
        "id":"nav-multi-app","category":"control","difficulty":"hard","verdict":"graded",
        "wall_s":26.0,"model_turns":5,"confirms":1,
        "rubric":[
            {"id":"auto_state","kind":"device","points":2,"score":1.0},
            {"id":"judge_quality","kind":"judge","points":3,"score":null}
        ],
        "timings":[{"step":1,"model_ms":950,"ttfb_ms":140,"out_ms":110,"tool_ms":40,"settle_ms":150,"read_ms":50}]
    }]}"#;

    fs::write(run_a.join("results.json"), res_a).unwrap();
    fs::write(run_a.join("run.json"), r#"{"model":"iqoo16-sm8975"}"#).unwrap();
    fs::write(run_b.join("results.json"), res_b).unwrap();
    fs::write(run_b.join("run.json"), r#"{"model":"iqoo13-sm8750"}"#).unwrap();

    let key_json = format!(
        "{{\"nav-multi-app\":{{\"A\":{},\"B\":{}}}}}",
        nosih_iqoo16_bench::json::escape_json_str(run_a.to_str().unwrap()),
        nosih_iqoo16_bench::json::escape_json_str(run_b.to_str().unwrap())
    );
    let scores_json = r#"{
        "nav-multi-app": {
            "A": {"judge_quality": 1.0, "_note": "Clean zero-stall execution on SM8975"},
            "B": {"judge_quality": 0.5, "_note": "Minor hesitation before final tap"}
        }
    }"#;
    fs::write(judge.join("key.json"), key_json).unwrap();
    fs::write(judge.join("scores.json"), scores_json).unwrap();

    let out = bench_scorer::score_runs(&[run_a.clone(), run_b.clone()], Some(&judge))
        .expect("multi-run scoring with judge overrides succeeds");
    assert_eq!(out.summaries.len(), 2);
    assert!((out.summaries[0].avg_score - 100.0).abs() < 1e-6);
    assert!((out.summaries[1].avg_score - 70.0).abs() < 1e-6);
    assert!(out.markdown.contains("Clean zero-stall execution on SM8975"));
    assert!(out.markdown.contains("## Judge notes"));

    let _ = fs::remove_dir_all(&tmp);
}

#[test]
fn soak_enforces_hard_thermal_safety_cutoff_when_threshold_is_low() {
    let cfg = SoakConfig {
        hours: 1.0,
        interval_ms: 5000,
        mode: SoakMode::Cpu,
        dry_run: true,
        out_jsonl: None,
        soft_throttle_c: 32.0,
        hard_cutoff_c: 34.0,
        bypass_policy: BypassPolicy::Off,
        context_tokens: 16384,
        adb_serial: None,
    };
    let report = soak::run_soak(&cfg).expect("tight cutoff dry-run succeeds");
    assert!(
        report.accumulator.overall.safety_cutoffs > 0,
        "Expected thermal safety cutoff to trigger under tight 34 C cap without bypass charging"
    );
    assert!(
        report.accumulator.overall.skin_c.max < 35.5,
        "Expected safety cutoff hysteresis to cap skin temperature, got {:.2} C",
        report.accumulator.overall.skin_c.max
    );
}
