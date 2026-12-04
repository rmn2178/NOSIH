# Nosih: Multi-Subagent Build Plan, Execution Runbook & Demo Guide

> **System:** **Nosih** — *The Continuity Layer for Open-Source Software*
> **Architecture:** Single Rust binary (`nosih`) + embedded Subtle UI (Slate Graphite / Archival Paper) + Paste-All `.env` Live Connector + 8 Solidity Contracts (Foundry) + CodeTrace Engine + Time Machine + `.nosihbundle` Export Center
> **Problem Scope:** PS-BLK-02 (*"The Unfinished Internet"*) — Detect lineage → Attribute credit → Fund by consent → Continue authority
> **Document Role:** Master operational build plan, critical idea analysis, inter-subagent interface contracts, copy-paste subagent prompts, 7-phase roadmap, master `.env` template, CLI runbook, and 6-minute judge demo playbook.

## 1. Critical Idea Analysis & Architectural Risk Assessment

### 1.1 Why Nosih Is Genuinely Novel

Most open-source sustainability and governance tools attack one symptom in isolation: GitHub Sponsors handles voluntary tips without lineage; SPDX/CycloneDX tracks package dependencies without detecting stripped copies; DAOs govern treasuries without preserving maintainer succession; plagiarism checkers accuse without consent or governance pathways. **Nosih** is genuinely novel because it connects **four orthogonal pillars**—*lineage discovery*, *verifiable attribution*, *voluntary revenue sharing*, and *maintainer succession*—through two unifying architectural invariants:

1. **One Event-Sourced Lineage DAG:** Every state in the system—family graph topology, inherited credit percentages, active revenue agreements, payout distributions, succession timers, and CodeTrace findings—is a pure left-fold over an append-only, hash-chained event log:
   `graph(T) = fold(events where block_timestamp <= T)`
   Because the database is strictly a disposable read cache over on-chain logs and content-addressed IPFS payloads, the **Time Machine**, **audit trail**, **cache-wipe rebuild**, and **offline `.nosihbundle` verification** all emerge naturally from the same primitive rather than being bolted-on features.

2. **Strict Three-Layer Epistemic Separation (Evidence vs. Claims vs. Consent):**

| Layer | What It Holds | Who Can Create It | Creates Financial or Legal Obligation? | 
| ----- | ----- | ----- | ----- | 
| **Evidence** | Recomputable facts: commit SHAs, file/token/AST fingerprints, winnowing hashes, block timestamps, EIP-712 signatures | Anyone running the deterministic `nosih` scanner | **Never** | 
| **Claims** | Trust-tiered assertions (`L0`–`L5`, Tiers `A`–`F`): *"NovaW shares 62% weighted code with Nova"*, *"Alice authored 50%"* | CodeTrace engine, maintainers, contributors | **Never** | 
| **Consent** | Signed bilateral or unilateral agreements: revenue share bps, succession policy, successor acceptance, independence declaration | Only named parties via EIP-712 typed signature | **Yes — the sole mechanism that moves funds or authority** | 

This separation is Nosih's strongest intellectual defense. It solves the core paradox of open-source continuity: **how to make hidden reuse visible and credit durable without violating permissive OSS licenses (MIT, Apache-2.0, BSD) or creating coercive "crypto royalties."** Detection illuminates the graph; only an explicit EIP-712 signature activates a `funds` edge or a succession handover.

### 1.2 Three-Level Architectural Analysis & Honest Engineering Trade-Offs

To build Nosih reliably under both hackathon time pressure (36–48 hours) and a 6-week production hardening cycle, every engineering decision is evaluated across three layers:

#### Level 1: Visual, UX & Non-AI Subtle Design System

* **Design Position:** Reject "AI-slop" aesthetics (pitch-black `#000000` backgrounds, glowing cyan/magenta neon borders, pulsing glassmorphism, gratuitous 3D particle storms). Nosih is an **archival registry and legal-technical ledger**, not a sci-fi trading terminal.

* **Theme Tokens (Slate Graphite / Archival Paper):**

  * *Archival Paper (Light default):* Canvas `#F7F6F2`, elevated surface `#FFFFFF`, hairline border `#E3E1D8`, primary ink `#181A1F`, muted ink `#5C616E`.

  * *Slate Graphite (Dark optional):* Canvas `#14161A`, elevated surface `#1C1F26`, hairline border `#2B303B`, primary ink `#ECEEF2`, muted ink `#939AA8`.

  * *Semantic Accents (muted, WCAG AA compliant):* Root/Proven `#5B4B8A` (deep archival plum), Registered Fork `#2E5B88` (steel blue), CodeTrace Derivative `#B85D19` (burnt ochre), Active Funding `#246B4F` (forest sage), Succession/Governance `#9A7222` (antique brass), Independent/Neutral `#6B7280` (slate).

  * *Typography:* Inter or IBM Plex Sans for UI prose; JetBrains Mono or IBM Plex Mono for hashes, CIDs, commit SHAs, basis points, and timestamps.

* **Trade-Off:** Defaulting to **React Flow 2D** guarantees crisp typography, accessible keyboard navigation, deterministic Dagre/ELK hierarchical layout, and rock-solid performance on judge laptops. An optional, muted **3D WebGL view toggle** (`react-force-graph-3d` with matte spheres and subtle camera damping) stays off by default so it enhances exploration without hurting readability.

#### Level 2: Blockchain, IPFS & Single-Binary Rust Backend (`nosih`)

* **Why Rust + Axum + Embedded Static UI + Paste-All `.env`:**

  * *Hackathon & Judge Friction Elimination:* Traditional multi-service Web3 stacks require 5 terminal tabs (Anvil, Postgres, Redis, Node API, Probot, Vite dev server) and fail during demos when one port or `.env` file drifts. Compiling the React bundle into the `nosih` Rust binary via `rust-embed`, using `alloy-rs` for Ethereum RPC/ABI/EIP-712, and supporting SQLite (zero-config default) or Postgres (production) via `sqlx` collapses the entire runtime into **one command (`nosih serve`)**.

  * *Paste-All `.env` Orchestrator (`nosih-env`):* Rather than editing `.env` files across 4 repositories, the user opens the **Connection Drawer** in the UI, pastes a single `.env` block once, and Nosih parses, validates, encrypts (AES-256-GCM at rest in `~/.nosih/vault.enc`), hot-swaps live connectors (RPC, Chain ID, Private Keys/Personas, IPFS Pinata/Kubo, GitHub App/PAT, SMTP/Discord), and streams live green/amber/red health probes over Server-Sent Events (SSE).

* **Honest Trade-Offs:**

  * *Rust compile times* are slower than Node/TS; mitigated by splitting the Cargo workspace into 5 focused crates (`nosih-core`, `nosih-env`, `nosih-indexer`, `nosih-codetrace`, `nosih-export`, `nosih-server`) and using `cargo-nextest` + `sccache`/incremental builds.

  * *Tree-sitter in Rust* (`tree-sitter` + `tree-sitter-typescript` + `tree-sitter-rust` + `tree-sitter-python`) is actually **faster and simpler** to ship than Node native addons (`node-gyp` breakage), yielding deterministic microsecond-scale AST fingerprinting with zero external worker queue required for small/medium repos.

#### Level 3: CodeTrace, GitHub Handover & Dispute Intelligence

* **CodeTrace Scope:** Implementing **S2 (Shared Commit SHAs), S3 (Exact File Hash), S4 (Normalized Token Hash), S5 (Winnowing k=12, w=10), S6 (Tree-sitter AST Structural Hash), S9 (Dependency Manifests), and S10 (Textual Markers)** covers 95% of real-world reuse patterns (R1–R8) with deterministic, reproducible evidence bundles. Skipping S8 (semantic embeddings) for v1 is an intentional strength: embeddings have high false-positive rates and cannot produce deterministic `reproduce.sh` proofs.

* **GitHub Handover vs. On-Chain Role Conflation:** A smart contract cannot directly call `PATCH /repos/{owner}/{repo}/collaborators/{username}`. Nosih explicitly models **on-chain authority (`MaintainerActivated`)** as the source of truth and **off-chain GitHub execution (`RepoAdminTransferred`)** as an attested, retryable side effect performed by the GitHub App/PAT connector. If GitHub API permissions are missing or rate-limited, the UI shows `On-chain: Activated ✓ | GitHub Handover: Pending (Retry)` rather than faking completion.

### 1.3 Architectural Risk Matrix & Critical Pitfalls to Avoid

| \# | Pitfall / Risk | Failure Mode | Concrete Engineering Mitigation | 
| ----- | ----- | ----- | ----- | 
| 1 | **Scope Creep** | Building a custom governance token, full DAO voting, or ML code embeddings burns 40% of sprint time | Hard "Do Not Build" fence: use mock ERC-20 (`tINR`), zero source code on-chain, skip S8 embeddings, defer Council Fallback (F11) to Phase 7 | 
| 2 | **AI-Slop Neon Dark UI** | Judges dismiss the app as a generic hackathon template; dense graphs become unreadable | Enforce Slate Graphite / Archival Paper tokens via Tailwind CSS variables; 1px hairline borders; max 1 muted accent per node type; zero neon glows | 
| 3 | **Fake Revenue Detection Claims** | Claiming the blockchain "automatically detects Stripe revenue" destroys technical credibility | Explicitly label all revenue entry modes (`On-chain Direct`, `Attested Report + 7d Dispute Window`, `SIMULATED (Demo)`) with a persistent top pill when simulated | 
| 4 | **GitHub vs. On-Chain Conflation** | Demo crashes if GitHub token lacks org-admin transfer rights during succession | Decouple `MaintainerActivated` (on-chain) from `RepoAdminTransferred` (attested); support dry-run/sandbox repo handover mode in `.env` | 
| 5 | **IPFS Pinning Fragility** | Public IPFS gateways time out mid-demo, breaking agreement verification | Dual-tier IPFS adapter: local embedded/Kubo content cache + Pinata primary pin; `nosih-env` auto-falls back to local content-addressed CAS with identical CIDv1 (SHA-256) hashing if offline | 
| 6 | **Anvil vs. Polygon Amoy Timing** | 90-day inactivity policies cannot be demonstrated in real time on testnet | Local Anvil uses `evm_increaseTime` + `evm_mine` via the Demo Clock; Polygon Amoy deploys with configurable short policy floors (e.g., `MIN_INACTIVITY = 60s`, `MIN_CHALLENGE = 30s`) | 
| 7 | **Plagiarism Accusation Liability** | Presenting CodeTrace as a legal DMCA/copyright verdict invites hostility | All UI copy and PDF exports state: *"Technical evidence of code similarity — not a legal determination."* Enforce 14-day right-of-reply and rarity weighting (IDF) | 
| 8 | **Cache Drift vs. Chain Truth** | Off-chain SQLite/Postgres diverges from on-chain state | Indexer is strictly idempotent (`UPSERT` by `(tx_hash, log_index)`), ordered by `(block_number, log_index)`, with a one-click `nosih reindex --wipe` proof | 

## 2. Subagent Orchestration Topology & Interface Contracts

### 2.1 Five-Subagent + Integration Lead Topology

Nosih is decomposed into **5 specialized, minimally coupled parallel subagents** coordinated by an **Integration Lead (Orchestrator)**. Each subagent owns a disjoint directory subtree and communicates strictly through versioned interface contracts (Section 2.4).

