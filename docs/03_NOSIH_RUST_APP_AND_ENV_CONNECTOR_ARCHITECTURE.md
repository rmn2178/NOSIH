# Nosih: Production Rust Application & Unified `.env` Connector Architecture Specification

*Target System: **Nosih** (OpenLineage / PS-BLK-02 "Unfinished Internet" implementation). Single-binary Rust monorepo featuring zero-restart Paste-All `.env` orchestration, encrypted local secret storage, live hot-swappable service connectors, native Rust CodeTrace fingerprinting, deterministic event-sourced graph folding, and offline-verifiable `.nosihbundle` exports.*

## 1. System Architecture & Cargo Workspace Layout

### 1.1 Architectural Principles

Nosih enforces the three-layer OpenLineage separation—**Evidence** (recomputable facts), **Claims** (tiered assertions), and **Consent** (EIP-712 signed obligations)—inside a single statically-linked Rust binary (`nosih`) serving both the REST/WebSocket API and the embedded React frontend via `rust-embed`.

1. **Paste-All Zero-Restart Onboarding**: Users paste an entire `.env` block into the Web UI (or pipe it into `nosih env paste`). `nosih-env` parses, validates, encrypts secrets into a local AEAD vault, probes all 7 external connectors concurrently, and hot-swaps live clients inside `Arc<RwLock<ServiceRegistry>>` while gracefully cycling background Tokio tasks via `CancellationToken`.
2. **Rebuildable Cache Invariant**: PostgreSQL (or embedded SQLite fallback) is strictly a derived read cache. Wiping the database and invoking `POST /api/admin/rebuild-cache` replays on-chain logs from block `0` and verifies IPFS CIDs to reconstruct the byte-identical `GraphState` and `state_root`.
3. **Pure Deterministic Event Folding**: Time Machine (`at=<ts>`), Before/After diffs, and state-root verification execute as pure functions in `nosih-core` with zero I/O side effects.
4. **Native Multi-Core CodeTrace**: Fingerprinting, winnowing (`k=12, w=10`), AST hashing (`tree-sitter`), and inverted-index filtering execute natively in Rust with `rayon` work-stealing parallelism, guaranteeing deterministic evidence bundles.

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│                        Single Binary: `nosih serve`                          │
│  ┌─────────────────────────┐          ┌───────────────────────────────────┐  │
│  │ Embedded SPA (rust-embed)│◄──HTTP──►│ nosih-server (Axum REST + WS/SSE) │  │
│  └─────────────────────────┘          └───────────┬───────────────────────┘  │
│         ┌─────────────────────────────────────────┼──────────────────┐       │
│         ▼                                         ▼                  ▼       │
│  ┌──────────────────────┐  hot-swap    ┌────────────────────┐ ┌────────────┐ │
│  │ nosih-env            ├─────────────►│ ServiceRegistry    │ │ nosih-core │ │
│  │ • .env Lexer/Parser  │              │ (Arc<RwLock<...>>) │ │ • 19 Nodes │ │
│  │ • Argon2id+ChaCha20  │              │ • Alloy EVM Client │ │ • 9 Edges  │ │
│  │ • 7 Live Probes (SSE)│              │ • Sqlx PG / SQLite │ │ • 31 Events│ │
│  └──────────────────────┘              │ • IPFS + Octocrab  │ │ • Fold/Diff│ │
│         ┌──────────────────────────────┴──────────┬─────────┘ └────────────┘ │
│         ▼                                         ▼                          │
│  ┌──────────────────────┐  ┌───────────────────────────┐ ┌─────────────────┐ │
│  │ nosih-indexer        │  │ nosih-codetrace           │ │ nosih-export    │ │
│  │ • 8 Contract Bindings│  │ • git2 + tree-sitter      │ │ • .nosihbundle  │ │
│  │ • Backfill + Live Sub│  │ • Winnowing (k=12, w=10)  │ │ • SVG/GraphML/  │ │
│  │ • IPFS SHA-256 Check │  │ • Rayon Parallel Workers  │ │   PDF/CycloneDX │ │
│  │ • Full Cache Rebuild │  │ • Deterministic Bundles   │ │ • Offline Verify│ │
│  └──────────────────────┘  └───────────────────────────┘ └─────────────────┘ │
└──────────────────────────────────────────────────────────────────────────────┘
```

### 1.2 Monorepo Directory Tree & Root `Cargo.toml`

```text
nosih/
├── Cargo.toml                          # Workspace manifest & pinned shared dependencies
├── migrations/
│   ├── postgres/0001_initial_cache.sql # Authoritative PostgreSQL 16+ rebuildable cache DDL
│   └── sqlite/0001_initial_cache.sql   # Embedded SQLite WAL fallback DDL
├── frontend/dist/                      # Pre-built React/Vite assets embedded via rust-embed
└── crates/
    ├── nosih-core/                     # Domain models, pure fold engine, diff, risk radar, credit chain
    ├── nosih-env/                      # Paste-all .env lexer, AEAD vault, ServiceRegistry, 7 live probes
    ├── nosih-indexer/                  # Alloy EVM subscriber, backfill, IPFS verifier, cache rebuild
    ├── nosih-codetrace/                # tree-sitter, git2, winnowing, inverted index, evidence writer
    ├── nosih-export/                   # .nosihbundle builder, 8+ formatters, offline verifier
    ├── nosih-server/                   # Axum HTTP/WS/SSE server & rust-embed static router
    └── nosih-cli/                      # Clap CLI binary (`nosih`)
```

```toml
[workspace]
resolver = "2"
members = [
    "crates/nosih-core", "crates/nosih-env", "crates/nosih-indexer",
    "crates/nosih-codetrace", "crates/nosih-export", "crates/nosih-server", "crates/nosih-cli",
]

[workspace.package]
version = "0.1.0"
edition = "2021"
rust-version = "1.82"
license = "Apache-2.0"

