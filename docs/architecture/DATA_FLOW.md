# NOSIH End-to-End Data Flows

This document traces the seven primary runtime data flows in NOSIH, grounded strictly in the implemented Rust crates, Solidity contracts, and embedded frontend code.

---

## 1. Paste `.env` All At Once → Encrypted Vault → Live Async Health Probes

On first launch (or via **Config & Checks**), the user pastes a complete `.env` block (or loads the local demo template). The backend parses, masks, optionally encrypts at rest with `ChaCha20-Poly1305`, and probes all 7 subsystems concurrently/sequentially with 5-second timeouts.

```mermaid
sequenceDiagram
    actor User
    participant UI as "ui/app.js (Onboarding Step 1 & 2)"
    participant API as "nosih-app (routes.rs)"
    participant Parser as "nosih-env (parser.rs & config.rs)"
    participant Vault as "nosih-env (vault.rs)"
    participant Checker as "nosih-env (checker.rs)"
    participant Ext as "EVM RPC / IPFS / Pinata / GitHub"

    User->>UI: Paste raw .env + toggle "Encrypt & save locally"
    UI->>API: POST /api/env/paste (raw_env, persist_encrypted)
    API->>Parser: parse_env_blob(raw_env)
    Note over Parser: Handles comments, export KEY=VAL,<br/>single/double quotes, multiline PEM,<br/>duplicate key warnings & line diagnostics
    Parser-->>API: ParsedEnv (entries, key_order, diagnostics)
    API->>Parser: NosihConfig::from_map(&entries)
    Note over Parser: Maps 9 contract slots + DeployNosih.s.sol aliases<br/>Produces Vec<MaskedEnvVar> for safe UI display
    opt persist_encrypted == true
        API->>Vault: save_encrypted_vault(default_vault_path(), raw_env, None)
        Note over Vault: Key = SHA-256(ENCRYPTION_MASTER_KEY or local.key)<br/>Random 12-byte nonce + ChaCha20-Poly1305 AEAD<br/>Writes ~/.nosih/env.vault.json (v1)
        Vault-->>API: Ok(())
    end
    API-->>UI: 200 OK (masked_vars, diagnostics, stage: "needs_check")

    User->>UI: Click "Run System Checks"
    UI->>API: POST /api/env/check
    API->>Checker: run_all_checks(&config) [5s reqwest timeout]
    Checker->>Ext: 1. EVM RPC: eth_chainId, eth_blockNumber, eth_getBalance
    Checker->>Ext: 2. 9 Contracts: eth_getCode(addr, "latest")
    Checker->>Ext: 3. IPFS/Pinata: api.pinata.cloud/data/testAuthentication OR /api/v0/id
    Checker->>Ext: 4. GitHub: api.github.com/user (PAT) OR /rate_limit
    Note over Checker: 5. Storage/Cache dir write check<br/>6. CodeTrace worker/threshold config<br/>7. Notifications config
    Checker-->>API: SystemCheckReport (ready_for_signin, pass/degraded/fail/skipped)
    API-->>UI: 200 OK (report, stage: "needs_signin")
```

- **Startup Auto-Restore**: `crates/nosih-app/src/main.rs::run_serve` checks `default_vault_path()` (`~/.nosih/env.vault.json`) on boot and calls `load_encrypted_vault` to pre-populate `AppState.config`.

---

## 2. Project/Fork Registration & Voluntary Consent (Live On-Chain vs. Judge Simulation Mode)

NOSIH supports two explicit execution modes with zero silent fallback or fabricated transaction hashes.

```mermaid
flowchart TD
    Start["User submits Register Project / Fork + Consent Choice"]
    Mode{"Execution Mode?"}

    Start --> Mode

    Mode -->|"Live On-Chain (Wallet Connected + Contract Configured)"| Encode["ui/web3.js: Pure-JS Keccak-256 + ABI Encode<br/>(registerProject / registerFork / propose / accept / declareIndependent)"]
    Encode --> Sign["window.ethereum: eth_sendTransaction"]
    Sign --> Wait["ui/web3.js: Poll receipt & decode custom reverts if failed"]
    Wait --> PostLive["POST /api/registry/project or /api/registry/fork<br/>(payload + idempotency_key + tx_hash)"]
    PostLive --> Verify["routes.rs -> sync::verify_tx_receipt(rpc_url, tx_hash)<br/>Calls eth_chainId + eth_getTransactionReceipt"]
    Verify --> CheckStatus{"receipt.status == 0x1?"}
    CheckStatus -->|"Yes (Confirmed)"| L5["Append EventEnvelope:<br/>source = EventSource::OnChain<br/>tx_status = TxStatus::Confirmed<br/>trust_level = TrustLevel::L5"]
    CheckStatus -->|"No (Pending / Reverted / Error)"| SimFallback["Append EventEnvelope:<br/>source = EventSource::Simulated<br/>tx_status = Pending/Reverted/Failed + warning"]

    Mode -->|"Judge Simulation Mode (No tx_hash)"| PostSim["POST /api/registry/project or /api/registry/fork<br/>(payload + idempotency_key, tx_hash: null)"]
    PostSim --> L3["routes.rs::resolve_tx_provenance:<br/>source = EventSource::Simulated<br/>tx_status = TxStatus::Simulated<br/>trust_level = TrustLevel::L3 (no tx_hash)"]

    L5 --> Fold["fold_events_until(&events, None) -> updated GraphState & state_root"]
    SimFallback --> Fold
    L3 --> Fold
```

