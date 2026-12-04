# Nosih — 9-Step Hackathon Demo Script (`v0.1.0`)

A clear, repeatable walkthrough covering the complete `PS-BLK-02` (Open-Source Continuity) and `PS-BLK-03` (Transaction Archaeology) lifecycle. Runs in **~6–8 minutes** in **Judge Simulation Mode** (zero setup) or **Live On-Chain Anvil Mode** (with MetaMask + `./scripts/deploy-local.sh`).

### Pre-Flight Setup (30 Seconds)

```bash
cargo run --bin nosih -- serve
# Opens http://127.0.0.1:7878
```

- **Judge Simulation Mode (Default):** Keep top-bar toggle on **Simulation**; sign in via **Demo Persona Sign-In** (Alice) or click through the 3-step onboarding modal.
- **Live On-Chain Anvil Mode (Optional):** Run `anvil` + `./scripts/deploy-local.sh`, paste the printed `.env` into Step 1, run Step 2 checks (all 9 contracts `PASS`), connect MetaMask on Chain `31337`, and toggle top bar to **Live On-Chain**.

---

## Step 1: Project Registration

- **Presenter Action:** Navigate to the **Registry** view (or click **Stage 1** on the Judge Walkthrough Bar). Enter `Project A`, repo URL `https://github.com/oss-org/project-a`, license `Apache-2.0`, designated successor `Developer B`, inactivity threshold `90` days, and click **Register Project**.
- **What the Evaluator Observes:** `Project A` is created with a deterministic project ID (`project-a`), a `ProjectRegistered` event and `SuccessionPolicyCreated` event appear in the ledger with an updated deterministic `state_root`, and the node appears in the Project Universe graph.
- **Responsible Component:**
  - UI: `ui/app.js` (`registerProjectAction`), `ui/web3.js` (`registerProject` → `ProjectRegistry.registerProject(bytes32,bytes32,string)`)
  - Backend: `crates/nosih-app/src/routes.rs` (`POST /api/registry/project`)
  - Smart Contract: `contracts/src/ProjectRegistry.sol` (`registerProject`), `contracts/src/SuccessionManager.sol` (`registerPolicy`)
- **Real Integration vs. Simulation:**
  - **Simulation Mode:** `Simulated` (`EventSource::Simulated`, `TxStatus::Simulated`, in-memory event fold).
  - **Live Anvil Mode:** `Real Integration` (EIP-1193 signed `ProjectRegistry.registerProject` tx + `sync::verify_tx_receipt` → `EventSource::OnChain`, `TrustLevel::L5`).

---

## Step 2: Contributor Attribution

- **Presenter Action:** During Step 1 registration (or by clicking the seeded **Nova** node → **Overview** / **Money** tabs in the 9-Tab Inspector), show the contributor weights: `Developer A: 40%`, `Developer B: 25%`, `Developer C: 20%`, `Developer D: 15%` (or seeded `Nova`: `Alice 50%`, `Dev A 30%`, `Dev B 20%`). Briefly demonstrate submitting an invalid split (e.g., `50% + 30% + 40% = 120%`) to show strict `10,000 bps` validation.
- **What the Evaluator Observes:** Invalid splits are rejected with HTTP `400 InvalidContributorWeights`. Valid splits emit `ContributorAdded` events summing to exactly `10,000` bps (`100%`), and clicking **Export Attribution Pack** generates a SHA-256-hashed `ATTRIBUTION.md` + `NOSIH_LINEAGE.json` proving direct and inherited credit without altering the Apache-2.0 licence.
- **Responsible Component:**
  - UI: `ui/app.js` (`registerProjectAction`, `renderInspector`, attribution pack download)
  - Backend: `crates/nosih-app/src/routes.rs` (`validate_contributors`, `POST /api/registry/project`, `GET /api/export/attribution-pack`), `crates/nosih-core/src/attribution.rs` (`compute_inherited_credit`)
  - Smart Contract: `contracts/src/AttributionRegistry.sol` (`publishSnapshot`, EIP-712 `cosign`)
- **Real Integration vs. Simulation:**
  - `Real Integration` for strict `10,000 bps` validation, inherited DAG credit calculation, and `ATTRIBUTION.md` SHA-256 pack generation; `Simulated` for in-memory contributor event storage (unless anchored on-chain via `AttributionRegistry`).

---

## Step 3: Lineage Exploration

