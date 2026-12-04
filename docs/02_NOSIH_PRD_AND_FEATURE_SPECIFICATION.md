# Nosih — Product Requirements Document (PRD) & Feature Specification

**Document ID:** `NOSIH-PRD-002`  
**Version:** `2.0.0` (Production-Grade Specification)  
**Product Name:** **Nosih** — *The Continuity Layer for Open-Source Software*  
**Problem Statement:** `PS-BLK-02` ("Unfinished Internet")  
**Target Stack:** Solidity (Foundry + OpenZeppelin), React + React Flow (+ `react-force-graph-3d`), wagmi/viem, Rust/Node Backend Services, Tree-sitter, GitHub App (Probot/Octokit), Dual-Pin IPFS, Rebuildable PostgreSQL Indexer Cache  
**Last Updated:** 2026-12-04  

---

## 1. Product Goals, Non-Goals & Success Metrics

### 1.1 Executive Thesis & Architectural Separation

Git copies code, but it does not copy credit, voluntary funding, or maintenance continuity. When an open-source project is forked, vendored, detached, or commercialized—or when its maintainer disappears—attribution fragments, downstream value fails to flow back voluntarily, and ecosystems stall. **Nosih** establishes a verifiable, consent-first continuity layer across the entire lifecycle of open-source software via four linked capabilities:

> **Detect lineage → Attribute credit → Fund by consent → Continue authority**

To guarantee fairness and prevent weaponized accusations or coerced payments, Nosih enforces a strict architectural separation across three information layers:

| Layer | Data Stored | Authorized Creators | Creates Financial / Legal Obligation? |
| :--- | :--- | :--- | :--- |
| **1. Evidence** | Recomputable technical facts: commit SHAs, file/token/AST/winnowing fingerprints, EIP-712 signatures, block timestamps, Software Heritage SWHIDs | Anyone running the deterministic open scanner or verifying on-chain logs | **No** |
| **2. Claims** | Assertions carrying an explicit trust badge (`L0`–`L5` or Tier `A`–`F`): *"Project X is a derivative of Nova"*, *"Alice authored 50% of v1.2.0"* | CodeTrace detectors, maintainers, contributors, community reporters | **No** |
| **3. Consent** | Cryptographically signed bilateral or unilateral commitments: voluntary revenue-sharing agreements, independence declarations, succession policies, successor acceptances | **Only** the explicitly named parties via EIP-712 typed-data signatures | **Yes — the sole mechanism that creates an obligation** |

**Golden Rule:** Automated code-reuse detection (`CodeTrace`) can produce *Evidence* and *Claims*, never *Obligations*. A downstream repository detected reusing Nova's code is displayed in the lineage graph with reproducible proof, but owes ₹0 unless its operator explicitly executes an EIP-712 voluntary agreement. Nosih operates strictly alongside—and never overrides—existing open-source licences (Apache-2.0, MIT, GPL, BSD, etc.).

### 1.2 Product Goals

| Goal ID | Strategic Goal | Concrete Product Realization | Priority |
| :--- | :--- | :--- | :--- |
| **PG-01** | **Unbreakable, Fork-Resilient Identity & Attribution** | Anchor immutable `projectId` hashes, release fingerprint Merkle roots, and co-signed Attribution Snapshots on-chain + IPFS so credit survives repo renames, force-pushes, detached clones, and deleted accounts. | P0 |
| **PG-02** | **Honest, Reproducible Code-Reuse Discovery** | Detect hidden copies, stripped-history forks, vendored folders, and renamed-identifier clones using 12 independent signals, rarity weighting, direction proofs, and a mandatory 14-day right of reply. | P0 |
| **PG-03** | **Strict Consent-Only Voluntary Funding** | Enable bilateral, versioned, prospective-only revenue-sharing agreements (`OpenFund`) with pull-based Merkle payouts while explicitly supporting signed Independence Declarations with zero financial obligation. | P0 |
| **PG-04** | **Deterministic, Non-Hostile Maintainer Succession** | Replace single-maintainer bus-factor risk with pre-signed succession policies, multi-signal liveness (heartbeat + GitHub + vacation mode), challenge windows, on-chain eligibility enforcement, and automated GitHub admin handover. | P0 |
| **PG-05** | **Verifiable Time-Travel & Zero-Lock-In Portability** | Derive every UI state purely via `graph(T) = fold(events <= T)`, allow offline cryptographic verification of exported `.nosihbundle` archives via `nosih verify`, and prove the Postgres cache is 100% rebuildable from chain + IPFS. | P0 |

### 1.3 Non-Goals ("Do Not Build" Boundaries)

Nosih enforces five hard scope boundaries. Any pull request, contract method, or UI copy violating these boundaries must be rejected during design review:

1. **No Custom Token:** Nosih must never launch, mint, or require a proprietary governance or utility token. Demo simulations use a clearly labelled mock ERC-20 (`tINR`); testnet and production deployments accept standard native gas assets (ETH) or established ERC-20 stablecoins/tokens.
2. **No Source Code On-Chain:** Raw source files, diffs, PDFs, or large JSON manifests are never written to smart contract storage. Smart contracts store only immutable identifiers, EIP-712 signer addresses, state machine enums, timestamps, IPFS CIDs, and 32-byte SHA-256 / Merkle roots.
3. **No Full DAO Governance:** Nosih is not a token-voting DAO or treasury governance protocol. Authority rests with the registered project maintainer and their explicitly designated, accepting successors (with an optional P2 contributor-weighted council fallback strictly for deadlocked succession).
4. **No Fake Real-World Revenue Oracle:** Nosih must never claim to automatically detect, scrape, or cryptographically prove off-chain fiat commercial revenue. Revenue enters only via (a) direct on-chain payment, (b) an attested operator report backed by an evidence CID and dispute window, or (c) a visibly badged `SIMULATED` demo flow.
5. **No Legal Rulings or Licence Enforcement:** CodeTrace and the Licence Information Panel output strictly technical evidence and informational compatibility notes (*"Compatible"*, *"Needs review"*, *"Missing notice"*). Nosih never issues DMCA takedowns, copyright infringement verdicts, or automated financial penalties.

### 1.4 Success Metrics & Verification Targets

| Category | Metric | Target / Acceptance Threshold | Measurement Method |
| :--- | :--- | :--- | :--- |
| **Core Integrity** | Foundry Smart Contract Invariant Coverage | 9/9 financial & succession invariants passing across ≥ 10,000 fuzz runs | `forge test --fuzz-runs 10000` |
| **Core Integrity** | Unauthorized Payout / Hostile Takeover Rate | `0%` (100% of unaccepted agreement payouts and ineligible succession claims revert) | Automated Foundry revert tests + demo attacker replay |
| **CodeTrace Quality** | Synthetic Mutation Detection Recall | ≥ 7/8 controlled mutations detected (exact copy, renamed vars, reformatted, reordered, 50% deleted, vendored, common ancestor) | Labelled Nova mutation benchmark corpus |
| **CodeTrace Quality** | False-Positive Rate on Unrelated Repos | `0%` (0 false positives across ≥ 20 unrelated public repositories, all scored Tier `F: Cleared`) | Automated evaluation suite |
| **Portability** | Offline Export Verification Pass Rate | `100%` of `.nosihbundle` archives verify cleanly via `nosih verify` without Nosih servers | CLI exit code `0` in air-gapped test container |
| **Performance** | Rebuildable Cache Recovery SLO | Full Postgres indexer rebuild from genesis block + IPFS completes in `< 30s` for demo dataset (`< 5m` per 100k events) | Live wipe-and-rebuild benchmark |
| **Demo Readiness** | End-to-End 6-Minute Narrative Completion | All 10 beats (Register → Fork → CodeTrace Scan → Consent/Indep → ₹10L Split → Succession → 2nd Split → Time Machine → Export Verify) execute with 0 manual DB edits | Rehearsed E2E Cypress/Playwright + Anvil run |

---

## 2. Personas & Role-Based Access Control (RBAC)

### 2.1 User Personas

| Persona | Profile & Primary Motivation | Key Workflows in Nosih | Primary Auth / Identity |
| :--- | :--- | :--- | :--- |
| **1. Creator** | Original author who initiates an open-source project (e.g., **Alice** creating Nova). Wants permanent genesis attribution that survives forks and renames. | Register project (`C1`), anchor genesis release (`D1`), publish initial Attribution Snapshot (`C5`), establish initial Succession Policy (`F1`). | Wallet (EIP-712) + Bound GitHub Handle (`I2`) |
| **2. Maintainer** | Active steward holding on-chain governance authority for a project (initially Creator, later Successor). Wants sustainable funding and safe continuity without hostile takeover risk. | Publish releases & snapshots, co-sign lineage, propose/amend/terminate agreements (`E1–E4`), ping heartbeat (`F3`), set vacation (`F5`), amend succession policy (`F1`). | Active `maintainer` address on `ProjectRegistry` |
| **3. Designated Successor** | Trusted core contributor named in an ordered succession list or council (e.g., **Dev A**, **Dev B**). Wants clear eligibility criteria and an auditable handover path if the maintainer vanishes. | Sign successor acceptance (`F2`), monitor silence countdown (`F12`), execute `claimMaintainer` after challenge window (`F9`), receive GitHub admin handover (`F10`). | Wallet + Bound GitHub Handle + Accepted Role |
| **4. Contributor** | Code or non-code author (commits, PR reviews, docs, design, triage, security) credited in an Attribution Snapshot. Wants tamper-proof credit and reliable pull-based payouts. | Co-sign attribution lines (`C5`), contest missing/unfair weights, submit evidence notary items (`C7`), claim Merkle payouts (`E8`), download Credit Certificates (`G`). | Wallet + Bound GitHub Handle |
| **5. Descendant Operator** | Maintainer or commercial operator of a fork, derivative, or vendored project (e.g., **NovaX Operator** funding 10%, **NovaY Operator** independent, **NovaW Operator** detected). Wants clear, voluntary terms with no surprise liabilities. | Register fork (`C1`), reply to CodeTrace findings within 14 days (`D6`), accept/decline agreements or sign Independence Declaration (`E2`), report/pay revenue (`E6`), run local `nosih scan` (`D7`). | Wallet + Repo Admin GitHub OAuth |
| **6. Auditor / Viewer** | Downstream enterprise consumer, open-source researcher, grant committee, or hackathon judge. Wants zero-trust verification without relying on Nosih's backend. | Explore 2D/3D graph (`A1–A7`), scrub Time Machine & verify state roots (`B1–B7`), inspect side-by-side CodeTrace diffs (`D5`), trigger permissionless `flagInactive` (`F6`), export & offline-verify `.nosihbundle` (`G`). | Read-only (no wallet required); any wallet for `flagInactive` or `ExportAnchor` |
| **7. Demo Persona Switcher** | Presenter / Evaluator operating in local Anvil or testnet demo mode. Needs instant, zero-friction role switching across the entire narrative without MetaMask account juggling. | One-click toggle between 6 prefunded demo accounts (**Alice**, **Dev A**, **Dev B**, **NovaX Operator**, **NovaY Operator**, **Attacker**) paired with Demo Clock fast-forward (`I4`, `I6`). | Local prefunded Anvil signers (badged `DEMO`) |

### 2.2 Role-Based Access Control (RBAC) Permission Matrix

