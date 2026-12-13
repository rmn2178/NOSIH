# NOSIH Native Rust Workspace (`rust/`)

High-speed, zero-external-crate **Rust 2021** tooling, verification, benchmarking, per-file documentation, and **iQOO 16 (`SM8975`)** multi-hour sustained soak harness replacing slow Python scripts across the NOSIH monorepo.

Every crate compiles completely **offline** with pure `std` (plus system `libsqlite3` FFI for `nosih-e2e`) on `rustc 1.63+` with `RUSTFLAGS="-D warnings"` clean.

## Workspace Crates

| Crate | Binary | Replaces / Extends | Core Capabilities |
| --- | --- | --- | --- |
| `crates/nosih-common` | *(lib)* | Shared utilities | Parallel `std::thread::scope` mapper, repo walker, RFC 8259 JSON parser/serializer, FNV-1a/SHA-256, Base64, timers |
| `crates/nosih-audit` | `nosih-audit` | `tests/python/audit_nosih_codebase.py` | Multi-threaded 18-gate 4-module codebase auditor (**~49x faster** than Python) |
| `crates/nosih-e2e` | `nosih-e2e` | `tests/python/test_nosih_e2e.py` | Real `libsqlite3` FFI `ChatDbSchema` v2→v10 migration, 2-hop KG + Ebbinghaus + Hybrid RRF stress benchmark (**35,000+ q/s**), 20/20 JNI & 75 hooks |
| `crates/nosih-iqoo16-bench` | `nosih-iqoo16-bench` | `tests/python/test_heterogeneous_perf.py`, `bench/run.py`, `bench/score.py` | Heterogeneous NPU/GPU/CPU verification (10 SoC profiles including **iQOO 16 `SM8975`**), O(1)-heap multi-hour ADB & physics soak runner (`17,224` bytes fixed RAM), blind benchmark scorer |
| `crates/nosih-docgen` | `nosih-docgen` | New multi-threaded doc analyzer | Static per-file AST/symbol/KDoc analyzer covering **100.0%** of monorepo files into `docs/file-catalog/` in `<1s` |
| `crates/nosih-tools` | `nosih-tools` | `tools/i18n/translations.py`, `tools/mcp/*.py`, `plugins/build.py`, `tools/pull-logs.py`, `tools/release/release.py`, `companions/mika/scripts/*.py` | Multi-threaded `i18n-check`, `mcp-check`, `plugins-verify`/`plugins-build`, `pull-logs`, `release-check`, and `companion` CLI |

## Quickstart

```bash
# Build all 6 crates in release mode (zero external network access required)
cargo build --manifest-path rust/Cargo.toml --workspace --release --offline

# Run all Rust unit & integration tests
RUSTFLAGS="-D warnings" cargo test --manifest-path rust/Cargo.toml --workspace --offline

# Run the 18-gate codebase auditor (~0.4s)
./rust/target/release/nosih-audit --repo .

# Run E2E SQLite + 8,000-query Hybrid RRF stress test (~0.15s)
./rust/target/release/nosih-e2e --repo . --iterations 1000

# Verify heterogeneous NPU+GPU+CPU profiles & iQOO 16 SM8975 math (<1ms)
./rust/target/release/nosih-iqoo16-bench verify --repo .

# Run a 4-hour iQOO 16 NPU/GPU/CPU sustained soak test (add --dry-run without USB device)
./rust/target/release/nosih-iqoo16-bench soak --hours 4 --interval-ms 5000 --mode matrix --out iqoo16_soak.jsonl

# Regenerate 100%-coverage per-file documentation catalog (<1s)
./rust/target/release/nosih-docgen --repo . --out docs/file-catalog

# Run developer tooling checks (i18n, MCP, plugins, release)
./rust/target/release/nosih-tools i18n-check --repo .
./rust/target/release/nosih-tools mcp-check --repo .
./rust/target/release/nosih-tools plugins-verify --repo .
./rust/target/release/nosih-tools release-check --repo .
```
