# Nosih

**The Continuity Layer for Open-Source Software.**

Nosih pairs verifiable repository snapshots, cryptographic provenance bundles (`.nosihbundle`), and on-chain stewardship contracts so critical open-source projects remain auditable, recoverable, and governable across maintainer transitions.

---

## Automatic Cross-Platform Builds (GitHub Actions & Releases)

Push this repository to GitHub and GitHub Actions automatically compiles standalone builds for **macOS (Apple Silicon & Intel)**, **Linux (x86_64)**, and **Windows (x86_64)**:

1. Initialize and push to `main` (or `master`):
   ```bash
   git init
   git add .
   git commit -m "Initial Nosih setup"
   git branch -M main
   git remote add origin https://github.com/<your-org>/<your-repo>.git
   git push -u origin main
   ```
2. Open the **Actions** tab to download per-platform artifacts from every push, or open **Releases** to grab the published `latest` release (with `SHA256SUMS.txt`).
3. Tag a versioned release anytime with:
   ```bash
   git tag v0.1.0
   git push origin v0.1.0
   ```

| Platform | Release Asset(s) |
| :--- | :--- |
| macOS (Apple Silicon) | `Nosih-macos-arm64.app.zip`, `nosih-macos-arm64.tar.gz` |
| macOS (Intel) | `Nosih-macos-x86_64.app.zip`, `nosih-macos-x86_64.tar.gz` |
| Linux (x86_64) | `nosih-linux-x86_64.tar.gz` |
| Windows (x86_64) | `nosih-windows-x86_64.zip` |

---

## Running Locally

### From Source
```bash
cp .env.example .env
cargo run --bin nosih -- serve
```
Or via `make`:
```bash
make build
make run
```

### From a Compiled Release App
- **macOS**: Unzip `Nosih-macos-*.app.zip` and double-click `Nosih.app` (starts `nosih serve --bind 127.0.0.1:7878 --no-open` in the background and opens `http://127.0.0.1:7878` automatically).
- **Linux / Windows**: Extract the archive and run `./nosih serve` (or `nosih.exe serve`), then open `http://127.0.0.1:7878`.

---

## In-App Onboarding Flow

When you open the Nosih web UI, complete the 3-step launch gate to enter the workspace:

1. **Paste `.env` All At Once** — Drop in your full `.env` block (using `.env.example` as a template) to configure:
   - EVM RPC & deployer (`EVM_RPC_URL`, `EVM_CHAIN_ID`, `DEPLOYER_ADDRESS`, `DEPLOYER_PRIVATE_KEY`)
   - 9 smart contracts (`CONTRACT_PROJECT_REGISTRY`, `CONTRACT_LINEAGE_GRAPH`, `CONTRACT_ATTRIBUTION_LEDGER`, `CONTRACT_REVENUE_SPLITTER`, `CONTRACT_SUCCESSION_VAULT`, `CONTRACT_AGREEMENT_ESCROW`, `CONTRACT_ATTESTATION_HUB`, `CONTRACT_CODETRACE_ORACLE`, `CONTRACT_GOVERNANCE_TIMELOCK`)
   - IPFS/Pinata (`IPFS_API_URL`, `IPFS_GATEWAY_URL`, `PINATA_JWT`)
   - Database, cache & server (`DATABASE_URL`, `LOCAL_CACHE_PATH`, `NOSIH_HOST`, `NOSIH_PORT`, `BIND_ADDR`)
   - GitHub, CodeTrace & notifications (`GITHUB_PAT`, `GITHUB_APP_ID`, `GITHUB_WEBHOOK_SECRET`, `GITHUB_APP_PRIVATE_KEY`, `CODETRACE_WORKERS`, `CODETRACE_CACHE_DIR`, `CODETRACE_MIN_SIMILARITY`, `DISCORD_WEBHOOK_URL`, `SMTP_*`)
   - App mode & encryption (`NOSIH_DEMO_MODE`, `ENCRYPTION_MASTER_KEY`, `RUST_LOG`)
2. **Run Live System Checks** — Validate RPC reachability, 9 smart contracts, IPFS/Pinata, GitHub API, local cache, CodeTrace engine, and webhook connectivity before proceeding.
3. **Sign-In & Launch** — Authenticate via EIP-1193 wallet signature or local demo persona and enter the 5-zone Nosih Continuity Ledger workspace (Project Universe, CodeTrace Scanner, OpenFund Simulator, Succession Control, Risk Radar, and Export Center).

---

## CLI Reference

| Command | Description |
| :--- | :--- |
| `nosih serve [--bind <ADDR>] [--no-open]` | Start the local Nosih API server and embedded web UI (defaults to `BIND_ADDR` or `127.0.0.1:7878`). |
| `nosih env check [--file <PATH>]` | Parse a `.env` file (default `.env`) and run all live subsystem checks. |
| `nosih scan <TARGET> [--parent <NAME>]` | Run CodeTrace repository reuse analysis against a local path, GitHub URL, or built-in fixture (`NovaW`, `NovaV`, `ControlRepo`). |
| `nosih verify <FILE.nosihbundle>` | Verify cryptographic integrity and SHA-256 checksums of a `.nosihbundle` archive offline (also wrapped by `./scripts/verify-bundle.sh`). |

## Development Targets

```bash
make test              # Run Rust workspace tests
make contracts-test    # Run Foundry Solidity tests in contracts/
make contracts-deploy  # Deploy contracts using .env RPC & deployer key
make package-macos     # Build and zip Nosih.app locally on macOS
make clean             # Clean Rust, Foundry, and dist artifacts
```
