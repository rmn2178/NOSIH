//! Strongly typed NOSIH configuration model with automatic secret redaction and required-field validation.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

/// Masked representation of a single environment variable for safe UI display.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct MaskedEnvVar {
    pub key: String,
    pub category: String,
    pub is_set: bool,
    pub is_secret: bool,
    pub masked_value: String,
}

/// Group 1: EVM RPC, deployer credentials, and 9 NOSIH smart contract addresses.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct BlockchainConfig {
    pub rpc_url: Option<String>,
    pub chain_id: Option<u64>,
    pub deployer_address: Option<String>,
    pub deployer_private_key: Option<String>,
    pub contract_project_registry: Option<String>,
    pub contract_lineage_graph: Option<String>,
    pub contract_attribution_ledger: Option<String>,
    pub contract_revenue_splitter: Option<String>,
    pub contract_succession_vault: Option<String>,
    pub contract_agreement_escrow: Option<String>,
    pub contract_attestation_hub: Option<String>,
    pub contract_codetrace_oracle: Option<String>,
    pub contract_governance_timelock: Option<String>,
}

impl BlockchainConfig {
    /// Returns all 9 NOSIH smart contract slots as `(env_key, display_name, address)`.
    pub fn contract_entries(&self) -> Vec<(&'static str, &'static str, Option<&str>)> {
        vec![
            (
                "CONTRACT_PROJECT_REGISTRY",
                "ProjectRegistry",
                self.contract_project_registry.as_deref(),
            ),
            (
                "CONTRACT_LINEAGE_GRAPH",
                "LineageGraph",
                self.contract_lineage_graph.as_deref(),
            ),
            (
                "CONTRACT_ATTRIBUTION_LEDGER",
                "AttributionLedger",
                self.contract_attribution_ledger.as_deref(),
            ),
            (
                "CONTRACT_REVENUE_SPLITTER",
                "RevenueSplitter",
                self.contract_revenue_splitter.as_deref(),
            ),
            (
                "CONTRACT_SUCCESSION_VAULT",
                "SuccessionVault",
                self.contract_succession_vault.as_deref(),
            ),
            (
                "CONTRACT_AGREEMENT_ESCROW",
                "AgreementEscrow",
                self.contract_agreement_escrow.as_deref(),
            ),
            (
                "CONTRACT_ATTESTATION_HUB",
                "AttestationHub",
                self.contract_attestation_hub.as_deref(),
            ),
            (
                "CONTRACT_CODETRACE_ORACLE",
                "CodeTraceOracle",
                self.contract_codetrace_oracle.as_deref(),
            ),
            (
                "CONTRACT_GOVERNANCE_TIMELOCK",
                "GovernanceTimelock",
                self.contract_governance_timelock.as_deref(),
            ),
        ]
    }
}

/// Group 2: IPFS Kubo API, Pinata JWT, and gateway configuration.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct IpfsConfig {
    pub api_url: Option<String>,
    pub pinata_jwt: Option<String>,
    pub gateway_url: Option<String>,
}

/// Group 3: Database connection URL and local cache storage directory.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DatabaseConfig {
    pub database_url: Option<String>,
    pub local_cache_path: String,
}

impl Default for DatabaseConfig {
    fn default() -> Self {
        Self {
            database_url: None,
            local_cache_path: "./.nosih-data/cache".to_string(),
        }
    }
}

/// Group 4: GitHub PAT, GitHub App ID, webhook secret, and PEM private key.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct GitHubConfig {
    pub pat: Option<String>,
    pub app_id: Option<String>,
    pub webhook_secret: Option<String>,
    pub private_key_pem: Option<String>,
}

/// Group 5: CodeTrace engine worker concurrency and local cache directory.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CodeTraceConfig {
    pub workers: usize,
    pub cache_dir: String,
    pub min_similarity: f64,
}

impl Default for CodeTraceConfig {
    fn default() -> Self {
        Self {
            workers: 4,
            cache_dir: "./.nosih-data/codetrace".to_string(),
            min_similarity: 0.35,
        }
    }
}

/// Group 6: Optional Discord webhook and SMTP notification channels.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct NotificationsConfig {
    pub discord_webhook_url: Option<String>,
    pub smtp_host: Option<String>,
    pub smtp_port: Option<u16>,
    pub smtp_user: Option<String>,
    pub smtp_pass: Option<String>,
    pub smtp_from: Option<String>,
}

/// Group 7: Application server bind settings, demo mode toggle, and encryption master key.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppConfig {
    pub bind_host: String,
    pub bind_port: u16,
    pub demo_mode: bool,
    pub encryption_master_key: Option<String>,
    pub log_level: String,
}

impl Default for AppConfig {
    fn default() -> Self {
        Self {
            bind_host: "127.0.0.1".to_string(),
            bind_port: 8787,
            demo_mode: true,
            encryption_master_key: None,
            log_level: "info".to_string(),
        }
    }
}

