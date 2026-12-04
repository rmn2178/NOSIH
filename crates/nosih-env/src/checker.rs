//! Concurrent live health probes for EVM RPC, deployed contracts, IPFS, GitHub, storage, and notifications.

use crate::config::NosihConfig;
use chrono::Utc;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::fs;
use std::path::Path;
use std::time::{Duration, Instant};
use url::Url;

/// Outcome status of an individual live environment probe.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum CheckStatus {
    Pass,
    Degraded,
    Fail,
    Skipped,
}

/// Structured result for a single service or configuration probe.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ServiceCheckResult {
    pub id: String,
    pub name: String,
    pub category: String,
    pub status: CheckStatus,
    pub latency_ms: u64,
    pub summary: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub diagnostic: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub fix_hint: Option<String>,
}

/// Aggregated report returned by `run_all_checks`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SystemCheckReport {
    pub checked_at: String,
    pub demo_mode: bool,
    pub ready_for_signin: bool,
    pub pass_count: usize,
    pub degraded_count: usize,
    pub fail_count: usize,
    pub skipped_count: usize,
    pub checks: Vec<ServiceCheckResult>,
}

/// Live-probes all 7 NOSIH environment subsystems with 5-second timeouts.
pub async fn run_all_checks(cfg: &NosihConfig) -> SystemCheckReport {
    let client = Client::builder()
        .timeout(Duration::from_secs(5))
        .user_agent("nosih-app")
        .build()
        .unwrap_or_else(|_| Client::new());

    let mut checks = Vec::new();

    // 1. EVM RPC
    let rpc_check = check_evm_rpc(&client, cfg).await;
    let rpc_ok = rpc_check.status == CheckStatus::Pass;
    checks.push(rpc_check);

    // 2. Smart Contracts (9 contracts)
    let contract_checks = check_smart_contracts(&client, cfg, rpc_ok).await;
    checks.extend(contract_checks);

    // 3. IPFS / Pinata
    checks.push(check_ipfs(&client, cfg).await);

    // 4. GitHub API
    checks.push(check_github(&client, cfg).await);

    // 5. Storage / Cache
    checks.push(check_storage_cache(cfg).await);

    // 6. CodeTrace Engine
    checks.push(check_codetrace_engine(cfg));

    // 7. Notifications
    checks.push(check_notifications(cfg));

    let pass_count = checks.iter().filter(|c| c.status == CheckStatus::Pass).count();
    let degraded_count = checks
        .iter()
        .filter(|c| c.status == CheckStatus::Degraded)
        .count();
    let fail_count = checks.iter().filter(|c| c.status == CheckStatus::Fail).count();
    let skipped_count = checks
        .iter()
        .filter(|c| c.status == CheckStatus::Skipped)
        .count();

    let core_failed = checks.iter().any(|c| {
        matches!(
            c.id.as_str(),
            "evm_rpc" | "storage_cache" | "codetrace_engine"
        ) && c.status == CheckStatus::Fail
    });

    let ready_for_signin = cfg.app.demo_mode || !core_failed;

    SystemCheckReport {
        checked_at: Utc::now().to_rfc3339(),
        demo_mode: cfg.app.demo_mode,
        ready_for_signin,
        pass_count,
        degraded_count,
        fail_count,
        skipped_count,
        checks,
    }
}

