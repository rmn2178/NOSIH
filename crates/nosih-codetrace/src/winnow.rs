//! Real MOSS-style Winnowing fingerprinting (Schleimer, Wilkerson, Aiken 2003).
//!
//! Default parameters: `k = 12` (k-gram length), `w = 10` (window size),
//! with rightmost-minimum tie-breaking to guarantee robust document fingerprinting.

use std::collections::{HashMap, HashSet};

/// Default k-gram length for MOSS Winnowing.
pub const DEFAULT_K: usize = 12;

/// Default window size for MOSS Winnowing.
pub const DEFAULT_W: usize = 10;

/// A selected Winnowing fingerprint: `(hash_value, position_index)`.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub struct Fingerprint {
    pub hash: u64,
    pub position: usize,
}

/// Deterministic 64-bit FNV-1a hash over a slice of normalized tokens.
fn hash_kgram(tokens: &[String]) -> u64 {
    let mut h: u64 = 0xcbf29ce484222325;
    for tok in tokens {
        for &b in tok.as_bytes() {
            h ^= b as u64;
            h = h.wrapping_mul(0x100000001b3);
        }
        // Delimiter byte between tokens
        h ^= 0x1f;
        h = h.wrapping_mul(0x100000001b3);
    }
    h
}

/// Compute MOSS Winnowing fingerprints over a token slice with `k` and `w`.
///
/// Uses rightmost-minimum tie-breaking: if multiple k-grams in a window share
/// the minimum hash value, the rightmost index is selected.
pub fn winnow_tokens(tokens: &[String], k: usize, w: usize) -> Vec<Fingerprint> {
    if tokens.is_empty() || k == 0 || w == 0 {
        return Vec::new();
    }

    if tokens.len() < k {
        return vec![Fingerprint {
            hash: hash_kgram(tokens),
            position: 0,
        }];
    }

    let hashes: Vec<u64> = tokens.windows(k).map(hash_kgram).collect();
    if hashes.len() <= w {
        // Single window: pick rightmost minimum
        let mut min_idx = 0;
        let mut min_val = hashes[0];
        for (idx, &val) in hashes.iter().enumerate().skip(1) {
            if val <= min_val {
                min_val = val;
                min_idx = idx;
            }
        }
        return vec![Fingerprint {
            hash: min_val,
            position: min_idx,
        }];
    }

    let mut selected = Vec::new();
    let mut last_selected_idx: Option<usize> = None;

    for win_start in 0..=(hashes.len() - w) {
        let win_end = win_start + w;
        let mut min_idx = win_start;
        let mut min_val = hashes[win_start];

        // Rightmost-minimum tie-breaking (`<=`)
        for (idx, &val) in hashes.iter().enumerate().take(win_end).skip(win_start + 1) {
            if val <= min_val {
                min_val = val;
                min_idx = idx;
            }
        }

        if last_selected_idx != Some(min_idx) {
            selected.push(Fingerprint {
                hash: min_val,
                position: min_idx,
            });
            last_selected_idx = Some(min_idx);
        }
    }

    selected
}

/// Convenience wrapper using NOSIH standard parameters (`k = 12, w = 10`).
pub fn winnow_default(tokens: &[String]) -> Vec<Fingerprint> {
    winnow_tokens(tokens, DEFAULT_K, DEFAULT_W)
}

/// Compute Inverse Document Frequency (IDF) rarity weights across a corpus of fingerprint sets.
///
/// `idf(h) = ln((N + 1) / (df(h) + 1)) + 1.0`
pub fn compute_idf_weights(corpus_sets: &[HashSet<u64>]) -> HashMap<u64, f64> {
    let n = corpus_sets.len() as f64;
    let mut df: HashMap<u64, usize> = HashMap::new();

    for set in corpus_sets {
        for &h in set {
            *df.entry(h).or_insert(0) += 1;
        }
    }

    df.into_iter()
        .map(|(h, count)| {
            let weight = ((n + 1.0) / (count as f64 + 1.0)).ln() + 1.0;
            (h, weight)
        })
        .collect()
}

/// Compute IDF-weighted containment of `reference` fingerprints inside `target` fingerprints.
///
/// Returns a value in `[0.0, 1.0]`.
pub fn weighted_containment(
    target_hashes: &HashSet<u64>,
    reference_hashes: &HashSet<u64>,
    idf_weights: &HashMap<u64, f64>,
) -> f64 {
    if reference_hashes.is_empty() || target_hashes.is_empty() {
        return 0.0;
    }

    let mut matched_weight = 0.0;
    let mut total_ref_weight = 0.0;

    for &h in reference_hashes {
        let w = *idf_weights.get(&h).unwrap_or(&1.0);
        total_ref_weight += w;
        if target_hashes.contains(&h) {
            matched_weight += w;
        }
    }

    if total_ref_weight <= 0.0 {
        0.0
    } else {
        (matched_weight / total_ref_weight).clamp(0.0, 1.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::normalizer::normalize_tokens;

    #[test]
    fn test_winnowing_rightmost_tie_breaking_and_containment() {
        let src = r#"
            pub fn compute_inherited_credit(depth: u32, weight: f64, revenue: u64) -> f64 {
                let mut total = 0.0;
                for i in 0..depth {
                    let decay = 0.5_f64.powi(i as i32);
                    total += (revenue as f64) * weight * decay;
                }
                if total < 0.0 { return 0.0; }
                return total;
            }
        "#;
        let renamed = r#"
            pub fn calc_lineage_payout(levels: u32, share: f64, rev: u64) -> f64 {
                let mut acc = 0.0;
                for k in 0..levels {
                    let factor = 0.5_f64.powi(k as i32);
                    acc += (rev as f64) * share * factor;
                }
                if acc < 0.0 { return 0.0; }
                return acc;
            }
        "#;

        let t1 = normalize_tokens(src);
        let t2 = normalize_tokens(renamed);
        let f1: HashSet<u64> = winnow_default(&t1).into_iter().map(|f| f.hash).collect();
        let f2: HashSet<u64> = winnow_default(&t2).into_iter().map(|f| f.hash).collect();
        assert!(!f1.is_empty());

        let idf = compute_idf_weights(&[f1.clone(), f2.clone()]);
        let containment = weighted_containment(&f2, &f1, &idf);
        assert!((containment - 1.0).abs() < 1e-9);
    }
}
