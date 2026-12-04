# 02. System Architecture & Smart Contracts

## High-Level Architecture
```
Users & Wallets ──▶ React + TypeScript Frontend (3D/2D Graph, Time Machine, Inspector)
                         │                         │ EIP-712 Signatures & Txs
                         ▼                         ▼
                    Graph API (Read) ◄── Indexer ◄── Smart Contracts (Anvil / Sepolia / Base)
                         │                ▲                   ▲
                         ▼                │ Logs              │ Attestations
                   PostgreSQL Cache  CodeTrace Workers ── GitHub App (Probot/Octokit)
                         │                │
                         ▼                ▼
                    IPFS Pinning (Pinata / Kubo): Agreements, Manifests, Evidence Bundles
```

*Note: PostgreSQL is strictly a rebuildable read cache. Wiping the database allows full deterministic reconstruction from on-chain logs + IPFS CIDs.*

## Stack Breakdown
- **Smart Contracts:** Solidity + Foundry + OpenZeppelin (`AccessControl`, `ReentrancyGuard`, `EIP712`, `MerkleProof`)
- **Frontend:** React, TypeScript, React Flow (2D DAG), `react-force-graph-3d` / Three.js (3D Universe), wagmi + viem
- **Code Analysis:** Tree-sitter (AST parsing), Winnowing k-gram fingerprinter, Node.js/TypeScript workers
- **Storage & Bridge:** IPFS (Pinata + backup pin), GitHub App (Probot/Octokit), Software Heritage archive lookups

## Eight Core Smart Contracts
| Contract | Primary Responsibility | On-Chain State Stored |
| :--- | :--- | :--- |
| `ProjectRegistry` | Registers root projects & forks with permanent `projectId = keccak256(creator, genesisCommit, root, nonce)` | Project IDs, parent links, current maintainer, release roots |
| `AttributionRegistry` | Publishes versioned contributor weight snapshots & records EIP-712 co-signatures | Snapshot Merkle roots, IPFS CIDs, co-sign bitmaps |
| `ReuseClaims` | Anchors CodeTrace evidence bundles and manages the 14-day right-of-reply lifecycle | Parent ID, candidate repo hash, evidence CID, tier, status |
| `AgreementManager` | Manages voluntary revenue agreements (`Proposed → Accepted → Active → Amended → Terminated`) | Agreement versions, terms hashes, dual EIP-712 signatures |
| `RevenueVault` | Receives on-chain payments or attested revenue reports (with dispute window) and computes shares | Revenue events, vault balances, dispute deadlines |
| `PayoutDistributor` | Splits parent shares among contributors via pull-based Merkle claims | Distribution Merkle roots, claimed status per leaf |
| `SuccessionManager` | Enforces maintainer heartbeat, vacation mode, inactivity flags, challenge windows, and handovers | Policy hashes, ordered successors, timers, succession state |
| `ExportAnchor` | Timestamps `.olbundle` manifest root hashes for offline auditability | Bundle root hashes & block timestamps |

## Event-Sourced Truth
Every action emits a canonical event (`ProjectRegistered`, `ForkRegistered`, `ReuseDetected`, `AgreementAccepted`, `IndependenceDeclared`, `RevenueReported`, `DistributionExecuted`, `InactivityFlagged`, `MaintainerActivated`, etc.).
- `graph(T) = fold(events where timestamp ≤ T)`
- Allows exact historical state reconstruction without mutating immutable blockchain history.
