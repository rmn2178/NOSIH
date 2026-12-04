# Nosih — Technical Reviewer & Hackathon Judge Guide (`v0.1.0`)

This guide is designed for hackathon judges and technical evaluators to inspect Nosih's architecture, verify its security invariants, run both zero-setup and live on-chain modes, and distinguish clearly between real integrations and simulated demo components.

---

## 1. Real-World Problem Addressed (`PS-BLK-02` & `PS-BLK-03`)

Open-source software powers modern digital infrastructure, yet four structural gaps persist:

1. **Invisible Lineage & Erased Attribution (`PS-BLK-02`):** When projects are forked, vendored, or copied with stripped `.git` history, upstream authors lose verifiable credit.
2. **Commercial Extraction vs. Licence Sovereignty (`PS-BLK-02`):** Existing monetization attempts often restrict open-source licences (violating OSI freedoms) or rely on informal, unenforceable pledges.
3. **Single-Maintainer Bus Factor (`PS-BLK-02`):** Critical repositories stall when a sole maintainer becomes unreachable, yet ad-hoc takeovers risk hostile hijacking.
4. **Opaque Ecosystem Funding Gaps (`PS-BLK-03` — Transaction Archaeology):** Promised vs. executed upstream funding and maintenance-risk blast radius across critical dependencies are rarely audited with provenance labels.

### Core Architectural Thesis: Strict 3-Layer Separation

Nosih never overrides an open-source licence (Apache-2.0 / MIT / GPL). It enforces a hard boundary across three layers:

| Layer | Examples in Nosih | Creates Obligation? |
| :--- | :--- | :---: |
| **1. Evidence** | Commit SHAs, SHA-256 file hashes, Winnowing (`k=12, w=10`) fingerprints, timestamps | **No** |
| **2. Claims** | CodeTrace findings (`Tier A–F`, `L0–L5` trust), contributor attribution weights | **No** |
| **3. Consent** | Explicitly accepted `AgreementManager` terms & `SuccessionManager` policies | **Yes (only layer)** |

---

## 2. Modular Crate & Smart Contract Walkthrough

### 2.1 Rust Workspace (`Cargo.toml` — 5 Pure-Rust Crates, `rustls-tls`)

| Crate | Key Modules | Responsibility |
| :--- | :--- | :--- |
| **`nosih-core`** | `types.rs`, `graph.rs`, `attribution.rs`, `risk.rs`, `archaeology.rs`, `seed.rs` | 19 node types, 9 edge types, 31 canonical events, pure event-folding reducer (`fold_events_until`), deterministic `state_root()`, Before-vs-After `diff_states()`, DAG inherited attribution, basis-point revenue splitter + sorted-pair Merkle proof builder, Maintainer Risk Radar, PS-BLK-03 Transaction Archaeology engine, and 18-event Nova seed. |
| **`nosih-env`** | `parser.rs`, `config.rs`, `vault.rs`, `checker.rs` | "Paste `.env` All At Once" lexer, typed config for 7 service groups (supporting both `CONTRACT_*` and `*_ADDRESS` aliases), ChaCha20-Poly1305 local encrypted vault (`~/.nosih/env.vault.json`), secret masking, and async live probes (`eth_chainId`, 9-contract `eth_getCode`, IPFS/Pinata, GitHub API, cache, CodeTrace, webhooks). |
| **`nosih-codetrace`** | `normalizer.rs`, `winnow.rs`, `signals.rs`, `scanner.rs` | Pure-Rust comment/identifier normalizer, MOSS Winnowing (`k=12, w=10`, rightmost-minimum tie-breaking), IDF rarity weighting, Noisy-OR confidence, Tier A–F classification, local directory & public GitHub repo scanner, plus deterministic offline fixtures (`NovaW`, `NovaV`, `ControlRepo`). |
| **`nosih-export`** | `bundler.rs`, `verifier.rs` | Builds deterministic `.nosihbundle` ZIP archives (`manifest.json`, `graph.json`, `graph.graphml`, `family.mmd`, `events.ndjson`, `events.csv`, `verify/README.md`, `verify/verify.sh`) and verifies SHA-256 digests, `bundleRootHash`, and event chain ordering offline. |
| **`nosih-app`** | `main.rs`, `state.rs`, `routes.rs`, `sync.rs`, `assets.rs` | Single-binary Axum server (`127.0.0.1:7878`), `rust-embed` serving `ui/` directly from the executable, 27 REST API routes, EVM JSON-RPC receipt verification (`eth_getTransactionReceipt`), `eth_getLogs` sync, Anvil clock sync (`evm_increaseTime`/`evm_mine`), and Clap CLI (`serve`, `dev`, `env check`, `scan`, `verify`). |

