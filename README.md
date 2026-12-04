# NOSIH

**The Continuity Layer for Open-Source Software** — verifiable cross-fork lineage, portable contributor attribution, voluntary OpenFund revenue sharing, maintainer succession governance, and transaction archaeology in a single Rust binary + Solidity contract suite.

[Documentation Index](docs/INDEX.md) · [Architecture](docs/architecture/ARCHITECTURE.md) · [Smart Contracts](docs/04_NOSIH_SMART_CONTRACTS_CODETRACE_AND_DATA_LOGIC.md) · [Threat Model](docs/security/THREAT_MODEL.md) · [Testing Guide](docs/testing/TESTING.md) · [PS Alignment Matrix](docs/evaluation/PS_ALIGNMENT_MATRIX.md) · [Implementation Status](docs/evaluation/IMPLEMENTATION_STATUS.md) · [Demo Script](docs/demo/DEMO_SCRIPT.md) · [Security Policy](SECURITY.md) · [Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md)

## Problem Statement Alignment & Verification Matrix

NOSIH directly solves both **PS-BLK-02 (The Unfinished Internet)** and **PS-BLK-03 (Transaction Archaeology)** with verifiable on-chain contracts, pure-Rust analysis engines, and automated multi-layer test suites:

| Problem Statement Objective | Concrete Implementation | Automated Verification |
|---|---|---|
| **PS-BLK-02: Permanent Project Identity & Fork Lineage** | `contracts/src/ProjectRegistry.sol`, `crates/nosih-core/src/graph.rs`, `ui/graph.js` | `crates/nosih-core/tests/integration_lineage_archaeology.rs`, `contracts/test/NosihInvariants.t.sol` |
| **PS-BLK-02: Detached Fork & Vendored Copy Detection** | `crates/nosih-codetrace/src/{normalizer,winnow,scanner}.rs`, `contracts/src/ReuseClaims.sol` | `crates/nosih-codetrace/tests/integration_codetrace.rs` |
| **PS-BLK-02: Voluntary Revenue Sharing & Licence Boundary** | `contracts/src/{AgreementManager,RevenueVault,PayoutDistributor}.sol`, `crates/nosih-core/src/attribution.rs` | `contracts/test/NosihFuzzAndUnit.t.sol`, `contracts/test/NosihInvariants.t.sol` |
| **PS-BLK-02: Challenge-Windowed Maintainer Succession** | `contracts/src/SuccessionManager.sol`, `crates/nosih-core/src/risk.rs` | `contracts/test/NosihInvariants.t.sol`, `crates/nosih-core/tests/integration_lineage_archaeology.rs` |
| **PS-BLK-03: Grant-to-Code Transaction Archaeology & Counterfactuals** | `crates/nosih-core/src/archaeology.rs`, `crates/nosih-export/src/{bundler,verifier}.rs`, `contracts/src/ExportAnchor.sol` | `crates/nosih-export/tests/integration_bundle_roundtrip.rs`, `contracts/test/NosihFuzzAndUnit.t.sol` |
| **Zero-Dependency Cryptography, Vault Security & WCAG 2.1 AA UI** | `crates/nosih-env/src/vault.rs`, `ui/web3.js`, `ui/a11y.js`, `crates/nosih-app/src/routes.rs` | `crates/nosih-env/tests/integration_env_vault.rs`, `tests/ui_web3_a11y.test.mjs` |

### Quick Multi-Layer Verification Commands

```bash
cargo test --workspace                 # Rust unit + 4 crate integration test suites
cd contracts && forge test -vv         # Solidity 11 invariants + 6 fuzz & unit tests
node --test tests/ui_web3_a11y.test.mjs # Pure-JS Keccak-256/ABI + WCAG 2.1 AA tests
```

## 1. Overview & Tagline

**NOSIH** (`Detect Lineage -> Attribute Credit -> Fund by Consent -> Continue Authority`) is an open-source governance and provenance runtime packaged as a single compiled Rust executable (`nosih`) with an embedded, zero-dependency web UI and 9 Foundry Solidity contracts.

## 2. Problem Statement (`PS-BLK-02` & `PS-BLK-03`)

Modern Git hosting preserves point-in-time snapshots of source code, but breaks down across two systemic open-source failures:

