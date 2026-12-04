//! Core domain models, deterministic lineage graph folding, attribution, risk radar, and Transaction Archaeology.

pub mod archaeology;
pub mod attribution;
pub mod graph;
pub mod risk;
pub mod seed;
pub mod types;

pub use attribution::{
    build_merkle_distribution, compute_inherited_credit, split_revenue_bps, verify_merkle_proof,
    CreditEntry, CreditReport, MerkleDistribution, MerkleLeafProof, SplitAllocation, SplitResult,
};
pub use graph::{
    diff_states, fold_events_until, EdgeChange, GraphDiff, GraphState, NodeChange,
};
pub use risk::{compute_risk_radar, ProjectRiskScore, RiskLevel};
pub use seed::seed_nova_family;
pub use types::*;