| Capability / On-Chain Action | Creator / Maintainer | Designated Successor | Contributor | Descendant Operator | Auditor / Viewer | Enforcement Mechanism |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| View graph, panels, logs, diffs, Time Machine, exports | Allow | Allow | Allow | Allow | Allow | Public read API + IPFS + RPC |
| Run CodeTrace URL scan (`D2`) / verify proofs (`C3`) | Allow | Allow | Allow | Allow | Allow | Public rate-limited endpoint + client verifier |
| Register root project (`ProjectRegistry.registerProject`) | Allow | Allow | Allow | Allow | Allow | Any wallet becomes Creator & initial Maintainer |
| Anchor release & publish Attribution Snapshot (`C5`) | **Allow** | Deny | Deny | Own repo only | Deny | `onlyMaintainer(projectId)` modifier |
| Co-sign / Contest own attribution line (`C5`) | Allow (if listed) | Allow (if listed) | **Allow** | Deny | Deny | EIP-712 signer must match contributor wallet |
| Reply to CodeTrace finding (Acknowledge / Dispute) (`D6`) | Co-sign only | Deny | Deny | **Allow** | Deny | Verified candidate repo owner / wallet |
| Propose voluntary Revenue Agreement (`E1`) | **Allow** | Deny | Deny | **Allow** | Deny | Either party may draft; requires bilateral EIP-712 |
| Accept / Decline / Declare Independent (`E2`) | Counter-sign | Deny | Deny | **Allow** | Deny | Child operator EIP-712 signature strictly required |
| Amend / Terminate Revenue Agreement (`E3`, `E4`) | **Allow** (bilateral / notice) | Deny | Deny | **Allow** (bilateral / notice) | Deny | Amend: both sigs; Terminate: either party + notice |
| Report / Pay commercial revenue (`E6`) | Dispute only | Deny | Deny | **Allow** | Deny | `onlyChildOperator` (or direct ERC-20 transfer) |
| Claim Merkle payout (`E8`) | Allow (if listed) | Allow (if listed) | **Allow** | Deny | Deny | Valid Merkle proof + unclaimed bitmap check |
| Register / Amend Succession Policy (`F1`) | **Allow** | Deny | Deny | Own repo only | Deny | `onlyMaintainer(projectId)` + EIP-712 |
| Accept Successor Role (`F2`) | Deny | **Allow** | Deny | Deny | Deny | Caller must be listed in active policy's successors |
| Send Heartbeat `ping()` / Set Vacation (`F3`, `F5`) | **Allow** | Deny | Deny | Own repo only | Deny | `onlyMaintainer(projectId)` |
| Flag Inactivity (`F6`) | Allow | Allow | Allow | Allow | **Allow** | Permissionless; reverts if `silence < threshold` or on vacation |
| Challenge Succession (`F7`) | **Allow** (`ping` cancels) | Allow | **Allow** | Deny | Deny | Maintainer `ping` auto-cancels; contributor dispute with evidence |
| Claim Maintainer Role (`F9`) | Deny | **Allow** (in order) | Deny | Deny | Deny | Reverts for Attacker / ineligible / pre-window |

---

## 3. Functional Requirements & User Stories (Modules A–I)

### Module A: Project Universe (Explore)

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **A1** | Interactive 2D/3D Family Graph | P0 | React Flow 2D default canvas + `react-force-graph-3d` toggle |
| **A2** | Expandable Nodes & Progressive Disclosure | P0 | Animated neighbour unfold with `+n` collapsed badges |
| **A3** | Universal Node & Edge Detail Panels | P0 | 9-tab contextual inspector + full-screen deep view |
| **A4** | Five Analytical Graph Views | P0 | Lineage, Contributors, Economics, Governance, Evidence lenses |
| **A5** | Smart Multi-Facet Filters | P0 | Filtered sub-graph across 6 dimensions |
| **A6** | Global Command Search (`Ctrl/Cmd-K`) | P1 | Instant jump to project, person, agreement, CID, tx, or SHA |
| **A7** | Side-by-Side Compare Mode (`Shift+Click`) | P1 | Dual-node overlap, shared contributors, divergence panel |
| **A8** | Graph Layout Engine | P1 | Radial lineage, Left-to-Right generations, Force-Directed |
| **A9** | Persistent Legend & Trust Badges | P0 | Always-visible colour/edge key + `L0–L5` & provenance badges |
| **A10** | Shareable State Permalinks | P1 | URL-encoded view, filters, selected node, and timestamp `at` |

#### User Stories & Acceptance Criteria (Module A)

**US-A1 (Interactive 2D/3D Family Graph & Expandable Nodes — A1, A2, A8)**  
*As an Auditor or Maintainer, I want to navigate an interactive family graph in 2D or 3D and progressively expand collapsed nodes so that I can inspect complex multi-generation open-source ecosystems without visual clutter.*

```gherkin
Feature: Interactive Project Universe Graph
  Scenario: Render event-derived 2D family graph with collapsed neighbour counts
    Given the Nosih indexer has processed events for root project "Nova" and 4 descendants
    When the user opens the Project Universe view
    Then the canvas renders in React Flow 2D mode by default within 500ms
    And every node displays its catalogued shape, colour, and a "+n" badge for collapsed neighbours
    When the user double-clicks node "NovaX"
    Then its connected neighbours unfold smoothly with animation and the "+n" badge clears

  Scenario: Toggle 3D mode and switch layout algorithms
    Given the user is viewing the 2D graph
    When the user clicks the "3D View" toggle
    Then the graph re-renders using react-force-graph-3d preserving the active filters and selected node
    When the user switches layout mode between "Radial Lineage", "Left-to-Right Generations", and "Force-Directed"
    Then node positions recompute deterministically without losing selection or Time Machine timestamp
```

**US-A2 (Five Graph Views, Smart Filters & Persistent Legend — A4, A5, A9)**  
*As an Analyst, I want to switch between five specialized graph lenses and filter by trust level, agreement status, or evidence tier so that I can isolate funding flows, governance risk, or CodeTrace findings.*

```gherkin
Feature: Graph Views, Filters, and Trust Badges
  Scenario: Switch among the five graph views
    Given the Nova family graph is loaded
    When the user selects "Economics" from the View Switcher
    Then active "funds" edges animate directional green flow markers with percentage labels (e.g., "10%")
    And "independent" edges render as dashed grey with zero flow animation
    When the user switches to "Evidence"
    Then CodeTrace nodes (N3, N4, N5, N10) and tier-coded edges (A–C) are highlighted while unrelated nodes dim

  Scenario: Apply multi-facet filters and verify persistent legend
    Given the persistent Legend is visible displaying node colours, edge styles, L0–L5 trust levels, and On-chain/Attested/Simulated badges
    When the user filters by Trust Level >= "L2" and Evidence Tier in ["A", "B"]
    Then Tier D ("Possible") nodes remain hidden unless "Show weak evidence" is explicitly enabled
    And every visible node and edge retains its exact provenance badge (On-chain, Attested, or Simulated)
```

**US-A3 (Global Search, Compare Mode & Permalinks — A3, A6, A7, A10)**  
*As a Researcher, I want to jump to any entity by ID/CID/SHA, compare two nodes side by side, and share an exact URL permalink so that others see the identical graph state.*

```gherkin
Feature: Global Search, Compare Mode, and Permalinks
  Scenario: Search by commit SHA, CID, or GitHub handle
    When the user presses "Ctrl+K" (or "Cmd+K") and types "e4b1" or "bafy" or "@alice"
    Then matching projects, contributors, agreements, documents, and transactions appear within 200ms
    When the user selects a result
    Then the graph centres on that node and opens its Universal Detail Panel (A3)

  Scenario: Compare two nodes and copy state permalink
    When the user holds Shift and clicks "NovaX" and "NovaW"
    Then the Compare View opens showing shared ancestry, shared contributors, weighted code overlap, and divergence
    When the user clicks "Copy Permalink"
    Then the clipboard receives a URL encoding view, active filters, selected node IDs, and Time Machine timestamp
    And opening that URL in a new browser session restores the exact identical state
```

---

### Module B: Time Machine / History Rail

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **B1** | Vertical Event Timeline | P0 | Day-grouped, colour-coded, icon-badged event rail |
| **B2** | Deterministic Time Rewind | P0 | Pure state projection `graph(T) = fold(events <= T)` |
| **B3** | Animated Event Playback | P0 | Sequential event animation with speed (0.5x–4x) & pause |
| **B4** | Before-vs-After Date Diff | P1 | Visual delta (Green added, Amber changed, Red terminated) |
| **B5** | Single-Event Inspector | P0 | Full event envelope, decoded tx, CID, & live verify button |
| **B6** | Named Timeline Milestones | P2 | Pinned story markers (e.g., *"Succession Activated"*) |
| **B7** | Cryptographic State Root Proof | P1 | Deterministic Keccak-256 / SHA-256 hash of folded graph at `T` |

#### State Folding Specification
For any target timestamp $T$, the Time Machine computes the exact ecosystem state as a pure deterministic reduction over the immutable event log:
$$\text{graph}(T) = \text{fold}\big(\mathcal{E}_{\le T},\; G_0\big), \quad \text{where } \mathcal{E}_{\le T} = \{e \in \mathcal{E} \mid e.\text{timestamp} \le T\}$$
The resulting canonical JSON serialization of nodes and edges at $T$ is hashed to produce `stateRoot(T) = sha256(canonicalJson(graph(T)))`, enabling any independent client to recompute and confirm the exact historical rendering.

#### User Stories & Acceptance Criteria (Module B)

**US-B1 (Timeline, Rewind, Playback & Historical Panel Rules — B1, B2, B3)**  
*As a Presenter or Auditor, I want to scrub backward in time or replay events chronologically so that I can demonstrate how forks, agreements, payouts, and succession evolved without altering past truth.*

```gherkin
Feature: Time Machine Rewind and Playback
  Scenario: Rewind graph to a historical timestamp T
    Given events exist between 2026-03-01 and 2026-06-15
    When the user drags the Time Machine slider to "2026-03-20"
    Then the graph recomputes as fold(events <= 2026-03-20)
    And nodes and edges created after 2026-03-20 fade out cleanly
    And a persistent banner displays "Viewing Nova as it was on 2026-03-20" with a "Return to Present" button

  Scenario: Historical detail panel integrity in Time Machine mode
    Given Time Machine is active at "2026-03-20"
    When the user clicks node "Nova"
    Then fields created after 2026-03-20 display "Not yet created" rather than vanishing silently
    And the node Log tab truncates at 2026-03-20 with a faded "Later events hidden" divider
    And clicking "Verify" proves the historical state strictly from events up to that block

  Scenario: Automated event playback
    When the user clicks "Play" on the History Rail at 2x speed
    Then each event animates sequentially (new nodes pop in, edges draw, revenue flows pulse)
    And pressing Spacebar or clicking "Pause" halts playback immediately on the current event
```

**US-B2 (Before-vs-After Diff, Event Inspector, Milestones & State Root — B4, B5, B6, B7)**  
*As an Auditor, I want to compare two historical dates, inspect individual event proofs, and verify the state root hash so that I can audit governance transitions between any two points in time.*

```gherkin
Feature: Time Machine Diff and Cryptographic State Verification
  Scenario: Compare two dates in Before-vs-After mode
    When the user selects Date A = "2026-03-10" and Date B = "2026-05-01"
    Then newly added nodes glow green, modified edges glow amber, and terminated agreements glow red
    And a structured summary panel lists every governance and economic decision between Date A and Date B

  Scenario: Inspect event and verify cryptographic state root
    When the user clicks event "evt_000147" (AgreementAccepted) in the History Rail
    Then the Event Inspector displays timestamp (UTC & IST), actor, txHash, block number, confirmations, CID, payloadHash, and prevEvent
    And the Time Machine header displays stateRoot(T) with a "Recompute Proof" button that validates locally against the event log
```

---

### Module C: Lineage Vault (Blockchain & IPFS)

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **C1** | Project Registry Contract | P0 | Immutable `projectId`, parent links, roles, release anchors |
| **C2** | Dual-Pin IPFS Document Storage | P0 | Content-addressed storage across 2 independent pin providers |
| **C3** | Client-Side EIP-712 & Hash Verification | P0 | Independent IPFS fetch + SHA-256 + `ecrecover` check |
| **C4** | Immutable Version History (`versions[n]`) | P0 | Append-only amendment chain with zero overwrites |
| **C5** | Co-Signed Attribution Snapshots | P0 | Release-bound Merkle roots, co-sigs, inherited credit chain |
| **C6** | On-Chain Event Explorer | P0 | Human-readable ledger with confirmations & explorer links |
| **C7** | Permissionless Evidence Notary | P2 | Timestamped on-chain anchor for supporting evidence files |

#### Core Formulas & Schemas (Module C)
- **Immutable Project Identity:** `projectId = keccak256(creatorWallet, genesisCommitSHA, genesisFingerprintRoot, nonce)`. Repository URLs, display names, and maintainers are mutable event-sourced attributes; `projectId` never changes.
- **Assisted Attribution Weight Proposal (Human-Finalized):**
  $$\text{suggestedWeight}_c = 0.50 \cdot \text{survivingLines}_c + 0.20 \cdot \text{commitsWeighted}_c + 0.20 \cdot \text{reviews}_c + 0.10 \cdot \text{nonCode}_c$$
  *(Each term normalized to a share of total; weights are stored in basis points summing to `10,000`.)*
- **Recursive Credit Inheritance:** For project $P$, own contributors are listed first; for every parent edge with trust level $\ge L1$, parent contributors are inherited scaled by the CodeTrace traced-code share, recursing upward by multiplying shares per generation.
- **Canonical Event Envelope (`nosih.event/1`):** Every event carries `eventId`, `type`, `projectId`, `subjectId`, `actor`, `timestamp`, `txHash`, `logIndex`, `block`, `cid`, `payloadHash`, `prevEvent` (per-project hash chain), `confirmations`, `source` (`On-chain` | `Attested` | `Simulated`), and `schema`.
- **Supported Event Types (31):** `ProjectRegistered`, `ReleaseAnchored`, `AttributionPublished`, `AttributionCosigned`, `AttributionContested`, `ForkRegistered`, `LineageVerified`, `ReuseDetected`, `ReuseAcknowledged`, `ReuseDisputed`, `AgreementProposed`, `AgreementAccepted`, `AgreementDeclined`, `AgreementAmended`, `AgreementTerminated`, `IndependenceDeclared`, `RevenueReported`, `RevenueDisputed`, `DistributionExecuted`, `PayoutClaimed`, `PolicyRegistered`, `PolicyAmended`, `HeartbeatPinged`, `VacationSet`, `InactivityFlagged`, `SuccessionChallenged`, `SuccessionCancelled`, `SuccessorClaimed`, `MaintainerActivated`, `RepoAdminTransferred`, `ExportGenerated`.