- **PS-BLK-02 — The Unfinished Internet (Open-Source Continuity):** When repositories are forked, copied with stripped Git history, vendored into commercial products, or abandoned by an unreachable maintainer, ecosystems lose four essentials: **cross-fork lineage**, **portable contributor attribution**, **voluntary upstream funding**, and **verifiable maintainer succession**.
- **PS-BLK-03 — Software & Transaction Archaeology:** Open-source grant disbursements, treasury transfers, and downstream funding trails are frequently fragmented across wallets, repositories, and off-chain announcements. Without explicit provenance labeling, inferred links are easily conflated with on-chain verified facts, obscuring discrepancies between promised and executed grants.

> See the full judge-ready requirement-to-code traceability table in **[docs/evaluation/PS_ALIGNMENT_MATRIX.md](docs/evaluation/PS_ALIGNMENT_MATRIX.md)**.

## 3. The NOSIH Solution: Strict Three-Layer Separation

Open-source governance fails when technical detection is conflated with accusation or financial coercion. NOSIH enforces a hard architectural boundary between three epistemic layers:

| Layer | What It Holds | Who Can Create It | Creates Obligation? |
| :--- | :--- | :--- | :---: |
| **1. Evidence** | Recomputable technical facts: Winnowing k-gram fingerprints, normalized file hashes, SHA-256 `.nosihbundle` digests, on-chain receipts, and provenance labels (`On-chain verified`, `Source verified`, `Inferred`). | Anyone running the deterministic `nosih` / `nosih-codetrace` scanner | **No** |
| **2. Claims** | Typed, challengeable assertions (`ReuseClaims`, `AttributionRegistry`): reuse similarity scores, contributor attribution shares, and lineage links with a right of reply. | Detectors, maintainers, contributors | **No** |
| **3. Consent** | Voluntary bilateral or unilateral agreements (`AgreementManager`, `SuccessionManager`): revenue-sharing terms, succession policies, and successor acceptances. | **Only** explicitly named parties signing **EIP-712** typed data | **Yes** |

> **Golden Rule:** Detection creates **evidence** and **claims**, never financial obligations. A repository detected as reusing upstream code owes **zero** unless its operator explicitly signs a voluntary EIP-712 agreement.

## 4. Core Features

- **Paste-All `.env` Onboarding & Live Health Probes:** Paste an entire `.env` file into the UI, encrypt it locally with ChaCha20-Poly1305 (`~/.nosih/env.vault.json`), mask all secrets in API/UI views, and run 7 live subsystem probes before launch.
- **CodeTrace Reuse Detection (`nosih-codetrace`):** MOSS-style Winnowing fingerprinting, source code normalization, IDF weighting, and Noisy-OR signal aggregation against local directories, public GitHub repos, or built-in fixtures (`NovaW`, `NovaV`, `ControlRepo`).
- **On-Chain Governance & Voluntary Economics (`contracts/`):** 9 Solidity `0.8.24` contracts enforcing 18 Foundry tests (12 invariants + 6 fuzz/unit tests)—no payouts without an accepted agreement, exact basis-point splits, no sub-fork inheritance, succession inactivity challenge windows, unauthorized settler revert guards, and anti-double-claim Merkle proofs.
- **Software & Transaction Archaeology (`nosih-core`):** Tracks promised vs. executed grant flows and labels every finding explicitly as `On-chain verified`, `Source verified`, or `Inferred`.
- **Offline-Verifiable Provenance Bundles (`nosih-export`):** Generates deterministic `.nosihbundle` ZIP archives containing `manifest.json`, per-file SHA-256 digests, and a domain-separated `nosih-bundle-root-v1` root hash verifiable completely offline via `nosih verify` or `./scripts/verify-bundle.sh`.
- **Zero-Dependency Embedded Instrument UI (`ui/`):** Pure HTML/CSS/ES6 JavaScript (including pure-JS Ethereum Keccak-256 and Solidity ABI encoding/decoding in `ui/web3.js`) compiled directly into the `nosih` binary via `rust-embed`.

## 5. Architecture Overview

NOSIH runs as a local-first single binary (`nosih`) exposing an Axum HTTP API (`/api/*`) and serving the embedded web UI at `http://127.0.0.1:7878`. It operates cleanly in **Judge Simulation Mode** (offline deterministic Nova-family seed state + persona switching) or **Live On-Chain Mode** (connecting via EIP-1193 browser wallet and direct EVM JSON-RPC `eth_getTransactionReceipt` / `eth_getLogs` sync against Foundry Anvil or any EVM RPC).

