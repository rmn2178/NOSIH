//! EVM JSON-RPC receipt verification, `eth_getLogs` contract sync, and local Anvil clock sync.

use nosih_core::types::TxStatus;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::time::Duration;

/// Verified transaction receipt metadata returned by `eth_getTransactionReceipt`.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TxReceiptInfo {
    pub tx_hash: String,
    pub status: TxStatus,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub block_number: Option<u64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub chain_id: Option<u64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub contract_address: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub explorer_url: Option<String>,
}

/// Decoded raw log summary returned by `eth_getLogs` for on-chain ingestion.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SyncedLog {
    pub tx_hash: String,
    pub log_index: u64,
    pub block_number: u64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub chain_id: Option<u64>,
    pub contract_address: String,
    pub topics: Vec<String>,
    pub data: String,
    pub summary: String,
}

static HTTP_CLIENT: std::sync::OnceLock<Client> = std::sync::OnceLock::new();

fn rpc_client() -> &'static Client {
    HTTP_CLIENT.get_or_init(|| {
        Client::builder()
            .timeout(Duration::from_secs(10))
            .build()
            .unwrap_or_else(|_| Client::new())
    })
}

fn parse_hex_u64(raw: &str) -> Option<u64> {
    let trimmed = raw.trim();
    let stripped = trimmed
        .strip_prefix("0x")
        .or_else(|| trimmed.strip_prefix("0X"))
        .unwrap_or(trimmed);
    if stripped.is_empty() {
        return None;
    }
    u64::from_str_radix(stripped, 16).ok()
}

fn is_valid_tx_hash(tx_hash: &str) -> bool {
    let trimmed = tx_hash.trim();
    let Some(hex_part) = trimmed
        .strip_prefix("0x")
        .or_else(|| trimmed.strip_prefix("0X"))
    else {
        return false;
    };
    hex_part.len() == 64 && hex_part.chars().all(|c| c.is_ascii_hexdigit())
}

fn build_explorer_url(chain_id: Option<u64>, tx_hash: &str) -> Option<String> {
    let base = match chain_id? {
        1 => "https://etherscan.io/tx/",
        11155111 => "https://sepolia.etherscan.io/tx/",
        137 => "https://polygonscan.com/tx/",
        80002 => "https://amoy.polygonscan.com/tx/",
        8453 => "https://basescan.org/tx/",
        84532 => "https://sepolia.basescan.org/tx/",
        42161 => "https://arbiscan.io/tx/",
        421614 => "https://sepolia.arbiscan.io/tx/",
        10 => "https://optimistic.etherscan.io/tx/",
        _ => return None,
    };
    Some(format!("{}{}", base, tx_hash))
}

async fn rpc_call(client: &Client, rpc_url: &str, method: &str, params: Value) -> Result<Value, String> {
    let body = json!({
        "jsonrpc": "2.0",
        "id": 1,
        "method": method,
        "params": params
    });

    let resp = client
        .post(rpc_url)
        .json(&body)
        .send()
        .await
        .map_err(|e| format!("RPC request '{}' failed: {}", method, e))?;

    let status = resp.status();
    if !status.is_success() {
        return Err(format!("RPC '{}' returned HTTP {}", method, status));
    }

    let payload: Value = resp
        .json()
        .await
        .map_err(|e| format!("Invalid JSON response for '{}': {}", method, e))?;

    if let Some(err) = payload.get("error").filter(|e| !e.is_null()) {
        return Err(format!("RPC '{}' error: {}", method, err));
    }

    Ok(payload.get("result").cloned().unwrap_or(Value::Null))
}

async fn fetch_chain_id(client: &Client, rpc_url: &str) -> Option<u64> {
    let res = rpc_call(client, rpc_url, "eth_chainId", json!([])).await.ok()?;
    res.as_str().and_then(parse_hex_u64)
}

