# Nosih — Implementation Status & Spec-to-Code Audit (`v0.1.0`)

This document is an honest, evidence-based audit comparing the 6 architectural and product specification documents (`docs/01_...` through `docs/06_...`) against the actual `v0.1.0` source code in `crates/`, `contracts/`, `ui/`, `scripts/`, and `.github/workflows/`.

---

## 1. Status Label Definitions

Every feature below is classified using one of **5 exact status labels**:

- **`Implemented`** — Real working code exists in `v0.1.0`, wired end-to-end and verified in source.
- **`Partially implemented`** — Core mechanism exists in `v0.1.0`, but differs in scope, persistence, or depth from the full design specification.
- **`Demo or simulation only`** — Works interactively using seeded fixtures, local demo personas, or simulated state transitions without live external settlement/indexing.
- **`Planned`** — Specified in `docs/01`–`06` for future phases; not yet implemented in `v0.1.0`.
- **`Not verified`** — Implemented in source code, but lacks automated tests or live environment verification in this repository.

---

## 2. Spec-to-Code Status Matrix

| Area / Feature | Spec Reference | `v0.1.0` Status | Code Evidence & Notes |
| :--- | :--- | :--- | :--- |
| **9-Contract Solidity Suite + `NosihCrypto` + `MockTINR`** | `docs/01 §12.2`, `docs/04 §1` | `Implemented` | `contracts/src/*.sol` (Solidity `0.8.24`, `via_ir = true`), `contracts/script/DeployNosih.s.sol`, 11 tests in `contracts/test/NosihInvariants.t.sol`. |
| **Voluntary Consent & Licence Separation (`AgreementManager`, `RevenueVault`)** | `docs/01 §1.1`, `docs/02 Mod E`, `docs/04 §1.5–1.6` | `Implemented` | Enforced on-chain (`NoAcceptedAgreement`, non-inheritance to sub-forks, prospective termination) and in Rust (`POST /api/openfund/simulate`). |
| **Pull-Based Merkle Payouts (`PayoutDistributor` + Rust Merkle builder)** | `docs/02 Mod E`, `docs/04 §1.7` | `Implemented` | `contracts/src/PayoutDistributor.sol` (bitmap + `ReentrancyGuard`), `crates/nosih-core/src/attribution.rs` (`build_merkle_distribution`, `verify_merkle_proof`), tested in both Rust and Foundry. |
| **Succession State Machine (Inactivity, Challenge Window, Attacker Revert, Ping)** | `docs/02 Mod F`, `docs/04 §1.8` | `Implemented` | `contracts/src/SuccessionManager.sol` (invariants 4–6 tested), `crates/nosih-app/src/routes.rs` (`/api/succession/*`), `ui/viz.js` Gantt strip, Anvil clock sync (`advance_anvil_time`). |
| **Single-Binary Rust Server & Embedded UI (`rust-embed`)** | `docs/01 §4`, `docs/03 §7`, `docs/06 §2` | `Implemented` | `crates/nosih-app/src/main.rs`, `assets.rs`, `routes.rs` (27 REST endpoints, `127.0.0.1:7878`, CLI: `serve`, `dev`, `env check`, `scan`, `verify`). |
| **Paste-All `.env` Parser, Encrypted Vault & Live 7-Subsystem Probes** | `docs/01 §4.3`, `docs/03 §3`, `docs/06 §2.3` | `Implemented` | `crates/nosih-env/src/{parser,config,vault,checker}.rs` (ChaCha20-Poly1305 `~/.nosih/env.vault.json`, 9-contract `eth_getCode`, IPFS/GitHub/RPC probes). |
| **EIP-1193 Browser Wallet & Pure-JS Solidity ABI Encoder/Decoder** | `docs/01 §6`, `docs/06 §5` | `Implemented` | `ui/web3.js` (pure-JS Ethereum Keccak-256, ABI encoding for all contract methods, 41 custom error selectors, `eth_call` dry-run, receipt polling) + `crates/nosih-app/src/sync.rs` (`verify_tx_receipt`). |
| **Event-Sourced Graph Folding, Time Machine & Diff Engine** | `docs/02 Mod B`, `docs/04 §3` | `Partially implemented` | `crates/nosih-core/src/graph.rs` (`fold_events_until`, `diff_states`, deterministic `state_root()`) & `/api/graph`, `/api/graph/diff` are implemented; periodic 100-event snapshot checkpointing and hash-chained `prevEvent` pointers from `docs/04 §3.2–3.3` are not implemented. |
| **CodeTrace Reuse Detection Engine** | `docs/02 Mod D`, `docs/04 §2` | `Partially implemented` | Pure-Rust comment/identifier normalizer (`normalizer.rs`), MOSS Winnowing `k=12, w=10` + IDF (`winnow.rs`), Noisy-OR & Tiers A–F (`signals.rs`), local dir + public GitHub tree scan (`scanner.rs`) are implemented. Tree-sitter AST erasure, full 12-signal pipeline (`S1`–`S12`), `reproduce.sh`, and 8-mutation benchmark are `Planned`. |
| **Export Center (`.nosihbundle` ZIP & Offline `nosih verify`)** | `docs/02 Mod G`, `docs/03 §6`, `docs/04 §4.2` | `Partially implemented` | `crates/nosih-export/src/{bundler,verifier}.rs` + `GET /api/export/bundle`, `POST /api/export/verify`, `GET /api/export/attribution-pack`, `nosih verify`, `scripts/verify-bundle.sh` are implemented (8-file ZIP + SHA-256 + `bundleRootHash` + event chain check). Spec's 8 export scopes / 16 formats (PDF, SVG, Docker self-host kit) and offline EIP-712 signature verification inside `nosih verify` are not yet implemented. |
| **5-Zone Archival UI & 6 Visualizations (`V1`–`V6`)** | `docs/01 §5–7`, `docs/06 §3` | `Implemented` | `ui/index.html`, `ui/styles.css`, `ui/app.js`, `ui/graph.js` (2D/3D Canvas DAG), `ui/viz.js` (Sankey + Licence Boundary Card, CodeTrace Treemap, Succession Gantt, 2×2 Risk Radar Matrix). |
| **Automated Cross-Platform CI/CD & Release Binaries** | `docs/06 §4` | `Implemented` | `.github/workflows/ci.yml` and `.github/workflows/release.yml` (macOS arm64/x64 `.dmg`/`.app.zip`, Linux `.deb`, Windows `.exe`/`.zip`, `SHA256SUMS.txt`). |
| **Chain Log Ingestion (`eth_getLogs` Sync)** | `docs/03 §4`, `docs/05 App B` | `Partially implemented` | On-demand `POST /api/chain/sync` (`crates/nosih-app/src/sync.rs:sync_contract_logs`) fetches and deduplicates raw logs into `EventSource::OnChain` events, but does not run a continuous background Alloy subscriber or ABI-decode individual Solidity event types into domain graph mutations. |
| **Judge Simulation Mode & Seeded Nova Ecosystem** | `docs/01 §9`, `docs/05 §6` | `Demo or simulation only` | `crates/nosih-core/src/seed.rs` (18-event Nova family) and `ui/app.js` 5-stage Judge Walkthrough Bar + Auto-Demo. All seeded events are explicitly tagged `Simulated`/`Attested` with `tx_hash: None`. |
| **PS-BLK-03 Transaction Archaeology & Counterfactual Simulator** | `routes.rs`, `archaeology.rs` | `Demo or simulation only` | `crates/nosih-core/src/archaeology.rs` + `/api/archaeology/{overview,simulate,report}` provide a deterministic seeded funding-gap & maintenance-risk model with downloadable Markdown evidence reports; not connected to live mainnet/L2 indexers. |
| **CodeTrace Built-In Fixtures (`NovaW`, `NovaV`, `ControlRepo`)** | `docs/01 §8.2`, `docs/05 App E` | `Demo or simulation only` | `crates/nosih-codetrace/src/scanner.rs` short-circuits `NovaW`, `NovaV`, and `ControlRepo` to deterministic offline findings (real local/GitHub scanning runs for other paths/URLs). |
| **PostgreSQL Rebuildable Cache & SQLite Persistent Store** | `docs/01 §4.2`, `docs/02 App B`, `docs/03 §9` | `Planned` | `v0.1.0` uses an in-memory `RwLock<Vec<EventEnvelope>>` (`crates/nosih-app/src/state.rs`) plus local encrypted `.env` vault. No PostgreSQL/SQLite migrations or persistent event DB exist yet (`POST /api/admin/rebuild-cache` re-folds in-memory events to verify determinism). |
| **Automatic IPFS Dual-Pinning on Signing / Claims / Snapshots** | `docs/01 §4.3`, `docs/02 Mod C`, `docs/05 §4.2` | `Planned` | `nosih-env/src/checker.rs` live-probes Pinata/Kubo connectivity, but `routes.rs` does not upload JSON payloads to IPFS on signing/scanning (emits synthetic `bafy...` CIDs locally). |
| **GitHub App Automated Admin / Maintainer Transfer** | `docs/02 Mod F`, `docs/05 §1.2` | `Planned` | `nosih-env/src/checker.rs` probes GitHub API auth, and `nosih-codetrace` can read public repo trees, but automated GitHub organization role handover on `MaintainerActivated` is not implemented. |
| **WebSocket Live Event Stream (`GET /ws/events`)** | `docs/01 §12.1`, `docs/03 §8.4` | `Planned` | `axum` `ws` feature is enabled in `Cargo.toml`, but no `/ws/events` route is mounted in `crates/nosih-app/src/routes.rs`. |
| **Notification Webhook / SMTP Dispatch** | `docs/02 Mod I`, `docs/05 §4.2` | `Planned` | `nosih-env/src/checker.rs` validates webhook/SMTP URL configuration, but no runtime alert dispatcher is wired to succession or revenue events. |
| **Live On-Chain Anvil / Testnet E2E Flows (UI ↔ MetaMask ↔ Contracts)** | `docs/05 §5.2–5.5` | `Not verified` | `ui/web3.js` + `crates/nosih-app/src/sync.rs` + `scripts/deploy-local.sh` are implemented in source, but have not been verified by an automated E2E test suite in CI. |
| **`.nosihbundle` Offline Tamper & Round-Trip Verification** | `docs/04 §4.2` | `Not verified` | Implemented in `crates/nosih-export/src/{bundler,verifier}.rs` and `scripts/verify-bundle.sh`, but `nosih-export` currently has 5 automated unit & integration tests (`verifier.rs` + `integration_bundle_roundtrip.rs`). |