/// Unified NOSIH runtime configuration across all 7 subsystem groups.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct NosihConfig {
    pub blockchain: BlockchainConfig,
    pub ipfs: IpfsConfig,
    pub database: DatabaseConfig,
    pub github: GitHubConfig,
    pub codetrace: CodeTraceConfig,
    pub notifications: NotificationsConfig,
    pub app: AppConfig,
}

impl NosihConfig {
    /// Builds a typed `NosihConfig` from a parsed key-value environment map.
    pub fn from_map(map: &BTreeMap<String, String>) -> Self {
        let get = |k: &str| -> Option<String> {
            map.get(k)
                .map(|v| v.trim().to_string())
                .filter(|v| !v.is_empty())
        };
        let get_any = |keys: &[&str]| -> Option<String> {
            for k in keys {
                if let Some(v) = get(k) {
                    return Some(v);
                }
            }
            None
        };

        let blockchain = BlockchainConfig {
            rpc_url: get_any(&["EVM_RPC_URL", "RPC_URL"]),
            chain_id: get_any(&["EVM_CHAIN_ID", "CHAIN_ID"]).and_then(|v| v.parse::<u64>().ok()),
            deployer_address: get("DEPLOYER_ADDRESS"),
            deployer_private_key: get("DEPLOYER_PRIVATE_KEY"),
            contract_project_registry: get_any(&[
                "CONTRACT_PROJECT_REGISTRY",
                "PROJECT_REGISTRY_ADDRESS",
            ]),
            contract_lineage_graph: get_any(&[
                "CONTRACT_LINEAGE_GRAPH",
                "CONTRACT_EXPORT_ANCHOR",
                "EXPORT_ANCHOR_ADDRESS",
                "LINEAGE_GRAPH_ADDRESS",
            ]),
            contract_attribution_ledger: get_any(&[
                "CONTRACT_ATTRIBUTION_LEDGER",
                "CONTRACT_ATTRIBUTION_REGISTRY",
                "ATTRIBUTION_REGISTRY_ADDRESS",
            ]),
            contract_revenue_splitter: get_any(&[
                "CONTRACT_REVENUE_SPLITTER",
                "CONTRACT_PAYOUT_DISTRIBUTOR",
                "PAYOUT_DISTRIBUTOR_ADDRESS",
                "REVENUE_SPLITTER_ADDRESS",
            ]),
            contract_succession_vault: get_any(&[
                "CONTRACT_SUCCESSION_VAULT",
                "CONTRACT_SUCCESSION_MANAGER",
                "SUCCESSION_MANAGER_ADDRESS",
            ]),
            contract_agreement_escrow: get_any(&[
                "CONTRACT_AGREEMENT_ESCROW",
                "CONTRACT_AGREEMENT_MANAGER",
                "AGREEMENT_MANAGER_ADDRESS",
            ]),
            contract_attestation_hub: get_any(&[
                "CONTRACT_ATTESTATION_HUB",
                "CONTRACT_REVENUE_VAULT",
                "REVENUE_VAULT_ADDRESS",
                "ATTESTATION_HUB_ADDRESS",
            ]),
            contract_codetrace_oracle: get_any(&[
                "CONTRACT_CODETRACE_ORACLE",
                "CONTRACT_REUSE_CLAIMS",
                "REUSE_CLAIMS_ADDRESS",
                "CODETRACE_ORACLE_ADDRESS",
            ]),
            contract_governance_timelock: get_any(&[
                "CONTRACT_GOVERNANCE_TIMELOCK",
                "CONTRACT_MOCK_TINR",
                "MOCK_TINR_ADDRESS",
                "GOVERNANCE_TIMELOCK_ADDRESS",
            ]),
        };

        let ipfs = IpfsConfig {
            api_url: get("IPFS_API_URL"),
            pinata_jwt: get("PINATA_JWT"),
            gateway_url: get("IPFS_GATEWAY_URL"),
        };

        let database = DatabaseConfig {
            database_url: get("DATABASE_URL"),
            local_cache_path: get("LOCAL_CACHE_PATH")
                .unwrap_or_else(|| "./.nosih-data/cache".to_string()),
        };

        let github = GitHubConfig {
            pat: get_any(&["GITHUB_PAT", "GITHUB_TOKEN"]),
            app_id: get("GITHUB_APP_ID"),
            webhook_secret: get("GITHUB_WEBHOOK_SECRET"),
            private_key_pem: get("GITHUB_APP_PRIVATE_KEY"),
        };

        let codetrace = CodeTraceConfig {
            workers: get("CODETRACE_WORKERS")
                .and_then(|v| v.parse::<usize>().ok())
                .filter(|&w| w > 0)
                .unwrap_or(4),
            cache_dir: get("CODETRACE_CACHE_DIR")
                .unwrap_or_else(|| "./.nosih-data/codetrace".to_string()),
            min_similarity: get("CODETRACE_MIN_SIMILARITY")
                .and_then(|v| v.parse::<f64>().ok())
                .filter(|s| s.is_finite())
                .map(|s| s.clamp(0.05, 1.0))
                .unwrap_or(0.35),
        };

        let notifications = NotificationsConfig {
            discord_webhook_url: get("DISCORD_WEBHOOK_URL"),
            smtp_host: get("SMTP_HOST"),
            smtp_port: get("SMTP_PORT").and_then(|v| v.parse::<u16>().ok()),
            smtp_user: get("SMTP_USER"),
            smtp_pass: get("SMTP_PASS"),
            smtp_from: get("SMTP_FROM"),
        };

        let demo_mode = get("NOSIH_DEMO_MODE")
            .map(|v| matches!(v.to_ascii_lowercase().as_str(), "1" | "true" | "yes" | "on"))
            .unwrap_or(true);

        let app = AppConfig {
            bind_host: get("NOSIH_HOST").unwrap_or_else(|| "127.0.0.1".to_string()),
            bind_port: get("NOSIH_PORT")
                .and_then(|v| v.parse::<u16>().ok())
                .unwrap_or(8787),
            demo_mode,
            encryption_master_key: get("ENCRYPTION_MASTER_KEY"),
            log_level: get("RUST_LOG").unwrap_or_else(|| "info".to_string()),
        };

        Self {
            blockchain,
            ipfs,
            database,
            github,
            codetrace,
            notifications,
            app,
        }
    }