async fn check_evm_rpc(client: &Client, cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();
    let Some(rpc_url) = cfg.blockchain.rpc_url.as_deref() else {
        return ServiceCheckResult {
            id: "evm_rpc".to_string(),
            name: "EVM RPC Endpoint".to_string(),
            category: "Blockchain".to_string(),
            status: if cfg.app.demo_mode {
                CheckStatus::Skipped
            } else {
                CheckStatus::Fail
            },
            latency_ms: 0,
            summary: "EVM_RPC_URL is not configured".to_string(),
            diagnostic: None,
            fix_hint: Some(
                "Set EVM_RPC_URL to an HTTPS JSON-RPC endpoint (or enable NOSIH_DEMO_MODE=true)."
                    .to_string(),
            ),
        };
    };

    let chain_res = json_rpc_call(client, rpc_url, "eth_chainId", json!([])).await;
    let block_res = json_rpc_call(client, rpc_url, "eth_blockNumber", json!([])).await;

    match (chain_res, block_res) {
        (Ok(chain_hex), Ok(block_hex)) => {
            let chain_id = parse_hex_u64(&chain_hex);
            let block_num = parse_hex_u64(&block_hex);
            let mut details = format!(
                "Connected (chain_id={}, block={})",
                chain_id
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| chain_hex.clone()),
                block_num
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| block_hex.clone())
            );

            if let Some(addr) = cfg.blockchain.deployer_address.as_deref() {
                if let Ok(bal_hex) =
                    json_rpc_call(client, rpc_url, "eth_getBalance", json!([addr, "latest"])).await
                {
                    details.push_str(&format!(", deployer_balance={}", bal_hex));
                }
            }

            let chain_mismatch = match (cfg.blockchain.chain_id, chain_id) {
                (Some(expected), Some(actual)) if expected != actual => Some((expected, actual)),
                _ => None,
            };

            if let Some((expected, actual)) = chain_mismatch {
                ServiceCheckResult {
                    id: "evm_rpc".to_string(),
                    name: "EVM RPC Endpoint".to_string(),
                    category: "Blockchain".to_string(),
                    status: CheckStatus::Degraded,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!(
                        "RPC reachable, but chain ID mismatch (expected {}, got {})",
                        expected, actual
                    ),
                    diagnostic: Some(details),
                    fix_hint: Some("Update EVM_CHAIN_ID or switch EVM_RPC_URL to match.".to_string()),
                }
            } else {
                ServiceCheckResult {
                    id: "evm_rpc".to_string(),
                    name: "EVM RPC Endpoint".to_string(),
                    category: "Blockchain".to_string(),
                    status: CheckStatus::Pass,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: details,
                    diagnostic: None,
                    fix_hint: None,
                }
            }
        }
        (Err(e), _) | (_, Err(e)) => ServiceCheckResult {
            id: "evm_rpc".to_string(),
            name: "EVM RPC Endpoint".to_string(),
            category: "Blockchain".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "Failed to query EVM JSON-RPC endpoint".to_string(),
            diagnostic: Some(e),
            fix_hint: Some(
                "Verify EVM_RPC_URL reachability, API key quota, and HTTPS TLS certificate."
                    .to_string(),
            ),
        },
    }
}