#### User Stories & Acceptance Criteria (Module C)

**US-C1 (Project Registration, Dual-Pin IPFS & Immutable Versioning — C1, C2, C4)**  
*As a Creator, I want my project identity, documents, and amendments anchored on-chain and dual-pinned on IPFS so that repository deletions, renames, or server outages cannot erase project history.*

```gherkin
Feature: Project Registration and Dual-Pin IPFS Storage
  Scenario: Register root project and anchor genesis release
    Given Alice connects her wallet and binds her GitHub handle
    When Alice submits project "Nova" with genesis commit SHA "e4b1...9d0" and fingerprint root "0xd4e8..."
    Then ProjectRegistry computes deterministic projectId = keccak256(alice, commitSHA, fpRoot, nonce)
    And the manifest JSON is pinned to both primary and backup IPFS pin services
    And a "ProjectRegistered" event is emitted with block timestamp, txHash, and IPFS CID

  Scenario: Immutable amendment versioning
    Given Agreement v1 is stored at versions[1] with CID "bafy...v1"
    When both parties sign Amendment v2
    Then the contract appends versions[2] with CID "bafy...v2"
    And versions[1] remains permanently readable, unmodified, and verifiable
```

**US-C2 (Independent Verification, Co-Signed Attribution & Contests — C3, C5, C6, C7)**  
*As a Contributor or Auditor, I want to co-sign or contest attribution snapshots and independently verify any document's hash and signatures without trusting Nosih's backend.*

```gherkin
Feature: Attribution Co-Signing and Zero-Trust Verification
  Scenario: Publish attribution snapshot, co-sign, and handle unresolved contest
    Given Alice publishes Attribution Snapshot v1 (Alice 5000 bps, Dev A 3000 bps, Dev B 2000 bps)
    When Dev A signs their line with an EIP-712 signature
    Then Dev A's row updates from "Claimed by maintainer" to "Co-signed ✓"
    When an unlisted contributor files an AttributionContested claim with evidence
    Then both the claim and maintainer's accept/reject response are permanently logged
    And if unresolved after 30 days, the credit view visibly badges the snapshot "Contested"

  Scenario: Client-side cryptographic verification of any document
    When an Auditor clicks "Verify" on any Agreement, Policy, or Snapshot
    Then the client fetches the raw bytes from IPFS by CID, computes SHA-256 locally, compares it to the on-chain payloadHash via public RPC, and recovers all EIP-712 signers
    And displays green checkmarks for each verified step or a red tamper alert if any check fails
```

---

### Module D: CodeTrace Engine (Code-Reuse Detection)

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **D1** | Reference Fingerprinting (Stage 0) | P0 | `nosih.fingerprint/1` manifest JSON + on-chain Merkle root |
| **D2** | On-Demand Scan by Repository URL | P0 | Live Tier `A`–`F` finding + evidence bundle in seconds |
| **D3** | Continuous Watch & Release Webhooks | P1 | Nightly discovery + rescan on descendant release tags |
| **D4** | Multi-Source Discovery Pipeline | P1 | Candidates from 8 sources (GitHub, SWH, registries, etc.) |
| **D5** | Interactive Evidence Viewer & Diff | P0 | File/function match tables + side-by-side renamed-var diff |
| **D6** | 14-Day Right of Reply & Lifecycle | P0 | Candidate notification, Acknowledge/Dispute/Unanswered states |
| **D7** | Local Privacy-Preserving CLI (`nosih scan`) | P1 | Local hashing; uploads hashes only + signed self-declaration |
| **D8** | Reuse Badge & GitHub App PR Comment | P1 | Automated lineage status comment on PRs/repos |
| **D9** | Informational Licence Check Panel | P1 | Non-legal compatibility note (*Compatible / Needs review / Missing notice*) |
| **D10** | Dependency & SBOM Import | P1 | CycloneDX/SPDX/lockfile parser adding Package Consumer nodes |
| **D11** | Fork Divergence Analysis | P1 | Added / removed / unchanged code chart across releases |

#### Technical Detection Specification (Module D)
- **9 Reuse Patterns Covered (`R1`–`R9`):** `R1` Normal fork, `R2` Detached/re-pushed fork, `R3` `git clone` + push to new repo, `R4` History-stripped file copy, `R5` Vendored folder (`vendor/`, `third_party/`), `R6` Partial file/function reuse, `R7` Renamed variables / reformatted / comments stripped, `R8` Package dependency, `R9` Cross-language port (low-confidence semantic only, never auto-published).
- **12 Independent Signals (`S1`–`S12`):** `S1` Fork graph, `S2` Shared commit SHAs ($w=0.99$), `S3` Exact normalized file SHA-256 ($w=0.80$), `S4` Normalized token hash, `S5` Winnowing k-gram fingerprints ($k=12, w=10$; guarantees any shared stretch $\ge k+w-1 = 21$ tokens matches; $w=0.70$), `S6` Tree-sitter AST structural hash with identifiers erased ($w=0.60$), `S7` Function-level AST/token hash, `S8` Semantic embedding ($w=0.15$, never used alone), `S9` Dependency manifests & SBOMs ($w=0.80$), `S10` Textual markers / copyright / error codes ($w=0.50$), `S11` Package tarball / container layer digests, `S12` Commit author metadata. *(Hackathon P0 builds S2, S3, S4, S5, S6 [TS/JS], S9, S10.)*
- **Noisy-OR Confidence & Containment:**
  $$\text{Confidence} = 1 - \prod_{i} (1 - w_i \cdot s_i), \quad \text{WC} = \text{rarity-weighted share of parent in candidate}, \quad \text{RC} = \text{share of candidate from parent}$$
- **Evidence Tiers (`A`–`F`):**
  - **Tier A (Proven):** Shared non-trivial commit SHA OR $\ge 10$ identical files with earlier parent anchor → Solid purple edge, auto-added.
  - **Tier B (Strong):** $\text{WC} \ge 40\%$ AND $\ge 3$ independent signals → Solid edge, added after reply window.
  - **Tier C (Probable):** $\text{WC} \in [15\%, 40\%)$ → Dashed edge, labelled "Probable".
  - **Tier D (Possible):** $\text{WC} \in [3\%, 15\%)$ → Dotted, hidden by default unless "show weak evidence" toggled.
  - **Tier E (Dependency):** S9/S11 only → Thin grey arrow "uses as package".
  - **Tier F (Cleared):** $< 3\%$ OR common third-party ancestor proven → Not added to graph, logged as cleared.
- **False-Positive Controls:** Inverse-document-frequency rarity down-weighting for fingerprints appearing in $> 0.5\%$ of indexed repos; third-party vendored files excluded from parent credit; generated code excluded; minimum threshold of `40 tokens` or `8 lines`; functions `< 30 lines` require a second independent signal.
- **Direction Resolution Order (Never Guesses):** (1) Shared commit ancestry → (2) Earlier on-chain anchored manifest block timestamp (never forgeable git commit dates) → (3) Earliest Software Heritage first-seen date → (4) Otherwise labelled **"Relationship: unordered"** with dotted `similar-to` edge.

#### User Stories & Acceptance Criteria (Module D)

**US-D1 (Reference Fingerprinting & Scan by URL — D1, D2, D5)**  
*As a Maintainer or Auditor, I want to paste any public repository URL into CodeTrace and receive a deterministic, inspectable evidence bundle so that detached or renamed copies are surfaced with verifiable proof.*

```gherkin
Feature: CodeTrace Fingerprinting and Live URL Scan
  Scenario: Detect detached, renamed derivative (NovaW) and clear unrelated control repo
    Given "Nova" v1.2.0 has an on-chain anchored Fingerprint Manifest (Stage 0)
    When the user pastes the URL of "NovaW" (history stripped, variables renamed) and clicks "Scan"
    Then CodeTrace executes Stages 2–5 deterministically and returns a Tier B finding (e.g., WC 62%, 41 identical files, 118 renamed-function matches)
    And a new dashed orange node "NovaW" appears in the graph with a "Notified" badge
    And clicking "NovaW" opens the Evidence Viewer with file-match CSV, side-by-side diff highlighting renamed identifiers, direction timeline, and a copyable "reproduce.sh" command
    When the user scans an unrelated control repository
    Then CodeTrace returns Tier F ("Cleared") with 0 graph nodes added
```

**US-D2 (14-Day Right of Reply, Local Privacy CLI & Informational Licence Check — D6, D7, D9, D10, D11)**  
*As a Descendant Operator, I want a fair 14-day right of reply, a privacy-preserving local CLI scanner for private repos, and non-accusatory licence context so that technical findings never become unfair public accusations.*

```gherkin
Feature: Right of Reply, Privacy-Preserving CLI, and Informational Context
  Scenario: Candidate exercises 14-day right of reply
    Given a Tier B finding is generated for "NovaW"
    When the notification is dispatched to NovaW's maintainer
    Then a 14-day countdown timer starts on the finding
    And the maintainer can click "Acknowledge" (upgrades lineage trust to L4), "Dispute with evidence" (logs counter-evidence without deleting original evidence), or leave unanswered (labels "Unanswered" after 14 days)
    And in all states, zero financial obligations are created

  Scenario: Privacy-preserving local CLI scan
    When a private repo operator runs "nosih scan --parent nova" locally
    Then the CLI computes S3–S7 hashes locally and transmits only cryptographic hashes and a signed self-declaration (0 bytes of source code uploaded)

  Scenario: Informational licence panel disclaimer
    When a user views the Licence Check tab on any Detected Derivative
    Then it displays parent licence, candidate licence, and status ("Compatible", "Needs review", or "Missing notice")
    And prominently renders the disclaimer: "Technical evidence and informational context only — not a legal ruling."
```

---

### Module E: OpenFund (Voluntary Revenue Agreements)

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **E1** | Voluntary Agreement Builder Wizard | P0 | Plain-language PDF + structured JSON draft |
| **E2** | Explicit Accept / Decline / Independent Flow | P0 | Bilateral EIP-712 Active state OR signed Independence |
| **E3** | Prospective Bilateral Amendments | P1 | Append-only Version `N+1` affecting future revenue only |
| **E4** | Prospective Termination with Notice | P1 | `Terminated` state with zero clawback |
| **E5** | Per-Project Revenue Vault Contract | P0 | Escrow & deterministic split execution |
| **E6** | Three Revenue Entry Modes | P0 | Direct on-chain, Attested + dispute window, or `SIMULATED` |
| **E7** | Attribution-Driven Merkle Split | P0 | Contributor shares loaded into `PayoutDistributor` |
| **E8** | Pull-Based Contributor Claims | P0 | `ReentrancyGuard`-protected `claim(proof)` transactions |
| **E9** | ₹10,00,000 Demo Revenue Simulator | P0 | `tINR` mock flow with mandatory `SIMULATED` badges |
| **E10** | Ecosystem Funding Dashboard | P1 | Aggregate totals by project, agreement, & contributor |
| **E11** | Fair-by-Design Financial Safeguards | P0 | Caps, terms, no sub-fork inheritance, no clawback |

#### Deterministic Revenue Split Specification (NovaX Reference Flow)
1. **Entry:** NovaX operator reports or pays $\text{Revenue} = ₹10,00,000$ (or `1,000,000 tINR`). If attested, a configurable dispute window (e.g., 7 days) opens before settlement.
2. **Consent Gate:** `RevenueVault` queries `AgreementManager` for an `Active` agreement signed by NovaX. If none exists (e.g., **NovaY**), the transaction **reverts** with `NoAcceptedAgreement` and ₹0 moves.
3. **Share Calculation:** With agreed rate $r = 1,000\text{ bps}$ ($10\%$):
   $$\text{ParentShare} = \left\lfloor \frac{\text{Revenue} \times r}{10,000} \right\rfloor = ₹1,00,000, \quad \text{RetainedByChild} = \text{Revenue} - \text{ParentShare} = ₹9,00,000$$
4. **Contributor Distribution:** `ParentShare` transfers to Nova's `PayoutDistributor` loaded with the active Attribution Snapshot Merkle root: Alice `5,000 bps` (₹50,000), Dev A `3,000 bps` (₹30,000), Dev B `2,000 bps` (₹20,000). Any integer-division remainder (in wei) routes deterministically to the current maintainer address.
5. **Pull Claims:** Each contributor calls `claim(amount, proof)` independently; a reverting recipient wallet can never block other contributors.