    /// Returns a UI-safe summary of all configuration variables with secrets masked.
    pub fn masked_summary(&self) -> Vec<MaskedEnvVar> {
        let mut out = Vec::new();

        let push = |out: &mut Vec<MaskedEnvVar>,
                    key: &str,
                    category: &str,
                    val: Option<String>,
                    is_secret: bool| {
            let is_set = val.as_ref().map(|s| !s.is_empty()).unwrap_or(false);
            let masked_value = match val {
                Some(v) if !v.is_empty() => {
                    if is_secret {
                        mask_secret(&v)
                    } else {
                        v
                    }
                }
                _ => "(unset)".to_string(),
            };
            out.push(MaskedEnvVar {
                key: key.to_string(),
                category: category.to_string(),
                is_set,
                is_secret,
                masked_value,
            });
        };

        // 1. Blockchain
        push(&mut out, "EVM_RPC_URL", "Blockchain", self.blockchain.rpc_url.clone(), false);
        push(
            &mut out,
            "EVM_CHAIN_ID",
            "Blockchain",
            self.blockchain.chain_id.map(|c| c.to_string()),
            false,
        );
        push(
            &mut out,
            "DEPLOYER_ADDRESS",
            "Blockchain",
            self.blockchain.deployer_address.clone(),
            false,
        );
        push(
            &mut out,
            "DEPLOYER_PRIVATE_KEY",
            "Blockchain",
            self.blockchain.deployer_private_key.clone(),
            true,
        );
        for (env_key, _, addr) in self.blockchain.contract_entries() {
            push(
                &mut out,
                env_key,
                "Blockchain",
                addr.map(|s| s.to_string()),
                false,
            );
        }

        // 2. IPFS
        push(&mut out, "IPFS_API_URL", "IPFS", self.ipfs.api_url.clone(), false);
        push(&mut out, "PINATA_JWT", "IPFS", self.ipfs.pinata_jwt.clone(), true);
        push(&mut out, "IPFS_GATEWAY_URL", "IPFS", self.ipfs.gateway_url.clone(), false);

        // 3. Database / Storage
        push(
            &mut out,
            "DATABASE_URL",
            "Storage",
            self.database.database_url.clone(),
            true,
        );
        push(
            &mut out,
            "LOCAL_CACHE_PATH",
            "Storage",
            Some(self.database.local_cache_path.clone()),
            false,
        );

        // 4. GitHub
        push(&mut out, "GITHUB_PAT", "GitHub", self.github.pat.clone(), true);
        push(&mut out, "GITHUB_APP_ID", "GitHub", self.github.app_id.clone(), false);
        push(
            &mut out,
            "GITHUB_WEBHOOK_SECRET",
            "GitHub",
            self.github.webhook_secret.clone(),
            true,
        );
        push(
            &mut out,
            "GITHUB_APP_PRIVATE_KEY",
            "GitHub",
            self.github.private_key_pem.clone(),
            true,
        );

        // 5. CodeTrace
        push(
            &mut out,
            "CODETRACE_WORKERS",
            "CodeTrace",
            Some(self.codetrace.workers.to_string()),
            false,
        );
        push(
            &mut out,
            "CODETRACE_CACHE_DIR",
            "CodeTrace",
            Some(self.codetrace.cache_dir.clone()),
            false,
        );
        push(
            &mut out,
            "CODETRACE_MIN_SIMILARITY",
            "CodeTrace",
            Some(format!("{:.2}", self.codetrace.min_similarity)),
            false,
        );

        // 6. Notifications
        push(
            &mut out,
            "DISCORD_WEBHOOK_URL",
            "Notifications",
            self.notifications.discord_webhook_url.clone(),
            true,
        );
        push(
            &mut out,
            "SMTP_HOST",
            "Notifications",
            self.notifications.smtp_host.clone(),
            false,
        );
        push(
            &mut out,
            "SMTP_PORT",
            "Notifications",
            self.notifications.smtp_port.map(|p| p.to_string()),
            false,
        );
        push(
            &mut out,
            "SMTP_USER",
            "Notifications",
            self.notifications.smtp_user.clone(),
            false,
        );
        push(
            &mut out,
            "SMTP_PASS",
            "Notifications",
            self.notifications.smtp_pass.clone(),
            true,
        );
        push(
            &mut out,
            "SMTP_FROM",
            "Notifications",
            self.notifications.smtp_from.clone(),
            false,
        );

        // 7. App / Demo
        push(
            &mut out,
            "NOSIH_HOST",
            "App",
            Some(self.app.bind_host.clone()),
            false,
        );
        push(
            &mut out,
            "NOSIH_PORT",
            "App",
            Some(self.app.bind_port.to_string()),
            false,
        );
        push(
            &mut out,
            "NOSIH_DEMO_MODE",
            "App",
            Some(self.app.demo_mode.to_string()),
            false,
        );
        push(
            &mut out,
            "ENCRYPTION_MASTER_KEY",
            "App",
            self.app.encryption_master_key.clone(),
            true,
        );
        push(
            &mut out,
            "RUST_LOG",
            "App",
            Some(self.app.log_level.clone()),
            false,
        );

        out
    }

