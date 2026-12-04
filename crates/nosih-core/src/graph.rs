//! Deterministic event-sourced lineage graph state machine, time-machine folding, and state-root hashing.

use crate::types::{
    AgreementRecord, AttributionEntry, CodeTraceFinding, EdgeType, EventEnvelope, EventType,
    GraphEdge, GraphNode, NodeType, RevenueEventRecord, SuccessionRecord, TrustLevel,
};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::collections::BTreeMap;

/// Materialized projection of the NOSIH lineage, attribution, and governance graph.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct GraphState {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub as_of_ts: Option<i64>,
    pub applied_events: usize,
    pub nodes: BTreeMap<String, GraphNode>,
    pub edges: BTreeMap<String, GraphEdge>,
    pub attributions: BTreeMap<String, Vec<AttributionEntry>>,
    pub agreements: BTreeMap<String, AgreementRecord>,
    pub successions: BTreeMap<String, SuccessionRecord>,
    pub revenue_events: Vec<RevenueEventRecord>,
    pub codetrace_findings: Vec<CodeTraceFinding>,
    pub last_activity_by_project: BTreeMap<String, i64>,
}

/// Before/after pair for a modified graph node.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct NodeChange {
    pub id: String,
    pub before: GraphNode,
    pub after: GraphNode,
}

/// Before/after pair for a modified graph edge.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct EdgeChange {
    pub id: String,
    pub before: GraphEdge,
    pub after: GraphEdge,
}

/// Structural diff between two `GraphState` snapshots.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GraphDiff {
    pub before_root: String,
    pub after_root: String,
    pub added_nodes: Vec<GraphNode>,
    pub removed_nodes: Vec<GraphNode>,
    pub modified_nodes: Vec<NodeChange>,
    pub added_edges: Vec<GraphEdge>,
    pub removed_edges: Vec<GraphEdge>,
    pub modified_edges: Vec<EdgeChange>,
    pub summary: String,
}

impl GraphState {
    /// Computes a deterministic SHA-256 hex digest over sorted canonical nodes and edges.
    pub fn state_root(&self) -> String {
        let mut hasher = Sha256::new();
        hasher.update(b"nosih-state-root-v1\n");

        for (id, node) in &self.nodes {
            hasher.update(b"N:");
            hasher.update(id.as_bytes());
            hasher.update(b":");
            if let Ok(serialized) = serde_json::to_vec(node) {
                hasher.update(&serialized);
            }
            hasher.update(b"\n");
        }

        for (id, edge) in &self.edges {
            hasher.update(b"E:");
            hasher.update(id.as_bytes());
            hasher.update(b":");
            if let Ok(serialized) = serde_json::to_vec(edge) {
                hasher.update(&serialized);
            }
            hasher.update(b"\n");
        }

        hex::encode(hasher.finalize())
    }

    fn upsert_node(
        &mut self,
        id: String,
        node_type: NodeType,
        label: String,
        trust_level: TrustLevel,
        ts: i64,
        extra_meta: BTreeMap<String, serde_json::Value>,
    ) {
        self.nodes
            .entry(id.clone())
            .and_modify(|n| {
                n.label = label.clone();
                if trust_level > n.trust_level {
                    n.trust_level = trust_level;
                }
                n.updated_at = ts;
                for (k, v) in &extra_meta {
                    n.metadata.insert(k.clone(), v.clone());
                }
            })
            .or_insert_with(|| GraphNode {
                id,
                node_type,
                label,
                trust_level,
                created_at: ts,
                updated_at: ts,
                metadata: extra_meta,
            });
    }

    fn upsert_edge(&mut self, edge: GraphEdge) {
        self.edges.insert(edge.id.clone(), edge);
    }

    fn record_activity(&mut self, project_id: &str, ts: i64) {
        self.last_activity_by_project
            .entry(project_id.to_string())
            .and_modify(|prev| {
                if ts > *prev {
                    *prev = ts;
                }
            })
            .or_insert(ts);
    }
}