#### User Stories & Acceptance Criteria (Module E)

**US-E1 (Bilateral Agreement Consent, Independence & Safeguards — E1, E2, E3, E4, E11)**  
*As a Descendant Operator, I want complete control to accept, decline, amend, terminate, or declare independence from revenue sharing so that I can support upstream maintainers voluntarily without risking hidden liabilities or sub-fork inheritance.*

```gherkin
Feature: Voluntary Revenue Agreements and Independence Declarations
  Scenario: Bilateral agreement activation via EIP-712
    Given Alice drafts a 10% (1000 bps) revenue agreement for NovaX specifying eligible revenue, cap, term, and notice period
    When NovaX Operator reviews the generated PDF and JSON and signs the EIP-712 digest
    Then AgreementManager transitions the agreement to "Active" (v1) and emits "AgreementAccepted"
    And the Nova -> NovaX edge displays an animated green "funds (10%)" overlay

  Scenario: Independent project cannot be charged
    Given NovaY Operator signs an Independence Declaration ("Operates under licence only")
    When a simulated ₹5,00,000 revenue event is triggered for NovaY
    Then RevenueVault reverts with "NoAcceptedAgreement"
    And ₹0 is distributed, while the UI displays "No executable agreement — ₹0 distributed"

  Scenario: Sub-fork does not inherit parent's agreement
    Given NovaX has an Active 10% agreement with Nova
    When NovaX-Pro is registered as a fork of NovaX
    Then NovaX-Pro starts with zero active agreements and zero financial obligation until it signs its own
```

**US-E2 (Revenue Vault Execution, Merkle Pull Claims & Honest Simulation — E5, E6, E7, E8, E9, E10)**  
*As a Contributor, I want revenue splits to follow the verified Attribution Snapshot and let me pull my share safely, while clearly distinguishing simulated demo flows from real on-chain payments.*

```gherkin
Feature: Revenue Distribution and Pull-Based Claims
  Scenario: Simulated ₹10,00,000 revenue event on NovaX
    Given NovaX has an Active 10% agreement with Nova and Nova's snapshot is Alice 50%, Dev A 30%, Dev B 20%
    When the presenter clicks "Trigger commercial revenue event (₹10,00,000)" using mock token tINR
    Then every screen and event row displays a prominent "SIMULATED" badge and a "Production Path" explanation panel
    And RevenueVault routes ₹1,00,000 to PayoutDistributor (retaining ₹9,00,000 for NovaX)
    And Alice, Dev A, and Dev B can independently claim ₹50,000, ₹30,000, and ₹20,000 via Merkle proofs
    And a second claim attempt by Alice reverts with "AlreadyClaimed"
```

---

### Module F: Succession Control

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **F1** | Succession Policy Builder Wizard | P0 | Maintainer-signed policy JSON + PDF (IPFS + hash) |
| **F2** | Explicit Successor Acceptance | P0 | Per-successor EIP-712 acceptance signature on-chain |
| **F3** | One-Click Heartbeat (`ping()`) | P0 | Signed liveness transaction resetting silence clock |
| **F4** | GitHub Activity Attestation | P1 | App-signed merged PR / release / commit proof of life |
| **F5** | Bounded Vacation Mode | P1 | Signed pause up to policy max (e.g., 60d), non-chainable |
| **F6** | Permissionless Inactivity Flag (`flagInactive`) | P0 | On-chain silence verification initiating succession |
| **F7** | Challenge Window & Cancellation | P0 | Multi-channel alert + instant cancel on `ping()` or dispute |
| **F8** | On-Chain Eligibility Verifier | P0 | Deterministic check (designated, accepted, bound ID, min bps) |
| **F9** | Successor Claim & Activation (`claimMaintainer`) | P0 | Atomic on-chain `maintainer` role transfer |
| **F10** | Automated GitHub App Admin Handover | P1 | Repo admin transfer + `RepoAdminTransferred` attestation |
| **F11** | Contributor-Weighted Council Fallback | P2 | M-of-N / weighted vote if all ordered successors fail |
| **F12** | Continuity Health Dashboard | P0 | Active maintainers, successors, countdowns, health meters |
| **F13** | Succession Sandbox Simulator | P1 | *"What if maintainer vanishes today?"* dry-run projection |

#### Succession State Machine & Transition Guards

| From State → To State | Trigger | Authorized Caller | On-Chain Guard / Invariant |
| :--- | :--- | :--- | :--- |
| `Active` → `Flagged` | `flagInactive(projectId)` | Any wallet (permissionless) | `block.timestamp - lastActive >= inactivityThreshold` AND `block.timestamp > vacationUntil` |
| `Flagged` → `ChallengeWindow` | Automatic | `SuccessionManager` | Starts immediately at `flaggedAt`; `windowEnd = flaggedAt + challengePeriod` |
| `ChallengeWindow` → `Active` | `ping()` OR upheld `challenge()` | Maintainer (`ping`) or Contributor (`challenge`) | `block.timestamp < windowEnd`; resets silence clock and emits `SuccessionCancelled` |
| `ChallengeWindow` → `Claimable` | Time elapsed | Contract time check | `block.timestamp >= windowEnd` AND no unresolved blocking challenge |
| `Claimable` → `Activated` | `claimMaintainer(projectId)` | Designated Successor (in policy order) | Claimant is designated, signed `acceptRole`, has verified GitHub binding, meets min attribution bps |
| *Any State* → **REVERT** | `claimMaintainer(projectId)` | Ineligible / Attacker / pre-window | Reverts with explicit reason (`"NotDesignatedSuccessor"`, `"WindowNotElapsed"`, `"RoleNotAccepted"`) and logs attempt |

#### User Stories & Acceptance Criteria (Module F)

**US-F1 (Policy Setup, Successor Acceptance, Heartbeat & Vacation Mode — F1, F2, F3, F4, F5)**  
*As a Maintainer, I want to configure an ordered succession policy with clear inactivity thresholds, vacation pauses, and explicit successor consent so that my project remains safe from abandonment without false alarms.*

```gherkin
Feature: Succession Policy and Liveness Signals
  Scenario: Register policy and require explicit successor acceptance
    Given Alice is the active maintainer of "Nova"
    When Alice creates Policy v1 with successors [Dev A, Dev B], inactivity threshold 90 days, challenge window 14 days, and max vacation 60 days
    Then SuccessionManager anchors the policy hash and IPFS CID on-chain
    And Dev A and Dev B display an amber "Acceptance Pending" badge until each signs acceptRole()
    When Dev A signs acceptRole()
    Then Dev A's eligibility status updates to "Accepted ✓"

  Scenario: Heartbeat ping and bounded vacation prevent premature flagging
    Given Nova has been silent for 85 days
    When Alice clicks "Ping Now" (calling ping()) OR the GitHub App attests a merged release PR
    Then lastActive resets to block.timestamp and daysSilent returns to 0
    When Alice activates Vacation Mode for 30 days (within the 60-day policy cap)
    Then any call to flagInactive() during the vacation window reverts with "MaintainerOnVacation"
```

**US-F2 (Inactivity Flag, Attacker Rejection, Claim, GitHub Handover & Revenue Continuity — F6–F13)**  
*As a Designated Successor or Auditor, I want an abandoned project to transition cleanly after a public challenge window while rejecting hostile claimants and keeping existing revenue agreements uninterrupted.*

```gherkin
Feature: Succession Execution and Continuity Preservation
  Scenario: Flag inactivity, reject attacker, activate Dev A, and preserve revenue agreements
    Given Alice has been silent for 91 days (threshold 90 days) and is not on vacation
    When any wallet calls flagInactive("Nova")
    Then the succession state transitions to "ChallengeWindow" (14 days) and notifications dispatch via in-app, email, GitHub issue, and Discord
    When the Attacker account calls claimMaintainer("Nova")
    Then the transaction reverts with "NotDesignatedSuccessor" and is recorded in the Process node's "Rejected Attempts" log
    When 14 days elapse without a maintainer ping or upheld challenge
    And Dev A calls claimMaintainer("Nova")
    Then SuccessionManager verifies Dev A's eligibility checklist (✓ designated, ✓ accepted, ✓ GitHub bound, ✓ min attribution)
    And ProjectRegistry updates Nova's maintainer to Dev A and emits "MaintainerActivated"
    And the GitHub App transfers repository admin rights and emits "RepoAdminTransferred"
    And a subsequent ₹10,00,000 revenue event on NovaX continues to split and pay contributors with zero interruption
```

---

### Module G: Export Center

The Export Center ensures complete zero-lock-in portability: anything visible in Nosih can be downloaded, archived, and cryptographically verified offline without Nosih's servers.

#### 8 Supported Export Scopes

| # | Scope | Entry Trigger | Representative Example |
| :---: | :--- | :--- | :--- |
| **1** | One Node | Node Panel → Export tab | NovaX Credit Report PDF & JSON |
| **2** | One Edge | Edge Panel → Export tab | Evidence Bundle for `Nova → NovaW` |
| **3** | Multi-Node Selection | Lasso or `Shift+Click` → Export Selection | Three forks and their agreements |
| **4** | Whole Project Family | Root Project → Export → Lineage Bundle | Complete Nova ecosystem `.nosihbundle` |
| **5** | Current Graph View | Top Toolbar → Export View | Economics view rendered as vector SVG/PDF poster |
| **6** | Historical Time Slice | Time Machine → Export This Date | Nova family snapshot as of `2026-03-20` |
| **7** | Date Range Diff | Before-vs-After → Export Diff | Governance & lineage delta between Date A and Date B |
| **8** | Personal User Data | Profile → Export My Data | Contributor Credit Certificates, claims CSV, signatures |

#### 16 Downloadable Artifact Formats

| # | Artifact | Supported Formats | Key Contents |
| :---: | :--- | :--- | :--- |
| **1** | **Lineage Bundle** | `.nosihbundle` (ZIP) | Complete self-verifying family archive (schema below) |
| **2** | **Family Graph** | PNG, SVG, PDF poster, JSON, GraphML, GEXF, JSON-LD, DOT, Mermaid | Nodes, typed edges, trust levels (`L0–L5`), layout coordinates |
| **3** | **Event Log** | NDJSON, CSV | Full event envelopes with `txHash`, `cid`, `actor`, `source` |
| **4** | **Credit Report** | PDF, JSON, Markdown | Own + inherited contributors, traced-code shares, evidence |
| **5** | **Contributor Credit Certificate** | PDF + JSON | Signed attribution statement + verifiable Merkle inclusion proof |
| **6** | **Agreement Pack** | ZIP | Human PDF, machine JSON, EIP-712 sigs, proof, versions, log |
| **7** | **Funding Statement** | PDF, CSV | Revenue events, shares, distributions, claim statuses per period |
| **8** | **Succession Plan / Report** | PDF, JSON | Policy terms or full succession timeline + silence evidence |
| **9** | **CodeTrace Evidence Bundle** | ZIP | `finding.json`, match CSVs, diffs, timeline, `reproduce.sh`, `bundle.sig` |
| **10** | **Reuse Report** | PDF | Plain-language findings + explicit non-legal-ruling disclaimer |
| **11** | **Fingerprint Manifest** | JSON | Per-release S2–S10 fingerprints + Merkle root |
| **12** | **Repository Attribution Files** | `ATTRIBUTION.md`, `NOTICE`, CSV | Drop-in files ready to commit directly into a Git repo |
| **13** | **Lineage-Enriched SBOM** | CycloneDX, SPDX | Package components augmented with ancestor & origin links |
| **14** | **Dynamic README Badge** | Markdown + SVG | Live lineage verification & voluntary funding status badge |
| **15** | **Time Machine Diff Report** | PDF, JSON | Added, modified, and terminated entities between two dates |
| **16** | **Platform Self-Host Kit** | ZIP (Docker Compose + ABIs + Addresses + Indexer Snapshot) | Turnkey kit to self-host Nosih UI against the same contracts |

#### Canonical `.nosihbundle` Archive Layout

```text
nova-family-2026-12-04.nosihbundle
├── manifest.json            # File inventory with SHA-256 per file, bundleRootHash, schema version
├── graph/                   # graph.json (JSON-LD), graph.graphml, family.svg
├── events/                  # events.ndjson, events.csv (full canonical event envelopes)
├── projects/<projectId>/    # project.json, releases/<tag>/fingerprints.json, attribution/v*.json, credit-report.pdf
├── agreements/<id>/         # v1.pdf, v1.json, signatures.json (EIP-712 digests/txs), verification.json
├── succession/              # policy-v1.pdf, policy-v1.json, process-<id>.json
├── evidence/<findingId>/    # finding.json, file-matches.csv, diffs/, reproduce.sh, bundle.sig
├── money/                   # revenue-events.csv, distributions.csv
├── chain/                   # transactions.json (txHash, block, decoded logs for every referenced tx)
└── verify/                  # README.md + verify.sh (invokes: nosih verify .)
```

