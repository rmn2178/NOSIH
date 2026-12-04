# NOSIH — OpenLineage Protocol

> **Git copies code. It doesn't copy credit, funding, or continuity.**

**NOSIH** (powered by the **OpenLineage** architecture) is a decentralized, verifiable protocol for open-source code lineage, inherited contributor attribution, consent-based voluntary revenue sharing, and deterministic maintainer succession—without ever overriding open-source licenses.

## The Core Chain
```
Detect Lineage (CodeTrace) ──▶ Attribute Credit ──▶ Fund by Consent (OpenFund) ──▶ Continue Authority (Succession)
```

## Golden Design Rules
1. **Forking is never blocked:** The system records forks and derivatives; it never gates or restricts open-source freedom.
2. **Evidence ≠ Claims ≠ Consent:** Code reuse detection produces technical *evidence* and *claims*, never automatic financial obligations.
3. **Consent is the only way money moves:** Revenue splits execute only via explicit EIP-712 signatures.
4. **Consent is never inherited:** A sub-fork owes nothing unless it explicitly signs its own agreement.
5. **Event-sourced truth:** Every graph state is a pure deterministic fold of on-chain and attested events (`graph(T) = fold(events ≤ T)`).

## Documentation Index
- `01_PROBLEM_AND_RESEARCH.md` — Global open-source statistics, hidden fork reality, and economic asymmetry.
- `02_ARCHITECTURE_AND_CONTRACTS.md` — Full system architecture, 8 smart contracts, and event-sourcing model.
- `03_CODETRACE_ENGINE.md` — 12-signal reuse detection pipeline, Winnowing algorithm, and false-positive controls.
- `04_OPENFUND_AND_ATTRIBUTION.md` — Inherited attribution weights, EIP-712 agreements, and RevenueVault splits.
- `05_SUCCESSION_AND_TIME_MACHINE.md` — Maintainer continuity, inactivity state machine, Time Machine, and `.olbundle` exports.
- `06_HACKATHON_PITCH_AND_DEMO.md` — 6-minute live demo script (Nova family), judge Q&A defense, and Clash of Commits submission summary.