## 6. System Architecture Diagram

```mermaid
flowchart TB
    User["Developer / Judge / Maintainer Browser"]
    CLI["Clap CLI (nosih serve / dev / env check / scan / verify)"]

    subgraph Binary["Single Rust Binary (crates/nosih-app)"]
        UI["Embedded Zero-Dep UI (ui/ via rust-embed: app.js, graph.js, viz.js, web3.js)"]
        API["Axum HTTP Server (27 /api/* routes + SPA fallback)"]
        Sync["EVM JSON-RPC Sync (sync.rs: tx receipt & eth_getLogs)"]
        Core["nosih-core (Lineage Graph, Attribution, OpenFund, Risk, Archaeology)"]
        Env["nosih-env (.env Parser, 7-Probe Checker, ChaCha20-Poly1305 Vault)"]
        CodeTrace["nosih-codetrace (Normalizer, Winnowing, IDF, Noisy-OR Scanner)"]
        Export["nosih-export (.nosihbundle ZIP Bundler & Offline Verifier)"]
    end

    subgraph Chain["Foundry EVM Contracts (contracts/src/)"]
        PR["ProjectRegistry"]
        AR["AttributionRegistry"]
        RC["ReuseClaims"]
        AM["AgreementManager"]
        RV["RevenueVault + MockTINR"]
        PD["PayoutDistributor"]
        SM["SuccessionManager"]
        EA["ExportAnchor"]
    end

    Scripts["Helper Scripts (deploy-local.sh, verify-bundle.sh, build-macos-app.sh)"]
    Ext["External Services (Optional: GitHub API, IPFS/Pinata, Discord/SMTP)"]

    User -->|"HTTP 127.0.0.1:7878"| UI
    User -->|"EIP-1193 Wallet Tx"| Chain
    UI -->|"REST /api/*"| API
    CLI --> API
    CLI --> Env
    CLI --> CodeTrace
    CLI --> Export
    API --> Core
    API --> Env
    API --> CodeTrace
    API --> Export
    API --> Sync
    Sync -->|"JSON-RPC"| Chain
    Env -->|"Health Probes"| Ext
    CodeTrace -->|"Repo Fetch"| Ext
    Scripts -->|"forge script DeployNosih.s.sol"| Chain
    Scripts -->|"Offline SHA-256 Check"| Export
```

## 7. Module Breakdown

| Module / Directory | Responsibility |
| :--- | :--- |
| `crates/nosih-core` | Core domain types, Nova-family deterministic seed data, lineage graph & diffing, contributor attribution, OpenFund split math, maintainer risk radar, and PS-BLK-03 archaeology models. |
| `crates/nosih-env` | `.env` blob parser with line diagnostics, typed 7-group `NosihConfig` with secret masking and contract address aliases, live subsystem health checks, and ChaCha20-Poly1305 encrypted local vault. |
| `crates/nosih-codetrace` | Identifier normalizer, MOSS-style Winnowing fingerprinter, IDF/Noisy-OR signal scorer, and local/GitHub/fixture scanner. |
| `crates/nosih-export` | Deterministic `.nosihbundle` ZIP creator and offline SHA-256 / `nosih-bundle-root-v1` verifier. |
| `crates/nosih-app` | Main `nosih` binary: Clap CLI, Axum router (27 API routes), `rust-embed` asset server, in-memory `AppState`, and EVM JSON-RPC receipt/log synchronization. |
| `contracts/src` | 9 deployable Solidity contracts (`ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`, `MockTINR`) + shared `NosihCrypto.sol` library. |
| `ui/` | Embedded vanilla HTML/CSS/JS frontend (`index.html`, `styles.css`, `app.js`, `graph.js`, `viz.js`, `web3.js`). |
| `scripts/` | `deploy-local.sh` (Anvil deploy), `verify-bundle.sh` (offline verifier with Python 3 / `jq` fallback), and `build-macos-app.sh` (macOS `.app` packager). |

## 8. Technology Stack

Verified directly from `Cargo.toml`, `contracts/foundry.toml`, and `ui/`:

