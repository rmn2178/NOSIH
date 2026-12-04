//! PS-BLK-03 Transaction Archaeology snapshot modeling, counterfactual dependency simulation, and evidence reports.

use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};

/// Explicit provenance classification required by PS-BLK-03 (Transaction Archaeology).
/// Prevents presenting inferred connections as verified on-chain facts.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ProvenanceLabel {
    /// Directly confirmed from EVM blockchain transaction logs/transfers.
    OnChainVerified,
    /// Confirmed via a reliable public source (GitHub profile/commits, NPM/Cargo manifest).
    SourceVerified,
    /// Logically connected or estimated from timing/context, not directly confirmed.
    Inferred,
}

impl ProvenanceLabel {
    pub fn display_label(self) -> &'static str {
        match self {
            ProvenanceLabel::OnChainVerified => "On-chain verified",
            ProvenanceLabel::SourceVerified => "Source verified",
            ProvenanceLabel::Inferred => "Inferred",
        }
    }
}

/// Tracks promised vs. executed grant funding to expose discrepancies.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GrantRecord {
    pub id: String,
    pub funder_name: String,
    pub funder_wallet: String,
    pub recipient_project: String,
    pub treasury_wallet: String,
    pub promised_amount_inr: u64,
    pub executed_amount_inr: u64,
    pub discrepancy_inr: u64,
    pub provenance: ProvenanceLabel,
    pub tx_hash: Option<String>,
    pub status: String,
    pub note: String,
}

/// Directed money or attribution flow edge connecting wallets, contributors, and projects.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct MoneyFlowEdge {
    pub id: String,
    pub from_label: String,
    pub from_wallet: String,
    pub to_label: String,
    pub to_wallet: String,
    pub amount_inr: u64,
    pub category: String,
    pub provenance: ProvenanceLabel,
    pub tx_hash: Option<String>,
    pub evidence_note: String,
}

/// Software dependency node combining GitHub/NPM/Cargo activity with funding signals.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct DependencyNode {
    pub id: String,
    pub package_name: String,
    pub ecosystem: String,
    pub role: String,
    pub maintainers_count: u32,
    pub days_since_release: u32,
    pub dependent_projects_count: u32,
    pub annual_funding_inr: u64,
    pub criticality_score: f64,
    pub underfunded_critical: bool,
    pub provenance: ProvenanceLabel,
}

/// Counterfactual maintenance-risk simulation result (explicitly labeled as simulated).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CounterfactualSimulationResult {
    pub dependency_id: String,
    pub package_name: String,
    pub current_availability_pct: u8,
    pub simulated_risk_score: f64,
    pub risk_band: String,
    pub affected_projects: Vec<String>,
    pub affected_project_count: u32,
    pub estimated_replacement_cost_inr: u64,
    pub estimated_migration_weeks: u32,
    pub caveat: String,
    pub impact_factors: Vec<String>,
}

/// Complete Transaction Archaeology dataset returned by `/api/archaeology/overview`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ArchaeologySnapshot {
    pub project_name: String,
    pub total_promised_inr: u64,
    pub total_executed_inr: u64,
    pub funding_gap_inr: u64,
    pub developer_payouts_inr: u64,
    pub other_expenses_inr: u64,
    pub underfunded_critical_count: usize,
    pub grants: Vec<GrantRecord>,
    pub flows: Vec<MoneyFlowEdge>,
    pub dependencies: Vec<DependencyNode>,
}

