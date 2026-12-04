# Nosih — Feature Inventory, Visualization Suite & Release Specification

*System Name:* **Nosih** — The Continuity Layer for Open-Source Software

*Problem Statement:* **PS-BLK-02 — The Unfinished Internet**

*Version:* `0.1.0` (Audited & Cross-Platform Release Ready)

## 1. Executive Summary of What Nosih Includes

Nosih is a single-binary **Rust** application (`nosih` / `nosih.exe` / `Nosih.app`) with an embedded, offline-first **Subtle Non-AI Archival UI** (*Slate Graphite* and *Archival Paper* dual-theme), a **9-contract Solidity/Foundry suite**, a native **CodeTrace reuse-detection engine**, an **event-sourced Time Machine**, a **cryptographic `.nosihbundle` exporter & offline verifier**, and automated **GitHub Actions CI/CD** that compiles native binaries for **Windows, macOS (Apple Silicon & Intel), and Linux** on push with zero API keys required at build time.

### Core Architectural Thesis

Nosih enforces a strict separation between three layers so open-source licences are never overridden:

1. **Evidence** (recomputable technical facts: commit SHAs, file hashes, winnowing fingerprints, timestamps) — creates **no obligation**.

2. **Claims** (assertions with L0–L5 trust levels: CodeTrace findings, contributor attribution weights) — creates **no obligation**.

3. **Consent** (explicit EIP-712 signed voluntary agreements: revenue sharing, succession policies) — the **only** layer that creates executable obligations inside Nosih.

## 2. Complete Repository & Component Inventory

### 2.1 Rust Cargo Workspace (`Cargo.toml` — Pure-Rust, `rustls-tls`)

All 5 crates use pure-Rust dependencies (zero OpenSSL / native C-library build failures across macOS, Linux, and Windows):

| Crate | Files | Responsibility | 
| ----- | ----- | ----- | 
| `nosih-core` | `types.rs`, `graph.rs`, `attribution.rs`, `risk.rs`, `seed.rs` | 19 node types, 9 edge types, 6 trust levels (`L0`–`L5`), 31 event types, pure event-sourcing reducer `fold_events_until(ts)`, deterministic `state_root()`, Before-vs-After `diff_states()`, DAG inherited attribution walk, basis-point revenue splitter, Maintainer Risk Radar formula, and the seeded Nova ecosystem (`Nova`, `NovaX`, `NovaY`, `NovaZ`, `NovaW`, `NovaV`). | 
| `nosih-env` | `parser.rs`, `config.rs`, `vault.rs`, `checker.rs` | **"Paste `.env` All At Once"** lexer (handles UTF-8 BOM, multiline PEM keys, quotes, `export`, comments), typed `NosihConfig` across 7 service groups (accepting both `CONTRACT_*` and `*_ADDRESS` aliases), ChaCha20-Poly1305 encrypted local vault (`~/.nosih/env.vault.json`), secret masking, and live async health probes (`eth_chainId`, `eth_getCode` across 9 contracts, IPFS/Pinata, GitHub API, storage cache, CodeTrace, webhooks). | 
| `nosih-codetrace` | `normalizer.rs`, `winnow.rs`, `signals.rs`, `scanner.rs` | UTF-8-safe comment/whitespace stripper & identifier normalizer, MOSS-style Winnowing (`k=12, w=10`, rightmost-minimum tie-breaking), IDF rarity weighting, Noisy-OR confidence (`1 - Π(1 - w_i·s_i)`), Tier A–F classification, local/GitHub scanner, and deterministic `NovaW` / `NovaV` / `ControlRepo` demo fixtures. | 
| `nosih-export` | `bundler.rs`, `verifier.rs` | Generates downloadable `.nosihbundle` ZIP archives (`manifest.json` with per-file SHA-256 + `bundleRootHash`, `graph.json`, `graph.graphml`, `family.mmd`, `events.ndjson`, `events.csv`, `verify.sh`) and performs offline cryptographic verification (`nosih verify`). | 
| `nosih-app` | `main.rs`, `state.rs`, `routes.rs`, `assets.rs` | Axum HTTP server (`127.0.0.1:7878`), `rust-embed` serving `ui/` directly from the executable, OS-native browser auto-launcher (`open` / `xdg-open` / `cmd /C start`), Clap CLI (`nosih serve`, `nosih env check`, `nosih scan`, `nosih verify`), and 19 REST API endpoints. | 

### 2.2 Solidity Smart Contract Suite (`contracts/` — Solidity `0.8.24`, `via_ir = true`)

Zero external `forge-std` or git submodule dependencies—compiles and passes `forge test` completely offline:

