# 05. Maintainer Succession, Time Machine & Portable Exports

## Module C: Deterministic Maintainer Succession
Prevents critical open-source projects from dying—or being hijacked—when a sole maintainer goes silent.

### Succession State Machine
```
Active ──(inactivity ≥ threshold)──▶ Inactivity Flagged ──▶ Challenge Window (14d) ──▶ Claimable ──▶ Activated
  ▲                                                                │
  └────────────────────── Maintainer ping() / Dispute ─────────────┘ (cancels & resets)
```

### Continuity Safeguards
- **Pre-Designated Policy:** Original maintainer signs an IPFS policy naming ordered successors (e.g., `1. Dev A`, `2. Dev B`) or an `M-of-N` council, plus inactivity threshold (e.g., `90 days`) and challenge window (`14 days`).
- **Proof-of-Life Signals:** On-chain `ping()` heartbeats, GitHub App attestations (merged PRs, releases), and **Vacation Mode** (bounded pause to prevent false alarms).
- **Attack Resistance:** If an unauthorized address calls `claimMaintainer()`, the smart contract reverts immediately (`NotDesignatedSuccessor`) and logs the rejected takeover attempt.
- **Seamless Continuity:** Upon valid activation, on-chain admin updates, the GitHub App executes repository admin transfer, and **all existing OpenFund agreements continue uninterrupted**.

## Module D: Event-Sourced Time Machine
- **History Rail:** Vertical chronological log of every event with block timestamp, actor, tx hash, and IPFS CID.
- **Time Rewind:** Scrub to any date `T` to recompute `graph(T) = fold(events ≤ T)`. Nodes and agreements created after `T` cleanly disappear; detail panels display `"Not yet created"`.
- **Before vs. After Diff:** Highlights added nodes (green), amended agreements (amber), and terminated links (red) between any two timestamps.

## Module E: Portable Export Center (`.olbundle`)
Projects are never locked into OpenLineage servers. Users can export a cryptographically verifiable `.olbundle` archive:
```text
nova-family-2026-12-04.olbundle
├── manifest.json          # SHA-256 hashes of every file + on-chain anchored root
├── graph/                 # graph.json, graph.graphml, family.svg
├── events/                # events.ndjson, events.csv
├── projects/              # Per-project metadata, fingerprint manifests, attribution snapshots
├── agreements/            # Human PDFs, machine JSONs, EIP-712 signature proofs
├── succession/            # Signed policy & transition logs
├── evidence/              # CodeTrace match tables, diffs, reproduce.sh
├── money/                 # Revenue events & payout distribution CSVs
└── verify/verify.sh       # Offline CLI verifier (recomputes hashes & recovers signers)
```
