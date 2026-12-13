//! `nosih-docgen` — zero-dependency, multi-threaded static documentation
//! generator for the NOSIH monorepo.
//!
//! Coordinates three deterministic phases:
//! 1. [`walker`] discovers 100% of repository files (excluding only build/VCS/IDE directories).
//! 2. [`analyzer`] inspects every file in parallel via `std::thread::scope`.
//! 3. [`markdown`] emits `INDEX.md`, six domain-grouped module catalogs, and `manifest.json`.

pub mod analyzer;
pub mod markdown;
pub mod walker;

use std::io;
use std::path::PathBuf;
use std::time::Instant;

/// Configuration for a documentation catalog generation run.
#[derive(Debug, Clone)]
pub struct RunConfig {
    /// Path to the root of the NOSIH repository.
    pub repo_root: PathBuf,
    /// Directory where Markdown catalogs and `manifest.json` will be written.
    pub out_dir: PathBuf,
    /// Number of worker threads (`0` = automatic via `available_parallelism`).
    pub threads: usize,
}

/// Complete telemetry and verification summary from a `nosih-docgen` run.
#[derive(Debug, Clone)]
pub struct RunReport {
    pub elapsed_ms: u128,
    pub write_report: markdown::CatalogWriteReport,
}

/// Executes a full repository scan, parallel static analysis, and catalog write.
pub fn run(config: &RunConfig) -> io::Result<RunReport> {
    let started = Instant::now();
    let files = walker::walk_repo(&config.repo_root)?;
    let docs = analyzer::analyze_files_parallel(&files, config.threads);
    let elapsed_ms = started.elapsed().as_millis();
    let write_report = markdown::write_catalog(&config.out_dir, &config.repo_root, &docs, elapsed_ms)?;
    let total_elapsed_ms = started.elapsed().as_millis();

    Ok(RunReport {
        elapsed_ms: total_elapsed_ms,
        write_report,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::time::{SystemTime, UNIX_EPOCH};

    #[test]
    fn end_to_end_generates_all_catalog_files_with_100_percent_coverage() {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let base = std::env::temp_dir().join(format!(
            "nosih_docgen_e2e_{}_{}",
            std::process::id(),
            nanos
        ));
        let repo = base.join("repo");
        let out = base.join("out");

        fs::create_dir_all(repo.join("app/src/main/java/com/nosih/ui")).unwrap();
        fs::create_dir_all(repo.join("nosih-core/src/main/kotlin/com/nosih/core")).unwrap();
        fs::create_dir_all(repo.join("nosih-engine/src/main/aidl/com/nosih/engine")).unwrap();
        fs::create_dir_all(repo.join("mft-sdk/src/main/cpp")).unwrap();
        fs::create_dir_all(repo.join("rust/crates/nosih-docgen/src")).unwrap();
        fs::create_dir_all(repo.join("tools")).unwrap();
        fs::create_dir_all(repo.join("target/debug")).unwrap();

        fs::write(
            repo.join("app/src/main/java/com/nosih/ui/Main.kt"),
            "package com.nosih.ui\n/** Main screen */\n@Composable\nfun MainScreen() {}\n",
        )
        .unwrap();
        fs::write(
            repo.join("nosih-core/src/main/kotlin/com/nosih/core/Agent.kt"),
            "package com.nosih.core\nimport com.nosih.ui.MainScreen\nclass Agent { suspend fun run() {} }\n",
        )
        .unwrap();
        fs::write(
            repo.join("nosih-engine/src/main/aidl/com/nosih/engine/IShell.aidl"),
            "package com.nosih.engine;\ninterface IShell { int ping() = 1; }\n",
        )
        .unwrap();
        fs::write(
            repo.join("mft-sdk/src/main/cpp/jni.cpp"),
            "#include <arm_neon.h>\nextern \"C\" void Java_com_nosih_Mft_init() {}\n",
        )
        .unwrap();
        fs::write(
            repo.join("rust/crates/nosih-docgen/src/main.rs"),
            "//! CLI\nfn main() {}\n",
        )
        .unwrap();
        fs::write(repo.join("tools/check.sh"), "#!/bin/sh\n# Run checks\necho ok\n").unwrap();
        fs::write(repo.join("README.md"), "# NOSIH\n## Overview\nOn-device AI.\n").unwrap();
        // Should be skipped:
        fs::write(repo.join("target/debug/ignored.o"), b"\x00\x01").unwrap();

        let report = run(&RunConfig {
            repo_root: repo.clone(),
            out_dir: out.clone(),
            threads: 2,
        })
        .unwrap();

        assert_eq!(report.write_report.total_repo_files, 7);
        assert_eq!(report.write_report.total_documented_files, 7);

        for expected in &[
            "INDEX.md",
            "app.md",
            "nosih-core.md",
            "nosih-engine.md",
            "mft-sdk-and-native.md",
            "rust-workspace.md",
            "ecosystem-tools-and-docs.md",
            "manifest.json",
        ] {
            assert!(out.join(expected).is_file(), "missing {}", expected);
        }

        let manifest = fs::read_to_string(out.join("manifest.json")).unwrap();
        assert!(manifest.contains("\"total_repo_files\": 7"));
        assert!(manifest.contains("\"total_documented_files\": 7"));
        assert!(manifest.contains("\"coverage_verified\": true"));

        let _ = fs::remove_dir_all(&base);
    }
}
