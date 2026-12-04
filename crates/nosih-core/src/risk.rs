//! Bus-factor, single-maintainer concentration, and succession readiness risk radar.

use crate::graph::GraphState;
use crate::types::{EdgeType, NodeType};
use serde::{Deserialize, Serialize};
use std::collections::{HashSet, VecDeque};

/// Qualitative risk tier derived from the composite continuity risk score.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RiskLevel {
    Low,
    Medium,
    High,
    Critical,
}

/// Continuity and bus-factor risk breakdown for a single project or fork.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProjectRiskScore {
    pub project_id: String,
    pub project_name: String,
    pub maintainer_count: usize,
    pub has_succession_policy: bool,
    pub descendant_count: usize,
    pub days_since_activity: f64,
    pub single_maintainer_factor: f64,
    pub no_policy_factor: f64,
    pub descendant_impact_factor: f64,
    pub silence_ratio_factor: f64,
    pub risk_score: f64,
    pub risk_level: RiskLevel,
}

/// Computes continuity risk scores for all projects and forks in `graph`.
///
/// Formula:
/// `Risk = 0.35 * singleMaintainer + 0.25 * noPolicy + 0.20 * descendantImpact + 0.20 * silenceRatio`
pub fn compute_risk_radar(graph: &GraphState) -> Vec<ProjectRiskScore> {
    let project_nodes: Vec<(&String, &crate::types::GraphNode)> = graph
        .nodes
        .iter()
        .filter(|(_, n)| matches!(n.node_type, NodeType::Project | NodeType::Fork))
        .collect();

    if project_nodes.is_empty() {
        return Vec::new();
    }

    let reference_ts = graph
        .as_of_ts
        .or_else(|| graph.last_activity_by_project.values().copied().max())
        .unwrap_or(0);

    let descendant_counts: Vec<usize> = project_nodes
        .iter()
        .map(|(id, _)| count_descendants(graph, id))
        .collect();

    let max_descendants = descendant_counts.iter().copied().max().unwrap_or(0);

    let mut scores: Vec<ProjectRiskScore> = project_nodes
        .into_iter()
        .zip(descendant_counts)
        .map(|((project_id, node), descendant_count)| {
            let maintainer_count = count_maintainers(graph, project_id);
            let single_maintainer_factor = if maintainer_count <= 1 { 1.0 } else { 0.0 };

            let policy = graph.successions.get(project_id);
            let has_succession_policy = policy
                .map(|p| p.status.eq_ignore_ascii_case("Active") && !p.designated_successors.is_empty())
                .unwrap_or(false);
            let no_policy_factor = if has_succession_policy { 0.0 } else { 1.0 };

            let descendant_impact_factor = if max_descendants == 0 || descendant_count == 0 {
                0.0
            } else {
                (descendant_count as f64 / max_descendants as f64).clamp(0.0, 1.0)
            };

            let threshold_days = policy
                .map(|p| p.inactivity_threshold_days.max(1) as f64)
                .unwrap_or(90.0);

            let last_ts = graph
                .last_activity_by_project
                .get(project_id)
                .copied()
                .unwrap_or(node.updated_at);
            let elapsed_secs = reference_ts.saturating_sub(last_ts).max(0) as f64;
            let days_since_activity = elapsed_secs / 86_400.0;
            let silence_ratio_factor = (days_since_activity / threshold_days).clamp(0.0, 1.0);

            let risk_score = (0.35 * single_maintainer_factor
                + 0.25 * no_policy_factor
                + 0.20 * descendant_impact_factor
                + 0.20 * silence_ratio_factor)
                .clamp(0.0, 1.0);

            let risk_level = if risk_score >= 0.75 {
                RiskLevel::Critical
            } else if risk_score >= 0.50 {
                RiskLevel::High
            } else if risk_score >= 0.25 {
                RiskLevel::Medium
            } else {
                RiskLevel::Low
            };

            ProjectRiskScore {
                project_id: project_id.clone(),
                project_name: node.label.clone(),
                maintainer_count,
                has_succession_policy,
                descendant_count,
                days_since_activity,
                single_maintainer_factor,
                no_policy_factor,
                descendant_impact_factor,
                silence_ratio_factor,
                risk_score,
                risk_level,
            }
        })
        .collect();

    scores.sort_by(|a, b| {
        b.risk_score
            .total_cmp(&a.risk_score)
            .then_with(|| a.project_id.cmp(&b.project_id))
    });

    scores
}

fn count_maintainers(graph: &GraphState, project_id: &str) -> usize {
    let mut maintainers: HashSet<String> = HashSet::new();

    for edge in graph.edges.values() {
        if edge.edge_type == EdgeType::Maintains && edge.to == project_id {
            maintainers.insert(edge.from.clone());
        }
    }

    if let Some(attrs) = graph.attributions.get(project_id) {
        for a in attrs {
            if a.role.eq_ignore_ascii_case("maintainer")
                || a.role.eq_ignore_ascii_case("lead_maintainer")
            {
                maintainers.insert(a.contributor_id.clone());
            }
        }
    }

    maintainers.len()
}

fn count_descendants(graph: &GraphState, root_id: &str) -> usize {
    let mut visited: HashSet<String> = HashSet::new();
    let mut queue: VecDeque<String> = VecDeque::new();
    visited.insert(root_id.to_string());
    queue.push_back(root_id.to_string());

    while let Some(current) = queue.pop_front() {
        for edge in graph.edges.values() {
            if edge.to == current
                && matches!(
                    edge.edge_type,
                    EdgeType::ForkedFrom | EdgeType::DerivedFrom | EdgeType::VendorsComponent
                )
                && visited.insert(edge.from.clone())
            {
                queue.push_back(edge.from.clone());
            }
        }
    }

    visited.len().saturating_sub(1)
}