| Contract | Purpose | 
| ----- | ----- | 
| `NosihCrypto.sol` | Inline audited `ReentrancyGuard`, `MerkleProof`, EIP-2 `ECDSA.recover`, and `EIP712.toTypedDataHash`. | 
| `ProjectRegistry.sol` | Deterministic `projectId`, `registerProject`, `registerFork`, `anchorRelease`, and `SuccessionManager`-gated `setMaintainer`. | 
| `AttributionRegistry.sol` | Immutable versioned attribution Merkle roots + IPFS CIDs, EIP-712 contributor `cosign()`, and `contestAttribution()`. | 
| `ReuseClaims.sol` | On-chain CodeTrace findings (`submitClaim`), 14-day right-of-reply window, `acknowledge()`, `dispute()`, and `supersede()`. | 
| `AgreementManager.sol` | Voluntary revenue-sharing state machine (`Proposed` → `Accepted` / `Declined` / `Independent` / `Amended` / `Terminated`), non-inheritable by sub-forks, prospective-only amendments & termination. | 
| `RevenueVault.sol` | Direct on-chain, attested (7-day dispute window), and simulated revenue recording; reverts with `NoAcceptedAgreement()` unless explicitly signed. | 
| `PayoutDistributor.sol` | Pull-based Merkle claim distributor with 256-bit claimed bitmap and `ReentrancyGuard`. | 
| `SuccessionManager.sol` | Ordered successors, `acceptRole()`, heartbeat `ping()`, bounded `setVacation()` (max 60d), `flagInactive()`, challenge window, attacker revert (`NotDesignatedSuccessor`), and `ProjectRegistry.setMaintainer()` handoff. | 
| `ExportAnchor.sol` | Anchors `.nosihbundle` SHA-256 root hashes on-chain (`ExportGenerated`). | 
| `MockTINR.sol` | Demo ERC-20 (`tINR`) token for simulated ₹10,00,000 commercial revenue events. | 
| `DeployNosih.s.sol` | Deploys all 9 contracts and prints ready-to-paste `CONTRACT_*` `.env` lines. | 
| `NosihInvariants.t.sol` | 10 Foundry tests verifying all 9 core security & fairness invariants. | 

### 2.3 In-App 3-Step Bootstrap Flow (Zero External Setup Needed)

1. **Step 1 — Paste `.env` All At Once**: Paste any `.env` block (or load the local demo template), encrypt locally with ChaCha20-Poly1305, and inspect masked parsed variables (`POST /api/env/paste`).

2. **Step 2 — Run Live System Checks**: Execute concurrent live probes inside the app (`POST /api/env/check`) showing per-service `PASS` / `DEGRADED` / `FAIL` / `SKIPPED` status, latency (ms), diagnostics, and fix hints across EVM RPC, 9 contracts, IPFS/Pinata, GitHub API, local cache, CodeTrace, and webhooks.

3. **Step 3 — Contracts Sign-In & Launch**: Sign in via browser wallet (`window.ethereum` EIP-1193) or switch among 6 demo personas (`Alice`, `Dev A`, `Dev B`, `NovaX Operator`, `NovaY Operator`, `Attacker`) (`POST /api/auth/signin`), then enter the full 5-zone workspace.

## 3. Complete Visualization Suite Specification (`ui/graph.js` & `ui/viz.js`)

All visualizations adhere strictly to the **Non-AI Subtle Archival Theme**:

* **Dual-Theme Palette**: *Slate Graphite* (`#111315` canvas, `#181B1F` surface, `#272B31` 1px hairlines) and *Archival Paper* (`#F7F6F2` canvas, `#FFFFFF` surface, `#DFDDD5` 1px hairlines).

* **Desaturated Semantic Tokens**: Sage `#4F8A6B` (funding/verified), Ochre `#B87A3D` (CodeTrace detected), Steel Blue `#4A749E` (registered fork), Antique Brass `#A68B46` (governance/succession), Slate `#6E757F` (independent/excluded), Muted Crimson `#A94442` (disputed/revert/bottleneck).

* **Zero External CDN Dependencies**: 100% pure Canvas 2D/3D and inline SVG embedded inside the Rust binary.

### V1. Interactive Project Universe Graph (`ui/graph.js`)

* **Modes**: Crisp 2D DAG (default) + subtle 3D Orbital/Perspective projection toggle with Z-sorted back-to-front draw & hit-testing.

* **Lenses**: `Lineage`, `Contributors`, `Economics`, `Governance`, `Evidence`.

* **Interactions**: Hover mini-card, click to open the **9-Tab Universal Inspector** (`Overview`, `Relationships`, `Log`, `Documents`, `Verification`, `Code Evidence`, `Money`, `Governance`, `Export`), double-click to expand/collapse descendants, drag-pan & wheel-zoom.

### V2. History Rail — Event-Sourced Time Machine (`ui/app.js`)

* Vertical chronological event rail with `On-chain` / `Attested` / `Simulated` badges.

* Rewind slider (`fold_events_until(T)`), chronological Play/Pause replay, and **Before vs. After** structural diff view.

* Historical inspector guard: fields not yet created at timestamp `T` display `"Not yet created"` with a rewind banner.

### V3. OpenFund Sankey Revenue & Attribution Flow + Licence Boundary Proof (`ui/viz.js`)

* **Location**: OpenFund Simulator view (`#of-sankey-viz`).