    /// Returns keys that are required for live (non-demo) operation but currently missing.
    pub fn required_missing(&self) -> Vec<String> {
        if self.app.demo_mode {
            return Vec::new();
        }

        let mut missing = Vec::new();
        if self.blockchain.rpc_url.is_none() {
            missing.push("EVM_RPC_URL".to_string());
        }
        if self.ipfs.pinata_jwt.is_none() && self.ipfs.api_url.is_none() {
            missing.push("PINATA_JWT or IPFS_API_URL".to_string());
        }
        if self.github.pat.is_none() && self.github.app_id.is_none() {
            missing.push("GITHUB_PAT or GITHUB_APP_ID".to_string());
        }
        missing
    }
}

/// Masks a secret string while preserving recognizable prefix/suffix hints (e.g., `0x12...9a`, `ghp_...4f`).
pub fn mask_secret(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.starts_with("-----BEGIN ") {
        return "-----BEGIN ...----- (PEM masked)".to_string();
    }
    let chars: Vec<char> = trimmed.chars().collect();
    if chars.len() <= 6 {
        return "****".to_string();
    }
    let prefix: String = chars.iter().take(4).collect();
    let suffix: String = chars[chars.len().saturating_sub(2)..].iter().collect();
    format!("{}...{}", prefix, suffix)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_from_map_accepts_deploy_nosih_address_aliases() {
        let mut map = BTreeMap::new();
        map.insert("MOCK_TINR_ADDRESS".into(), "0x0000000000000000000000000000000000000001".into());
        map.insert("PROJECT_REGISTRY_ADDRESS".into(), "0x0000000000000000000000000000000000000002".into());
        map.insert("ATTRIBUTION_REGISTRY_ADDRESS".into(), "0x0000000000000000000000000000000000000003".into());
        map.insert("REUSE_CLAIMS_ADDRESS".into(), "0x0000000000000000000000000000000000000004".into());
        map.insert("AGREEMENT_MANAGER_ADDRESS".into(), "0x0000000000000000000000000000000000000005".into());
        map.insert("REVENUE_VAULT_ADDRESS".into(), "0x0000000000000000000000000000000000000006".into());
        map.insert("PAYOUT_DISTRIBUTOR_ADDRESS".into(), "0x0000000000000000000000000000000000000007".into());
        map.insert("SUCCESSION_MANAGER_ADDRESS".into(), "0x0000000000000000000000000000000000000008".into());
        map.insert("EXPORT_ANCHOR_ADDRESS".into(), "0x0000000000000000000000000000000000000009".into());

        let cfg = NosihConfig::from_map(&map);
        let bound = cfg
            .blockchain
            .contract_entries()
            .into_iter()
            .filter(|(_, _, addr)| addr.is_some())
            .count();
        assert_eq!(bound, 9);
    }
}