- **Backend & CLI (Rust, Edition 2021):** `tokio 1.40`, `axum 0.7`, `tower-http 0.5`, `clap 4.5`, `reqwest 0.12` (`rustls-tls`), `serde` / `serde_json 1.0`, `rust-embed 8.5`, `mime_guess 2.0`, `chacha20poly1305 0.10`, `sha2 0.10`, `hex 0.4`, `zip 2.2`, `base64 0.22`, `chrono 0.4`, `uuid 1.10`, `tracing 0.1`.
- **Smart Contracts (Foundry):** Solidity `0.8.24`, EVM target `cancun`, `via_ir = true`, `optimizer_runs = 200`, zero external Solidity library dependencies.
- **Frontend (`ui/`):** Vanilla HTML5, CSS3 (Graphite & Paper themes), ES6 JavaScript (`app.js`, `graph.js`, `viz.js`, `web3.js` with pure-JS Ethereum Keccak-256 and Solidity ABI codec). Zero npm/Node build step and zero external CDN dependencies.
- **CI/CD:** GitHub Actions (`.github/workflows/ci.yml` and `.github/workflows/release.yml`).

## 9. Repository Structure

```text
nosih/
├── Cargo.toml                      # Rust workspace manifest (5 crates, Apache-2.0)
├── Makefile                        # Build, test, contract deploy, and macOS packaging targets
├── .env.example                    # Complete 8-section environment template
├── README.md                       # Project landing page
├── LICENSE                         # Apache License Version 2.0
├── SECURITY.md                     # Vulnerability reporting & credential hygiene policy
├── CONTRIBUTING.md                 # Contribution & testing standards
├── CHANGELOG.md                    # Release history (Keep a Changelog)
├── .github/workflows/
│   ├── ci.yml                      # Rust check/test + Foundry build/test
│   └── release.yml                 # Cross-platform macOS, Linux, Windows builds + SHA256SUMS
├── crates/
│   ├── nosih-core/                 # Graph, attribution, risk, archaeology, seed data
│   ├── nosih-env/                  # .env parser, 7-probe checker, encrypted vault
│   ├── nosih-codetrace/            # Winnowing, normalizer, signals, repo scanner
│   ├── nosih-export/               # .nosihbundle ZIP bundler & offline verifier
│   └── nosih-app/                  # `nosih` binary (Axum server, Clap CLI, rust-embed UI)
├── contracts/
│   ├── foundry.toml                # Solc 0.8.24, Cancun EVM, via-IR config
│   ├── src/                        # 9 core contracts + NosihCrypto.sol
│   ├── script/DeployNosih.s.sol    # Zero-dependency Foundry deployment script
│   └── test/NosihInvariants.t.sol  # 18 Foundry tests (12 invariants + 6 fuzz/unit tests)
├── ui/                             # Embedded zero-dependency web UI
├── scripts/                        # deploy-local.sh, verify-bundle.sh, build-macos-app.sh
└── docs/
    ├── INDEX.md                    # Central documentation hub
    ├── 01_NOSIH_...md .. 06_...md  # Original architecture, PRD, and UI/viz specs
    ├── architecture/               # System & smart-contract architecture docs
    ├── security/                   # Threat model & security checklists
    ├── testing/                    # Testing guide
    ├── evaluation/                 # Implementation status & traceability
    └── demo/                       # Walkthrough & judge demo script
```

## 10. Prerequisites