| Agent ID | Primary Ownership | Directory Scope | Core Deliverables | 
| ----- | ----- | ----- | ----- | 
| **Subagent 1** `contracts-agent` | Solidity smart contracts, EIP-712 schemas, Foundry tests, deploy scripts, ABI/address export | `contracts/` | 8 OZ-based contracts + `MockTINR.sol`, `DeployNosih.s.sol`, `SeedNovaFamily.s.sol`, fuzz + invariant test suite, exported ABIs in `shared/abi/` | 
| **Subagent 2** `rust-core-env-agent` | Cargo workspace, canonical event model, Paste-All `.env` vault & live health probes, chain indexer, Axum API, SQLite/Postgres cache | `crates/nosih-core/`, `crates/nosih-env/`, `crates/nosih-indexer/`, `crates/nosih-server/` | Event-sourced DAG folder `graph(T)`, AES-256-GCM `.env` vault, SSE health & event streams, full REST/OpenAPI server, `nosih reindex --wipe` | 
| **Subagent 3** `codetrace-github-agent` | Deterministic CodeTrace engine (S2–S6, S9–S10), evidence bundles, GitHub App/PAT integration, synthetic Nova family repos | `crates/nosih-codetrace/`, `fixtures/nova-family/` | Tree-sitter AST + winnowing (`k=12,w=10`) engine, IDF boilerplate filter, `reproduce.sh` generator, synthetic `Nova`/`NovaX`/`NovaY`/`NovaZ`/`NovaW`/`NovaV`/`ControlRepo` generator + precision/recall benchmark | 
| **Subagent 4** `subtle-ui-agent` | React 19 + TypeScript + Tailwind v4 Subtle UI, Paste-`.env` Drawer, React Flow 2D + 3D toggle, 9-Tab Inspector, Time Machine, OpenFund, Succession, Export UI | `web/` | Complete archival-grade frontend, wagmi/viem + Demo Persona Switcher, all 19 node renderers (N1–N19), 5 graph views, Before/After diff mode, Export modal | 
| **Subagent 5** `export-demo-qa-agent` | `.nosihbundle` packager, `nosih verify` offline/online CLI, Demo Clock, E2E integration tests, cache-wipe test, 6-minute demo harness | `crates/nosih-export/`, `crates/nosih-cli/`, `tests/e2e/` | Zip bundle builder (GraphML/SVG/NDJSON/PDF/Merkle proofs), `nosih verify` CLI, `nosih demo seed` + clock fast-forward, Playwright/API E2E suite | 
| **Integration Lead** `orchestrator` | Contract freeze, branch merges, embedded UI build (`web/dist` → `nosih-server`), cross-agent smoke tests, demo rehearsal | Root `Cargo.toml`, `Makefile`, `shared/` | Frozen schemas in `shared/`, green `make verify-all`, final single release binary `./target/release/nosih` | 

### 2.2 Dependency DAG & Parallelism Schedule

Execution runs in **3 synchronized waves** so subagents never block unnecessarily on unfinished peers:

| Wave | Active Subagents (Parallel) | Inputs Required | Synchronization Gate (Exit Criteria) | 
| ----- | ----- | ----- | ----- | 
| **Wave 0** *(Contract Freeze)* | Integration Lead | System Design Spec | Commit `shared/schemas/*.json`, `shared/openapi.yaml`, `shared/abi/placeholder`, workspace `Cargo.toml` | 
| **Wave 1** *(Core Parallel Build)* | `contracts-agent`, `rust-core-env-agent`, `codetrace-github-agent`, `subtle-ui-agent` (against OpenAPI mocks) | Wave 0 frozen contracts | `forge test` green + real ABIs in `shared/abi/`; `cargo check --workspace` green; CodeTrace passes 7/8 mutation benchmark; UI renders mock Nova family | 
| **Wave 2** *(Live Wiring & Export)* | `rust-core-env-agent` (live alloy bindings), `subtle-ui-agent` (live API + wagmi), `export-demo-qa-agent` | Wave 1 real ABIs + running Anvil + `nosih-server` | `POST /api/v1/env/apply` connects Anvil + IPFS + GitHub; live `NovaW` scan adds N3 node; `nosih verify` passes on exported `.nosihbundle` | 
| **Wave 3** *(Hardening & Demo Lock)* | `export-demo-qa-agent` + Integration Lead | Wave 2 integrated binary | Cache-wipe rebuild produces identical state root; 6-minute demo script runs twice end-to-end with zero manual fixes | 

### 2.3 Canonical Monorepo Directory Layout

```
nosih/
├── Cargo.toml                         # Rust workspace root (resolver = "2")
├── Makefile                           # Single-command build, test, seed, demo targets
├── .env.example                       # Master Paste-All .env template (Section 4.2)
├── shared/
│   ├── abi/                           # Exported Foundry ABIs (*.json) + deployments/<chainId>.json
│   ├── schemas/                       # Frozen JSON Schemas: event.schema.json, fingerprint.schema.json, finding.schema.json, bundle-manifest.schema.json
│   └── openapi.yaml                   # Frozen Axum REST + SSE contract
├── contracts/                         # Owned by Subagent 1 (contracts-agent)
│   ├── foundry.toml
│   ├── src/
│   │   ├── ProjectRegistry.sol
│   │   ├── AttributionRegistry.sol
│   │   ├── ReuseClaims.sol
│   │   ├── AgreementManager.sol
│   │   ├── RevenueVault.sol
│   │   ├── PayoutDistributor.sol
│   │   ├── SuccessionManager.sol
│   │   ├── ExportAnchor.sol
│   │   └── mocks/MockTINR.sol
│   ├── script/
│   │   ├── DeployNosih.s.sol
│   │   └── SeedNovaFamily.s.sol
│   └── test/
│       ├── unit/*.t.sol
│       └── invariant/NosihInvariants.t.sol
├── crates/
│   ├── nosih-core/                    # Owned by Subagent 2: domain types, DAG fold, EIP-712, Merkle
│   ├── nosih-env/                     # Owned by Subagent 2: Paste-All .env parser, AES-GCM vault, health probes
│   ├── nosih-indexer/                 # Owned by Subagent 2: alloy log listener, IPFS fetcher, SQLite/PG cache
│   ├── nosih-server/                  # Owned by Subagent 2: Axum API, SSE streams, rust-embed UI server
│   ├── nosih-codetrace/               # Owned by Subagent 3: tree-sitter AST, winnowing, S2-S6/S9-S10, GitHub client
│   ├── nosih-export/                  # Owned by Subagent 5: .nosihbundle zip, PDF/SVG/GraphML/SBOM generators
│   └── nosih-cli/                     # Owned by Subagent 5: unified binary `nosih` (serve, scan, export, verify, demo, reindex)
├── fixtures/
│   └── nova-family/                   # Owned by Subagent 3: deterministic synthetic repo generator & mutation corpus
├── web/                               # Owned by Subagent 4: React 19 + TS + Tailwind v4 + React Flow + wagmi/viem
└── tests/
    └── e2e/                           # Owned by Subagent 5: API + cache-wipe + Playwright 6-min demo checks

```

### 2.4 Inter-Subagent Interface Contracts

Every cross-agent boundary is locked before Wave 1 begins. Changes require an Integration Lead PR updating `shared/`.

#### Contract A: `contracts-agent` → `rust-core-env-agent` & `subtle-ui-agent`

* **ABI Export Path:** `shared/abi/<ContractName>.json` (Foundry JSON artifact containing `abi` array) for all 9 contracts (`ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`, `MockTINR`).

* **Deployment Manifest Path:** `shared/abi/deployments/<chainId>.json` (e.g., `31337.json` for Anvil, `80002.json` for Polygon Amoy):

```
{
  "chainId": 31337,
  "deployedAt": "2026-12-04T14:00:00Z",
  "deployer": "0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266",
  "contracts": {
    "ProjectRegistry": "0x5FbDB2315678afecb367f032d93F642f64180aa3",
    "AttributionRegistry": "0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512",
    "ReuseClaims": "0x9fE46736679d2D9a65F0992F2272dE9f3c7fa6e0",
    "AgreementManager": "0xCf7Ed3AccA5a467e9e704C703E8D87F634fB0Fc9",
    "RevenueVault": "0xDc64a140Aa3E981100a9becA4E685f962f0cF6C9",
    "PayoutDistributor": "0x5FC8d32690cc91D4c39d9d3abcBD16989F875707",
    "SuccessionManager": "0x0165878A594ca255338adfa4d48449f69242Eb8F",
    "ExportAnchor": "0xa513E6E4b8f2a923D98304ec87F64353C4D5C853",
    "MockTINR": "0x2279B7A0a67DB372996a5FaB50D91eAA73d2eBe6"
  }
}

```

* **Canonical EIP-712 Domain:** `name: "Nosih"`, `version: "1"`, `chainId`, `verifyingContract`.

* **Signed Typed Structs (must match identically in Solidity, Rust `alloy-sol-types`, and TypeScript `viem`):**

  * `AgreementTerms(bytes32 agreementId,bytes32 parentId,bytes32 childId,uint16 shareBps,uint256 capAmount,uint64 effectiveFrom,uint64 expiresAt,uint32 version,bytes32 termsDocHash)`

  * `AttributionLine(bytes32 projectId,uint32 snapshotVersion,address contributor,uint16 weightBps,bytes32 evidenceHash)`

  * `SuccessionAcceptance(bytes32 projectId,uint32 policyVersion,address successor,uint64 nonce)`

  * `IndependenceDeclaration(bytes32 projectId,bytes32 parentId,bytes32 reasonHash,uint64 timestamp)`

#### Contract B: `rust-core-env-agent` → `subtle-ui-agent` & `export-demo-qa-agent`

* **Base URL:** `http://127.0.0.1:8787/api/v1` (embedded UI served at `/` on the same origin, eliminating CORS issues).

* **Mandatory Endpoints:**

| Method & Path | Purpose | Key Request / Response Fields | 
| ----- | ----- | ----- | 
| `POST /api/v1/env/apply` | Paste-All `.env` ingestion, encryption & live connector hot-swap | Req: `{ rawEnv: string, persistEncrypted: boolean }` → Res: `{ appliedKeys: string[], maskedPreview: Record<string,string>, connectors: ConnectorStatus[] }` | 
| `GET /api/v1/env/status` | Current connector states & active mode (`anvil`, `amoy`, `prod`) | `{ mode, chainId, blockNumber, connectors: { rpc, contracts, ipfs, github, db, notifier } }` | 
| `GET /api/v1/health/stream` | SSE live health probe stream (every 5s + on `.env` apply) | `event: health`, `data: ConnectorStatus[]` | 
| `GET /api/v1/events/stream` | SSE real-time indexed event stream | `event: nosih_event`, `data: EventEnvelope` | 
| `GET /api/v1/graph` | Time-sliced folded graph (`?at=<unix_ts>&view=lineage|contributors|economics|governance|evidence&diffFrom=<ts>`) | `{ asOf, stateRoot, nodes: GraphNode[], edges: GraphEdge[], diff?: GraphDiff }` | 
| `GET /api/v1/nodes/:id` | Full 9-tab Universal Inspector payload for any N1–N19 node (`?at=<unix_ts>`) | `{ header, overview, relationships, log, documents, verification, codeEvidence, money, governance, exportOptions }` | 
| `GET /api/v1/edges/:id` | Edge detail panel payload (`?at=<unix_ts>`) | `{ edge, trustLevel, evidence, agreement, log }` | 
| `POST /api/v1/scan` | Trigger CodeTrace scan by repo URL or local fixture ID | Req: `{ parentProjectId, candidateUrl, localFixture? }` → Res: `{ scanId, finding: CodeTraceFinding }` | 
| `POST /api/v1/verify/document` | Live IPFS fetch + SHA-256 + EIP-712 signer recovery | Req: `{ cid, expectedHash, signatures[] }` → Res: `{ cidMatch, hashMatch, recoveredSigners[], verified }` | 
| `POST /api/v1/demo/clock` | Local Anvil `evm_increaseTime` + `evm_mine` (403 outside `anvil` mode) | Req: `{ advanceSeconds: number }` → Res: `{ newBlockTimestamp, blockNumber }` | 
| `POST /api/v1/demo/persona` | Returns prefunded Anvil persona metadata & optional server-assisted demo signing | `{ personas: PersonaAccount[] }` | 
| `POST /api/v1/admin/reindex` | Wipes SQLite/PG read cache and replays chain logs + IPFS from block 0 | Res: `{ wipedRows, reindexedEvents, stateRootBefore, stateRootAfter, identical: boolean }` | 
| `POST /api/v1/export` | Generates scoped export (`.nosihbundle`, PDF, SVG, GraphML, CSV, SBOM) | Req: `{ scope, targetId, asOf?, diffFrom?, include: string[], anchorOnChain: boolean }` → Res: `{ downloadUrl, sha256, anchorTxHash? }` | 

* **Canonical `EventEnvelope` (Rust `serde` + TypeScript interface):**