/// Builds a realistic, evidence-labeled Transaction Archaeology snapshot for the Nova / Project X ecosystem.
pub fn seed_archaeology_snapshot() -> ArchaeologySnapshot {
    let grants = vec![
        GrantRecord {
            id: "grt-001".to_string(),
            funder_name: "Open Infrastructure Foundation".to_string(),
            funder_wallet: "0xF0nd...1001".to_string(),
            recipient_project: "Nova Protocol (Project X)".to_string(),
            treasury_wallet: "0x7rea...5000".to_string(),
            promised_amount_inr: 5_000_000,
            executed_amount_inr: 4_200_000,
            discrepancy_inr: 800_000,
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x8a1f4c90b2e1d3f4a5c6e7b890123456789abcdef0123456789abcdef0011223".to_string()),
            status: "Partial Execution (84%)".to_string(),
            note: "₹50L announced in Q1 grant blog; ₹42L confirmed on-chain across 2 tranches; ₹8L milestone pending.".to_string(),
        },
        GrantRecord {
            id: "grt-002".to_string(),
            funder_name: "Ecosystem Retroactive Pool".to_string(),
            funder_wallet: "0xRe7r...2002".to_string(),
            recipient_project: "Nova Protocol (Project X)".to_string(),
            treasury_wallet: "0x7rea...5000".to_string(),
            promised_amount_inr: 2_000_000,
            executed_amount_inr: 2_000_000,
            discrepancy_inr: 0,
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x4b7e2d11a9c0f8e7d6c5b4a39281706f5e4d3c2b1a0987654321fedcba987654".to_string()),
            status: "Fully Executed (100%)".to_string(),
            note: "Community donation matching round settled directly to project multisig.".to_string(),
        },
        GrantRecord {
            id: "grt-003".to_string(),
            funder_name: "Nova Core Treasury Allocation".to_string(),
            funder_wallet: "0x7rea...5000".to_string(),
            recipient_project: "NovaX & Core Maintenance".to_string(),
            treasury_wallet: "0x7rea...5000".to_string(),
            promised_amount_inr: 1_000_000,
            executed_amount_inr: 1_000_000,
            discrepancy_inr: 0,
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x9c3d1e5f7a8b9c0d1e2f3a4b5c6d7e8f90123456789abcdef01234567890abcd".to_string()),
            status: "Executed (100%)".to_string(),
            note: "₹6L routed to contributor wallets; ₹4L allocated to RPC/IPFS infrastructure & audits.".to_string(),
        },
    ];

    let flows = vec![
        MoneyFlowEdge {
            id: "flw-01".to_string(),
            from_label: "Open Infrastructure Foundation".to_string(),
            from_wallet: "0xF0nd...1001".to_string(),
            to_label: "Nova Treasury Multisig".to_string(),
            to_wallet: "0x7rea...5000".to_string(),
            amount_inr: 4_200_000,
            category: "Grant Transfer".to_string(),
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x8a1f...1223".to_string()),
            evidence_note: "ERC-20 transfer confirmed on-chain at block #4,812,910.".to_string(),
        },
        MoneyFlowEdge {
            id: "flw-02".to_string(),
            from_label: "Nova Treasury Multisig".to_string(),
            from_wallet: "0x7rea...5000".to_string(),
            to_label: "Alice (Lead Maintainer)".to_string(),
            to_wallet: "0xA11c...e001".to_string(),
            amount_inr: 2_600_000,
            category: "Contributor Payout".to_string(),
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x31ab...9e10".to_string()),
            evidence_note: "Wallet transfer confirmed on-chain; GitHub handle @alice bound via signed attestation.".to_string(),
        },
        MoneyFlowEdge {
            id: "flw-03".to_string(),
            from_label: "Nova Treasury Multisig".to_string(),
            from_wallet: "0x7rea...5000".to_string(),
            to_label: "Dev A (Core Engineer)".to_string(),
            to_wallet: "0xDeva...0002".to_string(),
            amount_inr: 1_800_000,
            category: "Contributor Payout".to_string(),
            provenance: ProvenanceLabel::OnChainVerified,
            tx_hash: Some("0x77cd...4402".to_string()),
            evidence_note: "Direct multisig disbursement confirmed on-chain.".to_string(),
        },
        MoneyFlowEdge {
            id: "flw-04".to_string(),
            from_label: "Dev A (Core Engineer)".to_string(),
            from_wallet: "0xDeva...0002".to_string(),
            to_label: "GitHub: nova-core PR #142–#189".to_string(),
            to_wallet: "github.com/nova-org/nova".to_string(),
            amount_inr: 1_800_000,
            category: "Work Attribution Link".to_string(),
            provenance: ProvenanceLabel::Inferred,
            tx_hash: None,
            evidence_note: "Inferred: 47 merged commits occurred during the same 90-day grant window; payment memo did not cite PR IDs.".to_string(),
        },
        MoneyFlowEdge {
            id: "flw-05".to_string(),
            from_label: "Nova Treasury Multisig".to_string(),
            from_wallet: "0x7rea...5000".to_string(),
            to_label: "Infra, Security Audits & Ops".to_string(),
            to_wallet: "0x0p5e...9900".to_string(),
            amount_inr: 2_800_000,
            category: "Operational Expense".to_string(),
            provenance: ProvenanceLabel::SourceVerified,
            tx_hash: Some("0x55ef...8811".to_string()),
            evidence_note: "Invoice CID pinned on IPFS and cross-referenced in public quarterly transparency report.".to_string(),
        },
    ];

    let dependencies = vec![
        DependencyNode {
            id: "dep-keccak-tiny".to_string(),
            package_name: "keccak-tiny-wasm".to_string(),
            ecosystem: "npm".to_string(),
            role: "Low-level Keccak-256 & EIP-712 hashing".to_string(),
            maintainers_count: 1,
            days_since_release: 214,
            dependent_projects_count: 418,
            annual_funding_inr: 0,
            criticality_score: 0.94,
            underfunded_critical: true,
            provenance: ProvenanceLabel::SourceVerified,
        },
        DependencyNode {
            id: "dep-abi-codec".to_string(),
            package_name: "evm-abi-fastcodec".to_string(),
            ecosystem: "npm / cargo".to_string(),
            role: "Zero-copy EVM ABI decoder for indexer & wallets".to_string(),
            maintainers_count: 1,
            days_since_release: 162,
            dependent_projects_count: 276,
            annual_funding_inr: 45_000,
            criticality_score: 0.88,
            underfunded_critical: true,
            provenance: ProvenanceLabel::SourceVerified,
        },
        DependencyNode {
            id: "dep-ethers".to_string(),
            package_name: "ethers-provider-core".to_string(),
            ecosystem: "npm".to_string(),
            role: "JSON-RPC provider & transaction signing".to_string(),
            maintainers_count: 7,
            days_since_release: 19,
            dependent_projects_count: 1_920,
            annual_funding_inr: 3_500_000,
            criticality_score: 0.91,
            underfunded_critical: false,
            provenance: ProvenanceLabel::SourceVerified,
        },
        DependencyNode {
            id: "dep-merkle-rs".to_string(),
            package_name: "sorted-merkle-proof".to_string(),
            ecosystem: "cargo".to_string(),
            role: "Merkle tree verification for OpenFund payouts".to_string(),
            maintainers_count: 2,
            days_since_release: 64,
            dependent_projects_count: 95,
            annual_funding_inr: 420_000,
            criticality_score: 0.72,
            underfunded_critical: false,
            provenance: ProvenanceLabel::SourceVerified,
        },
        DependencyNode {
            id: "dep-graph-layout".to_string(),
            package_name: "dag-layered-layout".to_string(),
            ecosystem: "npm".to_string(),
            role: "Topological DAG coordinate solver".to_string(),
            maintainers_count: 3,
            days_since_release: 41,
            dependent_projects_count: 154,
            annual_funding_inr: 310_000,
            criticality_score: 0.58,
            underfunded_critical: false,
            provenance: ProvenanceLabel::Inferred,
        },
    ];

    let total_promised_inr: u64 = grants.iter().map(|g| g.promised_amount_inr).sum();
    let total_executed_inr: u64 = grants.iter().map(|g| g.executed_amount_inr).sum();
    let funding_gap_inr = total_promised_inr.saturating_sub(total_executed_inr);
    let developer_payouts_inr: u64 = flows
        .iter()
        .filter(|f| f.category == "Contributor Payout")
        .map(|f| f.amount_inr)
        .sum();
    let other_expenses_inr: u64 = flows
        .iter()
        .filter(|f| f.category == "Operational Expense")
        .map(|f| f.amount_inr)
        .sum();
    let underfunded_critical_count = dependencies
        .iter()
        .filter(|d| d.underfunded_critical)
        .count();

    ArchaeologySnapshot {
        project_name: "Nova Protocol (Project X)".to_string(),
        total_promised_inr,
        total_executed_inr,
        funding_gap_inr,
        developer_payouts_inr,
        other_expenses_inr,
        underfunded_critical_count,
        grants,
        flows,
        dependencies,
    }
}

