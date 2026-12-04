# NOSIH System Architecture

NOSIH (**The Continuity Layer for Open-Source Software**) is a local-first, single-binary Rust application (`nosih`) paired with a 10-file Solidity contract suite (`contracts/src/*.sol`) and a zero-dependency vanilla JavaScript/SVG/Canvas UI (`ui/`) embedded directly into the compiled binary via `rust-embed`.

This document reflects the verified implementation in this repository as of workspace version `0.1.0` (Rust edition `2021`, Solidity `^0.8.24`).

---

## 1. High-Level System Architecture & Trust Boundaries

The system is organized into five clear trust boundaries:

1. **Browser Client (Untrusted / User-Signed)**: Serves the embedded SPA (`ui/index.html`, `ui/app.js`, `ui/graph.js`, `ui/viz.js`, `ui/web3.js`, `ui/styles.css`). In Live On-Chain Mode, `ui/web3.js` encodes Solidity calldata in pure JavaScript (Keccak-256 + ABI encoder) and delegates signing exclusively to an EIP-1193 wallet (`window.ethereum`); private keys are never sent to the Rust backend for user-initiated wallet transactions.
2. **Local Single-Binary Runtime (`nosih-app`, default `127.0.0.1:7878`)**: Runs an Axum HTTP server and Clap CLI (`serve`, `dev`, `env check`, `scan`, `verify`), hosts the in-memory `AppState` event ledger (`RwLock<Vec<EventEnvelope>>`), verifies client-submitted transaction hashes against the configured EVM JSON-RPC (`eth_getTransactionReceipt`), and enforces strict provenance separation between `OnChain`, `Attested`, and `Simulated` events.
3. **Local Encrypted Storage (`~/.nosih/` or `./.nosih-data/`)**: Persists pasted `.env` secrets encrypted at rest with `ChaCha20-Poly1305` (`env.vault.json`) keyed by `SHA-256(ENCRYPTION_MASTER_KEY)` or a machine-local fallback seed (`local.key`).
4. **EVM Blockchain & Smart Contract Layer (`contracts/src/*.sol`)**: Authoritative on-chain state machine for project/fork identity, EIP-712 attribution cosigning, voluntary revenue agreements, 7-day escrowed revenue splits, Merkle pull-claim payouts, reuse claims, maintainer succession custody, and export root anchoring.
5. **External Read/Pin Services (Optional, 5-Second Probe Timeout)**: EVM JSON-RPC (`eth_chainId`, `eth_blockNumber`, `eth_getCode`, `eth_getTransactionReceipt`, `eth_getLogs`, and localhost `evm_increaseTime`/`evm_mine`), IPFS/Pinata (`api.pinata.cloud/data/testAuthentication` or Kubo `/api/v0/id`), and GitHub REST API (`api.github.com`).