- **Presenter Action:** Switch to the **Project Universe** view. Toggle between **2D DAG** and **3D Perspective** projection, cycle through lenses (`Lineage`, `Contributors`, `Economics`, `Governance`, `Evidence`), and click nodes across the Nova family (`Nova` → `NovaX`, `NovaY`, `NovaZ`, `NovaW`, `NovaV`) and `Project A` → `Fork B` / `Fork C`.
- **What the Evaluator Observes:** Branching lineage graph with desaturated semantic edge colors (Steel Blue registered forks, Sage funded agreements, Ochre CodeTrace detected derivatives, Slate independent forks), `L0`–`L5` trust badges, and the 9-Tab Universal Inspector (`Overview`, `Relationships`, `Log`, `Documents`, `Verification`, `Code Evidence`, `Money`, `Governance`, `Export`) updating live for every selected node.
- **Responsible Component:**
  - UI: `ui/graph.js` (2D/3D Canvas DAG renderer & hit-testing), `ui/app.js` (`setLens`, `setProjection`, `selectEntity`, `renderInspector`)
  - Backend: `crates/nosih-app/src/routes.rs` (`GET /api/graph`, `GET /api/nodes/:id`), `crates/nosih-core/src/graph.rs` (`fold_events_until`)
- **Real Integration vs. Simulation:**
  - `Real Integration` for deterministic Rust event-to-graph folding (`fold_events_until`), `state_root()` hashing, and 2D/3D Canvas rendering; operates over `Simulated` seeded events (plus any `On-chain` events synced via `POST /api/chain/sync`).

---

## Step 4: CodeTrace Demonstration

- **Presenter Action:** Open the **CodeTrace Scanner** view. Run three scans against upstream `nova`:
  1. `NovaW` (detached commercial copy with stripped `.git` history and renamed identifiers)
  2. `NovaV` (vendored core subtree)
  3. `ControlRepo` (unrelated clean-room repository)
  *(Optional CLI real scan: `cargo run --bin nosih -- scan ./crates/nosih-core --parent nova`)*
- **What the Evaluator Observes:**
  - `NovaW`: **Tier B** (`62%` IDF-weighted MOSS Winnowing `k=12, w=10` containment, `41/66` matched files, `118` alpha-normalized functions, `0` shared commits), updating the **File-Origin Provenance Treemap** (`#ct-treemap-viz`) in Warm Ochre vs. Steel Blue and appending `CodeTraceScanCompleted` + `DerivativeDetected` events.
  - `NovaV`: Vendored subtree highlighted (`vendor/nova/core/*`).
  - `ControlRepo`: Clean negative result (`<5%` overlap, zero false-positive obligation).
- **Responsible Component:**
  - UI: `ui/app.js` (`handleCodeTraceScan`), `ui/viz.js` (`renderCodeTraceTreemap`)
  - Backend: `crates/nosih-app/src/routes.rs` (`POST /api/codetrace/scan`), `crates/nosih-codetrace/src/{normalizer,winnow,signals,scanner}.rs`
  - Smart Contract: `contracts/src/ReuseClaims.sol` (`submitClaim`, 14-day reply window)
- **Real Integration vs. Simulation:**
  - `Demo / Simulation` for the built-in `NovaW`, `NovaV`, and `ControlRepo` fixtures (deterministic offline output); `Real Integration` when scanning any real local filesystem path or public GitHub repository URL via `normalizer.rs` + `winnow.rs` + `signals.rs`.

---

## Step 5: Voluntary Agreement Workflow

- **Presenter Action:** In **Registry** (or **Stage 2** of the Judge Bar), create two forks of `Project A` (or inspect `NovaX` vs. `NovaY`):
  1. `Fork B` — voluntarily accepts **20% (`2,000 bps`)** revenue share.
  2. `Fork C` — selects **Independent Fork (0%)**, declaring independence under the OSS licence.
- **What the Evaluator Observes:** `Fork B` emits `ForkCreated` + `AgreementSigned` (`funding_status: Active`), while `Fork C` emits `ForkCreated` + `ForkDeclaredIndependent` (`funding_status: Independent`). Both forks appear side-by-side in the graph with full OSS licence rights intact. Attempting to simulate revenue on an independent fork (`NovaY` or `Fork C`) is explicitly blocked with `NoAcceptedAgreement`.
- **Responsible Component:**
  - UI: `ui/app.js` (`registerForkAction`), `ui/web3.js` (`registerFork`, `proposeAgreement`, `acceptAgreement`, `declareIndependent`)
  - Backend: `crates/nosih-app/src/routes.rs` (`POST /api/registry/fork`)
  - Smart Contract: `contracts/src/AgreementManager.sol` (`propose`, `accept`, `declareIndependent`)
