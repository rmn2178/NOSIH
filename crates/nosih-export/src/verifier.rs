//! Offline cryptographic verifier for `.nosihbundle` ZIP archives.

use crate::bundler::{compute_bundle_root_hash, sha256_hex, BundleManifest};
use nosih_core::types::EventEnvelope;
use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::io::{Cursor, Read};
use zip::ZipArchive;

/// Per-file SHA-256 verification status.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FileVerification {
    pub path: String,
    pub expected_sha256: String,
    pub actual_sha256: Option<String>,
    pub valid: bool,
    pub detail: String,
}

/// Complete verification report returned by `verify_bundle_bytes`.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VerificationReport {
    pub valid: bool,
    pub project_name: Option<String>,
    pub schema_version: Option<String>,
    pub bundle_root_hash_expected: Option<String>,
    pub bundle_root_hash_computed: Option<String>,
    pub bundle_root_valid: bool,
    pub event_chain_valid: bool,
    pub event_count_verified: usize,
    pub files_checked: usize,
    pub file_results: Vec<FileVerification>,
    pub errors: Vec<String>,
}

/// Verify an in-memory `.nosihbundle` ZIP archive:
/// 1. Parse `manifest.json`
/// 2. Verify every listed file exists in the archive and matches its SHA-256 digest
/// 3. Recompute and verify `bundleRootHash`
/// 4. Parse `events/events.ndjson` and verify event chain ordering & count integrity
pub fn verify_bundle_bytes(zip_bytes: &[u8]) -> VerificationReport {
    let mut errors = Vec::new();
    let cursor = Cursor::new(zip_bytes);
    let mut archive = match ZipArchive::new(cursor) {
        Ok(a) => a,
        Err(e) => {
            return VerificationReport {
                valid: false,
                project_name: None,
                schema_version: None,
                bundle_root_hash_expected: None,
                bundle_root_hash_computed: None,
                bundle_root_valid: false,
                event_chain_valid: false,
                event_count_verified: 0,
                files_checked: 0,
                file_results: vec![],
                errors: vec![format!("Invalid ZIP archive: {}", e)],
            };
        }
    };

    // Extract all archive entries into memory
    let mut entries: BTreeMap<String, Vec<u8>> = BTreeMap::new();
    for i in 0..archive.len() {
        match archive.by_index(i) {
            Ok(mut file) => {
                if file.is_dir() {
                    continue;
                }
                let mut buf = Vec::new();
                if let Err(e) = file.read_to_end(&mut buf) {
                    errors.push(format!("Failed reading {}: {}", file.name(), e));
                    continue;
                }
                entries.insert(file.name().to_string(), buf);
            }
            Err(e) => errors.push(format!("Failed accessing zip entry {}: {}", i, e)),
        }
    }

    let manifest_bytes = match entries.get("manifest.json") {
        Some(b) => b,
        None => {
            errors.push("Missing required manifest.json in bundle".to_string());
            return VerificationReport {
                valid: false,
                project_name: None,
                schema_version: None,
                bundle_root_hash_expected: None,
                bundle_root_hash_computed: None,
                bundle_root_valid: false,
                event_chain_valid: false,
                event_count_verified: 0,
                files_checked: 0,
                file_results: vec![],
                errors,
            };
        }
    };

    let manifest: BundleManifest = match serde_json::from_slice(manifest_bytes) {
        Ok(m) => m,
        Err(e) => {
            errors.push(format!("Invalid manifest.json: {}", e));
            return VerificationReport {
                valid: false,
                project_name: None,
                schema_version: None,
                bundle_root_hash_expected: None,
                bundle_root_hash_computed: None,
                bundle_root_valid: false,
                event_chain_valid: false,
                event_count_verified: 0,
                files_checked: 0,
                file_results: vec![],
                errors,
            };
        }
    };

    // Verify every file hash declared in manifest.json
    let mut file_results = Vec::new();
    let mut all_files_valid = true;

    for (path, expected_hash) in &manifest.files {
        match entries.get(path) {
            Some(bytes) => {
                let actual = sha256_hex(bytes);
                let ok = actual.eq_ignore_ascii_case(expected_hash);
                if !ok {
                    all_files_valid = false;
                    errors.push(format!(
                        "SHA-256 mismatch for {}: expected {}, got {}",
                        path, expected_hash, actual
                    ));
                }
                file_results.push(FileVerification {
                    path: path.clone(),
                    expected_sha256: expected_hash.clone(),
                    actual_sha256: Some(actual),
                    valid: ok,
                    detail: if ok {
                        "SHA-256 verified".to_string()
                    } else {
                        "SHA-256 mismatch".to_string()
                    },
                });
            }
            None => {
                all_files_valid = false;
                errors.push(format!("Missing file declared in manifest: {}", path));
                file_results.push(FileVerification {
                    path: path.clone(),
                    expected_sha256: expected_hash.clone(),
                    actual_sha256: None,
                    valid: false,
                    detail: "File missing from archive".to_string(),
                });
            }
        }
    }

    // Verify bundleRootHash
    let computed_root = compute_bundle_root_hash(&manifest.files);
    let bundle_root_valid = computed_root.eq_ignore_ascii_case(&manifest.bundle_root_hash);
    if !bundle_root_valid {
        errors.push(format!(
            "bundleRootHash mismatch: expected {}, computed {}",
            manifest.bundle_root_hash, computed_root
        ));
    }

    // Verify event chain integrity in events/events.ndjson
    let mut event_chain_valid = true;
    let mut event_count_verified = 0usize;

    match entries.get("events/events.ndjson") {
        Some(ndjson_bytes) => match std::str::from_utf8(ndjson_bytes) {
            Ok(text) => {
                let mut prev_ts: Option<i64> = None;
                for (line_idx, line) in text.lines().enumerate() {
                    let trimmed = line.trim();
                    if trimmed.is_empty() {
                        continue;
                    }
                    match serde_json::from_str::<EventEnvelope>(trimmed) {
                        Ok(ev) => {
                            if let Some(pts) = prev_ts {
                                if ev.timestamp < pts {
                                    event_chain_valid = false;
                                    errors.push(format!(
                                        "Event chain timestamp regression at line {}: {} < {}",
                                        line_idx + 1,
                                        ev.timestamp,
                                        pts
                                    ));
                                }
                            }
                            prev_ts = Some(ev.timestamp);
                            event_count_verified += 1;
                        }
                        Err(e) => {
                            event_chain_valid = false;
                            errors.push(format!(
                                "Malformed EventEnvelope at events.ndjson line {}: {}",
                                line_idx + 1,
                                e
                            ));
                        }
                    }
                }
                if event_count_verified != manifest.event_count {
                    event_chain_valid = false;
                    errors.push(format!(
                        "Event count mismatch: manifest declares {}, found {}",
                        manifest.event_count, event_count_verified
                    ));
                }
            }
            Err(e) => {
                event_chain_valid = false;
                errors.push(format!("events/events.ndjson is not valid UTF-8: {}", e));
            }
        },
        None => {
            event_chain_valid = false;
            errors.push("Missing events/events.ndjson for event chain verification".to_string());
        }
    }

    let valid = all_files_valid && bundle_root_valid && event_chain_valid && errors.is_empty();

    VerificationReport {
        valid,
        project_name: Some(manifest.project_name),
        schema_version: Some(manifest.schema_version),
        bundle_root_hash_expected: Some(manifest.bundle_root_hash),
        bundle_root_hash_computed: Some(computed_root),
        bundle_root_valid,
        event_chain_valid,
        event_count_verified,
        files_checked: file_results.len(),
        file_results,
        errors,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::bundler::build_lineage_bundle;
    use nosih_core::graph::fold_events_until;
    use nosih_core::seed::seed_nova_family;
    use std::io::Write;
    use zip::write::SimpleFileOptions;
    use zip::{CompressionMethod, ZipWriter};

    fn rebuild_zip_without_or_tampered(
        original_zip: &[u8],
        omit_path: Option<&str>,
        tamper_path: Option<(&str, &[u8])>,
    ) -> Vec<u8> {
        let mut reader = ZipArchive::new(Cursor::new(original_zip)).expect("valid source zip");
        let mut writer = ZipWriter::new(Cursor::new(Vec::new()));
        let opts = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

        for i in 0..reader.len() {
            let mut file = reader.by_index(i).expect("zip entry");
            let name = file.name().to_string();
            if file.is_dir() || omit_path == Some(name.as_str()) {
                continue;
            }
            let mut contents = Vec::new();
            file.read_to_end(&mut contents).expect("read zip entry");
            if let Some((target, replacement)) = tamper_path {
                if name == target {
                    contents = replacement.to_vec();
                }
            }
            writer.start_file(&name, opts).expect("start zip entry");
            writer.write_all(&contents).expect("write zip entry");
        }

        writer.finish().expect("finish zip").into_inner()
    }

    #[test]
    fn test_lineage_bundle_roundtrip_tamper_and_missing_manifest() {
        let events = seed_nova_family();
        let state = fold_events_until(&events, None);
        let bundle = build_lineage_bundle(&state, &events, "nova-family")
            .expect("build_lineage_bundle should succeed");

        // 1. Valid bundle passes all checks
        let valid_report = verify_bundle_bytes(&bundle);
        assert!(
            valid_report.valid,
            "valid bundle failed: {:?}",
            valid_report.errors
        );
        assert!(valid_report.bundle_root_valid);
        assert!(valid_report.event_chain_valid);
        assert_eq!(valid_report.event_count_verified, events.len());
        assert!(valid_report.errors.is_empty());

        // 2. Tampered file fails SHA-256 check
        let tampered_zip = rebuild_zip_without_or_tampered(
            &bundle,
            None,
            Some(("graph/graph.json", b"{\"tampered\":true}")),
        );
        let tampered_report = verify_bundle_bytes(&tampered_zip);
        assert!(!tampered_report.valid);
        assert!(tampered_report
            .file_results
            .iter()
            .any(|f| f.path == "graph/graph.json" && !f.valid));
        assert!(tampered_report
            .errors
            .iter()
            .any(|e| e.contains("SHA-256 mismatch") && e.contains("graph/graph.json")));

        // 3. Missing manifest.json fails cleanly
        let no_manifest_zip =
            rebuild_zip_without_or_tampered(&bundle, Some("manifest.json"), None);
        let no_manifest_report = verify_bundle_bytes(&no_manifest_zip);
        assert!(!no_manifest_report.valid);
        assert!(no_manifest_report
            .errors
            .iter()
            .any(|e| e.contains("Missing required manifest.json")));
    }
}