```mermaid
flowchart TB
    subgraph Browser["Browser Client (Embedded SPA via rust-embed)"]
        UI["ui/index.html + ui/app.js (Controller)"]
        GraphCanvas["ui/graph.js (2D/3D Canvas DAG)"]
        VizSVG["ui/viz.js (Sankey, Treemap, Gantt, Risk Matrix)"]
        Web3JS["ui/web3.js (Pure-JS Keccak-256 & ABI Encoder)"]
        Wallet["EIP-1193 Wallet (window.ethereum)"]
        UI --> GraphCanvas
        UI --> VizSVG
        UI --> Web3JS
        Web3JS --> Wallet
    end

    subgraph Runtime["Local Rust Binary: nosih (crates/nosih-app, 127.0.0.1:7878)"]
        CLI["main.rs (Clap CLI: serve, dev, env, scan, verify)"]
        Router["routes.rs (Axum REST API + CORS)"]
        Assets["assets.rs (UiAssets rust-embed ../../ui/)"]
        State["state.rs (AppState: RwLock Event Log, AuthSession, Clock Offset)"]
        Sync["sync.rs (RPC Receipt Verify, eth_getLogs, Anvil Time Sync)"]

        Core["nosih-core (Pure Event Reducer, Attribution, Risk, Archaeology)"]
        Env["nosih-env (.env Parser, ChaCha20-Poly1305 Vault, 7 Health Probes)"]
        Trace["nosih-codetrace (Normalizer, MOSS Winnowing, Noisy-OR Scanner)"]
        Export["nosih-export (.nosihbundle ZIP Bundler & Offline Verifier)"]

        CLI --> Router
        Router --> Assets
        Router --> State
        Router --> Sync
        Router --> Core
        Router --> Env
        Router --> Trace
        Router --> Export
        Export --> Core
    end

    subgraph LocalDisk["Local Filesystem (~/.nosih/ or ./.nosih-data/)"]
        Vault["env.vault.json (ChaCha20-Poly1305 AEAD)"]
        LocalKey["local.key (Fallback 32-byte Seed)"]
        Bundle[".nosihbundle ZIP Archive"]
    end

    subgraph EVM["EVM Network (Anvil Localhost / Testnet / Mainnet)"]
        PR["ProjectRegistry.sol"]
        AR["AttributionRegistry.sol"]
        AM["AgreementManager.sol"]
        RV["RevenueVault.sol"]
        PD["PayoutDistributor.sol"]
        RC["ReuseClaims.sol"]
        SM["SuccessionManager.sol"]
        EA["ExportAnchor.sol"]
        TINR["MockTINR.sol"]
        Crypto["NosihCrypto.sol (ReentrancyGuard, MerkleProof, ECDSA, EIP712)"]

        AR --> PR
        AR --> Crypto
        AM --> PR
        RV --> PR
        RV --> AM
        RV --> TINR
        RV --> PD
        RV --> Crypto
        PD --> TINR
        PD --> Crypto
        RC --> PR
        SM --> PR
        EA --> PR
    end

    subgraph External["External APIs (Optional / Probed)"]
        IPFS["IPFS Kubo / Pinata API"]
        GitHub["GitHub REST API"]
    end

    UI <-->|"HTTP JSON (/api/*)"| Router
    Wallet -->|"Signed eth_sendTransaction"| EVM
    Sync <-->|"JSON-RPC (eth_getTransactionReceipt, eth_getLogs, evm_increaseTime)"| EVM
    Env <-->|"Read/Write AEAD"| Vault
    Env -.->|"Fallback Key"| LocalKey
    Env -->|"Live Async Probes"| EVM
    Env -->|"Live Async Probes"| IPFS
    Env -->|"Live Async Probes"| GitHub
    Trace -.->|"Public Repo Tree API (Fallback Offline)"| GitHub
    Export -->|"Write / Offline Verify"| Bundle
```

---

## 2. Single-Binary Workspace Architecture

The root `Cargo.toml` defines a 5-crate Rust workspace (`resolver = "2"`):

| Crate | Role | Key Architectural Characteristic |
|---|---|---|
| `nosih-core` | Pure domain model & deterministic state engine | Zero async/HTTP/FS dependencies (`serde`, `serde_json`, `sha2`, `hex` only). Houses `fold_events_until`, `diff_states`, `state_root`, `compute_inherited_credit`, `split_revenue_bps`, `build_merkle_distribution`, `compute_risk_radar`, `seed_nova_family`, and Transaction Archaeology (`archaeology.rs`). |
| `nosih-env` | Configuration ingestion, AEAD vault & live diagnostics | Parses raw `.env` blobs with line-level diagnostics (`parser.rs`), maps variables & legacy/deployed contract aliases (`config.rs`), encrypts/decrypts at rest via `ChaCha20-Poly1305` (`vault.rs`), and executes 7 live subsystem probes with 5-second timeouts (`checker.rs`). |
| `nosih-codetrace` | Forensic code reuse detection engine | Strips comments and alpha-normalizes identifiers (`normalizer.rs`), computes MOSS Winnowing fingerprints (`k = 12`, `w = 10`, rightmost-minimum tie-breaking) with IDF rarity weighting (`winnow.rs`), aggregates signals via Noisy-OR into Tiers A–F (`signals.rs`), and supports built-in offline fixtures, local directory walks, and GitHub tree scans (`scanner.rs`). |
| `nosih-export` | Deterministic archival bundler & offline verifier | Generates `.nosihbundle` ZIP archives (`bundler.rs`) containing `manifest.json`, `graph/graph.json`, `graph/graph.graphml`, `graph/family.mmd`, `events/events.ndjson`, `events/events.csv`, `verify/README.md`, and `verify/verify.sh`, and verifies archives completely offline (`verifier.rs`). |
| `nosih-app` | Executable binary (`nosih`), Axum server & Clap CLI | Embeds `../../ui/` via `rust-embed` (`assets.rs`), exposes 27 REST API routes (`routes.rs`), manages `AppState` (`state.rs`), and bridges EVM JSON-RPC receipt verification, `eth_getLogs` sync, and local Anvil clock advancement (`sync.rs`). |

