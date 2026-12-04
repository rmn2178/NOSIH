use crate::graph::GraphState;
use crate::types::EdgeType;
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, BTreeSet, HashSet};

/// Aggregated direct and inherited attribution credit for a single contributor.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CreditEntry {
    pub contributor_id: String,
    pub contributor_name: String,
    pub direct_weight_bps: u16,
    pub inherited_weight_bps: u16,
    pub effective_score: f64,
    pub normalized_bps: u16,
    pub source_projects: Vec<String>,
}

/// Complete inherited credit report for a target project.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CreditReport {
    pub project_id: String,
    pub ancestors_traversed: Vec<(String, f64)>,
    pub cycle_detected: bool,
    pub entries: Vec<CreditEntry>,
}

/// Individual payout line from basis-point revenue splitting.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SplitAllocation {
    pub recipient_id: String,
    pub weight_bps: u16,
    pub amount: u64,
    pub includes_remainder: bool,
}

/// Exact basis-point revenue split output with documented integer remainder handling.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SplitResult {
    pub gross_amount: u64,
    pub upstream_bps: u16,
    pub distributable_pool: u64,
    pub retained_amount: u64,
    pub remainder_amount: u64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub remainder_recipient: Option<String>,
    pub allocations: Vec<SplitAllocation>,
}

/// Walks the lineage DAG upward from `project_id` with a cycle guard, multiplying
/// ancestor attribution weights by cumulative `traced_code_share`.
pub fn compute_inherited_credit(graph: &GraphState, project_id: &str) -> CreditReport {
    let mut ancestors: BTreeMap<String, f64> = BTreeMap::new();
    let mut path_visited: HashSet<String> = HashSet::new();
    let mut cycle_detected = false;

    path_visited.insert(project_id.to_string());
    walk_ancestors(
        graph,
        project_id,
        1.0,
        &mut path_visited,
        &mut ancestors,
        &mut cycle_detected,
    );

    #[derive(Default)]
    struct Accum {
        name: String,
        direct_bps: u16,
        inherited_score: f64,
        direct_score: f64,
        sources: BTreeSet<String>,
    }

    let mut accums: BTreeMap<String, Accum> = BTreeMap::new();

    // Direct attributions on the target project itself.
    if let Some(direct_list) = graph.attributions.get(project_id) {
        for entry in direct_list {
            let slot = accums
                .entry(entry.contributor_id.clone())
                .or_insert_with(|| Accum {
                    name: entry.contributor_name.clone(),
                    ..Accum::default()
                });
            slot.name = entry.contributor_name.clone();
            slot.direct_bps = slot.direct_bps.saturating_add(entry.weight_bps);
            slot.direct_score += entry.weight_bps as f64 / 10_000.0;
            slot.sources.insert(project_id.to_string());
        }
    }

    // Inherited attributions from all traversed ancestors weighted by traced_code_share.
    for (ancestor_id, share_multiplier) in &ancestors {
        if let Some(anc_list) = graph.attributions.get(ancestor_id) {
            for entry in anc_list {
                let weighted = (entry.weight_bps as f64 / 10_000.0) * (*share_multiplier);
                let slot = accums
                    .entry(entry.contributor_id.clone())
                    .or_insert_with(|| Accum {
                        name: entry.contributor_name.clone(),
                        ..Accum::default()
                    });
                if slot.name.is_empty() {
                    slot.name = entry.contributor_name.clone();
                }
                slot.inherited_score += weighted;
                slot.sources.insert(ancestor_id.clone());
            }
        }
    }

    let total_effective: f64 = accums
        .values()
        .map(|a| a.direct_score + a.inherited_score)
        .sum();

    let mut entries: Vec<CreditEntry> = accums
        .into_iter()
        .map(|(contributor_id, a)| {
            let effective_score = a.direct_score + a.inherited_score;
            let inherited_weight_bps = (a.inherited_score * 10_000.0).round().clamp(0.0, 10_000.0) as u16;
            let normalized_bps = if total_effective > 0.0 {
                ((effective_score / total_effective) * 10_000.0).floor() as u16
            } else {
                0
            };
            CreditEntry {
                contributor_id,
                contributor_name: a.name,
                direct_weight_bps: a.direct_bps,
                inherited_weight_bps,
                effective_score,
                normalized_bps,
                source_projects: a.sources.into_iter().collect(),
            }
        })
        .collect();

    // Sort deterministically by effective_score descending, then contributor_id ascending.
    entries.sort_by(|a, b| {
        b.effective_score
            .total_cmp(&a.effective_score)
            .then_with(|| a.contributor_id.cmp(&b.contributor_id))
    });

    // Distribute rounding remainder on normalized_bps so non-empty sets sum to exactly 10,000 bps.
    if total_effective > 0.0 && !entries.is_empty() {
        let current_sum: u32 = entries.iter().map(|e| e.normalized_bps as u32).sum();
        if current_sum < 10_000 {
            let diff = (10_000 - current_sum) as u16;
            entries[0].normalized_bps = entries[0].normalized_bps.saturating_add(diff);
        }
    }

    let ancestors_traversed: Vec<(String, f64)> = ancestors.into_iter().collect();

    CreditReport {
        project_id: project_id.to_string(),
        ancestors_traversed,
        cycle_detected,
        entries,
    }
}