---

## 3. Explicit Spec-vs-Implementation Discrepancies (`docs/01`–`06` vs. `v0.1.0`)

Reviewers reading `docs/01_...` through `docs/06_...` alongside the source tree should note these concrete architectural differences in `v0.1.0`:

1. **In-Memory Event Store vs. PostgreSQL / SQLite Cache (`docs/01 §4.2`, `docs/02 App B`, `docs/03 §9`):**
   - *Design docs* specify an 11-table PostgreSQL schema (`migrations/postgres/0001_initial_cache.sql`), SQLite fallback, and a dedicated `crates/nosih-indexer` Alloy subscriber.
   - *Actual `v0.1.0`* runs a pure in-memory event-sourced store (`AppState::events: RwLock<Vec<EventEnvelope>>` in `crates/nosih-app/src/state.rs`) seeded with the 18-event Nova ecosystem, alongside a local ChaCha20-Poly1305 encrypted `.env` vault (`~/.nosih/env.vault.json`) and on-demand `POST /api/chain/sync` (`eth_getLogs`). Restarting `nosih` resets in-memory events to the seed state.

2. **Pure-Rust Token Normalizer + Winnowing vs. Tree-Sitter AST Pipeline (`docs/02 Mod D`, `docs/04 §2`):**
   - *Design docs* specify `tree-sitter` AST parsing across multiple languages, a 12-signal matrix (`S1`–`S12`), deterministic `reproduce.sh` generation, and an 8-mutation precision/recall benchmark.
   - *Actual `v0.1.0`* implements a zero-C-dependency pure-Rust comment/whitespace stripper and identifier normalizer (`crates/nosih-codetrace/src/normalizer.rs`), MOSS Winnowing (`k = 12, w = 10`, rightmost-minimum tie-breaking) with IDF rarity weighting (`winnow.rs`), exact SHA-256 matching, textual marker extraction, vendored path detection, and Noisy-OR scoring (`signals.rs`, `scanner.rs`). This keeps cross-platform Rust builds 100% pure-Rust without C/C++ `tree-sitter` grammar toolchains.