### Smart Contract Suite (`contracts/src/*.sol`)

The Solidity layer contains **10 source files** compiled with Foundry (`pragma solidity ^0.8.24`, zero external OpenZeppelin imports):

- **1 shared inline cryptographic & security module**: `NosihCrypto.sol` (`ReentrancyGuard`, `MerkleProof`, `ECDSA` with EIP-2 malleability guard, `EIP712`).
- **9 deployable contracts** wired by `contracts/script/DeployNosih.s.sol` (and invoked via `scripts/deploy-local.sh`):
  1. `MockTINR.sol` — Test INR ERC-20 (`tINR`, 18 decimals) with public `mint`.
  2. `ProjectRegistry.sol` — Root project and fork registration, release fingerprint anchoring, and `SuccessionManager`-gated `setMaintainer`.
  3. `AttributionRegistry.sol` — Versioned attribution Merkle roots + IPFS CIDs, EIP-712 contributor `cosign`, and `contestAttribution`.
  4. `AgreementManager.sol` — Voluntary revenue-sharing state machine (`None`, `Proposed`, `Accepted`, `Declined`, `Independent`, `Amended`, `Terminated`) keyed strictly by `keccak256(abi.encodePacked(childId, parentId))` so agreements never auto-inherit to sub-forks.
  5. `RevenueVault.sol` — Escrows ERC-20 revenue strictly under an active `AgreementManager` entry with a `7 days` dispute window (`payDirect`, `reportAttestedRevenue`, `simulateDemoRevenue`, `disputeRevenue`, `settleRevenue`, `settleToDistributor`).
  6. `PayoutDistributor.sol` — Gas-efficient pull-claim Merkle distributor with 256-bit word bitmap (`_claimedBitMap`) double-claim protection and `ReentrancyGuard`.
  7. `ReuseClaims.sol` — Evidence-backed reuse claim ledger (`Open`, `Acknowledged`, `Disputed`, `Superseded`) with a `14 days` reply window.
  8. `SuccessionManager.sol` — Maintainer continuity protocol with designated successors, `acceptRole`, `ping`, capped `60 days` vacation windows, `flagInactive`, `challenge`, and `claimMaintainer`.
  9. `ExportAnchor.sol` — On-chain anchoring of deterministic `.nosihbundle` roots per project.

### Scripts & CI/CD

- **Scripts (`scripts/`)**:
  - `deploy-local.sh`: Runs `forge script script/DeployNosih.s.sol:DeployNosih --broadcast` against local Anvil (`http://127.0.0.1:8545` default) and prints ready-to-paste `CONTRACT_*` `.env` lines.
  - `build-macos-app.sh`: Packages `target/release/nosih` into a standalone macOS `Nosih.app` bundle (with launcher wrapper, `Info.plist`, and `.app.zip` archive).
  - `verify-bundle.sh`: Verifies `.nosihbundle` archives using `nosih verify`, falling back to an embedded Python 3 SHA-256 + `bundleRootHash` verifier or `jq` + `sha256sum`/`shasum`.
- **GitHub Actions (`.github/workflows/`)**:
  - `ci.yml`: Runs on every push and pull request with two parallel jobs: `rust-check-and-test` (`cargo check --workspace` and `cargo test --workspace`) and `solidity-foundry-test` (`forge build` and `forge test -vv` inside `contracts/`).
  - `release.yml`: Triggered on pushes to `main`/`master`, `v*` tags, or `workflow_dispatch`. Builds release binaries across 4 matrix targets (`macos-arm64`, `macos-x64`, `linux-x64`, `windows-x64`), packages `.dmg`/`.app.zip`/`.tar.gz`/`.deb`/`.exe`/`.zip`, generates `SHA256SUMS.txt`, and publishes a GitHub Release.

---

## 3. Core Architectural Principles

### 3.1 Event-Sourcing Model (`fold_events_until`)

All materialized lineage, attribution, agreement, revenue, succession, and CodeTrace views are derived deterministically from an append-only `Vec<EventEnvelope>` in `AppState`:

