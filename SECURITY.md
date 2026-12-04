# Security Policy

NOSIH is early-stage open-source software (`0.1.x`) combining a local Rust HTTP/CLI runtime, an encrypted local `.env` vault, Solidity smart contracts, and an embedded browser UI. **Neither the Rust crates nor the Solidity contracts have undergone an independent third-party security audit.** Do not deploy the smart contracts to an EVM mainnet with real funds or store high-value production private keys in the local vault without conducting your own security review first.

## Supported Versions

Security fixes are applied to the current `0.1.x` line on the default branch.

| Version | Supported | Notes |
| :--- | :---: | :--- |
| `0.1.x` | Yes | Active development; security patches land on `main` |
| `< 0.1.0` | No | Pre-release snapshots are unsupported |

## Reporting a Vulnerability

**Do not open a public GitHub issue, pull request, or discussion for suspected security vulnerabilities.**

Report vulnerabilities privately using **GitHub Security Advisories** ("Report a vulnerability" under the repository's **Security** tab). Private advisories allow maintainers to triage, reproduce, and coordinate a fix before public disclosure.

### What to Include in Your Report

To help maintainers reproduce and assess severity quickly, please include:

- **Affected component(s):** Exact crate (`nosih-core`, `nosih-env`, `nosih-codetrace`, `nosih-export`, `nosih-app`), contract (`contracts/src/*.sol`), UI module (`ui/*.js`), or script (`scripts/*.sh`).
- **Version / commit:** Release tag or Git commit SHA where the issue was observed.
- **Vulnerability class & impact:** What an attacker can achieve (e.g., unauthorized succession claim, revenue-split bypass, signature replay, secret leakage from `.env` vault, SSRF/XSS in local UI, bundle verification bypass).
- **Minimal reproduction steps or PoC:** Exact CLI commands, Foundry test snippet (`forge test`), HTTP request payload, or crafted `.nosihbundle` archive.
- **Suggested mitigation (optional):** Any patch idea or invariant check that resolves the issue.

## Response & Disclosure Expectations

This project is maintained on a best-effort open-source basis. Maintainers aim to:

1. **Acknowledge** private vulnerability reports within **3–5 business days**.
2. **Triage and confirm** severity and scope within **10 business days**, keeping the reporter updated inside the GitHub Security Advisory thread.
3. **Coordinate disclosure:** We ask reporters to observe a **90-day coordinated disclosure window** (or earlier by mutual agreement once a fix is released) before publishing exploit details.

## Handling Exposed Credentials & Secrets

NOSIH interacts with sensitive credentials via `.env` files, the Paste-All `.env` UI, and the local encrypted vault (`~/.nosih/env.vault.json`). If you accidentally commit or expose credentials:

- **EVM Private Keys (`DEPLOYER_PRIVATE_KEY`):** Treat any exposed key as permanently compromised. Immediately sweep any real funds to a newly generated hardware or multisig wallet. Note that Anvil's default account `#0` key (`0xac0974...2ff80`) used in `scripts/deploy-local.sh` is a publicly known local-development key and must **never** be used on testnets or mainnets.
- **GitHub Tokens & App Keys (`GITHUB_PAT`, `GITHUB_APP_PRIVATE_KEY`, `GITHUB_WEBHOOK_SECRET`):** Revoke and regenerate the token or PEM key immediately in GitHub Settings, then rotate webhook secrets.
- **IPFS / Pinata JWT (`PINATA_JWT`):** Revoke the exposed API key in your Pinata dashboard and issue a new scoped JWT.
- **Notification Credentials (`DISCORD_WEBHOOK_URL`, `SMTP_PASS`):** Delete and recreate the Discord webhook URL and rotate SMTP credentials.
- **Vault Master Key (`ENCRYPTION_MASTER_KEY`) & Local Keyfile (`~/.nosih/local.key`):** If `ENCRYPTION_MASTER_KEY` or `~/.nosih/local.key` is exposed alongside `env.vault.json`, treat every secret inside the vault as compromised, rotate all downstream credentials, delete `env.vault.json` and `local.key`, and re-initialize with a fresh high-entropy `ENCRYPTION_MASTER_KEY`.
- **Git History:** Removing a secret in a new commit does not erase it from Git history. Rotate the credential first, then purge history (`git filter-repo`) if needed.

## Known Security Boundaries (v0.1.0)

Before reporting an expected design constraint as a vulnerability, please review the current boundaries documented in [README.md](README.md#18-security-limitations) and [docs/security/THREAT_MODEL.md](docs/security/THREAT_MODEL.md):

- **Localhost trust model:** `nosih serve` binds to `127.0.0.1:7878` over plain HTTP without TLS or multi-tenant authentication. Do not expose it directly to the public internet without a reverse proxy and access control.
- **Vault KDF & fallback keyfile:** `nosih-env` encrypts `env.vault.json` with ChaCha20-Poly1305 using `SHA-256(master_key)` (single-round hash, not Argon2id/scrypt). When `ENCRYPTION_MASTER_KEY` is unset, it generates an unencrypted local keyfile at `~/.nosih/local.key`.
- **Judge Simulation Mode:** Local demo persona switching (`POST /api/auth/switch-persona`) intentionally bypasses EIP-1193 wallet signatures for offline demonstrations.
- **Unaudited contracts:** Smart contracts in `contracts/src/` pass Foundry invariant tests (`NosihInvariants.t.sol`), but have not been externally audited for mainnet production use.