async fn check_smart_contracts(
    client: &Client,
    cfg: &NosihConfig,
    rpc_ok: bool,
) -> Vec<ServiceCheckResult> {
    let entries = cfg.blockchain.contract_entries();
    let rpc_url = cfg.blockchain.rpc_url.as_deref();
    let mut indexed_results: Vec<(usize, ServiceCheckResult)> = Vec::with_capacity(entries.len());
    let mut join_set: tokio::task::JoinSet<(usize, ServiceCheckResult)> =
        tokio::task::JoinSet::new();

    for (idx, (env_key, display_name, addr_opt)) in entries.into_iter().enumerate() {
        let id = format!("contract_{}", display_name.to_ascii_lowercase());
        let Some(addr) = addr_opt else {
            indexed_results.push((
                idx,
                ServiceCheckResult {
                    id,
                    name: format!("Contract: {}", display_name),
                    category: "Smart Contracts".to_string(),
                    status: CheckStatus::Skipped,
                    latency_ms: 0,
                    summary: format!("{} is unset", env_key),
                    diagnostic: None,
                    fix_hint: Some(format!("Set {} to the deployed contract address.", env_key)),
                },
            ));
            continue;
        };

        if !is_hex_address(addr) {
            indexed_results.push((
                idx,
                ServiceCheckResult {
                    id,
                    name: format!("Contract: {}", display_name),
                    category: "Smart Contracts".to_string(),
                    status: CheckStatus::Fail,
                    latency_ms: 0,
                    summary: format!("Invalid EVM address syntax for {}", env_key),
                    diagnostic: Some(format!("Value `{}` is not a 42-char 0x hex address", addr)),
                    fix_hint: Some(format!(
                        "Provide a valid 0x-prefixed 20-byte hex address for {}.",
                        env_key
                    )),
                },
            ));
            continue;
        }

        if !rpc_ok || rpc_url.is_none() {
            indexed_results.push((
                idx,
                ServiceCheckResult {
                    id,
                    name: format!("Contract: {}", display_name),
                    category: "Smart Contracts".to_string(),
                    status: CheckStatus::Skipped,
                    latency_ms: 0,
                    summary: "Skipped bytecode check because EVM RPC is unavailable".to_string(),
                    diagnostic: None,
                    fix_hint: Some(
                        "Resolve EVM RPC connectivity to verify deployed bytecode.".to_string(),
                    ),
                },
            ));
            continue;
        }

        let client_cloned = client.clone();
        let url_owned = rpc_url.unwrap_or_default().to_string();
        let addr_owned = addr.to_string();

        join_set.spawn(async move {
            let start = Instant::now();
            let result = match json_rpc_call(
                &client_cloned,
                &url_owned,
                "eth_getCode",
                json!([addr_owned, "latest"]),
            )
            .await
            {
                Ok(code_hex) => {
                    let trimmed = code_hex.trim();
                    let hex_body = trimmed
                        .strip_prefix("0x")
                        .or_else(|| trimmed.strip_prefix("0X"))
                        .unwrap_or(trimmed);
                    let has_code = !hex_body.is_empty() && hex_body.bytes().any(|b| b != b'0');
                    if has_code {
                        let byte_len = hex_body.len() / 2;
                        ServiceCheckResult {
                            id,
                            name: format!("Contract: {}", display_name),
                            category: "Smart Contracts".to_string(),
                            status: CheckStatus::Pass,
                            latency_ms: start.elapsed().as_millis() as u64,
                            summary: format!("Deployed bytecode verified ({} bytes)", byte_len),
                            diagnostic: None,
                            fix_hint: None,
                        }
                    } else {
                        ServiceCheckResult {
                            id,
                            name: format!("Contract: {}", display_name),
                            category: "Smart Contracts".to_string(),
                            status: CheckStatus::Degraded,
                            latency_ms: start.elapsed().as_millis() as u64,
                            summary: "Address has no deployed bytecode (EOA or undeployed)"
                                .to_string(),
                            diagnostic: Some(format!("eth_getCode returned `{}`", trimmed)),
                            fix_hint: Some(format!(
                                "Deploy {} to the configured chain and update {}.",
                                display_name, env_key
                            )),
                        }
                    }
                }
                Err(e) => ServiceCheckResult {
                    id,
                    name: format!("Contract: {}", display_name),
                    category: "Smart Contracts".to_string(),
                    status: CheckStatus::Fail,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!("eth_getCode failed for {}", display_name),
                    diagnostic: Some(e),
                    fix_hint: Some("Check RPC rate limits and contract address.".to_string()),
                },
            };
            (idx, result)
        });
    }

    while let Some(joined) = join_set.join_next().await {
        if let Ok(item) = joined {
            indexed_results.push(item);
        }
    }

    indexed_results.sort_by_key(|(idx, _)| *idx);
    indexed_results.into_iter().map(|(_, res)| res).collect()
}

