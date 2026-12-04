//! Canonical NOSIH event envelopes, node/edge types, trust levels, and governance state enums.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

/// All 19 canonical node types in the NOSIH lineage & governance graph.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum NodeType {
    Project,
    Repository,
    Contributor,
    Maintainer,
    Organization,
    Fork,
    Component,
    Agreement,
    SuccessionPolicy,
    RevenueEvent,
    Treasury,
    Attestation,
    CodeTraceScan,
    Release,
    License,
    GovernanceProposal,
    Bounty,
    Dependency,
    Snapshot,
}

/// All 9 canonical directed edge types in the NOSIH graph.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EdgeType {
    ForkedFrom,
    DerivedFrom,
    ContributedTo,
    Maintains,
    FundedBy,
    GovernedBy,
    SucceededBy,
    VendorsComponent,
    DistributesRevenueTo,
}

/// Six-tier provenance and verification trust levels (`L0` lowest to `L5` highest).
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
pub enum TrustLevel {
    L0,
    L1,
    L2,
    L3,
    L4,
    L5,
}

impl TrustLevel {
    pub fn rank(self) -> u8 {
        match self {
            TrustLevel::L0 => 0,
            TrustLevel::L1 => 1,
            TrustLevel::L2 => 2,
            TrustLevel::L3 => 3,
            TrustLevel::L4 => 4,
            TrustLevel::L5 => 5,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            TrustLevel::L0 => "L0 Unverified",
            TrustLevel::L1 => "L1 Heuristic",
            TrustLevel::L2 => "L2 Self-Declared",
            TrustLevel::L3 => "L3 Peer-Attested",
            TrustLevel::L4 => "L4 Cryptographically Signed",
            TrustLevel::L5 => "L5 On-Chain Anchored",
        }
    }
}

/// Origin channel of an event envelope.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventSource {
    OnChain,
    Attested,
    Simulated,
}

/// On-chain or simulated execution status for an event's transaction receipt.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum TxStatus {
    #[default]
    Simulated,
    Pending,
    Submitted,
    Confirmed,
    Reverted,
    Failed,
}

/// All 31 canonical event types processed by the NOSIH event-sourcing reducer.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventType {
    ProjectRegistered,
    ProjectUpdated,
    ProjectArchived,
    RepositoryLinked,
    ContributorAdded,
    ContributorRemoved,
    ContributorWeightUpdated,
    MaintainerAppointed,
    MaintainerSteppedDown,
    ForkCreated,
    ForkFunded,
    ForkDeclaredIndependent,
    ComponentVendored,
    ComponentUpdated,
    AgreementProposed,
    AgreementSigned,
    AgreementAmended,
    AgreementTerminated,
    SuccessionPolicyCreated,
    SuccessionPolicyUpdated,
    SuccessionTriggered,
    SuccessionCompleted,
    RevenueRecorded,
    RevenueSplitExecuted,
    CodeTraceScanCompleted,
    DerivativeDetected,
    DerivativeDisputed,
    DerivativeResolved,
    AttestationIssued,
    ReleasePublished,
    HeartbeatRecorded,
}

/// Immutable, append-only event record driving graph state transitions.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct EventEnvelope {
    pub id: String,
    pub seq: u64,
    pub timestamp: i64,
    pub event_type: EventType,
    pub source: EventSource,
    pub trust_level: TrustLevel,
    pub actor_id: String,
    pub subject_id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tx_hash: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub block_number: Option<u64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub chain_id: Option<u64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub contract_address: Option<String>,
    #[serde(default)]
    pub tx_status: TxStatus,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cid: Option<String>,
    pub summary: String,
    #[serde(default)]
    pub payload: serde_json::Value,
}

/// A node in the materialized NOSIH graph.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GraphNode {
    pub id: String,
    pub node_type: NodeType,
    pub label: String,
    pub trust_level: TrustLevel,
    pub created_at: i64,
    pub updated_at: i64,
    #[serde(default)]
    pub metadata: BTreeMap<String, serde_json::Value>,
}

/// A directed edge in the materialized NOSIH graph.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GraphEdge {
    pub id: String,
    pub edge_type: EdgeType,
    pub from: String,
    pub to: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub weight_bps: Option<u16>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub share: Option<f64>,
    pub trust_level: TrustLevel,
    pub created_at: i64,
    #[serde(default)]
    pub metadata: BTreeMap<String, serde_json::Value>,
}

/// Direct attribution weight for a contributor on a specific project.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AttributionEntry {
    pub contributor_id: String,
    pub contributor_name: String,
    pub project_id: String,
    pub weight_bps: u16,
    pub role: String,
    pub trust_level: TrustLevel,
}

/// Bilateral or ecosystem funding / revenue-sharing agreement record.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AgreementRecord {
    pub id: String,
    pub project_id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub upstream_project_id: Option<String>,
    pub title: String,
    pub revenue_share_bps: u16,
    pub funding_status: String,
    #[serde(default)]
    pub signatories: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub signed_at: Option<i64>,
    pub trust_level: TrustLevel,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub terms_cid: Option<String>,
}

/// Maintainer continuity and succession policy record.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SuccessionRecord {
    pub id: String,
    pub project_id: String,
    pub primary_maintainer_id: String,
    #[serde(default)]
    pub designated_successors: Vec<String>,
    pub inactivity_threshold_days: u32,
    pub status: String,
    pub last_heartbeat_ts: i64,
    pub trust_level: TrustLevel,
}

/// Recorded revenue inflow and downstream attribution split.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RevenueEventRecord {
    pub id: String,
    pub project_id: String,
    pub currency: String,
    pub gross_amount: u64,
    pub upstream_share_bps: u16,
    pub distributed_amount: u64,
    pub timestamp: i64,
    #[serde(default)]
    pub allocations: Vec<(String, u64)>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tx_hash: Option<String>,
}

/// Forensic CodeTrace similarity finding linking a derivative to an upstream project.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CodeTraceFinding {
    pub id: String,
    pub source_project_id: String,
    pub target_project_id: String,
    pub tier: String,
    pub similarity_score: f64,
    pub matched_files: u32,
    pub total_files: u32,
    pub detected_at: i64,
    pub status: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub evidence_cid: Option<String>,
    pub trust_level: TrustLevel,
}