### 2.2 Solidity Smart Contract Suite (`contracts/src/` — Solidity `0.8.24`, `via_ir = true`)

| Contract | Core Responsibility |
| :--- | :--- |
| `NosihCrypto.sol` | Inline `ReentrancyGuard`, sorted-pair `MerkleProof`, EIP-2 `ECDSA.recover`, and `EIP712.toTypedDataHash` (zero external submodules). |
| `ProjectRegistry.sol` | Deterministic `projectId`, `registerProject`, `registerFork`, `anchorRelease`, and `SuccessionManager`-gated `setMaintainer`. |
| `AttributionRegistry.sol` | Immutable versioned attribution Merkle roots + IPFS CIDs, EIP-712 contributor `cosign()`, `contestAttribution()`. |
| `ReuseClaims.sol` | On-chain CodeTrace claim registry with mandatory 14-day right-of-reply window (`acknowledge`, `dispute`, `supersede`). |
| `AgreementManager.sol` | Voluntary revenue-sharing state machine (`Proposed` → `Accepted` / `Declined` / `Independent` / `Amended` / `Terminated`); strictly non-inheritable by sub-forks; immutable version history; prospective-only termination. |
| `RevenueVault.sol` | Direct, attested (7-day dispute window), and simulated revenue recording; reverts with `NoAcceptedAgreement()` without an active accepted agreement; settles directly or into `PayoutDistributor`. |
| `PayoutDistributor.sol` | Pull-based Merkle contributor payout distributor with 256-bit claimed bitmap and `ReentrancyGuard`. |
| `SuccessionManager.sol` | Ordered successors, `acceptRole()`, `ping()` heartbeat, bounded `setVacation()` (max 60d), `flagInactive()`, challenge window, `NotDesignatedSuccessor()` revert, and `ProjectRegistry.setMaintainer()` handoff. |
| `ExportAnchor.sol` | Anchors `.nosihbundle` SHA-256 root hashes on-chain (`ExportGenerated`). |
| `MockTINR.sol` | Demo ERC-20 (`tINR`) token for simulated commercial revenue splits. |

---

## 3. Key Files to Inspect First

For a fast, high-signal code audit (10–15 minutes):

1. **`contracts/test/NosihInvariants.t.sol`** — All 10 protocol security/fairness invariants + EIP-712 cosign / 14-day reply / export anchor coverage in 595 lines.
2. **`contracts/src/AgreementManager.sol` & `contracts/src/SuccessionManager.sol`** — Core consent and custody guardrails.
3. **`crates/nosih-app/src/routes.rs`** — Complete 27-route Axum API surface, `resolve_tx_provenance()` (never fabricates tx hashes), and contributor weight / succession validation.
4. **`crates/nosih-app/src/sync.rs`** — Real JSON-RPC `eth_getTransactionReceipt`, `eth_getLogs`, and Anvil time advancement.
5. **`crates/nosih-core/src/attribution.rs` & `crates/nosih-codetrace/src/winnow.rs`** — Exact basis-point split, sorted-pair Merkle proofs, and MOSS Winnowing (`k=12, w=10`).
6. **`ui/web3.js` & `ui/viz.js`** — Zero-dependency pure-JS Keccak-256 / Solidity ABI encoder + 4 archival inline SVG visualizations.