async fn check_ipfs(client: &Client, cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();

    if let Some(jwt) = cfg.ipfs.pinata_jwt.as_deref() {
        let resp = client
            .get("https://api.pinata.cloud/data/testAuthentication")
            .header("Authorization", format!("Bearer {}", jwt))
            .send()
            .await;

        return match resp {
            Ok(r) if r.status().is_success() => ServiceCheckResult {
                id: "ipfs_pinata".to_string(),
                name: "IPFS / Pinata".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Pass,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: "Pinata JWT authentication verified".to_string(),
                diagnostic: None,
                fix_hint: None,
            },
            Ok(r) => ServiceCheckResult {
                id: "ipfs_pinata".to_string(),
                name: "IPFS / Pinata".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: format!("Pinata authentication failed (HTTP {})", r.status()),
                diagnostic: None,
                fix_hint: Some("Regenerate PINATA_JWT with pinning permissions.".to_string()),
            },
            Err(e) => ServiceCheckResult {
                id: "ipfs_pinata".to_string(),
                name: "IPFS / Pinata".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: "Could not reach Pinata API".to_string(),
                diagnostic: Some(e.to_string()),
                fix_hint: Some("Verify outbound HTTPS access to api.pinata.cloud.".to_string()),
            },
        };
    }

    if let Some(api_url) = cfg.ipfs.api_url.as_deref() {
        let endpoint = format!("{}/api/v0/id", api_url.trim_end_matches('/'));
        let resp = client.post(&endpoint).send().await;

        return match resp {
            Ok(r) if r.status().is_success() => ServiceCheckResult {
                id: "ipfs_kubo".to_string(),
                name: "IPFS / Kubo".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Pass,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: "Kubo IPFS daemon responded to /api/v0/id".to_string(),
                diagnostic: None,
                fix_hint: None,
            },
            Ok(r) => ServiceCheckResult {
                id: "ipfs_kubo".to_string(),
                name: "IPFS / Kubo".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: format!("Kubo API returned HTTP {}", r.status()),
                diagnostic: None,
                fix_hint: Some("Verify IPFS_API_URL points to a running Kubo RPC API.".to_string()),
            },
            Err(e) => ServiceCheckResult {
                id: "ipfs_kubo".to_string(),
                name: "IPFS / Kubo".to_string(),
                category: "IPFS".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: "Could not connect to Kubo IPFS node".to_string(),
                diagnostic: Some(e.to_string()),
                fix_hint: Some("Start your local IPFS daemon or configure PINATA_JWT.".to_string()),
            },
        };
    }

    ServiceCheckResult {
        id: "ipfs".to_string(),
        name: "IPFS / Pinata".to_string(),
        category: "IPFS".to_string(),
        status: CheckStatus::Skipped,
        latency_ms: 0,
        summary: "Neither PINATA_JWT nor IPFS_API_URL is configured".to_string(),
        diagnostic: None,
        fix_hint: Some("Set PINATA_JWT or IPFS_API_URL to enable decentralized evidence pinning.".to_string()),
    }
}