#### Export UX, Privacy Controls & Verification Acceptance Criteria

**US-G1 (5-Step Export Flow, Privacy Controls & Offline `nosih verify` — Module G)**  
*As an Auditor or Contributor, I want to configure, download, optionally anchor on-chain, and offline-verify any `.nosihbundle` archive without leaking private emails or private repository source code.*

```gherkin
Feature: Export Center and Offline Verification
  Scenario: Export Lineage Bundle with 5-step UX and on-chain anchor
    When the user opens Export on root project "Nova"
    Then Step 1 pre-fills Scope = "Whole Family", Step 2 shows an interactive checkbox tree (graph, events, documents, evidence, money) with live size estimate, and Step 3 previews the file manifest flagging any sensitive fields
    When the user clicks "Download and anchor on-chain"
    Then ExportAnchor.anchor(bundleRootHash) emits an "ExportGenerated" event
    And the downloaded .nosihbundle excludes non-opted-in contributor emails and excludes private repo source code (containing hashes only for local-CLI scans)

  Scenario: Air-gapped offline verification via CLI
    Given an Auditor downloads "nova-family-2026-12-04.nosihbundle" onto an offline machine
    When the Auditor executes "nosih verify nova-family-2026-12-04.nosihbundle"
    Then the CLI recomputes SHA-256 for every file against manifest.json, recovers every EIP-712 signer, and verifies every attribution Merkle proof
    And exits with code 0 printing "ALL CHECKS PASSED" (with optional --rpc <url> flag to cross-check on-chain tx receipts)
```

---

### Module H: Intelligence

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **H1** | **Maintainer Risk Radar** | P1 | Ranked ecosystem risk table + multi-axis radar chart |
| **H2** | **What-If Lab** | P2 | Ephemeral sandbox graph & cashflow simulation |
| **H3** | **Ecosystem Impact Map** | P2 | Blast-radius highlight overlay for any event or node |
| **H4** | **Project Health Analytics** | P2 | Composite health score (bus factor, participation, readiness) |
| **H5** | **Fork Divergence Analytics** | P1 | Per-release added/removed/unchanged code charts (linked to D11) |

#### Maintainer Risk Radar Formula (`H1`)
Each project's continuity risk score $R \in [0, 1]$ is computed deterministically from four normalized factors ($[0, 1]$ each) with transparent per-factor explanations:
$$R = 0.35 \cdot \text{singleMaintainer} + 0.25 \cdot \text{noPolicy} + 0.20 \cdot \text{descendantImpact} + 0.20 \cdot \text{silenceRatio}$$
Where `singleMaintainer` $= 1$ if only 1 active maintainer (`0` otherwise), `noPolicy` $= 1$ if no policy or zero accepted successors (`0.5` if partially accepted, `0` if fully accepted), `descendantImpact` $= \min(1, \text{totalDescendants} / 10)$, and `silenceRatio` $= \min(1, \text{daysSilent} / \text{inactivityThreshold})$. Thresholds: Green ($R < 0.35$), Amber ($0.35 \le R < 0.65$), Red ($R \ge 0.65$).

#### User Stories & Acceptance Criteria (Module H)

**US-H1 (Maintainer Risk Radar, What-If Lab & Impact Map — H1–H5)**  
*As an Ecosystem Maintainer or Enterprise Consumer, I want transparent continuity risk scores and sandbox simulations so that I can identify single-maintainer bottlenecks before an abandonment crisis hits.*

```gherkin
Feature: Continuity Intelligence and Risk Radar
  Scenario: Compute and explain Maintainer Risk Radar score
    Given "Nova" has 1 maintainer (1.0), an accepted policy (0.0), 4 descendants (0.4), and 10/90 days silent (0.111)
    When the user opens the Maintainer Risk Radar
    Then Nova displays Risk = 0.452 (Amber) with the exact four-factor breakdown visible
    And clicking "Simulate What-If" opens a non-persistent sandbox copy where adding a second successor or triggering 90-day inactivity previews the updated risk score and affected descendants
```

---

### Module I: Identity, Access, Notifications & Rust `.env` Paste-All Onboarding

| ID | Feature | Priority | Primary Output |
| :--- | :--- | :---: | :--- |
| **I1** | Wallet Connect & EIP-712 Signing | P0 | wagmi/viem connection + human-readable typed-data prompts |
| **I2** | GitHub Identity Binding | P0 | OAuth + wallet signature binding with immutable handle history |
| **I3** | Project-Scoped Role System | P0 | Per-project RBAC resolution (Creator, Maintainer, Successor, etc.) |
| **I4** | One-Click Demo Persona Switcher | P0 | Instant switching across 6 prefunded demo accounts |
| **I5** | Multi-Channel Notification Centre | P1 | In-app, Email, GitHub Issue, and Discord webhook alerts |
| **I6** | Demo Time-Warp Clock (`evm_increaseTime`) | P0 | Instant local chain time advance; short real windows on testnet |
| **I7** | **Rust `.env` Paste-All Onboarding** | P0 | Single-paste `.env` modal parsed & validated by Rust backend |

#### Rust `.env` Paste-All Onboarding Specification (`I7`)
To eliminate multi-screen setup friction for developers, self-hosters, and hackathon judges, Nosih provides a single-textarea **Paste-All `.env` Onboarding Flow** backed by a Rust configuration ingestion service:
1. **Single-Paste Input:** Users paste an entire `.env` block (e.g., `RPC_URL`, `CHAIN_ID`, `PROJECT_REGISTRY_ADDR`, `PINATA_JWT`, `BACKUP_IPFS_ENDPOINT`, `GITHUB_APP_ID`, `GITHUB_PRIVATE_KEY`, `DATABASE_URL`, `DISCORD_WEBHOOK_URL`) into one onboarding modal or CLI prompt (`nosih init --env-paste`).
2. **Rust Parser & Live Connectivity Probe:** The Rust service parses key-value pairs (supporting quoted multiline keys, comments, and `export ` prefixes), validates strict schema/address checksums, and runs parallel non-destructive health probes (RPC `eth_chainId`, contract bytecode presence, IPFS pin auth, Postgres connection, GitHub App JWT check).
3. **Zero-Leak Secret Hygiene:** Parsed secrets are stored strictly in encrypted local runtime memory / local `.env` with `0600` permissions, masked in all UI badges (`••••7f9a`), stripped from all structured logs, and **never** written to smart contracts, IPFS, or `.nosihbundle` exports.

#### User Stories & Acceptance Criteria (Module I)

**US-I1 (Wallet Connect, GitHub Binding, Demo Switcher & Demo Clock — I1–I6)**  
*As a User or Demo Presenter, I want seamless wallet/GitHub binding in production and one-click persona + clock controls in demo mode so that both real-world verification and live 6-minute demonstrations run smoothly.*

```gherkin
Feature: Identity Binding and Demo Controls
  Scenario: Bind GitHub handle to wallet address
    Given Alice connects wallet 0xAlice... via wagmi/viem
    When Alice completes GitHub OAuth and signs the EIP-712 binding message
    Then Nosih pins the binding attestation to IPFS and records handle "@alice" with versioned history

  Scenario: Switch demo personas and advance local chain clock
    Given Nosih is running against local Anvil demo mode
    When the presenter selects "Attacker" in the Demo Persona Switcher
    Then the active signer switches immediately without MetaMask popups and a "DEMO MODE" banner remains visible
    When the presenter clicks "+91 Days" on the Demo Clock
    Then the client invokes evm_increaseTime(7862400) + evm_mine and updates all silence countdowns immediately
```

**US-I2 (Rust `.env` Paste-All Onboarding — I7)**  
*As a Developer or Self-Hoster, I want to paste my entire `.env` configuration block once and immediately see verified green/red connectivity checks for every subsystem so that I can connect Nosih in under 15 seconds.*

```gherkin
Feature: Rust .env Paste-All Onboarding
  Scenario: Parse, validate, and mask a pasted .env block
    When the user pastes a multi-line .env block containing RPC_URL, contract addresses, PINATA_JWT, GITHUB_APP_ID, and DATABASE_URL and clicks "Connect All"
    Then the Rust config service parses all keys, validates EIP-55 contract addresses, and runs parallel health checks within 3 seconds
    And the UI renders per-service status badges (RPC ✓, Contracts ✓, Dual-Pin IPFS ✓, Postgres ✓, GitHub App ✓) with all secret values masked
    And if any required key is malformed or unreachable, the UI highlights the exact line number and actionable fix without clearing valid fields
```

---

## 4. Universal 9-Tab Node & Edge Inspector Specification

### 4.1 Universal Panel Skeleton & Interaction Matrix

Clicking **any** node (`N1`–`N19`) or **any** edge opens a consistent right-hand Inspector Panel (with a one-click expand to full-screen **Deep View**).

**Persistent Header (Always Visible):**
- Type icon & canonical colour, entity name, truncated ID (copyable), **Status Chip** (`Active`, `Pending`, `Declined`, `Independent`, `Flagged`, `Succeeded`, `Disputed`, `Contested`), **Trust Badge** (`L0`–`L5` for lineage; `On-chain` / `Attested` / `Simulated` for provenance).
- Interactive Lineage Breadcrumb (e.g., `Nova › NovaX › NovaX-Pro`, every segment clickable).
- 5 Persistent Header Actions: **Focus** (dim unrelated graph), **Expand neighbours (`+n`)**, **Jump in time** (open Time Machine at creation timestamp), **Copy permalink**, **Download**.

**Universal 9-Tab Architecture** *(only tabs applicable to the selected entity are rendered)*:
1. **Overview:** Plain-language summary, headline KPIs, current state, last event.
2. **Relationships:** Connected nodes grouped by edge type with edge trust level (`L0–L5`); click to jump.
3. **Log:** Node-scoped event ledger with 8 fixed columns: `#` | `Time (UTC & IST)` | `Event` | `Actor` | `Tx Hash` | `CID` | `Status (confirmations)` | `Evidence`. Expanding any row reveals raw event JSON, decoded calldata, and a **"Verify this event"** button; filterable by event type and downloadable as CSV/NDJSON.
4. **Documents:** Linked IPFS artifacts (CID, SHA-256, byte size, version, pin replica count, **Verify** and **Open** buttons).
5. **Verification:** Live client-side proof checklist (IPFS fetch → SHA-256 match → on-chain hash match → EIP-712 `ecrecover` → tx finality) with green ticks.
6. **Code Evidence:** CodeTrace coverage, file-match table, function-match table, side-by-side diff with renamed identifiers highlighted, commit overlap, textual markers, direction timeline, `reproduce.sh`.
7. **Money:** Voluntary agreements, revenue events, distribution waterfalls, claimable balances, payout receipts.
8. **Governance:** Active maintainer, ordered successors, policy terms, heartbeat age, vacation state, succession process timeline, risk score.
9. **Export:** Context-pre-filled Export Center tab for all artifacts applicable to this node/edge.

**Global Interaction Matrix:**

| User Gesture | Deterministic UI Behavior |
| :--- | :--- |
| **Hover Node** | Floating mini-card: name, type, status chip, trust badge, top 3 key metrics |
| **Click Node / Edge** | Opens 9-tab Inspector Panel; 1-hop connected neighbourhood brightens, rest dims |
| **Double-Click Node** | Animated neighbour unfold; clears `+n` collapsed indicator |
| **Right-Click Node** | Context menu: *Focus*, *Compare with…*, *Show lineage path*, *Download*, *Copy permalink* |
| **Shift-Click 2 Nodes** | Opens side-by-side Compare View (shared ancestry, contributors, code overlap, divergence) |
| **Keyboard Navigation** | `Ctrl/Cmd-K` global search; `Arrow` keys traverse neighbours; `Esc` closes panel; `T` toggles Time Machine |

### 4.2 Complete 19-Node Catalogue & Inspector Specification (`N1`–`N19`)

