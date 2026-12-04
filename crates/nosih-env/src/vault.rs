//! Authenticated ChaCha20-Poly1305 local encrypted vault for persisting `.env` secrets with owner-only permissions.

use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine as _;
use chacha20poly1305::aead::{Aead, KeyInit};
use chacha20poly1305::{ChaCha20Poly1305, Key, Nonce};
use chrono::Utc;
use rand::RngCore;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::fs;
use std::path::{Path, PathBuf};
use thiserror::Error;

/// Errors returned during encrypted `.env` vault operations.
#[derive(Debug, Error)]
pub enum VaultError {
    #[error("I/O error accessing vault: {0}")]
    Io(#[from] std::io::Error),
    #[error("Vault JSON serialization error: {0}")]
    Json(#[from] serde_json::Error),
    #[error("Base64 decoding error: {0}")]
    Base64(#[from] base64::DecodeError),
    #[error("Unsupported vault format version: {0}")]
    UnsupportedVersion(u8),
    #[error("Invalid nonce length in vault file")]
    InvalidNonce,
    #[error("AEAD encryption failed")]
    EncryptFailed,
    #[error("AEAD decryption failed (wrong master key or corrupted vault)")]
    DecryptFailed,
    #[error("Decrypted vault content is not valid UTF-8: {0}")]
    Utf8(#[from] std::string::FromUtf8Error),
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct VaultEnvelope {
    version: u8,
    nonce_b64: String,
    ciphertext_b64: String,
    #[allow(dead_code)]
    updated_at: String,
}

/// Returns the default cross-platform directory for NOSIH local vault files:
/// `~/.nosih/` when a user home directory is available, otherwise `./.nosih-data/`.
pub fn default_vault_dir() -> PathBuf {
    if let Some(home) = std::env::var_os("HOME").or_else(|| std::env::var_os("USERPROFILE")) {
        if !home.is_empty() {
            return PathBuf::from(home).join(".nosih");
        }
    }
    PathBuf::from("./.nosih-data")
}

/// Returns the default encrypted `.env` vault file path (`env.vault.json`).
pub fn default_vault_path() -> PathBuf {
    default_vault_dir().join("env.vault.json")
}

/// Encrypts `raw_env` with ChaCha20-Poly1305 and writes it to `path`.
///
/// Key derivation uses `SHA-256(master_key)` when `master_key` (or `ENCRYPTION_MASTER_KEY`
/// from the process environment) is provided; otherwise a machine-local fallback key is
/// loaded from (or generated in) `<vault_dir>/local.key`.
pub fn save_encrypted_vault(
    path: &Path,
    raw_env: &str,
    master_key: Option<&str>,
) -> Result<(), VaultError> {
    if let Some(parent) = path.parent() {
        if !parent.as_os_str().is_empty() {
            fs::create_dir_all(parent)?;
        }
    }

    let key_bytes = resolve_key_bytes(path, master_key, true)?;
    let cipher = ChaCha20Poly1305::new(Key::from_slice(&key_bytes));

    let mut nonce_bytes = [0u8; 12];
    rand::thread_rng().fill_bytes(&mut nonce_bytes);

    let ciphertext = cipher
        .encrypt(Nonce::from_slice(&nonce_bytes), raw_env.as_bytes())
        .map_err(|_| VaultError::EncryptFailed)?;

    let envelope = VaultEnvelope {
        version: 1,
        nonce_b64: BASE64.encode(nonce_bytes),
        ciphertext_b64: BASE64.encode(ciphertext),
        updated_at: Utc::now().to_rfc3339(),
    };

    let serialized = serde_json::to_string_pretty(&envelope)?;
    write_secret_file(path, serialized.as_bytes())?;
    Ok(())
}

/// Loads and decrypts a previously saved `.env` vault file from `path`.
pub fn load_encrypted_vault(path: &Path, master_key: Option<&str>) -> Result<String, VaultError> {
    let raw = fs::read_to_string(path)?;
    let envelope: VaultEnvelope = serde_json::from_str(&raw)?;
    if envelope.version != 1 {
        return Err(VaultError::UnsupportedVersion(envelope.version));
    }

    let nonce_vec = BASE64.decode(&envelope.nonce_b64)?;
    if nonce_vec.len() != 12 {
        return Err(VaultError::InvalidNonce);
    }
    let ciphertext = BASE64.decode(&envelope.ciphertext_b64)?;

    let key_bytes = resolve_key_bytes(path, master_key, false)?;
    let cipher = ChaCha20Poly1305::new(Key::from_slice(&key_bytes));

    let plaintext = cipher
        .decrypt(Nonce::from_slice(&nonce_vec), ciphertext.as_slice())
        .map_err(|_| VaultError::DecryptFailed)?;

    Ok(String::from_utf8(plaintext)?)
}

fn resolve_key_bytes(
    path: &Path,
    explicit_master_key: Option<&str>,
    create_if_missing: bool,
) -> Result<[u8; 32], VaultError> {
    if let Some(mk) = explicit_master_key.map(str::trim).filter(|s| !s.is_empty()) {
        return Ok(derive_sha256_key(mk.as_bytes()));
    }
    if let Ok(env_mk) = std::env::var("ENCRYPTION_MASTER_KEY") {
        let trimmed = env_mk.trim();
        if !trimmed.is_empty() {
            return Ok(derive_sha256_key(trimmed.as_bytes()));
        }
    }

    let key_dir = path
        .parent()
        .filter(|p| !p.as_os_str().is_empty())
        .map(Path::to_path_buf)
        .unwrap_or_else(default_vault_dir);
    let key_file = key_dir.join("local.key");

    if key_file.exists() {
        let content = fs::read_to_string(&key_file)?;
        return Ok(derive_sha256_key(content.trim().as_bytes()));
    }

    if !create_if_missing {
        return Err(VaultError::DecryptFailed);
    }

    fs::create_dir_all(&key_dir)?;
    let mut random_seed = [0u8; 32];
    rand::thread_rng().fill_bytes(&mut random_seed);
    let encoded_seed = hex::encode(random_seed);
    write_secret_file(&key_file, encoded_seed.as_bytes())?;
    Ok(derive_sha256_key(encoded_seed.as_bytes()))
}

fn write_secret_file(path: &Path, contents: &[u8]) -> Result<(), std::io::Error> {
    #[cfg(unix)]
    {
        use std::io::Write;
        use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};

        let mut file = fs::OpenOptions::new()
            .write(true)
            .create(true)
            .truncate(true)
            .mode(0o600)
            .open(path)?;
        file.write_all(contents)?;
        fs::set_permissions(path, fs::Permissions::from_mode(0o600))?;
    }
    #[cfg(not(unix))]
    {
        fs::write(path, contents)?;
    }
    Ok(())
}

fn derive_sha256_key(material: &[u8]) -> [u8; 32] {
    let digest = Sha256::digest(material);
    let mut out = [0u8; 32];
    out.copy_from_slice(digest.as_slice());
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_save_and_load_encrypted_vault_roundtrip_and_wrong_key() {
        let mut dir = std::env::temp_dir();
        let mut suffix = [0u8; 8];
        rand::thread_rng().fill_bytes(&mut suffix);
        dir.push(format!("nosih_vault_test_{}", hex::encode(suffix)));
        let vault_path = dir.join("env.vault.json");

        let raw_env = "EVM_RPC_URL=http://127.0.0.1:8545\nNOSIH_DEMO_MODE=true\n";
        save_encrypted_vault(&vault_path, raw_env, Some("correct-master-key"))
            .expect("save_encrypted_vault should succeed");

        let loaded = load_encrypted_vault(&vault_path, Some("correct-master-key"))
            .expect("load_encrypted_vault should decrypt with correct key");
        assert_eq!(loaded, raw_env);

        let wrong = load_encrypted_vault(&vault_path, Some("wrong-master-key"));
        assert!(
            matches!(wrong, Err(VaultError::DecryptFailed)),
            "expected DecryptFailed with wrong master key"
        );

        let _ = fs::remove_dir_all(&dir);
    }
}
