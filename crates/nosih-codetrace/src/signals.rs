//! Signal extraction, Noisy-OR confidence aggregation, and Tier A-F classification.

use serde::{Deserialize, Serialize};
use std::collections::HashSet;

/// Classification tier for CodeTrace reuse findings (Tier A = highest confidence, Tier F = cleared).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ReuseTier {
    #[serde(rename = "A")]
    A,
    #[serde(rename = "B")]
    B,
    #[serde(rename = "C")]
    C,
    #[serde(rename = "D")]
    D,
    #[serde(rename = "E")]
    E,
    #[serde(rename = "F")]
    F,
}

impl ReuseTier {
    pub fn as_str(&self) -> &'static str {
        match self {
            ReuseTier::A => "Tier A",
            ReuseTier::B => "Tier B",
            ReuseTier::C => "Tier C",
            ReuseTier::D => "Tier D",
            ReuseTier::E => "Tier E",
            ReuseTier::F => "Tier F",
        }
    }

    pub fn label(&self) -> &'static str {
        match self {
            ReuseTier::A => "Direct / Exact Lineage",
            ReuseTier::B => "High-Confidence Stripped Copy",
            ReuseTier::C => "Vendored / Partial Module Reuse",
            ReuseTier::D => "Moderate Structural Overlap",
            ReuseTier::E => "Weak / Incidental Overlap",
            ReuseTier::F => "Cleared (No Meaningful Reuse)",
        }
    }
}

/// Individual weighted signal contributing to Noisy-OR confidence.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TraceSignal {
    pub name: String,
    pub weight: f64,
    pub score: f64,
    pub detail: String,
}

/// Compute Noisy-OR confidence: `1.0 - prod_i (1.0 - w_i * s_i)`.
pub fn noisy_or_confidence(signals: &[TraceSignal]) -> f64 {
    let mut complement = 1.0_f64;
    for sig in signals {
        let w = sig.weight.clamp(0.0, 1.0);
        let s = sig.score.clamp(0.0, 1.0);
        complement *= 1.0 - (w * s);
    }
    (1.0 - complement).clamp(0.0, 1.0)
}

/// Classify a finding into Tiers A through F based on Noisy-OR confidence,
/// weighted containment, exact file matches, and vendored paths.
pub fn classify_tier(
    confidence: f64,
    weighted_containment: f64,
    exact_file_matches: usize,
    shared_commits: usize,
    vendored_paths: &[String],
) -> ReuseTier {
    if confidence >= 0.90 && (shared_commits > 0 || exact_file_matches >= 10) {
        ReuseTier::A
    } else if confidence >= 0.72 || weighted_containment >= 0.50 {
        ReuseTier::B
    } else if !vendored_paths.is_empty() || confidence >= 0.52 || weighted_containment >= 0.25 {
        ReuseTier::C
    } else if confidence >= 0.30 || weighted_containment >= 0.12 {
        ReuseTier::D
    } else if confidence >= 0.15 {
        ReuseTier::E
    } else {
        ReuseTier::F
    }
}

/// Extract distinctive textual markers (SPDX headers, copyright notices, crate/package names,
/// protocol constants, and author handles) from source content.
pub fn extract_textual_markers(source: &str) -> Vec<String> {
    let mut found = HashSet::new();
    let lower = source.to_lowercase();

    for line in source.lines() {
        let trimmed = line.trim();
        let trimmed_lower = trimmed.to_lowercase();

        if trimmed_lower.contains("spdx-license-identifier")
            || trimmed_lower.contains("copyright")
            || trimmed_lower.contains("nosih")
            || trimmed_lower.contains("openfund")
            || trimmed_lower.contains("nova_core")
            || trimmed_lower.contains("nova-core")
            || trimmed_lower.contains("nova protocol")
        {
            let compact: String = trimmed.chars().take(96).collect();
            found.insert(compact);
        }
    }

    if lower.contains("winnow") && lower.contains("k_gram") {
        found.insert("marker:winnow_k_gram".to_string());
    }
    if lower.contains("lineage_graph") || lower.contains("attribution_split") {
        found.insert("marker:lineage_attribution_schema".to_string());
    }

    let mut out: Vec<String> = found.into_iter().collect();
    out.sort();
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_noisy_or_formula() {
        let signals = vec![
            TraceSignal {
                name: "winnow_containment".into(),
                weight: 0.85,
                score: 0.62,
                detail: "62% weighted containment".into(),
            },
            TraceSignal {
                name: "structural_functions".into(),
                weight: 0.70,
                score: 0.60,
                detail: "118 matched functions".into(),
            },
        ];
        let conf = noisy_or_confidence(&signals);
        let expected = 1.0 - (1.0 - 0.85 * 0.62) * (1.0 - 0.70 * 0.60);
        assert!((conf - expected).abs() < 1e-9);
        assert_eq!(classify_tier(conf, 0.62, 12, 0, &[]), ReuseTier::B);
    }
}
