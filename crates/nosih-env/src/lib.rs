//! Paste-All `.env` configuration parser, secret masking, live subsystem probes, and ChaCha20-Poly1305 vault.

pub mod checker;
pub mod config;
pub mod parser;
pub mod vault;

pub use checker::{run_all_checks, CheckStatus, ServiceCheckResult, SystemCheckReport};
pub use config::{
    AppConfig, BlockchainConfig, CodeTraceConfig, DatabaseConfig, GitHubConfig, IpfsConfig,
    MaskedEnvVar, NosihConfig, NotificationsConfig,
};
pub use parser::{parse_env_blob, ParseDiagnostic, ParseSeverity, ParsedEnv};
pub use vault::{
    default_vault_dir, default_vault_path, load_encrypted_vault, save_encrypted_vault, VaultError,
};
