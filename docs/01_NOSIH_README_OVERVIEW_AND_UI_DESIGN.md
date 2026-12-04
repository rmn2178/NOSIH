# Nosih — The Continuity Layer for Open-Source Software
## System Overview, Architectural Specification & Archival Instrument UI Design

> **Document ID:** `01_NOSIH_README_OVERVIEW_AND_UI_DESIGN.md`  
> **System:** Nosih (Unifying OpenLineage v1 + v2 Architecture)  
> **Problem Track:** PS-BLK-02 — *"The Unfinished Internet"*  
> **Runtime Stack:** Rust (`axum`, `alloy`, `sqlx`, `tree-sitter`, `tokio`) + Solidity/Foundry + React/TypeScript (React Flow 2D / WebGL 3D) + IPFS + PostgreSQL  
> **Core Principle:** `Detect Lineage → Attribute Credit → Fund by Consent → Continue Authority`

---

## Table of Contents

1. [Executive Overview](#1-executive-overview)
2. [Problem Analysis (A–D)](#2-problem-analysis-ad)
3. [System Uses & Target Personas](#3-system-uses--target-personas)
4. [Rust Runtime Architecture & "Paste `.env` All At Once" Hub](#4-rust-runtime-architecture--paste-env-all-at-once-hub)
5. [Non-AI UI & Subtle Theme Design System](#5-non-ai-ui--subtle-theme-design-system)
6. [5-Zone Workspace Layout & Component Anatomy](#6-5-zone-workspace-layout--component-anatomy)
7. [Visual & Interaction Specification (N1–N19, 9 Edges, L0–L5, Honesty Labels)](#7-visual--interaction-specification-n1n19-9-edges-l0l5-honesty-labels)
8. [End-to-End Lifecycle Walkthroughs](#8-end-to-end-lifecycle-walkthroughs)
9. [Complete 6-Minute Demo Script (The Nova Family)](#9-complete-6-minute-demo-script-the-nova-family)
10. [Quickstart Guide & PS-BLK-02 Traceability Matrix](#10-quickstart-guide--ps-blk-02-traceability-matrix)
11. [Detailed Component Anatomy & Instrument Wireframes](#11-detailed-component-anatomy--instrument-wireframes)
12. [Rust Backend API, Smart Contracts & Security Invariants](#12-rust-backend-api-smart-contracts--security-invariants)

---

## 1. Executive Overview

**Nosih** is the continuity layer for open-source software. Modern Git hosting preserves snapshots of code, yet loses four things that sustain open-source ecosystems over time: **cross-fork lineage**, **portable contributor attribution**, **voluntary commercial funding**, and **verifiable maintainer succession**. When a repository is forked, cloned with stripped history, vendored into a commercial product, or abandoned by an unreachable maintainer, Git offers no cryptographically verifiable continuity.

Nosih unifies the OpenLineage v1 registry/economics/succession architecture with the v2 **CodeTrace** reuse-detection engine, **Universal 9-Tab Node/Edge Inspector**, **Event-Sourced Time Machine**, and **Offline-Verifiable Export Center** into a single production-grade **Rust application** and **Archival Engineering Instrument UI**.

### 1.1 Design Thesis: Strict Three-Layer Separation

Open-source governance fails when technical detection is conflated with moral accusation or financial coercion. Nosih enforces an absolute architectural boundary between three epistemic layers:

| Layer | What It Holds | Who Can Create It | Storage & Proof Model | Can It Create an Obligation? |
| :--- | :--- | :--- | :--- | :--- |
| **1. Evidence** | Recomputable technical facts: commit SHAs, normalized file hashes, Winnowing k-gram fingerprints, Tree-sitter AST hashes, block timestamps, signed attestations | Anyone running the open, deterministic `nosih` / CodeTrace scanner | IPFS content-addressed JSON/CSV bundles; Merkle roots anchored on-chain | **No** |
| **2. Claims** | Typed assertions carrying an explicit trust level (`L0`–`L5`): *"NovaW derives 62% of its weighted code from Nova"*, *"Alice authored 50% of v1.2.0"* | Detectors (CodeTrace), maintainers, contributors, GitHub App attestors | On-chain claim records (`ReuseClaims`, `AttributionRegistry`) + IPFS manifests | **No** |
| **3. Consent** | Bilateral or unilateral voluntary agreements: revenue-sharing terms, succession policies, successor acceptances, independence declarations | **Only** the explicitly named parties via **EIP-712** typed structured signatures | On-chain state machines (`AgreementManager`, `SuccessionManager`) + pinned PDF/JSON | **Yes — the only layer that can** |

> **Golden Rule:** Detection creates **evidence** and **claims**, never financial obligations. A repository discovered by CodeTrace to reuse Nova's code appears in the family graph with reproducible proof and a 14-day right of reply. It owes **zero** unless its operator explicitly signs an EIP-712 revenue-sharing agreement. Nosih operates strictly *voluntarily, without overriding open-source licenses*.

### 1.2 The Four-Stage Continuity Chain

```text
  [1. DETECT LINEAGE]        [2. ATTRIBUTE CREDIT]        [3. FUND BY CONSENT]        [4. CONTINUE AUTHORITY]
  CodeTrace 12-signal   ──▶  Co-signed Merkle         ──▶ EIP-712 bilateral       ──▶ Pre-registered policy,
  fingerprinting + Git       snapshots + recursive        revenue agreements +        heartbeats, challenge
  ancestry + L0–L5           multi-generation             pull-based Merkle           window, and ordered
  trust ladder               credit inheritance           payout distribution         successor handover
```

1. **Detect Lineage:** Anchors immutable project identities (`keccak256(creatorWallet, genesisCommitSHA, genesisFingerprintRoot, nonce)`) and maps both registered forks and hidden copies (history-stripped clones, renamed-variable rewrites, vendored folders, package consumers) into a directed acyclic graph (DAG).
2. **Attribute Credit:** Captures code and non-code contributions per release in co-signed **Attribution Snapshots**, then propagates inherited credit across descendant generations weighted by CodeTrace's traced-code share.
3. **Fund by Consent:** Enables downstream commercial projects to opt into transparent, capped, versioned revenue-sharing agreements—or formally declare independence—routing accepted shares directly through a `RevenueVault` and pull-based `PayoutDistributor` without intermediaries.
4. **Continue Authority:** Replaces ad-hoc maintainer abandonment with cryptographically signed **Succession Policies**, multi-signal activity heartbeats, vacation pauses, challenge windows, eligibility guards, and automated GitHub repository admin transfer—without breaking active revenue agreements.

---

## 2. Problem Analysis (A–D)

PS-BLK-02 (*"The Unfinished Internet"*) identifies four structural defects in how open-source software ages and scales. Nosih maps each defect to an engineering primitive.

### Problem A: Invisible Lineage & Erased Attribution Across Forks

GitHub's native fork graph only tracks repositories created through the platform's "Fork" button that remain attached. In practice, real-world reuse takes nine forms (`R1`–`R9`):

| Pattern | Reuse Mechanism | Visible to GitHub? | Nosih / CodeTrace Resolution |
| :--- | :--- | :--- | :--- |
| **R1** | Standard platform fork | Yes | Verified via GitHub App (`L3`) and imported into DAG |
| **R2** | Fork subsequently detached or re-pushed | No | Caught via shared commit SHAs (`S2`) and file hashes (`S3`) |
| **R3** | `git clone` pushed to a fresh repository (history intact) | No | Caught via `S2` (near-zero false positive rate, `L5` Merkle-provable) |
| **R4** | Files copied with stripped Git history ("initial commit") | No | Caught via `S3` exact hash, `S4` normalized tokens, `S5` Winnowing |
| **R5** | Vendored subfolder inside a larger host (`vendor/nova/`) | No | Caught via directory-level matching (`S3`/`S5`) and manifest scan (`N4`) |
| **R6** | Partial reuse of specific modules or functions | No | Caught via `S5` Winnowing (`k=12, w=10`) and `S7` per-function hashes |
| **R7** | Variable/function renaming, reformatting, stripped comments | No | Caught via `S4` token normalization and `S6` Tree-sitter AST hashes |
| **R8** | Consumed as an external package dependency | Partially | Caught via `S9` manifests/lockfiles/SBOM and `S11` artifact digests (`N5`) |
| **R9** | Cross-language manual port or heavy AI rewrite | No | Low-confidence `S8` only (Tier D, never auto-published; honest limit) |

Even when a fork *is* visible, downstream users rarely see the upstream authors who wrote 60%–90% of the underlying engine. Nosih resolves this via recursive **Credit Inheritance**: every descendant displays both its own contributors and inherited upstream contributors scaled by verified traced-code share.

### Problem B: Commercial Extraction vs. License Sovereignty

Open-source maintainers face a false binary: either remain under permissive licenses (Apache-2.0, MIT) and receive zero share of commercial derivatives, or switch to restrictive source-available licenses that fracture the community. Forced on-chain royalties violate open-source principles and are unenforceable off-chain.

Nosih resolves this by making funding **100% consent-gated**:
- Every revenue-sharing agreement requires explicit **EIP-712** signatures from both the parent maintainer and the child operator.
- A child fork can formally sign an **Independence Declaration** (`N6`), recording on-chain that it operates purely under the open-source license with zero financial obligation.
- Sub-forks **never** inherit their parent's revenue agreement; every entity decides independently.
- Amendments require bilateral signatures and apply **prospectively only** (zero retroactive clawbacks).

### Problem C: Single-Maintainer Bus Factor & Unmanaged Abandonment

Critical libraries frequently depend on one maintainer holding npm publish tokens, GitHub admin rights, and domain credentials. If that maintainer burns out, loses keys, or disappears:
- Downstream projects stall on unmerged security patches.
- Competing hard forks fragment the ecosystem.
- Opportunistic strangers attempt hostile takeovers via social engineering.

Nosih replaces ambiguity with a deterministic **Succession State Machine** (`SuccessionManager`): pre-designated, explicitly accepting successors; configurable inactivity thresholds (e.g., 90 days) and vacation windows; public challenge periods (e.g., 14 days) where a single maintainer heartbeat cancels handover; on-chain eligibility enforcement that visibly reverts unauthorized claims; and automated GitHub admin transfer that preserves all active agreements.

### Problem D: Ephemeral Platform History & Server Trust

Centralized developer platforms can delete accounts, rewrite commit graphs via force-push, alter APIs, or vanish. If lineage and governance records live solely in a SaaS database, the continuity layer inherits the same fragility it tries to solve.

Nosih guarantees **zero server lock-in**:
- **Event Sourcing:** The entire graph at timestamp $T$ is a pure deterministic fold: $\text{Graph}(T) = \text{fold}(\{e \in E \mid e.\text{timestamp} \le T\})$.
- **Rebuildable Cache:** PostgreSQL holds only an indexed projection. Wiping the database and re-syncing from EVM logs + IPFS reconstructs the exact graph and state root.
- **Offline Verification:** Any user can export a `.nosihbundle` archive and run `nosih verify <bundle>` completely offline for document hashes, EIP-712 signatures, and Merkle proofs (plus public RPC verification for chain transactions).

---

## 3. System Uses & Target Personas

Nosih serves five distinct ecosystem actors, each interacting with a tailored subset of the 5-zone workspace.

### 3.1 Persona Matrix

| Persona | Primary Pain Point | Core Nosih Workflows | Primary Modules Used | Concrete Outputs |
| :--- | :--- | :--- | :--- | :--- |
| **Original Maintainer** *(e.g., Alice — Nova)* | Forked without credit, uncompensated commercial reuse, burnout/bus-factor anxiety | Register project & genesis fingerprint; publish co-signed attribution; propose voluntary agreements; configure succession policy & ping heartbeats | Lineage Vault, CodeTrace, OpenFund, Succession Control | Permanent `projectId`, Merkle Attribution Snapshots, Active Agreements, Signed Succession Policy |
| **Core & Non-Code Contributor** *(e.g., Dev A, Dev B)* | Contributions buried after forks; docs/design/triage ignored; opaque payouts | Bind GitHub identity to wallet; co-sign or contest attribution weights; claim pull-based Merkle payouts; accept designated successor role | Attribution Inspector, OpenFund Distributor, Succession Control | Contributor Credit Certificate (PDF+JSON), Claimable Payouts, Verified Successor Eligibility |
| **Commercial Fork Operator** *(e.g., NovaX, NovaY, NovaZ, NovaW)* | Wants ethical upstream funding with clear caps, or clean license-only independence without harassment | Register fork (`L3`/`L4`); review & accept/decline agreements or sign Independence Declaration; respond to CodeTrace findings within 14 days; report revenue | OpenFund, CodeTrace Right-of-Reply, Export Center | Signed Agreement Pack or Independence Declaration, Dynamic README Lineage Badge, Revenue Statements |
| **Enterprise / Compliance Auditor** | Needs provable software provenance, vendored code inventory, and tamper-evident funding/governance trails | Inspect `L0`–`L5` trust ladder; run CodeTrace URL/local private scans (`nosih scan`); inspect Time Machine Before/After diffs; verify exports offline | Project Universe, Time Machine, CodeTrace CLI, Export Center | `.nosihbundle` Audit Archive, CycloneDX/SPDX Lineage SBOM, Verified `reproduce.sh` Evidence |
| **Open-Source Foundation / Grants Committee** | Cannot objectively measure real downstream impact or identify high-risk single-maintainer bottlenecks | Query Maintainer Risk Radar; inspect multi-generation dependency & derivative graphs; verify historical attribution before awarding grants | Intelligence (Risk Radar), Economics View, Export Center | Ecosystem Impact Maps, Maintainer Health Reports, Verifiable Attribution CSVs |

### 3.2 Key Operational Use Cases

1. **Provenance & Credit Auditing:** An engineering lead evaluates adopting **NovaX** and opens its **Credit View** to see that 62% of its weighted codebase traces to **Nova** (Alice 50%, Dev A 30%, Dev B 20%) and that NovaX actively funds Nova at 10% under an verified v1 agreement.
2. **Privacy-Preserving Internal Disclosure:** A commercial enterprise using Nova inside a private monorepo runs `nosih scan --parent nova` locally. Only cryptographic Winnowing/AST hashes leave the machine—never source code—producing a signed voluntary self-declaration.
3. **Fair Reuse Resolution:** When CodeTrace flags **NovaW** (Tier B, 62% weighted containment, 41 identical files, 118 renamed functions), NovaW's maintainer receives a 14-day reply window to acknowledge, submit counter-evidence (e.g., common third-party ancestor), declare independence, or negotiate a voluntary revenue share.
4. **Zero-Downtime Maintainer Continuity:** When **Alice** goes silent past the 90-day threshold, anyone flags inactivity. After the 14-day challenge window (during which an attacker's unauthorized claim reverts on-chain), **Dev A** activates as maintainer, receives GitHub admin rights, and NovaX's subsequent revenue distribution continues uninterrupted.

---

## 4. Rust Runtime Architecture & "Paste `.env` All At Once" Hub

Nosih is implemented as a **working Rust workspace** paired with a static/SPA React TypeScript frontend served directly by the Rust `axum` binary (or Vite in dev mode). Rust provides deterministic high-throughput CodeTrace fingerprinting (`tree-sitter` native bindings + `rayon` parallel workers), type-safe EVM indexing (`alloy`), zero-overhead PostgreSQL caching (`sqlx`), and a single self-contained CLI (`nosih`).

### 4.1 System Topology & Rust Workspace Crates

```text
┌────────────────────────────────────────────────────────────────────────────────────────┐
│                       NOSIH FRONTEND (React 19 + TypeScript)                           │
│  [React Flow 2D Canvas] [WebGL 3D Toggle] [9-Tab Inspector] [Time Machine] [.env Hub]  │
└───────────────┬────────────────────────────────────────────────────┬───────────────────┘
                │ HTTP/REST + SSE/WS (JSON)                          │ EIP-712 / Tx (wagmi + viem)
                ▼                                                    ▼
┌───────────────────────────────────────────────────┐   ┌────────────────────────────────┐
│           NOSIH RUST RUNTIME (Cargo Workspace)    │   │   EVM NETWORK (Anvil / Amoy)   │
│                                                   │   │  • ProjectRegistry             │
│  ├── nosih-api       (Axum REST/WS + .env Hub)    │   │  • AttributionRegistry         │
│  ├── nosih-core      (DAG fold, EIP-712, types)   │   │  • ReuseClaims                 │
│  ├── nosih-indexer   (Alloy log sync & backfill)  │◄──┤  • AgreementManager            │
│  ├── nosih-codetrace (Tree-sitter, Winnow, S1-S12)│   │  • RevenueVault                │
│  ├── nosih-export    (.nosihbundle zip + verify)  │   │  • PayoutDistributor           │
│  ├── nosih-notify    (SMTP, GitHub Issue, Discord)│   │  • SuccessionManager           │
│  └── nosih-cli       (scan, verify, rebuild-cache)│   │  • ExportAnchor                │
└──────────┬───────────────────────┬────────────────┘   └────────────────────────────────┘
           │ SQLx Pool             │ reqwest / Kubo / Pinata / GitHub App
           ▼                       ▼
┌──────────────────────┐  ┌──────────────────────────────────────────────────────────────┐
│  POSTGRESQL CACHE    │  │                 EXTERNAL INTEGRATIONS                        │
│  (100% Rebuildable   │  │  • IPFS Primary (Pinata) + Backup (Local Kubo Daemon)        │
│   from Chain + IPFS) │  │  • GitHub App (JWT/OAuth, Webhooks, Admin Handover)          │
└──────────────────────┘  │  • Software Heritage API + Package Registries (npm/crates)   │
                          └──────────────────────────────────────────────────────────────┘
```

### 4.2 Rebuildable Event-Sourced Cache

Every mutation in Nosih is represented as an immutable **Event Envelope** (`nosih.event/1`) containing `eventId`, `type` (31 canonical event types from `ProjectRegistered` to `ExportGenerated`), `projectId`, `subjectId`, `actor`, `timestamp`, `txHash`, `logIndex`, `block`, `cid`, `payloadHash`, `prevEvent`, `confirmations`, and `source` (`ON_CHAIN | ATTESTED | SIMULATED`).

- `nosih-indexer` tails finalized and recent blocks via Alloy `eth_getLogs` and persists normalized rows into 11 PostgreSQL tables (`projects`, `edges`, `events`, `contributors`, `attributions`, `agreements`, `findings`, `fingerprints`, `revenue_events`, `distributions`, `successions`).
- `GET /api/v1/graph?at=<unix_ts>&view=<lineage|contributors|economics|governance|evidence>` computes `fold(events ≤ at)` in Rust and returns both the graph payload and its deterministic SHA-256 `stateRoot`.
- Running `nosih rebuild-cache --wipe` truncates PostgreSQL and replays every event from genesis block + IPFS manifests, proving zero hidden server state.

### 4.3 Unified "Paste `.env` All At Once" Onboarding & Connection Hub

Multi-service Web3 + GitHub + IPFS stacks normally fail during setup due to scattered configuration files. Nosih replaces multi-step wizards with a **single-paste `.env` Connection Hub** backed by `POST /api/v1/config/env-paste` and `GET /api/v1/config/health`.

#### How the Rust `.env` Parser & Auto-Connector Works
1. **Single-Paste Ingestion:** The user copies an entire `.env` block (or drags a `.env` file) into the Connection Hub drawer and clicks **Parse & Connect All**.
2. **Deterministic Parsing & Validation (`nosih-core::env_parser`):** Strips comments, handles quoted/multiline PEM keys (e.g., `GITHUB_APP_PRIVATE_KEY`), normalizes whitespace, classifies every variable into one of **7 subsystem groups**, and flags syntax errors or missing required keys inline before touching live sockets.
3. **Parallel Live Health Probes (`tokio::join!`):** Simultaneously tests all 7 subsystems with a 5-second timeout per probe:
   - **EVM RPC:** `eth_chainId` + `eth_blockNumber` + detects Anvil (`31337`) vs. Polygon Amoy (`80002`) + checks `evm_increaseTime` capability for Demo Clock.
   - **Smart Contracts:** Verifies `eth_getCode != 0x` for all 8 deployed contract addresses and checks ABI version compatibility.
   - **IPFS Storage:** Probes local Kubo (`/api/v0/id`) and/or Pinata (`/data/testAuthentication`) and reports pin redundancy (`1/2` or `2/2`).
   - **PostgreSQL Cache:** Opens `sqlx::PgPool`, runs pending migrations automatically, and reports indexed block height.
   - **GitHub App / OAuth:** Validates App ID + PEM JWT generation against `GET /app` (or OAuth client credentials) and webhook secret presence.
   - **CodeTrace Workers:** Spawns/reconfigures the local Rayon worker pool (`CODETRACE_WORKERS`), verifies Tree-sitter grammars (`ts`, `js`, `rs`, `py`, `go`), and checks inverted-index readiness.
   - **Notification Hooks:** Validates SMTP dial, Discord webhook URL format/reachability, and GitHub Issue bot permissions.
4. **Hot-Swap Without Restart:** On success, the Rust runtime swaps the `Arc<RwLock<AppState>>` clients atomically, persists encrypted/local config to `.nosih.env.local` (never exposed back in plaintext over HTTP—secrets return masked as `••••9f2a`), and immediately starts the indexer backfill.

#### Canonical `.env` Schema Supported by the Hub

```dotenv
# ── 1. EVM RPC & Network ─────────────────────────────────────────────────────
NOSIH_EVM_RPC_URL=http://127.0.0.1:8545          # Anvil local or Polygon Amoy RPC
NOSIH_EVM_WS_URL=ws://127.0.0.1:8545             # Optional WebSocket for live blocks
NOSIH_CHAIN_ID=31337                             # 31337 (Anvil) | 80002 (Polygon Amoy)
NOSIH_DEMO_MODE=true                             # Enables Demo Clock & Persona Switcher

# ── 2. Smart Contract Addresses ──────────────────────────────────────────────
CONTRACT_PROJECT_REGISTRY=0x5FbDB2315678afecb367f032d93F642f64180aa3
CONTRACT_ATTRIBUTION_REGISTRY=0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512
CONTRACT_REUSE_CLAIMS=0x9fE46736679d2D9a65F0992F2272dE9f3c7fa6e0
CONTRACT_AGREEMENT_MANAGER=0xCf7Ed3AccA5a467e9e704C703E8D87F634fB0Fc9
CONTRACT_REVENUE_VAULT=0xDc64a140Aa3E981100a9becA4E685f962f0cF6C9
CONTRACT_PAYOUT_DISTRIBUTOR=0x5FC8d32690cc91D4c39d9d3abcBD16989F875707
CONTRACT_SUCCESSION_MANAGER=0x0165878A594ca255338adfa4d48449f69242Eb8F
CONTRACT_EXPORT_ANCHOR=0xa513E6E4b8f2a923D98304ec87F64353C4D5C853
CONTRACT_MOCK_TIN_TOKEN=0x2279B7A0a67DB372996a5FaB50D91eAA73d2eBe6

# ── 3. IPFS / Pinata / Kubo ──────────────────────────────────────────────────
IPFS_KUBO_API_URL=http://127.0.0.1:5001          # Local Kubo daemon
IPFS_GATEWAY_URL=http://127.0.0.1:8080/ipfs      # Read gateway
PINATA_JWT=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9... # Optional secondary pin provider

# ── 4. PostgreSQL (Rebuildable Cache) ────────────────────────────────────────
DATABASE_URL=postgres://nosih:nosih@127.0.0.1:5432/nosih_cache
INDEXER_START_BLOCK=0
INDEXER_POLL_MS=1500

# ── 5. GitHub App & OAuth ────────────────────────────────────────────────────
GITHUB_APP_ID=942180
GITHUB_CLIENT_ID=Iv1.a8b9c0d1e2f3g4h5
GITHUB_CLIENT_SECRET=ghs_replace_with_oauth_secret
GITHUB_WEBHOOK_SECRET=whsec_replace_with_webhook_secret
GITHUB_APP_PRIVATE_KEY="-----BEGIN RSA PRIVATE KEY-----\n...\n-----END RSA PRIVATE KEY-----"

# ── 6. CodeTrace Workers ─────────────────────────────────────────────────────
CODETRACE_WORKERS=4                              # Rayon worker threads
CODETRACE_WINNOW_K=12                            # k-gram token window
CODETRACE_WINNOW_W=10                            # Winnowing window size
CODETRACE_MIN_TOKENS=40                          # Minimum file/function token threshold
CODETRACE_SCANNER_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80

# ── 7. Notification Hooks ────────────────────────────────────────────────────
NOTIFY_DISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/...
NOTIFY_SMTP_URL=smtp://user:pass@smtp.example.com:587
NOTIFY_FROM_EMAIL=alerts@nosih.local
```

---

## 5. Non-AI UI & Subtle Theme Design System

### 5.1 Design Philosophy: Archival & Engineering Instrument

Nosih handles legal-adjacent evidence, contributor attribution, cryptographic signatures, and multi-year governance history. Its interface must feel like a **precision archival ledger and engineering instrument**—calm, legible, tactile, and mathematically honest—drawing directly from:
- **Precision Cartography:** Crisp hairlines, clear figure-ground hierarchy, muted topographic color-coding where line weight and dash geometry carry meaning even in grayscale.
- **Swiss Typography (International Typographic Style):** Rigid 4px/8px spatial grid, left-aligned structured tables, tabular numerals (`font-variant-numeric: tabular-nums`), zero decorative clutter.
- **High-Craft Ledgers (Stripe / Linear / Tufte):** Dense information presented without visual fatigue; generous contrast on ink, restrained chroma on accents, and instantaneous micro-interactions.

#### Explicit Anti-Patterns Rejected ("Zero AI-Slop Policy")
| Rejected Pattern | Why It Fails for Nosih | Nosih Instrument Standard |
| :--- | :--- | :--- |
| Neon cyan / electric purple / magenta glows | Screams synthetic demo; causes eye strain during evidence review | Desaturated archival inks (sage, ochre, steel, brass, plum) on matte surfaces |
| Cyberpunk dark-space radial gradients & starfields | Destroys graph legibility and obscures edge dash patterns | Flat, uniform matte canvas (`#111315` or `#F7F6F2`) with subtle 24px dot-grid (`4%` opacity) |
| Glassmorphism (`backdrop-filter: blur`) & translucent stacks | Reduces text contrast and turns nested panels into unreadable mud | Solid, opaque surfaces separated strictly by `1px solid` hairline borders |
| Floating sci-fi HUDs, glowing pulse rings, animated gradient borders | Distracts from factual evidence; implies hype instead of auditability | Grounded, docked 5-zone workbench; motion reserved strictly for state transitions and `funds` flow |
| Oversized rounded cards (`border-radius: 24px`) & heavy drop shadows | Wastes screen real estate needed for lineage DAGs and diff tables | Crisp radii (`2px` badges, `4px` inputs/buttons, `6px` panels); flat hairlines instead of elevation blur |

### 5.2 Dual-Theme Palette & CSS Custom Properties

Nosih ships with two first-class themes toggled instantaneously via `[data-theme]` without layout shift: **Slate Graphite** (default muted dark) and **Archival Paper** (daylight ledger light).

#### Core Surface, Hairline & Ink Tokens

| Token | Role | Slate Graphite (Default) | Archival Paper (Light) | Contrast / Usage Note |
| :--- | :--- | :--- | :--- | :--- |
| `--bg-canvas` | Graph viewport & app backdrop | `#111315` | `#F7F6F2` | Matte base; zero gradient |
| `--bg-surface` | Side rails, inspector, command bar | `#181B1F` | `#FFFFFF` | Primary panel container |
| `--bg-surface-elevated` | Modals, dropdowns, hover cards | `#1F2329` | `#FAF9F6` | Paired with `1px` hairline |
| `--bg-surface-recessed` | Code blocks, `.env` textarea, diffs | `#0D0F11` | `#EFECE4` | Recessed instrument wells |
| `--bg-hover` | Row hover, button hover | `#232830` | `#F1EFE8` | Subtle tactile feedback |
| `--bg-active` | Selected tab, active rail item | `#29303A` | `#E7E4DA` | Paired with `2px` accent bar |
| `--border-hairline` | Default 1px structural divider | `#272B31` | `#DFDDD5` | Primary structural grid |
| `--border-strong` | Focused inputs, active node ring | `#3B424D` | `#B8B4A7` | High-clarity focus boundary |
| `--ink-primary` | Headings, node names, values | `#E6E8EB` | `#181A1D` | ≥ 12:1 contrast ratio |
| `--ink-secondary` | Labels, metadata, timestamps | `#8E95A0` | `#5B616B` | ≥ 4.8:1 contrast ratio |
| `--ink-muted` | Placeholders, disabled text, grid dots | `#5C636E` | `#8C9199` | Non-critical chrome only |

#### Desaturated Semantic Color Tokens (Nodes, Edges & Statuses)

| Semantic Token | Family / Domain | Slate Graphite Hex | Archival Paper Hex | Fill Tint (12% α) | Bound Entities |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `--sem-sage` | Active Funding & Value | `#4F8A6B` | `#3A7054` | `rgba(79,138,107,0.12)` | `funds`, `N7`, `N9`, `N15`, `N16`, Verified ticks |
| `--sem-ochre` | CodeTrace Reuse Evidence | `#B87A3D` | `#9E6328` | `rgba(184,122,61,0.12)` | `derived-from`, `vendors`, `N3`, `N4`, `N10`, Warnings |
| `--sem-steel` | Verified Fork Lineage | `#4A749E` | `#365D85` | `rgba(74,116,158,0.12)` | `forked-from`, `merged-from`, `N2` |
| `--sem-brass` | Governance & Succession | `#A68B46` | `#8A702E` | `rgba(166,139,70,0.12)` | `succeeded-by`, `N8`, `N13`, `N14` |
| `--sem-slate` | Independent & Dependency | `#6E757F` | `#636A73` | `rgba(110,117,127,0.12)` | `independent`, `depends-on`, `similar-to`, `N5`, `N6`, `N18`, `N19` |
| `--sem-plum` | Root Origin & Releases | `#7C7099` | `#5F537D` | `rgba(124,112,153,0.12)` | `N1` Root Project, `N17` Release Snapshot |
| `--sem-teal` | Bilateral Agreements | `#468280` | `#326866` | `rgba(70,130,128,0.12)` | `N11` Revenue Agreement, `N12` Agreement Version |
| `--sem-crimson` | Disputes, Reverts, Errors | `#A85454` | `#913B3B` | `rgba(168,84,84,0.12)` | Contested claims, reverted attacker txs, probe errors |

#### Production CSS Token Snippet (`tokens.css`)

```css
:root, [data-theme="slate-graphite"] {
  --bg-canvas: #111315;          --bg-surface: #181B1F;
  --bg-surface-elevated: #1F2329;--bg-surface-recessed: #0D0F11;
  --border-hairline: #272B31;    --border-strong: #3B424D;
  --ink-primary: #E6E8EB;        --ink-secondary: #8E95A0;      --ink-muted: #5C636E;
  --sem-sage: #4F8A6B;           --sem-ochre: #B87A3D;          --sem-steel: #4A749E;
  --sem-brass: #A68B46;          --sem-slate: #6E757F;          --sem-plum: #7C7099;
  --sem-teal: #468280;           --sem-crimson: #A85454;
  --radius-xs: 2px; --radius-sm: 4px; --radius-md: 6px;
  --font-sans: "Inter", "IBM Plex Sans", -apple-system, BlinkMacSystemFont, sans-serif;
  --font-mono: "JetBrains Mono", "IBM Plex Mono", ui-monospace, SFMono-Regular, monospace;
  --ease-instrument: cubic-bezier(0.2, 0, 0, 1);
}

[data-theme="archival-paper"] {
  --bg-canvas: #F7F6F2;          --bg-surface: #FFFFFF;
  --bg-surface-elevated: #FAF9F6;--bg-surface-recessed: #EFECE4;
  --border-hairline: #DFDDD5;    --border-strong: #B8B4A7;
  --ink-primary: #181A1D;        --ink-secondary: #5B616B;      --ink-muted: #8C9199;
  --sem-sage: #3A7054;           --sem-ochre: #9E6328;          --sem-steel: #365D85;
  --sem-brass: #8A702E;          --sem-slate: #636A73;          --sem-plum: #5F537D;
  --sem-teal: #326866;           --sem-crimson: #913B3B;
}
```

### 5.3 Typography, Spacing & Motion Standards

| Scale Role | Font Family | Size / Line-Height | Weight | Letter-Spacing | Numeric / Special Rules |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Panel Title | `--font-sans` | `15px / 20px` | `600` | `-0.01em` | Single-line truncate with tooltip |
| Section Header | `--font-sans` | `11px / 16px` | `600` | `+0.06em` | Uppercase, `--ink-secondary` |
| Body / Table Cell | `--font-sans` | `13px / 18px` | `400` | `0` | `font-variant-numeric: tabular-nums` |
| Ledger Metric | `--font-mono` | `14px / 20px` | `500` | `-0.02em` | Right-aligned in financial columns |
| Hash / CID / SHA | `--font-mono` | `11.5px / 16px` | `400` | `0` | Truncated `0x7a2f…c91` + 1-click copy |
| Badge / Chip | `--font-mono` | `10.5px / 14px` | `600` | `+0.03em` | `2px` radius, `1px` solid semantic border |

- **Spatial Grid:** Strict `4px` base unit (`4, 8, 12, 16, 20, 24, 32`). Panel padding `16px`; table row height `34px` compact / `42px` detailed; hairline borders always `1px`.
- **Motion Discipline:** UI panel opens/closes in `140ms var(--ease-instrument)`; node focus dimming transitions opacity in `120ms`; zero spring/bounce animations; `prefers-reduced-motion` disables `funds` dash-march automatically.

---

## 6. 5-Zone Workspace Layout & Component Anatomy

### 6.1 Full 5-Zone Workspace ASCII Wireframe

```text
┌──────────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
│ ZONE 1: TOP COMMAND BAR (Height: 44px, Border-Bottom: 1px --border-hairline)                                     │
│ [■ NOSIH] │ [Search projects, CIDs, tx, SHAs... ⌘K] │ [Lineage|Contrib|Econ|Gov|Evid] │ [2D|3D] │ [● .env 7/7]  │
│                                                       │ [Persona: Alice ▾] │ [SIMULATED DEMO] │ [◐ Theme]       │
├────┬───────────────────────────────────────────────────────────────┬──────────────────────────────┬──────────────┤
│ Z2 │ ZONE 3: CENTRAL INTERACTIVE GRAPH CANVAS                      │ ZONE 4: RIGHT 9-TAB          │ ZONE 5:      │
│    │ (Flex: 1, Default: React Flow 2D, Toggle: WebGL 3D)           │ UNIVERSAL INSPECTOR (380px)  │ HISTORY RAIL │
│ L  │ ┌───────────────────────────────────────────────────────────┐ │ ┌──────────────────────────┐ │ (220px)      │
│ E  │ │ Filter: [All Types ▾] [Trust ≥ L1 ▾] [Tier A–C ▾] [Reset]│ │ │ ● NovaW   [Unanswered]   │ │ TIME MACHINE │
│ F  │ └───────────────────────────────────────────────────────────┘ │ │ [L2 Evidenced] [Attested]│ │ 2026-04-20   │
│ T  │                                                               │ │ Nova › NovaW             │ │ ┌──────────┐ │
│    │                     (N1) Nova [L5]                            │ │ │ [Focus][+N][Time][↓Exp]  │ │ │● 14:22   │ │
│ R  │                     Apache-2.0 • v1.2.0                       │ │ ├──────────────────────────┤ │ │ ReuseDet │ │
│ A  │           ┌──────────┼───────────┬───────────────┐            │ │ │ Ov│Rel│Log│Doc│Ver│Code  │ │ │ NovaW    │ │
│ I  │     steel │    slate │     steel │   ochre dash  │            │ │ │ Money │ Gov │ Export     │ │ ├──────────┤ │
│ L  │           ▼          ▼           ▼               ▼            │ │ ├──────────────────────────┤ │ │● 11:05   │ │
│    │      (N2) NovaX (N6) NovaY  (N2) NovaZ      (N3) NovaW        │ │ │ WEIGHTED CONTAINMENT 62% │ │ │ DistExec │ │
│ 52 │      [L4] 10%   [L3] Indep  [L3] 5%         [L2] Tier B       │ │ │ 41 identical files       │ │ │ ₹1,00,000│ │
│ px │      ══sage══▶  --slate--   ══sage══▶       62% match         │ │ │ 118 renamed functions    │ │ ├──────────┤ │
│    │      funds 10%  no oblig.   funds 5%        9d reply left     │ │ │ 0 shared commits         │ │ │● 09:12   │ │
│ [◎]│                                                               │ │ │ 4 shared text markers    │ │ │ AgrmtAcc │ │
│ [⌕]│                              (N4) NovaV [vendors src/core/]   │ │ │ ──────────────────────── │ │ │ NovaX 10%│ │
│ [₹]│                                                               │ │ │ src/core/scheduler.ts    │ │ ├──────────┤ │
│ [⚖]│ ┌─────────────────────┐                  ┌─────────────────┐  │ │ │ 98% match [Open Diff →]  │ │ │● Mar 01  │ │
│ [↓]│ │ LEGEND  [Collapse]  │                  │ MINIMAP   [+ -] │  │ │ │ src/net/pool.ts          │ │ │ ProjReg  │ │
│ [⚡]│ │ ─ Blue: Fork        │                  │ ┌─────────────┐ │  │ │ │ 94% AST   [Open Diff →]  │ │ │ Nova     │ │
│ [⚙]│ │ ┄ Ochre: Derived    │                  │ │   •─•─•     │ │  │ │ │                          │ │ └──────────┘ │
│    │ │ ═ Sage: Funds (%)   │                  │ └─────────────┘ │  │ │ │ [Verify Proof] [Re-scan] │ │ Root: 8f1a…  │
├────┴───────────────────────────────────────────────────────────────┴──────────────────────────────┴──────────────┤
│ BOTTOM PLAYBACK SCRUBBER (Docked across Zones 3–5 when Time Machine active; Height: 40px)                        │
│ [▶ Play] [1x ▾] [Before/After Diff] │ 2026-03-01 ━━━━━━━━━━━━━●━━━━━━━━━━━━━━━━ 2026-06-15 │ [Return to Present] │
└──────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

### 6.2 Zone-by-Zone Component Anatomy

#### Zone 1: Top Command Bar (`44px` fixed height)
- **Brand Mark:** Compact geometric monogram + `NOSIH` wordmark (`13px`, `600`, tracking `+0.08em`).
- **Command Search (`Cmd+K` / `Ctrl+K`):** Centered `320px` recessed input indexing project names, `projectId`, IPFS CIDs, transaction hashes, commit SHAs, and GitHub handles.
- **5-View Lens Switcher:** Segmented control switching the active canvas overlay without losing selection: `Lineage` (default), `Contributors`, `Economics` (highlights `funds` flows), `Governance` (maintainers, policies, risk indicators), `Evidence` (CodeTrace findings & tiers).
- **2D / 3D Canvas Toggle:** Defaults to crisp `2D` (React Flow orthogonal/radial/force layouts); `3D` switches to a muted WebGL (`react-force-graph-3d`) perspective using identical desaturated theme tokens and dark-matte/paper-matte background—never neon bloom.
- **`.env` Connection Status Pill:** Subtle instrument pill showing `[● .env 7/7]` (sage dot when all 7 subsystems pass; ochre `[▲ .env 5/7]` when degraded; crimson `[✕ .env 0/7]` when unconfigured). Clicking slides open the **Paste `.env` Connection Drawer**.
- **Persona Switcher & Honesty Banner:** Visible when `NOSIH_DEMO_MODE=true`; switches prefunded demo wallets (`Alice`, `Dev A`, `Dev B`, `NovaX Operator`, `NovaY Operator`, `Attacker`) and displays a persistent amber hairline chip `SIMULATED DEMO`.

#### Zone 2: Left Rail Navigation (`52px` collapsed / `200px` expanded on `[`)
1. **Universe (`◎`):** Primary 5-zone family graph workspace.
2. **CodeTrace (`⌕`):** Paste-URL live scanner, scan queue, corpus evaluation metrics, and CLI local-scan instructions.
3. **OpenFund (`₹`):** Agreement builder wizard, active/independent ledger, Revenue Vault simulator, and pull-based payout claims.
4. **Succession (`⚖`):** Policy builder, heartbeat & vacation controls, active challenge countdowns, and Maintainer Risk Radar.
5. **Export Center (`↓`):** Scope selector, checkbox tree, `.nosihbundle` packaging, on-chain `ExportAnchor`, and offline `nosih verify` guide.
6. **`.env` Hub (`⚡`):** Direct trigger for the unified "Paste `.env` All At Once" Connection Drawer.
7. **Settings (`⚙`):** Theme (`Slate Graphite` / `Archival Paper`), layout physics, RPC override, privacy preferences.

#### Zone 3: Central Interactive Graph Canvas
- **2D Engine (Default):** React Flow with custom SVG/HTML node cards, crisp `1px` borders, `24px` subtle dot grid, zoom/pan controls, collapsible Legend, and bottom-right Minimap.
- **3D Engine (Optional Toggle):** `react-force-graph-3d` with flat-shaded matte spheres/cubes/diamonds matching the exact N1–N19 geometry and desaturated hex palette, camera fly-to on node click, and zero post-processing bloom.
- **Filter Strip:** Docked top-left inside canvas: Node Type multi-select, Trust Level (`≥ L0` to `L5`), Agreement Status (`Active`, `Independent`, `None`), Evidence Tier (`A`–`F`, with Tier D hidden by default behind `"Show weak evidence"`), and Layout Mode (`Radial Lineage`, `Left-to-Right Generations`, `Force-Directed`).

#### Zone 4: Right 9-Tab Universal Node/Edge Inspector (`380px` default, resizable `340px–560px`, plus Full-Screen Deep View)
- **Sticky Header:** Node/edge icon + semantic accent swatch, title, short ID (`0x7a2f…c91`), status chip, `L0`–`L5` trust badge, honesty badge (`On-chain` / `Attested` / `Simulated`), clickable lineage breadcrumb (`Nova › NovaX › NovaX-Pro`), and 5 action icons: `Focus` (`F`), `Expand Neighbours (+n)`, `Jump in Time`, `Copy Permalink`, `Download`.
- **9 Dynamic Tabs** (only tabs applicable to the selected node/edge render):
  1. `Overview` — Plain-language summary, key metrics, current state, latest event.
  2. `Relationships` — Connected nodes grouped by edge type with edge trust level; click jumps selection.
  3. `Log` — Chronological node event table (`#`, `Time UTC/IST`, `Event`, `Actor`, `Tx Hash`, `CID`, `Status`, `Evidence`) with expandable raw JSON, decoded tx, `"Verify this event"` button, and CSV/NDJSON export.
  4. `Documents` — IPFS CID, SHA-256, byte size, version chain, pin replica count, `Verify` and `Open`.
  5. `Verification` — Step-by-step live audit checklist (IPFS fetch ✓, SHA-256 match ✓, EIP-712 signer recovered ✓, RPC confirmation ✓).
  6. `Code Evidence` — CodeTrace signal breakdown (`S1`–`S12`), interactive file/function match tables, side-by-side syntax diff highlighting renamed identifiers, direction timeline, `reproduce.sh` copy button.
  7. `Money` — Active agreement card, revenue events, waterfall distribution chart, claimable balances, `"No executable agreement"` state for independent forks.
  8. `Governance` — Current maintainer, heartbeat health meter, vacation status, ordered successor checklist, risk radar score, `"What if inactive today?"` simulator.
  9. `Export` — Pre-scoped downloads for the selected node/edge (PDF, JSON, CSV, Evidence Bundle, Agreement Pack, SBOM).
- **Time Machine Rendering Rules:** When rewound to timestamp $T$, the inspector displays a top banner `"Viewing Nova as of 2026-03-20 [Return to Present]"`. Fields created after $T$ render `"Not yet created"` (never silently omitted), and the `Log` tab terminates at $T$ with a hairline divider `"14 later events hidden"`.

#### Zone 5: Far-Right Vertical History Rail (Time Machine, `220px` collapsible via `T`)
- **Chronological Event Stream:** Grouped by day, color-coded by semantic border strip (`2px` left edge), showing event icon, type, subject, and short timestamp. Clicking any event opens its Event Inspector and highlights affected graph nodes.
- **State Root Proof Footer:** Displays `State Root: 0x8f1a…4e2c` computed deterministically over `fold(events ≤ T)` with a 1-click copy/verify popover.
- **Bottom Playback Scrubber (`40px`):** Play/Pause (`Space`), playback speed (`0.5x`, `1x`, `2x`, `4x`), date scrubber slider, and **Before/After Diff Mode** (pick $T_1$ and $T_2$: added nodes gain a sage outline, changed edges ochre, terminated items crimson, with a concise governance diff summary).

### 6.3 "Paste `.env` All At Once" Connection Drawer UI Wireframe

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│  ⚡ CONNECTION HUB — PASTE .env ALL AT ONCE                           [✕ Esc]    │
│  Paste your full .env block below. Nosih parses keys, probes all 7 subsystems    │
│  in parallel, and hot-connects the Rust runtime without restarting.              │
├──────────────────────────────────────────────────────────────────────────────────┤
│  [Paste .env Block]  [Load Local Template]  [Clear]        Secrets: Masked (•••) │
│  ┌────────────────────────────────────────────────────────────────────────────┐  │
│  │ NOSIH_EVM_RPC_URL=http://127.0.0.1:8545                                    │  │
│  │ CONTRACT_PROJECT_REGISTRY=0x5FbDB2315678afecb367f032d93F642f64180aa3       │  │
│  │ IPFS_KUBO_API_URL=http://127.0.0.1:5001                                    │  │
│  │ DATABASE_URL=postgres://nosih:••••@127.0.0.1:5432/nosih_cache              │  │
│  │ GITHUB_APP_ID=942180                                                       │  │
│  │ CODETRACE_WORKERS=4                                                        │  │
│  │ NOTIFY_DISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/••••           │  │
│  └────────────────────────────────────────────────────────────────────────────┘  │
│  Parsed: 24 keys valid • 0 syntax errors • 1 optional key omitted (PINATA_JWT)   │
│                                                                                  │
│  [ Parse & Connect All ]     [ Test Probes Only ]     [ Wipe & Rebuild Cache ]   │
├──────────────────────────────────────────────────────────────────────────────────┤
│  LIVE SUBSYSTEM PROBE MATRIX (Last checked: 2s ago)                              │
│  ┌─────────────────────┬──────────────┬───────────────────────────────────────┐  │
│  │ Subsystem           │ Status       │ Verified Diagnostic                   │  │
│  ├─────────────────────┼──────────────┼───────────────────────────────────────┤  │
│  │ 1. EVM RPC          │ ● Connected  │ Anvil (chainId 31337) • Block #412    │  │
│  │ 2. Smart Contracts  │ ● Connected  │ 8/8 contracts verified (ABI v1)       │  │
│  │ 3. IPFS Storage     │ ▲ Degraded   │ Kubo OK (1/2 pins; Pinata unconfigured│  │
│  │ 4. PostgreSQL Cache │ ● Connected  │ Pool 8/8 • Synced block #412 (0 lag)  │  │
│  │ 5. GitHub App/OAuth │ ● Connected  │ App #942180 JWT valid • Webhook OK    │  │
│  │ 6. CodeTrace Workers│ ● Ready      │ 4 Rayon threads • TS/JS/RS/PY/GO AST  │  │
│  │ 7. Notification Hook│ ● Connected  │ Discord OK • SMTP standby             │  │
│  └─────────────────────┴──────────────┴───────────────────────────────────────┘  │
└──────────────────────────────────────────────────────────────────────────────────┘
```

### 6.4 Keyboard Shortcuts Reference

| Shortcut | Scope | Action |
| :--- | :--- | :--- |
| `Cmd+K` / `Ctrl+K` | Global | Open global command & hash/CID/SHA search |
| `T` | Global | Toggle Time Machine History Rail & bottom playback scrubber |
| `1` – `5` | Canvas | Switch lens: `1` Lineage, `2` Contributors, `3` Economics, `4` Governance, `5` Evidence |
| `2` / `3` + `Shift` | Canvas | Toggle `Shift+2` (2D React Flow) vs `Shift+3` (3D WebGL) |
| `F` | Node Selected | Toggle Focus mode (brighten connected subgraph, dim unrelated nodes to `18%` opacity) |
| `Arrow Keys` | Node Selected | Traverse adjacent parent/child/peer nodes in the DAG |
| `Shift + Click` | Canvas | Select a second node to open side-by-side **Compare View** |
| `Space` | Time Machine | Play / Pause chronological event playback |
| `[` / `]` | Global | Collapse/expand Left Navigation Rail (`[`) or Right Inspector (`]`) |
| `E` | Global | Open the "Paste `.env` All At Once" Connection Hub drawer |
| `Esc` | Global | Close active modal/drawer, exit Focus/Compare mode, or close Inspector |

---

## 7. Visual & Interaction Specification (N1–N19, 9 Edges, L0–L5, Honesty Labels)

### 7.1 Complete 19-Node Visual Catalogue (N1–N19)

Every node in 2D renders as a crisp architectural card (`1px` hairline border, `2px` semantic left accent bar or geometric shape glyph) and in 3D as a matte geometric primitive.

| ID | Node Type | 2D Glyph & Border Style | 3D Geometry | Semantic Token | Created By Event | Active Inspector Tabs |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **N1** | **Root Project** | Large double-ring circle (`24px`) + `2px` solid border | Large sphere | `--sem-plum` | `ProjectRegistered` | Ov, Rel, Log, Doc, Ver, Code, Gov, Exp |
| **N2** | **Registered Fork** | Solid circle (`18px`) + `1.5px` solid border | Medium sphere | `--sem-steel` | `ForkRegistered` | Ov, Rel, Log, Doc, Ver, Code, Mon, Exp |
| **N3** | **Detected Derivative** | Hatched-ring circle (`18px`) + `1.5px` dashed border | Hatched sphere | `--sem-ochre` | `ReuseDetected` | Ov, Rel, Log, Ver, Code, Exp |
| **N4** | **Vendored Component** | Nested isometric cube badge inside host card | Cube | `--sem-ochre` | `ReuseDetected` (`vendors`) | Ov, Rel, Log, Ver, Code, Exp |
| **N5** | **Package Consumer** | Compact circle (`12px`) + `1px` solid border | Small sphere | `--sem-slate` | `ReuseDetected` (`depends-on`) | Ov, Rel, Log, Code, Exp |
| **N6** | **Independent Project** | Hollow circle (`18px`) + `1.5px` dashed border | Dashed sphere | `--sem-slate` | `IndependenceDeclared` | Ov, Rel, Log, Doc, Mon, Exp |
| **N7** | **Contributor** | Avatar circle (`16px`) + `1.5px` sage ring | Disc / avatar | `--sem-sage` | `AttributionPublished` | Ov, Rel, Log, Ver, Mon, Exp |
| **N8** | **Maintainer** | Avatar circle + minimal brass crown glyph | Crowned disc | `--sem-brass` | Registry role assign | Ov, Rel, Log, Gov, Exp |
| **N9** | **Attribution Snapshot** | Folded-corner document icon + `1px` sage border | Flat tablet | `--sem-sage` | `AttributionPublished` | Ov, Rel, Log, Doc, Ver, Exp |
| **N10** | **Reuse Finding** | Magnifier / reticle glyph + `1.5px` ochre border | Octahedron | `--sem-ochre` | `ReuseDetected` | Ov, Rel, Log, Ver, Code, Exp |
| **N11** | **Revenue Agreement** | Rotated diamond (`16px`) + `1.5px` teal border | Diamond | `--sem-teal` | `AgreementProposed` | Ov, Rel, Log, Doc, Ver, Mon, Exp |
| **N12** | **Agreement Version** | Stacked micro-diamond (`12px`) + version pill (`v2`) | Small diamond | `--sem-teal` | `AgreementAmended` | Ov, Rel, Log, Doc, Ver, Exp |
| **N13** | **Succession Policy** | Shield glyph + `1.5px` brass border | Shield prism | `--sem-brass` | `PolicyRegistered` | Ov, Rel, Log, Doc, Ver, Gov, Exp |
| **N14** | **Succession Process** | Hourglass glyph + countdown progress ring | Hourglass | `--sem-brass` | `InactivityFlagged` | Ov, Rel, Log, Ver, Gov, Exp |
| **N15** | **Revenue Event** | Ledger coin / receipt glyph + `1.5px` sage border | Cylinder | `--sem-sage` | `RevenueReported` | Ov, Rel, Log, Doc, Mon, Exp |
| **N16** | **Distribution** | Split-branch coin glyph + `1.5px` sage border | Split disc | `--sem-sage` | `DistributionExecuted` | Ov, Rel, Log, Ver, Mon, Exp |
| **N17** | **Release Snapshot** | Tag glyph (`v1.2.0`) + `1px` plum border | Tag prism | `--sem-plum` | `ReleaseAnchored` | Ov, Rel, Log, Doc, Code, Exp |
| **N18** | **Document** | Crisp page glyph + CID pill + `1px` slate border | Flat sheet | `--sem-slate` | Any IPFS upload | Ov, Rel, Log, Doc, Ver, Exp |
| **N19** | **Chain Transaction** | Chain-link glyph + short tx hash + dark hairline | Link torus | `--sem-slate` | Any on-chain event | Ov, Rel, Log, Ver |

### 7.2 Complete 9-Edge Visual & Semantic Specification

| # | Edge Type | Semantic Meaning | Stroke Color | Width & Dash Pattern | Arrowhead & Label Pill | Motion Rule |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **E1** | `forked-from` | Registered / GitHub-verified fork | `--sem-steel` | `1.5px` solid | Filled `6px` triangle; `[L3]`–`[L5]` | Static |
| **E2** | `derived-from` | CodeTrace hidden copy (Tiers A–C) | `--sem-ochre` | `1.5px` solid (Tier A/B), `6 4` dash (Tier C) | Open chevron; `62% • Tier B` | Static |
| **E3** | `vendors` | Embedded folder/component copy | `--sem-ochre` | `2.5px` solid, short stub | Square-backed arrow; `vendors` | Static |
| **E4** | `depends-on` | Consumes parent as external package | `--sem-slate` | `1px` solid (`65%` α) | Small `4px` open arrow; `pkg` | Static |
| **E5** | `merged-from` | Upstream or sibling commit merge | `--sem-steel` | `1.25px` curved bezier | Small filled arrow; `merged` | Static |
| **E6** | `succeeded-by` | Repo migrated/renamed, same project | `--sem-brass` | `2px` solid | Double chevron; `migrated` | Static |
| **E7** | `similar-to` | Evidence exists, direction unordered | `--sem-slate` | `1.25px` dotted (`2 4`) | **No arrowhead**; `unordered` | Static |
| **E8** | `funds` | Active EIP-712 revenue agreement | `--sem-sage` | `2px` solid + subtle dash overlay | Filled sage arrow; `10% Active` | Subtle `24px/s` dash march (disabled in reduced motion) |
| **E9** | `independent` | Formal license-only declaration | `--sem-slate` | `1.25px` long dash (`8 5`) | Crossbar stop; `Independent` | Static |

> **Visual Constraint:** `funds` (`E8`) and `independent` (`E9`) render strictly as parallel overlays beside a lineage edge (`E1`–`E3`). A `funds` edge can **never** render without an on-chain `Accepted` agreement ID.

### 7.3 L0–L5 Lineage Trust Badges

Badges use `--font-mono` (`10.5px`, `600`), `2px` border radius, `1px` hairline border, and an explicit tooltip detailing the exact verification criteria.

| Level | Badge Text | Border & Ink | Fill | Verification Criteria Shown in Tooltip |
| :--- | :--- | :--- | :--- | :--- |
| **L0** | `L0 CLAIMED` | `--border-strong` / `--ink-secondary` | Transparent | Self-declared by child owner; no automated verification yet. |
| **L1** | `L1 DETECTED` | `--sem-ochre` | `rgba(184,122,61,0.10)` | CodeTrace Tier C/D evidence found; awaiting stronger confirmation. |
| **L2** | `L2 EVIDENCED` | `--sem-ochre` | `rgba(184,122,61,0.18)` | CodeTrace Tier A/B + anchored timestamps establish origin direction. |
| **L3** | `L3 VERIFIED` | `--sem-steel` | `rgba(74,116,158,0.14)` | GitHub App cryptographically attested fork or repo ownership. |
| **L4** | `L4 ACKNOWLEDGED` | `--sem-teal` | `rgba(70,130,128,0.16)` | Child maintainer confirmed finding or parent co-signed registration. |
| **L5** | `L5 PROVEN` | `--sem-sage` | `rgba(79,138,107,0.18)` | Shared commit ancestry proven via on-chain anchored Merkle proof. |

### 7.4 Honesty Labels (`On-chain` / `Attested` / `Simulated`)

Every event row, inspector header, revenue card, and timeline entry must carry exactly one provenance badge so judges and auditors can immediately distinguish authoritative state from demo instrumentation:

| Label | Visual Treatment | Meaning & Scope |
| :--- | :--- | :--- |
| **`ON-CHAIN`** | Solid sage dot `●` + `--sem-sage` border | Emitted by EVM smart contract log; verified against block number & confirmations. |
| **`ATTESTED`** | Hollow steel ring `○` + `--sem-steel` border | Signed off-chain by GitHub App or CodeTrace scanner key; evidence CID verifiable. |
| **`SIMULATED (DEMO)`** | Hatched ochre pill `▲` + `--sem-ochre` border | Mock ERC-20 (`tINR`) revenue trigger or `evm_increaseTime` Demo Clock jump; includes inline explainer of production path. |

### 7.5 Canvas Interaction Matrix

| User Action | Visual & Functional Behavior |
| :--- | :--- |
| **Hover Node** | Opens `220px` matte mini-card (`1px` border): Name, Type, Status Chip, Trust Badge, top 3 quantitative facts. |
| **Click Node / Edge** | Opens Zone 4 Inspector; connected 1-hop subgraph stays `100%` opacity, unrelated nodes dim to `28%`. |
| **Double-Click Node** | Expands collapsed child/neighbor nodes (`+7` pill) with a `160ms` radial/layered unfold. |
| **Right-Click Node** | Native-feeling hairline context menu: `Focus`, `Compare with…`, `Show Lineage Path to Root`, `Export Node`, `Copy Permalink`. |
| **Shift + Click (2 Nodes)** | Opens split **Compare View** overlay: shared ancestry path, common contributors, CodeTrace weighted overlap, and divergence chart. |

---

## 8. End-to-End Lifecycle Walkthroughs

Each walkthrough traces the exact handoff across the **Archival Instrument UI**, the **Rust runtime**, **IPFS**, and **EVM smart contracts**.

### 8.1 Walkthrough 1: Project Registration, Fingerprinting & Co-Signed Attribution (`Nova`)

1. **Identity Creation:** Maintainer **Alice** connects her wallet (bound to GitHub `@alice` via signed OAuth attestation) and registers `Nova` (`Apache-2.0`, genesis commit `e4b1…9d0`, release `v1.2.0`).
2. **Stage-0 Reference Fingerprinting (`nosih-codetrace`):**
   - Classifies every file (`source`, `test`, `config`, `docs`, `generated`, `vendored-third-party`, `binary`). Only `source`, `test`, and `config` enter the fingerprint index; third-party files are excluded from Nova's credit.
   - Computes `S2` (1,842 commit SHAs), `S3` (normalized SHA-256), `S4` (comment/whitespace-stripped token hash), `S5` (Winnowing `k=12, w=10`), `S6` (Tree-sitter AST hash with erased identifiers), `S7` (per-function AST hash), `S9` (dependency manifests), and `S10` (rare strings such as `NOVA_ERR_0042` and copyright headers).
   - Pins `fingerprint-manifest.json` (`nosih.fingerprint/1`) to IPFS (`bafy…f01`) and computes `merkleRoot = 0xd4e8…`.
3. **On-Chain Registration:** `ProjectRegistry.registerProject` derives the immutable `projectId = keccak256(alice, genesisCommitSHA, genesisFingerprintRoot, nonce)` (`0x7a2f…c91`) and anchors the release root at block timestamp `2026-03-01 09:12 UTC`. This block timestamp—never mutable Git commit dates—proves when Nova's fingerprints existed.
4. **Co-Signed Attribution Snapshot (`v1`):**
   - Rust computes suggested contributor weights from Git history + PR reviews + non-code evidence:
     $$\text{suggestedWeight} = 0.50 \cdot \text{survivingLines} + 0.20 \cdot \text{commitsWeighted} + 0.20 \cdot \text{reviews} + 0.10 \cdot \text{nonCode}$$
   - Alice reviews and finalizes `Alice 5,000 bps (50%)`, `Dev A 3,000 bps (30%)`, `Dev B 2,000 bps (20%)`, pins `attribution-v1.json` to IPFS, and calls `AttributionRegistry.publishSnapshot`.
   - Alice, Dev A, and Dev B each sign their attribution line via **EIP-712** (`AttributionCosigned`). Unsigned lines would display `Claimed by maintainer`; any disputed line unresolved after 30 days displays `Contested`.
5. **UI Result:** Root node `N1 (Nova)` appears in Zone 3 (`--sem-plum` double ring, `L5 PROVEN`, `ON-CHAIN`), linked to `N7` contributor nodes (`Alice`, `Dev A`, `Dev B`) and `N9 (Attribution v1)`.

### 8.2 Walkthrough 2: CodeTrace Hidden Derivative & Vendored Discovery (`NovaW` & `NovaV`)

1. **Candidate Trigger:** A user pastes **NovaW**'s repository URL into the CodeTrace Scanner (or nightly discovery detects it via GitHub Code Search / Software Heritage / package registries).
2. **Inverted Index & Pairwise Verification (`nosih-codetrace`):**
   - Queries Nova's rarity-weighted fingerprints (ignoring boilerplate appearing in `>0.5%` of indexed repos and files `<40` tokens or `<8` lines).
   - Runs **Winnowing** (`k=12, w=10`): guarantees any shared stretch of at least $k + w - 1 = 21$ normalized tokens emits at least one shared fingerprint, catching renamed variables and reformatted blocks.
   - Computes **Weighted Containment** ($WC = 62\%$), **Reverse Containment** ($RC = 38\%$), exact-file matches (`41` files), Tree-sitter renamed-function matches (`118` functions), commit overlap (`0` shared SHAs—history was stripped), and textual markers (`4`, including `NOVA_ERR_0042`).
3. **Noisy-OR Confidence & Direction Proof:**
   - Combines independent signals via $\text{Confidence} = 1 - \prod_i (1 - w_i \cdot s_i)$ (where $w_{S2}=0.99, w_{S3}=0.80, w_{S5}=0.70, w_{S6}=0.60, w_{S9}=0.80, w_{S10}=0.50, w_{S8}=0.15$) → **91% confidence (Tier B: Strong)**.
   - **Direction Resolution:** Because `S2` commit ancestry is empty, CodeTrace compares Nova's on-chain anchored manifest (`2026-03-01`) against NovaW's earliest Software Heritage / repo observation (`2026-04-20`). Nova is established as origin (`L2 EVIDENCED`). If direction were ambiguous, Nosih would draw a dotted `similar-to` edge with no arrowhead.
4. **Evidence Bundle & 14-Day Right of Reply:**
   - Packs `finding.json`, `file-matches.csv`, `function-matches.csv`, `commit-overlap.txt`, `side-by-side/` diffs, `timeline.json`, `reproduce.sh`, and `bundle.sig` onto IPFS; submits `ReuseClaims.submitClaim`.
   - `nosih-notify` alerts NovaW's maintainer with a **14-day reply window**: they may **Acknowledge** (promotes edge to `L4`), **Dispute with counter-evidence** (logged side-by-side, never deleted), or **Ignore** (labeled `Unanswered`).
5. **Vendored Component (`NovaV`):** Scanning **NovaV** reveals `vendor/nova/` matching Nova `v1.2.0` (`src/core/`). Nosih renders `N4 (Vendored Component)` with a thick short ochre `vendors` edge (`E3`) and checks whether `NOTICE`/`LICENSE` files were preserved (strictly informational, never a legal ruling).
6. **Golden Rule Enforced:** Both `NovaW` and `NovaV` show `Money: None — No executable agreement`. Zero financial obligation is created.

### 8.3 Walkthrough 3: Voluntary Revenue Agreement vs. Formal Independence (`NovaX` vs. `NovaY`)

1. **Fork Verification (`NovaX`, `NovaY`, `NovaZ`):** All three register via `ProjectRegistry.registerFork`. The GitHub App attests repository ancestry (`L3 VERIFIED`); NovaX's operator and Alice co-sign (`L4 ACKNOWLEDGED`).
2. **Inherited Credit Calculation:** Clicking `NovaX` opens its **Credit View**: own contributors listed first, followed by **Inherited from Nova** (`Alice 50%`, `Dev A 30%`, `Dev B 20%`) scaled by NovaX's verified `62%` traced-code share.
3. **Path A — Voluntary Consent (`NovaX` 10%, `NovaZ` 5%):**
   - Alice drafts an agreement in OpenFund (`1,000 bps = 10%` of eligible revenue, defined exclusions, cap, 7-day dispute window, prospective termination notice, explicit statement that open-source license rights remain untouched).
   - Rust generates human-readable PDF + machine-readable JSON, pins both to IPFS, and records `AgreementProposed`.
   - **NovaX Operator** reviews and signs the EIP-712 digest (`AgreementAccepted`). `N11 (Revenue Agreement)` locks to `Active v1`, and a sage `funds (10%)` overlay edge (`E8`) animates gently from NovaX to Nova.
4. **Path B — Formal Independence (`NovaY`):**
   - **NovaY Operator** clicks **Declare Independent**, signing an EIP-712 declaration (`"Operates under Apache-2.0 license only; no revenue-sharing agreement"`).
   - `NovaY` transitions to `N6 (Independent Project)` with a dashed slate `independent` edge (`E9`).
5. **Commercial Revenue Event & Pull-Based Distribution:**
   - **NovaX** reports simulated commercial revenue of `₹10,00,000` (`tINR`, clearly badged `SIMULATED (DEMO)`).
   - `RevenueVault` verifies active agreement (`1,000 bps`), computes $\text{share} = 10{,}00{,}000 \times 1{,}000 / 10{,}000 = ₹1{,}00{,}000$, leaves `₹9,00,000` with NovaX, and loads Nova's current Attribution Merkle root into `PayoutDistributor`.
   - Contributors execute pull-based claims (preventing one reverting wallet from blocking others): **Alice** `₹50,000`, **Dev A** `₹30,000`, **Dev B** `₹20,000` (any wei rounding remainder routes to the maintainer address by documented rule).
   - **NovaY** triggers a simulated `₹5,00,000` revenue event → `RevenueVault` immediately reverts with `NoAcceptedAgreement`, and the Money tab displays **"No executable agreement. ₹0 distributed."**

### 8.4 Walkthrough 4: Maintainer Silence, Challenge Window & Authorized Succession (`Alice → Dev A`)

1. **Policy Setup:** At launch, Alice signs `SuccessionPolicy v1` (`N13`): ordered successors `[Dev A, Dev B]`, inactivity threshold `90 days`, challenge window `14 days`, max vacation `60 days`, eligibility requirements (verified GitHub binding, explicit role acceptance, `≥10%` attribution). Both Dev A and Dev B sign `acceptRole`.
2. **Maintainer Risk Radar (`nosih-core`):** Continuously scores project fragility:
   $$\text{Risk} = 0.35 \cdot \text{singleMaintainer} + 0.25 \cdot \text{noPolicy} + 0.20 \cdot \text{descendantImpact} + 0.20 \cdot \text{silenceRatio}$$
   Nova displays an amber risk indicator (`Single maintainer • 5 dependent descendants`).
3. **Inactivity & Flagging:** Alice stops sending heartbeats (`ping()`) and has no attested GitHub activity for 91 days (advanced via Demo Clock `evm_increaseTime` during demos). Any wallet calls `SuccessionManager.flagInactive(novaId)`. The contract verifies `block.timestamp - lastActive >= 90 days` and `vacationActive == false`, creating `N14 (Succession Process)` and emitting alerts across Discord, email, and GitHub Issues.
4. **Challenge Window & Rejected Hostile Takeover:**
   - During the 14-day window, a single `ping()` from Alice or an upheld contributor dispute immediately cancels the process.
   - An **Attacker** wallet attempts `claimMaintainer(novaId)` → the contract **reverts** (`NotDesignatedSuccessor`). The failed transaction is logged in `N14 → Rejected Attempts` as auditable proof of resistance.
5. **Authorized Handover & Post-Succession Continuity:**
   - Once the 14-day window closes, **Dev A** calls `claimMaintainer(novaId)`. On-chain eligibility checks pass (`Designated ✓`, `Accepted ✓`, `Identity Bound ✓`, `Attribution 30% ≥ 10% ✓`).
   - `ProjectRegistry` updates Nova's maintainer to Dev A (`MaintainerActivated`), and the GitHub App transfers repository admin rights (`RepoAdminTransferred`).
   - **Continuity Proof:** NovaX triggers a second revenue event (`₹5,00,000`). The existing `NovaX ↔ Nova` agreement executes `₹50,000` cleanly without re-signing or disruption.

### 8.5 Walkthrough 5: Time Machine Rewind & Offline `.nosihbundle` Export Verification

1. **Time Machine Rewind:** Pressing `T` opens Zone 5. Scrubbing the bottom slider back to `2026-03-10` folds `events ≤ 2026-03-10`: NovaW, NovaV, the revenue distributions, and the succession process vanish cleanly; the inspector displays `"Viewing Nova as of 2026-03-10"` and `State Root: 0x3b9c…`.
2. **Before / After Diff:** Selecting `2026-03-10` vs. `2026-06-15` highlights added nodes in sage, status-changed edges in ochre, and summarizes every governance transition between the two dates.
3. **Export & Offline Verification:** Clicking **Export → Lineage Bundle** downloads `nova-family-2026-12-04.nosihbundle` (optionally anchored on-chain via `ExportAnchor.anchor(bundleRoot)`):

```text
nova-family-2026-12-04.nosihbundle
├── manifest.json             # Per-file SHA-256 + deterministic bundleRoot + schema version
├── graph/                    # graph.json (JSON-LD), graph.graphml, family.svg
├── events/                   # events.ndjson, events.csv (full envelope + confirmations)
├── projects/<projectId>/     # project.json, releases/<tag>/fingerprints.json, attribution/, credit-report.pdf
├── agreements/<agreementId>/ # v1.pdf, v1.json, signatures.json (EIP-712), verification.json
├── succession/               # policy-v1.pdf, policy-v1.json, process-<id>.json
├── evidence/<findingId>/     # finding.json, file-matches.csv, diffs/, reproduce.sh, bundle.sig
├── money/                    # revenue-events.csv, distributions.csv
├── chain/transactions.json   # Tx hashes, block numbers, decoded logs
└── verify/verify.sh          # Offline verifier invoking: nosih verify .
```

Running `nosih verify nova-family-2026-12-04.nosihbundle` recomputes every file SHA-256, recovers every EIP-712 signer, validates every Merkle attribution proof offline, and (when online) cross-checks transaction receipts against any public EVM RPC.

---

## 9. Complete 6-Minute Demo Script (The Nova Family)

### 9.1 Seeded Demo Cast & Pre-Configured Wallets

| Entity | Type | Role in Demo | Expected Visual / State |
| :--- | :--- | :--- | :--- |
| **Nova** | `N1` Root Project | Original Apache-2.0 library (`v1.2.0`), 3 co-signed contributors (`Alice 50%`, `Dev A 30%`, `Dev B 20%`) | Plum double-ring, `L5 PROVEN`, Succession Policy `v1` |
| **NovaX** | `N2` Registered Fork | Commercial fork signing a voluntary **10%** revenue agreement | Steel circle `L4`, animated sage `funds 10%` edge |
| **NovaY** | `N6` Independent Project | Fork formally declaring **license-only independence** | Dashed slate circle `L3`, `independent` edge, `₹0` distributed |
| **NovaZ** | `N2` Registered Fork | Secondary commercial fork signing a **5%** agreement | Steel circle `L3`, animated sage `funds 5%` edge |
| **NovaW** | `N3` Detected Derivative | Hidden copy: Git history stripped, variables renamed, 41 identical files, 118 AST function matches | Dashed ochre circle `L2`, `Tier B • 62%`, 14-day reply window |
| **NovaV** | `N4` Vendored Component | Large host repo vendoring `vendor/nova/` (`src/core/`) | Ochre isometric cube inside host, thick `vendors` edge |
| **ControlRepo** | Unrelated Control | Unrelated TypeScript repository for false-positive check | `Tier F • Cleared` (not added to family graph) |
| **Wallets** | Persona Switcher | `Alice` (Maintainer), `Dev A` (Successor #1), `Dev B` (Successor #2), `NovaX Op`, `NovaY Op`, `Attacker` | Prefunded Anvil accounts with `tINR` mock ERC-20 |

### 9.2 Beat-by-Beat Presentation Script (`0:00` – `6:00`)

| Time | Beat & Spoken Narrative | Live UI Action | What the Audience Sees on Screen |
| :--- | :--- | :--- | :--- |
| **0:00 – 0:25** | **Hook & Connection Hub:** *"Git copies code. It does not copy credit, funding, or continuity. This is Nosih—built in Rust with an archival engineering interface, zero neon fluff, and one-paste setup."* | Click `[● .env 7/7]` in Top Command Bar to flash the **Paste `.env` Connection Hub**, then close (`Esc`). | Matte Slate Graphite workspace; all 7 Rust subsystems (Anvil, 8 Contracts, Kubo IPFS, Postgres, GitHub App, CodeTrace, Discord) show crisp sage `● Connected` diagnostics. |
| **0:25 – 1:05** | **Register Nova & Anchor Evidence:** *"We register Nova with three co-signed contributors and a signed succession policy. Notice our golden rule: evidence, claims, and consent never mix."* | Select `N1 (Nova)` → open `Overview`, `Verification`, and `Governance` tabs in Zone 4 Inspector. | `Nova` (`0x7a2f…c91`) shows `L5 PROVEN`, `ON-CHAIN`, co-signed weights (`Alice 50%`, `Dev A 30%`, `Dev B 20%`), anchored fingerprint Merkle root, and Succession Policy (`90d` silence, `14d` challenge, `Dev A → Dev B`). |
| **1:05 – 1:40** | **Registered Forks & Inherited Credit:** *"Nova branches into NovaX, NovaY, and NovaZ. Even after forking, Nova's original authors remain visible."* | Expand `Nova` children; click `NovaX` → inspect **Credit View**; briefly toggle `2D / 3D` and back to `2D`. | Clean steel-blue `forked-from` edges (`L3`/`L4`). NovaX's Credit View lists own contributors + **Inherited from Nova (62% traced code): Alice, Dev A, Dev B**. |
| **1:40 – 2:40** | **CodeTrace Live Scan (`NovaW`, `NovaV`, `ControlRepo`):** *"Git only sees polite forks. What about NovaW, which stripped Git history and renamed variables—or NovaV, which vendored `src/core/`?"* | Open CodeTrace (`⌕`), paste `NovaW` URL → click **Scan**. Repeat quickly for `NovaV` and `ControlRepo`. Click `NovaW` → `Code Evidence` tab → open side-by-side diff. | Within seconds, `NovaW` appears as a dashed ochre `N3` node (`Tier B, 62% weighted containment, 41 identical files, 118 renamed functions, 4 markers`). Diff highlights renamed identifiers. `NovaV` attaches as `N4` (`vendors`). `ControlRepo` returns `Tier F: Cleared`. Money tab on `NovaW` explicitly reads **"No obligation."** |
| **2:40 – 3:15** | **Consent vs. Independence (`NovaX` vs. `NovaY`):** *"Detection never creates debt. NovaX voluntarily signs a 10% EIP-712 agreement; NovaZ signs 5%; NovaY formally declares license-only independence."* | Switch Persona → `NovaX Op` → sign EIP-712 `Accept (10%)`. Switch → `NovaY Op` → sign `Declare Independent`. Switch lens to `Economics` (`3`). | `NovaX → Nova` illuminates with a calm animated sage `funds (10%)` edge; `NovaZ` shows `funds (5%)`; `NovaY` turns dashed slate `N6 (Independent)`. |
| **3:15 – 3:55** | **Revenue Event & Pull-Based Split:** *"NovaX reports ₹10,00,000 in simulated commercial revenue. NovaY reports ₹5,00,000."* | Click **Trigger Simulated Revenue** on `NovaX` (`₹10,00,000`) and `NovaY` (`₹5,00,000`). Open `N16 (Distribution)` waterfall. | Banner clearly shows `SIMULATED (DEMO)`. NovaX routes `₹1,00,000` → `Alice ₹50,000`, `Dev A ₹30,000`, `Dev B ₹20,000` (all claimable via Merkle proof). NovaY reverts: **"No executable agreement. ₹0 distributed."** |
| **3:55 – 4:45** | **Silence, Attack Revert & Succession (`Alice → Dev A`):** *"Now Alice goes silent past 90 days. Watch what happens when an attacker tries to hijack Nova—and when designated successor Dev A claims."* | Fast-forward Demo Clock (`+91 days`) → call `Flag Inactive`. Switch Persona → `Attacker` → attempt `Claim`. Fast-forward `+14 days` → switch to `Dev A` → `Claim Maintainer`. | `Nova` shifts to brass/amber; `N14` hourglass starts 14-day countdown. Attacker tx **reverts visibly** (`NotDesignatedSuccessor`, logged in Rejected Attempts). After window, Dev A passes eligibility ✓✓✓, becomes Maintainer, and GitHub admin transfer logs `RepoAdminTransferred`. |
| **4:45 – 5:05** | **Post-Succession Continuity:** *"Does funding break after a maintainer handover? Let's test."* | Trigger second revenue event (`₹5,00,000`) on `NovaX`. | `₹50,000` distributes cleanly under the untouched `NovaX ↔ Nova` agreement. Continuity proven. |
| **5:05 – 5:35** | **Time Machine & Before/After Diff:** *"Every state is an event-sourced fold—not our database."* | Press `T`, scrub slider back to `2026-03-10`, click **Before / After Diff**, and inspect one event's `Verification` tab. | Graph contracts to pre-fork state with `State Root` hash; diff highlights all additions in sage; Verification tab shows IPFS fetch ✓, SHA-256 ✓, EIP-712 signer ✓. |
| **5:35 – 6:00** | **Offline `.nosihbundle` Verification & Close:** *"Don't trust our server. Export everything and verify offline."* | Click `Export → Lineage Bundle`, then run `nosih verify nova-family.nosihbundle` in terminal. | Terminal prints green verification ticks for manifest hashes, EIP-712 signatures, and Merkle proofs. Close: *"Open-source history, credit, and continuity—portable across forks, by consent, verifiable by anyone."* |

### 9.3 Demo Safeguards
- **One-Click Persona Switcher & Demo Clock:** Eliminates MetaMask pop-up friction and lets 90-day / 14-day governance timers execute deterministically on Anvil.
- **Unmistakable Honesty Labeling:** Every mock `tINR` flow and clock jump displays `SIMULATED (DEMO)` alongside a one-sentence explanation of the live production path.
- **Live Cache-Wipe Proof (Optional Q&A Trump Card):** If a judge asks *"Isn't this just your Postgres database?"*, run `nosih rebuild-cache --wipe` live and watch the Rust indexer reconstruct the exact graph and matching `State Root` from Anvil + IPFS in under 3 seconds.

---

## 10. Quickstart Guide & PS-BLK-02 Traceability Matrix

### 10.1 Prerequisites

| Tool | Minimum Version | Purpose |
| :--- | :--- | :--- |
| **Rust (`rustup` / `cargo`)** | `1.82+` | Builds `nosih-api`, `nosih-indexer`, `nosih-codetrace`, `nosih-cli` |
| **Foundry (`anvil`, `forge`)** | Latest stable | Local EVM node, Solidity compilation, fuzz/invariant tests |
| **PostgreSQL** | `16+` | Rebuildable event-sourced projection & fingerprint inverted index |
| **IPFS Kubo** (or Pinata JWT) | `0.29+` | Content-addressed storage for manifests, PDFs, evidence bundles |
| **Node.js & `pnpm`** | Node `20+`, pnpm `9+` | Builds React Flow 2D / WebGL 3D Archival Instrument UI |

### 10.2 Five-Minute Local Bootstrap

```bash
# 1. Clone workspace and start local infrastructure (Anvil, Postgres, Kubo)
git clone https://github.com/nosih-protocol/nosih.git && cd nosih
docker compose up -d postgres kubo
anvil --block-time 1 --chain-id 31337 &

# 2. Deploy all 8 smart contracts + mock tINR token & generate ready-to-paste .env
forge script contracts/script/DeployLocal.s.sol --rpc-url http://127.0.0.1:8545 --broadcast
cargo run -p nosih-cli -- generate-env --out .env.generated

# 3. Build and launch the Rust runtime + React Archival UI
pnpm --dir web install && pnpm --dir web build
cargo run --release -p nosih-api -- --port 8080

# 4. Open http://127.0.0.1:8080 → Click [⚡ .env Hub] → Paste .env.generated → [Parse & Connect All]
# 5. Seed the Nova family (Nova, NovaX, NovaY, NovaZ, NovaW, NovaV, ControlRepo)
cargo run -p nosih-cli -- demo-seed --rpc http://127.0.0.1:8545
```

### 10.3 Essential `nosih` CLI Commands

| Command | Description |
| :--- | :--- |
| `nosih scan --parent <projectId> <path-or-url>` | Runs local privacy-preserving CodeTrace scan; outputs hashes/evidence only (never uploads private source code). |
| `nosih verify <bundle.nosihbundle> [--rpc <url>]` | Verifies bundle manifest SHA-256, EIP-712 signatures, and Merkle proofs offline; optionally checks chain receipts via RPC. |
| `nosih rebuild-cache --wipe` | Truncates PostgreSQL and replays every event from EVM genesis + IPFS to verify deterministic `State Root`. |
| `nosih export --scope family --project <id> --out <file>` | Generates a complete `.nosihbundle` archive from the command line. |
| `forge test --match-path "contracts/test/**"` | Executes Foundry unit, fuzz, and invariant suites (consent gate, sum-of-shares, non-inheritance, succession guards). |

### 10.4 CodeTrace Controlled Mutation Benchmark

To ground CodeTrace in measured engineering evidence rather than claims, `nosih-codetrace` ships with a reproducible mutation harness testing 8 controlled transformations of Nova plus 20 unrelated repositories:

| Mutation Case | Signals Expected to Fire | Expected Classification |
| :--- | :--- | :--- |
| 1. Exact copy, Git history stripped | `S3`, `S4`, `S5`, `S6`, `S10` | Tier A / B — Detached Derivative |
| 2. All local identifiers renamed | `S4` (partial), `S5`, `S6`, `S7` | Tier B — Detached Derivative |
| 3. Reformatted + all comments stripped | `S4`, `S5`, `S6` | Tier B — Detached Derivative |
| 4. Functions reordered within files | `S5`, `S6`, `S7` | Tier B — Partial / Detached Reuse |
| 5. 50% of source files deleted | `S3`, `S5`, `S6` (~50% WC) | Tier B — Partial Reuse |
| 6. One folder vendored into large host | `S3`, `S5`, directory match | Tier B / C — Vendored Component (`N4`) |
| 7. Two repos copying a third upstream | Direction + SWHID check | Common-Ancestor Sibling (not derived from Nova) |
| 8. 20 unrelated public repositories | Rarity & min-token filters | Tier F — Cleared (`0` false positives target) |

### 10.5 PS-BLK-02 Requirement Traceability Matrix & Explicit Non-Goals

| PS-BLK-02 Requirement | Nosih Architectural Implementation | Spec Reference |
| :--- | :--- | :--- |
| Preserve attribution across forks | Immutable `projectId`, co-signed Merkle Attribution Snapshots, recursive Credit Inheritance | §§ 1.2, 3.1, 8.1, 8.3 |
| Discover actual code reuse beyond GitHub forks | 12-signal CodeTrace Rust engine, Winnowing + Tree-sitter AST, 14-day right of reply | §§ 2, 7.1 (`N3–N5, N10`), 8.2 |
| Branching family lineage graph & click-details | 19-node / 9-edge DAG, L0–L5 trust ladder, 5-zone UI, Universal 9-Tab Inspector | §§ 6, 7 |
| Voluntary revenue-sharing by explicit consent only | EIP-712 bilateral `AgreementManager`, Golden Rule, `NoAcceptedAgreement` revert | §§ 1.1, 8.3 |
| Simulated commercial revenue & contract split | `RevenueVault` + pull-based `PayoutDistributor` + `tINR` with `SIMULATED (DEMO)` badge | §§ 7.4, 8.3, 9.2 |
| Second fork operating independently | `N6 (Independent Project)`, signed Independence Declaration, dashed slate `E9` edge | §§ 7.1, 7.2, 8.3 |
| Succession policy, inactivity & challenge window | `SuccessionManager` state machine, heartbeats, vacation mode, eligibility guard, GitHub handover | §§ 2 (Prob C), 8.4 |
| Complete portable & verifiable history | Event-sourced `fold(events ≤ T)` Time Machine, Before/After diff, `.nosihbundle` + `nosih verify` | §§ 4.2, 6.2, 8.5 |
| Without overriding open-source licenses | License panel informational only; zero forced payment path; sub-forks never inherit agreements | §§ 1.1, 2 (Prob B), 8.2 |
| Frictionless multi-service developer setup | Unified Rust **"Paste `.env` All At Once"** Connection Hub with 7-subsystem live probes | §§ 4.3, 6.3, 10.2 |

**Explicit Non-Goals (What Nosih Will Never Build):** No speculative custom protocol token; no raw source code stored on-chain; no forced royalty collection or license override; no automated legal rulings ("technical evidence of reuse", never "copyright violation"); and no opaque SaaS lock-in.

---

## 11. Detailed Component Anatomy & Instrument Wireframes

To keep frontend implementation unambiguous, this section specifies the exact micro-layout of the three highest-density views inside Zone 4 (Universal Inspector): **CodeTrace Side-by-Side Diff (`N3` / `N10`)**, **Revenue Waterfall (`N16`)**, and **Succession Timeline (`N14`)**.

### 11.1 CodeTrace Evidence & Side-by-Side Diff Wireframe (`N3: NovaW`)

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│  ● NovaW — Detached Derivative        [L2 EVIDENCED]  [ATTESTED]  [UNANSWERED]   │
│  Nova › NovaW  •  github.com/acme/novaw  •  Reply window: 9d 14h remaining       │
│  [Focus (F)]  [+3 Neighbours]  [Jump to 2026-04-20]  [Copy Link]  [↓ Evidence]   │
├──────────────────────────────────────────────────────────────────────────────────┤
│  Overview │ Rel │ Log │ Ver │ [Code Evidence] │ Export                           │
├──────────────────────────────────────────────────────────────────────────────────┤
│  SCORING SUMMARY (Tier B: Strong • Confidence: 91% • Noisy-OR over 6 signals)    │
│  ┌──────────────────┬──────────────────┬──────────────────┬───────────────────┐  │
│  │ Weighted Contain │ Reverse Contain  │ Exact File Match │ AST Func Clones   │  │
│  │ 62.4% (WC)       │ 38.1% (RC)       │ 41 files         │ 118 functions     │  │
│  └──────────────────┴──────────────────┴──────────────────┴───────────────────┘  │
│  Direction Proof: Nova anchored 2026-03-01 (block #104) < NovaW SWHID 2026-04-20 │
│  Financial Obligation: NONE (Golden Rule — detection never creates debt)         │
├──────────────────────────────────────────────────────────────────────────────────┤
│  FILE MATCH: src/core/scheduler.ts  ↔  lib/engine/runner.ts   [98% AST / Winnow] │
│  ┌───────────────────────────────────────┬────────────────────────────────────┐  │
│  │ NOVA (Origin • v1.2.0 • 2026-03-01)   │ NOVAW (Candidate • 2026-04-20)     │  │
│  ├───────────────────────────────────────┤────────────────────────────────────┤  │
│  │ 14  export function scheduleTask(     │ 09  export function dispatchJob(   │  │
│  │ 15    queue: TaskQueue,               │ 10    q: JobQueue,                 │  │
│  │ 16    priority: number                │ 11    prio: number                 │  │
│  │ 17  ): TaskReceipt {                  │ 12  ): JobReceipt {                │  │
│  │ 18    if (queue.isFull()) {           │ 13    if (q.isFull()) {            │  │
│  │ 19      throw new Error("NOVA_ERR_42")│ 14      throw new Error("NOVA_ERR")│  │
│  └───────────────────────────────────────┴────────────────────────────────────┘  │
│  Highlight Legend: [Ochre tint] Token/AST structural match  [Underline] Renamed  │
│  Reproduce Locally: nosih scan --parent 0x7a2f…c91 https://github.com/acme/novaw │
│  [Copy reproduce.sh]   [Invite to Voluntary Agreement]   [Submit Dispute / Reply]│
└──────────────────────────────────────────────────────────────────────────────────┘
```

### 11.2 Revenue Distribution Waterfall Wireframe (`N16: NovaX Event #1`)

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│  ● Distribution #1 (NovaX → Nova)     [ON-CHAIN]  [SIMULATED (DEMO)]             │
│  Agreement: NovaX ↔ Nova v1 (1,000 bps / 10.00%) • Snapshot: Attribution v1      │
├──────────────────────────────────────────────────────────────────────────────────┤
│  WATERFALL AUDIT (Invariant Checked: sum(shares) == revenue * 1000 / 10000 ✓)    │
│                                                                                  │
│  NovaX Eligible Revenue (tINR)         ₹10,00,000.00  [████████████████████]100% │
│   ├─ Retained by NovaX (90.00%)         ₹9,00,000.00  [██████████████████  ] 90% │
│   └─ Upstream Share → Nova (10.00%)     ₹1,00,000.00  [██                  ] 10% │
│        ├─ Alice       (5,000 bps)         ₹50,000.00  ● Claimable  [Claim Tx →]  │
│        ├─ Dev A       (3,000 bps)         ₹30,000.00  ● Claimable  [Claim Tx →]  │
│        ├─ Dev B       (2,000 bps)         ₹20,000.00  ● Claimable  [Claim Tx →]  │
│        └─ Rounding Remainder (wei)             ₹0.00  Rule: → Current Maintainer │
├──────────────────────────────────────────────────────────────────────────────────┤
│  Production Note: Demo uses mock ERC-20 tINR. Production accepts direct on-chain │
│  ERC-20/ETH transfers or attested off-chain revenue reports with 7-day dispute.  │
└──────────────────────────────────────────────────────────────────────────────────┘
```

### 11.3 Succession Process & Guardrail Wireframe (`N14: Nova Handover`)

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│  ● Succession Process #1 (Nova)       [ON-CHAIN]  [CLAIMABLE → ACTIVATED]        │
│  Policy: v1 (90d silence • 14d challenge) • Previous: Alice • Active: Dev A      │
├──────────────────────────────────────────────────────────────────────────────────┤
│  STATE TIMELINE                                                                  │
│  [● Last Ping]──91d──▶[● Flagged]──14d──▶[● Window Closed]──▶[● Dev A Activated] │
│   2026-03-01           2026-05-31         2026-06-14          2026-06-14 10:04   │
├──────────────────────────────────────────────────────────────────────────────────┤
│  CANDIDATE ELIGIBILITY MATRIX                                                    │
│  Order │ Candidate │ Role Accepted │ GitHub Bound │ Attribution ≥10% │ Outcome   │
│  #1    │ Dev A     │ ✓ EIP-712     │ ✓ @deva      │ ✓ 30.0%          │ ACTIVATED │
│  #2    │ Dev B     │ ✓ EIP-712     │ ✓ @devb      │ ✓ 20.0%          │ Standby   │
├──────────────────────────────────────────────────────────────────────────────────┤
│  REJECTED TAKEOVER ATTEMPTS (Auditable Revert Log)                               │
│  • 2026-06-03 18:11 UTC │ 0xBad9…11f2 (Attacker) │ claimMaintainer()             │
│    Status: REVERTED [Crimson] • Reason: "NotDesignatedSuccessor"                 │
├──────────────────────────────────────────────────────────────────────────────────┤
│  HANDOVER EXECUTION                                                              │
│  [✓] On-chain ProjectRegistry.setMaintainer(novaId, Dev A) — tx 0x8a41…          │
│  [✓] GitHub App RepoAdminTransferred (@alice → @deva) — Attestation CID bafy…9b  │
│  [✓] Active Agreements Continuity Check: NovaX (10%) & NovaZ (5%) unaffected     │
└──────────────────────────────────────────────────────────────────────────────────┘
```

### 11.4 Node Event Log Table Contract (`Log` Tab — Universal Across All 19 Nodes)

Every node's `Log` tab renders a standardized tabular ledger backed by `GET /api/v1/node/:id/log`:

| Column | Width | Alignment | Formatting Rule |
| :--- | :--- | :--- | :--- |
| `#` | `40px` | Right | Monospace sequence index (`1`, `2`, …) |
| `Time` | `136px` | Left | `YYYY-MM-DD HH:mm` (toggle UTC / local IST); tabular numerals |
| `Event` | `160px` | Left | Canonical event name (`AgreementAccepted`, `ReuseDetected`) |
| `Actor` | `110px` | Left | Resolved handle (`@alice`) or truncated address (`0x7a2f…c91`) |
| `Proof` | `140px` | Left | Clickable `txHash` + IPFS `CID` copy pills |
| `Status` | `112px` | Left | Honesty badge (`ON-CHAIN ✓ 12c` / `ATTESTED` / `SIMULATED`) |
| `Expand` | `32px` | Center | Chevron expanding raw `nosih.event/1` JSON + `Verify this event` button |

---

## 12. Rust Backend API, Smart Contracts & Security Invariants

### 12.1 Rust `nosih-api` HTTP & WebSocket Endpoints

| Method & Path | Purpose | Key Query / Body Parameters | Response Payload |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/config/env-paste` | Parse pasted `.env` block, run 7 live probes, hot-swap `AppState` | `{ "raw_env": "...", "dry_run": false }` | `{ "parsed_count", "masked_vars", "probes": [7] }` |
| `GET /api/v1/config/health` | Poll live subsystem status for Top Command Bar `.env` pill | — | `{ "healthy_count": 7, "total": 7, "subsystems": [...] }` |
| `GET /api/v1/graph` | Deterministic event-sourced graph fold at timestamp `at` | `at=<unix_ts>&view=<lens>&min_trust=<L0-L5>` | `{ "nodes": [...], "edges": [...], "state_root": "0x..." }` |
| `GET /api/v1/graph/diff` | Compute Before/After Time Machine diff between `from` and `to` | `from=<unix_ts>&to=<unix_ts>` | `{ "added", "changed", "terminated", "decisions" }` |
| `GET /api/v1/node/:id` | Full payload for any of the 19 node types (`N1`–`N19`) | `at=<unix_ts>` (optional Time Machine freeze) | `{ "header", "tabs", "verification", "credit_chain" }` |
| `GET /api/v1/node/:id/log` | Paginated, filterable event log for a single node or edge | `type=<csv>&format=<json\|csv\|ndjson>` | Event envelope array or downloadable stream |
| `POST /api/v1/codetrace/scan` | Enqueue live URL scan against a registered parent project | `{ "parent_id": "0x...", "repo_url": "https://..." }` | `{ "scan_id", "status", "finding_id" }` |
| `POST /api/v1/export` | Package scoped `.nosihbundle`, PDF, SBOM, or CSV archive | `{ "scope", "ids", "include": [...], "anchor": bool }` | Binary zip/PDF stream + `X-Nosih-Bundle-Root` header |
| `POST /api/v1/admin/rebuild-cache` | Truncate Postgres and re-index from EVM genesis + IPFS | `{ "confirm": true }` | `{ "replayed_events", "state_root", "elapsed_ms" }` |
| `GET /api/v1/ws/events` | Real-time WebSocket stream pushing new indexed events & scans | `project_id` (optional filter) | JSON frames (`event_indexed`, `scan_progress`, `probe_update`) |

### 12.2 Smart Contract Suite Summary (Solidity + OpenZeppelin)

| Contract | Core Functions | Access / Security Guards | Emitted Events |
| :--- | :--- | :--- | :--- |
| `ProjectRegistry` | `registerProject`, `registerFork`, `setMaintainer`, `anchorRelease` | Creator/Maintainer/SuccessionManager role checks | `ProjectRegistered`, `ForkRegistered`, `ReleaseAnchored`, `MaintainerActivated` |
| `AttributionRegistry` | `publishSnapshot(projectId, root, cid)`, `cosign(line, sig)`, `contest` | Maintainer publishes; EIP-712 signer matches contributor | `AttributionPublished`, `AttributionCosigned`, `AttributionContested` |
| `ReuseClaims` | `submitClaim`, `acknowledge`, `dispute` | Scanner/anyone submits with CID; candidate maintainer replies | `ReuseDetected`, `ReuseAcknowledged`, `ReuseDisputed` |
| `AgreementManager` | `propose`, `accept(sig)`, `decline`, `declareIndependent`, `amend(sigs)`, `terminate` | Strict EIP-712 bilateral signatures; immutable `versions[n]` | `AgreementProposed`, `AgreementAccepted`, `AgreementDeclined`, `IndependenceDeclared`, `AgreementAmended`, `AgreementTerminated` |
| `RevenueVault` | `reportRevenue`, `payDirect`, `dispute`, `settle` | `ReentrancyGuard`; reverts `NoAcceptedAgreement` if unsigned | `RevenueReported`, `RevenueDisputed`, `DistributionExecuted` |
| `PayoutDistributor` | `loadRoot(root)`, `claim(amount, proof)` | OpenZeppelin `MerkleProof`, claimed bitmap, pull-only | `PayoutClaimed` |
| `SuccessionManager` | `registerPolicy`, `acceptRole`, `ping`, `setVacation`, `flagInactive`, `challenge`, `claimMaintainer` | On-chain silence check, vacation cap, ordered eligibility guard | `PolicyRegistered`, `HeartbeatPinged`, `VacationSet`, `InactivityFlagged`, `SuccessionChallenged`, `SuccessionCancelled`, `SuccessorClaimed` |
| `ExportAnchor` | `anchor(bundleRoot)` | Permissionless timestamp notary | `ExportGenerated` |

### 12.3 Formal Foundry Invariants & Threat-Mitigation Matrix

Every contract release must pass Foundry fuzz and invariant suites enforcing nine non-negotiable properties:
1. **Consent Gate Invariant:** `RevenueVault` never transfers non-zero funds without an `Active` bilateral agreement signed by the paying project's operator.
2. **Exact Conservation of Shares:** For every distribution, $\sum \text{contributorShares} + \text{maintainerRemainder} \equiv \lfloor \text{revenue} \times \text{bps} / 10{,}000 \rfloor$.
3. **Non-Inheritance of Consent:** A child fork (`NovaX-Sub`) never inherits `NovaX`'s revenue agreement.
4. **Challenge Window Lock:** `claimMaintainer` unconditionally reverts while `block.timestamp < flaggedAt + challengePeriod`.
5. **Strict Successor Eligibility:** Any address not designated, not explicitly accepting, or below minimum attribution reverts.
6. **Maintainer Veto:** A valid `ping()` by the active maintainer before window expiry unconditionally cancels pending succession.
7. **Immutable Agreement History:** `amend()` appends `versions[n+1]` and never mutates prior versions or past revenue events.
8. **Prospective-Only Termination:** Terminating an agreement never claws back settled distributions.
9. **Single-Claim Guarantee:** A contributor's Merkle leaf cannot be claimed twice (`AlreadyClaimed` revert).

| Threat Vector | Architectural Mitigation in Nosih |
| :--- | :--- |
| Fake lineage claim onto a famous project | `L0`–`L5` trust badges; GitHub App verification (`L3`); CodeTrace confirmation required for `L2` |
| Weaponized plagiarism accusations | Tiered evidence (`A`–`F`), deterministic `reproduce.sh`, 14-day right of reply, zero financial trigger |
| Boilerplate / third-party false positives | IDF rarity weighting (`>0.5%` down-weighted), 40-token minimum, third-party exclusion, 2nd-signal rule |
| Revenue under-reporting | Trustless on-chain payment mode + attested reporting mode with 7-day dispute window & auditor co-sign |
| Hostile governance takeover | Pre-registered accepting successors, multi-channel alerts, 14-day challenge window, maintainer ping veto |
| Repository deletion or Git force-push | On-chain commit/fingerprint Merkle roots, Software Heritage archival links, dual-pinned IPFS + `.nosihbundle` |
| Contributor identity spoofing | Wallet-to-GitHub OAuth + signed gist binding attestation; per-line EIP-712 contributor co-signatures |
| Reentrancy or poisoned payout wallet | OpenZeppelin `ReentrancyGuard`, checks-effects-interactions, and pull-based Merkle `claim()` |

### 12.4 Event Envelope Schema & 31 Canonical Event Types

Every state transition in Nosih is stored as a deterministic `nosih.event/1` envelope, enabling exact historical reconstruction (`graph(T) = fold(events ≤ T)`) and tamper-evident per-project hash chaining (`prevEvent`):

```json
{
  "schema": "nosih.event/1",
  "eventId": "evt_000147",
  "type": "AgreementAccepted",
  "projectId": "0x7a2f000000000000000000000000000000000c91",
  "subjectId": "0x91b4000000000000000000000000000000004e2a",
  "actor": { "wallet": "0x3C44CdDdB6a900fa2b585dd299e03d12FA4293BC", "github": "novax-ops" },
  "timestamp": { "blockTime": 1773481920, "isoUtc": "2026-03-14T09:52:00Z" },
  "chain": { "txHash": "0x2c71...8e10", "logIndex": 12, "block": 4812330, "confirmations": 12 },
  "artifact": { "cid": "bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi", "payloadHash": "0x77c0...91a2" },
  "prevEvent": "evt_000146",
  "source": "ON_CHAIN"
}
```

| Domain | Canonical Event Types (31 Total) | Primary Source |
| :--- | :--- | :--- |
| **Registry & Attribution (6)** | `ProjectRegistered`, `ReleaseAnchored`, `AttributionPublished`, `AttributionCosigned`, `AttributionContested`, `ForkRegistered` | On-chain |
| **Lineage & CodeTrace (4)** | `LineageVerified`, `ReuseDetected`, `ReuseAcknowledged`, `ReuseDisputed` | Attested / On-chain |
| **OpenFund Agreements (6)** | `AgreementProposed`, `AgreementAccepted`, `AgreementDeclined`, `AgreementAmended`, `AgreementTerminated`, `IndependenceDeclared` | On-chain (EIP-712) |
| **Revenue & Payouts (4)** | `RevenueReported`, `RevenueDisputed`, `DistributionExecuted`, `PayoutClaimed` | On-chain / Simulated |
| **Succession & Continuity (10)** | `PolicyRegistered`, `PolicyAmended`, `HeartbeatPinged`, `VacationSet`, `InactivityFlagged`, `SuccessionChallenged`, `SuccessionCancelled`, `SuccessorClaimed`, `MaintainerActivated`, `RepoAdminTransferred` | On-chain / GitHub App |
| **Export Notary (1)** | `ExportGenerated` | On-chain (`ExportAnchor`) |

### 12.5 Export Center Scope & Artifact Matrix

Every node, edge, lasso selection, view lens, or Time Machine slice supports self-contained export without trusting Nosih servers:

| Export Scope | Artifact / Package | Supported Formats | Verification Guarantee |
| :--- | :--- | :--- | :--- |
| **Whole Family** | Lineage Bundle | `.nosihbundle` (zip) | `manifest.json` SHA-256 + optional `ExportAnchor` + `nosih verify` |
| **Current Canvas View** | Family Graph Export | `PNG`, `SVG`, `PDF`, `JSON-LD`, `GraphML`, `GEXF`, `DOT`, `Mermaid` | Deterministic layout & `State Root` stamped in metadata footer |
| **Any Node / Edge Log** | Event Ledger | `NDJSON`, `CSV` | Full `nosih.event/1` envelope with `txHash` & `cid` |
| **Root / Fork Project** | Credit Report & Repo Files | `PDF`, `JSON`, `ATTRIBUTION.md`, `NOTICE`, `CycloneDX`, `SPDX`, `SVG Badge` | Includes own + inherited weights scaled by CodeTrace share |
| **Contributor (`N7`)** | Contributor Credit Certificate | `PDF` + `JSON` | Embeds signed EIP-712 attestation & on-chain Merkle proof |
| **Revenue Agreement (`N11`)** | Agreement Pack | `zip` (`PDF` + `JSON` + `signatures.json` + `verification.json`) | Offline EIP-712 signer recovery + full version redline history |
| **CodeTrace Finding (`N10`)** | Evidence Bundle & Reuse Report | `zip` (`finding.json`, `file-matches.csv`, `diffs/`, `reproduce.sh`, `bundle.sig`) + `PDF` | Deterministic scanner re-execution; explicit non-legal disclaimer |
| **Succession (`N13` / `N14`)** | Succession Plan / Handover Report | `PDF`, `JSON` | Includes silence proofs, rejected attacker reverts, handover tx |
| **Time Machine Slice / Diff** | Historical Snapshot / Diff Report | `PDF`, `JSON` | Recomputable `State Root` for `fold(events ≤ T)` |
| **Self-Host Kit** | Full Portable Stack | `docker-compose.yml`, ABIs, deployed addresses, indexer snapshot | Re-run complete Nosih UI against identical contracts independently |

### 12.6 Verification & Build Checklist Before Demo

1. **Zero-Fluff Visual Check:** Confirm both `Slate Graphite` (`#111315`) and `Archival Paper` (`#F7F6F2`) render crisp `1px` hairlines, tabular numbers, zero neon glow, and legible edge dash patterns.
2. **Paste `.env` Probe Check:** Paste `.env.generated` into the Connection Hub and verify `7/7` green/degraded live probes without restarting the Rust process.
3. **Golden Rule Enforcement Check:** Verify `NovaW` (Tier B, 62%) and `NovaV` (vendored) display zero financial obligations, and `NovaY` reverts with `NoAcceptedAgreement`.
4. **Foundry & CLI Check:** Run `forge test` (all 9 invariants green) and `nosih verify nova-family.nosihbundle` (all offline checks green).