/// Calls JSON-RPC `eth_getTransactionReceipt` and `eth_chainId` to verify whether a transaction
/// is confirmed, reverted, or still pending on the configured EVM node.
pub async fn verify_tx_receipt(rpc_url: &str, tx_hash: &str) -> Result<TxReceiptInfo, String> {
    let rpc = rpc_url.trim();
    if rpc.is_empty() {
        return Err("RPC URL is empty".to_string());
    }
    let hash = tx_hash.trim();
    if !is_valid_tx_hash(hash) {
        return Err(format!(
            "Invalid transaction hash '{}': expected 0x followed by 64 hex characters",
            hash
        ));
    }

    let client = rpc_client();
    let chain_id = fetch_chain_id(client, rpc).await;
    let receipt = rpc_call(client, rpc, "eth_getTransactionReceipt", json!([hash])).await?;

    if receipt.is_null() {
        return Ok(TxReceiptInfo {
            tx_hash: hash.to_string(),
            status: TxStatus::Pending,
            block_number: None,
            chain_id,
            contract_address: None,
            explorer_url: build_explorer_url(chain_id, hash),
        });
    }

    let status = match receipt.get("status").and_then(|v| v.as_str()) {
        Some("0x1") | Some("0x01") => TxStatus::Confirmed,
        Some("0x0") | Some("0x00") => TxStatus::Reverted,
        _ => TxStatus::Pending,
    };

    let block_number = receipt
        .get("blockNumber")
        .and_then(|v| v.as_str())
        .and_then(parse_hex_u64);

    let contract_address = receipt
        .get("contractAddress")
        .and_then(|v| v.as_str())
        .filter(|s| !s.is_empty())
        .or_else(|| receipt.get("to").and_then(|v| v.as_str()).filter(|s| !s.is_empty()))
        .map(|s| s.to_string());

    Ok(TxReceiptInfo {
        tx_hash: hash.to_string(),
        status,
        block_number,
        chain_id,
        contract_address,
        explorer_url: build_explorer_url(chain_id, hash),
    })
}

/// Calls JSON-RPC `eth_getLogs` over configured contract addresses starting at `from_block`
/// and returns normalized log summaries ready to deduplicate and insert as `EventSource::OnChain`.
pub async fn sync_contract_logs(
    rpc_url: &str,
    addresses: &[String],
    from_block: u64,
) -> Result<Vec<SyncedLog>, String> {
    let rpc = rpc_url.trim();
    if rpc.is_empty() {
        return Err("RPC URL is empty".to_string());
    }
    let clean_addrs: Vec<String> = addresses
        .iter()
        .map(|a| a.trim().to_string())
        .filter(|a| !a.is_empty())
        .collect();
    if clean_addrs.is_empty() {
        return Ok(Vec::new());
    }

    let client = rpc_client();
    let chain_id = fetch_chain_id(client, rpc).await;
    let filter = json!({
        "fromBlock": format!("0x{:x}", from_block),
        "toBlock": "latest",
        "address": clean_addrs
    });

    let result = rpc_call(client, rpc, "eth_getLogs", json!([filter])).await?;
    let Some(entries) = result.as_array() else {
        return Ok(Vec::new());
    };

    let mut synced = Vec::with_capacity(entries.len());
    for entry in entries {
        let Some(tx_hash) = entry.get("transactionHash").and_then(|v| v.as_str()) else {
            continue;
        };
        let block_number = entry
            .get("blockNumber")
            .and_then(|v| v.as_str())
            .and_then(parse_hex_u64)
            .unwrap_or(from_block);
        let log_index = entry
            .get("logIndex")
            .and_then(|v| v.as_str())
            .and_then(parse_hex_u64)
            .unwrap_or(0);
        let contract_address = entry
            .get("address")
            .and_then(|v| v.as_str())
            .unwrap_or("unknown")
            .to_string();
        let topics: Vec<String> = entry
            .get("topics")
            .and_then(|v| v.as_array())
            .map(|arr| {
                arr.iter()
                    .filter_map(|t| t.as_str().map(|s| s.to_string()))
                    .collect()
            })
            .unwrap_or_default();
        let data = entry
            .get("data")
            .and_then(|v| v.as_str())
            .unwrap_or("0x")
            .to_string();
        let topic0_preview = topics
            .first()
            .map(|t| t.chars().take(14).collect::<String>())
            .unwrap_or_else(|| "none".to_string());

        synced.push(SyncedLog {
            tx_hash: tx_hash.to_string(),
            log_index,
            block_number,
            chain_id,
            contract_address: contract_address.clone(),
            topics,
            data,
            summary: format!(
                "On-chain log on {} at block #{} (topic0: {}...)",
                contract_address, block_number, topic0_preview
            ),
        });
    }

    Ok(synced)
}