---

## 4. Test Evidence Summary

See [`docs/testing/TESTING.md`](../testing/TESTING.md) for exact commands and full test-by-test inventory:

- **Rust Workspace (`cargo test --workspace`):** 43 Rust unit & integration tests across all 5 crates across `nosih-codetrace` (3), `nosih-core` (3), `nosih-env` (1), and `nosih-app` (3).
- **Solidity Foundry (`cd contracts && forge test -vv`):** 18 Foundry tests in `NosihInvariants.t.sol` covering all 10 protocol invariants plus `AttributionRegistry` EIP-712 cosign, `ReuseClaims` 14-day window, and `ExportAnchor`.
- **Static Checks:** `node --check ui/*.js` and `bash -n scripts/*.sh` pass cleanly.
- **CI Pipeline (`.github/workflows/ci.yml`):** Automatically runs `cargo check --workspace`, `cargo test --workspace`, `forge build`, and `forge test -vv` on every push and PR with zero API keys.

---

## 5. Security Boundaries & Non-Negotiable Invariants

- **No Licence Override / No Coercive Funding:** `RevenueVault` reverts with `NoAcceptedAgreement()` unless `AgreementManager` holds an explicitly accepted agreement for `(childId, parentId)`. Independent forks (`NovaY` / `Fork C`) keep 100% of revenue and full OSS licence rights.
- **No Sub-Fork Inheritance:** An agreement between `B → A` never binds sub-fork `C → B` or `C → A` (tested in `Invariant 3`).
- **No Hostile Custody Takeover:** `ProjectRegistry.setMaintainer` is callable *only* by `SuccessionManager`; attackers revert with `OnlySuccessionManager()` or `NotDesignatedSuccessor()`, and unaccepted successors revert with `RoleNotAccepted()` (tested in `Invariant 5`).
- **Maintainer Liveness Override:** A single `ping()` during the challenge window cancels succession immediately (tested in `Invariant 6`).
- **Zero-Dust Pull Payouts:** `parentShare + childRemainder == amount` with no rounding dust; contributors claim via Merkle proof against a 256-bit bitmap preventing double-claims (tested in `Invariants 2, 9, 10`).
- **No Fabricated Transaction Provenance:** `resolve_tx_provenance()` in `crates/nosih-app/src/routes.rs` only marks an event `EventSource::OnChain` (`TrustLevel::L5`, `TxStatus::Confirmed`) after `eth_getTransactionReceipt` returns `status == 0x1`; otherwise it remains explicitly tagged `Simulated`.
- **Encrypted Local Secrets:** Pasted `.env` blobs are encrypted at rest with ChaCha20-Poly1305 (`~/.nosih/env.vault.json`) and masked in API responses (`NosihConfig::masked_summary()`).

---

## 6. How to Run Both Execution Modes

### Mode A: Judge Simulation Mode (Zero External Setup — ~30 Seconds)

No Foundry, Anvil, MetaMask, or API keys required.

```bash
# Option 1: From source
cargo run --bin nosih -- serve

# Option 2: Prebuilt release binary (macOS / Linux / Windows)
./nosih serve
```

1. Open `http://127.0.0.1:7878` (launches automatically).
2. In the 3-step onboarding modal, click **Load Local Demo Template** → **Save & Parse** → **Run Live System Checks** → **Demo Persona Sign-In** (or close modal directly into Simulation Mode).
3. Ensure the top-bar mode switcher is set to **Simulation** (default).
4. Use the **Judge Walkthrough Bar** (Stages `1`–`5` or **Run Full Auto-Demo**) or follow the 9-step [`DEMO_SCRIPT.md`](../demo/DEMO_SCRIPT.md).

### Mode B: Live On-Chain Anvil Mode (Real EVM Transactions & Receipts)