```
export interface EventEnvelope {
  eventId: string;           // "evt_000147"
  type: NosihEventType;      // 31 canonical types from Section 3.6
  projectId: string;         // 0x-prefixed bytes32
  subjectId: string;         // affected node/edge ID
  actor: { address: string; githubHandle?: string; label?: string };
  timestamp: number;         // unix seconds (block time for on-chain)
  timestampUtc: string;      // ISO-8601
  txHash?: string;
  logIndex?: number;
  blockNumber?: number;
  cid?: string;
  payloadHash: string;       // sha256 hex
  prevEvent?: string;        // per-project hash chain
  confirmations: number;
  source: "on_chain" | "attested" | "simulated";
  schema: "nosih.event/1";
  payload: Record<string, unknown>;
}

```

#### Contract C: `codetrace-github-agent` → `rust-core-env-agent` & `export-demo-qa-agent`

* **Rust Trait Exposed by `nosih-codetrace`:**

  * `pub async fn fingerprint_repo(repo_path: &Path, project_id: &str, release: &str) -> Result<FingerprintManifest>`

  * `pub async fn scan_candidate(parent: &FingerprintManifest, candidate_path: &Path, idf_index: &IdfIndex) -> Result<CodeTraceFinding>`

  * `pub fn write_evidence_bundle(finding: &CodeTraceFinding, out_dir: &Path) -> Result<EvidenceBundleMeta>`

* **Synthetic Nova Family Fixture Contract (`fixtures/nova-family/`):**

  * `Nova` (root, 60+ TypeScript files, Apache-2.0, `NOVA_ERR_0042` markers, 3 contributors: Alice 50%, Dev A 30%, Dev B 20%).

  * `NovaX` (registered fork, 62% weighted code traced to Nova, accepts 10% revenue agreement).

  * `NovaY` (registered fork, declares formal independence, 0% revenue agreement).

  * `NovaZ` (registered fork, 5% agreement, secondary branch).

  * `NovaW` (hidden detached derivative: git history stripped to 1 initial commit, 41 identical files + 118 functions with renamed variables & stripped comments → must score **Tier B, \~62% WC, ≥ 85% confidence**).

  * `NovaV` (large unrelated host app with `vendor/nova/src/core/` copied → must classify as **Vendored Component, Tier B/C**).

  * `ControlRepo` (completely unrelated TypeScript utility repo → must score **Tier F: Cleared, < 3% WC, 0 false positives**).

#### Contract D: `export-demo-qa-agent` ↔ All Agents

* **`.nosihbundle` Archive Layout:** Matches Section 6.3 (`manifest.json`, `graph/`, `events/`, `projects/`, `agreements/`, `succession/`, `evidence/`, `money/`, `chain/`, `verify/verify.sh`), using `.nosihbundle` extension (standard ZIP with deterministic entry ordering and SHA-256 checksums in `manifest.json`).

* **`nosih verify <bundle.nosihbundle>` Exit Codes:** `0` (all hashes, EIP-712 signatures, Merkle proofs, and optional RPC tx checks pass), `1` (tampering or hash mismatch detected), `2` (usage/IO error), `3` (offline checks passed, RPC unreachable when `--online` requested).

### 2.5 Ready-to-Use Copy-Paste Subagent Prompts

An orchestrator (or human developer) can paste each prompt verbatim to spawn all 5 subagents in parallel.

#### Prompt for Subagent 1 (`contracts-agent`)