| ID | Node Type | Visual Shape & Colour | Trigger Event | Active Tabs | Exact Fields & Role-Gated Actions |
| :---: | :--- | :--- | :--- | :--- | :--- |
| **N1** | **Root Project** | Large purple sphere | `ProjectRegistered` | All 9 | **Fields:** `projectId`, creator, SPDX licence, genesis date, repo URL, maintainer, release, KPI counts (contributors, direct forks, total descendants, derivatives, agreements, independent, total distributed, open findings), fingerprint coverage, risk score. **Actions:** Anchor release, publish snapshot, propose agreement, export bundle. |
| **N2** | **Registered Fork** | Blue sphere | `ForkRegistered` | Overview, Rel, Log, Docs, Verif, Code, Money, Export | **Fields:** Parent, owner, repo, fork date, trust level (`L0–L5`), relationship class, funding status, two-part **Credit View** (own contributors + inherited ancestor credit scaled by traced-code %), divergence chart. **Actions:** Accept/decline agreement, report revenue, export credit report. |
| **N3** | **Detected Derivative** | Orange sphere, hatched ring | `ReuseDetected` | Overview, Rel, Log, Docs, Verif, Code, Export | **Fields:** Repo, owner, Tier (`A–F`), confidence %, claim status (`Notified`/`Acknowledged`/`Disputed`/`Unanswered`), 14-day countdown, headline metrics (WC, RC, identical files, renamed functions, shared commits, markers), direction timeline, right-of-reply record, informational licence check. **Actions:** *Candidate:* Acknowledge, Dispute, Declare Independent, Propose Agreement. *Parent:* Invite, Co-sign. *Any:* Re-scan, Report error. |
| **N4** | **Vendored Component** | Orange cube (nested in host) | `ReuseDetected` (`vendors`) | Overview, Rel, Log, Code, Verif, Export | **Fields:** Host project, vendored path (e.g., `vendor/nova/`), matched parent release, exact-file ratio, locally modified files, NOTICE/licence retention check. **Actions:** Acknowledge, update to latest release, export SBOM entry. |
| **N5** | **Package Consumer** | Small grey sphere | `ReuseDetected` (`depends-on`) | Overview, Rel, Log, Code, Export | **Fields:** Package name, semver range, registry URL, lockfile/SBOM evidence, download-weighted impact, explicit note *"Uses as dependency; no code copying detected."* (No Money tab unless agreement signed.) **Actions:** Export CycloneDX report. |
| **N6** | **Independent Project** | Grey dashed sphere | `IndependenceDeclared` | Overview, Rel, Log, Docs, Verif, Money, Export | **Fields:** Parent link & trust level, signed Independence Declaration (date, reason), explicit *"No financial obligation exists"* notice; Money tab displays revenue events as *"No executable agreement — ₹0 distributed."* **Actions:** Opt-in to future agreement, export signed declaration. |
| **N7** | **Contributor** | Green circle + avatar | `AttributionPublished` | Overview, Rel, Log, Docs, Verif, Money, Export | **Fields:** Wallet, GitHub handle + binding proof CID, role history, **Family Credit Table** (every project, own weight, inherited weight, traced-code %, evidence types), claimable/claimed balances, payout address. **Actions:** Co-sign, contest weight, add notary evidence, set payout address, claim payout, hide email, export Credit Certificate. |
| **N8** | **Maintainer** | Gold crown on avatar | Registry role | Overview, Rel, Log, Gov, Export | **Fields:** Current maintainer, active since, prior maintainers + handover refs, powers held, activity health meter (green/amber/red), last heartbeat, last GitHub activity, days silent vs threshold, vacation status, ordered successors, single-maintainer risk flag. **Actions:** Ping now, set vacation, amend policy, nominate successor. |
| **N9** | **Attribution Snapshot** | Green document | `AttributionPublished` | Overview, Log, Docs, Verif, Export | **Fields:** Version #, release tag, publisher, date, Merkle root, contributor count, co-signed vs unsigned count, sortable weights table (bps, %, evidence, co-sign status), diff vs prior version. **Actions:** Co-sign, contest, export `ATTRIBUTION.md`/Merkle proof. |
| **N10** | **Reuse Finding** | Red-orange magnifier | `ReuseDetected` | Overview, Log, Docs, Verif, Code, Export | **Fields:** Finding ID, scan run ID, Tier, confidence, relationship class, pinned scanner version, params (`k=12, w=10`), S1–S12 signal breakdown table, file/function/commit/marker matches, false-positive control results, scanner signature. **Actions:** Copy `reproduce.sh`, export Evidence Bundle. |
| **N11** | **Revenue Agreement** | Teal diamond | `AgreementProposed` | Overview, Rel, Log, Docs, Verif, Money, Export | **Fields:** Parties, state machine diagram (`Proposed`→`Accepted`/`Active`→`Amended`/`Terminated`), version, bps share, eligible-revenue definition, payout asset, cap, term, reporting period, dispute window, notice period, voluntary non-licence-override clause, EIP-712 sigs, payout routing snapshot. **Actions:** Accept, decline, report revenue, amend, dispute, terminate, export Agreement Pack. |
| **N12** | **Agreement Version** | Small stacked teal diamond | `AgreementAmended` | Overview, Log, Docs, Verif, Export | **Fields:** Version #, visual **redline diff** against version `N-1`, bilateral EIP-712 signatures, `effectiveFrom` timestamp, explicit rule *"Applies to revenue events after this date only."* **Actions:** Export version PDF & signature file. |
| **N13** | **Succession Policy** | Gold shield | `PolicyRegistered` | Overview, Rel, Log, Docs, Verif, Gov, Export | **Fields:** Version, signer, date, status (`Active`/`Superseded`), plain-language summary, ordered successors / M-of-N council, inactivity threshold, challenge period, accepted activity signals, vacation max, eligibility rules, per-successor acceptance status, amendment stack. **Actions:** Accept role, run *"Vanish Today"* simulator, export Policy PDF. |
| **N14** | **Succession Process** | Gold hourglass | `InactivityFlagged` | Overview, Rel, Log, Verif, Gov, Export | **Fields:** State, `flaggedAt`, live **phase countdown**, visual timeline bar, verifiable silence evidence (heartbeat, GitHub, vacation, days silent), filed challenges, candidate eligibility checklists (`✓`/`✗` with reasons), **Rejected Attempts** revert log, notification dispatch log, on-chain & GitHub handover status. **Actions:** Flag, challenge, maintainer ping (cancels), claim, retry handover. |
| **N15** | **Revenue Event** | Green coin | `RevenueReported` | Overview, Rel, Log, Docs, Verif, Money, Export | **Fields:** Project, gross & eligible amount, period, provenance badge (`On-chain` / `Attested` / `SIMULATED`), status (`Reported`/`DisputeWindow`/`Final`), calculation breakdown, evidence CID / auditor co-sig, dispute countdown, linked Distribution (`N16`). **Actions:** Dispute report, export Revenue Statement. |
| **N16** | **Distribution** | Green split-coin | `DistributionExecuted` | Overview, Rel, Log, Verif, Money, Export | **Fields:** Visual payout waterfall (`Revenue → Agreed Share → Splitter → Contributors` + rounding remainder rule), recipients table (weight, amount, claimed/unclaimed, claim txHash), live invariant check `sum(shares) == floor(revenue * bps / 10000)`, per-recipient Merkle proofs. **Actions:** Claim payout, export Payout CSV & receipt PDF. |
| **N17** | **Release Snapshot** | Purple tag | `ReleaseAnchored` | Overview, Rel, Log, Docs, Verif, Code, Export | **Fields:** Tag, commit SHA, date, fingerprint Merkle root, file counts by class, active attribution version, SBOM, diff vs prior release, descendants forked from this release. **Actions:** Export manifest JSON, SBOM, release notes with credits. |
| **N18** | **Document** | White page with CID | Any IPFS upload | Overview, Rel, Log, Docs, Verif, Export | **Fields:** IPFS CID, SHA-256, byte size, MIME type, inline preview, version chain, signatures, dual-pin replica status, referencing events. **Actions:** Verify, Open, Download original, Copy CID. |
| **N19** | **Chain Transaction** | Dark chain-link | Any on-chain event | Overview, Log, Verif, Export | **Fields:** `txHash`, network, block, timestamp, confirmations, sender, target contract, decoded calldata, decoded emitted events, gas used, block-explorer link, derived Nosih events. **Actions:** Independent public-RPC Verify button. |

### 4.3 Complete 9-Edge Catalogue & Lineage Trust Ladder (`L0`–`L5`)

Clicking any edge opens the same Inspector skeleton displaying edge type, trust badge (`L0`–`L5`), underlying CodeTrace/GitHub/Merkle evidence, any financial overlay riding on it, and its scoped Log.

| # | Edge Type | Meaning | Creator / Source | Graph Visual Style | Financial Overlay Rule |
| :---: | :--- | :--- | :--- | :--- | :--- |
| **1** | `forked-from` | Registered or GitHub-verified fork | Fork owner + GitHub App | Solid blue | Eligible for `funds` or `independent` overlay |
| **2** | `derived-from` | CodeTrace-detected copy without fork link | CodeTrace (Tiers A–C) | Solid/dashed orange (by tier) | Zero financial obligation unless `funds` signed |
| **3** | `vendors` | Contains a copied component/directory | CodeTrace (`vendors`) | Thick short orange arrow | Zero financial obligation unless `funds` signed |
| **4** | `depends-on` | Consumes parent as a package dependency | CodeTrace (`S9`/`S11`) | Thin grey arrow | Zero financial obligation unless `funds` signed |
| **5** | `merged-from` | Upstream or sibling commit history merged | Commit ancestry analysis | Curved blue arrow | Lineage attribution only |
| **6** | `succeeded-by` | Project migrated/renamed (same `projectId`) | Maintainer EIP-712 sig | Solid gold arrow | Preserves continuity & active agreements |
| **7** | `similar-to` | Code overlap exists, direction unresolved | CodeTrace (Stage 4 tie) | Dotted grey, no arrowhead | Never draws parent/child or financial flow |
| **8** | `funds` | Active voluntary revenue agreement overlay | Bilateral EIP-712 sigs | Animated green + `%` label | **Only** edge type permitting money flow |
| **9** | `independent` | Formal declaration of no funding agreement | Child sig (or default) | Dashed grey overlay | Explicitly blocks `RevenueVault` execution |

**Lineage Trust Ladder Badges:** `L0 Claimed` (self-registered) → `L1 Detected` (CodeTrace Tier C/D) → `L2 Evidenced` (CodeTrace Tier A/B + anchored direction agreement) → `L3 Platform-verified` (GitHub App fork/ownership attestation) → `L4 Acknowledged` (candidate confirmation or parent co-signature) → `L5 Cryptographically proven` (on-chain Merkle proof of shared commit ancestry).

### 4.4 Worked Demo Reference Data & Time Machine Panel Rules

- **Nova (`N1`):** `projectId 0x7a2f…c91`, Apache-2.0, registered `2026-03-01`, contributors Alice 50% / Dev A 30% / Dev B 20% (all co-signed ✓), 4 descendants (`NovaX`, `NovaY`, `NovaZ`, `NovaW`), 2 active agreements (`NovaX` 10%, `NovaZ` 5%), 1 independent (`NovaY`), ₹1,00,000 distributed, policy: 90d threshold / 14d challenge / Dev A → Dev B, Risk: Amber.
- **NovaX (`N2`):** `L4` verified fork, 62% weighted code traced to Nova, Active 10% v1 agreement, simulated ₹10,00,000 → ₹1,00,000 split (Alice ₹50k, Dev A ₹30k, Dev B ₹20k).
- **NovaY (`N6`):** `L3` verified fork, signed Independence Declaration (`2026-03-14`), simulated ₹5,00,000 → reverts `NoAcceptedAgreement` (₹0 distributed).
- **NovaW (`N3`):** CodeTrace Tier `B` (91% confidence), 41 identical files, 118 renamed-function matches, 0 shared commits, 4 textual markers (`NOVA_ERR_0042`), direction proven (`2026-03-01` vs `2026-04-20`), status `Notified` (9 days left), ₹0 owed.
- **Time Machine Historical Rules:** When viewing timestamp `T`, every panel renders strictly as of `T`: future fields display `"Not yet created"`, the Log tab truncates at `T` with a faded `"Later events hidden"` marker, a persistent top banner displays `"Viewing <Project> as it was on <Date>"` with a 1-click return to present, and client-side Verification validates strictly against block `<= T`.

---

## 5. Security, Fairness, Non-Functional Requirements & Traceability

### 5.1 Security, Fairness & Threat Model Matrix (12 Threats)