- **Canonical Ordering**: `nosih_core::graph::fold_events_until(events, until_ts)` filters events where `timestamp <= until_ts` (or all events if `None`), sorts deterministically by `(timestamp, seq, id)`, and folds each of the 31 `EventType` variants into a `GraphState` containing 19 `NodeType` and 9 `EdgeType` variants.
- **Deterministic State Root**: `GraphState::state_root()` hashes `"nosih-state-root-v1\n"` followed by all `BTreeMap`-ordered nodes (`N:<id>:<json>\n`) and edges (`E:<id>:<json>\n`) with SHA-256.
- **Time Machine & Diffs**: Passing any historical Unix timestamp `T` to `GET /api/graph?as_of=T` replays the exact graph state at `T`. `GET /api/graph/diff?from=T1&to=T2` runs `diff_states(&before, &after)` to compute added/removed/modified nodes and edges plus before/after `state_root` hashes.
- **No Fabricated On-Chain Claims**: `routes.rs::resolve_tx_provenance` checks any client-supplied `tx_hash` via `sync::verify_tx_receipt` (`eth_getTransactionReceipt`). Only receipts with status `0x1` (`TxStatus::Confirmed`) are recorded as `EventSource::OnChain` at `TrustLevel::L5`; missing, pending, reverted, or unreachable receipts remain `EventSource::Simulated` (never fabricating hashes).

### 3.2 Separation of Concerns: Evidence, Claims, and Voluntary Consent

NOSIH enforces strict architectural separation between three distinct layers so open-source license freedoms (Apache-2.0 / MIT) are never infringed:

1. **Evidence Layer (Forensic & Objective)**: `nosih-codetrace` (`normalizer.rs`, `winnow.rs`, `signals.rs`) and `nosih-core::archaeology` (`ProvenanceLabel::{OnChainVerified, SourceVerified, Inferred}`) produce reproducible hashes, Winnowing containment metrics, and labeled provenance edges. Evidence alone never moves funds or alters permissions.
2. **Claims Layer (Contestable & Time-Bounded)**: `ReuseClaims.sol` (14-day reply window) and `AttributionRegistry.sol` (`contestAttribution` + EIP-712 `cosign`) allow actors to publish, acknowledge, dispute, or supersede claims with IPFS evidence CIDs.
3. **Consent Layer (Explicit & Non-Inherited)**: `AgreementManager.sol` requires explicit child-maintainer `accept()` for revenue sharing, supports `declareIndependent()` and prospective-only `terminate()`, and keys agreements strictly by `(childId, parentId)` so sub-forks never inherit obligations. `RevenueVault.sol` reverts with `NoAcceptedAgreement()` if no accepted agreement exists for that exact pair.

### 3.3 Bootstrap & Readiness Gate

`AppState::bootstrap_stage()` enforces a 4-stage onboarding lifecycle reflected in `ui/index.html`:
`needs_env` → `needs_check` → `needs_signin` → `running`. On startup, `main.rs` attempts to decrypt `~/.nosih/env.vault.json` automatically; if successful, the server starts at `needs_check` (`preconfigured = true`).

---

## 4. Known Large Files & Future Decomposition Candidates

Inspection of the codebase confirms three monolithic files that currently concentrate multiple responsibilities and are clear candidates for future modularization (documented here for architectural transparency; not refactored):

| File | Verified Line Count | Current Responsibilities Concentrated in File | Recommended Future Split |
|---|---:|---|---|
| `ui/app.js` | 3,092 lines | Bootstrap/onboarding controller, demo universe seed, API client, Graph/Time Machine controls, OpenFund simulator UI, CodeTrace UI, Succession Console UI, Transaction Archaeology UI, Registry modals, and Wallet/Web3 orchestration | Split into ES modules (e.g., `api.js`, `onboarding.js`, `openfund.js`, `codetrace.js`, `succession.js`, `archaeology.js`, `registry.js`) while preserving zero-bundler browser compatibility. |
| `crates/nosih-app/src/routes.rs` | 2,208 lines | Router registration, `resolve_tx_provenance`, all 27 Axum HTTP handlers, request/response DTO structs, validation helpers, and idempotency cache handling | Split into `crates/nosih-app/src/routes/{mod.rs, env.rs, auth.rs, graph.rs, codetrace.rs, openfund.rs, succession.rs, archaeology.rs, registry.rs, export.rs, chain.rs}`. |
| `ui/styles.css` | 1,885 lines | Dual-theme CSS custom properties (`graphite` & `paper`), layout shell, onboarding modal, inspector drawer, graph HUD, SVG viz styles, archaeology tables, and responsive breakpoints | Split into layered stylesheets (`tokens.css`, `layout.css`, `components.css`, `viz.css`) or adopt CSS `@layer` organization. |