/// Pure event-sourcing reducer that folds events chronologically up to `until_ts`.
pub fn fold_events_until(events: &[EventEnvelope], until_ts: Option<i64>) -> GraphState {
    let mut ordered: Vec<&EventEnvelope> = events
        .iter()
        .filter(|e| match until_ts {
            Some(limit) => e.timestamp <= limit,
            None => true,
        })
        .collect();

    ordered.sort_by(|a, b| {
        a.timestamp
            .cmp(&b.timestamp)
            .then_with(|| a.seq.cmp(&b.seq))
            .then_with(|| a.id.cmp(&b.id))
    });

    let mut state = GraphState {
        as_of_ts: until_ts.or_else(|| ordered.last().map(|e| e.timestamp)),
        ..GraphState::default()
    };

    for ev in ordered {
        apply_event(&mut state, ev);
        state.applied_events += 1;
    }

    state
}

/// Computes the structural diff between two `GraphState` snapshots.
pub fn diff_states(before: &GraphState, after: &GraphState) -> GraphDiff {
    let mut added_nodes = Vec::new();
    let mut removed_nodes = Vec::new();
    let mut modified_nodes = Vec::new();

    for (id, node) in &after.nodes {
        match before.nodes.get(id) {
            None => added_nodes.push(node.clone()),
            Some(prev) if prev != node => modified_nodes.push(NodeChange {
                id: id.clone(),
                before: prev.clone(),
                after: node.clone(),
            }),
            _ => {}
        }
    }
    for (id, node) in &before.nodes {
        if !after.nodes.contains_key(id) {
            removed_nodes.push(node.clone());
        }
    }

    let mut added_edges = Vec::new();
    let mut removed_edges = Vec::new();
    let mut modified_edges = Vec::new();

    for (id, edge) in &after.edges {
        match before.edges.get(id) {
            None => added_edges.push(edge.clone()),
            Some(prev) if prev != edge => modified_edges.push(EdgeChange {
                id: id.clone(),
                before: prev.clone(),
                after: edge.clone(),
            }),
            _ => {}
        }
    }
    for (id, edge) in &before.edges {
        if !after.edges.contains_key(id) {
            removed_edges.push(edge.clone());
        }
    }

    let summary = format!(
        "Nodes: +{} ~{} -{} | Edges: +{} ~{} -{}",
        added_nodes.len(),
        modified_nodes.len(),
        removed_nodes.len(),
        added_edges.len(),
        modified_edges.len(),
        removed_edges.len()
    );

    GraphDiff {
        before_root: before.state_root(),
        after_root: after.state_root(),
        added_nodes,
        removed_nodes,
        modified_nodes,
        added_edges,
        removed_edges,
        modified_edges,
        summary,
    }
}