| # | Threat / Attack Vector | Concrete Architectural & Protocol Mitigation |
| :---: | :--- | :--- |
| **T1** | **Fake lineage claim** (squatting on a famous project) | `L0–L5` trust ladder; GitHub App ownership verification (`L3`); CodeTrace evidence required before `L2`; unverified claims visibly badged `L0 Claimed`. |
| **T2** | **Weaponised reuse accusations** (*"you copied us"*) | Deterministic open scanner (`reproduce.sh`), tiered confidence (`A–F`), mandatory 14-day right of reply, permanent dual-sided dispute log, non-legal wording, zero automatic financial/legal penalty. |
| **T3** | **False positives from boilerplate / common algorithms** | IDF rarity weighting (`> 0.5%` corpus frequency down-weighted), ignore lists, third-party & generated-code exclusion, 40-token/8-line minimum, second-signal rule for functions `< 30` lines. |
| **T4** | **Off-chain commercial revenue under-reporting** | Direct trustless on-chain payment mode; attested mode requires evidence CID + configurable dispute window + optional auditor co-signature; honest non-oracle disclosure. |
| **T5** | **Coerced or surprise financial obligations** | Strict Consent Layer: `RevenueVault` reverts with `NoAcceptedAgreement` unless child's EIP-712 acceptance signature exists for that exact agreement; sub-forks never inherit parent agreements. |
| **T6** | **Hostile maintainer takeover** | Only pre-registered, explicitly accepting, GitHub-bound, attribution-qualified successors may claim; mandatory challenge window; single maintainer `ping()` cancels immediately; ineligible calls revert and are logged. |
| **T7** | **False inactivity alarm** (vacation / busy maintainer) | Multi-signal liveness (on-chain `ping()` + GitHub App PR/release/commit attestations), bounded signed vacation mode, multi-channel alerts (in-app, email, GitHub issue, Discord), challenge window. |
| **T8** | **Maintainer key loss or sudden incapacity** | Ordered multi-successor chain (`Dev A → Dev B`) plus optional P2 contributor-weighted M-of-N council fallback if all ordered successors are unavailable. |
| **T9** | **Document or amendment tampering** | Immutable SHA-256 / Merkle roots anchored on-chain; append-only `versions[n]` array; client-side `ecrecover` and hash verification independent of Nosih backend. |
| **T10** | **IPFS content disappearance / pin rot** | Dual-pin redundancy across two independent IPFS pin providers; full local document copies embedded in every `.nosihbundle` archive. |
| **T11** | **Contributor identity spoofing** | Cryptographic wallet-to-GitHub binding attestation (OAuth + EIP-712 signature) with handle history; per-contributor co-signatures on Attribution Snapshots (`Unsigned` clearly flagged). |
| **T12** | **Smart contract reentrancy / DoS via failing recipient** | OpenZeppelin `ReentrancyGuard`, checks-effects-interactions pattern, and strict pull-based Merkle `claim(proof)` (never push loops over contributor arrays). |

#### Mandatory Foundry Invariant & Fuzz Test Suite (9 Invariants)
1. Zero distributions execute without an `Active` bilaterally signed agreement (`NoAcceptedAgreement` revert).
2. `sum(contributorShares) + roundingRemainder == floor(revenue * bps / 10_000)` holds for all fuzz inputs.
3. A child/sub-fork never inherits its parent's active revenue agreement.
4. `claimMaintainer` always reverts prior to `windowEnd`.
5. No non-designated, non-accepting, or eligibility-failing address can ever become `maintainer`.
6. A valid maintainer `ping()` during `ChallengeWindow` always transitions state back to `Active`.
7. Agreement and policy amendments append `versions[n+1]` and never mutate `versions[0..n]`.
8. Agreement termination applies strictly prospectively (`event.timestamp > terminatedAt`), with zero clawback.
9. Merkle payout claims set a claimed bitmap bit; any duplicate claim reverts with `AlreadyClaimed`.

### 5.2 Non-Functional Requirements (NFRs)

| Category | Requirement ID | Measurable Target / Engineering Constraint |
| :--- | :---: | :--- |
| **Latency** | `NFR-LAT-01` | Graph API `GET /graph?at=<ts>&view=<v>` responds in `< 250ms` p95 for graphs up to 500 nodes; Global Search (`Ctrl/Cmd-K`) responds in `< 200ms` p95. |
| **Latency** | `NFR-LAT-02` | CodeTrace URL scan (`D2`) completes Stages 2–5 in `< 15s` for standard repositories (`≤ 2,000` source files) and streams stage progress via WebSocket/SSE. |
| **Cache Rebuild SLO** | `NFR-REC-01` | PostgreSQL is strictly a disposable read cache. Wiping the DB and replaying all contract logs + IPFS CIDs reconstructs the exact identical `stateRoot` in `< 30s` (demo dataset) and `< 5m` per 100k events. |
| **Determinism** | `NFR-DET-01` | CodeTrace runs with pinned scanner version, canonical token normalizer, and deterministic winnowing (`k=12, w=10`, rightmost-minimum tie-break). Re-running `reproduce.sh` yields bit-identical `finding.json` and `bundleHash`. |
| **Determinism** | `NFR-DET-02` | Time Machine `fold(events <= T)` produces identical `stateRoot(T)` across server indexer, browser client, and offline `nosih verify` CLI. |
| **Accessibility** | `NFR-A11Y-01` | WCAG 2.1 Level AA compliance: minimum 4.5:1 text contrast, non-colour-only encodings (distinct node shapes, dashed/hatched/solid edge styles, text badges), full keyboard traversal (`Tab`, `Arrows`, `Esc`, `Ctrl/Cmd-K`, `T`), and screen-reader ARIA labels on all graph controls and Inspector tabs. |
| **Privacy & Security** | `NFR-SEC-01` | Zero secrets persisted on-chain or in exports; contributor emails redacted by default unless opt-in; public scan and export endpoints rate-limited (e.g., 10 scans/hr/IP, 30 exports/hr/IP). |

### 5.3 PS-BLK-02 Requirement Traceability Matrix

| PS-BLK-02 Problem Requirement | Nosih Modules | Smart Contracts / Services | Graph Nodes & Edges | Verified By (Acceptance / Test) |
| :--- | :--- | :--- | :--- | :--- |
| **Preserve attribution across forks** | Modules A, C, G | `ProjectRegistry`, `AttributionRegistry`, IPFS | `N1`, `N2`, `N7`, `N9`, Credit View | `US-C2`, Inherited Credit recursion, Credit Certificate |
| **Discover real code reuse beyond Git forks** | Module D (CodeTrace) | CodeTrace Workers, `ReuseClaims`, Tree-sitter | `N3`, `N4`, `N5`, `N10`; `derived-from`, `vendors`, `depends-on` | `US-D1`, `US-D2`, Mutation benchmark (`≥ 7/8`, `0` FP) |
| **Lineage references & branching family graph** | Modules A, C | `ProjectRegistry`, Indexer, React Flow 2D/3D | `N1–N6`, `L0–L5` trust ladder, 9 edge types | `US-A1`, `US-A2`, `US-A3`, `US-C1` |
| **Voluntary revenue-sharing, explicit consent only** | Module E (OpenFund) | `AgreementManager` (EIP-712), `RevenueVault` | `N11`, `N12`; `funds` overlay edge | `US-E1`, Foundry Invariants #1, #3, #7, #8 |
| **Simulated commercial revenue & smart-contract split** | Modules E, I | `RevenueVault`, `PayoutDistributor`, `tINR` mock | `N15`, `N16`, `SIMULATED` badges | `US-E2`, NovaX ₹10L → ₹1L → ₹50k/30k/20k, Invariants #2, #9 |
| **Independent fork operating without payment** | Modules A, E | `AgreementManager.declareIndependent`, `RevenueVault` | `N6`; `independent` dashed grey edge | `US-E1`, NovaY ₹5L `NoAcceptedAgreement` revert |
| **Succession policy & challenge-windowed handover** | Module F | `SuccessionManager`, `ProjectRegistry`, GitHub App | `N8`, `N13`, `N14`; `succeeded-by` | `US-F1`, `US-F2`, Foundry Invariants #4, #5, #6 |
| **Simulated maintainer inactivity** | Modules F, I | Local Anvil `evm_increaseTime`, Succession Simulator | `N14` countdown, `DEMO` clock | `US-I1`, `US-F2` (+91d fast-forward + Attacker revert) |
| **Complete auditable project-family history** | Modules B, C, G | Event-sourced Indexer, `ExportAnchor` | All 31 event types, `N17`, `N18`, `N19` | `US-B1`, `US-B2`, `stateRoot(T)`, Live cache wipe & rebuild |
| **Never override open-source licences** | Modules D, E | Golden Rule enforcement, Licence Info Panel | `D9` disclaimer, `N6` independence | `US-D2`, `US-E1`, Non-Goals #4 & #5 |
| **Download & offline-verify any part of the system** | Module G | Export Center, `ExportAnchor`, `nosih verify` CLI | 8 scopes, 16 artifacts, `.nosihbundle` | `US-G1`, Air-gapped `nosih verify` exit code `0` |
| **Detailed view for every graph node & edge** | Module A, Sec. 4 | Graph API, Universal 9-Tab Inspector | All 19 nodes (`N1–N19`) & 9 edges | `US-A3`, Section 4.1–4.4, Time Machine panel rules |
| **Frictionless developer/judge onboarding** | Module I | Rust `.env` Paste-All Config Service | `I7` Onboarding modal, `I4` Persona Switcher | `US-I1`, `US-I2` (<15s paste-all validation + secret masking) |

---

## Appendix A: Smart Contract Surface, Storage & Event Specification

All smart contracts are written in Solidity (Foundry + OpenZeppelin `AccessControl`, `ReentrancyGuard`, `EIP712`, `MerkleProof`). Zero source code or large documents are stored on-chain; contracts store only immutable IDs, state enums, timestamps, signer addresses, IPFS CIDs, and 32-byte roots.

| Contract | Key External Functions | Access Control / Guards | On-Chain State Stored | Primary Emitted Events |
| :--- | :--- | :--- | :--- | :--- |
| **`ProjectRegistry`** | `registerProject(commitSha, fpRoot, cid, nonce)`<br>`registerFork(parentId, commitSha, fpRoot, cid)`<br>`anchorRelease(projectId, tag, fpRoot, cid)`<br>`setMaintainer(projectId, newMaintainer)` | `register*`: permissionless<br>`anchorRelease`: `onlyMaintainer`<br>`setMaintainer`: `onlySuccessionManager` | `projectId → {creator, maintainer, parentId, genesisCommit, latestFpRoot, status}` | `ProjectRegistered`, `ForkRegistered`, `ReleaseAnchored`, `MaintainerActivated` |
| **`AttributionRegistry`** | `publishSnapshot(projectId, releaseTag, merkleRoot, cid)`<br>`cosign(projectId, version, lineHash, sig)`<br>`contest(projectId, version, evidenceCid)` | `publishSnapshot`: `onlyMaintainer`<br>`cosign`: EIP-712 contributor match<br>`contest`: any bound contributor | `snapshots[projectId][version] → {merkleRoot, cid, publishedAt}`, `cosigned[key]` | `AttributionPublished`, `AttributionCosigned`, `AttributionContested` |
| **`ReuseClaims`** | `submitClaim(parentId, candidateRepoHash, evidenceCid, tier)`<br>`acknowledge(claimId)`<br>`dispute(claimId, counterEvidenceCid)` | `submitClaim`: attested scanner or reporter<br>`acknowledge`/`dispute`: candidate owner | `claims[claimId] → {parentId, repoHash, evidenceCid, tier, status, replyDeadline}` | `ReuseDetected`, `ReuseAcknowledged`, `ReuseDisputed` |
| **`AgreementManager`** | `propose(parentId, childId, bps, termsCid, termsHash)`<br>`accept(agreementId, sig)`<br>`decline(agreementId)`<br>`declareIndependent(parentId, childId, cid)`<br>`amend(agreementId, newCid, newHash, sigParent, sigChild)`<br>`terminate(agreementId)` | `accept`/`decline`/`declareIndependent`: child operator EIP-712<br>`amend`: bilateral EIP-712<br>`terminate`: either party + notice | `agreements[id] → {parentId, childId, state, currentVersion, bps, versions[n]}` | `AgreementProposed`, `AgreementAccepted`, `AgreementDeclined`, `IndependenceDeclared`, `AgreementAmended`, `AgreementTerminated` |
| **`RevenueVault`** | `payDirect(projectId, token, amount)`<br>`reportRevenue(projectId, amount, evidenceCid)`<br>`dispute(revenueEventId, reasonCid)`<br>`settle(revenueEventId)` | `payDirect`/`reportRevenue`: child operator<br>`dispute`: parent maintainer<br>`ReentrancyGuard` | `events[id] → {projectId, amount, mode, disputeEnd, status, settled}` | `RevenueReported`, `RevenueDisputed`, `DistributionExecuted` |
| **`PayoutDistributor`** | `loadRoot(distributionId, projectId, token, total, merkleRoot)`<br>`claim(distributionId, amount, proof)` | `loadRoot`: `onlyRevenueVault`<br>`claim`: valid Merkle proof + `ReentrancyGuard` | `distributions[id] → {merkleRoot, token, total, claimedTotal}`, `claimedBitmap[id]` | `PayoutClaimed` |
| **`SuccessionManager`** | `registerPolicy(projectId, policyHash, cid, successors, threshold, challengePeriod, maxVacation)`<br>`acceptRole(projectId)`<br>`ping(projectId)`<br>`setVacation(projectId, duration)`<br>`flagInactive(projectId)`<br>`challenge(projectId, evidenceCid)`<br>`claimMaintainer(projectId)` | `registerPolicy`/`ping`/`setVacation`: `onlyMaintainer`<br>`flagInactive`: permissionless<br>`claimMaintainer`: ordered eligible successor | `policies[projectId][v]`, `lastActive[projectId]`, `vacationUntil[projectId]`, `processes[id]` | `PolicyRegistered`, `PolicyAmended`, `HeartbeatPinged`, `VacationSet`, `InactivityFlagged`, `SuccessionChallenged`, `SuccessionCancelled`, `SuccessorClaimed` |
| **`ExportAnchor`** | `anchor(bundleRootHash, scopeTag)` | Permissionless | `anchors[bundleRootHash] → {anchorer, timestamp, scopeTag}` | `ExportGenerated` |