- **Real Integration vs. Simulation:**
  - **Simulation Mode:** `Simulated` (enforced by Rust `routes.rs` agreement checks).
  - **Live Anvil Mode:** `Real Integration` (`AgreementManager` on-chain state machine; non-inheritance and `NoAcceptedAgreement` revert enforced by EVM).

---

## Step 6: Revenue Simulation & Merkle Distribution

- **Presenter Action:** Open the **OpenFund Simulator** view (or **Stage 3**). Select `NovaX` (`10% / 1,000 bps`) or `Fork B` (`20% / 2,000 bps`), enter gross commercial revenue `1000000` (`₹10,00,000`), and click **Simulate Revenue Split**. Then select `NovaY` (Independent Fork) and click **Simulate** again.
- **What the Evaluator Observes:**
  - **Funded Fork (`NovaX`):** Renders the 3-column **Sankey Revenue & Attribution Flow** (`#of-sankey-viz`) showing `₹10,00,000` → `90% Retained (₹9,00,000)` + `10% Voluntary Pool (₹1,00,000)` → Merkle pull-claim fan-out (`Alice 50% · ₹50,000`, `Dev A 30% · ₹30,000`, `Dev B 20% · ₹20,000`), displays the deterministic `merkle_root` and per-contributor proofs, and renders the **Voluntary Licence Boundary Proof Card**.
  - **Independent Fork (`NovaY`):** Returns HTTP `400 NoAcceptedAgreement`, switches Sankey to a dashed slate `100% Retained · ₹0 obligated` flow, proving OSS licence preservation.
- **Responsible Component:**
  - UI: `ui/app.js` (`handleOpenFundSimulate`), `ui/viz.js` (`renderRevenueSankey`), `ui/web3.js` (`simulateDemoRevenue`, `settleToDistributor`)
  - Backend: `crates/nosih-app/src/routes.rs` (`POST /api/openfund/simulate`), `crates/nosih-core/src/attribution.rs` (`split_revenue_bps`, `build_merkle_distribution`)
  - Smart Contract: `contracts/src/RevenueVault.sol`, `contracts/src/PayoutDistributor.sol`, `contracts/src/MockTINR.sol`
- **Real Integration vs. Simulation:**
  - `Real Integration` for integer basis-point arithmetic, zero-dust remainder handling, and Merkle root/proof generation (`attribution.rs`); `Simulated` for the ₹10,00,000 commercial revenue figure (or real Anvil `MockTINR` ERC-20 transfer + `PayoutDistributor` claim in Live Mode).

---

## Step 7: Succession Workflow (Inactivity + Attacker Revert + Successor Activation)

- **Presenter Action:** Open the **Succession Control Room** (or **Stage 4**). Execute the 4-button sequence on `Nova`:
  1. Click **Fast-Forward +91 Days** (past the 90-day inactivity threshold).
  2. Click **Flag Inactive** (opens the 14-day challenge window).
  3. Click **Simulate Attacker Claim** (`0xBAD...DEAD`).
  4. Click **Activate Designated Successor (`Dev A`)**.
- **What the Evaluator Observes:**
  - The **Succession Countdown & Challenge-Window Gantt Strip** (`#succ-gantt-viz`) advances its playhead past Day 90 into the challenge window.
  - The Attacker claim returns HTTP `403 NotDesignatedSuccessor`, logs a crimson `REVERTED` audit entry (`TxStatus::Reverted`), and leaves custody untouched.
  - `Dev A` (authorized designated successor) succeeds, emitting `SuccessionCompleted` + `MaintainerAppointed` (`MaintainerActivated`), updating `Nova`'s active lead maintainer to `Dev A`.
  - *(Note: Clicking **Heartbeat Ping** as Alice before activation resets the clock and cancels succession.)*
- **Responsible Component:**
  - UI: `ui/app.js` (`handleSuccessionAction`, `renderSuccessionState`), `ui/viz.js` (`renderSuccessionGantt`), `ui/web3.js` (`ping`, `flagInactive`, `claimMaintainer`)
  - Backend: `crates/nosih-app/src/routes.rs` (`POST /api/succession/{ping,fast-forward,flag-inactive,claim,activate}`), `crates/nosih-app/src/sync.rs` (`advance_anvil_time`)
  - Smart Contract: `contracts/src/SuccessionManager.sol`, `contracts/src/ProjectRegistry.sol` (`setMaintainer`)
