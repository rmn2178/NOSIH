//! `nosih-export` — `.nosihbundle` ZIP archive generator and offline cryptographic verifier.

pub mod bundler;
pub mod verifier;

pub use bundler::{build_lineage_bundle, compute_bundle_root_hash, sha256_hex, BundleManifest};
pub use verifier::{verify_bundle_bytes, FileVerification, VerificationReport};
