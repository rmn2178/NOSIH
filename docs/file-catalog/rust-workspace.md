# NOSIH Rust Workspace (`rust/`)

[Back to Catalog Index](INDEX.md) | **49 files** | **7 groups** | **23,203 LOC** | **782.4 KB**

## Language Breakdown

| Language | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| Rust | 40 | 23,035 | 776.9 KB |
| TOML | 7 | 88 | 1.8 KB |
| Lockfile | 1 | 33 | 494 B |
| Markdown | 1 | 47 | 3.1 KB |

## Package & Subsystem Index

| Group / Package | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| [Crate: nosih-audit](#crate-nosih-audit) | 6 | 2,760 | 99.5 KB |
| [Crate: nosih-common](#crate-nosih-common) | 8 | 1,331 | 39.9 KB |
| [Crate: nosih-docgen](#crate-nosih-docgen) | 6 | 5,107 | 166.8 KB |
| [Crate: nosih-e2e](#crate-nosih-e2e) | 7 | 1,895 | 67.3 KB |
| [Crate: nosih-iqoo16-bench](#crate-nosih-iqoo16-bench) | 9 | 4,665 | 156.6 KB |
| [Crate: nosih-tools](#crate-nosih-tools) | 10 | 7,349 | 248.4 KB |
| [Rust Workspace Root](#rust-workspace-root) | 3 | 96 | 3.9 KB |

## Per-File Documentation

### Crate: nosih-audit

_6 files · 2,760 LOC · 99.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-audit/Cargo.toml` | TOML | 16 / 338 B | `package`, `lib`, `bin`, `dependencies` | - | Cargo package manifest for 'nosih-audit' v0.1.0. |
| `rust/crates/nosih-audit/src/gates.rs` | Rust | 1,526 / 60.6 KB | `pub struct GateReport`, `pub struct AuditReport`; fn: `to_json`, `contains_word_bounded`, `run_audit`, `extract_java_native_methods`, `extract_cpp_jni_exports` | `Unit Tests`; crate-uses: 2 (`crate::lexer::{`, `crate::xml::parse_xml`) | Rust library module exporting pub struct GateReport, pub struct AuditReport. |
| `rust/crates/nosih-audit/src/lexer.rs` | Rust | 856 / 27.1 KB | `pub struct ExtractedSymbols`; fn: `strip_comments_preserving_strings`, `check_delimiters_and_strings`, `extract_top_level_symbols`, `extract_package`, `extract_internal_imports` | `Unit Tests` | Strips '//' and '/* ... */' (nested for Kotlin) comments while preserving string/char literals and line count. Byte-level implementation is 100% UTF-8 safe since all delimiters are... |
| `rust/crates/nosih-audit/src/lib.rs` | Rust | 3 / 43 B | `pub mod gates`, `pub mod lexer`, `pub mod xml` | `Crate Root` | Library crate root exporting pub mod gates, pub mod lexer, pub mod xml. |
| `rust/crates/nosih-audit/src/main.rs` | Rust | 99 / 3.0 KB | fn: `main` | `Binary Entrypoint` | CLI binary entrypoint (main.rs). |
| `rust/crates/nosih-audit/src/xml.rs` | Rust | 260 / 8.4 KB | `pub struct XmlElement`; fn: `find_child`, `find_all_children`, `attr`, `walk`, `parse_xml` | `Unit Tests` | Minimal zero-dependency XML DOM element for AndroidManifest.xml verification. |

### Crate: nosih-common

_8 files · 1,331 LOC · 39.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-common/Cargo.toml` | TOML | 9 / 212 B | `package`, `lib` | - | Cargo package manifest for 'nosih-common' v0.1.0. |
| `rust/crates/nosih-common/src/base64.rs` | Rust | 99 / 3.5 KB | fn: `encode`, `decode` | `Unit Tests` | Encodes arbitrary bytes using standard RFC 4648 Base64 with '=' padding. |
| `rust/crates/nosih-common/src/hash.rs` | Rust | 273 / 8.1 KB | `pub struct Sha256`; fn: `fnv1a_64`, `fnv1a_64_str`, `fnv1a_32`, `fnv1a_32_str`, `new`, `update`, `finalize`, `finalize_hex` (+2 more) | `Unit Tests` | FNV-1a 64-bit hash offset basis. |
| `rust/crates/nosih-common/src/json.rs` | Rust | 534 / 17.1 KB | `pub enum JsonValue`, `pub struct JsonError`; fn: `object`, `from_i64`, `from_usize`, `from_str_val`, `as_bool`, `as_f64`, `as_str`, `as_array` (+5 more) | `Unit Tests` | Lightweight zero-dependency JSON value representation. |
| `rust/crates/nosih-common/src/lib.rs` | Rust | 6 / 94 B | `pub mod base64`, `pub mod hash`, `pub mod json`, `pub mod parallel`, `pub mod timing`, `pub mod walker` | `Crate Root` | Library crate root exporting pub mod base64, pub mod hash, pub mod json. |
| `rust/crates/nosih-common/src/parallel.rs` | Rust | 151 / 4.1 KB | fn: `worker_count`, `par_map`, `par_for_each` | `Unit Tests` | Returns the detected hardware parallelism count, defaulting to 4 if unavailable. |
| `rust/crates/nosih-common/src/timing.rs` | Rust | 63 / 1.4 KB | `pub struct Timer`; fn: `start`, `elapsed_ms`, `elapsed_us`, `elapsed_ns`, `reset`, `measure_ms`, `now_epoch_ms` | `Unit Tests` | Monotonic wall-clock timer for benchmarking and telemetry. |
| `rust/crates/nosih-common/src/walker.rs` | Rust | 196 / 5.4 KB | `pub struct WalkOptions`; fn: `sorted`, `should_skip_dir`, `walk_files`, `walk_files_with_options`, `walk_files_excluding_exts`, `count_all_files_unfiltered` | `Unit Tests` | Default directory names skipped during recursive traversal. |

### Crate: nosih-docgen

_6 files · 5,107 LOC · 166.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-docgen/Cargo.toml` | TOML | 16 / 325 B | `package`, `lib`, `bin`, `dependencies` | - | Cargo package manifest for 'nosih-docgen' v1.0.0. |
| `rust/crates/nosih-docgen/src/analyzer.rs` | Rust | 3,685 / 119.6 KB | `pub enum CatalogBucket`, `pub struct FileDoc`; fn: `filename`, `title`, `short_role`, `classify_catalog`, `analyze_files_parallel`, `analyze_one_file`, `truncate_utf8` | `Unit Tests`; crate-uses: 1 (`crate::walker::DiscoveredFile`) | Multi-threaded, language-aware static analyzer for the NOSIH monorepo. |
| `rust/crates/nosih-docgen/src/lib.rs` | Rust | 138 / 5.0 KB | `pub mod analyzer`, `pub mod markdown`, `pub mod walker`, `pub struct RunConfig`, `pub struct RunReport`; fn: `run` | `Crate Root` `Unit Tests` | 'nosih-docgen' — zero-dependency, multi-threaded static documentation generator for the NOSIH monorepo. |
| `rust/crates/nosih-docgen/src/main.rs` | Rust | 141 / 4.4 KB | fn: `main` | `Binary Entrypoint` | CLI entrypoint for 'nosih-docgen'. |
| `rust/crates/nosih-docgen/src/markdown.rs` | Rust | 984 / 32.4 KB | `pub struct GeneratedArtifact`, `pub struct CatalogWriteReport`; fn: `write_catalog`, `escape_md_cell`, `fmt_code_span`, `fmt_count`, `fmt_bytes`, `json_str` | `Unit Tests`; crate-uses: 2 (`crate::analyzer::{CatalogBucket, FileDoc}`, `crate::walker::SKIP_DIRS`) | Crisp, valid Markdown catalog and JSON manifest writer for 'nosih-docgen'. |
| `rust/crates/nosih-docgen/src/walker.rs` | Rust | 143 / 5.1 KB | `pub struct DiscoveredFile`; fn: `is_skipped_dir`, `walk_repo` | `Unit Tests` | Deterministic repository file walker for the NOSIH monorepo. |

### Crate: nosih-e2e

_7 files · 1,895 LOC · 67.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-e2e/Cargo.toml` | TOML | 16 / 331 B | `package`, `lib`, `bin`, `dependencies` | - | Cargo package manifest for 'nosih-e2e' v0.1.0. |
| `rust/crates/nosih-e2e/src/kg_bench.rs` | Rust | 632 / 21.2 KB | `pub struct KgBenchmarkResult`; fn: `local_embed`, `cosine`, `is_safe_memory`, `test_kg_encrypted_storage_and_hybrid_benchmark` | `Unit Tests`; crate-uses: 1 (`crate::sqlite_ffi::SqliteConn`) | Rust mirror of 'com.nosih.kg.LocalEmbedder' (word + char 3-gram feature hashing, L2-normalized). |
| `rust/crates/nosih-e2e/src/lib.rs` | Rust | 126 / 4.2 KB | `pub mod kg_bench`, `pub mod parity_wiring`, `pub mod schema`, `pub mod sqlite_ffi`, `pub struct E2eReport`; fn: `to_json`, `run_e2e` | `Crate Root`; crate-uses: 3 (`crate::kg_bench::{test_kg_encrypted_storage_and_hybrid_benchmark, KgBenchmarkResult}`, `crate::parity_wiring::{`, `crate::schema::test_sqlite_schema_and_migrations`) | Library crate root exporting pub mod kg_bench, pub mod parity_wiring, pub mod schema. |
| `rust/crates/nosih-e2e/src/main.rs` | Rust | 120 / 4.1 KB | fn: `main` | `Binary Entrypoint` | CLI binary entrypoint (main.rs). |
| `rust/crates/nosih-e2e/src/parity_wiring.rs` | Rust | 341 / 17.5 KB | `pub struct JniParityResult`, `pub struct CmakeWiringResult`; fn: `test_jni_symbol_parity`, `test_cmake_and_deep_runtime_wiring` | - | Rust library module exporting pub struct JniParityResult, pub struct CmakeWiringResult. |
| `rust/crates/nosih-e2e/src/schema.rs` | Rust | 321 / 9.1 KB | `pub struct SchemaTestResult`; fn: `extract_kotlin_string_list`, `test_sqlite_schema_and_migrations` | `Unit Tests`; crate-uses: 1 (`crate::sqlite_ffi::SqliteConn`) | Extracts SQL string statements from 'private val &lt;val_name&gt;: List&lt;String&gt; = listOf(...)' in 'ChatDbSchema.kt', faithfully mirroring 'extract_kotlin_string_list' in 'test_nosih_e2e.... |
| `rust/crates/nosih-e2e/src/sqlite_ffi.rs` | Rust | 339 / 10.9 KB | `pub struct sqlite3`, `pub struct sqlite3_stmt`, `pub struct SqliteConn`, `pub struct Statement`; fn: `sqlite3_open`, `sqlite3_close`, `sqlite3_exec`, `sqlite3_free`, `sqlite3_errmsg`, `sqlite3_prepare_v2`, `sqlite3_step`, `sqlite3_finalize` (+24 more) | `Unit Tests` | Rust library module exporting pub struct sqlite3, pub struct sqlite3_stmt, pub struct SqliteConn. |

### Crate: nosih-iqoo16-bench

_9 files · 4,665 LOC · 156.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-iqoo16-bench/Cargo.toml` | TOML | 7 / 212 B | `package`, `dependencies` | - | Cargo package manifest for 'nosih-iqoo16-bench' v0.1.0. |
| `rust/crates/nosih-iqoo16-bench/src/adb.rs` | Rust | 556 / 19.0 KB | `pub struct AdbClient`, `pub struct DeviceIdentity`, `pub struct BatteryStatus`, `pub struct ThermalSnapshot`, `pub struct MemInfoSnapshot`, `pub struct TurnTiming`; fn: `new`, `run`, `shell`, `probe_device_identity`, `read_battery_status`, `read_thermal_zones`, `read_meminfo`, `trigger_nosih_bench_probe` (+6 more) | `Unit Tests` | Zero-dependency ADB bridge and Android / iQOO 16 ('SM8975') telemetry parsers. Parses 'ro.soc.model', 'dumpsys battery' (including Bypass Charging detection), '/sys/class/thermal/t... |
| `rust/crates/nosih-iqoo16-bench/src/bench_scorer.rs` | Rust | 646 / 21.5 KB | `pub struct RubricItem`, `pub struct TimingEntry`, `pub struct TaskResult`, `pub struct RunData`, `pub struct AvgTurnMs`, `pub struct RunSummary`, `pub struct ScoreOutput`; fn: `task_score`, `summarize_run`, `load_run`, `score_runs` | `Unit Tests`; crate-uses: 1 (`crate::json::{self, escape_json_str, JsonValue}`) | Fast zero-dependency Rust port of 'bench/score.py' and 'bench/run.py' scoring & summarization. Supports scoring a single 'results.json', one or more benchmark run directories (with... |
| `rust/crates/nosih-iqoo16-bench/src/json.rs` | Rust | 514 / 16.4 KB | `pub enum JsonValue`, `pub struct JsonError`; fn: `is_null`, `as_bool`, `as_f64`, `as_i64`, `as_u64`, `as_str`, `as_array`, `as_object` (+6 more) | `Unit Tests` | Zero-dependency RFC-8259 JSON parser and streaming JSON/JSONL serializer. Compatible with 'rustc 1.63.0' (Rust 2021, pure 'std'). |
| `rust/crates/nosih-iqoo16-bench/src/lib.rs` | Rust | 11 / 496 B | `pub mod adb`, `pub mod bench_scorer`, `pub mod json`, `pub mod soak`, `pub mod verify` | `Crate Root` | 'nosih-iqoo16-bench': Zero-external-crate, 'std'-only Rust 2021 toolkit for: - High-speed heterogeneous compute verification ('verify') - O(1)-memory multi-hour continuous soak tes... |
| `rust/crates/nosih-iqoo16-bench/src/main.rs` | Rust | 287 / 9.2 KB | fn: `main` | `Binary Entrypoint` | CLI entry point for 'nosih-iqoo16-bench'. Zero-dependency pure-'std' Rust 2021 binary ('rustc 1.63.0' compatible). |
| `rust/crates/nosih-iqoo16-bench/src/soak.rs` | Rust | 1,183 / 38.8 KB | `pub enum SoakMode`, `pub enum ActiveBackend`, `pub enum BypassPolicy`, `pub struct SoakConfig`, `pub struct OnlineStats`, `pub struct ModeAccumulator`, `pub struct SoakAccumulator`, `pub struct TelemetrySample`, `pub struct BypassDeltaReport`, `pub struct SoakReport`; fn: `parse`, `as_str`, `idx`, `all`, `new`, `push`, `stddev`, `quantile` (+7 more) | `Unit Tests`; crate-uses: 2 (`crate::adb::{AdbClient, NOSIH_PKG}`, `crate::json::escape_json_str`) | Multi-hour continuous soak engine for iQOO 16 ('SM8975', Snapdragon 8 Elite Extreme Gen 6, 8.5K VC Ice Dome, 8,400 mAh silicon-anode + Direct Bypass Charging). |
| `rust/crates/nosih-iqoo16-bench/src/verify.rs` | Rust | 1,234 / 42.7 KB | `pub struct GateResult`, `pub struct VerifySummary`, `pub struct KvBandwidthRow`, `pub struct SocValidationMeta`; fn: `all_passed`, `run_verify`, `locate_file`, `verify_required_files`, `verify_soc_profiles_json`, `compute_lfm25_decode_model`, `verify_kv_cache_and_moe_bandwidth_math`, `extract_java_native_methods` (+4 more) | `Unit Tests`; crate-uses: 1 (`crate::json::{self, JsonValue}`) | High-speed zero-dependency Rust port of 'tests/python/test_heterogeneous_perf.py'. Validates heterogeneous compute assets, 'nosih_soc_profiles.json' (7–12 SoC profiles including 'S... |
| `rust/crates/nosih-iqoo16-bench/tests/integration_tests.rs` | Rust | 227 / 8.5 KB | - | `Integration Test` | Integration test module (integration_tests.rs). |

### Crate: nosih-tools

_10 files · 7,349 LOC · 248.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/crates/nosih-tools/Cargo.toml` | TOML | 8 / 195 B | `package`, `dependencies` | - | Cargo package manifest for 'nosih-tools' v0.1.0. |
| `rust/crates/nosih-tools/src/companion.rs` | Rust | 1,397 / 48.4 KB | `pub struct AdbDevice`, `pub struct PackageNotificationState`, `pub struct NotificationChannelSummary`, `pub struct ListenerState`, `pub struct HttpResponse`, `pub struct ParsedHttpUrl`, `pub struct CompanionCommonArgs`; fn: `clean_token`, `redact_json`, `parse_base_url`, `http_get_json`, `parse_adb_devices`, `validate_notification_args`, `canonical_component_name`, `parse_package_state` (+7 more) | `Unit Tests`; crate-uses: 2 (`crate::json::{self, JsonObjectBuilder, JsonValue}`, `crate::logs::is_valid_android_package`) | Fast Rust companion CLI port covering core diagnostics, notification formatting & notification diagnostics, and device bridge health checks ('mika_cli.py' + 'mika_notifications.py'... |
| `rust/crates/nosih-tools/src/i18n.rs` | Rust | 1,235 / 41.2 KB | `pub struct ResourceKey`, `pub struct Resource`, `pub type Catalog`, `pub struct ModuleReport`, `pub struct I18nReport`, `pub struct XmlElement`, `pub enum XmlNode`; fn: `to_json`, `is_language_directory`, `placeholder_count`, `attr`, `inner_content`, `parse_xml`, `check_res_dir`, `check_res_dir_with_brands` (+1 more) | `Unit Tests`; crate-uses: 1 (`crate::json::{JsonObjectBuilder, JsonValue}`) | Multi-threaded Android i18n XML validator (port of 'tools/i18n/translations.py check'). |
| `rust/crates/nosih-tools/src/json.rs` | Rust | 646 / 20.3 KB | `pub enum JsonValue`, `pub struct JsonError`, `pub struct JsonObjectBuilder`; fn: `as_bool`, `as_i64`, `as_f64`, `as_str`, `as_array`, `as_object`, `is_null`, `get` (+17 more) | `Unit Tests` | Pure-std RFC 8259 JSON parser and serializer (zero external crates). |
| `rust/crates/nosih-tools/src/lib.rs` | Rust | 9 / 200 B | `pub mod companion`, `pub mod i18n`, `pub mod json`, `pub mod logs`, `pub mod mcp`, `pub mod plugins`, `pub mod release` | `Crate Root` | 'nosih-tools': Zero-external-crate Rust developer tooling and companion CLI for NOSIH. |
| `rust/crates/nosih-tools/src/logs.rs` | Rust | 770 / 25.2 KB | `pub enum PullMode`, `pub struct PullLogsOptions`, `pub struct LogAnalysis`, `pub struct PullLogsReport`; fn: `to_json`, `is_valid_android_package`, `adb_message`, `analyze_log_bundle`, `run_pull_logs` | `Unit Tests`; crate-uses: 1 (`crate::json::{JsonObjectBuilder, JsonValue}`) | Fast Rust ADB logcat / crash / ANR / trace collector (replaces 'tools/pull-logs.py'). |
| `rust/crates/nosih-tools/src/main.rs` | Rust | 743 / 23.9 KB | fn: `main` | `Binary Entrypoint` | CLI entrypoint for 'nosih-tools'. |
| `rust/crates/nosih-tools/src/mcp.rs` | Rust | 1,071 / 36.0 KB | `pub struct InvalidPreset`, `pub struct McpCheckReport`; fn: `to_json`, `is_https_url`, `is_valid_id`, `is_valid_field_id`, `is_valid_env_name`, `is_valid_header_name`, `is_pinned_version`, `extract_template_refs` (+4 more) | `Unit Tests`; crate-uses: 1 (`crate::json::{self, JsonObjectBuilder, JsonValue}`) | Rust port of 'tools/mcp/build_catalog.py --check', 'tools/mcp/check_catalog.py', and model catalog verification ('tools/models/refresh-catalog.py'). |
| `rust/crates/nosih-tools/src/plugins.rs` | Rust | 830 / 29.7 KB | `pub struct PluginEntry`, `pub struct PluginResult`, `pub struct PluginsReport`; fn: `to_json`, `entry_name`, `is_safe_archive_path`, `collect_plugin_entries`, `verify_plugins`, `build_plugins`, `crc32`, `write_stored_zip` | `Unit Tests`; crate-uses: 1 (`crate::json::{self, JsonObjectBuilder, JsonValue}`) | Rust port of 'plugins/build.py' — plugin manifest validator and zero-dependency ZIP packager. |
| `rust/crates/nosih-tools/src/release.rs` | Rust | 640 / 23.3 KB | `pub struct AppVersionInfo`, `pub struct EngineVersionInfo`, `pub struct ApkBadging`, `pub struct ReleaseCheckReport`; fn: `to_json`, `read_version`, `read_app_version_info`, `read_engine_version_info`, `parse_semver_core`, `next_version`, `bump_gradle`, `apk_names` (+4 more) | `Unit Tests`; crate-uses: 2 (`crate::i18n`, `crate::json::{JsonObjectBuilder, JsonValue}`) | Rust port of 'tools/release/release.py' — release verification for version parity, changelog, Android manifests, license notices, and APK badging/certificate helpers. |

### Rust Workspace Root

_3 files · 96 LOC · 3.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `rust/Cargo.lock` | Lockfile | 33 / 494 B | - | - | Lockfile — # This file is automatically @generated by Cargo. |
| `rust/Cargo.toml` | TOML | 16 / 280 B | `workspace`, `profile.release` | - | Cargo workspace/package manifest. |
| `rust/README.md` | Markdown | 47 / 3.1 KB | `Workspace Crates`, `Quickstart` | - | NOSIH Native Rust Workspace ('rust/') — High-speed, zero-external-crate **Rust 2021** tooling, verification, benchmarking, per-file documentation, and **iQOO 16 ('SM8975'... |

