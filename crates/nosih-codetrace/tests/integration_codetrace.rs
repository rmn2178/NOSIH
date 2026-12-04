//! Integration tests for `nosih-codetrace` MOSS-style winnowing (`k=12, w=10`)
//! and identifier/comment normalization.

use nosih_codetrace::normalizer::{
    count_functions, normalize_source, normalize_tokens, sha256_hex, strip_comments,
};
use nosih_codetrace::winnow::{compute_idf_weights, weighted_containment, winnow_default, winnow_tokens};
use std::collections::HashSet;

const ORIGINAL_SRC: &str = r#"
// Core lineage validation engine
pub fn verify_lineage_weights(contributors: &[u16], threshold: u16) -> bool {
    let mut total: u32 = 0;
    for weight in contributors {
        total += *weight as u32;
    }
    if total != threshold as u32 {
        return false;
    }
    let mut valid_count: usize = 0;
    for weight in contributors {
        if *weight > 0 {
            valid_count += 1;
        }
    }
    valid_count > 0
}
"#;

const RENAMED_COPY_SRC: &str = r#"
/* Rebranded commercial fork with comments altered */
pub fn check_share_allocations(members: &[u16], expected_sum: u16) -> bool {
    let mut acc: u32 = 0;
    for share in members {
        acc += *share as u32;
    }
    if acc != expected_sum as u32 {
        return false;
    }
    let mut positive_entries: usize = 0;
    for share in members {
        if *share > 0 {
            positive_entries += 1;
        }
    }
    positive_entries > 0
}
"#;

const UNRELATED_SRC: &str = r#"
def render_chart_legend(labels, palette):
    out = []
    for idx, label in enumerate(labels):
        color = palette[idx % len(palette)]
        out.append(f"<span style='color:{color}'>{label}</span>")
    return "\n".join(out)
"#;

#[test]
fn strip_comments_removes_line_and_block_comments() {
    let stripped = strip_comments(ORIGINAL_SRC);
    assert!(!stripped.contains("Core lineage validation engine"));
    assert!(stripped.contains("verify_lineage_weights"));
}

#[test]
fn normalization_and_winnowing_detect_renamed_copy_with_high_containment() {
    let orig_tokens = normalize_tokens(ORIGINAL_SRC);
    let copy_tokens = normalize_tokens(RENAMED_COPY_SRC);
    let unrelated_tokens = normalize_tokens(UNRELATED_SRC);

    let orig_fps: HashSet<u64> = winnow_default(&orig_tokens).into_iter().map(|f| f.hash).collect();
    let copy_fps: HashSet<u64> = winnow_default(&copy_tokens).into_iter().map(|f| f.hash).collect();
    let unrelated_fps: HashSet<u64> = winnow_default(&unrelated_tokens).into_iter().map(|f| f.hash).collect();

    assert!(!orig_fps.is_empty(), "original source must yield fingerprints");
    assert!(!copy_fps.is_empty(), "renamed copy must yield fingerprints");

    let corpus = vec![orig_fps.clone(), copy_fps.clone(), unrelated_fps.clone()];
    let idf = compute_idf_weights(&corpus);

    let copy_score = weighted_containment(&copy_fps, &orig_fps, &idf);
    let unrelated_score = weighted_containment(&unrelated_fps, &orig_fps, &idf);

    assert!(
        copy_score > 0.70,
        "renamed copy should match original strongly, got {copy_score}"
    );
    assert!(
        unrelated_score < 0.20,
        "unrelated code should have low containment, got {unrelated_score}"
    );
}

#[test]
fn winnow_handles_short_inputs_without_panicking() {
    assert!(winnow_tokens(&[], 12, 10).is_empty());

    let tiny = vec!["fn".to_string(), "a".to_string()];
    let fps = winnow_tokens(&tiny, 12, 10);
    assert_eq!(fps.len(), 1);
    assert_eq!(fps[0].position, 0);
}

#[test]
fn normalize_source_and_sha256_are_deterministic() {
    let n1 = normalize_source(ORIGINAL_SRC);
    let n2 = normalize_source(ORIGINAL_SRC);
    assert_eq!(n1, n2);
    assert_eq!(sha256_hex(n1.as_bytes()), sha256_hex(n2.as_bytes()));
    assert_eq!(count_functions(ORIGINAL_SRC), 1);
}