- **Real Integration vs. Simulation:**
  - **Simulation Mode:** `Simulated` (server-side Demo Clock offset + `is_authorized_successor` guardrail).
  - **Live Anvil Mode:** `Real Integration` (`advance_anvil_time` calls `evm_increaseTime` + `evm_mine` on Anvil; `SuccessionManager` enforces `NotDesignatedSuccessor` and updates `ProjectRegistry.maintainerOf` on-chain).

---

## Step 8: Time Machine History Rewind & Transaction Archaeology

- **Presenter Action:**
  1. Return to **Project Universe**, open the **History Rail (Time Machine)** on the far right, toggle **Before vs. After Diff**, and scrub the timeline slider back to an early event (e.g., before `NovaX` revenue or `Dev A` succession), then scrub forward to present.
  2. Open the **Risk Radar** view (`#risk-matrix-viz`) to inspect the 2×2 Bus-Factor & Blast-Radius scatter matrix.
  3. Open the **Transaction Archaeology (`PS-BLK-03`)** view, inspect the ₹80L promised vs. ₹72L executed (`₹8L` funding gap) breakdown, run a **Counterfactual Simulation** on `dep-keccak-tiny`, and click **Generate Evidence Report**.
- **What the Evaluator Observes:**
  - Rewinding the Time Machine deterministically re-folds graph state (`fold_events_until(T)`), updates `state_root`, highlights structural diffs, and guards future inspector fields with `"Not yet created"`.
  - Transaction Archaeology computes a `CRITICAL` maintenance-risk score (`>= 0.75`) for `dep-keccak-tiny` and outputs a downloadable provenance-labeled Markdown evidence report (`On-chain verified` vs. `Inferred`) with a 64-char SHA-256 hash.
- **Responsible Component:**
  - UI: `ui/app.js` (`setTimeIndex`, `togglePlayHistory`, `renderRiskRadar`, `initTransactionArchaeology`), `ui/viz.js` (`renderRiskMatrix`)
  - Backend: `crates/nosih-app/src/routes.rs` (`GET /api/graph?at=`, `GET /api/graph/diff`, `GET /api/archaeology/{overview,report}`, `POST /api/archaeology/simulate`, `POST /api/admin/rebuild-cache`), `crates/nosih-core/src/{graph,risk,archaeology}.rs`
- **Real Integration vs. Simulation:**
  - `Real Integration` for deterministic Rust state folding, diffing, risk radar math, and SHA-256 report generation; `Demo / Simulation` for the seeded PS-BLK-03 archaeology dataset.

---

## Step 9: Export `.nosihbundle` & Offline `nosih verify`

- **Presenter Action:** Open the **Export Center** view (or **Stage 5**):
  1. Click **Rebuild Cache** (`POST /api/admin/rebuild-cache`) to verify `state_root_before == state_root_after` (`deterministic_match: true`).
  2. Click **Download `.nosihbundle`** (`GET /api/export/bundle`) to save `nova-family.nosihbundle`.
  3. Click **Verify Bundle** in the UI (`POST /api/export/verify`), then run the offline CLI verifier in a terminal (with network disconnected if desired):
     ```bash
     nosih verify ~/Downloads/nova-family.nosihbundle
     # Or: ./scripts/verify-bundle.sh ~/Downloads/nova-family.nosihbundle
     ```
- **What the Evaluator Observes:**
  - The ZIP archive contains `manifest.json` + 7 deterministic artifacts (`graph/graph.json`, `graph/graph.graphml`, `graph/family.mmd`, `events/events.ndjson`, `events/events.csv`, `verify/README.md`, `verify/verify.sh`).
  - `nosih verify` prints a JSON `VerificationReport` with `"valid": true`, `"bundle_root_valid": true`, `"event_chain_valid": true`, `"files_checked": 7`, and exits with code `0`—proving tamper-evident, server-independent auditability.
- **Responsible Component:**
  - UI: `ui/app.js` (`handleDownloadBundle`, `handleVerifyBundle`, `handleRebuildCache`)
  - Backend & CLI: `crates/nosih-app/src/routes.rs` (`GET /api/export/bundle`, `POST /api/export/verify`, `POST /api/admin/rebuild-cache`), `crates/nosih-app/src/main.rs` (`run_verify`), `crates/nosih-export/src/{bundler,verifier}.rs`, `scripts/verify-bundle.sh`
  - Smart Contract (Optional Anchor): `contracts/src/ExportAnchor.sol` (`anchor`)
- **Real Integration vs. Simulation:**
  - `Real Integration` (real ZIP packaging, real SHA-256 per-file & `bundleRootHash` cryptographic verification, real offline CLI exit code `0`/`1`).