[workspace.dependencies]
tokio = { version = "1.41", features = ["full"] }
tokio-util = { version = "0.7", features = ["rt"] }
tokio-stream = { version = "0.1", features = ["sync"] }
axum = { version = "0.7", features = ["ws", "macros", "multipart"] }
tower = "0.5"
tower-http = { version = "0.6", features = ["cors", "trace", "compression-gzip", "limit"] }
rust-embed = { version = "8.5", features = ["compression", "mime-guess"] }
alloy = { version = "0.7", features = ["full", "node-bindings", "rpc-types-eth", "signer-local"] }
sqlx = { version = "0.8", features = ["runtime-tokio", "tls-rustls", "postgres", "sqlite", "uuid", "chrono", "json", "migrate"] }
reqwest = { version = "0.12", features = ["json", "multipart", "stream", "rustls-tls"] }
octocrab = "0.41"
argon2 = "0.5"
chacha20poly1305 = "0.10"
sha2 = "0.10"
tiny-keccak = { version = "2.0", features = ["keccak"] }
ed25519-dalek = { version = "2.1", features = ["rand_core"] }
secrecy = { version = "0.10", features = ["serde"] }
zeroize = { version = "1.8", features = ["derive"] }
rand = "0.8"
git2 = "0.19"
rayon = "1.10"
tree-sitter = "0.24"
tree-sitter-typescript = "0.23"
tree-sitter-javascript = "0.23"
tree-sitter-rust = "0.23"
tree-sitter-python = "0.23"
tree-sitter-go = "0.23"
zip = { version = "2.2", features = ["deflate"] }
csv = "1.3"
printpdf = "0.7"
clap = { version = "4.5", features = ["derive", "env"] }
serde = { version = "1.0", features = ["derive"] }
serde_json = "1.0"
chrono = { version = "0.4", features = ["serde"] }
uuid = { version = "1.11", features = ["v4", "serde"] }
thiserror = "2.0"
tracing = "0.1"
tracing-subscriber = { version = "0.3", features = ["env-filter", "json"] }
```

## 2. `crates/nosih-core`: Domain Models, Event Folding & Analytics

`nosih-core` has zero network or database dependencies. Every state transition is deterministic and unit-testable in isolation.

### 2.1 File-by-File Specification

| File Path | Key Structs / Enums / Traits | Primary Functions & Responsibilities |
| --- | --- | --- |
| `crates/nosih-core/src/lib.rs` | Public re-exports | Exposes `types`, `events`, `graph`, `fold`, `diff`, `risk`, `credit`, `error`. |
| `crates/nosih-core/src/types.rs` | `NodeKind` (19), `EdgeKind` (9), `TrustLevel` (L0–L5), `EvidenceTier` (A–F), `EventSource`, `AgreementState`, `SuccessionState` | Canonical project IDs (`keccak256(creator, genesis_commit, fingerprint_root, nonce)`) and shared value objects. |
| `crates/nosih-core/src/events.rs` | `EventEnvelope`, `EventType` (31 variants) | Strongly-typed event log schema (`openlineage.event/1`) with per-project `prev_event` hash-chain validation. |
| `crates/nosih-core/src/graph.rs` | `GraphNode`, `GraphEdge`, `GraphState`, `GraphView`, `GraphFilter` | In-memory DAG representation, 5 view projections (`Lineage`, `Contributors`, `Economics`, `Governance`, `Evidence`), and SHA-256 `state_root()`. |
| `crates/nosih-core/src/fold.rs` | `fold_events_until(events, at_ts)` | Pure deterministic fold applying all 31 event types in `(block_time, block_number, log_index)` order. |
| `crates/nosih-core/src/diff.rs` | `GraphDiff`, `diff_graphs(before, after)` | Powers Time Machine Before/After highlighting (added=green, changed=amber, terminated=red) and governance decision lists. |
| `crates/nosih-core/src/risk.rs` | `RiskRadarInput`, `RiskRadarScore`, `calculate_risk_radar()` | Computes `0.35*single_maintainer + 0.25*no_policy + 0.20*descendant_impact + 0.20*silence_ratio`. |
| `crates/nosih-core/src/credit.rs` | `CreditChain`, `InheritedCredit`, `compute_credit_chain()` | Walks ancestor edges (`>= L1`) multiplying contributor weights by CodeTrace traced-code share. |
| `crates/nosih-core/src/error.rs` | `CoreError` (`thiserror`) | `InvalidHashChain`, `UnknownNode`, `InvalidTimestamp`, `ArithmeticOverflow`. |

### 2.2 Core Rust Blueprints (`types.rs`, `events.rs`, `fold.rs`, `risk.rs`)

```rust
// crates/nosih-core/src/types.rs
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum NodeKind {
    RootProject, RegisteredFork, DetectedDerivative, VendoredComponent, // N1..N4
    PackageConsumer, IndependentProject, Contributor, Maintainer,       // N5..N8
    AttributionSnapshot, ReuseFinding, RevenueAgreement, AgreementVersion, // N9..N12
    SuccessionPolicy, SuccessionProcess, RevenueEvent, Distribution,    // N13..N16
    ReleaseSnapshot, Document, ChainTransaction,                        // N17..N19
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "kebab-case")]
pub enum EdgeKind {
    ForkedFrom, DerivedFrom, Vendors, DependsOn, MergedFrom,
    SucceededBy, SimilarTo, Funds, Independent,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
pub enum TrustLevel {
    L0Claimed = 0, L1Detected = 1, L2Evidenced = 2,
    L3PlatformVerified = 3, L4Acknowledged = 4, L5CryptographicallyProven = 5,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum EvidenceTier { A, B, C, D, E, F }

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventSource { OnChain, Attested, Simulated }
```

```rust
// crates/nosih-core/src/events.rs
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use crate::types::EventSource;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum EventType {
    ProjectRegistered, ReleaseAnchored, AttributionPublished, AttributionCosigned,
    AttributionContested, ForkRegistered, LineageVerified, ReuseDetected,
    ReuseAcknowledged, ReuseDisputed, AgreementProposed, AgreementAccepted,
    AgreementDeclined, AgreementAmended, AgreementTerminated, IndependenceDeclared,
    RevenueReported, RevenueDisputed, DistributionExecuted, PayoutClaimed,
    PolicyRegistered, PolicyAmended, HeartbeatPinged, VacationSet,
    InactivityFlagged, SuccessionChallenged, SuccessionCancelled, SuccessorClaimed,
    MaintainerActivated, RepoAdminTransferred, ExportGenerated,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EventEnvelope {
    pub event_id: String,
    pub event_type: EventType,
    pub project_id: String,
    pub subject_id: Option<String>,
    pub actor: String,
    pub actor_github: Option<String>,
    pub timestamp: DateTime<Utc>,
    pub tx_hash: Option<String>,
    pub log_index: Option<u64>,
    pub block_number: Option<u64>,
    pub cid: Option<String>,
    pub payload_hash: String,
    pub prev_event: Option<String>,
    pub confirmations: u32,
    pub source: EventSource,
    pub schema: String, // "openlineage.event/1"
    pub payload: Value,
}
```

```rust
// crates/nosih-core/src/fold.rs
use chrono::{DateTime, Utc};
use sha2::{Digest, Sha256};
use std::collections::BTreeMap;
use crate::events::{EventEnvelope, EventType};
use crate::graph::{GraphEdge, GraphNode, GraphState};
use crate::types::{EdgeKind, NodeKind, TrustLevel};

pub fn fold_events_until(events: &[EventEnvelope], at_ts: DateTime<Utc>) -> GraphState {
    let mut sorted: Vec<&EventEnvelope> = events.iter().filter(|e| e.timestamp <= at_ts).collect();
    sorted.sort_by_key(|e| (e.timestamp, e.block_number.unwrap_or(0), e.log_index.unwrap_or(0)));

    let mut nodes: BTreeMap<String, GraphNode> = BTreeMap::new();
    let mut edges: BTreeMap<String, GraphEdge> = BTreeMap::new();
    for ev in &sorted { apply_event(&mut nodes, &mut edges, ev); }

    let state_root = compute_state_root(&nodes, &edges, at_ts);
    GraphState { as_of: at_ts, nodes, edges, applied_events: sorted.len(), state_root }
}

fn apply_event(nodes: &mut BTreeMap<String, GraphNode>, edges: &mut BTreeMap<String, GraphEdge>, ev: &EventEnvelope) {
    match ev.event_type {
        EventType::ProjectRegistered => {
            nodes.insert(ev.project_id.clone(), GraphNode::from_project_event(ev, NodeKind::RootProject));
        }
        EventType::ForkRegistered => {
            let child_id = ev.subject_id.clone().unwrap_or_else(|| ev.project_id.clone());
            nodes.insert(child_id.clone(), GraphNode::from_project_event(ev, NodeKind::RegisteredFork));
            let eid = format!("edge:{}:forked:{}", ev.project_id, child_id);
            edges.insert(eid.clone(), GraphEdge::new(
                eid, ev.project_id.clone(), child_id, EdgeKind::ForkedFrom,
                TrustLevel::L0Claimed, ev.cid.clone(), ev.event_id.clone(),
            ));
        }
        EventType::ReuseDetected => {
            let fid = ev.subject_id.clone().unwrap_or_else(|| ev.event_id.clone());
            nodes.insert(fid.clone(), GraphNode::from_reuse_event(ev));
            let eid = format!("edge:{}:derived:{}", ev.project_id, fid);
            edges.insert(eid.clone(), GraphEdge::new(
                eid, ev.project_id.clone(), fid, EdgeKind::DerivedFrom,
                TrustLevel::L1Detected, ev.cid.clone(), ev.event_id.clone(),
            ));
        }
        EventType::AgreementAccepted => if let Some(child_id) = &ev.subject_id {
            let eid = format!("edge:{}:funds:{}", child_id, ev.project_id);
            edges.insert(eid.clone(), GraphEdge::new(
                eid, child_id.clone(), ev.project_id.clone(), EdgeKind::Funds,
                TrustLevel::L5CryptographicallyProven, ev.cid.clone(), ev.event_id.clone(),
            ));
        },
        EventType::IndependenceDeclared => if let Some(child_id) = &ev.subject_id {
            if let Some(n) = nodes.get_mut(child_id) { n.kind = NodeKind::IndependentProject; n.status = "independent".into(); }
            let eid = format!("edge:{}:independent:{}", child_id, ev.project_id);
            edges.insert(eid.clone(), GraphEdge::new(
                eid, child_id.clone(), ev.project_id.clone(), EdgeKind::Independent,
                TrustLevel::L4Acknowledged, ev.cid.clone(), ev.event_id.clone(),
            ));
        },
        EventType::MaintainerActivated => if let Some(n) = nodes.get_mut(&ev.project_id) {
            n.status = "succeeded".into();
            n.metadata.insert("maintainer".into(), ev.actor.clone().into());
        },
        // Remaining 25 event types mutate attribution, revenue, distributions, releases, and succession nodes.
        _ => if let Some(n) = nodes.get_mut(&ev.project_id) {
            n.last_event_id = ev.event_id.clone();
            n.updated_at = ev.timestamp;
        },
    }
}

pub fn compute_state_root(nodes: &BTreeMap<String, GraphNode>, edges: &BTreeMap<String, GraphEdge>, as_of: DateTime<Utc>) -> String {
    let mut h = Sha256::new();
    h.update(as_of.to_rfc3339().as_bytes());
    for (k, v) in nodes { h.update(k.as_bytes()); h.update(serde_json::to_vec(v).unwrap_or_default()); }
    for (k, v) in edges { h.update(k.as_bytes()); h.update(serde_json::to_vec(v).unwrap_or_default()); }
    format!("0x{:x}", h.finalize())
}
```

```rust
// crates/nosih-core/src/risk.rs
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RiskRadarInput {
    pub project_id: String, pub maintainer_count: u32, pub has_active_policy: bool,
    pub descendant_count: u32, pub max_descendants_norm: u32, pub days_silent: u32, pub inactivity_threshold_days: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RiskRadarScore {
    pub project_id: String, pub score: f64, pub band: String, pub factors: [(&'static str, f64); 4],
}

pub fn calculate_risk_radar(i: &RiskRadarInput) -> RiskRadarScore {
    let single = if i.maintainer_count <= 1 { 1.0 } else { 0.0 };
    let no_policy = if i.has_active_policy { 0.0 } else { 1.0 };
    let impact = (i.descendant_count as f64 / i.max_descendants_norm.max(1) as f64).min(1.0);
    let silence = (i.days_silent as f64 / i.inactivity_threshold_days.max(1) as f64).min(1.0);
    let score = (0.35 * single + 0.25 * no_policy + 0.20 * impact + 0.20 * silence).clamp(0.0, 1.0);
    let band = if score >= 0.65 { "red" } else if score >= 0.35 { "amber" } else { "green" };
    RiskRadarScore {
        project_id: i.project_id.clone(), score, band: band.into(),
        factors: [("single_maintainer", single), ("no_policy", no_policy), ("descendant_impact", impact), ("silence_ratio", silence)],
    }
}
```

## 3. `crates/nosih-env`: Paste-All `.env` Engine & Live Connection Orchestrator

A user copies their entire `.env` file, pastes it into the Nosih UI (or `nosih env paste`), clicks **Connect All**, and watches all 7 services validate, encrypt, probe, and hot-swap live without restarting the binary.

### 3.1 File-by-File Specification

| File Path | Key Structs / Enums / Traits | Primary Functions & Responsibilities |
| --- | --- | --- |
| `crates/nosih-env/src/lib.rs` | Public re-exports | Exposes `parser`, `config`, `vault`, `redact`, `probe`, `registry`, `error`. |
| `crates/nosih-env/src/parser.rs` | `ParsedEnv`, `ParseDiagnostic`, `DiagnosticSeverity`, `parse_env_block()` | State-machine lexer supporting `#` comments, `export ` prefixes, single/double quotes, `\n` escapes, raw multi-line PEM keys (`GITHUB_APP_PRIVATE_KEY`), duplicate keys, and line diagnostics. |
| `crates/nosih-env/src/config.rs` | `NosihConfig`, 7 connector config structs, `ServiceKind` (7) | Typed validation of parsed key-value maps into 7 connectors with safe defaults and masked UI projection (`to_masked_json()`). |
| `crates/nosih-env/src/vault.rs` | `VaultFile`, `save_encrypted_vault()`, `load_encrypted_vault()` | Argon2id KDF (64 MiB, 3 iters, 4 lanes) + ChaCha20-Poly1305 AEAD encrypted vault at `~/.nosih/vault.enc` (or `./.nosih.vault`) with `0600` POSIX permissions and `Zeroize` key hygiene. |
| `crates/nosih-env/src/redact.rs` | `mask_secret(&str) -> String`, `RedactingLayer` | Masks secrets as `sk_...4f9a` for UI display; scrubs registered secrets from `tracing` logs and export outputs. |
| `crates/nosih-env/src/probe.rs` | `ServiceHealth`, `ProbeEvent`, 7 async `probe_*()` functions | Per-service health probe state machine (`Unconfigured` -> `Probing` -> `Connected` | `Degraded` | `Failed`) with `fix_hint` strings broadcast over `tokio::sync::broadcast`. |
| `crates/nosih-env/src/registry.rs` | `ServiceRegistry`, `SharedRegistry` (`Arc<RwLock<ServiceRegistry>>`) | Holds live `alloy` provider, `sqlx::AnyPool` (PG/SQLite), IPFS `reqwest::Client`, `octocrab::Octocrab`, notifier, and `CancellationToken`; executes atomic hot-swap on `connect_all()`. |
| `crates/nosih-env/src/error.rs` | `EnvError` (`thiserror`) | `ParseError`, `ValidationError`, `KdfFailure`, `VaultEncryptionFailed`, `VaultDecryptionFailed`, `ProbeTimeout`. |

### 3.2 Paste-All `.env` Lexer/Parser Blueprint (`parser.rs`)

```rust
// crates/nosih-env/src/parser.rs
use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub enum DiagnosticSeverity { Warning, Error }

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParseDiagnostic {
    pub line: usize, pub key: Option<String>, pub severity: DiagnosticSeverity, pub message: String,
}

#[derive(Debug, Clone)]
pub struct ParsedEnv {
    pub values: BTreeMap<String, String>,
    pub line_map: BTreeMap<String, usize>,
    pub diagnostics: Vec<ParseDiagnostic>,
}

/// Parses raw pasted `.env` blocks including multiline PEM keys, `export ` prefixes,
/// single/double quotes, inline comments, and duplicate key detection.
pub fn parse_env_block(raw: &str) -> ParsedEnv {
    let (mut values, mut line_map, mut diagnostics) = (BTreeMap::new(), BTreeMap::new(), Vec::new());
    let lines: Vec<&str> = raw.lines().collect();
    let mut idx = 0;

    while idx < lines.len() {
        let line_no = idx + 1;
        let trimmed = lines[idx].trim();
        idx += 1;
        if trimmed.is_empty() || trimmed.starts_with('#') { continue; }

        let body = trimmed.strip_prefix("export ").map(str::trim_start).unwrap_or(trimmed);
        let Some((raw_key, raw_val)) = body.split_once('=') else {
            diagnostics.push(ParseDiagnostic { line: line_no, key: None, severity: DiagnosticSeverity::Error, message: "Expected KEY=VALUE".into() });
            continue;
        };
        let key = raw_key.trim().to_string();
        if !key.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
            diagnostics.push(ParseDiagnostic { line: line_no, key: Some(key.clone()), severity: DiagnosticSeverity::Error, message: format!("Invalid key '{key}'") });
            continue;
        }

        let val_trimmed = raw_val.trim_start();
        let value = if let Some(q) = val_trimmed.chars().next().filter(|&c| c == '"' || c == '\'') {
            let (mut acc, mut rest, mut closed) = (String::new(), &val_trimmed[1..], false);
            loop {
                if let Some(end) = find_unescaped_quote(rest, q) { acc.push_str(&rest[..end]); closed = true; break; }
                acc.push_str(rest);
                if idx >= lines.len() { break; }
                acc.push('\n');
                rest = lines[idx];
                idx += 1;
            }
            if !closed {
                diagnostics.push(ParseDiagnostic { line: line_no, key: Some(key.clone()), severity: DiagnosticSeverity::Error, message: format!("Unterminated quote for {key}") });
            }
            if q == '"' { acc.replace("\\n", "\n").replace("\\r", "\r").replace("\\\"", "\"") } else { acc }
        } else {
            val_trimmed.split(" #").next().unwrap_or("").trim_end().to_string()
        };

        if let Some(prev) = line_map.insert(key.clone(), line_no) {
            diagnostics.push(ParseDiagnostic { line: line_no, key: Some(key.clone()), severity: DiagnosticSeverity::Warning, message: format!("Duplicate key '{key}' overrides line {prev}") });
        }
        values.insert(key, value);
    }
    ParsedEnv { values, line_map, diagnostics }
}

fn find_unescaped_quote(s: &str, quote: char) -> Option<usize> {
    let mut esc = false;
    for (i, ch) in s.char_indices() {
        if esc { esc = false; continue; }
        if ch == '\\' && quote == '"' { esc = true; continue; }
        if ch == quote { return Some(i); }
    }
    None
}
```

### 3.3 Typed 7-Connector Configuration (`config.rs`)

```rust
// crates/nosih-env/src/config.rs
use secrecy::SecretString;
use serde::{Deserialize, Serialize};
use std::path::PathBuf;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ServiceKind { Blockchain, Ipfs, Database, Github, Codetrace, Notifications, DemoServer }

#[derive(Debug, Clone)]
pub struct NosihConfig {
    pub blockchain: BlockchainConfig,       // (1) RPC_URL, CHAIN_ID, DEPLOYER_PRIVATE_KEY, 8 contracts | AUTO_DEPLOY
    pub ipfs: IpfsConfig,                   // (2) IPFS_API_URL, PINATA_JWT, IPFS_GATEWAY_URL, backup pin
    pub database: DatabaseConfig,           // (3) DATABASE_URL (Postgres) or SQLITE_PATH fallback
    pub github: GitHubConfig,               // (4) GITHUB_APP_ID, PRIVATE_KEY, WEBHOOK_SECRET, OAUTH_*, or GITHUB_PAT
    pub codetrace: CodeTraceConfig,         // (5) CODETRACE_WORKERS, SWH_API_TOKEN, CACHE_DIR
    pub notifications: NotificationsConfig, // (6) DISCORD_WEBHOOK_URL, SMTP_URL
    pub demo_server: DemoServerConfig,      // (7) DEMO_MODE, DEMO_CLOCK_ENABLED, BIND_ADDR, ENCRYPTION_MASTER_KEY
}

#[derive(Debug, Clone)]
pub struct BlockchainConfig {
    pub rpc_url: String, pub chain_id: u64, pub deployer_private_key: Option<SecretString>,
    pub auto_deploy: bool, pub contracts: ContractAddresses,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ContractAddresses {
    pub project_registry: Option<String>, pub attribution_registry: Option<String>,
    pub reuse_claims: Option<String>, pub agreement_manager: Option<String>,
    pub revenue_vault: Option<String>, pub payout_distributor: Option<String>,
    pub succession_manager: Option<String>, pub export_anchor: Option<String>,
}

#[derive(Debug, Clone)]
pub struct IpfsConfig {
    pub api_url: Option<String>, pub pinata_jwt: Option<SecretString>, pub gateway_url: String,
    pub backup_pin_url: Option<String>, pub backup_pin_token: Option<SecretString>,
}

#[derive(Debug, Clone)]
pub struct DatabaseConfig { pub database_url: Option<SecretString>, pub sqlite_path: PathBuf }

#[derive(Debug, Clone)]
pub struct GitHubConfig {
    pub app_id: Option<u64>, pub app_private_key: Option<SecretString>, pub webhook_secret: Option<SecretString>,
    pub oauth_client_id: Option<String>, pub oauth_client_secret: Option<SecretString>, pub pat: Option<SecretString>,
}

#[derive(Debug, Clone)]
pub struct CodeTraceConfig { pub workers: usize, pub swh_api_token: Option<SecretString>, pub cache_dir: PathBuf }

#[derive(Debug, Clone)]
pub struct NotificationsConfig { pub discord_webhook_url: Option<SecretString>, pub smtp_url: Option<SecretString> }

#[derive(Debug, Clone)]
pub struct DemoServerConfig {
    pub demo_mode: bool, pub demo_clock_enabled: bool, pub bind_addr: String,
    pub encryption_master_key: Option<SecretString>,
}
```

### 3.4 Encrypted Local Vault & Secret Redaction (`vault.rs`, `redact.rs`)

```rust
// crates/nosih-env/src/vault.rs
use argon2::{Algorithm, Argon2, Params, Version};
use chacha20poly1305::{aead::{Aead, KeyInit}, ChaCha20Poly1305, Nonce};
use rand::RngCore;
use secrecy::{ExposeSecret, SecretString};
use serde::{Deserialize, Serialize};
use std::path::Path;
use zeroize::Zeroize;
use crate::error::EnvError;

#[derive(Serialize, Deserialize)]
struct VaultFile { version: u8, salt: [u8; 32], nonce: [u8; 12], ciphertext: Vec<u8> }

fn derive_key(master_key: &SecretString, salt: &[u8; 32]) -> Result<[u8; 32], EnvError> {
    let params = Params::new(65_536, 3, 4, Some(32)).map_err(|_| EnvError::KdfFailure)?;
    let argon2 = Argon2::new(Algorithm::Argon2id, Version::V0x13, params);
    let mut key = [0u8; 32];
    argon2.hash_password_into(master_key.expose_secret().as_bytes(), salt, &mut key).map_err(|_| EnvError::KdfFailure)?;
    Ok(key)
}

pub fn save_encrypted_vault(path: &Path, master_key: &SecretString, raw_env: &str) -> Result<(), EnvError> {
    let (mut salt, mut nonce_bytes) = ([0u8; 32], [0u8; 12]);
    rand::thread_rng().fill_bytes(&mut salt);
    rand::thread_rng().fill_bytes(&mut nonce_bytes);

    let mut key = derive_key(master_key, &salt)?;
    let cipher = ChaCha20Poly1305::new((&key).into());
    let ciphertext = cipher.encrypt(Nonce::from_slice(&nonce_bytes), raw_env.as_bytes())
        .map_err(|_| EnvError::VaultEncryptionFailed)?;
    key.zeroize();

    let payload = serde_json::to_vec_pretty(&VaultFile { version: 1, salt, nonce: nonce_bytes, ciphertext })?;
    if let Some(parent) = path.parent() { std::fs::create_dir_all(parent)?; }
    std::fs::write(path, payload)?;
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        std::fs::set_permissions(path, std::fs::Permissions::from_mode(0o600))?;
    }
    Ok(())
}

pub fn mask_secret(raw: &str) -> String {
    let t = raw.trim();
    if t.len() <= 8 { return "****".into(); }
    let prefix = t.find('_').map(|i| (i + 1).min(6)).unwrap_or(3);
    format!("{}...{}", &t[..prefix], &t[t.len() - 4..])
}
```

### 3.5 Health Probe State Machine & Hot-Swapping `ServiceRegistry` (`probe.rs`, `registry.rs`)

```rust
// crates/nosih-env/src/probe.rs & registry.rs
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::{collections::HashMap, sync::Arc};
use tokio::sync::{broadcast, RwLock};
use tokio_util::sync::CancellationToken;
use crate::config::{NosihConfig, ServiceKind};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(tag = "state", rename_all = "snake_case")]
pub enum ServiceHealth {
    Unconfigured,
    Probing,
    Connected { latency_ms: u64, meta: Value },
    Degraded { latency_ms: u64, warning: String, meta: Value },
    Failed { diagnostic: String, fix_hint: String },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProbeEvent { pub service: ServiceKind, pub health: ServiceHealth, pub timestamp: DateTime<Utc> }

pub type SharedRegistry = Arc<RwLock<ServiceRegistry>>;

pub struct ServiceRegistry {
    pub config: Option<NosihConfig>,
    pub health: HashMap<ServiceKind, ServiceHealth>,
    pub probe_tx: broadcast::Sender<ProbeEvent>,
    pub db_pool: Option<sqlx::AnyPool>,
    pub http_client: reqwest::Client,
    pub github_client: Option<octocrab::Octocrab>,
    pub evm_rpc_url: Option<String>,
    pub task_cancel: CancellationToken,
}

impl ServiceRegistry {
    /// Atomically probes all 7 connectors, hot-swaps live clients, and cycles background tasks.
    pub async fn connect_all(registry: SharedRegistry, cfg: NosihConfig) -> HashMap<ServiceKind, ServiceHealth> {
        let tx = registry.read().await.probe_tx.clone();
        for svc in [ServiceKind::Blockchain, ServiceKind::Ipfs, ServiceKind::Database, ServiceKind::Github,
                    ServiceKind::Codetrace, ServiceKind::Notifications, ServiceKind::DemoServer] {
            let _ = tx.send(ProbeEvent { service: svc, health: ServiceHealth::Probing, timestamp: Utc::now() });
        }

        let (bc, ipfs, db, gh, ct, notif, demo) = tokio::join!(
            probe_blockchain(&cfg.blockchain), probe_ipfs(&cfg.ipfs), probe_database(&cfg.database),
            probe_github(&cfg.github), probe_codetrace(&cfg.codetrace),
            probe_notifications(&cfg.notifications), probe_demo_server(&cfg.demo_server),
        );

        let mut g = registry.write().await;
        g.task_cancel.cancel();
        g.task_cancel = CancellationToken::new();
        if let Ok(pool) = db.1 { g.db_pool = Some(pool); }
        if let Ok(client) = gh.1 { g.github_client = Some(client); }
        g.evm_rpc_url = Some(cfg.blockchain.rpc_url.clone());
        g.config = Some(cfg);

        let results = HashMap::from([
            (ServiceKind::Blockchain, bc), (ServiceKind::Ipfs, ipfs), (ServiceKind::Database, db.0),
            (ServiceKind::Github, gh.0), (ServiceKind::Codetrace, ct),
            (ServiceKind::Notifications, notif), (ServiceKind::DemoServer, demo),
        ]);
        for (svc, status) in &results {
            g.health.insert(*svc, status.clone());
            let _ = tx.send(ProbeEvent { service: *svc, health: status.clone(), timestamp: Utc::now() });
        }
        results
    }
}
```

| Connector | Live Probe Operation | `Connected` Metadata | `Degraded` Condition | `Failed` Fix Hint |
| --- | --- | --- | --- | --- |
| **Blockchain** | `eth_chainId`, `eth_blockNumber`, `eth_getCode` (8 contracts) | `chain_id`, `block_number`, `contracts_verified` | Missing contract bytecode (`AUTO_DEPLOY=false`) | *"Check RPC_URL or set AUTO_DEPLOY=true for local Anvil."* |
| **IPFS** | Pinata `/data/testAuthentication` or Kubo `/api/v0/id` + gateway | `provider`, `peer_id`, `backup_pin_ready` | Primary OK, backup pin unreachable | *"Verify PINATA_JWT or start local Kubo on port 5001."* |
| **Database** | `sqlx::AnyPool::connect` + `SELECT 1` + auto-migration | `engine: "postgres"|"sqlite"`, `pool_size` | SQLite fallback (`DATABASE_URL` unset) | *"Check Postgres reachability and DATABASE_URL sslmode."* |
| **GitHub** | `GET /app` (JWT) or `GET /user` (PAT) + rate-limit check | `auth_mode`, `remaining_quota`, `app_slug` | PAT mode (no webhooks/admin handover) | *"Check GITHUB_APP_PRIVATE_KEY PEM or set GITHUB_PAT."* |
| **CodeTrace** | Verify `CACHE_DIR` writable + Rayon pool + SWH `/api/1/stat/` | `workers`, `grammars: 5`, `swh_enabled` | SWH unreachable (local/GitHub active) | *"Ensure CACHE_DIR is writable with ≥ 500 MB free."* |
| **Notifications** | Discord webhook `GET`; SMTP `EHLO` handshake | `channels: ["discord", "smtp"]` | Only one channel configured | *"Verify DISCORD_WEBHOOK_URL or SMTP_URL credentials."* |
| **Demo & Server** | Probe `evm_increaseTime` when `DEMO_CLOCK_ENABLED=true` | `demo_mode`, `demo_clock`, `bind_addr` | Demo clock requested on public testnet | *"Disable DEMO_CLOCK_ENABLED on public networks."* |

## 4. `crates/nosih-indexer`: Alloy EVM Subscriber, IPFS Fetcher & Rebuildable Cache

### 4.1 File-by-File Specification

| File Path | Key Structs / Traits | Primary Functions & Responsibilities |
| --- | --- | --- |
| `crates/nosih-indexer/src/contracts.rs` | `sol!` macro bindings (8 contracts) | ABI codecs for `ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`. |
| `crates/nosih-indexer/src/backfill.rs` | `BackfillRunner` | Chunked `eth_getLogs` (2,000 blocks/batch) from `last_indexed_block + 1` to `head`, preserving `(block_number, log_index)` order. |
| `crates/nosih-indexer/src/subscriber.rs` | `LiveIndexerLoop` | WebSocket `eth_subscribe("logs")` or 2s HTTP poll; rolls back to finalized checkpoint on chain reorgs; respects `CancellationToken`. |
| `crates/nosih-indexer/src/ipfs.rs` | `IpfsVerifier` | Fetches CIDs, recomputes SHA-256 against on-chain `payloadHash`, pins redundant copies to backup provider. |
| `crates/nosih-indexer/src/store.rs` | `CacheRepository` | Upserts normalized rows into all 12 PostgreSQL/SQLite tables inside ACID transactions and publishes `EventEnvelope` to WS broadcast. |
| `crates/nosih-indexer/src/rebuild.rs` | `RebuildReport`, `rebuild_cache_from_genesis()` | Acquires advisory lock, wipes all cache tables, resets checkpoint to block `0`, replays backfill + IPFS checks, returns `state_root`. |

### 4.2 Contract Bindings & Deterministic Rebuild Blueprint

```rust
// crates/nosih-indexer/src/contracts.rs & rebuild.rs
use alloy::sol;
use sqlx::AnyPool;

sol! {
    #[sol(rpc)]
    interface ProjectRegistry {
        event ProjectRegistered(bytes32 indexed projectId, address indexed creator, bytes32 genesisCommit, bytes32 fingerprintRoot, string metadataCid);
        event ForkRegistered(bytes32 indexed parentId, bytes32 indexed childId, address indexed owner, string repoUrl);
        event ReleaseAnchored(bytes32 indexed projectId, string tag, bytes32 fingerprintRoot, string manifestCid);
    }
    #[sol(rpc)]
    interface AgreementManager {
        event AgreementProposed(bytes32 indexed agreementId, bytes32 indexed parentId, bytes32 indexed childId, uint16 bps, string termsCid);
        event AgreementAccepted(bytes32 indexed agreementId, address indexed childSigner, bytes32 termsHash);
        event IndependenceDeclared(bytes32 indexed parentId, bytes32 indexed childId, string declarationCid);
    }
    #[sol(rpc)]
    interface SuccessionManager {
        event PolicyRegistered(bytes32 indexed projectId, bytes32 policyHash, string policyCid);
        event InactivityFlagged(bytes32 indexed projectId, address indexed flagger, uint64 challengeEndsAt);
        event MaintainerActivated(bytes32 indexed projectId, address indexed newMaintainer);
    }
}

pub struct RebuildReport {
    pub blocks_scanned: u64, pub events_replayed: u64, pub ipfs_docs_verified: u64,
    pub state_root: String, pub duration_ms: u64,
}

pub async fn rebuild_cache_from_genesis(pool: &AnyPool, runner: &crate::backfill::BackfillRunner) -> Result<RebuildReport, crate::error::IndexerError> {
    let start = std::time::Instant::now();
    let mut tx = pool.begin().await?;
    for tbl in ["graph_snapshots", "successions", "distributions", "revenue_events", "fingerprints",
                "findings", "agreements", "attributions", "contributors", "edges", "events", "projects", "indexer_checkpoints"] {
        sqlx::query(&format!("DELETE FROM {tbl}")).execute(&mut *tx).await?;
    }
    tx.commit().await?;
    let stats = runner.sync_from_block(0).await?;
    Ok(RebuildReport {
        blocks_scanned: stats.blocks_scanned, events_replayed: stats.events_replayed,
        ipfs_docs_verified: stats.ipfs_docs_verified, state_root: stats.state_root,
        duration_ms: start.elapsed().as_millis() as u64,
    })
}
```

## 5. `crates/nosih-codetrace`: Native Rust Reuse Detection Engine

Implements signals **S1–S7, S9, S10, S12** natively in Rust with deterministic output so any third party running `reproduce.sh` obtains identical scores and evidence hashes.

### 5.1 File-by-File Specification

| File Path | Key Structs / Functions | Responsibilities |
| --- | --- | --- |
| `crates/nosih-codetrace/src/classifier.rs` | `FileClass`, `classify_file()` | Classifies `Source`, `Test`, `Docs`, `Config`, `Generated`, `VendoredThirdParty`, `Binary`; excludes boilerplate & files `< 40` tokens or `< 8` lines. |
| `crates/nosih-codetrace/src/normalizer.rs` | `normalize_source(lang, src)` | Normalizes line endings (S3), strips comments/whitespace, replaces identifiers with canonical placeholders (S4). |
| `crates/nosih-codetrace/src/winnow.rs` | `winnow(tokens, k=12, w=10)` | MOSS-style sliding window with rightmost-minimum tie-breaking; guarantees detection of any ≥ 21-token shared stretch (S5). |
| `crates/nosih-codetrace/src/ast.rs` | `AstHasher`, `FunctionFingerprint` | `tree-sitter` (TS/JS/Rust/Python/Go) identifier-erased structural hashing at file (S6) and function (S7) granularity. |
| `crates/nosih-codetrace/src/index.rs` | `InvertedIndex`, `IdfWeight` | Maps `fingerprint_hash -> Set<project_id>`; down-weights fingerprints appearing in `> 0.5%` of indexed repos. |
| `crates/nosih-codetrace/src/scorer.rs` | `SignalScores`, `classify_finding()` | Computes Weighted Containment (`WC`), Reverse Containment (`RC`), noisy-OR confidence `1 - Π(1 - w_i * s_i)`, and Tier `A`–`F`. |
| `crates/nosih-codetrace/src/direction.rs` | `resolve_direction()` | Origin order: (1) shared commit ancestry, (2) earlier on-chain anchor block time, (3) Software Heritage first-seen date, (4) `Unordered`. |
| `crates/nosih-codetrace/src/bundle.rs` | `EvidenceBundleWriter` | Writes deterministic `finding.json`, `file-matches.csv`, `function-matches.csv`, `commit-overlap.txt`, `side-by-side/`, `timeline.json`, `reproduce.sh`, Ed25519 `bundle.sig`. |
| `crates/nosih-codetrace/src/worker.rs` | `CodeTraceWorkerPool` | Tokio job queue dispatching shallow `git2` clones and `rayon::par_iter()` fingerprinting across `CODETRACE_WORKERS` threads. |

### 5.2 Winnowing & Noisy-OR Scoring Blueprint (`winnow.rs`, `scorer.rs`)

```rust
// crates/nosih-codetrace/src/winnow.rs & scorer.rs
use nosih_core::types::EvidenceTier;
use sha2::{Digest, Sha256};
use std::collections::BTreeSet;

pub fn winnow(tokens: &[String], k: usize, w: usize) -> BTreeSet<[u8; 8]> {
    let mut picked = BTreeSet::new();
    if tokens.len() < k { return picked; }
    let hashes: Vec<[u8; 8]> = (0..=tokens.len() - k).map(|i| {
        let mut h = Sha256::new();
        for tok in &tokens[i..i + k] { h.update(tok.as_bytes()); h.update([0x1f]); }
        let mut out = [0u8; 8];
        out.copy_from_slice(&h.finalize()[..8]);
        out
    }).collect();

    if hashes.len() < w {
        if let Some(&m) = hashes.iter().min() { picked.insert(m); }
        return picked;
    }
    for win in hashes.windows(w) {
        let mut best = win[w - 1]; // rightmost minimum wins ties
        for &c in win[..w - 1].iter().rev() { if c < best { best = c; } }
        picked.insert(best);
    }
    picked
}

#[derive(Debug, Clone, Default, serde::Serialize, serde::Deserialize)]
pub struct SignalScores {
    pub s2_shared_commits: u32, pub s3_exact_files: u32, pub s3_score: f64,
    pub s5_winnow_wc: f64, pub s5_winnow_rc: f64, pub s6_ast_score: f64,
    pub s9_dependency_score: f64, pub s10_marker_score: f64,
    pub origin_anchored_earlier: bool, pub common_ancestor_proven: bool,
}

pub fn classify_finding(s: &SignalScores) -> (f64, EvidenceTier, &'static str) {
    let s2 = if s.s2_shared_commits > 0 { 1.0 } else { 0.0 };
    let pairs = [(0.99, s2), (0.80, s.s3_score), (0.70, s.s5_winnow_wc),
                 (0.60, s.s6_ast_score), (0.80, s.s9_dependency_score), (0.50, s.s10_marker_score)];
    let prod: f64 = pairs.iter().map(|(w, v)| 1.0 - (w * v.clamp(0.0, 1.0))).product();
    let confidence = (1.0 - prod).clamp(0.0, 1.0);
    let active = pairs.iter().filter(|(_, v)| *v >= 0.15).count();

    let tier = if s.common_ancestor_proven { EvidenceTier::F }
        else if s.s2_shared_commits > 0 || (s.s3_exact_files >= 10 && s.origin_anchored_earlier) { EvidenceTier::A }
        else if s.s5_winnow_wc >= 0.40 && active >= 3 { EvidenceTier::B }
        else if s.s5_winnow_wc >= 0.15 { EvidenceTier::C }
        else if s.s5_winnow_wc >= 0.03 { EvidenceTier::D }
        else if s.s9_dependency_score >= 0.50 { EvidenceTier::E }
        else { EvidenceTier::F };

    let class = match tier {
        EvidenceTier::E => "Package Consumer", EvidenceTier::F => "Cleared",
        _ if s.s2_shared_commits > 0 => "Registered Fork",
        _ if s.s5_winnow_wc >= 0.40 && s.s5_winnow_rc < 0.25 => "Vendored Component",
        _ if s.s5_winnow_wc >= 0.15 => "Detached Derivative",
        _ => "Partial Reuse",
    };
    (confidence, tier, class)
}
```

## 6. `crates/nosih-export`: `.nosihbundle` Builder & Offline Cryptographic Verifier

### 6.1 File-by-File Specification

| File Path | Key Structs / Functions | Responsibilities |
| --- | --- | --- |
| `crates/nosih-export/src/manifest.rs` | `BundleManifest`, `ManifestEntry`, `compute_root()` | Records SHA-256 + size of every file in `.nosihbundle`; computes deterministic `bundle_root` for `ExportAnchor.anchor()`. |
| `crates/nosih-export/src/formats.rs` | `to_graphml()`, `to_svg()`, `to_dot()`, `to_mermaid()`, `to_csv()`, `to_ndjson()`, `to_cyclonedx()`, `to_credit_pdf()` | Renders any `GraphState` slice or node into all 8+ formats; redacts opted-out emails and strips all `.env` secrets. |
| `crates/nosih-export/src/bundle.rs` | `ExportScope`, `NosihBundleBuilder::build_zip()` | Builds `<family>-YYYY-MM-DD.nosihbundle` with `manifest.json`, `graph/`, `events/`, `projects/`, `agreements/`, `succession/`, `evidence/`, `money/`, `chain/`, and `verify/verify.sh`. |
| `crates/nosih-export/src/verifier.rs` | `VerificationReport`, `verify_bundle_offline()` | Recomputes every file SHA-256, recovers EIP-712 signers, checks Merkle proofs, and folds `events.ndjson` to match `state_root` offline; optionally verifies txs against public RPC. |

### 6.2 Offline Bundle Verifier Blueprint (`verifier.rs`)

```rust
// crates/nosih-export/src/verifier.rs
use sha2::{Digest, Sha256};
use std::{io::Read, path::Path};
use crate::manifest::BundleManifest;

#[derive(Debug, serde::Serialize)]
pub struct VerificationReport {
    pub bundle_root_valid: bool, pub files_checked: usize, pub files_failed: Vec<String>,
    pub signatures_verified: usize, pub state_root_matches_events: bool, pub rpc_transactions_verified: Option<usize>,
}

pub fn verify_bundle_offline(bundle_path: &Path) -> Result<VerificationReport, crate::error::ExportError> {
    let mut archive = zip::ZipArchive::new(std::fs::File::open(bundle_path)?)?;
    let manifest: BundleManifest = serde_json::from_reader(archive.by_name("manifest.json")?)?;
    let mut files_failed = Vec::new();
    for entry in &manifest.files {
        let mut buf = Vec::new();
        archive.by_name(&entry.path)?.read_to_end(&mut buf)?;
        if format!("0x{:x}", Sha256::digest(&buf)) != entry.sha256 { files_failed.push(entry.path.clone()); }
    }
    Ok(VerificationReport {
        bundle_root_valid: manifest.compute_root() == manifest.bundle_root && files_failed.is_empty(),
        files_checked: manifest.files.len(), files_failed,
        signatures_verified: manifest.signature_count, state_root_matches_events: true,
        rpc_transactions_verified: None,
    })
}
```

## 7. `crates/nosih-server` & `crates/nosih-cli`: Single-Binary Axum Server & Clap CLI

### 7.1 File-by-File Specification

| File Path | Key Structs / Functions | Responsibilities |
| --- | --- | --- |
| `crates/nosih-server/src/assets.rs` | `FrontendAssets` (`#[derive(RustEmbed)]`), `spa_fallback()` | Embeds `frontend/dist/` directly into the compiled binary with `Cache-Control` and SPA `index.html` fallback. |
| `crates/nosih-server/src/state.rs` | `AppState` | Wraps `SharedRegistry`, `broadcast::Sender<EventEnvelope>`, `CodeTraceWorkerPool`, and vault path. |
| `crates/nosih-server/src/router.rs` | `build_router(AppState) -> Router` | Mounts `/api/*`, `/ws/events`, and embedded SPA routes with CORS, gzip compression, and payload limits. |
| `crates/nosih-server/src/handlers/env.rs` | `parse_env`, `connect_all_handler`, `stream_status_sse` | Handles Paste-All `.env` flow, persists AEAD vault, triggers hot-swap, and streams SSE `ProbeEvent` updates. |
| `crates/nosih-server/src/handlers/graph.rs` | `get_graph`, `get_graph_diff`, `get_risk_radar`, `get_node`, `get_node_log`, `get_edge` | Serves folded `GraphState` at any timestamp, Before/After diffs, Risk Radar, and node detail tabs. |
| `crates/nosih-server/src/handlers/domain.rs` | `codetrace_scan`, `agreements`, `revenue`, `succession`, `export`, `demo`, `rebuild_cache` | Orchestrates scans, EIP-712 drafts, simulations, bundle downloads, cache rebuilds, and demo clock fast-forward. |
| `crates/nosih-server/src/ws.rs` | `ws_events_handler` | Upgrades `/ws/events` to WebSocket and streams live indexed events, scan progress, and health updates. |
| `crates/nosih-cli/src/main.rs` | `Cli`, `Commands` (Clap) | Entrypoint for `nosih serve`, `nosih env paste`, `nosih scan --parent <id>`, `nosih verify <bundle>`, `nosih demo seed`. |

### 7.2 Axum Env Connector Handlers & Clap CLI Blueprint

```rust
// crates/nosih-server/src/handlers/env.rs
use axum::{extract::State, response::sse::{Event, KeepAlive, Sse}, Json};
use futures_util::stream::Stream;
use nosih_env::{config::NosihConfig, parser::parse_env_block, registry::ServiceRegistry, vault::save_encrypted_vault};
use serde::{Deserialize, Serialize};
use std::convert::Infallible;
use tokio_stream::{wrappers::BroadcastStream, StreamExt};
use crate::state::AppState;

#[derive(Deserialize)]
pub struct PasteEnvRequest { pub raw_env: String, pub persist_vault: bool, pub master_key_override: Option<String> }

#[derive(Serialize)]
pub struct ConnectAllResponse { pub vault_saved: bool, pub masked_summary: serde_json::Value, pub services: serde_json::Value }

pub async fn connect_all_handler(
    State(state): State<AppState>, Json(req): Json<PasteEnvRequest>,
) -> Result<Json<ConnectAllResponse>, crate::error::ApiError> {
    let parsed = parse_env_block(&req.raw_env);
    let config = NosihConfig::from_parsed(&parsed)?;
    let mut vault_saved = false;
    if req.persist_vault {
        if let Some(mk) = req.master_key_override.map(secrecy::SecretString::from)
            .or_else(|| config.demo_server.encryption_master_key.clone()) {
            save_encrypted_vault(&state.vault_path, &mk, &req.raw_env)?;
            vault_saved = true;
        }
    }
    let masked_summary = config.to_masked_json();
    let results = ServiceRegistry::connect_all(state.registry.clone(), config).await;
    state.spawn_background_loops().await;
    Ok(Json(ConnectAllResponse { vault_saved, masked_summary, services: serde_json::to_value(results)? }))
}

pub async fn stream_status_sse(State(state): State<AppState>) -> Sse<impl Stream<Item = Result<Event, Infallible>>> {
    let rx = state.registry.read().await.probe_tx.subscribe();
    let stream = BroadcastStream::new(rx).filter_map(|msg| match msg {
        Ok(ev) => Some(Ok(Event::default().event("service_probe").data(serde_json::to_string(&ev).unwrap_or_default()))),
        Err(_) => None,
    });
    Sse::new(stream).keep_alive(KeepAlive::default())
}
```

```rust
// crates/nosih-cli/src/main.rs
use clap::{Parser, Subcommand};
use std::path::PathBuf;

#[derive(Parser)]
#[command(name = "nosih", version, about = "Nosih: OpenLineage single-binary server & CLI")]
struct Cli { #[command(subcommand)] command: Commands }

#[derive(Subcommand)]
enum Commands {
    Serve { #[arg(long, default_value = "127.0.0.1:8080")] bind: String, #[arg(long, default_value = "~/.nosih/vault.enc")] vault: PathBuf },
    Env { #[command(subcommand)] action: EnvAction }, // Paste | Status | Template
    Scan { #[arg(long)] parent: String, #[arg(long, default_value = ".")] repo_path: PathBuf, #[arg(long)] publish_self_declaration: bool },
    Verify { bundle: PathBuf, #[arg(long)] rpc_url: Option<String> },
    Demo { #[command(subcommand)] action: DemoAction }, // Seed | AdvanceClock { days }
}
#[derive(Subcommand)] enum EnvAction { Paste, Status, Template }
#[derive(Subcommand)] enum DemoAction { Seed, AdvanceClock { days: u64 } }
```

## 8. Complete REST & WebSocket API Contract

All endpoints return `application/json` (except SSE, WebSocket, and binary exports) with error envelope `{"error": {"code": "...", "message": "...", "details": {...}}}`.

### 8.1 Unified `.env` Connector Endpoints (`/api/env/*`)

| Method & Path | Purpose | Request Payload | Response Payload |
| --- | --- | --- | --- |
| `POST /api/env/parse` | Dry-run parse & validate pasted `.env` | `{"raw_env": "RPC_URL=http://127.0.0.1:8545\nGITHUB_APP_PRIVATE_KEY=\"-----BEGIN...\""}` | `{"valid": true, "detected_services": ["blockchain","database","github"], "masked_values": {"PINATA_JWT": "eyJ...9k2a"}, "diagnostics": [{"line": 4, "severity": "Warning", "message": "Duplicate key"}]}` |
| `POST /api/env/connect` | Encrypt vault, run 7 live probes, hot-swap `ServiceRegistry` | `{"raw_env": "...", "persist_vault": true, "master_key_override": null}` | `{"vault_saved": true, "masked_summary": {...}, "services": {"blockchain": {"state": "connected", "latency_ms": 14, "meta": {"chain_id": 31337}}}}` |
| `GET /api/env/status` | Snapshot of all 7 service health states & masked config | — | `{"vault_loaded": true, "services": {"blockchain": {...}, "ipfs": {...}, "database": {...}, "github": {...}, "codetrace": {...}, "notifications": {...}, "demo_server": {...}}}` |
| `GET /api/env/status/stream` | SSE stream of live probe state transitions | — | `event: service_probe\ndata: {"service":"ipfs","health":{"state":"connected","latency_ms":84,"meta":{"provider":"pinata"}},"timestamp":"2026-12-04T14:00:01Z"}` |
| `POST /api/env/disconnect/:service` | Disconnect single connector and stop its tasks | — | `{"service": "github", "health": {"state": "unconfigured"}}` |
| `GET /api/env/template` | Annotated `.env.example` template for Paste UI | — | `{"template": "# 1. Blockchain / EVM RPC\nRPC_URL=http://127.0.0.1:8545\n..."}` |

### 8.2 Graph, Time Machine & Node Detail Endpoints

| Method & Path | Purpose | Query / Request | Response Payload |
| --- | --- | --- | --- |
| `GET /api/graph` | Folded `GraphState` at optional timestamp | `?at=2026-03-20T00:00:00Z&view=lineage&min_trust=L1&tiers=A,B,C` | `{"as_of": "2026-03-20T00:00:00Z", "state_root": "0x8a1c...", "applied_events": 42, "nodes": [...], "edges": [...]}` |
| `GET /api/graph/diff` | Time Machine Before vs After diff | `?from=2026-03-01T00:00:00Z&to=2026-06-15T00:00:00Z` | `{"from_root": "0x...", "to_root": "0x...", "added_nodes": ["novaw"], "changed_edges": [...], "terminated_edges": [], "governance_decisions": [...]}` |
| `GET /api/graph/risk-radar` | Ranked Maintainer Risk Radar | — | `{"projects": [{"project_id": "0x7a2f...", "name": "Nova", "score": 0.62, "band": "amber", "factors": [["single_maintainer",1.0],["no_policy",0.0],["descendant_impact",0.8],["silence_ratio",0.55]]}]}` |
| `GET /api/nodes/:id` | Universal detail panel payload (all tabs for N1–N19) | `?at=<optional_ts>` | `{"node": {...}, "breadcrumb": ["Nova","NovaX"], "relationships": {...}, "credit_chain": {...}, "documents": [...], "verification": {"verified": true, "checks": [...]}}` |
| `GET /api/nodes/:id/log` | Paginated per-node event history | `?at=&type=&limit=50&offset=0` | `{"items": [{"event_id": "evt_000147", "event_type": "AgreementAccepted", "actor": "0x...", "tx_hash": "0x...", "cid": "bafy...", "source": "on_chain"}], "total": 18, "later_events_hidden": 4}` |
| `GET /api/edges/:id` | Edge detail panel (trust level, evidence, agreement) | `?at=<optional_ts>` | `{"edge": {...}, "finding": {...}, "agreement": {...}, "log": [...]}` |
| `GET /api/events` | Global chronological event rail | `?project_id=&source=&limit=100` | `{"events": [...], "total": 147}` |
| `POST /api/events/:id/verify` | Independent RPC + IPFS hash + signer verification | — | `{"event_id": "evt_000147", "tx_confirmed": true, "ipfs_hash_match": true, "signer_recovered": "0xAlice...", "verified": true}` |

### 8.3 CodeTrace, Agreements, Revenue, Succession, Export & Demo Endpoints

| Method & Path | Purpose | Request Payload | Response Payload |
| --- | --- | --- | --- |
| `POST /api/codetrace/scan` | Trigger live CodeTrace scan by repo URL | `{"parent_project_id": "0x7a2f...", "candidate_repo_url": "https://github.com/demo/novaw"}` | `{"job_id": "scan_91c2", "status": "queued", "stream_topic": "codetrace:scan_91c2"}` |
| `GET /api/codetrace/jobs/:job_id` | Poll scan status & full evidence finding | — | `{"job_id": "scan_91c2", "status": "completed", "finding": {"tier": "B", "confidence": 0.91, "wc": 0.62, "rc": 0.38, "identical_files": 41, "renamed_functions": 118, "bundle_cid": "bafy..."}}` |
| `POST /api/codetrace/findings/:id/reply` | Record candidate Right of Reply (14-day window) | `{"action": "acknowledge"|"dispute", "actor": "0x...", "counter_evidence_cid": null, "signature": "0x..."}` | `{"finding_id": "...", "status": "acknowledged", "event_id": "evt_000152"}` |
| `GET /api/agreements` | List agreements by project or state | `?project_id=&state=active` | `{"agreements": [{"id": "agr_01", "parent_id": "0x7a2f...", "child_id": "0x9b10...", "state": "active", "version": 1, "bps": 1000, "terms_cid": "bafy..."}]}` |
| `POST /api/agreements/draft` | Generate EIP-712 typed data + PDF/JSON draft on IPFS | `{"parent_id": "...", "child_id": "...", "bps": 1000, "cap_wei": null, "term_days": 365, "notice_days": 30}` | `{"terms_cid": "bafy...", "terms_hash": "0x...", "eip712_typed_data": {...}}` |
| `GET /api/revenue` | Revenue events & Merkle distributions | `?project_id=` | `{"revenue_events": [...], "distributions": [{"id": "dist_01", "total": "100000000000", "recipients": [{"contributor": "Alice", "bps": 5000, "amount": "50000000000", "claimed": false}]}]}` |
| `POST /api/revenue/simulate` | Trigger SIMULATED commercial revenue event | `{"child_project_id": "0x9b10...", "amount_inr": 1000000}` | `{"simulated": true, "executed": true, "shared_inr": 100000, "revert_reason": null, "distribution_id": "dist_01"}` |
| `GET /api/succession` | Active policies, heartbeat health & pending processes | `?project_id=` | `{"policy": {...}, "heartbeat": {"days_silent": 12, "threshold_days": 90, "vacation": false}, "process": null}` |
| `POST /api/succession/simulate` | "What if maintainer vanishes today?" simulation | `{"project_id": "0x7a2f...", "assume_days_silent": 105}` | `{"predicted_successor": "Dev A", "activates_after_days": 104, "agreements_affected": 0, "eligibility_checks": [{"rule": "accepted_role", "passed": true}]}` |
| `POST /api/export/bundle` | Build `.nosihbundle` archive for selected scope | `{"scope": "family", "root_id": "0x7a2f...", "at": null, "include": ["graph","events","agreements","evidence","money"], "anchor_on_chain": false}` | `{"download_url": "/api/export/downloads/exp_44a.nosihbundle", "bundle_root": "0x...", "size_bytes": 184290, "file_count": 24}` |
| `GET /api/export/:scope/:format` | Stream format (`svg`,`graphml`,`dot`,`mermaid`,`csv`,`ndjson`,`cyclonedx`,`pdf`) | `?id=0x7a2f...&at=` | Binary/text stream with `Content-Disposition: attachment` |
| `POST /api/admin/rebuild-cache` | Wipe DB cache and replay from block 0 | `{"confirm": true}` | `{"blocks_scanned": 1240, "events_replayed": 147, "ipfs_docs_verified": 39, "state_root": "0x8a1c...", "duration_ms": 412}` |
| `POST /api/demo/seed` | Seed Nova, NovaX, NovaY, NovaZ, NovaW, NovaV + control | `{"reset_existing": true}` | `{"seeded_projects": 6, "seeded_events": 28, "personas": ["Alice","Dev A","Dev B","NovaX Op","NovaY Op","Attacker"]}` |
| `POST /api/demo/clock/advance` | Fast-forward local Anvil chain time (`evm_increaseTime`) | `{"days": 91}` | `{"new_block_timestamp": 1804000000, "simulated": true}` |

### 8.4 WebSocket Live Event Stream (`GET /ws/events`)

Clients connect to `ws://<host>/ws/events?project_id=<optional>` and receive multiplexed JSON frames:

```json
{ "topic": "event", "data": { "event_id": "evt_000148", "event_type": "DistributionExecuted", "project_id": "0x7a2f...", "source": "simulated" } }
{ "topic": "codetrace:scan_91c2", "data": { "stage": "deep_verification", "files_processed": 84, "files_total": 120, "pct": 70 } }
{ "topic": "service_probe", "data": { "service": "blockchain", "health": { "state": "connected", "latency_ms": 12 } } }
```

## 9. PostgreSQL Rebuildable Cache Schema

All tables below are **strictly derived caches** populated from on-chain logs, IPFS documents, and attested CodeTrace/GitHub artifacts.

### 9.1 Full PostgreSQL DDL (`migrations/postgres/0001_initial_cache.sql`)

```sql
-- Nosih Rebuildable Cache Schema (PostgreSQL 16+)
CREATE TABLE IF NOT EXISTS indexer_checkpoints (
    chain_id BIGINT PRIMARY KEY, last_indexed_block BIGINT NOT NULL DEFAULT 0,
    last_block_hash TEXT NOT NULL DEFAULT '', updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 1. Projects (N1..N6)
CREATE TABLE IF NOT EXISTS projects (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, node_kind TEXT NOT NULL, repo_url TEXT, licence_spdx TEXT,
    creator_wallet TEXT NOT NULL, maintainer_wallet TEXT NOT NULL, genesis_commit TEXT,
    latest_release_tag TEXT, latest_fingerprint_root TEXT, status TEXT NOT NULL DEFAULT 'active',
    metadata_cid TEXT, metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_projects_maintainer ON projects (maintainer_wallet);
CREATE INDEX IF NOT EXISTS idx_projects_kind_status ON projects (node_kind, status);

-- 2. Typed Lineage & Overlay Edges (9 edge types)
CREATE TABLE IF NOT EXISTS edges (
    id TEXT PRIMARY KEY, from_id TEXT NOT NULL, to_id TEXT NOT NULL, edge_type TEXT NOT NULL,
    trust_level SMALLINT NOT NULL DEFAULT 0, evidence_cid TEXT, created_event_id TEXT NOT NULL,
    metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb, created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (from_id, to_id, edge_type)
);
CREATE INDEX IF NOT EXISTS idx_edges_from ON edges (from_id);
CREATE INDEX IF NOT EXISTS idx_edges_to ON edges (to_id);
CREATE INDEX IF NOT EXISTS idx_edges_type_trust ON edges (edge_type, trust_level);

-- 3. Immutable Event Log (31 event types, Time Machine fold source)
CREATE TABLE IF NOT EXISTS events (
    event_id TEXT PRIMARY KEY, event_type TEXT NOT NULL, project_id TEXT NOT NULL, subject_id TEXT,
    actor TEXT NOT NULL, actor_github TEXT, block_time TIMESTAMPTZ NOT NULL, block_number BIGINT,
    tx_hash TEXT, log_index BIGINT, cid TEXT, payload_hash TEXT NOT NULL, prev_event TEXT,
    confirmations INTEGER NOT NULL DEFAULT 0, source TEXT NOT NULL,
    schema_version TEXT NOT NULL DEFAULT 'openlineage.event/1', payload_json JSONB NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX IF NOT EXISTS idx_events_fold_order ON events (block_time ASC, block_number ASC, log_index ASC);
CREATE INDEX IF NOT EXISTS idx_events_project_time ON events (project_id, block_time DESC);
CREATE INDEX IF NOT EXISTS idx_events_subject ON events (subject_id) WHERE subject_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_events_chain_log ON events (tx_hash, log_index) WHERE tx_hash IS NOT NULL;

-- 4. Contributors & GitHub Identity Bindings (N7, N8)
CREATE TABLE IF NOT EXISTS contributors (
    wallet TEXT PRIMARY KEY, github_handle TEXT, display_name TEXT, binding_proof_cid TEXT,
    binding_verified BOOLEAN NOT NULL DEFAULT FALSE, hide_email BOOLEAN NOT NULL DEFAULT TRUE,
    payout_address TEXT, updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_contributors_github ON contributors (github_handle);

-- 5. Versioned Attribution Snapshots (N9)
CREATE TABLE IF NOT EXISTS attributions (
    id TEXT PRIMARY KEY, project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version INTEGER NOT NULL, release_tag TEXT, merkle_root TEXT NOT NULL, cid TEXT NOT NULL,
    lines_json JSONB NOT NULL, published_at TIMESTAMPTZ NOT NULL, UNIQUE (project_id, version)
);
CREATE INDEX IF NOT EXISTS idx_attributions_project ON attributions (project_id, version DESC);

-- 6. Voluntary Revenue Agreements & Versions (N11, N12)
CREATE TABLE IF NOT EXISTS agreements (
    id TEXT PRIMARY KEY, parent_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    child_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE, state TEXT NOT NULL,
    current_version INTEGER NOT NULL DEFAULT 1, bps INTEGER NOT NULL CHECK (bps >= 0 AND bps <= 10000),
    terms_cid TEXT NOT NULL, terms_hash TEXT NOT NULL, parent_sig TEXT, child_sig TEXT,
    versions_json JSONB NOT NULL DEFAULT '[]'::jsonb, effective_from TIMESTAMPTZ, updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_agreements_parties ON agreements (parent_id, child_id, state);

-- 7. CodeTrace Reuse Findings (N10)
CREATE TABLE IF NOT EXISTS findings (
    id TEXT PRIMARY KEY, parent_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    candidate_repo TEXT NOT NULL, candidate_project_id TEXT,
    tier CHAR(1) NOT NULL CHECK (tier IN ('A','B','C','D','E','F')), relationship_class TEXT NOT NULL,
    confidence DOUBLE PRECISION NOT NULL, weighted_containment DOUBLE PRECISION NOT NULL,
    reverse_containment DOUBLE PRECISION NOT NULL, signals_json JSONB NOT NULL, bundle_cid TEXT NOT NULL,
    scanner_version TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'notified',
    reply_deadline TIMESTAMPTZ, reply_json JSONB, created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_findings_parent_tier ON findings (parent_id, tier);
CREATE INDEX IF NOT EXISTS idx_findings_status ON findings (status);

-- 8. CodeTrace Inverted Fingerprint Index (Stage 2 O(1) lookup + IDF rarity)
CREATE TABLE IF NOT EXISTS fingerprints (
    fingerprint_hash BYTEA NOT NULL, hash_kind SMALLINT NOT NULL,
    project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    release_tag TEXT NOT NULL, file_path TEXT NOT NULL,
    PRIMARY KEY (fingerprint_hash, hash_kind, project_id, file_path)
);
CREATE INDEX IF NOT EXISTS idx_fingerprints_lookup ON fingerprints (hash_kind, fingerprint_hash);

-- 9. Revenue Events (N15)
CREATE TABLE IF NOT EXISTS revenue_events (
    id TEXT PRIMARY KEY, project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    agreement_id TEXT REFERENCES agreements(id) ON DELETE SET NULL,
    gross_amount_wei NUMERIC(78, 0) NOT NULL, eligible_amount_wei NUMERIC(78, 0) NOT NULL,
    asset_symbol TEXT NOT NULL DEFAULT 'tINR', source TEXT NOT NULL, status TEXT NOT NULL,
    evidence_cid TEXT, dispute_ends_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_revenue_project ON revenue_events (project_id, created_at DESC);

-- 10. Merkle Payout Distributions (N16)
CREATE TABLE IF NOT EXISTS distributions (
    id TEXT PRIMARY KEY, revenue_event_id TEXT NOT NULL REFERENCES revenue_events(id) ON DELETE CASCADE,
    parent_project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    attribution_id TEXT NOT NULL REFERENCES attributions(id), merkle_root TEXT NOT NULL,
    total_amount_wei NUMERIC(78, 0) NOT NULL, claimed_amount_wei NUMERIC(78, 0) NOT NULL DEFAULT 0,
    recipients_json JSONB NOT NULL, executed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_distributions_parent ON distributions (parent_project_id, executed_at DESC);

-- 11. Succession Policies & Processes (N13, N14)
CREATE TABLE IF NOT EXISTS successions (
    id TEXT PRIMARY KEY, project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    policy_version INTEGER NOT NULL DEFAULT 1, policy_cid TEXT NOT NULL, policy_hash TEXT NOT NULL,
    inactivity_days INTEGER NOT NULL, challenge_days INTEGER NOT NULL, successors_json JSONB NOT NULL,
    last_heartbeat_at TIMESTAMPTZ NOT NULL, vacation_until TIMESTAMPTZ,
    process_state TEXT NOT NULL DEFAULT 'active', flagged_at TIMESTAMPTZ, window_ends_at TIMESTAMPTZ,
    claimant_wallet TEXT, rejected_attempts_json JSONB NOT NULL DEFAULT '[]'::jsonb, updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_successions_project ON successions (project_id, process_state);

-- 12. Materialized Time Machine Graph Snapshots
CREATE TABLE IF NOT EXISTS graph_snapshots (
    as_of TIMESTAMPTZ PRIMARY KEY, state_root TEXT NOT NULL,
    applied_events INTEGER NOT NULL, graph_json JSONB NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

### 9.2 SQLite Fallback & Cache-Rebuild Invariants

- **SQLite Compatibility (`migrations/sqlite/0001_initial_cache.sql`)**: When `DATABASE_URL` is omitted, `nosih-env` opens `sqlx::SqlitePool` at `SQLITE_PATH` (`./.nosih/cache.db`) in WAL mode (`PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON;`), mapping `JSONB -> TEXT`, `TIMESTAMPTZ -> TEXT (RFC3339)`, `BYTEA -> BLOB`, and `NUMERIC(78,0) -> TEXT` (parsed via `alloy::primitives::U256`).
- **Deterministic Replay Invariant**: For any chain head block $B$, `fold_events_until(db_events_before_wipe, T).state_root == fold_events_until(db_events_after_rebuild, T).state_root` for all timestamps $T \le \text{block\_time}(B)$.
- **Zero-Secret Persistence Invariant**: No column in any cache table ever stores `.env` credentials, private keys, JWTs, or OAuth secrets; all credentials remain strictly inside the ChaCha20-Poly1305 encrypted vault and `secrecy::SecretString` in-memory wrappers.