async fn check_github(client: &Client, cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();

    if let Some(pat) = cfg.github.pat.as_deref() {
        let resp = client
            .get("https://api.github.com/user")
            .header("Authorization", format!("Bearer {}", pat))
            .header("User-Agent", "nosih-app")
            .header("Accept", "application/vnd.github+json")
            .send()
            .await;

        return match resp {
            Ok(r) if r.status().is_success() => {
                let login = r
                    .json::<serde_json::Value>()
                    .await
                    .ok()
                    .and_then(|v| v.get("login").and_then(|l| l.as_str()).map(|s| s.to_string()))
                    .unwrap_or_else(|| "authenticated".to_string());
                ServiceCheckResult {
                    id: "github_api".to_string(),
                    name: "GitHub API".to_string(),
                    category: "GitHub".to_string(),
                    status: CheckStatus::Pass,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!("Authenticated to GitHub as `{}`", login),
                    diagnostic: None,
                    fix_hint: None,
                }
            }
            Ok(r) => ServiceCheckResult {
                id: "github_api".to_string(),
                name: "GitHub API".to_string(),
                category: "GitHub".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: format!("GitHub PAT authentication failed (HTTP {})", r.status()),
                diagnostic: None,
                fix_hint: Some("Verify GITHUB_PAT is active and not expired.".to_string()),
            },
            Err(e) => ServiceCheckResult {
                id: "github_api".to_string(),
                name: "GitHub API".to_string(),
                category: "GitHub".to_string(),
                status: CheckStatus::Fail,
                latency_ms: start.elapsed().as_millis() as u64,
                summary: "Could not reach GitHub API".to_string(),
                diagnostic: Some(e.to_string()),
                fix_hint: Some("Check outbound network access to api.github.com.".to_string()),
            },
        };
    }

    // Unauthenticated rate-limit probe when PAT is unset.
    let resp = client
        .get("https://api.github.com/rate_limit")
        .header("User-Agent", "nosih-app")
        .send()
        .await;

    match resp {
        Ok(r) if r.status().is_success() => ServiceCheckResult {
            id: "github_api".to_string(),
            name: "GitHub API".to_string(),
            category: "GitHub".to_string(),
            status: CheckStatus::Degraded,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "GitHub API reachable unauthenticated (60 req/hr limit)".to_string(),
            diagnostic: None,
            fix_hint: Some("Set GITHUB_PAT for 5,000 req/hr and private repo scanning.".to_string()),
        },
        Ok(r) => ServiceCheckResult {
            id: "github_api".to_string(),
            name: "GitHub API".to_string(),
            category: "GitHub".to_string(),
            status: CheckStatus::Degraded,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: format!("GitHub rate_limit probe returned HTTP {}", r.status()),
            diagnostic: None,
            fix_hint: Some("Configure GITHUB_PAT for authenticated API requests.".to_string()),
        },
        Err(e) => ServiceCheckResult {
            id: "github_api".to_string(),
            name: "GitHub API".to_string(),
            category: "GitHub".to_string(),
            status: CheckStatus::Skipped,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "GITHUB_PAT unset and api.github.com unreachable".to_string(),
            diagnostic: Some(e.to_string()),
            fix_hint: Some("Set GITHUB_PAT when online scanning is needed.".to_string()),
        },
    }
}

async fn check_storage_cache(cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();
    let cache_dir = Path::new(&cfg.database.local_cache_path);

    if let Err(e) = verify_dir_writable(cache_dir) {
        return ServiceCheckResult {
            id: "storage_cache".to_string(),
            name: "Storage / Local Cache".to_string(),
            category: "Storage".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: format!("Local cache directory `{}` is not writable", cache_dir.display()),
            diagnostic: Some(e),
            fix_hint: Some("Update LOCAL_CACHE_PATH to a writable directory.".to_string()),
        };
    }

    let Some(db_url) = cfg.database.database_url.as_deref() else {
        return ServiceCheckResult {
            id: "storage_cache".to_string(),
            name: "Storage / Local Cache".to_string(),
            category: "Storage".to_string(),
            status: CheckStatus::Pass,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: format!(
                "Local cache `{}` writable (using embedded local storage)",
                cache_dir.display()
            ),
            diagnostic: None,
            fix_hint: None,
        };
    };

    match Url::parse(db_url) {
        Ok(parsed) => {
            if parsed.scheme() == "sqlite" || parsed.scheme() == "file" {
                return ServiceCheckResult {
                    id: "storage_cache".to_string(),
                    name: "Storage / Local Cache".to_string(),
                    category: "Storage".to_string(),
                    status: CheckStatus::Pass,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!(
                        "Local cache writable and {} URL valid",
                        parsed.scheme()
                    ),
                    diagnostic: None,
                    fix_hint: None,
                };
            }

            let Some(host) = parsed.host_str() else {
                return ServiceCheckResult {
                    id: "storage_cache".to_string(),
                    name: "Storage / Local Cache".to_string(),
                    category: "Storage".to_string(),
                    status: CheckStatus::Fail,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: "DATABASE_URL is missing a host".to_string(),
                    diagnostic: None,
                    fix_hint: Some("Provide a valid host in DATABASE_URL.".to_string()),
                };
            };

            let port = parsed.port_or_known_default().unwrap_or(match parsed.scheme() {
                "postgres" | "postgresql" => 5432,
                "mysql" => 3306,
                "redis" => 6379,
                _ => 5432,
            });

            match tokio::time::timeout(
                Duration::from_secs(5),
                tokio::net::TcpStream::connect((host, port)),
            )
            .await
            {
                Ok(Ok(_)) => ServiceCheckResult {
                    id: "storage_cache".to_string(),
                    name: "Storage / Local Cache".to_string(),
                    category: "Storage".to_string(),
                    status: CheckStatus::Pass,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!("Local cache writable and database TCP {}:{} reachable", host, port),
                    diagnostic: None,
                    fix_hint: None,
                },
                Ok(Err(e)) => ServiceCheckResult {
                    id: "storage_cache".to_string(),
                    name: "Storage / Local Cache".to_string(),
                    category: "Storage".to_string(),
                    status: CheckStatus::Degraded,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!("Database TCP {}:{} unreachable (falling back to local cache)", host, port),
                    diagnostic: Some(e.to_string()),
                    fix_hint: Some("Verify database service is running and firewall permits connections.".to_string()),
                },
                Err(_) => ServiceCheckResult {
                    id: "storage_cache".to_string(),
                    name: "Storage / Local Cache".to_string(),
                    category: "Storage".to_string(),
                    status: CheckStatus::Degraded,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: format!("Timed out connecting to database {}:{}", host, port),
                    diagnostic: None,
                    fix_hint: Some("Check DATABASE_URL host/port and network reachability.".to_string()),
                },
            }
        }
        Err(e) => ServiceCheckResult {
            id: "storage_cache".to_string(),
            name: "Storage / Local Cache".to_string(),
            category: "Storage".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "DATABASE_URL syntax is invalid".to_string(),
            diagnostic: Some(e.to_string()),
            fix_hint: Some("Use a valid URI such as postgres://user:pass@host:5432/nosih.".to_string()),
        },
    }
}