```
You are `contracts-agent` for Nosih (The Continuity Layer for Open-Source Software).
Scope: Own `contracts/` and export compiled ABIs to `shared/abi/` and deployment manifests to `shared/abi/deployments/`.
Build in Solidity 0.8.24 + Foundry + OpenZeppelin v5:
1. `ProjectRegistry.sol`: `registerProject`, `registerFork`, `setMaintainer` (only SuccessionManager or current maintainer), `anchorRelease(projectId, tag, fingerprintRoot, cid)`. Project ID = `keccak256(abi.encodePacked(creator, genesisCommit, genesisFingerprintRoot, nonce))`.
2. `AttributionRegistry.sol`: `publishSnapshot(projectId, merkleRoot, cid)`, `cosign(projectId, version, weightBps, evidenceHash, sig)` via EIP-712 `AttributionLine`, `contestAttribution(projectId, version, reasonCid)`.
3. `ReuseClaims.sol`: `submitClaim(parentId, candidateRepoHash, evidenceCid, tier)`, `acknowledge(claimId)`, `dispute(claimId, counterEvidenceCid)`. Enforce 14-day reply window; never trigger financial obligations.
4. `AgreementManager.sol`: `propose`, `accept(sig)` (EIP-712 `AgreementTerms` — ONLY path to Active), `decline`, `declareIndependent` (EIP-712 `IndependenceDeclaration`), `amend(parentSig, childSig)` (creates version N+1, prospective only), `terminate` (prospective only, no clawback).
5. `RevenueVault.sol`: `payDirect(childId, amount, token)` and `reportRevenue(childId, amount, evidenceCid, isSimulated)` with dispute window and `settle(revenueEventId)`. MUST revert with `NoAcceptedAgreement()` if child has no Active agreement. Routes `amount * shareBps / 10_000` to `PayoutDistributor` and keeps remainder for child.
6. `PayoutDistributor.sol`: `loadRoot(distributionId, merkleRoot, totalAmount, token, remainderRecipient)` and pull-based `claim(distributionId, amount, proof)` with ReentrancyGuard and claimed bitmap.
7. `SuccessionManager.sol`: `registerPolicy`, `acceptRole` (EIP-712 `SuccessionAcceptance`), `ping`, `setVacation` (capped, non-chainable), `flagInactive`, `challenge`, `claimMaintainer` (reverts with explicit reasons if before challenge window, not designated, or not accepted; calls `ProjectRegistry.setMaintainer` on success). Allow configurable min durations for testnet (`MIN_INACTIVITY`, `MIN_CHALLENGE`).
8. `ExportAnchor.sol` + `MockTINR.sol` (ERC-20, 6 decimals, faucet mint for local demo).
9. Write `DeployNosih.s.sol` (writes `shared/abi/deployments/<chainId>.json`) and `SeedNovaFamily.s.sol` (seeds Nova, Alice/Dev A/Dev B, NovaX 10% agreement, NovaY independent, NovaZ 5%).
10. Write unit, fuzz, and invariant tests (`NosihInvariants.t.sol`) proving all 9 security invariants (no payout without Accepted agreement, exact share sum, no sub-fork inheritance, no early claim, no unauthorized takeover, ping cancels succession, immutable versions, prospective termination, no double-claim).
Verification: `cd contracts && forge test -vvv` must pass 100%, and `shared/abi/*.json` must be populated.

```

#### Prompt for Subagent 2 (`rust-core-env-agent`)

```
You are `rust-core-env-agent` for Nosih.
Scope: Own `crates/nosih-core`, `crates/nosih-env`, `crates/nosih-indexer`, and `crates/nosih-server`.
Build a production-grade Rust workspace (Tokio, Axum 0.8, Alloy 0.9+, SQLx with SQLite default + Postgres feature, serde, aes-gcm, argon2, rust-embed):
1. `nosih-core`: Canonical `EventEnvelope` (`nosih.event/1`), all 19 node types (N1–N19), typed edges, trust levels (L0–L5), pure deterministic graph folder `fold_graph(events, as_of_ts) -> FoldedGraph` with SHA-256 `state_root`, and `diff_graphs(before, after)`.
2. `nosih-env`: Paste-All `.env` parser supporting comments, quoted/multiline values, and variable interpolation. Encrypts persisted config at `~/.nosih/vault.enc` using AES-256-GCM (key derived via Argon2id or `NOSIH_VAULT_PASSPHRASE`, falling back to ephemeral in-memory mode if unset). Implements `ConnectorManager` with zero-restart hot-swap and async health probes for: Ethereum RPC (`eth_chainId` + `eth_blockNumber`), Deployed Contracts (`eth_getCode`), IPFS (Pinata API or local Kubo + offline CIDv1 CAS fallback), GitHub (PAT/App `/rate_limit`), Database, and Notifier (Discord/SMTP).
3. `nosih-indexer`: Subscribes/polls contract logs via `alloy` from `START_BLOCK`, decodes all 8 contracts' events using `shared/abi/`, fetches linked IPFS payloads, persists idempotently by `(tx_hash, log_index)`, and exposes `wipe_and_reindex()` for the live cache-wipe demo.
4. `nosih-server`: Axum HTTP server serving the embedded `web/dist` at `/` and all REST + SSE endpoints defined in Contract B (`/api/v1/env/apply`, `/api/v1/health/stream`, `/api/v1/events/stream`, `/api/v1/graph`, `/api/v1/nodes/:id`, `/api/v1/edges/:id`, `/api/v1/scan`, `/api/v1/verify/document`, `/api/v1/demo/clock`, `/api/v1/demo/persona`, `/api/v1/admin/reindex`, `/api/v1/export`).
Verification: `cargo test -p nosih-core -p nosih-env -p nosih-indexer -p nosih-server` green; `POST /api/v1/env/apply` hot-swaps an Anvil RPC URL and transitions `rpc` health from `disconnected` to `healthy` over SSE within 2 seconds.

```

#### Prompt for Subagent 3 (`codetrace-github-agent`)

```
You are `codetrace-github-agent` for Nosih.
Scope: Own `crates/nosih-codetrace` and `fixtures/nova-family/`.
Build a deterministic, fast Rust CodeTrace engine and GitHub connector:
1. Reference Fingerprinting (Stage 0): Classify files (`source`, `test`, `config`, `docs`, `generated`, `third_party`, `binary`). Exclude generated/third-party/tiny files (< 40 tokens or < 8 lines). Compute S2 (commit SHAs via `git2`), S3 (exact SHA-256), S4 (normalized token SHA-256), S5 (MOSS winnowing `k=12, w=10`, rightmost-min tie-break), S6 (tree-sitter AST structural hash with identifiers erased for TS/JS/Rust/Python), S9 (`package.json`, `Cargo.toml`, `go.mod`, lockfiles), and S10 (copyright headers, unique error codes like `NOVA_ERR_0042`). Compute Merkle root over sorted file hashes and output `FingerprintManifest` (`nosih.fingerprint/1`).
2. Candidate Scanning (Stages 2–6): Build an in-memory/SQLite inverted index with IDF rarity weighting (down-weight fingerprints appearing in > 0.5% of corpus). Compute Weighted Containment (WC), Reverse Containment (RC), Noisy-OR Confidence (`1 - Π(1 - w_i * s_i)`), directionality (shared commit ancestry → earlier anchored timestamp → unordered fallback), and Tiers A–F. Generate full `EvidenceBundle` (`finding.json`, `file-matches.csv`, `function-matches.csv`, `commit-overlap.txt`, `side-by-side/` excerpts, `timeline.json`, `reproduce.sh`, `bundle.sig`).
3. GitHub Connector: Verify fork relations, import contributors/activity attestations, post right-of-reply issue notifications, and execute `transfer_repo_admin` (with explicit dry-run/sandbox mode when `GITHUB_HANDOVER_MODE=sandbox`).
4. Synthetic Nova Family Generator (`fixtures/nova-family/generate.sh` or Rust binary): Deterministically creates git repos `Nova`, `NovaX`, `NovaY`, `NovaZ`, `NovaW` (stripped history + 41 identical files + 118 renamed-variable functions), `NovaV` (vendored `vendor/nova/src/core/`), and `ControlRepo` (unrelated). Include an automated mutation benchmark test reporting real measured precision/recall across all 8 mutations.
Verification: `cargo test -p nosih-codetrace` passes, `NovaW` classifies as Tier B (≥ 55% WC), `NovaV` as Vendored Component, and `ControlRepo` as Tier F Cleared (0 false positives).

```

#### Prompt for Subagent 4 (`subtle-ui-agent`)

```
You are `subtle-ui-agent` for Nosih.
Scope: Own `web/` (React 19, TypeScript 5, Vite, Tailwind CSS v4, React Flow, wagmi/viem, Lucide icons, optional `react-force-graph-3d`).
Visual Mandate (Non-AI Subtle Theme):
- Build an editorial, archival-grade aesthetic inspired by legal ledgers, cartography, and Swiss typography.
- Default to **Archival Paper** (`#F7F6F2` canvas, `#FFFFFF` cards, `#E3E1D8` 1px borders, `#181A1F` ink) with a clean toggle to **Slate Graphite** (`#14161A` canvas, `#1C1F26` cards, `#2B303B` borders, `#ECEEF2` ink).
- STRICTLY FORBIDDEN: neon glows, `#000000` pitch-black backgrounds, gradient text headings, glassmorphism blur cards, pulsing cyberpunk rings, or generic AI landing hero fluff.
- Use muted semantic tones: Plum `#5B4B8A` (Root/Proven), Steel `#2E5B88` (Fork), Ochre `#B85D19` (CodeTrace), Sage `#246B4F` (Funding), Brass `#9A7222` (Succession), Slate `#6B7280` (Independent). Use monospace (`JetBrains Mono`) for all hashes, CIDs, SHAs, and bps.
Features to Implement:
1. **Paste-All `.env` Connection Drawer** (top-bar status pill opens slide-over): single monospace textarea to paste `.env`, "Connect & Test All" button calling `POST /api/v1/env/apply`, live SSE health indicator dots for RPC/Contracts/IPFS/GitHub/DB/Notifier, mode badge (`LOCAL ANVIL` / `AMOY TESTNET` / `PRODUCTION`), and one-click "Load Local Anvil Preset".
2. **Project Universe Canvas**: React Flow 2D default with 5 view lenses (Lineage, Contributors, Economics, Governance, Evidence), all 19 node shapes/badges (N1–N19), typed edge styles, L0–L5 trust chips, Cmd/Ctrl-K global search, filter bar, Compare Mode (Shift-click 2 nodes), and an optional subtle 3D WebGL toggle.
3. **9-Tab Universal Node & Edge Inspector**: Right drawer + full-screen deep view with Overview, Relationships, Log (expandable raw JSON + Verify button), Documents, Verification (live step-by-step green checks), Code Evidence (interactive file table + side-by-side diff with renamed identifiers), Money (waterfall + Claim button), Governance (health meter + succession timeline), and Export.
4. **Time Machine History Rail**: Vertical event timeline, date scrubber (`GET /api/v1/graph?at=`), playback controls, Before/After diff mode, state-root verification badge, and historical banner (`Viewing Nova as it was on ...`).
5. **Action Wizards & Demo Bar**: OpenFund Agreement Builder + Revenue Simulator (clearly badged `SIMULATED`), Succession Control Room + Demo Clock fast-forward button, Persona Switcher (Alice, Dev A, Dev B, NovaX, NovaY, Attacker), and Export Center modal with scope checkbox tree.
Verification: `cd web && npm run typecheck && npm run build` succeeds cleanly with zero TypeScript errors and outputs static bundle to `web/dist/` for `rust-embed`.

```

#### Prompt for Subagent 5 (`export-demo-qa-agent`)

```
You are `export-demo-qa-agent` for Nosih.
Scope: Own `crates/nosih-export`, `crates/nosih-cli`, and `tests/e2e/`.
Build:
1. `nosih-export`: Packages scoped exports into `.nosihbundle` (deterministic ZIP with `manifest.json` SHA-256 per file + bundle root hash, `graph/graph.json`, `graph/graph.graphml`, `graph/family.svg`, `events/events.ndjson`, `events/events.csv`, `projects/`, `agreements/`, `succession/`, `evidence/`, `money/`, `chain/transactions.json`, `verify/README.md`, `verify/verify.sh`). Also generates standalone Credit Report PDF/Markdown, `ATTRIBUTION.md`, `NOTICE`, CycloneDX SBOM JSON, and SVG README badge. Optionally calls `ExportAnchor.anchor(bundleRoot)`.
2. `nosih-cli`: Unified binary `nosih` with subcommands:
   - `nosih serve [--port 8787] [--env-file .env] [--open]`
   - `nosih demo seed [--anvil-url http://127.0.0.1:8545]`
   - `nosih demo clock --days 91`
   - `nosih scan --parent <projectId> --target <url-or-path> [--private-hashes-only]`
   - `nosih export --scope family --id <projectId> --out <file.nosihbundle> [--anchor]`
   - `nosih verify <bundle.nosihbundle> [--rpc-url <url>]` (verifies every file hash, bundle root, EIP-712 signatures, Merkle proofs, and optional on-chain tx receipts; returns exit code 0/1/2/3 with clear table output).
   - `nosih reindex --wipe`
3. `tests/e2e/`: Automated test harness covering: (a) Paste-All `.env` connection, (b) full Nova family seed + NovaX 10% payout + NovaY revert check, (c) live NovaW CodeTrace scan + ControlRepo cleared, (d) 91-day clock advance + Attacker revert + Dev A claim + second payout continuity, (e) cache-wipe rebuild verifying identical `state_root`, and (f) `.nosihbundle` export + `nosih verify` passing offline and online.
Verification: `cargo test --workspace` and `./tests/e2e/run_full_demo_e2e.sh` pass 100% against a fresh Anvil instance.

```

## 3. 7-Phase Execution Roadmap (Hackathon Sprint & Production Track)

Each phase pairs a **36–48h Hackathon Timebox** with a **6-Week Production Timebox**, explicit **Verification Gates**, and a **Rollback Fallback** so the demo never stalls.

| Phase | Core Objective | Lead Subagents | Hackathon Timebox | Production Timebox | 
| ----- | ----- | ----- | ----- | ----- | 
| **Phase 1** | Skeleton, Contracts, Rust Workspace & Paste-All `.env` Bootstrap | Subagents 1, 2, 4 | Hours 0–8 | Week 1 | 
| **Phase 2** | Consent, EIP-712 Agreements, RevenueVault & OpenFund Simulator | Subagents 1, 2, 4 | Hours 8–15 | Week 2 | 
| **Phase 3** | Succession Control, Heartbeat, Challenge Window & GitHub Handover | Subagents 1, 2, 3, 4 | Hours 15–21 | Week 3 | 
| **Phase 4** | Event-Sourced Graph API, Time Machine Rail & 9-Tab Universal Inspector | Subagents 2, 4 | Hours 21–27 | Week 4 | 
| **Phase 5** | CodeTrace Engine (S2–S6, S9–S10), Evidence Bundles & Nova Family Fixtures | Subagents 3, 2, 4 | Hours 27–34 | Week 5 | 
| **Phase 6** | Export Center (`.nosihbundle`), `nosih verify` CLI, Cache-Wipe & Demo Harness | Subagents 5, 4 | Hours 34–42 | Week 6 (Days 1–3) | 
| **Phase 7** | Risk Radar, Optional 3D Toggle, Council Fallback & Production Hardening | All Subagents | Hours 42–48 (stretch) | Week 6 (Days 4–5) | 

### Phase 1: Skeleton, Contracts, Rust Workspace & Paste-All `.env` Bootstrap

* **Checklist:**

  * \[ \] Freeze `shared/schemas/*.json` and `shared/openapi.yaml` (Wave 0).

  * \[ \] Deploy `ProjectRegistry` and `MockTINR` to local Anvil (`chainId 31337`); export ABIs to `shared/abi/`.

  * \[ \] Implement `nosih-env` Paste-All parser, AES-256-GCM vault, and SSE `/api/v1/health/stream`.

  * \[ \] Implement `nosih-indexer` log polling for `ProjectRegistered` and `ForkRegistered` into SQLite.

  * \[ \] Ship Archival Paper / Slate Graphite Tailwind theme, Paste-`.env` Connection Drawer, and basic React Flow canvas rendering Nova + NovaX.

* **Verification Gate:** Run `anvil &`, launch `nosih serve`, paste `.env` into UI drawer, observe green RPC + Contracts + DB health dots, run `forge script SeedNovaFamily.s.sol`, and verify Nova + NovaX appear on canvas within 2 seconds.

* **Rollback Fallback:** If `alloy` WebSocket subscriptions flake, lock `nosih-indexer` to deterministic HTTP `eth_getLogs` polling every 1,000ms.

### Phase 2: Consent, EIP-712 Agreements, RevenueVault & OpenFund Simulator

* **Checklist:**

  * \[ \] Deploy `AttributionRegistry`, `AgreementManager`, `RevenueVault`, and `PayoutDistributor` with full unit/fuzz tests.

  * \[ \] Implement dual-tier IPFS adapter (Pinata + local CIDv1 CAS fallback) and `/api/v1/verify/document`.

  * \[ \] Wire EIP-712 signing in UI (`wagmi`/`viem` + Demo Persona Switcher) for `AgreementTerms`, `AttributionLine`, and `IndependenceDeclaration`.

  * \[ \] Build OpenFund Agreement Builder wizard, Revenue Simulator (`SIMULATED` badge + `tINR`), animated green `funds` edge vs. grey dashed `independent` edge, and contributor Claim button.

* **Verification Gate:** NovaX accepts 10% agreement; ₹10,00,000 simulated revenue splits into ₹50,000 (Alice), ₹30,000 (Dev A), ₹20,000 (Dev B) claimable via Merkle proof; NovaY revenue attempt visibly reverts with `NoAcceptedAgreement`.

* **Rollback Fallback:** If browser wallet popups slow down live demos, enable `NOSIH_DEMO_AUTO_SIGN=true` for prefunded Anvil persona keys while keeping standard MetaMask/WalletConnect active for real wallets.

### Phase 3: Succession Control, Heartbeat, Challenge Window & GitHub Handover

* **Checklist:**

  * \[ \] Deploy `SuccessionManager` with policy registration, successor EIP-712 acceptance, heartbeat `ping()`, vacation pause, `flagInactive()`, `challenge()`, and `claimMaintainer()`.

  * \[ \] Implement `POST /api/v1/demo/clock` (`evm_increaseTime` + `evm_mine`) strictly gated to `NOSIH_MODE=anvil`.

  * \[ \] Build Succession Control Room UI: maintainer health meter, timeline bar, rejected attacker attempts log, and eligibility checklist (`✓ ✓ ✓`).

  * \[ \] Wire GitHub App/PAT `transfer_repo_admin` (supporting `sandbox` dry-run mode and `live` org-repo mode) emitting `RepoAdminTransferred`.

* **Verification Gate:** Advance clock 91 days → flag inactivity → Attacker `claimMaintainer` reverts (`NotDesignatedSuccessor`) and logs in panel → advance 14 days → Dev A claims → `MaintainerActivated` + `RepoAdminTransferred` emitted → second NovaX revenue event still distributes seamlessly.

* **Rollback Fallback:** Keep `GITHUB_HANDOVER_MODE=sandbox` for live stage demos so GitHub rate limits or 2FA prompts cannot interrupt the succession beat.

### Phase 4: Event-Sourced Graph API, Time Machine Rail & 9-Tab Universal Inspector

* **Checklist:**

  * \[ \] Complete `fold_graph(events, as_of_ts)` with deterministic SHA-256 `state_root` and `diff_graphs(t1, t2)`.

  * \[ \] Implement all 9 Universal Inspector tabs (Overview, Relationships, Log, Documents, Verification, Code Evidence, Money, Governance, Export) across all 19 node types (N1–N19) and edge panels.

  * \[ \] Build Time Machine History Rail: vertical grouped timeline, scrubber slider, animated playback, Before/After diff overlay (green added / amber changed / red terminated), and historical banner.

  * \[ \] Add 5 graph view lenses (Lineage, Contributors, Economics, Governance, Evidence), Cmd/Ctrl-K search, and Shift-click Compare Mode.

* **Verification Gate:** Scrubbing Time Machine to `T = registration + 1s` hides NovaX/NovaY/NovaW and dims their inspector fields to `"Not yet created"`; clicking Verify on any historical event recovers its exact on-chain signature.

* **Rollback Fallback:** If animated playback frame rates dip on huge graphs, step cleanly by discrete event index (`←`/`→`) with CSS transitions rather than physics re-simulation.

### Phase 5: CodeTrace Engine (S2–S6, S9–S10), Evidence Bundles & Nova Family Fixtures

* **Checklist:**

  * \[ \] Implement `nosih-codetrace` Stage 0 fingerprinting and Stages 2–6 pairwise scanning with tree-sitter AST (TS/JS/Rust/Python) and MOSS winnowing (`k=12, w=10`).

  * \[ \] Implement IDF rarity weighting, third-party/generated exclusion, directionality timeline, and Noisy-OR scoring into Tiers A–F.

  * \[ \] Generate synthetic `Nova`, `NovaX`, `NovaY`, `NovaZ`, `NovaW`, `NovaV`, and `ControlRepo` fixtures; run the 8-mutation benchmark and record real measured precision/recall.

  * \[ \] Wire `POST /api/v1/scan`, `ReuseClaims.submitClaim`, Code Evidence tab (file table + side-by-side diff highlighting renamed variables), and 14-day Right-of-Reply actions.

* **Verification Gate:** Pasting `NovaW` URL/path into Scan UI adds a hatched ochre N3 node (`Detached Derivative, Tier B, ~62% WC`) within 5 seconds; `ControlRepo` returns `Tier F: Cleared`; running `reproduce.sh` reproduces the identical `finding.json` hash.

* **Rollback Fallback:** Pre-clone `fixtures/nova-family/` locally inside the demo environment and map `https://github.com/nosih-demo/NovaW` to the local fixture mirror when `CODETRACE_LOCAL_MIRROR_DIR` is set, guaranteeing sub-3-second scans even on conference Wi-Fi.

### Phase 6: Export Center (`.nosihbundle`), `nosih verify` CLI, Cache-Wipe & Demo Harness

* **Checklist:**

  * \[ \] Implement `nosih-export` for all scopes (node, edge, selection, family, view, time-slice, diff) and formats (`.nosihbundle`, GraphML, SVG, NDJSON, CSV, Credit Report PDF/MD, CycloneDX SBOM, `ATTRIBUTION.md`, `NOTICE`).

  * \[ \] Wire `ExportAnchor.anchor(bundleRoot)` on-chain stamping and Export Center checkbox-tree modal.

  * \[ \] Implement `nosih verify <file.nosihbundle>` offline + online RPC verifier and `nosih reindex --wipe`.

  * \[ \] Run full E2E script (`tests/e2e/run_full_demo_e2e.sh`) and record a 6-minute backup demo video.

* **Verification Gate:** `nosih reindex --wipe` produces `stateRootBefore == stateRootAfter`; `nosih verify nova-family.nosihbundle` exits `0` with all file hashes, EIP-712 signers, and Merkle proofs verified; modifying 1 byte inside the zip causes `nosih verify` to exit `1`.

* **Rollback Fallback:** If Chromium headless PDF rendering is unavailable on a minimal host, emit print-styled HTML + Markdown + Typst/pure-Rust PDF (`printpdf`) so exports never depend on a browser binary.

### Phase 7: Polish, Risk Radar, Optional 3D Toggle & Production Hardening *(Stretch / Week 6)*

* **Checklist:**

  * \[ \] Implement **Maintainer Risk Radar** (`Risk = 0.35·singleMaintainer + 0.25·noPolicy + 0.20·descendantImpact + 0.20·silenceRatio`).

  * \[ \] Add subtle **3D WebGL View Toggle** (`react-force-graph-3d` with matte archival palette, disabled by default).

  * \[ \] Implement `SuccessionManager` Council Fallback (M-of-N contributor-weighted vote) and Postgres production pool tuning.

  * \[ \] Deploy contracts to **Polygon Amoy (`80002`)**, verify on Polygonscan, and publish self-host Docker Compose kit.

* **Verification Gate:** Switching `.env` from `NOSIH_MODE=anvil` to `NOSIH_MODE=amoy` inside the Connection Drawer reconnects the entire UI to Polygon Amoy without restarting `nosih`.

## 4. Master `.env` Paste-All Template & Live Connector Architecture

### 4.1 How Paste-All `.env` Works Inside Nosih

Nosih eliminates multi-service configuration sprawl by treating `.env` as a **runtime-hot-swappable connection manifest**:

1. **Single-Paste Ingestion:** On first launch (`nosih serve`), if no encrypted vault exists, the UI opens directly to a subtle **Connect Nosih** drawer (or runs immediately in zero-config Local Anvil Demo Mode). The user pastes their entire `.env` block into one monospace editor and clicks **Connect & Verify All**.

2. **Parser & Encrypted Vault (`nosih-env`):** The backend strips comments, parses key-value pairs, validates types (URLs, hex addresses, chain IDs, private key lengths), masks secrets in all API responses (`ghp_****9a2f`), and encrypts the payload to `~/.nosih/vault.enc` using **AES-256-GCM** with an **Argon2id**-derived key (or keeps it strictly in RAM if `Persist encrypted` is unchecked).

3. **Zero-Restart Hot-Swap:** `ConnectorManager` swaps `Arc<RwLock<...>>` handles for the Ethereum `Provider`, `IpfsClient`, `GitHubClient`, `DbPool`, and `Notifier`, then restarts the indexer cursor if `CHAIN_ID` or `PROJECT_REGISTRY_ADDRESS` changed.

4. **Live SSE Health Probes:** `/api/v1/health/stream` immediately pushes per-connector telemetry (`latency_ms`, `status: healthy | degraded | disconnected`, `detail`) so the user sees every service turn green in real time.

### 4.2 Complete Annotated Master `.env` Template

Copy, uncomment the desired mode block (Anvil Local, Polygon Amoy Testnet, or Production), and paste directly into Nosih's **Connection Drawer** (or save as `.env` beside the `nosih` binary):

```
# ==============================================================================
# NOSIH MASTER .ENV — PASTE ALL AT ONCE IN NOSIH CONNECTION DRAWER
# ==============================================================================

# --- 1. RUNTIME MODE & SERVER -------------------------------------------------
# Options: anvil | amoy | production
NOSIH_MODE=anvil
NOSIH_HOST=127.0.0.1
NOSIH_PORT=8787
NOSIH_LOG_LEVEL=info
# Passphrase for ~/.nosih/vault.enc (leave blank for RAM-only session vault)
NOSIH_VAULT_PASSPHRASE=nosih-local-dev-passphrase
# Default UI theme: archival-paper | slate-graphite
NOSIH_DEFAULT_THEME=archival-paper

# --- 2. BLOCKCHAIN RPC & CHAIN SELECTION --------------------------------------
# [A] Local Anvil Demo Mode (default)
CHAIN_ID=31337
RPC_HTTP_URL=http://127.0.0.1:8545
RPC_WS_URL=ws://127.0.0.1:8545
START_BLOCK=0

# [B] Polygon Amoy Testnet Mode (uncomment & set NOSIH_MODE=amoy)
# CHAIN_ID=80002
# RPC_HTTP_URL=https://rpc-amoy.polygon.technology
# RPC_WS_URL=wss://polygon-amoy-bor-rpc.publicnode.com
# START_BLOCK=14500000
# BLOCK_EXPLORER_URL=https://amoy.polygonscan.com

# [C] Production Mode (e.g., Base / Polygon PoS / Optimism — set NOSIH_MODE=production)
# CHAIN_ID=137
# RPC_HTTP_URL=https://polygon-mainnet.g.alchemy.com/v2/REPLACE_WITH_KEY
# RPC_WS_URL=wss://polygon-mainnet.g.alchemy.com/v2/REPLACE_WITH_KEY
# START_BLOCK=65000000
# BLOCK_EXPLORER_URL=https://polygonscan.com

# --- 3. SMART CONTRACT ADDRESSES ----------------------------------------------
# Leave blank in anvil mode to auto-load from shared/abi/deployments/31337.json
PROJECT_REGISTRY_ADDRESS=
ATTRIBUTION_REGISTRY_ADDRESS=
REUSE_CLAIMS_ADDRESS=
AGREEMENT_MANAGER_ADDRESS=
REVENUE_VAULT_ADDRESS=
PAYOUT_DISTRIBUTOR_ADDRESS=
SUCCESSION_MANAGER_ADDRESS=
EXPORT_ANCHOR_ADDRESS=
PAYMENT_TOKEN_ADDRESS=

# --- 4. SIGNERS & DEMO PERSONA SWITCHER ---------------------------------------
# Deployer / Attester key (used by CodeTrace & GitHub App to sign attestations)
# Default below is Anvil Account #0 — NEVER use Anvil keys on mainnet!
ATTESTER_PRIVATE_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80

# Demo Persona Switcher (ONLY active when NOSIH_MODE=anvil)
NOSIH_DEMO_ENABLE_PERSONAS=true
NOSIH_DEMO_ENABLE_CLOCK=true
PERSONA_ALICE_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80
PERSONA_DEVA_KEY=0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d
PERSONA_DEVB_KEY=0x5de4111afa1a4b94908f83103eb1f1706367c2e68ca870fc3fb9a804cdab365a
PERSONA_NOVAX_KEY=0x7c852118294e51e653712a81e05800f419141751be58f605c371e15141b007a6
PERSONA_NOVAY_KEY=0x47e179ec197488593b187f80a00eb0da91f1b9d0b13f8733639f19c30a34926a
PERSONA_ATTACKER_KEY=0x8b3a350cf5c34c9194ca85829a2df0ec3153be0318b5e2d3348e872092edffba

# --- 5. REBUILDABLE CACHE DATABASE --------------------------------------------
# Zero-config SQLite (default) or Postgres URL for production
DATABASE_URL=sqlite://./.nosih/cache.db?mode=rwc
# DATABASE_URL=postgres://nosih:strongpass@127.0.0.1:5432/nosih_cache

# --- 6. IPFS CONTENT-ADDRESSED STORAGE (DUAL-TIER) ----------------------------
# Mode: local_cas | kubo | pinata | dual (Pinata primary + local CAS mirror)
IPFS_MODE=local_cas
IPFS_LOCAL_CAS_DIR=./.nosih/ipfs-cas
IPFS_KUBO_API_URL=http://127.0.0.1:5001
PINATA_JWT=
PINATA_GATEWAY_URL=https://gateway.pinata.cloud/ipfs

# --- 7. GITHUB CONNECTOR (FORK VERIFICATION, ACTIVITY & HANDOVER) -------------
# Auth: pat | app | disabled
GITHUB_AUTH_MODE=disabled
GITHUB_PAT=
GITHUB_APP_ID=
GITHUB_APP_INSTALLATION_ID=
GITHUB_APP_PRIVATE_KEY_BASE64=
GITHUB_WEBHOOK_SECRET=
# Handover mode: sandbox (signed attestation without mutating real org) | live
GITHUB_HANDOVER_MODE=sandbox
GITHUB_DEMO_ORG=nosih-demo

# --- 8. CODETRACE ENGINE TUNING -----------------------------------------------
CODETRACE_WINNOW_K=12
CODETRACE_WINNOW_W=10
CODETRACE_MIN_TOKENS=40
CODETRACE_MIN_LINES=8
CODETRACE_IDF_MAX_FREQ=0.005
CODETRACE_REPLY_WINDOW_DAYS=14
# Optional offline mirror for instant conference/demo scanning of NovaW/NovaV/ControlRepo
CODETRACE_LOCAL_MIRROR_DIR=./fixtures/nova-family/repos

# --- 9. NOTIFICATIONS (OPTIONAL) ----------------------------------------------
DISCORD_WEBHOOK_URL=
SMTP_HOST=
SMTP_PORT=587
SMTP_USER=
SMTP_PASS=
SMTP_FROM=alerts@nosih.local

# --- 10. WALLETCONNECT (OPTIONAL FOR NON-LOCAL WALLETS) -----------------------
VITE_WALLETCONNECT_PROJECT_ID=

```

### 4.3 Variable-to-Connector Wiring Reference

| Variable Group | What Nosih Connects Automatically | Behavior When Omitted / Degraded | 
| ----- | ----- | ----- | 
| `RPC_HTTP_URL`, `CHAIN_ID` | `alloy` Ethereum provider, block poller, tx verifier, and UI chain config | App boots in Setup Drawer mode with amber `RPC Disconnected` pill | 
| `*_ADDRESS` | Binds all 8 smart contracts + `MockTINR` to indexer & UI ABI hooks | Auto-discovers from `shared/abi/deployments/<CHAIN_ID>.json` if present | 
| `IPFS_MODE`, `PINATA_JWT` | Pins agreements, attribution snapshots, manifests, and evidence bundles | Seamlessly falls back to `local_cas` using identical CIDv1 (SHA-256) hashes | 
| `GITHUB_AUTH_MODE`, `GITHUB_PAT` / `APP_*` | Verifies fork graphs, fetches maintainer activity, posts reply issues, runs handover | Operates in `sandbox` attestation mode; fork verification relies on S2/S5 CodeTrace | 
| `DATABASE_URL` | Initializes SQLx read cache & runs embedded migrations | Defaults to local `./.nosih/cache.db` (zero external DB install needed) | 
| `CODETRACE_LOCAL_MIRROR_DIR` | Resolves `nosih-demo/*` URLs to local synthetic git repos in < 2s | Clones public GitHub URLs directly over HTTPS into temp workspace | 
| `NOSIH_DEMO_ENABLE_CLOCK` | Enables `POST /api/v1/demo/clock` (`evm_increaseTime`) button in UI | Hard-disabled (`403 Forbidden`) whenever `NOSIH_MODE != anvil` | 

## 5. Step-by-Step Build, Run & Verification Commands

### 5.1 Prerequisites & Toolchain Verification

```
# Verify Rust (1.82+), Foundry (forge/anvil/cast), Node.js (20+), and Git
rustc --version && cargo --version
forge --version && anvil --version && cast --version
node --version && npm --version && git --version

```

### 5.2 Smart Contract Build, Fuzz/Invariant Tests & Local Deploy

```
# 1. Run full unit, fuzz (256+ runs), and invariant suite
cd contracts
forge install OpenZeppelin/openzeppelin-contracts --no-commit
forge test -vvv --fuzz-runs 256

# 2. Start local Anvil chain in Terminal 1 (or background)
anvil --chain-id 31337 --block-time 1 --port 8545

# 3. Deploy all 8 contracts + MockTINR and export ABIs + deployments/31337.json
forge script script/DeployNosih.s.sol:DeployNosih \
  --rpc-url http://127.0.0.1:8545 \
  --broadcast --private-key 0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80
cd ..

```

### 5.3 Frontend Build & Single-Binary Rust Release Build

```
# 1. Typecheck and build Subtle UI into web/dist/ (embedded by rust-embed)
cd web
npm ci
npm run typecheck
npm run build
cd ..

# 2. Generate synthetic Nova family git repositories (Nova, NovaX, NovaY, NovaZ, NovaW, NovaV, ControlRepo)
./fixtures/nova-family/generate.sh

# 3. Run all Rust unit tests + CodeTrace 8-mutation precision/recall benchmark
cargo test --workspace

# 4. Compile unified production release binary
cargo build --release --bin nosih
ls -lh ./target/release/nosih

```

### 5.4 Running Nosih, Seeding, Scanning, Exporting & Verifying

```
# 1. Start the unified Nosih server (opens Subtle UI at http://127.0.0.1:8787)
./target/release/nosih serve --port 8787 --open

# 2. Paste your .env block in the Connection Drawer (or pass --env-file .env)
#    Wait until all connector dots turn green on the top bar.

# 3. Seed the complete Nova ecosystem on Anvil (Nova + 3 contributors + NovaX/Y/Z + policies)
./target/release/nosih demo seed --anvil-url http://127.0.0.1:8545

# 4. Run a CLI CodeTrace scan against NovaW (detached copy) and ControlRepo (unrelated)
./target/release/nosih scan --parent nova --target ./fixtures/nova-family/repos/NovaW
./target/release/nosih scan --parent nova --target ./fixtures/nova-family/repos/ControlRepo

# 5. Fast-forward Anvil chain time by 91 days for succession demo
./target/release/nosih demo clock --days 91

# 6. Export the full Nova Lineage Bundle and anchor its root on-chain
./target/release/nosih export --scope family --id nova --out ./nova-family.nosihbundle --anchor

# 7. Verify the exported bundle offline (hashes, EIP-712 signers, Merkle proofs) & online (RPC)
./target/release/nosih verify ./nova-family.nosihbundle --rpc-url http://127.0.0.1:8545

```

### 5.5 End-to-End Acceptance & Cache-Wipe Rebuild Verification

```
# 1. Capture current folded graph state_root
ROOT_BEFORE=$(curl -s http://127.0.0.1:8787/api/v1/graph | jq -r '.stateRoot')

# 2. Wipe the entire SQLite/Postgres cache and rebuild purely from chain logs + IPFS
./target/release/nosih reindex --wipe

# 3. Verify bit-for-bit identical graph state_root
ROOT_AFTER=$(curl -s http://127.0.0.1:8787/api/v1/graph | jq -r '.stateRoot')
echo "Before: $ROOT_BEFORE"
echo "After : $ROOT_AFTER"
test "$ROOT_BEFORE" = "$ROOT_AFTER" && echo "PASS: Rebuildable cache invariant verified."

# 4. Run full automated E2E suite
./tests/e2e/run_full_demo_e2e.sh

```

## 6. Minute-by-Minute 6-Minute Demo Rehearsal & Judge Q&A Playbook

### 6.1 Pre-Flight T-15 Minute Checklist & Fallbacks

| Check | Action | Fallback If Broken | 
| ----- | ----- | ----- | 
| **1. Clean State** | Restart Anvil fresh, deploy contracts, run `nosih serve`, verify 0 stale rows | Load pre-snapshotted Anvil state (`anvil --load-state ./demo-state.json`) | 
| **2. Paste-All `.env`** | Keep `.env` copied to clipboard ready to demonstrate 1-paste connection in 5 seconds | Click `"Load Local Anvil Preset"` button inside Connection Drawer | 
| **3. Screen & Theme** | Set browser zoom to `110%`, verify **Archival Paper** light theme (high contrast on projectors) | Toggle to **Slate Graphite** if room lighting is very dark | 
| **4. Offline Safety** | Confirm `IPFS_MODE=local_cas`, `GITHUB_HANDOVER_MODE=sandbox`, `CODETRACE_LOCAL_MIRROR_DIR` set | Zero dependency on venue Wi-Fi; entire 6-minute flow runs 100% locally | 
| **5. Terminal Ready** | Open split terminal at bottom/second desktop for `nosih verify` and `nosih reindex --wipe` | Keep recorded 6-minute MP4 backup ready in a browser tab | 

### 6.2 Minute-by-Minute 6-Minute Live Demo Script

| Time | Beat & Spoken Hook | Exact UI / CLI Actions | On-Screen Proof Judges See | 
| ----- | ----- | ----- | ----- | 
| **0:00 – 0:30** | **The Problem & Zero-Friction Setup:** *"Git copies code. It does not copy credit, funding, or continuity. Meet Nosih — one Rust binary, one `.env` paste."* | Open Connection Drawer → paste `.env` → click **Connect & Verify All**. | All 5 connector probes (Anvil RPC, 8 Contracts, IPFS CAS, CodeTrace, Cache DB) flip green in < 2s. | 
| **0:30 – 1:15** | **Root Registration & Attribution:** *"Alice registers Nova with three co-signed contributors and a 90-day succession policy."* | Switch persona to **Alice** → open **Nova** (N1) panel → click **Attribution** & **Governance** tabs. | Co-signed weights (Alice 50%, Dev A 30%, Dev B 20%) with green EIP-712 ticks; genesis fingerprint Merkle root anchored on-chain. | 
| **1:15 – 1:45** | **Branching Family Graph:** *"NovaX, NovaY, and NovaZ fork Nova — lineage is a typed DAG, not a flat URL."* | Show **Lineage** view with `Nova → NovaX`, `NovaY`, `NovaZ`; click **NovaX** (N2) Credit view. | L3/L4 trust badges; NovaX shows own contributors plus *Inherited from Nova: Alice, Dev A, Dev B (62% traced code)*. | 
| **1:45 – 2:45** | **CodeTrace Live Scan:** *"Real reuse strips git history and renames variables. Watch CodeTrace catch NovaW without accusing ControlRepo."* | Paste `NovaW` URL → click **Scan**. Then paste `ControlRepo` → click **Scan**. Click new orange **NovaW** (N3) node → **Code Evidence** tab. | Hatched ochre node pops onto graph: *Detached Derivative, Tier B, 62% WC, 41 identical files, 118 renamed-variable functions*. Side-by-side diff highlights renamed tokens; direction timeline proves Nova's anchor came first; `ControlRepo` shows **Tier F: Cleared**. | 
| **2:45 – 3:55** | **Voluntary Consent & OpenFund:** *"Evidence never creates debt. Only an EIP-712 signature moves money."* | Switch to **NovaX** → accept 10% agreement (green animated `funds` edge). Switch to **NovaY** → declare Independence (grey dashed edge). Trigger **₹10,00,000 SIMULATED** revenue on both. | NovaX routes ₹1,00,000 through `PayoutDistributor` → Alice claims ₹50k, Dev A ₹30k, Dev B ₹20k. NovaY visibly reverts: `NoAcceptedAgreement — ₹0 distributed`. | 
| **3:55 – 4:50** | **Succession Control & Continuity:** *"What if Alice vanishes? No hostile takeovers, no dead projects."* | Open **Demo Clock** → advance **91 days** → click **Flag Inactive**. Switch to **Attacker** → attempt `claimMaintainer`. Advance **14 days** → switch to **Dev A** → claim. Trigger 2nd NovaX revenue event. | Attacker tx reverts (`NotDesignatedSuccessor`) and appears in Rejected Attempts log. Dev A passes eligibility (`✓ ✓ ✓`), activates on-chain, GitHub handover logs `RepoAdminTransferred`, and 2nd revenue event still pays seamlessly. | 
| **4:50 – 5:35** | **Time Machine & Rebuildable Truth:** *"Every pixel on screen is folded from chain events — not our server."* | Press `T` (Time Machine) → scrub back before forks → toggle **Before/After Diff** → click **Verify** on Agreement v1. | Graph shrinks and regrows with green/amber diff highlights; verification card shows live IPFS fetch ✓, SHA-256 ✓, 2 EIP-712 signers ✓. | 
| **5:35 – 6:00** | **Portable Export & Offline Verify:** *"Leave Nosih anytime and still prove your history."* | Click **Nova → Export → Lineage Bundle** (anchor on-chain) → run `nosih verify nova-family.nosihbundle` in terminal. | Terminal prints green checkmarks for every file hash, EIP-712 signature, Merkle proof, and on-chain tx receipt. Close: *"Open-source history, credit, and continuity — portable across forks, by consent, verifiable by anyone."* | 

### 6.3 Tough Judge Q&A Playbook

| \# | Likely Judge Question | Concise, Grounded Answer | 
| ----- | ----- | ----- | 
| **1** | *Doesn't this violate MIT / Apache-2.0 by forcing forks to pay?* | **No.** Our golden rule separates Evidence, Claims, and Consent. CodeTrace only creates technical evidence. `RevenueVault` literally reverts (`NoAcceptedAgreement`) unless the child signs an EIP-712 agreement. NovaY proves a fork can declare independence and pay ₹0 forever. | 
| **2** | *How do you verify real-world off-chain revenue?* | We don't pretend a smart contract can spy on bank accounts. OpenFund supports three explicit modes: trustless on-chain payment, attested revenue reports with an evidence CID and 7-day dispute window (optionally auditor co-signed), and clearly labelled `SIMULATED` mode for demos. | 
| **3** | *What stops someone from gaming CodeTrace with false accusations?* | Four controls: IDF rarity weighting filters boilerplate, third-party/generated files are excluded, directionality relies on earlier on-chain anchored timestamps (never spoofable git dates), and every Tier B/C finding enters a 14-day Right-of-Reply window before publication. Every scan ships a deterministic `reproduce.sh`. | 
| **4** | *What if a maintainer loses their private key or is hospitalized?* | Maintainers can set bounded Vacation Mode to prevent false alarms. If they genuinely vanish or lose keys, any wallet can flag silence after the threshold, triggering a 14-day challenge window and notifications; only pre-designated, explicitly accepting successors can claim in order, with an optional contributor-weighted council fallback. | 
| **5** | *Can a smart contract actually transfer GitHub admin rights?* | Not directly — and we never conflate the two. `SuccessionManager` is the authoritative source of truth (`MaintainerActivated`); the GitHub App/PAT connector executes the off-chain admin transfer and logs `RepoAdminTransferred`, with retryable status if permissions need attention. | 
| **6** | *What happens if Nosih's servers shut down tomorrow?* | Nothing is lost. Our SQLite/Postgres database is a disposable cache — we can run `nosih reindex --wipe` right now and reconstruct the identical `state_root` from chain logs and IPFS. Plus, any user can download a `.nosihbundle` and verify every signature and Merkle proof completely offline with `nosih verify`. | 
| **7** | *Why build the backend in Rust instead of Node/TypeScript?* | Three reasons: (1) `tree-sitter` AST + winnowing runs natively at microsecond speed without `node-gyp` failures, (2) `rust-embed` packs the entire React UI, Axum API, indexer, and CodeTrace engine into one portable binary (`nosih`), and (3) Paste-All `.env` + AES-256-GCM vault lets any OSS team self-host in 30 seconds. | 
| **8** | *Why not put the source code or full manifests on-chain?* | Cost, privacy, and immutability bloat. Only 32-byte Merkle roots, IPFS CIDs, and EIP-712 hashes live on-chain. For private repos, `nosih scan --private-hashes-only` runs locally and emits only salted/hashed fingerprints — source code never leaves the developer's machine. | 
| **9** | *What if a child fork is forked again (sub-fork)? Does it inherit the 10% obligation?* | **Never.** Consent is strictly non-transitive. A sub-fork inherits *attribution* (traced-code credit chain) automatically, but financial agreements never cascade unless the sub-fork signs its own EIP-712 agreement. | 
| **10** | *How accurate is your CodeTrace engine in practice?* | Rather than claiming magic, we run an automated 8-mutation benchmark against the Nova corpus (stripped history, renamed identifiers, reformatted code, reordered functions, 50% deletion, vendored folder, unrelated control, common ancestor) and report our real measured precision/recall directly in the test suite. | 

## 7. Deep Engineering Appendices (Schemas, Event Matrix, UI Tokens & Production Self-Host)

### Appendix A: Copy-Paste Prompt for Integration Lead (`orchestrator`)

Use this prompt after Wave 1 subagents complete their initial branches to coordinate Wave 2 integration, embedded UI compilation, and Wave 3 E2E verification:

```
You are the Integration Lead (`orchestrator`) for Nosih.
Your job is to merge, verify, and package outputs from all 5 subagents into a single release binary (`./target/release/nosih`) with zero interface drift.
Execute strictly in order:
1. Interface Drift Audit:
   - Verify `shared/abi/*.json` exported by `contracts-agent` matches the `alloy::sol!` bindings in `crates/nosih-indexer` and the `viem` ABI imports in `web/src/abi/`.
   - Verify all 4 EIP-712 typed structs (`AgreementTerms`, `AttributionLine`, `SuccessionAcceptance`, `IndependenceDeclaration`) use identical field names, types, and domain (`name: "Nosih"`, `version: "1"`).
   - Verify `shared/openapi.yaml` matches every Axum route in `crates/nosih-server` and every fetch/SSE client call in `web/src/api/`.
2. Build & Embed Pipeline:
   - Run `cd contracts && forge test -vvv` (must be 100% green).
   - Run `cd web && npm ci && npm run typecheck && npm run build` so `web/dist/` is fresh before compiling `nosih-server`.
   - Run `./fixtures/nova-family/generate.sh` so local CodeTrace fixtures exist.
   - Run `cargo test --workspace` and `cargo build --release --bin nosih`.
3. Cross-Agent Live Smoke Test:
   - Boot `anvil --chain-id 31337 --port 8545` and deploy via `DeployNosih.s.sol`.
   - Start `./target/release/nosih serve --port 8787`, apply `.env.example` via `POST /api/v1/env/apply`, and assert all SSE connector statuses return `healthy`.
   - Run `./tests/e2e/run_full_demo_e2e.sh`, including `nosih reindex --wipe` state-root equality and `nosih verify` on an exported `.nosihbundle` (both pass case and 1-byte-tampered fail case).
4. Release Lock:
   - Tag `v0.1.0-demo`, archive `demo-state.json` from Anvil as a fast-recovery snapshot, and report any unresolved blockers to the human operator.

```

### Appendix B: Smart Contract Event → Indexer → Cache & Graph Node Matrix

Every on-chain event emitted by the 8 Nosih contracts maps deterministically to a canonical `NosihEventType`, an idempotent SQLite/Postgres cache mutation, and the graph nodes/edges updated by `fold_graph(events, T)`:

| Source Contract | Solidity Event | Canonical `NosihEventType` | Cache Table Mutation | Graph Nodes / Edges Created or Updated | 
| ----- | ----- | ----- | ----- | ----- | 
| `ProjectRegistry` | `ProjectRegistered(projectId, creator, genesisCommit, root, cid)` | `ProjectRegistered` | `UPSERT projects` | Creates **N1** (Root Project), **N8** (Maintainer), **N18** (Document) | 
| `ProjectRegistry` | `ForkRegistered(childId, parentId, owner, cid)` | `ForkRegistered` | `UPSERT projects, edges` | Creates **N2** (Registered Fork), `forked-from` edge (L0 → L3) | 
| `ProjectRegistry` | `ReleaseAnchored(projectId, tag, fpRoot, cid)` | `ReleaseAnchored` | `INSERT releases, fingerprints` | Creates **N17** (Release Snapshot), **N18** (Fingerprint Manifest) | 
| `ProjectRegistry` | `MaintainerChanged(projectId, oldM, newM)` | `MaintainerActivated` | `UPDATE projects.maintainer` | Updates **N8** (Maintainer crown), updates **N14** handover state | 
| `AttributionRegistry` | `SnapshotPublished(projectId, version, root, cid)` | `AttributionPublished` | `INSERT attributions, contributors` | Creates **N9** (Attribution Snapshot), **N7** (Contributor nodes) | 
| `AttributionRegistry` | `AttributionCosigned(projectId, version, contributor)` | `AttributionCosigned` | `UPDATE attributions.cosigned` | Marks **N7** co-sign badge ✓ on **N9** | 
| `AttributionRegistry` | `AttributionContested(projectId, version, claimant, cid)` | `AttributionContested` | `INSERT attribution_contests` | Flags **N9** / **N7** with `Contested` indicator | 
| `ReuseClaims` | `ClaimSubmitted(claimId, parentId, repoHash, cid, tier)` | `ReuseDetected` | `INSERT findings, edges` | Creates **N3/N4/N5** + **N10** (Reuse Finding), `derived-from`/`vendors`/`depends-on` | 
| `ReuseClaims` | `ClaimAcknowledged(claimId, actor)` | `ReuseAcknowledged` | `UPDATE findings.status='ack'` | Upgrades edge trust level to **L4** (Acknowledged) | 
| `ReuseClaims` | `ClaimDisputed(claimId, actor, counterCid)` | `ReuseDisputed` | `UPDATE findings.status='disputed'` | Badges **N3/N10** as `Disputed` (both evidence bundles preserved) | 
| `AgreementManager` | `AgreementProposed(id, parentId, childId, bps, cid)` | `AgreementProposed` | `INSERT agreements` | Creates **N11** (Revenue Agreement, `Proposed`), **N12** (v1) | 
| `AgreementManager` | `AgreementAccepted(id, version, childSigner)` | `AgreementAccepted` | `UPDATE agreements.state='active'` | Activates animated green `funds` edge on lineage pair | 
| `AgreementManager` | `AgreementDeclined(id, childSigner)` | `AgreementDeclined` | `UPDATE agreements.state='declined'` | Marks **N11** `Declined`; no money path created | 
| `AgreementManager` | `IndependenceDeclared(childId, parentId, cid)` | `IndependenceDeclared` | `UPSERT edges (independent)` | Converts child to **N6** (Independent), grey dashed `independent` edge | 
| `AgreementManager` | `AgreementAmended(id, newVersion, bps, cid)` | `AgreementAmended` | `INSERT agreement_versions` | Stacks new **N12** (Agreement Version); prospective only | 
| `AgreementManager` | `AgreementTerminated(id, effectiveAt)` | `AgreementTerminated` | `UPDATE agreements.state='terminated'` | Halts future `funds` routing; preserves historical payouts | 
| `RevenueVault` | `RevenueRecorded(revId, childId, amount, source, cid)` | `RevenueReported` | `INSERT revenue_events` | Creates **N15** (Revenue Event) with `On-chain`/`Attested`/`Simulated` badge | 
| `RevenueVault` | `RevenueDisputed(revId, disputer, cid)` | `RevenueDisputed` | `UPDATE revenue_events.status` | Pauses settlement pending dispute resolution | 
| `PayoutDistributor` | `DistributionLoaded(distId, revId, root, total)` | `DistributionExecuted` | `INSERT distributions` | Creates **N16** (Distribution) linked to **N15** and **N9** | 
| `PayoutDistributor` | `PayoutClaimed(distId, recipient, amount)` | `PayoutClaimed` | `INSERT claims; UPDATE claimed_total` | Updates **N7** (Contributor) & **N16** claimed status | 
| `SuccessionManager` | `PolicyRegistered(projectId, version, cid)` | `PolicyRegistered` | `INSERT succession_policies` | Creates **N13** (Succession Policy) linked to **N1** | 
| `SuccessionManager` | `SuccessorAccepted(projectId, version, successor)` | `PolicyAmended` | `UPDATE policy_successors` | Marks successor acceptance ✓ on **N13** | 
| `SuccessionManager` | `HeartbeatPinged(projectId, maintainer, ts)` | `HeartbeatPinged` | `UPDATE projects.last_heartbeat` | Resets **N8** health meter to green; cancels open **N14** | 
| `SuccessionManager` | `VacationSet(projectId, untilTs)` | `VacationSet` | `UPDATE projects.vacation_until` | Shows `Vacation` chip on **N8**; blocks `flagInactive` | 
| `SuccessionManager` | `InactivityFlagged(procId, projectId, windowEnd)` | `InactivityFlagged` | `INSERT successions` | Creates **N14** (Succession Process), turns **N8** amber | 
| `SuccessionManager` | `SuccessionChallenged(procId, challenger, cid)` | `SuccessionChallenged` | `UPDATE successions.state` | Logs challenge on **N14**; cancels if upheld | 
| `ExportAnchor` | `BundleAnchored(bundleRoot, scope, actor, ts)` | `ExportGenerated` | `INSERT export_anchors` | Records verifiable export timestamp on project Log | 

### Appendix C: Canonical JSON Schemas (Frozen Wave 0 Contracts)

#### C.1 `CodeTraceFinding` (`shared/schemas/finding.schema.json`)

```
{
  "schema": "nosih.finding/1",
  "findingId": "fnd_nova_novaw_01",
  "scanRunId": "scan_20261204_142201",
  "parentProjectId": "0x7a2f000000000000000000000000000000000000000000000000000000000c91",
  "candidateRepo": "https://github.com/nosih-demo/NovaW",
  "candidateCommit": "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b",
  "scannerVersion": "nosih-codetrace-0.1.0",
  "params": { "k": 12, "w": 10, "minTokens": 40, "minLines": 8, "idfMaxFreq": 0.005 },
  "tier": "B",
  "relationshipClass": "DetachedDerivative",
  "confidence": 0.914,
  "metrics": {
    "weightedContainment": 0.624,
    "reverseContainment": 0.381,
    "exactFileRatio": 0.683,
    "functionCloneRatio": 0.712,
    "sharedCommitCount": 0,
    "identicalFiles": 41,
    "renamedFunctionMatches": 118,
    "sharedTextMarkers": ["NOVA_ERR_0042", "Copyright (c) Nova Contributors"]
  },
  "signals": {
    "S2_sharedCommits": { "score": 0.0, "weight": 0.99 },
    "S3_exactFiles": { "score": 0.683, "weight": 0.80 },
    "S4_normTokens": { "score": 0.740, "weight": 0.75 },
    "S5_winnowing": { "score": 0.624, "weight": 0.70 },
    "S6_astStructure": { "score": 0.712, "weight": 0.60 },
    "S9_manifests": { "score": 0.0, "weight": 0.80 },
    "S10_textMarkers": { "score": 0.800, "weight": 0.50 }
  },
  "direction": {
    "origin": "parent",
    "reason": "parent_onchain_anchor_precedes_candidate_first_seen",
    "parentAnchoredAt": 1772356320,
    "candidateFirstSeenAt": 1776676800
  },
  "controls": {
    "boilerplateFiltered": 14,
    "thirdPartyExcluded": 6,
    "commonAncestorCheck": "none_found"
  },
  "notice": "Technical evidence of code similarity — not a legal determination.",
  "bundleCid": "bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi",
  "reproduceCommand": "nosih scan --parent 0x7a2f...0c91 --target https://github.com/nosih-demo/NovaW --commit 9a8b7c6d"
}

```

#### C.2 Live Connector Health Probe (`GET /api/v1/health/stream`)

```
{
  "timestamp": 1796393400,
  "mode": "anvil",
  "chainId": 31337,
  "blockNumber": 48,
  "connectors": [
    { "id": "rpc", "label": "Ethereum RPC", "status": "healthy", "latencyMs": 4, "detail": "Anvil chain 31337 @ block 48" },
    { "id": "contracts", "label": "Nosih Contracts (8/8)", "status": "healthy", "latencyMs": 11, "detail": "All 8 bytecode hashes verified" },
    { "id": "ipfs", "label": "IPFS Storage", "status": "healthy", "latencyMs": 2, "detail": "local_cas (CIDv1 SHA-256, 24 pinned objects)" },
    { "id": "github", "label": "GitHub Connector", "status": "degraded", "latencyMs": 0, "detail": "Sandbox handover mode (no live PAT set)" },
    { "id": "db", "label": "Rebuildable Cache", "status": "healthy", "latencyMs": 1, "detail": "SQLite WAL (147 events indexed)" },
    { "id": "notifier", "label": "Alert Webhooks", "status": "disconnected", "latencyMs": 0, "detail": "Optional — no Discord/SMTP configured" }
  ]
}

```

#### C.3 `.nosihbundle` Root Manifest (`manifest.json`)

```
{
  "schema": "nosih.bundle/1",
  "bundleId": "bndl_nova_20261204",
  "scope": "family",
  "rootProjectId": "0x7a2f000000000000000000000000000000000000000000000000000000000c91",
  "asOfTimestamp": 1796393400,
  "chainId": 31337,
  "stateRoot": "0x4e91c7ab3d2290f45819a212e8f77c0918442a01b9c6e7f123456789abcdef01",
  "privacyFilter": { "emailsRedacted": true, "privateReposExcluded": true },
  "files": [
    { "path": "graph/graph.json", "sha256": "e3b0c442...", "bytes": 18420 },
    { "path": "events/events.ndjson", "sha256": "8f434346...", "bytes": 64210 },
    { "path": "agreements/agr_01/v1.json", "sha256": "2c26b46b...", "bytes": 3104 },
    { "path": "agreements/agr_01/signatures.json", "sha256": "4e074085...", "bytes": 1480 }
  ],
  "bundleRoot": "0x9b8c7d6e5f4a3b2c1d0e9f8a7b6c5d4e3f2a1b0c9d8e7f6a5b4c3d2e1f0a9b8c",
  "anchorTxHash": "0x3a1f9c2e8b4d7012a5c6e9f01234567890abcdef1234567890abcdef12345678"
}

```

### Appendix D: Subtle UI Design Tokens & 9-Tab Inspector Visibility Matrix

#### D.1 CSS Custom Properties (`web/src/styles/theme.css`)

```
:root, [data-theme="archival-paper"] {
  --bg-canvas: #F7F6F2;
  --bg-surface: #FFFFFF;
  --bg-subtle: #EFECE4;
  --border-hairline: #E3E1D8;
  --border-strong: #C9C5B8;
  --ink-primary: #181A1F;
  --ink-secondary: #4B505C;
  --ink-muted: #767B87;
  --accent-root: #5B4B8A;       /* Plum: Root Project & Proven L5 */
  --accent-fork: #2E5B88;       /* Steel: Registered Fork */
  --accent-codetrace: #B85D19;  /* Ochre: Detected Derivative / Vendor */
  --accent-funding: #246B4F;    /* Sage: Active Voluntary Agreement & Payout */
  --accent-governance: #9A7222; /* Brass: Maintainer & Succession */
  --accent-neutral: #6B7280;    /* Slate: Independent & Package Consumer */
  --accent-danger: #A63636;     /* Muted Crimson: Reverted / Disputed */
  --font-sans: "IBM Plex Sans", "Inter", system-ui, sans-serif;
  --font-mono: "JetBrains Mono", "IBM Plex Mono", ui-monospace, monospace;
}