---

## Appendix B: Rebuildable PostgreSQL Cache Schema & Graph API Contract

PostgreSQL serves strictly as a disposable, rebuildable read cache materialized by the viem `getLogs` indexer from on-chain events plus IPFS documents.

### B.1 Off-Chain Cache Tables (11 Tables)

| Table | Primary Key & Core Columns | Rebuild Source |
| :--- | :--- | :--- |
| `projects` | `id (PK)`, `name`, `repo_url`, `licence`, `creator`, `maintainer`, `created_at`, `status` | `ProjectRegistry` logs + metadata CID |
| `edges` | `id (PK)`, `from_id`, `to_id`, `type`, `trust_level`, `evidence_cid`, `created_event` | Registry, CodeTrace, & Agreement events |
| `events` | `event_id (PK)`, `type`, `project_id`, `subject_id`, `actor`, `block_time`, `tx_hash`, `log_index`, `cid`, `payload_hash`, `prev_event`, `source` | All 8 contracts + GitHub App + CodeTrace |
| `contributors` | `wallet (PK)`, `github_handle`, `binding_proof_cid`, `handle_history_json` | Identity binding attestations |
| `attributions` | `(project_id, version) (PK)`, `merkle_root`, `cid`, `line_json`, `contested_at` | `AttributionRegistry` + IPFS JSON |
| `agreements` | `id (PK)`, `parent_id`, `child_id`, `state`, `current_version`, `bps`, `terms_cid` | `AgreementManager` logs + IPFS docs |
| `findings` | `id (PK)`, `parent_id`, `candidate_repo`, `tier`, `confidence`, `bundle_cid`, `status`, `reply_deadline` | `ReuseClaims` + CodeTrace Evidence Bundles |
| `fingerprints` | `(fingerprint_hash, project_id, file_path, release) (PK)` — inverted B-tree/GIN index | Stage 0 Fingerprint Manifests on IPFS |
| `revenue_events` | `id (PK)`, `project_id`, `amount`, `source`, `status`, `evidence_cid`, `dispute_end` | `RevenueVault` logs |
| `distributions` | `id (PK)`, `revenue_event_id`, `root`, `total`, `claimed_total` | `PayoutDistributor` logs |
| `successions` | `id (PK)`, `project_id`, `state`, `flagged_at`, `window_end`, `claimant`, `rejected_attempts_json` | `SuccessionManager` logs |

### B.2 Core Graph & Service API Endpoints

| Method & Path | Purpose | Determinism / Performance Contract |
| :--- | :--- | :--- |
| `GET /api/v1/graph?at=<ts>&view=<v>&filters=<json>` | Returns folded graph nodes, edges, trust levels, and `stateRoot(ts)` | Pure `fold(events <= ts)`; `< 250ms` p95 |
| `GET /api/v1/node/:id?at=<ts>` | Returns full 9-tab payload for any `N1–N19` node as of `ts` | Respects Time Machine `"Not yet created"` rules |
| `GET /api/v1/node/:id/log?at=<ts>&type=<t>&format=<json\|csv\|ndjson>` | Returns paginated or downloadable 8-column node event ledger | Truncates cleanly at `ts` when provided |
| `GET /api/v1/edge/:id?at=<ts>` | Returns edge metadata, trust level, evidence, and overlay agreement | Exact parity with Universal Inspector |
| `POST /api/v1/scan` | Triggers on-demand CodeTrace Stages 2–5 scan for `{parentId, repoUrl}` | Streams SSE stage progress; `< 15s` standard repo |
| `GET /api/v1/export/:scope` | Streams `.nosihbundle` or any of the 16 artifact formats with `manifest.json` | Rate-limited; enforces privacy redaction rules |
| `POST /api/v1/config/env-paste` | Rust `.env` ingestion endpoint; validates keys & probes live services | Returns masked status map in `< 3s`; 0 secret logging |

---

## Appendix C: CodeTrace Signal Matrix, Manifest Schema & Evaluation Corpus

### C.1 Complete 12-Signal Detection Matrix (`S1`–`S12`)

| ID | Signal Name | Mechanism | Patterns Caught | Reliability Weight ($w_i$) | False-Positive Risk | Hackathon Scope |
| :---: | :--- | :--- | :--- | :---: | :--- | :---: |
| **S1** | Fork Graph | GitHub/GitLab fork relationship & network API | `R1` | Metadata (`L3`) | Very Low | Included (P0) |
| **S2** | Shared Commit SHAs | Identical Git commit hashes in both histories | `R2`, `R3` | `0.99` | Near Zero | Included (P0) |
| **S3** | Exact File Hash | SHA-256 after line-ending normalization | `R4`, `R5` | `0.80` | Low (boilerplate filtered) | Included (P0) |
| **S4** | Normalized Token Hash | Hash after stripping whitespace, comments, formatting | `R4`, `R7` | `0.75` | Low | Included (P0) |
| **S5** | Winnowing Fingerprints | MOSS-style k-gram (`k=12, w=10`) token hashes | `R4`, `R6`, `R7` | `0.70` | Low–Medium | Included (P0) |
| **S6** | AST Structural Hash | Tree-sitter syntax tree hash with identifiers erased | `R7` | `0.60` | Medium (min-size guard) | Included (TS/JS P0) |
| **S7** | Function-Level Hash | Per-function normalized token & AST hash | `R6` | `0.60` | Medium (2nd-signal `<30` LOC) | Included (P1) |
| **S8** | Semantic Embedding | Code-embedding cosine vector similarity | `R9`, heavy refactors | `0.15` | High (never used alone) | Deferred (P2) |
| **S9** | Dependency Manifests | `package.json`, `go.mod`, `Cargo.toml`, lockfiles, SBOM | `R8` | `0.80` (for `depends-on`) | Low | Included (P0) |
| **S10** | Textual Markers | Copyright headers, NOTICE, rare error codes (`NOVA_ERR_*`) | `R4`–`R7` | `0.50` | Low | Included (P0) |
| **S11** | Published Artifacts | Package tarballs, OCI container layer digests, build hashes | `R5`, `R8` | `0.80` | Low | Included (P1) |
| **S12** | Author Metadata | Parent commit author names/emails in candidate log | `R2`, `R3` | Corroborating only | Medium (forgeable) | Included (P1) |

### C.2 Canonical Fingerprint Manifest Schema (`nosih.fingerprint/1`)

```json
{
  "schema": "nosih.fingerprint/1",
  "projectId": "0x7a2f...c91",
  "release": "v1.2.0",
  "commit": "e4b1...9d0",
  "scannerVersion": "codetrace-0.4.2",
  "params": { "k": 12, "w": 10, "normaliser": "nosih-norm/3", "hash": "sha256" },
  "commits": { "count": 1842, "merkleRoot": "0x51aa..." },
  "files": [
    {
      "path": "src/core/scheduler.ts",
      "class": "source",
      "exactHash": "0x3c9e...",
      "tokenHash": "0x81d2...",
      "astHash": "0xa0f7...",
      "winnow": ["0x12ab...", "0x77c0..."],
      "functions": [{ "name": "scheduleTask", "astHash": "0x9b11...", "loc": 34 }],
      "uniqueness": 0.97,
      "primaryAuthors": ["alice"]
    }
  ],
  "dependencies": ["..."],
  "textMarkers": ["Copyright (c) Nova Contributors", "NOVA_ERR_0042"],
  "merkleRoot": "0xd4e8..."
}
```

### C.3 Controlled Mutation Benchmark & Honest Limits

| Mutation / Edge Case | Expected CodeTrace Classification | System Honesty & Handling Rule |
| :--- | :--- | :--- |
| Exact copy, Git history stripped | `S3`, `S4`, `S5` hit → Tier `A`/`B` | Direction resolved via earlier on-chain manifest timestamp |
| All identifiers renamed (`NovaW`) | `S4` (partial), `S5`, `S6` hit → Tier `B` | Side-by-side diff highlights renamed identifiers transparently |
| Reformatted & comments stripped | `S4`, `S5`, `S6` hit → Tier `B` | Whitespace/comment-invariant token normalizer preserves match |
| Functions reordered across files | `S5`, `S6`, `S7` hit → Tier `B`/`C` | Function-level alignment matches independent of file order |
| 50% of files deleted | Weighted containment ~50% → Tier `B` | Containment measures share of parent present inside candidate |
| Single folder vendored (`NovaV`) | Directory-level `vendors` → Tier `B`/`C` | Creates `N4` Vendored Component node inside host project |
| Two repos copying a third source | `"Common ancestor: X"` → Tier `F` | Direction stage prevents false parent/child attribution |
| Unrelated repository (20-repo set) | `< 3%` containment → Tier `F: Cleared` | Target `0%` false-positive rate; logged as cleared |
| Heavy obfuscation / AI rewrite / cross-language port | Low confidence (`S8` only) → Tier `D` or none | Labelled *"no evidence found"*, never *"clean"* or *"violation"* |
| Private repositories | Invisible to public crawlers | Only discoverable if owner runs local `nosih scan` CLI (`D7`) |

---

## Appendix D: 6-Minute Demo Script & Phased Delivery Plan

| Time | Demo Beat | Active Modules & Visible Verification |
| :---: | :--- | :--- |
| **0:00** | Hook: *"Git copies code. It does not copy credit, funding, or continuity."* | Title overlay + 4-link continuity chain |
| **0:30** | Register **Nova** (`N1`) with 3 co-signed contributors & Succession Policy (`N13`) | `C1`, `C5`, `D1`, `F1` — Graph appears; fingerprint root anchored |
| **1:15** | Register forks **NovaX**, **NovaY**, **NovaZ** | `A1`, `A2`, `C1` — Family graph branches; NovaX turns `L3 Verified` |
| **1:45** | **CodeTrace Live Scan:** Paste **NovaW** URL + unrelated control repo | `D2`, `D5`, `D6` — Dashed orange `N3` (Tier B, 62%) + side-by-side diff; control *Cleared* |
| **2:45** | **NovaX** signs 10% agreement (`E2`); **NovaY** declares independence (`N6`) | `E1`, `E2` — Animated green `funds (10%)` edge vs dashed grey `independent` edge |
| **3:15** | Trigger simulated ₹10,00,000 (`tINR`) on NovaX; attempt ₹5,00,000 on NovaY | `E5–E9` — ₹1,00,000 splits to ₹50k/₹30k/₹20k (`SIMULATED` badge); NovaY reverts `NoAcceptedAgreement` |
| **4:00** | Fast-forward Demo Clock `+91d`; flag inactivity; Attacker reverts; **Dev A** claims | `F6–F10`, `I4`, `I6` — Countdown, logged Attacker revert, Dev A activated + GitHub handover |
| **4:45** | Trigger second ₹10,00,000 revenue event post-succession | `E7`, `F9` — Pays contributors cleanly; proves unbroken continuity |
| **5:10** | **Time Machine:** Rewind pre-forks, play forward, open Before-vs-After diff | `B1–B5`, `B7` — Folded graph + `stateRoot(T)` + client-side IPFS/EIP-712 verification |
| **5:40** | **Export Center:** Download `.nosihbundle` & run `nosih verify` in terminal | `G` — Terminal exits `0` confirming all hashes, signatures, and Merkle proofs offline |

**Phased Implementation Roadmap:** **Phase 1 (Skeleton):** `C1`, `A1`, `A2`, `I7` (Rust `.env` paste-all) → **Phase 2 (Consent & Money):** `E1–E9`, `C2–C5` → **Phase 3 (Continuity):** `F1–F10` → **Phase 4 (History & Panels):** `B1–B5`, `A3–A5`, Section 4 → **Phase 5 (CodeTrace):** `D1`, `D2`, `D5`, `D6` → **Phase 6 (Exports & Demo Polish):** Module G, `I4`, `I6`, backup video → **Phase 7 (Stretch):** `H1–H3`, 3D toggle, `F11` council fallback.