fn walk_ancestors(
    graph: &GraphState,
    current_id: &str,
    cumulative_share: f64,
    path_visited: &mut HashSet<String>,
    ancestors: &mut BTreeMap<String, f64>,
    cycle_detected: &mut bool,
) {
    for edge in graph.edges.values() {
        if edge.from != current_id {
            continue;
        }
        if !matches!(
            edge.edge_type,
            EdgeType::ForkedFrom | EdgeType::DerivedFrom | EdgeType::VendorsComponent
        ) {
            continue;
        }

        let parent_id = &edge.to;
        if path_visited.contains(parent_id) {
            *cycle_detected = true;
            continue;
        }

        let traced_code_share = edge
            .share
            .or_else(|| edge.weight_bps.map(|b| b as f64 / 10_000.0))
            .unwrap_or(1.0)
            .clamp(0.0, 1.0);

        let next_share = (cumulative_share * traced_code_share).clamp(0.0, 1.0);
        if next_share <= 0.0 {
            continue;
        }

        ancestors
            .entry(parent_id.clone())
            .and_modify(|prev| *prev = (*prev + next_share).min(1.0))
            .or_insert(next_share);

        path_visited.insert(parent_id.clone());
        walk_ancestors(
            graph,
            parent_id,
            next_share,
            path_visited,
            ancestors,
            cycle_detected,
        );
        path_visited.remove(parent_id);
    }
}

/// Splits `amount` using exact basis-point integer arithmetic.
///
/// The upstream pool is `floor(amount * bps / 10_000)`. Each contributor receives
/// `floor(pool * weight / sum(weights))`. Any indivisible integer remainder from
/// floor division is assigned to the primary maintainer (the first entry in `weights`).
pub fn split_revenue_bps(amount: u64, bps: u16, weights: &[(String, u16)]) -> SplitResult {
    let clamped_bps = bps.min(10_000);
    let distributable_pool = ((amount as u128 * clamped_bps as u128) / 10_000u128) as u64;
    let retained_amount = amount.saturating_sub(distributable_pool);

    let total_weight: u128 = weights.iter().map(|(_, w)| *w as u128).sum();
    if weights.is_empty() || total_weight == 0 || distributable_pool == 0 {
        return SplitResult {
            gross_amount: amount,
            upstream_bps: clamped_bps,
            distributable_pool,
            retained_amount,
            remainder_amount: 0,
            remainder_recipient: None,
            allocations: weights
                .iter()
                .map(|(id, w)| SplitAllocation {
                    recipient_id: id.clone(),
                    weight_bps: *w,
                    amount: 0,
                    includes_remainder: false,
                })
                .collect(),
        };
    }

    let mut allocations: Vec<SplitAllocation> = Vec::with_capacity(weights.len());
    let mut allocated_sum: u64 = 0;

    for (recipient_id, weight) in weights {
        let share_amt = ((distributable_pool as u128 * (*weight as u128)) / total_weight) as u64;
        allocated_sum = allocated_sum.saturating_add(share_amt);
        allocations.push(SplitAllocation {
            recipient_id: recipient_id.clone(),
            weight_bps: *weight,
            amount: share_amt,
            includes_remainder: false,
        });
    }

    let remainder_amount = distributable_pool.saturating_sub(allocated_sum);
    let remainder_recipient = if remainder_amount > 0 {
        if let Some(first) = allocations.first_mut() {
            first.amount = first.amount.saturating_add(remainder_amount);
            first.includes_remainder = true;
            Some(first.recipient_id.clone())
        } else {
            None
        }
    } else {
        None
    };

    SplitResult {
        gross_amount: amount,
        upstream_bps: clamped_bps,
        distributable_pool,
        retained_amount,
        remainder_amount,
        remainder_recipient,
        allocations,
    }
}