[data-theme="slate-graphite"] {
  --bg-canvas: #14161A;
  --bg-surface: #1C1F26;
  --bg-subtle: #232730;
  --border-hairline: #2B303B;
  --border-strong: #3E4554;
  --ink-primary: #ECEEF2;
  --ink-secondary: #B4BAC6;
  --ink-muted: #7D8594;
  --accent-root: #9B8AC9;
  --accent-fork: #6EA1D4;
  --accent-codetrace: #E08E52;
  --accent-funding: #54A883;
  --accent-governance: #D4AC59;
  --accent-neutral: #8B93A1;
  --accent-danger: #DC6B6B;
}

```

#### D.2 Universal 9-Tab Visibility Matrix (Key Node Types)

`✓` = Tab rendered; `—` = Hidden to prevent empty clutter.

| Node Type | Overview | Relationships | Log | Documents | Verification | Code Evidence | Money | Governance | Export | 
| ----- | ----- | ----- | ----- | ----- | ----- | ----- | ----- | ----- | ----- | 
| **N1** Root Project (`Nova`) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | 
| **N2** Registered Fork (`NovaX`) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | 
| **N3** Detected Derivative (`NovaW`) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | — | ✓ | 
| **N4 / N5** Vendored / Consumer | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | — | ✓ | 
| **N6** Independent (`NovaY`) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ *(read-only)* | — | ✓ | 
| **N7** Contributor (`Alice`) | ✓ | ✓ | ✓ | — | ✓ | ✓ *(authored)* | ✓ | — | ✓ | 
| **N8** Maintainer | ✓ | ✓ | ✓ | — | ✓ | — | — | ✓ | ✓ | 
| **N9 / N17** Snapshot / Release | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ *(N17)* | — | — | ✓ | 
| **N10** Reuse Finding | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | — | ✓ | 
| **N11 / N12** Agreement / Version | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ | — | ✓ | 
| **N13 / N14** Policy / Succession | ✓ | ✓ | ✓ | ✓ | ✓ | — | — | ✓ | ✓ | 
| **N15 / N16** Revenue / Distribution | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ | — | ✓ | 
| **N18 / N19** Document / Chain Tx | ✓ | ✓ | ✓ | ✓ *(N18)* | ✓ | — | — | — | ✓ | 

### Appendix E: Synthetic Nova Family & 8-Mutation CodeTrace Benchmark Spec

`fixtures/nova-family/generate.sh` deterministically constructs 7 local git repositories using fixed author timestamps and commit seeds so every developer and CI runner gets identical SHAs and benchmark metrics:

| Repo / Mutation Case | Construction Transform | Primary Signals Expected | Expected Classification | 
| ----- | ----- | ----- | ----- | 
| `Nova` (Root) | 60 TypeScript source files (`src/core/`, `src/net/`, `src/cli/`), `package.json`, Apache-2.0, `NOVA_ERR_0042` markers, 25 commits | Reference baseline | Root Project (N1) | 
| `NovaX` (Registered Fork) | Cloned from `Nova`, 12 new feature files added, 40% modified, git history intact | S1, S2, S3, S5, S6 | Registered Fork (Tier A, \~62% WC) | 
| `NovaY` (Independent Fork) | Cloned from `Nova`, diverged cleanly, signs `IndependenceDeclaration` | S1, S2, S3 | Independent Project (N6, Tier A) | 
| `NovaZ` (Secondary Fork) | Forked from `Nova` v1.1, minor patches, 5% agreement | S1, S2, S3 | Registered Fork (N2, Tier A) | 
| `NovaW` (M1+M2+M3: Stripped + Renamed + Reformatted) | `.git` deleted, single `"initial commit"`, 41 exact files + 118 functions with alpha-renamed identifiers and comments stripped | S3, S4, S5, S6, S10 | **Detached Derivative (Tier B, \~62% WC, ≥ 85% conf.)** | 
| `NovaV` (M6: Vendored Folder) | Unrelated 120-file host app with `vendor/nova/src/core/` copied verbatim | S3, S5, S10 | **Vendored Component (N4, Tier B/C)** | 
| `ControlRepo` (M7: Unrelated) | Unrelated 50-file TypeScript math/markdown CLI with shared MIT boilerplate only | Boilerplate filtered by IDF | **Tier F: Cleared (< 3% WC, 0 FP)** | 
| `SiblingA` / `SiblingB` (M8: Common Ancestor) | Both copy 30 files from an earlier anchored `UpstreamLib` | Direction stage detects 3rd origin | **Common-Ancestor Sibling** | 

### Appendix F: Production Deployment & Self-Host Kit (Polygon Amoy & Docker)

#### F.1 Deploying to Polygon Amoy Testnet (`chainId 80002`)

```
cd contracts
# Export deployer key & Polygonscan API key in shell (never commit)
export AMOY_RPC_URL="https://rpc-amoy.polygon.technology"
export DEPLOYER_KEY="0x..."
export POLYGONSCAN_API_KEY="..."