Requires Foundry (`anvil`, `forge`) and a browser EIP-1193 wallet (MetaMask / Rabby) configured for local Anvil (`RPC: http://127.0.0.1:8545`, `Chain ID: 31337`).

```bash
# Terminal 1: Start local Anvil node
anvil

# Terminal 2: Deploy all 9 contracts + MockTINR and print ready-to-paste .env lines
./scripts/deploy-local.sh

# Terminal 3: Start Nosih server
cargo run --bin nosih -- serve
```

1. Open `http://127.0.0.1:7878`, open the `.env` Hub (Step 1), and paste `EVM_RPC_URL=http://127.0.0.1:8545`, `EVM_CHAIN_ID=31337`, plus the 9 `*_ADDRESS=0x...` lines printed by `deploy-local.sh`.
2. Click **Save & Parse**, then **Run Live System Checks** (Step 2) — verify `evm_rpc` and all 9 contracts report `PASS` via live `eth_chainId` and `eth_getCode`.
3. Connect MetaMask (import Anvil Account #0 or #1) in Step 3 and switch the top-bar toggle to **Live On-Chain**.
4. Actions now encode real Solidity calldata via `ui/web3.js`, dry-run via `eth_call`, broadcast via `eth_sendTransaction`, wait for mined receipts, and verify receipts server-side via `POST /api/tx/verify` (upgrading event badges to `On-chain` / `L5`).
5. Advancing the Demo Clock in Succession Control automatically calls `evm_increaseTime` + `evm_mine` on local Anvil (`crates/nosih-app/src/sync.rs:advance_anvil_time`).

---

## 7. What Is Real vs. What Is Simulated

| Capability | Real Integration (`v0.1.0`) | Demo / Simulation Layer (`v0.1.0`) |
| :--- | :--- | :--- |
| **Smart Contracts & Invariants** | Real Solidity `0.8.24` contracts, deployable to Anvil/testnets, verified by 11 Foundry tests. | Seeded 18-event Nova universe starts in-memory as `Simulated` until live on-chain txs are broadcast. |
| **Wallet & Receipt Verification** | Real EIP-1193 signing, pure-JS Keccak-256 + ABI encoding (`ui/web3.js`), server-side `eth_getTransactionReceipt` & `eth_getLogs` (`sync.rs`). | Demo Persona Switcher (`Alice`, `Dev A`, `Dev B`, `NovaX/Y`, `Attacker`) simulates multi-actor roles without switching wallets. |
| **CodeTrace Engine** | Real pure-Rust token normalization, MOSS Winnowing (`k=12, w=10`), IDF weighting, local directory scan, and live public GitHub tree scan. | Built-in demo targets `NovaW`, `NovaV`, and `ControlRepo` return deterministic offline fixtures for reliable conference demos. |
| **Revenue Split & Merkle Proofs** | Real integer basis-point math and real SHA-256/Keccak sorted-pair Merkle proof generation & verification (Rust + Solidity). | Commercial ₹10,00,000 revenue uses `MockTINR` (`tINR`) or simulated currency rather than live fiat/mainnet rails. |
| **Offline Bundle Export & Verify** | Real ZIP generation, per-file SHA-256, `bundleRootHash`, and offline CLI verification (`nosih verify`, `verify-bundle.sh`). | `ExportAnchor.anchor()` on-chain anchoring is optional; default Simulation Mode generates and verifies locally. |
| **Transaction Archaeology (`PS-BLK-03`)** | Real counterfactual risk computation and SHA-256-hashed Markdown report generation (`archaeology.rs`). | Uses a deterministic seeded dependency & funding-gap dataset rather than live mainnet indexing. |
| **IPFS / GitHub App / Postgres** | Live health probes for IPFS/Pinata and GitHub API (`nosih-env/src/checker.rs`). | Automatic IPFS pinning, GitHub App admin transfer, and persistent PostgreSQL storage are `Planned` (see `IMPLEMENTATION_STATUS.md`). |