- **Running pre-built binaries:** No toolchain required (browser only).
- **Building from source:** Rust stable toolchain (`rustc` + `cargo`, edition 2021) via [rustup](https://rustup.rs/).
- **Smart-contract tests & local chain:** [Foundry](https://book.getfoundry.sh/getting-started/installation) (`forge`, `anvil`, `cast`).
- **Optional utilities:** `node` (for `node --check ui/*.js` syntax checks), `python3` or `jq` (fallback verification in `scripts/verify-bundle.sh`), `make`.

## 11. Installation

### Option A: Download from GitHub Releases (Recommended)

Every push to `main` and every `v*` tag publishes pre-built binaries with `SHA256SUMS.txt` via `.github/workflows/release.yml`:

| Platform | Release Assets | Quick Launch |
| :--- | :--- | :--- |
| **macOS (Apple Silicon)** | `Nosih-macos-arm64.dmg`, `Nosih-macos-arm64.app.zip`, `nosih-macos-arm64.tar.gz` | Open `.dmg` (or unzip `.app.zip`) and launch `Nosih.app` — starts `nosih serve` and opens `http://127.0.0.1:7878`. |
| **macOS (Intel)** | `Nosih-macos-x86_64.dmg`, `Nosih-macos-x86_64.app.zip`, `nosih-macos-x86_64.tar.gz` | Open `.dmg` (or unzip `.app.zip`) and launch `Nosih.app`. |
| **Linux (x86_64)** | `nosih-linux-x86_64.deb`, `nosih-linux-x86_64.tar.gz`, `nosih-linux-x86_64` | Install with `sudo dpkg -i nosih-linux-x86_64.deb` then run `nosih serve` (or extract tarball and run `./nosih serve`). |
| **Windows (x86_64)** | `nosih-windows-x86_64.exe`, `nosih-windows-x86_64.zip` | Run `nosih-windows-x86_64.exe serve` in PowerShell/Command Prompt and open `http://127.0.0.1:7878`. |

Verify downloads against `SHA256SUMS.txt` before executing:
```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

### Option B: Build from Source

```bash
git clone https://github.com/<your-org>/<your-repo>.git
cd nosih
cargo build --workspace --release
./target/release/nosih serve
```

## 12. Local Development

```bash
# Copy environment template
cp .env.example .env

# Launch dev mode (checks local Foundry anvil/forge, then starts server on 127.0.0.1:7878)
cargo run --bin nosih -- dev

# Or use Makefile shortcuts
make build             # cargo build --workspace --release
make run               # cargo run --bin nosih -- serve
make package-macos     # Build and archive dist/Nosih.app + .app.zip on macOS
make clean             # Clean Rust, Foundry, and dist artifacts
```

Because `ui/` is embedded via `rust-embed`, rebuild/restart `cargo run --bin nosih -- serve` after editing frontend files so changes are picked up.

## 13. Configuration Guide

Configuration is organized into 8 sections in `.env.example` (mapped into 7 typed groups inside `nosih-env/src/config.rs`):

| Group | Key Variables | Purpose |
| :--- | :--- | :--- |
| **1. EVM RPC & Network** | `EVM_RPC_URL`, `EVM_CHAIN_ID`, `DEPLOYER_ADDRESS`, `DEPLOYER_PRIVATE_KEY` | Local Anvil or testnet/mainnet RPC endpoint and deployer identity. |
| **2. Smart Contracts (9 slots)** | `CONTRACT_PROJECT_REGISTRY`, `CONTRACT_LINEAGE_GRAPH`, `CONTRACT_ATTRIBUTION_LEDGER`, `CONTRACT_REVENUE_SPLITTER`, `CONTRACT_SUCCESSION_VAULT`, `CONTRACT_AGREEMENT_ESCROW`, `CONTRACT_ATTESTATION_HUB`, `CONTRACT_CODETRACE_ORACLE`, `CONTRACT_GOVERNANCE_TIMELOCK` | Deployed protocol addresses. `nosih-env` also accepts `DeployNosih.s.sol` names (`CONTRACT_EXPORT_ANCHOR`, `CONTRACT_ATTRIBUTION_REGISTRY`, `CONTRACT_PAYOUT_DISTRIBUTOR`, `CONTRACT_SUCCESSION_MANAGER`, `CONTRACT_AGREEMENT_MANAGER`, `CONTRACT_REVENUE_VAULT`, `CONTRACT_REUSE_CLAIMS`, `CONTRACT_MOCK_TINR`) and `*_ADDRESS` aliases. |
| **3. IPFS & Pinata** | `IPFS_API_URL`, `IPFS_GATEWAY_URL`, `PINATA_JWT` | Optional content-addressed archival storage. |
| **4. Database & Server** | `DATABASE_URL`, `LOCAL_CACHE_PATH`, `NOSIH_HOST`, `NOSIH_PORT`, `BIND_ADDR` | Local data directories and HTTP bind address (default `127.0.0.1:7878`). |
| **5. GitHub Integration** | `GITHUB_PAT`, `GITHUB_APP_ID`, `GITHUB_WEBHOOK_SECRET`, `GITHUB_APP_PRIVATE_KEY` | Optional GitHub API access for live repository scanning. |
| **6. CodeTrace Engine** | `CODETRACE_WORKERS`, `CODETRACE_CACHE_DIR`, `CODETRACE_MIN_SIMILARITY` | Scanner concurrency, cache path, and similarity threshold (`0.35` default). |
| **7. Notifications** | `DISCORD_WEBHOOK_URL`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `SMTP_FROM` | Optional webhook and email alerting channels. |
| **8. App Mode & Vault** | `NOSIH_DEMO_MODE`, `ENCRYPTION_MASTER_KEY`, `RUST_LOG` | Toggle demo mode (`true` by default), set vault encryption key, and set tracing log level. |

### Paste-All `.env` UI Flow

On first launch (`http://127.0.0.1:7878`), the 3-step onboarding overlay lets you:
1. **Paste `.env` All At Once** (or click **Load Local Demo .env Template**) and optionally check **Encrypt & save locally** (saved to `~/.nosih/env.vault.json`).
2. **Run System Checks** across 7 live probes (RPC, contracts, IPFS/Pinata, GitHub, local cache, CodeTrace, notifications).
3. **Sign-In & Launch** with an EIP-1193 wallet or local demo persona.

## 14. Available CLI Commands

Exact Clap subcommands defined in `crates/nosih-app/src/main.rs` (running `nosih` with no arguments defaults to `nosih serve`):

| Command | Options | Description |
| :--- | :--- | :--- |
| `nosih serve` | `--bind <ADDR>`, `--no-open` | Start the local Axum HTTP server and embedded UI (defaults to `BIND_ADDR` or `127.0.0.1:7878`) and open the default browser unless `--no-open` is passed. |
| `nosih dev` | `--bind <ADDR>`, `--no-open` | Check for local Foundry `anvil` and `forge`, print toolchain status, and launch `nosih serve`. |
| `nosih env check` | `--file <PATH>` | Parse a `.env` file (default `.env`), print parse diagnostics, run all live subsystem checks as JSON, and exit `1` if not ready for sign-in. |
| `nosih scan <TARGET>` | `--parent <NAME>` | Run CodeTrace reuse analysis against a local directory, GitHub URL, or built-in fixture (`NovaW`, `NovaV`, `ControlRepo`) compared to `--parent` (default `nova`). |
| `nosih verify <BUNDLE>` | — | Verify a `.nosihbundle` ZIP archive offline (exits `0` if all SHA-256 digests and root hash pass, `1` otherwise). Also wrapped by `./scripts/verify-bundle.sh`. |

## 15. Testing Instructions

Run the full Rust workspace test suite and Foundry smart-contract invariant suite:

```bash
# Rust workspace (compile check + unit/integration tests across all 5 crates)
cargo check --workspace
cargo test --workspace

# Solidity smart contracts (compiles 0.8.24 + runs 11 tested invariants / 18 Foundry tests)
cd contracts && forge test -vv

# Optional: syntax-check embedded UI JavaScript files
node --check ui/app.js && node --check ui/graph.js && node --check ui/viz.js && node --check ui/web3.js
```

Or via `make`:
```bash
make test
make contracts-test
```

See [docs/testing/TESTING.md](docs/testing/TESTING.md) for detailed test coverage and verification procedures.

## 16. Smart-Contract Deployment

All 9 contracts (`MockTINR`, `ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`) are deployed and wired automatically by `contracts/script/DeployNosih.s.sol`.

### Local Anvil Deployment

```bash
# Terminal 1: start local EVM node (Chain ID 31337, RPC http://127.0.0.1:8545)
anvil

# Terminal 2: deploy all 9 contracts using default Anvil account #0
./scripts/deploy-local.sh
```

`DeployNosih.s.sol` wires `ProjectRegistry.setSuccessionManager`, `RevenueVault.setPayoutDistributor`, and `PayoutDistributor.setAuthorizedVault`, then prints a ready-to-paste `.env` block (`CONTRACT_*=0x...`).

### Custom RPC Deployment

```bash
# Uses EVM_RPC_URL and DEPLOYER_PRIVATE_KEY from .env or shell environment
make contracts-deploy
```

## 17. Demo Instructions

Follow [docs/demo/DEMO_SCRIPT.md](docs/demo/DEMO_SCRIPT.md) for the complete walkthrough. Two modes are supported out of the box:

### Mode A: Judge Simulation Mode (Zero External Dependencies)

1. Run `cargo run --bin nosih -- serve` (or launch the pre-built `nosih` binary).
2. In Step 1 of the onboarding gate, click **Load Local Demo .env Template** and **Save & Parse .env**.
3. Run **System Checks** (Step 2), then select a demo persona in Step 3 to enter the workspace pre-loaded with the Nova family lineage graph, CodeTrace fixtures (`NovaW`, `NovaV`, `ControlRepo`), OpenFund split simulator, succession timeline controls, PS-BLK-03 archaeology view, and `.nosihbundle` export/verify tools.

### Mode B: Live On-Chain Anvil Mode

1. Start `anvil` in Terminal 1 (`http://127.0.0.1:8545`, Chain ID `31337`).
2. Run `./scripts/deploy-local.sh` in Terminal 2 and copy the printed `CONTRACT_*=0x...` addresses.
3. Run `cargo run --bin nosih -- dev` in Terminal 3.
4. Paste `.env.example` with `NOSIH_DEMO_MODE=false` and the deployed `CONTRACT_*` addresses into Step 1, run **System Checks** (verifying live bytecode on all 9 contracts), connect an EIP-1193 wallet configured for Anvil (`Chain ID 31337`), and execute real on-chain registrations, agreements, payouts, succession pings, and receipt/log syncs (`/api/tx/verify`, `/api/chain/sync`).

## 18. Security Limitations

NOSIH `0.1.0` is an early-stage open-source implementation with known security boundaries that operators must understand before use:

- **No Third-Party Security Audit:** Neither the Solidity contracts nor the Rust crates have been independently audited. Do not deploy to mainnet with real funds.
- **Local Vault Key Derivation:** `nosih-env` encrypts `~/.nosih/env.vault.json` with ChaCha20-Poly1305 using single-round `SHA-256(master_key)` rather than a memory-hard KDF (Argon2id/scrypt). If `ENCRYPTION_MASTER_KEY` is unset, it stores an unencrypted machine-local fallback key at `~/.nosih/local.key`.
- **Localhost-Only HTTP Trust Model:** `nosih serve` binds to `127.0.0.1:7878` over plain HTTP without TLS or multi-user session authentication. Do not expose it directly to untrusted networks.
- **In-Memory Runtime State:** Although `DATABASE_URL` is parsed in configuration, runtime graph/ledger state is currently held in memory and resets on restart (re-populated from deterministic seed data or on-chain `eth_getLogs` sync).
- **Simulation Mode Persona Switching:** `POST /api/auth/switch-persona` intentionally bypasses cryptographic signatures when demo mode is active.

See [SECURITY.md](SECURITY.md) and [docs/security/THREAT_MODEL.md](docs/security/THREAT_MODEL.md) for reporting procedures and mitigation guidance.

## 19. Current Implementation Status

Core Rust crates, CLI subcommands, 9 Solidity contracts with invariant tests, embedded zero-dependency UI, and cross-platform GitHub Release packaging are implemented and tested at `v0.1.0`. See [docs/evaluation/PS_ALIGNMENT_MATRIX.md](docs/evaluation/PS_ALIGNMENT_MATRIX.md) for judge-ready PS-BLK-02 / PS-BLK-03 requirement traceability and [docs/evaluation/IMPLEMENTATION_STATUS.md](docs/evaluation/IMPLEMENTATION_STATUS.md) for a detailed matrix of implemented vs. planned capabilities and known gaps.

## 20. Roadmap

- **Persistent Storage Backend:** Wire `DATABASE_URL` to SQLite/PostgreSQL persistence for event-sourced ledger state across restarts.
- **Vault Hardening:** Upgrade `nosih-env` key derivation from `SHA-256` to Argon2id with per-vault random salt and OS keychain integration.
- **AST-Aware CodeTrace:** Add optional `tree-sitter` structural AST hashing alongside the pure-Rust Winnowing normalizer.
- **Automated On-Chain Indexer:** Background event listener and Merkle proof generator for continuous `PayoutDistributor` epochs.
- **Independent Security Review:** Formal external audit of `contracts/src/*.sol` prior to any mainnet deployment.

## 21. Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) for Rust (`cargo check`, `cargo test`), Solidity (`forge test -vv`), JavaScript (`node --check`), commit message, and pull request guidelines.

## 22. License

NOSIH is licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE) for the full license text. *(Note: Solidity contract files under `contracts/` currently carry `SPDX-License-Identifier: MIT` headers.)*