3. **IPFS Health Probes vs. Automatic Dual-Pinning on Signing (`docs/01 §4.3`, `docs/02 Mod C`, `docs/05 §4.2`):**
   - *Design docs* specify automatic dual-pinning (Pinata + local Kubo/CAS) of attribution snapshots, agreement terms, and CodeTrace evidence bundles.
   - *Actual `v0.1.0`* implements live Pinata/Kubo health probes in `crates/nosih-env/src/checker.rs`, while API endpoints in `routes.rs` emit deterministic local `bafy...` CIDs without uploading payloads to IPFS.

4. **GitHub API Probes vs. Automated GitHub App Admin Transfer (`docs/02 Mod F`, `docs/05 §1.2`):**
   - *Design docs* specify a GitHub App executing automated repository admin transfer upon `MaintainerActivated`.
   - *Actual `v0.1.0`* probes GitHub API authentication (`checker.rs`) and fetches public repository trees for CodeTrace (`scanner.rs`), but does not execute GitHub organization/repository permission transfers.

5. **Vanilla Embedded UI vs. React/TypeScript/Vite + WebSockets (`docs/01 §4–6`, `docs/03 §8.4`, `docs/05 §5.3`):**
   - *Design docs* describe a React + TypeScript + Vite SPA (`web/src/`, `web/dist/`) consuming `GET /ws/events`.
   - *Actual `v0.1.0`* ships a zero-build, zero-CDN vanilla HTML/CSS/JS application (`ui/index.html`, `ui/styles.css`, `ui/app.js`, `ui/graph.js`, `ui/viz.js`, `ui/web3.js`) embedded directly into the `nosih` binary via `rust-embed`, using synchronous REST calls instead of WebSockets.