# Deploy with testnet-friendly short succession floors (60s inactivity, 30s challenge)
MIN_INACTIVITY_SECONDS=60 MIN_CHALLENGE_SECONDS=30 \
forge script script/DeployNosih.s.sol:DeployNosih \
  --rpc-url "$AMOY_RPC_URL" \
  --private-key "$DEPLOYER_KEY" \
  --broadcast --verify \
  --etherscan-api-key "$POLYGONSCAN_API_KEY"

```

After broadcast completes, `shared/abi/deployments/80002.json` is written automatically. Paste the Polygon Amoy block from Section 4.2 into Nosih's Connection Drawer (with `NOSIH_MODE=amoy` and `IPFS_MODE=dual` + your `PINATA_JWT`), and the running binary hot-swaps to Polygon Amoy with zero downtime.

#### F.2 Minimal Self-Host `docker-compose.yml` (Exportable from Export Center)

```
services:
  nosih:
    image: ghcr.io/nosih-oss/nosih:latest
    container_name: nosih-node
    restart: unless-stopped
    ports:
      - "127.0.0.1:8787:8787"
    volumes:
      - nosih_data:/data/.nosih
    environment:
      NOSIH_MODE: production
      NOSIH_HOST: 0.0.0.0
      NOSIH_PORT: 8787
      DATABASE_URL: postgres://nosih:${POSTGRES_PASSWORD}@postgres:5432/nosih_cache
      IPFS_MODE: dual
      IPFS_KUBO_API_URL: http://kubo:5001
    depends_on:
      - postgres
      - kubo

  postgres:
    image: postgres:16-alpine
    restart: unless-stopped
    environment:
      POSTGRES_USER: nosih
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
      POSTGRES_DB: nosih_cache
    volumes:
      - pg_data:/var/lib/postgresql/data

  kubo:
    image: ipfs/kubo:v0.30.0
    restart: unless-stopped
    volumes:
      - ipfs_data:/data/ipfs

volumes:
  nosih_data:
  pg_data:
  ipfs_data:

```

#### F.3 Operational Security & Key Rotation Checklist (Production)

* **Vault Key Hygiene:** Always set `NOSIH_VAULT_PASSPHRASE` via host secret manager or interactive TTY prompt in production; never store mainnet `ATTESTER_PRIVATE_KEY` in plaintext `.env` files on shared disks.

* **Read-Only Cache Recovery:** Because `postgres` is strictly a rebuildable cache, database migrations or corruption never threaten state integrity—run `nosih reindex --wipe` against an archive RPC node to regenerate the exact DAG and `state_root`.

* **IPFS Redundancy:** Run `IPFS_MODE=dual` (Pinata + self-hosted Kubo) and schedule weekly `nosih export --scope family --anchor` snapshots to cold object storage so every agreement, attribution snapshot, and CodeTrace evidence bundle remains verifiable offline indefinitely.