/// Checks whether an RPC URL points to a local development node (Anvil/Hardhat).
pub fn is_localhost_rpc(rpc_url: &str) -> bool {
    let trimmed = rpc_url.trim();
    let after_scheme = trimmed
        .strip_prefix("http://")
        .or_else(|| trimmed.strip_prefix("https://"))
        .or_else(|| trimmed.strip_prefix("HTTP://"))
        .or_else(|| trimmed.strip_prefix("HTTPS://"));
    let Some(rest) = after_scheme else {
        return false;
    };
    let authority = rest.split(&['/', '?', '#'][..]).next().unwrap_or("");
    let host_port = authority.rsplit('@').next().unwrap_or("");
    let host = if let Some(bracketed) = host_port.strip_prefix('[') {
        bracketed.split(']').next().unwrap_or("")
    } else {
        host_port.split(':').next().unwrap_or("")
    };
    matches!(
        host.to_ascii_lowercase().as_str(),
        "localhost" | "127.0.0.1" | "::1"
    )
}

/// If `rpc_url` targets localhost/127.0.0.1, sends `evm_increaseTime` and `evm_mine`
/// so local Anvil advances in sync with the NOSIH Demo Clock.
pub async fn advance_anvil_time(rpc_url: &str, seconds: i64) -> Result<bool, String> {
    if !is_localhost_rpc(rpc_url) || seconds <= 0 {
        return Ok(false);
    }

    let client = rpc_client();
    let _ = rpc_call(client, rpc_url.trim(), "evm_increaseTime", json!([seconds])).await?;
    let _ = rpc_call(client, rpc_url.trim(), "evm_mine", json!([])).await?;
    Ok(true)
}

#[cfg(test)]
mod tests {
    #[test]
    fn test_is_localhost_rpc_rejects_spoofed_hosts() {
        assert!(super::is_localhost_rpc("http://127.0.0.1:8545"));
        assert!(super::is_localhost_rpc("http://localhost:8545/rpc"));
        assert!(super::is_localhost_rpc("http://[::1]:8545"));
        assert!(!super::is_localhost_rpc("https://localhost.evil.com"));
        assert!(!super::is_localhost_rpc("https://evil.com/?x=://localhost"));
        assert!(!super::is_localhost_rpc("ftp://localhost:8545"));
    }

    use super::*;

    #[test]
    fn test_is_valid_tx_hash() {
        let valid_lower = format!("0x{}", "a1b2c3d4".repeat(8));
        let valid_upper = format!("0X{}", "A1B2C3D4".repeat(8));
        assert!(is_valid_tx_hash(&valid_lower));
        assert!(is_valid_tx_hash(&valid_upper));
        assert!(is_valid_tx_hash(&format!("  {}  ", valid_lower)));
        assert!(!is_valid_tx_hash("0x1234"));
        assert!(!is_valid_tx_hash(&"a".repeat(64)));
        assert!(!is_valid_tx_hash(&format!("0x{}", "g".repeat(64))));
    }

    #[test]
    fn test_parse_hex_u64() {
        assert_eq!(parse_hex_u64("0x0"), Some(0));
        assert_eq!(parse_hex_u64("0x1"), Some(1));
        assert_eq!(parse_hex_u64("0X7a69"), Some(31337));
        assert_eq!(parse_hex_u64("  0xff  "), Some(255));
        assert_eq!(parse_hex_u64(""), None);
        assert_eq!(parse_hex_u64("0x"), None);
        assert_eq!(parse_hex_u64("0xzz"), None);
    }

    #[test]
    fn test_is_localhost_rpc() {
        assert!(is_localhost_rpc("http://localhost:8545"));
        assert!(is_localhost_rpc("http://127.0.0.1:8545"));
        assert!(is_localhost_rpc("http://[::1]:8545"));
        assert!(is_localhost_rpc("  HTTPS://LOCALHOST:8545  "));
        assert!(!is_localhost_rpc("https://rpc.sepolia.org"));
        assert!(!is_localhost_rpc(""));
    }

    #[test]
    fn test_build_explorer_url() {
        let tx = "0x1234";
        assert_eq!(
            build_explorer_url(Some(1), tx),
            Some("https://etherscan.io/tx/0x1234".to_string())
        );
        assert_eq!(
            build_explorer_url(Some(11155111), tx),
            Some("https://sepolia.etherscan.io/tx/0x1234".to_string())
        );
        assert_eq!(
            build_explorer_url(Some(84532), tx),
            Some("https://sepolia.basescan.org/tx/0x1234".to_string())
        );
        assert_eq!(build_explorer_url(Some(31337), tx), None);
        assert_eq!(build_explorer_url(None, tx), None);
    }
}