/// Runs a deterministic counterfactual maintenance-risk simulation for a chosen dependency.
pub fn simulate_counterfactual(
    snapshot: &ArchaeologySnapshot,
    dependency_id: &str,
) -> CounterfactualSimulationResult {
    let dep = snapshot
        .dependencies
        .iter()
        .find(|d| d.id.eq_ignore_ascii_case(dependency_id))
        .unwrap_or(&snapshot.dependencies[0]);

    let bus_factor_penalty = if dep.maintainers_count <= 1 {
        0.38
    } else if dep.maintainers_count == 2 {
        0.20
    } else {
        0.08
    };
    let staleness_penalty = ((dep.days_since_release as f64) / 365.0).min(1.0) * 0.25;
    let funding_penalty = if dep.annual_funding_inr == 0 {
        0.25
    } else if dep.annual_funding_inr < 100_000 {
        0.16
    } else {
        0.04
    };
    let scale_penalty = ((dep.dependent_projects_count as f64) / 500.0).min(1.0) * 0.12;

    let risk_score = (bus_factor_penalty + staleness_penalty + funding_penalty + scale_penalty)
        .clamp(0.05, 0.99);

    let risk_band = if risk_score >= 0.75 {
        "CRITICAL".to_string()
    } else if risk_score >= 0.45 {
        "ELEVATED".to_string()
    } else {
        "MODERATE".to_string()
    };

    let estimated_migration_weeks = if dep.criticality_score >= 0.85 {
        10
    } else if dep.criticality_score >= 0.70 {
        6
    } else {
        3
    };
    let estimated_replacement_cost_inr =
        (estimated_migration_weeks as u64) * 185_000 + (dep.dependent_projects_count as u64) * 1_500;

    let affected_projects = vec![
        "Nova Protocol (Root)".to_string(),
        "NovaX Commercial Fork".to_string(),
        "NovaY Independent Fork".to_string(),
        "NovaZ Enterprise SDK".to_string(),
    ];

    let impact_factors = vec![
        format!(
            "Single-maintainer exposure: {} active maintainer(s) for {} downstream projects.",
            dep.maintainers_count, dep.dependent_projects_count
        ),
        format!(
            "Funding gap: ₹{} recorded annual maintenance funding vs. {:.0}% criticality score.",
            dep.annual_funding_inr,
            dep.criticality_score * 100.0
        ),
        format!(
            "Release cadence: {} days since last tagged release ({}).",
            dep.days_since_release, dep.ecosystem
        ),
        format!(
            "Counterfactual effect: Unpatched CVEs or breaking runtime upgrades would stall {} dependent packages and require ~{} weeks of emergency migration.",
            dep.dependent_projects_count, estimated_migration_weeks
        ),
    ];

    CounterfactualSimulationResult {
        dependency_id: dep.id.clone(),
        package_name: dep.package_name.clone(),
        current_availability_pct: 100,
        simulated_risk_score: (risk_score * 1000.0).round() / 1000.0,
        risk_band,
        affected_projects,
        affected_project_count: dep.dependent_projects_count,
        estimated_replacement_cost_inr,
        estimated_migration_weeks,
        caveat: "Simulated counterfactual risk — not a prediction. Derived from dependency graph topology, maintainer count, release age, and public funding evidence.".to_string(),
        impact_factors,
    }
}