- **Idempotency Protection**: Both `post_registry_project` and `post_registry_fork` check `AppState.idempotency_cache` (`registry:project:<key>`, `registry:fork:<key>`) before mutating state.
- **Consent Non-Inheritance**: On-chain, `AgreementManager.sol` keys agreements strictly by `keccak256(abi.encodePacked(childId, parentId))`. Declaring a fork independent (`declareIndependent`) sets `bps = 0` and `AgreementState.Independent`, ensuring `RevenueVault.sol` rejects any revenue split with `NoAcceptedAgreement()`.

---

## 3. OpenFund Revenue Waterfall → `RevenueVault.sol` → `PayoutDistributor.sol` → Sankey

When a funded fork with an accepted OpenFund agreement records revenue (e.g., NovaX with a 1,000 bps / 10% pledge to NovaCore contributors Alice 50% / Dev A 30% / Dev B 20%), revenue flows through basis-point splitting, Merkle root generation, pull-claim settlement, and SVG Sankey rendering.

```mermaid
sequenceDiagram
    actor Operator as "Fork Operator / Contributor"
    participant UI as "ui/app.js + ui/viz.js (Sankey)"
    participant Web3 as "ui/web3.js"
    participant RV as "RevenueVault.sol"
    participant AM as "AgreementManager.sol"
    participant PD as "PayoutDistributor.sol"
    participant API as "nosih-app (routes.rs)"
    participant Core as "nosih-core (attribution.rs)"

    opt Live On-Chain Path
        Operator->>Web3: simulateDemoRevenue / payDirect(childId, parentId, amount)
        Web3->>RV: eth_sendTransaction
        RV->>AM: getActiveAgreement(childId, parentId)
        AM-->>RV: (active=true, bps, version) [else revert NoAcceptedAgreement]
        Note over RV: Escrows MockTINR via transferFrom<br/>Computes parentShare = amount * bps / 10_000<br/>Starts 7-day DISPUTE_WINDOW
        RV-->>Web3: tx_hash (RevenueRecorded event)
        Operator->>Web3: settleToDistributor(recordId, merkleRoot)
        Web3->>RV: eth_sendTransaction
        RV->>PD: approve + loadDistributionRoot(recordId, merkleRoot, parentShare)
        Note over RV: Transfers childRemainder to child maintainer
        Operator->>PD: claim(distId, index, account, amount, proof)
        Note over PD: Verifies MerkleProof.verifyCalldata<br/>Checks/sets _claimedBitMap bit (nonReentrant)<br/>Transfers tINR to contributor
    end

    UI->>API: POST /api/openfund/simulate (project_id, amount, currency, tx_hash?)
    API->>Core: fold_events_until -> verify accepted agreement (else 400 NoAcceptedAgreement)
    API->>Core: split_revenue_bps(amount, share_bps, &weights)
    API->>Core: build_merkle_distribution(&split.allocations)
    Note over Core: Deterministic sorted-pair SHA-256 Merkle tree<br/>Generates root + per-recipient MerkleLeafProof
    API->>API: resolve_tx_provenance(tx_hash) + append RevenueRecorded & RevenueSplitExecuted
    API-->>UI: SplitResult + MerkleDistribution + events
    UI->>UI: viz.js::renderRevenueSankey(gross, retained, agreedShare, allocations)
```

- **Independent Fork Proof**: For an independent fork (e.g., NovaY), `post_openfund_simulate` returns HTTP `400` (`error: "NoAcceptedAgreement"`), matching `RevenueVault.sol`'s revert behavior, and `ui/viz.js` renders a 100%-retained Sankey ribbon noting unchanged OSS license rights.

---

## 4. CodeTrace Forensic Scanning → `normalizer.rs` + `winnow.rs` + `signals.rs` → `ReuseDetected`

CodeTrace detects verbatim, stripped, or vendored reuse across offline fixtures (`NovaW`, `NovaV`, `ControlRepo`), local filesystem directories, or public GitHub repositories.