6. **5 Consolidated Crates & 27 REST Routes on Port `7878` vs. 7 Crates / Port `8080`/`8787` (`docs/01 §10.2`, `docs/03 §1.2`, `docs/06 §2.1`):**
   - *Design docs `01`–`05`* specify 7 crates (`nosih-core`, `nosih-env`, `nosih-indexer`, `nosih-codetrace`, `nosih-export`, `nosih-server`, `nosih-cli`) on port `8080` or `8787`.
   - *Actual `v0.1.0`* consolidates into **5 workspace crates** (`nosih-core`, `nosih-env`, `nosih-codetrace`, `nosih-export`, `nosih-app`) bound to **`127.0.0.1:7878`** by default.
   - *Note on `docs/06` drift:* `docs/06 §2.1` states "19 REST API endpoints" and "10 Foundry tests", whereas `v0.1.0` actually mounts **27 REST API routes** in `crates/nosih-app/src/routes.rs` (including `/api/archaeology/*`, `/api/registry/*`, `/api/tx/verify`, `/api/chain/sync`, and succession aliases) and contains **18 Foundry test functions (`NosihInvariants.t.sol` + `NosihFuzzAndUnit.t.sol`)** in `contracts/test/NosihInvariants.t.sol` (10 `test_Invariant*` + 1 coverage test).

7. **Inline `NosihCrypto.sol` vs. OpenZeppelin Submodules (`docs/01 §12.2`, `docs/04 §1`):**
   - *Design docs `01`–`05`* reference OpenZeppelin and `forge-std` submodules.
   - *Actual `v0.1.0`* implements `ReentrancyGuard`, `MerkleProof`, EIP-2 `ECDSA.recover`, and `EIP712.toTypedDataHash` inline in `contracts/src/NosihCrypto.sol` and minimal test assertions in `NosihInvariants.t.sol` so `forge build && forge test` runs with zero network/submodule dependencies.