/// Generates a provenance-labeled Markdown evidence report and its SHA-256 hash.
pub fn build_evidence_report_md(snapshot: &ArchaeologySnapshot) -> (String, String) {
    let mut md = String::new();
    md.push_str("# Nosih Transaction Archaeology — Evidence Report (PS-BLK-03)\n\n");
    md.push_str(&format!("**Subject Ecosystem:** {}\n\n", snapshot.project_name));
    md.push_str("## 1. Promised vs. Executed Funding Summary\n\n");
    md.push_str(&format!(
        "- **Total Promised Grants:** ₹{}\n- **Total Executed On-Chain:** ₹{}\n- **Unexecuted / Pending Gap:** ₹{}\n- **Traced Contributor Payouts:** ₹{}\n- **Operational / Audit Expenses:** ₹{}\n- **Underfunded Critical Dependencies Flagged:** {}\n\n",
        snapshot.total_promised_inr,
        snapshot.total_executed_inr,
        snapshot.funding_gap_inr,
        snapshot.developer_payouts_inr,
        snapshot.other_expenses_inr,
        snapshot.underfunded_critical_count
    ));

    md.push_str("## 2. Grant Execution Ledger\n\n");
    md.push_str("| Grant ID | Funder | Promised (₹) | Executed (₹) | Gap (₹) | Provenance | Status |\n");
    md.push_str("| --- | --- | ---: | ---: | ---: | --- | --- |\n");
    for g in &snapshot.grants {
        md.push_str(&format!(
            "| {} | {} | {} | {} | {} | {} | {} |\n",
            g.id,
            g.funder_name,
            g.promised_amount_inr,
            g.executed_amount_inr,
            g.discrepancy_inr,
            g.provenance.display_label(),
            g.status
        ));
    }

    md.push_str("\n## 3. Traced Money & Work Flows (With Provenance Labels)\n\n");
    md.push_str("| Flow | From | To | Amount (₹) | Category | Provenance | Evidence |\n");
    md.push_str("| --- | --- | --- | ---: | --- | --- | --- |\n");
    for f in &snapshot.flows {
        md.push_str(&format!(
            "| {} | {} | {} | {} | {} | **{}** | {} |\n",
            f.id,
            f.from_label,
            f.to_label,
            f.amount_inr,
            f.category,
            f.provenance.display_label(),
            f.evidence_note
        ));
    }

    md.push_str("\n## 4. Software Dependencies & Funding Gaps\n\n");
    md.push_str("| Package | Ecosystem | Maintainers | Days Silent | Dependents | Annual Funding (₹) | Critical Underfunded? | Provenance |\n");
    md.push_str("| --- | --- | ---: | ---: | ---: | ---: | --- | --- |\n");
    for d in &snapshot.dependencies {
        md.push_str(&format!(
            "| `{}` | {} | {} | {} | {} | {} | {} | {} |\n",
            d.package_name,
            d.ecosystem,
            d.maintainers_count,
            d.days_since_release,
            d.dependent_projects_count,
            d.annual_funding_inr,
            if d.underfunded_critical { "YES (FLAGGED)" } else { "No" },
            d.provenance.display_label()
        ));
    }

    md.push_str("\n---\n*Provenance Notice: `On-chain verified` edges are confirmed from EVM transfers; `Source verified` edges come from public GitHub/registry records; `Inferred` edges represent logical correlations and are not cryptographic proof of payment purpose.*\n");

    let mut hasher = Sha256::new();
    hasher.update(md.as_bytes());
    let sha256 = hex::encode(hasher.finalize());
    (md, sha256)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_archaeology_seed_and_counterfactual() {
        let snap = seed_archaeology_snapshot();
        assert_eq!(snap.total_promised_inr, 8_000_000);
        assert_eq!(snap.total_executed_inr, 7_200_000);
        assert_eq!(snap.funding_gap_inr, 800_000);
        assert_eq!(snap.underfunded_critical_count, 2);

        let sim = simulate_counterfactual(&snap, "dep-keccak-tiny");
        assert_eq!(sim.risk_band, "CRITICAL");
        assert!(sim.simulated_risk_score >= 0.75);

        let (md, hash) = build_evidence_report_md(&snap);
        assert!(md.contains("On-chain verified"));
        assert!(md.contains("Inferred"));
        assert_eq!(hash.len(), 64);
    }
}
