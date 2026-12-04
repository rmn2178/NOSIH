//! Integration tests for `nosih-export` deterministic lineage bundle creation,
//! SHA-256 manifest verification, and tamper detection.

use nosih_core::graph::fold_events_until;
use nosih_core::seed::seed_nova_family;
use nosih_export::bundler::{build_lineage_bundle, compute_bundle_root_hash, sha256_hex};
use nosih_export::verifier::verify_bundle_bytes;
use std::collections::BTreeMap;

#[test]
fn lineage_bundle_roundtrip_verifies_cleanly() {
    let events = seed_nova_family();
    let state = fold_events_until(&events, None);

    let zip_bytes = build_lineage_bundle(&state, &events, "NovaCore Framework")
        .expect("bundle creation should succeed");
    assert!(!zip_bytes.is_empty());

    let report = verify_bundle_bytes(&zip_bytes);
    assert!(report.valid, "bundle must verify cleanly: {:?}", report.errors);
    assert!(report.bundle_root_valid);
    assert!(report.event_chain_valid);
    assert!(report.files_checked >= 3);
    assert_eq!(report.event_count_verified, events.len());
}

#[test]
fn tampered_or_truncated_zip_fails_verification() {
    let events = seed_nova_family();
    let state = fold_events_until(&events, None);
    let mut zip_bytes = build_lineage_bundle(&state, &events, "NovaCore Framework")
        .expect("bundle creation should succeed");

    // Corrupt interior bytes of the archive
    let mid = zip_bytes.len() / 2;
    zip_bytes[mid] ^= 0xFF;

    let report = verify_bundle_bytes(&zip_bytes);
    assert!(!report.valid, "tampered zip must fail verification");
    assert!(!report.errors.is_empty());
}

#[test]
fn empty_bytes_rejected_gracefully() {
    let report = verify_bundle_bytes(&[]);
    assert!(!report.valid);
    assert!(!report.errors.is_empty());
}

#[test]
fn bundle_root_hash_is_order_independent_via_btreemap() {
    let mut map_a = BTreeMap::new();
    map_a.insert("a.json".to_string(), sha256_hex(b"alpha"));
    map_a.insert("b.json".to_string(), sha256_hex(b"beta"));

    let mut map_b = BTreeMap::new();
    map_b.insert("b.json".to_string(), sha256_hex(b"beta"));
    map_b.insert("a.json".to_string(), sha256_hex(b"alpha"));

    assert_eq!(
        compute_bundle_root_hash(&map_a),
        compute_bundle_root_hash(&map_b)
    );
}