```mermaid
flowchart LR
    Input["Input: target + parent<br/>(POST /api/codetrace/scan or CLI `nosih scan`)"]
    Scanner["scanner.rs::scan_repository<br/>1. Built-in fixtures (NovaW/NovaV/ControlRepo)<br/>2. Local directory walk<br/>3. GitHub tree API<br/>4. Offline fallback"]
    Norm["normalizer.rs<br/>strip_comments (//, /* */, #)<br/>normalize_tokens (ID, NUM, STR)<br/>sha256_hex exact file hash<br/>count_functions"]
    Winnow["winnow.rs<br/>hash_kgram (FNV-1a, k=12)<br/>winnow_tokens (w=10, rightmost-min)<br/>compute_idf_weights<br/>weighted_containment"]
    Signals["signals.rs<br/>extract_textual_markers<br/>noisy_or_confidence: 1 - prod(1 - w_i * s_i)<br/>classify_tier (Tier A .. Tier F)"]
    Event1["EventType::CodeTraceScanCompleted<br/>(source: Attested, trust: L3, evidence CID)"]
    TierGate{"Tier in A..D?"}
    Event2["EventType::DerivativeDetected<br/>(summary: 'ReuseDetected (Tier X): ...')"]
    Viz["GraphState Updated +<br/>ui/viz.js File-Origin Treemap"]

    Input --> Scanner --> Norm --> Winnow --> Signals
    Signals --> Event1 --> TierGate
    TierGate -->|"Yes (A, B, C, D)"| Event2 --> Viz
    TierGate -->|"No (E, F Cleared)"| Viz
```

- **Event Naming Grounding**: In `crates/nosih-app/src/routes.rs::post_codetrace_scan`, every scan appends `EventType::CodeTraceScanCompleted`, and findings classified as `ReuseTier::A | B | C | D` additionally append `EventType::DerivativeDetected` with the summary prefix `ReuseDetected (<Tier>): <target> -> <reference_name> (<pct>% containment)`.

---

## 5. Maintainer Succession → `SuccessionManager.sol` + Anvil `evm_increaseTime`

Maintainer continuity prevents critical OSS repositories from becoming permanently unmaintained while blocking unauthorized takeovers via designated-successor opt-in, liveness pings, capped vacations, and a challenge window.

```mermaid
sequenceDiagram
    actor Maintainer as "Primary Maintainer (Alice)"
    actor Successor as "Designated Successor (Dev A)"
    participant UI as "ui/app.js + ui/viz.js (Gantt)"
    participant Web3 as "ui/web3.js"
    participant API as "nosih-app (routes.rs & sync.rs)"
    participant Anvil as "Local Anvil / EVM Node"
    participant SM as "SuccessionManager.sol"
    participant PR as "ProjectRegistry.sol"

    Maintainer->>SM: registerPolicy(projectId, [DevA, DevB], 90d, 14d, cid)
    Successor->>SM: acceptRole(projectId)

    Maintainer->>Web3: ping(projectId) [optional live tx]
    Web3->>SM: ping(projectId) -> updates lastPingAt, cancels flag
    UI->>API: POST /api/succession/ping (or /api/succession/action: "ping")
    API-->>UI: Appends EventType::HeartbeatRecorded

    Note over UI,Anvil: Demo Time Fast-Forward (e.g., +95 days)
    UI->>API: POST /api/succession/fast-forward (days: 95)
    API->>API: AppState.clock_offset_secs += days * 86_400
    API->>Anvil: sync::advance_anvil_time(rpc_url, delta_secs)<br/>(localhost only: evm_increaseTime + evm_mine)
    Anvil-->>API: anvil_synced: true

    Successor->>Web3: flagInactive(projectId) [optional live tx]
    Web3->>SM: flagInactive(projectId) [checks block.timestamp >= anchor + threshold]
    UI->>API: POST /api/succession/flag-inactive
    API-->>UI: Appends EventType::SuccessionTriggered

    Note over UI,Anvil: Advance past challengePeriod (e.g., +15 days)
    UI->>API: POST /api/succession/fast-forward (days: 15)
    API->>Anvil: evm_increaseTime + evm_mine

    Successor->>Web3: claimMaintainer(projectId) [optional live tx]
    Web3->>SM: claimMaintainer(projectId)
    Note over SM: Verifies isDesignatedSuccessor,<br/>roleAccepted, flaggedAt != 0,<br/>and challengePeriod elapsed
    SM->>PR: setMaintainer(projectId, DevA)
    PR-->>SM: emits MaintainerChanged
    UI->>API: POST /api/succession/claim (tx_hash?)
    API->>Anvil: verify_tx_receipt(tx_hash) [if live]
    API-->>UI: Appends EventType::SuccessionCompleted + MaintainerAppointed
```