fn check_codetrace_engine(cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();
    let cache_dir = Path::new(&cfg.codetrace.cache_dir);

    if cfg.codetrace.workers == 0 {
        return ServiceCheckResult {
            id: "codetrace_engine".to_string(),
            name: "CodeTrace Engine".to_string(),
            category: "CodeTrace".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "CODETRACE_WORKERS must be >= 1".to_string(),
            diagnostic: None,
            fix_hint: Some("Set CODETRACE_WORKERS to a positive integer (e.g., 4).".to_string()),
        };
    }

    match verify_dir_writable(cache_dir) {
        Ok(()) => ServiceCheckResult {
            id: "codetrace_engine".to_string(),
            name: "CodeTrace Engine".to_string(),
            category: "CodeTrace".to_string(),
            status: CheckStatus::Pass,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: format!(
                "Ready ({} workers, threshold {:.0}%, cache `{}` writable)",
                cfg.codetrace.workers,
                cfg.codetrace.min_similarity * 100.0,
                cache_dir.display()
            ),
            diagnostic: None,
            fix_hint: None,
        },
        Err(e) => ServiceCheckResult {
            id: "codetrace_engine".to_string(),
            name: "CodeTrace Engine".to_string(),
            category: "CodeTrace".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: format!("CodeTrace cache directory `{}` is not writable", cache_dir.display()),
            diagnostic: Some(e),
            fix_hint: Some("Set CODETRACE_CACHE_DIR to a writable local path.".to_string()),
        },
    }
}

