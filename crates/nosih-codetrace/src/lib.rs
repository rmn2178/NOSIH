//! `nosih-codetrace` — MOSS-style Winnowing, identifier normalization,
//! IDF rarity weighting, Noisy-OR confidence, and Tier A–F repository scanner.

pub mod normalizer;
pub mod scanner;
pub mod signals;
pub mod winnow;

pub use scanner::{scan_repository, scan_repository_sync, CodeTraceFinding, WinnowParams};
pub use signals::{classify_tier, noisy_or_confidence, ReuseTier, TraceSignal};
pub use winnow::{
    compute_idf_weights, weighted_containment, winnow_default, winnow_tokens, Fingerprint,
    DEFAULT_K, DEFAULT_W,
};