- **Unauthorized Actor Guard**: On-chain, any caller other than a designated successor who has called `acceptRole` reverts with `NotDesignatedSuccessor()` or `RoleNotAccepted()`. In `routes.rs`, the `Attacker` persona is similarly rejected when attempting succession claims.

---

## 6. Transaction Archaeology (PS-BLK-03) Provenance-Labeled Flow

Transaction Archaeology separates verifiable on-chain treasury movements from public-source repository data and inferred work-attribution links so inferred edges are never misrepresented as on-chain facts.

```mermaid
flowchart TD
    Req1["GET /api/archaeology/overview"] --> Seed["nosih-core::archaeology::seed_archaeology_snapshot()"]
    Seed --> Snap["ArchaeologySnapshot:<br/>total_promised_inr, total_executed_inr, funding_gap_inr,<br/>developer_payouts_inr, other_expenses_inr, underfunded_critical_count"]

    Snap --> Grants["GrantRecord[] (Promised vs Executed Discrepancies)<br/>ProvenanceLabel::OnChainVerified"]
    Snap --> Flows["MoneyFlowEdge[] (Funder -> Treasury -> Contributor -> Repo)"]
    Snap --> Deps["DependencyNode[] (Maintainer count, release age, criticality)"]

    Flows --> L1["OnChainVerified<br/>(ERC-20 / multisig tx_hash confirmed on-chain)"]
    Flows --> L2["SourceVerified<br/>(GitHub / Cargo / NPM public manifests & signed attestations)"]
    Flows --> L3["Inferred<br/>(Timing/context correlation, e.g., commits in grant window without memo PR IDs)"]

    Req2["POST /api/archaeology/simulate<br/>(dependency_id, availability_pct)"] --> Sim["simulate_counterfactual()"]
    Sim --> SimOut["CounterfactualSimulationResult<br/>(simulated_risk_score, blast radius, migration weeks, explicit simulation caveat)"]

    Req3["GET /api/archaeology/report"] --> Rep["build_evidence_report_md()"]
    Rep --> MD["Exportable Markdown Evidence Report with SHA-256 integrity footer"]
```

---

## 7. Time Machine (`fold_events_until(T)`) & `.nosihbundle` Export + Offline Verification

The Time Machine and cryptographic export pipeline share the same deterministic `GraphState` projection and SHA-256 root commitment.

```mermaid
flowchart TB
    subgraph TimeMachine["Time Machine & State Diffing"]
        Log["AppState.events (Append-Only Vec<EventEnvelope>)"]
        Q1["GET /api/graph?as_of=T"]
        Q2["GET /api/graph/diff?from=T1&to=T2"]
        FoldT["nosih_core::graph::fold_events_until(&events, Some(T))<br/>Filter timestamp <= T, sort by (timestamp, seq, id)"]
        Diff["nosih_core::graph::diff_states(&state_t1, &state_t2)"]
        Root["GraphState::state_root() (SHA-256 over sorted N: and E: records)"]
        Canvas["ui/graph.js: renders snapshot + diffHighlights"]

        Log --> Q1 --> FoldT --> Root --> Canvas
        Log --> Q2 --> Diff --> Canvas
    end

    subgraph ExportVerify[".nosihbundle Export & Offline Verification"]
        ExpReq["GET /api/export/bundle"]
        Bundler["nosih_export::bundler::build_lineage_bundle(&state, &events, name)"]
        ZipFiles["ZIP Archive (.nosihbundle):<br/>- manifest.json (schema_version, state_root, files SHA-256 map, bundleRootHash)<br/>- graph/graph.json, graph/graph.graphml, graph/family.mmd<br/>- events/events.ndjson, events/events.csv<br/>- verify/README.md, verify/verify.sh (0755)"]
        Anchor["Optional: ExportAnchor.sol::anchor(projectId, bundleRoot, scope)"]
        VerEntry["Offline Verification:<br/>1. CLI: `nosih verify <file.nosihbundle>`<br/>2. Script: `./scripts/verify-bundle.sh <file>`<br/>3. API: `POST /api/export/verify`"]
        Verifier["nosih_export::verifier::verify_bundle_bytes(&bytes)<br/>1. Parse manifest.json<br/>2. Re-hash every declared file (SHA-256)<br/>3. Recompute bundleRootHash ('nosih-bundle-root-v1\\n')<br/>4. Validate events/events.ndjson ordering & count"]
        Result["VerificationReport (valid: true/false, exit 0 or 1)"]

        Log --> ExpReq --> Bundler --> ZipFiles
        ZipFiles -.-> Anchor
        ZipFiles --> VerEntry --> Verifier --> Result
    end
```

- **Zero-Network Auditability**: `nosih verify <bundle>` (and `scripts/verify-bundle.sh` with its Python 3 fallback) requires no running server, no RPC endpoint, and no internet connection to detect any single-byte tampering in the exported graph or event log.