fn check_notifications(cfg: &NosihConfig) -> ServiceCheckResult {
    let start = Instant::now();
    let Some(webhook) = cfg.notifications.discord_webhook_url.as_deref() else {
        return ServiceCheckResult {
            id: "notifications".to_string(),
            name: "Notifications (Discord / SMTP)".to_string(),
            category: "Notifications".to_string(),
            status: CheckStatus::Skipped,
            latency_ms: 0,
            summary: "No Discord webhook configured (optional)".to_string(),
            diagnostic: None,
            fix_hint: Some("Set DISCORD_WEBHOOK_URL to receive risk and succession alerts.".to_string()),
        };
    };

    match Url::parse(webhook) {
        Ok(parsed) => {
            let valid_scheme = parsed.scheme() == "https";
            let valid_host = matches!(
                parsed.host_str(),
                Some("discord.com") | Some("discordapp.com") | Some("ptb.discord.com") | Some("canary.discord.com")
            );
            let valid_path = parsed.path().starts_with("/api/webhooks/");

            if valid_scheme && valid_host && valid_path {
                ServiceCheckResult {
                    id: "notifications".to_string(),
                    name: "Notifications (Discord / SMTP)".to_string(),
                    category: "Notifications".to_string(),
                    status: CheckStatus::Pass,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: "Discord webhook URL format validated".to_string(),
                    diagnostic: None,
                    fix_hint: None,
                }
            } else {
                ServiceCheckResult {
                    id: "notifications".to_string(),
                    name: "Notifications (Discord / SMTP)".to_string(),
                    category: "Notifications".to_string(),
                    status: CheckStatus::Fail,
                    latency_ms: start.elapsed().as_millis() as u64,
                    summary: "Discord webhook URL does not match expected Discord format".to_string(),
                    diagnostic: Some("Expected https://discord.com/api/webhooks/<id>/<token>".to_string()),
                    fix_hint: Some("Copy the full webhook URL from Discord Server Settings -> Integrations.".to_string()),
                }
            }
        }
        Err(e) => ServiceCheckResult {
            id: "notifications".to_string(),
            name: "Notifications (Discord / SMTP)".to_string(),
            category: "Notifications".to_string(),
            status: CheckStatus::Fail,
            latency_ms: start.elapsed().as_millis() as u64,
            summary: "DISCORD_WEBHOOK_URL is not a valid URL".to_string(),
            diagnostic: Some(e.to_string()),
            fix_hint: Some("Provide a valid HTTPS Discord webhook URL.".to_string()),
        },
    }
}

async fn json_rpc_call(
    client: &Client,
    rpc_url: &str,
    method: &str,
    params: serde_json::Value,
) -> Result<String, String> {
    let body = json!({
        "jsonrpc": "2.0",
        "id": 1,
        "method": method,
        "params": params,
    });

    let resp = client
        .post(rpc_url)
        .json(&body)
        .send()
        .await
        .map_err(|e| e.to_string())?;

    if !resp.status().is_success() {
        return Err(format!("HTTP {}", resp.status()));
    }

    let val: serde_json::Value = resp.json().await.map_err(|e| e.to_string())?;
    if let Some(err) = val.get("error").filter(|e| !e.is_null()) {
        return Err(format!("JSON-RPC error: {}", err));
    }

    val.get("result")
        .and_then(|r| r.as_str())
        .map(|s| s.to_string())
        .ok_or_else(|| "Missing string `result` in JSON-RPC response".to_string())
}

fn parse_hex_u64(hex_str: &str) -> Option<u64> {
    let stripped = hex_str
        .trim()
        .strip_prefix("0x")
        .or_else(|| hex_str.trim().strip_prefix("0X"))
        .unwrap_or(hex_str.trim());
    u64::from_str_radix(stripped, 16).ok()
}

fn is_hex_address(addr: &str) -> bool {
    let trimmed = addr.trim();
    if trimmed.len() != 42 {
        return false;
    }
    let Some(hex_part) = trimmed.strip_prefix("0x").or_else(|| trimmed.strip_prefix("0X")) else {
        return false;
    };
    hex_part.chars().all(|c| c.is_ascii_hexdigit())
}

fn verify_dir_writable(dir: &Path) -> Result<(), String> {
    fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    let probe = dir.join(".nosih_write_probe");
    fs::write(&probe, b"ok").map_err(|e| e.to_string())?;
    let _ = fs::remove_file(&probe);
    Ok(())
}
