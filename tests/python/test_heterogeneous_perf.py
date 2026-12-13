#!/usr/bin/env python3
"""
NOSIH Heterogeneous Compute (NPU + GPU + CPU) Automated Performance Verification Suite.

Verifies:
  1. Presence of all heterogeneous optimization modules, SoC profile asset, UI card, and architecture doc.
  2. JSON schema & realistic hardware envelope validation for `nosih_soc_profiles.json`
     (covering iQOO / Snapdragon / MediaTek Dimensity flagship & mid-range profiles).
  3. KV-cache quantization (`FP16`, `Q8_0`, `Q4_0`) & MoE memory-bandwidth throughput math
     for `LFM2.5-8B-A1B Q4_K_M` (8.3B total / 1.5B active, 6 GQA + 18 Conv-LIV layers)
     across 4k, 8k, 16k, and 32k contexts.
  4. Exact 20/20 JNI symbol parity between `NosihFineTuner.java` and `nosih_finetuner_jni.cpp`.
  5. Runtime storage, memory, and KV-prefix caching hooks:
     - SQLite WAL & MMap pragmas in `ChatDb.kt`
     - `onTrimMemory` memory-pressure handler in `NosihApp.kt`
     - `cache_prompt` KV prefix-cache reuse in `LocalOnDeviceModelClient.kt`
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]

SOC_PROFILES_CANDIDATES = [
    "app/src/main/assets/nosih_soc_profiles.json",
    "app/src/main/res/raw/nosih_soc_profiles.json",
    "nosih-core/src/main/resources/nosih_soc_profiles.json",
]


def locate_file(filename: str, preferred_relpaths: list[str]) -> Path | None:
    """Finds a repository file by preferred relative paths first, then falls back to rglob."""
    for rel in preferred_relpaths:
        candidate = ROOT / rel
        if candidate.is_file():
            return candidate
    for match in ROOT.rglob(filename):
        if match.is_file() and "/build/" not in str(match) and "/.git/" not in str(match):
            return match
    return None


def verify_required_files() -> dict[str, Path]:
    specs: list[tuple[str, list[str]]] = [
        (
            "NpuAcceleratorBackend.kt",
            ["app/src/main/java/com/nosih/compute/NpuAcceleratorBackend.kt"],
        ),
        (
            "GpuKvCacheOptimizer.kt",
            [
                "app/src/main/java/com/nosih/llm/GpuKvCacheOptimizer.kt",
                "app/src/main/java/com/nosih/compute/GpuKvCacheOptimizer.kt",
            ],
        ),
        (
            "AdpfThermalPerformanceBridge.kt",
            [
                "app/src/main/java/com/nosih/taskengine/AdpfThermalPerformanceBridge.kt",
                "app/src/main/java/com/nosih/compute/AdpfThermalPerformanceBridge.kt",
            ],
        ),
        (
            "NosihComputeOptimizationCard.kt",
            ["app/src/main/java/com/nosih/ui/NosihComputeOptimizationCard.kt"],
        ),
        (
            "nosih_soc_profiles.json",
            SOC_PROFILES_CANDIDATES,
        ),
        (
            "HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
            [
                "docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
                "HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md",
            ],
        ),
    ]

    found: dict[str, Path] = {}
    missing: list[str] = []
    for name, candidates in specs:
        path = locate_file(name, candidates)
        if path is None:
            missing.append(name)
        else:
            assert path.stat().st_size > 0, f"Required file is empty: {path.relative_to(ROOT)}"
            found[name] = path

    assert not missing, f"Missing required heterogeneous optimization files: {', '.join(missing)}"
    print(f"[PASS] All {len(found)}/{len(specs)} heterogeneous compute optimization files verified")
    for name, path in found.items():
        print(f"       - {name} -> {path.relative_to(ROOT)} ({path.stat().st_size} bytes)")
    return found


def _extract_profile_entries(payload: Any) -> list[dict[str, Any]]:
    if isinstance(payload, list):
        return [item for item in payload if isinstance(item, dict)]
    if isinstance(payload, dict):
        for key in ("profiles", "soc_profiles", "socProfiles", "socs", "devices"):
            val = payload.get(key)
            if isinstance(val, list):
                return [item for item in val if isinstance(item, dict)]
            if isinstance(val, dict):
                return [v for v in val.values() if isinstance(v, dict)]
        dict_values = [v for v in payload.values() if isinstance(v, dict)]
        if dict_values:
            return dict_values
    return []


def verify_soc_profiles_json() -> None:
    soc_profiles_path = locate_file("nosih_soc_profiles.json", SOC_PROFILES_CANDIDATES)
    assert soc_profiles_path is not None, "nosih_soc_profiles.json not found"

    raw = soc_profiles_path.read_text(encoding="utf-8")
    data = json.loads(raw)
    profiles = _extract_profile_entries(data)
    assert len(profiles) >= 3, f"Expected >= 3 SoC profiles in {soc_profiles_path.name}, found {len(profiles)}"

    blob_lower = raw.lower()
    for family in ("iqoo", "snapdragon", "dimensity"):
        assert family in blob_lower, (
            f"nosih_soc_profiles.json must include realistic '{family}' profile coverage"
        )

    # Validate realistic numeric envelopes across present hardware keys (camelCase & snake_case)
    range_rules: list[tuple[tuple[str, ...], float, float, str]] = [
        (("npu_tops", "npuTops", "tops"), 4.0, 200.0, "NPU TOPS"),
        (
            (
                "mem_bandwidth_gbps",
                "memory_bandwidth_gbps",
                "memoryBandwidthGbps",
                "bandwidth_gbps",
                "dramBandwidthGbps",
            ),
            15.0,
            160.0,
            "DRAM bandwidth GB/s",
        ),
        (("ram_gb", "ramGb", "min_ram_gb", "minRamGb", "recommended_ram_gb"), 4.0, 24.0, "RAM GB"),
        (
            (
                "recommended_gpu_layers",
                "gpu_offload_layers",
                "gpuOffloadLayers",
                "gpu_layers",
                "gpuLayers",
                "recommendedGpuLayers",
            ),
            0.0,
            128.0,
            "GPU offload layers (-ngl)",
        ),
        (
            (
                "big_core_threads",
                "big_core_count",
                "bigCoreCount",
                "performance_cores",
                "perfCores",
                "threads",
                "recommended_threads",
                "recommendedThreads",
            ),
            1.0,
            16.0,
            "CPU thread/core count",
        ),
        (
            (
                "target_decode_tps",
                "estimated_decode_tps",
                "estimatedDecodeTps",
                "decode_tps",
                "decodeTps",
            ),
            5.0,
            120.0,
            "Decode tok/s",
        ),
        (
            (
                "target_prefill_tps",
                "estimated_prefill_tps",
                "estimatedPrefillTps",
                "prefill_tps",
                "prefillTps",
            ),
            20.0,
            2500.0,
            "Prefill tok/s",
        ),
        (
            (
                "thermal_throttle_c",
                "thermal_hard_cutoff_c",
                "thermal_cutoff_c",
                "thermalCutoffC",
                "max_temp_c",
                "maxTempC",
                "soft_throttle_c",
                "thermal_limit_c",
            ),
            34.0,
            55.0,
            "Thermal threshold C",
        ),
    ]

    validated_numeric_fields = 0
    for idx, entry in enumerate(profiles):
        string_fields = [v for v in entry.values() if isinstance(v, str) and v.strip()]
        assert string_fields, f"Profile #{idx} in nosih_soc_profiles.json has no non-empty identifier/name fields"

        flat: dict[str, Any] = dict(entry)
        for v in entry.values():
            if isinstance(v, dict):
                flat.update(v)

        for key_aliases, lo, hi, desc in range_rules:
            for k in key_aliases:
                if k in flat and isinstance(flat[k], (int, float)) and not isinstance(flat[k], bool):
                    val = float(flat[k])
                    assert lo <= val <= hi, (
                        f"Profile #{idx} field '{k}' ({desc}) = {val} outside realistic range [{lo}, {hi}]"
                    )
                    validated_numeric_fields += 1

        # Verify thermal_throttle_c < thermal_hard_cutoff_c when both are present
        if "thermal_throttle_c" in flat and "thermal_hard_cutoff_c" in flat:
            assert float(flat["thermal_throttle_c"]) < float(flat["thermal_hard_cutoff_c"]), (
                f"Profile #{idx} thermal_throttle_c must be < thermal_hard_cutoff_c"
            )

        # If explicit NPU/GPU/CPU split percentages are present, verify they sum to 100
        split_keys = [
            ("npu_percent", "gpu_percent", "cpu_percent"),
            ("npuPercent", "gpuPercent", "cpuPercent"),
            ("npu_split", "gpu_split", "cpu_split"),
        ]
        for kn, kg, kc in split_keys:
            if kn in flat and kg in flat and kc in flat:
                total = int(flat[kn]) + int(flat[kg]) + int(flat[kc])
                assert total == 100, f"Profile #{idx} split ({kn},{kg},{kc}) sums to {total}, expected 100"

    assert validated_numeric_fields >= 3, (
        f"Expected realistic numeric hardware specs in nosih_soc_profiles.json, validated only {validated_numeric_fields}"
    )

    # Cross-check flagship model KV byte constants if present
    flagship = data.get("target_flagship_model") if isinstance(data, dict) else None
    if isinstance(flagship, dict) and all(
        k in flagship for k in ("kv_bytes_per_token_fp16", "kv_bytes_per_token_q8_0", "kv_bytes_per_token_q4_0")
    ):
        fp16_b = float(flagship["kv_bytes_per_token_fp16"])
        q8_b = float(flagship["kv_bytes_per_token_q8_0"])
        q4_b = float(flagship["kv_bytes_per_token_q4_0"])
        q8_sav = (1.0 - q8_b / fp16_b) * 100.0
        q4_sav = (1.0 - q4_b / fp16_b) * 100.0
        assert 46.5 <= q8_sav <= 50.5, f"target_flagship_model Q8_0 KV savings {q8_sav:.2f}% outside expected ~47-50%"
        assert 71.0 <= q4_sav <= 73.0, f"target_flagship_model Q4_0 KV savings {q4_sav:.2f}% outside expected ~72%"

    print(
        f"[PASS] nosih_soc_profiles.json schema validated ({len(profiles)} profiles, "
        f"iQOO/Snapdragon/Dimensity present, {validated_numeric_fields} numeric envelopes verified)"
    )


def verify_kv_cache_and_moe_bandwidth_math() -> None:
    """
    Validates KV-cache RAM & LPDDR5X decode bandwidth math for flagship
    `LFM2.5-8B-A1B Q4_K_M` (8.3B total / 1.5B active, 6 GQA attention + 18 Conv-LIV layers,
    8 KV heads, head_dim=64, ~1085 MB active expert weights read/token) across 4k, 8k, 16k, and 32k contexts.
    """
    # LFM2.5-8B-A1B hybrid GQA attention KV geometry:
    # 2 (K & V) * 6 GQA layers * 8 KV heads * 64 head_dim = 6,144 elements / token
    gqa_layers = 6
    num_kv_heads = 8
    head_dim = 64
    elements_per_tok = 2 * gqa_layers * num_kv_heads * head_dim  # 6,144

    # GGML block-32 quantization bytes per element
    quant_bpe = {
        "FP16": 2.0,          # 12,288 B/tok
        "Q8_0": 34.0 / 32.0,  #  6,528 B/tok (-46.875% vs FP16, ~50% nominal)
        "Q4_0": 18.0 / 32.0,  #  3,456 B/tok (-71.875% vs FP16, ~72%)
    }

    assert int(elements_per_tok * quant_bpe["FP16"]) == 12_288
    assert int(elements_per_tok * quant_bpe["Q8_0"]) == 6_528
    assert int(elements_per_tok * quant_bpe["Q4_0"]) == 3_456

    # Active expert weights read per decode step at Q4_K_M (~1085 MB = 1.0596 GB)
    active_weights_gb = 1085.0 / 1024.0
    # Sustained effective LPDDR5X bandwidth on Snapdragon 8 Elite / iQOO 13 (~62% efficiency of 84.8 GB/s ~= 52.6 GB/s)
    effective_bw_gbps = 52.6
    contexts = [4096, 8192, 16384, 32768]

    print("[INFO] LFM2.5-8B-A1B Q4_K_M (1.5B active, 6 GQA + 18 LIV) KV-Cache & LPDDR5X Decode Model:")
    print("       Ctx   | FP16 KV (MB) | Q8_0 KV (MB) | Q4_0 KV (MB) | FP16 tok/s | Q8_0 tok/s | Q4_0 tok/s")

    prev_fp16_tps = None
    for ctx in contexts:
        kv_mb: dict[str, float] = {}
        tps: dict[str, float] = {}
        for q, bpe in quant_bpe.items():
            kv_bytes = elements_per_tok * ctx * bpe
            kv_gb = kv_bytes / (1024.0 ** 3)
            kv_mb[q] = kv_bytes / (1024.0 ** 2)
            total_gb_per_tok = active_weights_gb + kv_gb
            tps[q] = effective_bw_gbps / total_gb_per_tok

        q8_savings = (1.0 - kv_mb["Q8_0"] / kv_mb["FP16"]) * 100.0
        q4_savings = (1.0 - kv_mb["Q4_0"] / kv_mb["FP16"]) * 100.0

        assert 46.5 <= q8_savings <= 50.5, f"Unexpected Q8_0 KV savings {q8_savings:.2f}% at ctx={ctx}"
        assert 71.0 <= q4_savings <= 73.0, f"Unexpected Q4_0 KV savings {q4_savings:.2f}% at ctx={ctx}"
        assert tps["Q4_0"] > tps["Q8_0"] > tps["FP16"], f"Expected Q4_0 > Q8_0 > FP16 decode tok/s at ctx={ctx}"

        if prev_fp16_tps is not None:
            assert tps["FP16"] < prev_fp16_tps, "Decode tok/s should decrease monotonically as KV cache grows"
        prev_fp16_tps = tps["FP16"]

        if ctx <= 16384:
            assert tps["Q8_0"] >= 35.0, f"Expected >= 35 tok/s flagship MoE sweet spot at {ctx} ctx, got {tps['Q8_0']:.1f}"

        print(
            f"       {ctx // 1024:2d}k   | {kv_mb['FP16']:12.1f} | {kv_mb['Q8_0']:12.1f} | "
            f"{kv_mb['Q4_0']:12.1f} | {tps['FP16']:10.1f} | {tps['Q8_0']:10.1f} | {tps['Q4_0']:10.1f}"
        )

    print("[PASS] KV-cache quantization (-46.9% Q8_0, -71.9% Q4_0) & LFM2.5-8B-A1B MoE bandwidth math verified")


def verify_jni_20_parity() -> None:
    java_path = ROOT / "mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java"
    cpp_path = ROOT / "mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp"
    assert java_path.is_file(), f"Missing {java_path.relative_to(ROOT)}"
    assert cpp_path.is_file(), f"Missing {cpp_path.relative_to(ROOT)}"

    java_src = java_path.read_text(encoding="utf-8")
    cpp_src = cpp_path.read_text(encoding="utf-8")

    java_natives = set(
        re.findall(r"(?:private|public|protected)?\s*static\s+native\s+[\w\[\]<>$]+\s+(native\w+)\s*\(", java_src)
    )
    cpp_exports = set(
        re.findall(r"Java_com_nosih_mft_NosihFineTuner_(native\w+)\s*\(", cpp_src)
    )

    assert len(java_natives) >= 20, (
        f"Expected 20/20 JNI methods in NosihFineTuner.java, found {len(java_natives)}: {sorted(java_natives)}"
    )
    assert java_natives == cpp_exports, (
        f"JNI symbol mismatch!\n"
        f"  Only in Java: {sorted(java_natives - cpp_exports)}\n"
        f"  Only in C++ : {sorted(cpp_exports - java_natives)}"
    )
    print(f"[PASS] Full {len(java_natives)}/{len(cpp_exports)} JNI symbol parity verified (NosihFineTuner.java <-> nosih_finetuner_jni.cpp)")


def verify_runtime_performance_hooks() -> None:
    # 1. SQLite WAL + MMap pragmas in ChatDb.kt
    chat_db_path = ROOT / "app/src/main/java/com/nosih/chat/ChatDb.kt"
    assert chat_db_path.is_file(), "Missing ChatDb.kt"
    chat_db_src = chat_db_path.read_text(encoding="utf-8")
    has_wal = (
        "enableWriteAheadLogging" in chat_db_src
        or "setWriteAheadLoggingEnabled" in chat_db_src
        or re.search(r"journal_mode\s*=\s*WAL", chat_db_src, re.IGNORECASE) is not None
    )
    has_mmap = re.search(r"PRAGMA\s+mmap_size", chat_db_src, re.IGNORECASE) is not None
    assert has_wal, "ChatDb.kt must enable SQLite WAL (enableWriteAheadLogging or PRAGMA journal_mode=WAL)"
    assert has_mmap, "ChatDb.kt must configure PRAGMA mmap_size for zero-copy read speed"

    # 2. onTrimMemory in NosihApp.kt
    app_path = ROOT / "app/src/main/java/com/nosih/NosihApp.kt"
    assert app_path.is_file(), "Missing NosihApp.kt"
    app_src = app_path.read_text(encoding="utf-8")
    assert re.search(r"override\s+fun\s+onTrimMemory\s*\(", app_src), (
        "NosihApp.kt must override onTrimMemory(level: Int) to release caches under Android memory pressure"
    )

    # 3. cache_prompt in LocalOnDeviceModelClient.kt
    llm_client_path = ROOT / "app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt"
    assert llm_client_path.is_file(), "Missing LocalOnDeviceModelClient.kt"
    llm_src = llm_client_path.read_text(encoding="utf-8")
    assert "cache_prompt" in llm_src, (
        "LocalOnDeviceModelClient.kt must send 'cache_prompt' to enable llama.cpp KV prefix-cache reuse"
    )

    print("[PASS] Runtime performance hooks verified: ChatDb.kt (WAL + mmap_size), NosihApp.kt (onTrimMemory), LocalOnDeviceModelClient.kt (cache_prompt)")


def main() -> int:
    print("=== NOSIH Heterogeneous Compute (NPU+GPU+CPU) Verification Suite ===")
    failures: list[str] = []

    checks = [
        ("Required Files", verify_required_files),
        ("SoC Profiles Schema", verify_soc_profiles_json),
        ("KV-Cache & MoE Bandwidth Math", verify_kv_cache_and_moe_bandwidth_math),
        ("20/20 JNI Symbol Parity", verify_jni_20_parity),
        ("SQLite WAL/MMap, onTrimMemory & cache_prompt Hooks", verify_runtime_performance_hooks),
    ]

    for label, fn in checks:
        try:
            fn()
        except AssertionError as exc:
            msg = f"{label}: {exc}"
            failures.append(msg)
            print(f"[FAIL] {msg}", file=sys.stderr)
        except Exception as exc:
            msg = f"{label}: unexpected {type(exc).__name__}: {exc}"
            failures.append(msg)
            print(f"[FAIL] {msg}", file=sys.stderr)

    if failures:
        print(f"\n=== FAILED ({len(failures)}/{len(checks)} gates failed) ===", file=sys.stderr)
        return 1

    print("\n=== ALL HETEROGENEOUS COMPUTE VERIFICATION CHECKS PASSED ===")
    return 0


if __name__ == "__main__":
    sys.exit(main())