* **Visual Grammar**: 3-column horizontal Sankey SVG:

  * Column 1: Eligible Commercial Revenue (`NovaX · ₹10,00,000`).

  * Column 2: Voluntary split into Retained (`90% · ₹9,00,000`, slate) and Voluntary Pool (`10% · ₹1,00,000`, sage).

  * Column 3: Merkle pull-claim fan-out to contributors (`Alice 50% · ₹50,000`, `Dev A 30% · ₹30,000`, `Dev B 20% · ₹20,000`).

  * Independent Fork state (`NovaY`): Dashed slate ribbon showing `100% Retained`, `NoAcceptedAgreement()`, and `₹0 obligated`.

* **Voluntary Licence Boundary Proof Card**: Two-column comparison embedded directly beneath the Sankey diagram proving *OSS Licence (Unconditional)* vs. *Nosih EIP-712 Consent (Voluntary)*—directly answering PS-BLK-02's licence-preservation requirement.

### V4. CodeTrace File-Origin Provenance Treemap (`ui/viz.js`)

* **Location**: CodeTrace Scanner view (`#ct-treemap-viz`).

* **Visual Grammar**: Proportional module rectangles sized by lines of code and tinted by provenance:

  * **Warm Ochre**: Modules traced to `Nova` via Winnowing (`k=12, w=10`), AST structure, or exact SHA-256 (`NovaW` 62% detached derivative; `NovaV` vendored `vendor/nova/core/*`).

  * **Steel Blue**: Original fork-authored modules (`src/billing/*`, `src/product/*`, `ControlRepo`).

  * **Slate Grey**: Excluded boilerplate/third-party files filtered by IDF rarity weighting.

### V5. Succession Countdown & Challenge-Window Gantt Strip (`ui/viz.js`)

* **Location**: Succession Control Room (`#succ-gantt-viz`).

* **Visual Grammar**: Horizontal 120-day phase strip (`Day 0–90 Active Window` → `Day 90–104 Challenge Window` → `Day 104+ Claimable`) with a live vertical playhead synced to the Demo Clock (`+0d` → `+91d`), gate ticks, and live event annotations for `Attacker claim reverted (NotDesignatedSuccessor)` and `Dev A activated as Maintainer`.

### V6. Bus-Factor & Ecosystem Blast-Radius 2×2 Matrix (`ui/viz.js`)

* **Location**: Risk Radar view (`#risk-matrix-viz`).

* **Visual Grammar**: 2×2 scatter plot mapping **Days Since Last Maintainer Signal** (X-axis) against **Dependent Descendants** (Y-axis). Solid rings denote projects with a signed Succession Policy; dashed rings flag missing succession policies; upper-right quadrant highlights **Critical Single-Maintainer Bottlenecks**.

## 4. Automated Cross-Platform Build & Release Pipeline (`.github/workflows/`)

| Workflow | Trigger | Outputs & Guarantees | 
| ----- | ----- | ----- | 
| `ci.yml` | Push (all branches), PR | Runs `cargo check --workspace`, `cargo test --workspace`, and Foundry (`stable`) `forge build` + `forge test -vv` with zero API keys required. | 
| `release.yml` | Push to `main`/`master`, tag `v*`, manual dispatch | Compiles & publishes native standalone apps to GitHub Releases: **Windows** (`nosih-windows-x86_64.exe`, `.zip`), **macOS arm64 & x64** (`Nosih-macos-*.dmg` with 3-attempt `hdiutil` retry, `.app.zip`, `.tar.gz`), **Linux x64** (`nosih-linux-x86_64.deb`, standalone binary, `.tar.gz`), and `SHA256SUMS.txt`. | 

## 5. PS-BLK-02 Coverage Matrix

| PS-BLK-02 Requirement | Nosih Implementation | 
| ----- | ----- | 
| Register original framework with contributors, lineage & succession policy | `ProjectRegistry`, `AttributionRegistry`, `SuccessionManager` + Nova seed | 
| Two independent forks visualized in branching project family graph | Interactive 2D/3D Universe (`Nova` → `NovaX`, `NovaY`, `NovaZ`, `NovaW`, `NovaV`) | 
| Voluntary revenue-sharing agreement + simulated commercial revenue split | `AgreementManager`, `RevenueVault`, `PayoutDistributor` + OpenFund Sankey Simulator | 
| Second fork operates independently without overriding OSS licences | `NovaY` `IndependenceDeclared` + `NoAcceptedAgreement` revert + Licence Boundary Proof Card | 
| Simulated maintainer inactivity + challenge-windowed succession | Demo Clock (`+91d`), `flagInactive`, Attacker revert, Dev A activation + Succession Gantt Strip | 
| Suggested stack (`Solidity/Foundry`, `React/Graph`, `Wallet/EIP-1193`, `GitHub/IPFS`) | Complete Foundry suite, embedded 2D/3D Graph & Archival SVG suite, EIP-1193 sign-in, GitHub/IPFS probes | 
