//! End-to-end integration tests for `nosih-core` lineage folding, attribution,
//! risk radar, and PS-BLK-03 Transaction Archaeology.

use nosih_core::archaeology::{
    build_evidence_report_md, seed_archaeology_snapshot, simulate_counterfactual,
};
use nosih_core::attribution::{
    build_merkle_distribution, compute_inherited_credit, split_revenue_bps, verify_merkle_proof,
};
use nosih_core::graph::{diff_states, fold_events_until};
use nosih_core::risk::compute_risk_radar;
use nosih_core::seed::seed_nova_family;

#[test]
fn seed_family_folds_deterministically_with_non_empty_state_root() {
    let events = seed_nova_family();
    assert!(!events.is_empty(), "seed family must contain genesis events");

    let state_a = fold_events_until(&events, None);
    let state_b = fold_events_until(&events, None);

    assert_eq!(state_a.state_root(), state_b.state_root());
    assert!(!state_a.nodes.is_empty());
    assert!(!state_a.edges.is_empty());
}

#[test]
fn time_machine_fold_and_diff_track_incremental_history() {
    let events = seed_nova_family();
    assert!(events.len() >= 2);

    let early_ts = events[0].timestamp;
    let early = fold_events_until(&events, Some(early_ts));
    let latest = fold_events_until(&events, None);

    assert!(early.nodes.len() <= latest.nodes.len());
    let diff = diff_states(&early, &latest);
    assert!(
        !diff.added_nodes.is_empty() || !diff.added_edges.is_empty() || latest.nodes.len() == early.nodes.len()
    );
}

#[test]
fn openfund_revenue_split_and_merkle_proofs_conserve_value() {
    let weights = vec![
        ("alice".to_string(), 5_000u16),
        ("bob".to_string(), 3_000u16),
        ("carol".to_string(), 2_000u16),
    ];
    let gross = 100_000u64;
    let split = split_revenue_bps(gross, 1_000, &weights);

    assert_eq!(split.gross_amount, gross);
    assert_eq!(split.upstream_bps, 1_000);
    assert_eq!(split.distributable_pool + split.retained_amount, gross);

    let allocated_sum: u64 = split.allocations.iter().map(|a| a.amount).sum();
    assert_eq!(allocated_sum, split.distributable_pool);

    let merkle = build_merkle_distribution(&split.allocations);
    assert_eq!(merkle.total_amount, split.distributable_pool);
    assert_eq!(merkle.leaves.len(), 3);

    for leaf in &merkle.leaves {
        assert!(
            verify_merkle_proof(&leaf.leaf_hash, &leaf.proof, &merkle.root),
            "Merkle proof must verify for {}",
            leaf.recipient_id
        );
    }

    // Tampered leaf must fail verification
    if let Some(first) = merkle.leaves.first() {
        assert!(!verify_merkle_proof(
            "0000000000000000000000000000000000000000000000000000000000000000",
            &first.proof,
            &merkle.root
        ));
    }
}

#[test]
fn zero_percent_agreement_retains_full_gross_revenue() {
    let weights = vec![("alice".to_string(), 10_000u16)];
    let split = split_revenue_bps(50_000, 0, &weights);
    assert_eq!(split.distributable_pool, 0);
    assert_eq!(split.retained_amount, 50_000);
}

#[test]
fn inherited_credit_and_risk_radar_cover_seeded_projects() {
    let events = seed_nova_family();
    let state = fold_events_until(&events, None);

    let risk_scores = compute_risk_radar(&state);
    assert!(!risk_scores.is_empty());
    for r in &risk_scores {
        assert!(
            (0.0..=1.0).contains(&r.risk_score),
            "risk score must stay within [0.0, 1.0]"
        );
    }

    if let Some(first_id) = state.nodes.keys().next() {
        let credit = compute_inherited_credit(&state, first_id);
        assert_eq!(credit.project_id, *first_id);
    }
}

#[test]
fn transaction_archaeology_snapshot_counterfactual_and_report() {
    let snap = seed_archaeology_snapshot();
    assert!(snap.total_promised_inr >= snap.total_executed_inr);
    assert_eq!(
        snap.funding_gap_inr,
        snap.total_promised_inr.saturating_sub(snap.total_executed_inr)
    );
    assert!(!snap.dependencies.is_empty());

    let dep_id = &snap.dependencies[0].id;
    let sim = simulate_counterfactual(&snap, dep_id);
    assert_eq!(sim.dependency_id, *dep_id);
    assert!(sim.simulated_risk_score >= 0.0);

    let (markdown, sha256) = build_evidence_report_md(&snap);
    assert!(markdown.contains(&snap.project_name));
    assert_eq!(sha256.len(), 64, "evidence report SHA-256 must be 64 hex chars");
    assert!(sha256.chars().all(|c| c.is_ascii_hexdigit()));
}