fn apply_event(state: &mut GraphState, ev: &EventEnvelope) {
    let p = &ev.payload;
    let ts = ev.timestamp;

    match ev.event_type {
        EventType::ProjectRegistered => {
            let label = payload_str(p, "name").unwrap_or_else(|| ev.subject_id.clone());
            let mut meta = extract_metadata(p);
            meta.entry("status".to_string())
                .or_insert_with(|| serde_json::Value::String("active".to_string()));
            state.upsert_node(
                ev.subject_id.clone(),
                NodeType::Project,
                label,
                ev.trust_level,
                ts,
                meta,
            );
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ProjectUpdated => {
            let label = payload_str(p, "name").unwrap_or_else(|| {
                state
                    .nodes
                    .get(&ev.subject_id)
                    .map(|n| n.label.clone())
                    .unwrap_or_else(|| ev.subject_id.clone())
            });
            state.upsert_node(
                ev.subject_id.clone(),
                NodeType::Project,
                label,
                ev.trust_level,
                ts,
                extract_metadata(p),
            );
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ProjectArchived => {
            if let Some(node) = state.nodes.get_mut(&ev.subject_id) {
                node.metadata.insert(
                    "status".to_string(),
                    serde_json::Value::String("archived".to_string()),
                );
                node.updated_at = ts;
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::RepositoryLinked => {
            let repo_id =
                payload_str(p, "repo_id").unwrap_or_else(|| format!("repo:{}", ev.subject_id));
            let repo_url = payload_str(p, "url").unwrap_or_default();
            let mut meta = extract_metadata(p);
            meta.insert("url".to_string(), serde_json::Value::String(repo_url.clone()));
            state.upsert_node(
                repo_id.clone(),
                NodeType::Repository,
                if repo_url.is_empty() {
                    repo_id.clone()
                } else {
                    repo_url
                },
                ev.trust_level,
                ts,
                meta,
            );
            state.upsert_edge(GraphEdge {
                id: format!("edge:repo:{}:{}", ev.subject_id, repo_id),
                edge_type: EdgeType::GovernedBy,
                from: repo_id,
                to: ev.subject_id.clone(),
                weight_bps: None,
                share: None,
                trust_level: ev.trust_level,
                created_at: ts,
                metadata: BTreeMap::new(),
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ContributorAdded | EventType::ContributorWeightUpdated => {
            let contributor_id =
                payload_str(p, "contributor_id").unwrap_or_else(|| ev.actor_id.clone());
            let contributor_name =
                payload_str(p, "contributor_name").unwrap_or_else(|| contributor_id.clone());
            let weight_bps = payload_u16(p, "weight_bps").unwrap_or(0);
            let role = payload_str(p, "role").unwrap_or_else(|| "contributor".to_string());

            state.upsert_node(
                contributor_id.clone(),
                NodeType::Contributor,
                contributor_name.clone(),
                ev.trust_level,
                ts,
                BTreeMap::new(),
            );

            let entries = state
                .attributions
                .entry(ev.subject_id.clone())
                .or_default();
            if let Some(existing) = entries
                .iter_mut()
                .find(|e| e.contributor_id == contributor_id)
            {
                existing.weight_bps = weight_bps;
                existing.role = role.clone();
                existing.contributor_name = contributor_name;
                existing.trust_level = ev.trust_level;
            } else {
                entries.push(AttributionEntry {
                    contributor_id: contributor_id.clone(),
                    contributor_name,
                    project_id: ev.subject_id.clone(),
                    weight_bps,
                    role,
                    trust_level: ev.trust_level,
                });
            }

            state.upsert_edge(GraphEdge {
                id: format!("edge:contrib:{}:{}", contributor_id, ev.subject_id),
                edge_type: EdgeType::ContributedTo,
                from: contributor_id,
                to: ev.subject_id.clone(),
                weight_bps: Some(weight_bps),
                share: Some(weight_bps as f64 / 10_000.0),
                trust_level: ev.trust_level,
                created_at: ts,
                metadata: BTreeMap::new(),
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ContributorRemoved => {
            let contributor_id =
                payload_str(p, "contributor_id").unwrap_or_else(|| ev.actor_id.clone());
            if let Some(entries) = state.attributions.get_mut(&ev.subject_id) {
                entries.retain(|e| e.contributor_id != contributor_id);
            }
            state
                .edges
                .remove(&format!("edge:contrib:{}:{}", contributor_id, ev.subject_id));
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::MaintainerAppointed => {
            let maintainer_id =
                payload_str(p, "maintainer_id").unwrap_or_else(|| ev.actor_id.clone());
            let maintainer_name =
                payload_str(p, "maintainer_name").unwrap_or_else(|| maintainer_id.clone());

            state.upsert_node(
                maintainer_id.clone(),
                NodeType::Maintainer,
                maintainer_name,
                ev.trust_level,
                ts,
                BTreeMap::new(),
            );
            state.upsert_edge(GraphEdge {
                id: format!("edge:maintains:{}:{}", maintainer_id, ev.subject_id),
                edge_type: EdgeType::Maintains,
                from: maintainer_id,
                to: ev.subject_id.clone(),
                weight_bps: None,
                share: None,
                trust_level: ev.trust_level,
                created_at: ts,
                metadata: BTreeMap::new(),
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::MaintainerSteppedDown => {
            let maintainer_id =
                payload_str(p, "maintainer_id").unwrap_or_else(|| ev.actor_id.clone());
            state
                .edges
                .remove(&format!("edge:maintains:{}:{}", maintainer_id, ev.subject_id));
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ForkCreated => {
            let label = payload_str(p, "name").unwrap_or_else(|| ev.subject_id.clone());
            let parent_id = payload_str(p, "parent_id").unwrap_or_default();
            let traced_code_share = payload_f64(p, "traced_code_share").unwrap_or(1.0);
            let mut meta = extract_metadata(p);
            meta.entry("funding_status".to_string())
                .or_insert_with(|| serde_json::Value::String("unclassified".to_string()));

            state.upsert_node(
                ev.subject_id.clone(),
                NodeType::Fork,
                label,
                ev.trust_level,
                ts,
                meta,
            );
            if !parent_id.is_empty() {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:fork:{}:{}", ev.subject_id, parent_id),
                    edge_type: EdgeType::ForkedFrom,
                    from: ev.subject_id.clone(),
                    to: parent_id.clone(),
                    weight_bps: None,
                    share: Some(traced_code_share),
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
                state.record_activity(&parent_id, ts);
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ForkFunded => {
            let upstream_id = payload_str(p, "upstream_id").unwrap_or_default();
            let share_bps = payload_u16(p, "revenue_share_bps").unwrap_or(0);
            if let Some(node) = state.nodes.get_mut(&ev.subject_id) {
                node.metadata.insert(
                    "funding_status".to_string(),
                    serde_json::Value::String("funded".to_string()),
                );
                node.metadata.insert(
                    "revenue_share_bps".to_string(),
                    serde_json::Value::Number(share_bps.into()),
                );
                node.updated_at = ts;
            }
            if !upstream_id.is_empty() {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:funded:{}:{}", upstream_id, ev.subject_id),
                    edge_type: EdgeType::FundedBy,
                    from: upstream_id,
                    to: ev.subject_id.clone(),
                    weight_bps: Some(share_bps),
                    share: Some(share_bps as f64 / 10_000.0),
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ForkDeclaredIndependent => {
            if let Some(node) = state.nodes.get_mut(&ev.subject_id) {
                node.metadata.insert(
                    "funding_status".to_string(),
                    serde_json::Value::String("independent".to_string()),
                );
                node.metadata.insert(
                    "revenue_share_bps".to_string(),
                    serde_json::Value::Number(0u16.into()),
                );
                node.updated_at = ts;
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ComponentVendored | EventType::ComponentUpdated => {
            let label = payload_str(p, "name").unwrap_or_else(|| ev.subject_id.clone());
            let source_id = payload_str(p, "source_project_id").unwrap_or_default();
            let traced_code_share = payload_f64(p, "traced_code_share").unwrap_or(0.35);

            state.upsert_node(
                ev.subject_id.clone(),
                NodeType::Component,
                label,
                ev.trust_level,
                ts,
                extract_metadata(p),
            );
            if !source_id.is_empty() {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:vendor:{}:{}", ev.subject_id, source_id),
                    edge_type: EdgeType::VendorsComponent,
                    from: ev.subject_id.clone(),
                    to: source_id,
                    weight_bps: None,
                    share: Some(traced_code_share),
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::AgreementProposed
        | EventType::AgreementSigned
        | EventType::AgreementAmended
        | EventType::AgreementTerminated => {
            let agreement_id =
                payload_str(p, "agreement_id").unwrap_or_else(|| format!("agr:{}", ev.id));
            let title = payload_str(p, "title").unwrap_or_else(|| agreement_id.clone());
            let upstream_project_id = payload_str(p, "upstream_project_id");
            let revenue_share_bps = payload_u16(p, "revenue_share_bps").unwrap_or(0);
            let signatories = payload_str_vec(p, "signatories");
            let status = match ev.event_type {
                EventType::AgreementProposed => "Proposed",
                EventType::AgreementSigned => "Signed",
                EventType::AgreementAmended => "Amended",
                EventType::AgreementTerminated => "Terminated",
                _ => "Active",
            }
            .to_string();

            state.upsert_node(
                agreement_id.clone(),
                NodeType::Agreement,
                title.clone(),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );

            state.agreements.insert(
                agreement_id.clone(),
                AgreementRecord {
                    id: agreement_id.clone(),
                    project_id: ev.subject_id.clone(),
                    upstream_project_id,
                    title,
                    revenue_share_bps,
                    funding_status: status,
                    signatories,
                    signed_at: if ev.event_type == EventType::AgreementSigned {
                        Some(ts)
                    } else {
                        None
                    },
                    trust_level: ev.trust_level,
                    terms_cid: ev.cid.clone(),
                },
            );

            state.upsert_edge(GraphEdge {
                id: format!("edge:agr:{}:{}", ev.subject_id, agreement_id),
                edge_type: EdgeType::GovernedBy,
                from: ev.subject_id.clone(),
                to: agreement_id,
                weight_bps: Some(revenue_share_bps),
                share: Some(revenue_share_bps as f64 / 10_000.0),
                trust_level: ev.trust_level,
                created_at: ts,
                metadata: BTreeMap::new(),
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::SuccessionPolicyCreated
        | EventType::SuccessionPolicyUpdated
        | EventType::SuccessionTriggered
        | EventType::SuccessionCompleted => {
            let policy_id = payload_str(p, "policy_id")
                .unwrap_or_else(|| format!("succ:{}", ev.subject_id));
            let primary_maintainer_id =
                payload_str(p, "primary_maintainer_id").unwrap_or_else(|| ev.actor_id.clone());
            let designated_successors = payload_str_vec(p, "designated_successors");
            let inactivity_threshold_days =
                payload_u32(p, "inactivity_threshold_days").unwrap_or(90);
            let status = match ev.event_type {
                EventType::SuccessionTriggered => "Triggered",
                EventType::SuccessionCompleted => "Completed",
                _ => "Active",
            }
            .to_string();

            state.upsert_node(
                policy_id.clone(),
                NodeType::SuccessionPolicy,
                format!("Succession Policy ({})", ev.subject_id),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );

            state.successions.insert(
                ev.subject_id.clone(),
                SuccessionRecord {
                    id: policy_id.clone(),
                    project_id: ev.subject_id.clone(),
                    primary_maintainer_id,
                    designated_successors: designated_successors.clone(),
                    inactivity_threshold_days,
                    status,
                    last_heartbeat_ts: ts,
                    trust_level: ev.trust_level,
                },
            );

            for succ in designated_successors {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:succ:{}:{}", ev.subject_id, succ),
                    edge_type: EdgeType::SucceededBy,
                    from: ev.subject_id.clone(),
                    to: succ,
                    weight_bps: None,
                    share: None,
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::RevenueRecorded | EventType::RevenueSplitExecuted => {
            let rev_id = payload_str(p, "revenue_id").unwrap_or_else(|| ev.id.clone());
            let currency = payload_str(p, "currency").unwrap_or_else(|| "INR".to_string());
            let gross_amount = payload_u64(p, "gross_amount").unwrap_or(0);
            let upstream_share_bps = payload_u16(p, "upstream_share_bps").unwrap_or(0);
            let distributed_amount = payload_u64(p, "distributed_amount")
                .unwrap_or_else(|| (gross_amount as u128 * upstream_share_bps as u128 / 10_000) as u64);

            let mut allocations = Vec::new();
            if let Some(arr) = p.get("allocations").and_then(|v| v.as_array()) {
                for item in arr {
                    if let (Some(recipient), Some(amt)) = (
                        item.get("recipient").and_then(|v| v.as_str()),
                        item.get("amount").and_then(|v| v.as_u64()),
                    ) {
                        allocations.push((recipient.to_string(), amt));
                    }
                }
            }

            state.upsert_node(
                rev_id.clone(),
                NodeType::RevenueEvent,
                format!("Revenue {} {}", currency, gross_amount),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );

            for (recipient, amt) in &allocations {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:rev:{}:{}", rev_id, recipient),
                    edge_type: EdgeType::DistributesRevenueTo,
                    from: rev_id.clone(),
                    to: recipient.clone(),
                    weight_bps: Some(upstream_share_bps),
                    share: if gross_amount > 0 {
                        Some(*amt as f64 / gross_amount as f64)
                    } else {
                        None
                    },
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
            }

            state.revenue_events.push(RevenueEventRecord {
                id: rev_id,
                project_id: ev.subject_id.clone(),
                currency,
                gross_amount,
                upstream_share_bps,
                distributed_amount,
                timestamp: ts,
                allocations,
                tx_hash: ev.tx_hash.clone(),
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::CodeTraceScanCompleted => {
            let scan_id = payload_str(p, "scan_id").unwrap_or_else(|| ev.id.clone());
            state.upsert_node(
                scan_id,
                NodeType::CodeTraceScan,
                format!("CodeTrace Scan ({})", ev.subject_id),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::DerivativeDetected => {
            let source_project_id = payload_str(p, "source_project_id").unwrap_or_default();
            let target_name = payload_str(p, "name").unwrap_or_else(|| ev.subject_id.clone());
            let tier = payload_str(p, "tier").unwrap_or_else(|| "Tier B".to_string());
            let similarity_score = payload_f64(p, "similarity_score").unwrap_or(0.0);
            let matched_files = payload_u32(p, "matched_files").unwrap_or(0);
            let total_files = payload_u32(p, "total_files").unwrap_or(0);

            state.upsert_node(
                ev.subject_id.clone(),
                NodeType::Fork,
                target_name,
                ev.trust_level,
                ts,
                extract_metadata(p),
            );

            if !source_project_id.is_empty() {
                state.upsert_edge(GraphEdge {
                    id: format!("edge:derived:{}:{}", ev.subject_id, source_project_id),
                    edge_type: EdgeType::DerivedFrom,
                    from: ev.subject_id.clone(),
                    to: source_project_id.clone(),
                    weight_bps: Some((similarity_score.clamp(0.0, 1.0) * 10_000.0).round() as u16),
                    share: Some(similarity_score),
                    trust_level: ev.trust_level,
                    created_at: ts,
                    metadata: BTreeMap::new(),
                });
            }

            state.codetrace_findings.push(CodeTraceFinding {
                id: ev.id.clone(),
                source_project_id,
                target_project_id: ev.subject_id.clone(),
                tier,
                similarity_score,
                matched_files,
                total_files,
                detected_at: ts,
                status: "Detected".to_string(),
                evidence_cid: ev.cid.clone(),
                trust_level: ev.trust_level,
            });
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::DerivativeDisputed => {
            let finding_id = payload_str(p, "finding_id").unwrap_or_else(|| ev.subject_id.clone());
            if let Some(f) = state
                .codetrace_findings
                .iter_mut()
                .find(|f| f.id == finding_id || f.target_project_id == ev.subject_id)
            {
                f.status = "Disputed".to_string();
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::DerivativeResolved => {
            let finding_id = payload_str(p, "finding_id").unwrap_or_else(|| ev.subject_id.clone());
            if let Some(f) = state
                .codetrace_findings
                .iter_mut()
                .find(|f| f.id == finding_id || f.target_project_id == ev.subject_id)
            {
                f.status = "Resolved".to_string();
            }
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::AttestationIssued => {
            let att_id = payload_str(p, "attestation_id").unwrap_or_else(|| ev.id.clone());
            state.upsert_node(
                att_id,
                NodeType::Attestation,
                ev.summary.clone(),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::ReleasePublished => {
            let version = payload_str(p, "version").unwrap_or_else(|| "v0.1.0".to_string());
            let rel_id = format!("rel:{}:{}", ev.subject_id, version);
            state.upsert_node(
                rel_id,
                NodeType::Release,
                format!("{} {}", ev.subject_id, version),
                ev.trust_level,
                ts,
                extract_metadata(p),
            );
            state.record_activity(&ev.subject_id, ts);
        }
        EventType::HeartbeatRecorded => {
            if let Some(succ) = state.successions.get_mut(&ev.subject_id) {
                succ.last_heartbeat_ts = ts;
            }
            state.record_activity(&ev.subject_id, ts);
        }
    }
}

fn payload_str(p: &serde_json::Value, key: &str) -> Option<String> {
    p.get(key).and_then(|v| v.as_str()).map(|s| s.to_string())
}

fn payload_u16(p: &serde_json::Value, key: &str) -> Option<u16> {
    p.get(key)
        .and_then(|v| v.as_u64())
        .and_then(|n| u16::try_from(n).ok())
}

fn payload_u32(p: &serde_json::Value, key: &str) -> Option<u32> {
    p.get(key)
        .and_then(|v| v.as_u64())
        .and_then(|n| u32::try_from(n).ok())
}

fn payload_u64(p: &serde_json::Value, key: &str) -> Option<u64> {
    p.get(key).and_then(|v| v.as_u64())
}

fn payload_f64(p: &serde_json::Value, key: &str) -> Option<f64> {
    p.get(key).and_then(|v| v.as_f64())
}

fn payload_str_vec(p: &serde_json::Value, key: &str) -> Vec<String> {
    p.get(key)
        .and_then(|v| v.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|v| v.as_str().map(|s| s.to_string()))
                .collect()
        })
        .unwrap_or_default()
}

fn extract_metadata(p: &serde_json::Value) -> BTreeMap<String, serde_json::Value> {
    let mut map = BTreeMap::new();
    if let Some(obj) = p.as_object() {
        for (k, v) in obj {
            map.insert(k.clone(), v.clone());
        }
    }
    map
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::types::{EventSource, TxStatus};
    use serde_json::json;

    fn make_event(
        id: &str,
        seq: u64,
        timestamp: i64,
        event_type: EventType,
        subject_id: &str,
        payload: serde_json::Value,
    ) -> EventEnvelope {
        EventEnvelope {
            id: id.to_string(),
            seq,
            timestamp,
            event_type,
            source: EventSource::Simulated,
            trust_level: TrustLevel::L3,
            actor_id: "alice".to_string(),
            subject_id: subject_id.to_string(),
            tx_hash: None,
            block_number: None,
            chain_id: None,
            contract_address: None,
            tx_status: TxStatus::Simulated,
            cid: None,
            summary: format!("test event {}", id),
            payload,
        }
    }

    fn sample_events() -> Vec<EventEnvelope> {
        vec![
            make_event(
                "evt-1",
                1,
                1_700_000_000,
                EventType::ProjectRegistered,
                "nova",
                json!({ "name": "Nova" }),
            ),
            make_event(
                "evt-2",
                2,
                1_700_000_100,
                EventType::ContributorAdded,
                "nova",
                json!({
                    "contributor_id": "alice",
                    "contributor_name": "Alice",
                    "weight_bps": 10000,
                    "role": "Lead Maintainer"
                }),
            ),
            make_event(
                "evt-3",
                3,
                1_700_000_500,
                EventType::ForkCreated,
                "novax",
                json!({
                    "name": "NovaX",
                    "parent_id": "nova",
                    "traced_code_share": 0.9
                }),
            ),
        ]
    }

    #[test]
    fn test_fold_events_until_rewinds_and_excludes_later_events() {
        let events = sample_events();
        let early = fold_events_until(&events, Some(1_700_000_100));

        assert_eq!(early.applied_events, 2);
        assert_eq!(early.as_of_ts, Some(1_700_000_100));
        assert!(early.nodes.contains_key("nova"));
        assert!(early.nodes.contains_key("alice"));
        assert!(!early.nodes.contains_key("novax"));
        assert!(!early.edges.contains_key("edge:fork:novax:nova"));
    }

    #[test]
    fn test_diff_states_reports_added_nodes_and_edges_between_timestamps() {
        let events = sample_events();
        let before = fold_events_until(&events, Some(1_700_000_100));
        let after = fold_events_until(&events, Some(1_700_000_500));
        let diff = diff_states(&before, &after);

        assert_ne!(diff.before_root, diff.after_root);
        assert_eq!(diff.added_nodes.len(), 1);
        assert_eq!(diff.added_nodes[0].id, "novax");
        assert!(diff.removed_nodes.is_empty());
        assert_eq!(diff.added_edges.len(), 1);
        assert_eq!(diff.added_edges[0].id, "edge:fork:novax:nova");
        assert_eq!(diff.added_edges[0].edge_type, EdgeType::ForkedFrom);
        assert!(diff.removed_edges.is_empty());
    }

    #[test]
    fn test_state_root_is_deterministic_across_independent_folds() {
        let events = sample_events();
        let mut reversed = events.clone();
        reversed.reverse();

        let fold_a = fold_events_until(&events, None);
        let fold_b = fold_events_until(&reversed, None);

        assert_eq!(fold_a, fold_b);
        assert_eq!(fold_a.state_root(), fold_b.state_root());
        assert_eq!(fold_a.state_root().len(), 64);
    }
}
