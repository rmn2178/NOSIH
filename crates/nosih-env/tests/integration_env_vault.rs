//! Integration tests for `nosih-env` Paste-All `.env` parsing, secret masking,
//! and ChaCha20-Poly1305 encrypted local vault round-trips.

use nosih_env::config::{mask_secret, NosihConfig};
use nosih_env::parser::parse_env_blob;
use nosih_env::vault::{load_encrypted_vault, save_encrypted_vault};
use std::time::{SystemTime, UNIX_EPOCH};

fn temp_vault_file(label: &str) -> std::path::PathBuf {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    std::env::temp_dir().join(format!("nosih_vault_test_{label}_{nanos}.enc"))
}

#[test]
fn paste_all_env_parses_quotes_comments_and_exports() {
    let raw = r#"
# NOSIH local configuration
export NOSIH_RPC_URL="https://sepolia.example.org/rpc"
NOSIH_CHAIN_ID=11155111
NOSIH_PRIVATE_KEY='0x1111111111111111111111111111111111111111111111111111111111111111'
"#;
    let parsed = parse_env_blob(raw);
    assert_eq!(
        parsed.entries.get("NOSIH_RPC_URL").map(String::as_str),
        Some("https://sepolia.example.org/rpc")
    );
    assert_eq!(
        parsed.entries.get("NOSIH_CHAIN_ID").map(String::as_str),
        Some("11155111")
    );
    assert!(parsed.entries.contains_key("NOSIH_PRIVATE_KEY"));
}

#[test]
fn masked_summary_never_exposes_raw_secrets() {
    let secret = "ghp_superSecretTokenValue9876543210";
    let masked = mask_secret(secret);
    assert!(!masked.contains("superSecretToken"));

    let raw = format!("GITHUB_TOKEN={secret}\nNOSIH_CHAIN_ID=11155111\n");
    let parsed = parse_env_blob(&raw);
    let cfg = NosihConfig::from_map(&parsed.entries);
    let summary = cfg.masked_summary();
    for item in summary {
        assert!(
            !item.masked_value.contains("superSecretToken"),
            "masked summary must never expose raw tokens"
        );
    }
}

#[test]
fn encrypted_vault_roundtrip_and_wrong_key_rejection() {
    let path = temp_vault_file("roundtrip");
    let payload = "NOSIH_RPC_URL=https://rpc.example.org\nGITHUB_TOKEN=ghp_test123456\n";

    save_encrypted_vault(&path, payload, Some("correct-horse-battery-staple"))
        .expect("saving encrypted vault should succeed");

    let raw_disk = std::fs::read(&path).expect("vault file should exist on disk");
    assert!(
        !String::from_utf8_lossy(&raw_disk).contains("ghp_test123456"),
        "ciphertext on disk must never contain plaintext secrets"
    );

    let decrypted = load_encrypted_vault(&path, Some("correct-horse-battery-staple"))
        .expect("decrypting with valid master key should succeed");
    assert_eq!(decrypted, payload);

    let wrong = load_encrypted_vault(&path, Some("wrong-passphrase"));
    assert!(wrong.is_err(), "decryption with wrong key must fail");

    let _ = std::fs::remove_file(&path);
}
