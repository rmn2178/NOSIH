# NOSIH Documentation Index

Central navigation hub for **NOSIH** (`v0.1.0`) — covering user onboarding, system architecture, smart contracts, security, testing, evaluation status, live demos, and original design specifications.

## Repository Root & Governance

| Document | Purpose |
| :--- | :--- |
| [README.md](../README.md) | Main project landing page: problem statement, Evidence/Claims/Consent thesis, architecture diagram, installation, CLI reference, configuration, and quickstart. |
| [SECURITY.md](../SECURITY.md) | Supported versions (`0.1.x`), private vulnerability reporting via GitHub Security Advisories, exposed-credential response guide, and known boundaries. |
| [CONTRIBUTING.md](../CONTRIBUTING.md) | Development setup, Rust/Solidity/JS coding and verification checks, commit conventions, and PR workflow. |
| [CHANGELOG.md](../CHANGELOG.md) | Keep-a-Changelog release history for `0.1.0`. |
| [LICENSE](../LICENSE) | Full verbatim Apache License, Version 2.0. |

## Core Technical Documentation

### Architecture
- [Architecture Overview](architecture/ARCHITECTURE.md) — Single-binary Rust runtime (`nosih-core`, `nosih-env`, `nosih-codetrace`, `nosih-export`, `nosih-app`), embedded UI hosting, and EVM JSON-RPC sync.
- [Smart Contracts Architecture](04_NOSIH_SMART_CONTRACTS_CODETRACE_AND_DATA_LOGIC.md) — Design, wiring, EIP-712 consent boundaries, and invariants of the 9 Solidity `0.8.24` contracts (`ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`, `MockTINR`) + `NosihCrypto.sol`.

### Security
- [Threat Model](security/THREAT_MODEL.md) — Trust boundaries, adversary capabilities, local vault and localhost server assumptions, smart-contract invariants, and current mitigations.
- [Security Checklist](security/SECURITY_CHECKLIST.md) — Control-by-control verification matrix across secrets, API hardening, smart contracts, and release integrity.

### Testing & Verification
- [Testing Guide](testing/TESTING.md) — Running Rust workspace tests (`cargo test --workspace`), Foundry invariant tests (`cd contracts && forge test -vv`), JS syntax checks (`node --check`), and offline `.nosihbundle` verification.

### Evaluation & Status
- [PS Alignment Matrix](evaluation/PS_ALIGNMENT_MATRIX.md) — Judge-ready traceability table mapping every **PS-BLK-02** and **PS-BLK-03** requirement to smart contracts, Rust crates, API endpoints, UI visualizations, and verification tests.
- [Implementation Status](evaluation/IMPLEMENTATION_STATUS.md) — Honest inventory of implemented components, test coverage, divergences from early design specs, and remaining roadmap items.
- [Reviewer Guide](evaluation/REVIEWER_GUIDE.md) — Structured evaluation guide for judges and technical reviewers.

### Demo & Walkthrough
- [Demo Script](demo/DEMO_SCRIPT.md) — Step-by-step walkthrough for both **Judge Simulation Mode** (offline) and **Live On-Chain Anvil Mode** (`DeployNosih.s.sol` + EIP-1193 wallet).

## Original Specification Archive (`docs/01`–`06`)

These six foundational design documents were authored prior to implementation and capture the full conceptual vision, PRD, and UI/visualization design system. Where the implemented `v0.1.0` codebase diverged for single-binary simplicity (for example, zero-dependency embedded vanilla HTML/CSS/JS instead of React/TypeScript, direct `reqwest` JSON-RPC instead of `alloy`, pure-Rust Winnowing instead of `tree-sitter`, and in-memory state instead of PostgreSQL/`sqlx`), defer to [README.md](../README.md) and [docs/evaluation/IMPLEMENTATION_STATUS.md](evaluation/IMPLEMENTATION_STATUS.md).

| # | Document | Scope |
| :---: | :--- | :--- |
| 01 | [01_NOSIH_README_OVERVIEW_AND_UI_DESIGN.md](01_NOSIH_README_OVERVIEW_AND_UI_DESIGN.md) | Executive overview, Evidence/Claims/Consent thesis, Archival Engineering Instrument UI design system, and Nova-family narrative. |
| 02 | [02_NOSIH_PRD_AND_FEATURE_SPECIFICATION.md](02_NOSIH_PRD_AND_FEATURE_SPECIFICATION.md) | Product requirements, user personas, functional flows, and acceptance criteria. |
| 03 | [03_NOSIH_RUST_APP_AND_ENV_CONNECTOR_ARCHITECTURE.md](03_NOSIH_RUST_APP_AND_ENV_CONNECTOR_ARCHITECTURE.md) | Rust workspace layout, Paste-All `.env` hub, health probes, and local vault architecture. |
| 04 | [04_NOSIH_SMART_CONTRACTS_CODETRACE_AND_DATA_LOGIC.md](04_NOSIH_SMART_CONTRACTS_CODETRACE_AND_DATA_LOGIC.md) | Smart-contract state machines, 10 invariants, CodeTrace Winnowing/Noisy-OR math, and OpenFund split logic. |
| 05 | [05_NOSIH_SUBAGENT_BUILD_PLAN_AND_EXECUTION_GUIDE.md](05_NOSIH_SUBAGENT_BUILD_PLAN_AND_EXECUTION_GUIDE.md) | Multi-workstream build plan and execution guide. |
| 06 | [06_NOSIH_VISUALIZATIONS_AND_FEATURE_INVENTORY_SPEC.md](06_NOSIH_VISUALIZATIONS_AND_FEATURE_INVENTORY_SPEC.md) | Visualization catalog, graph node/edge taxonomy, and complete feature inventory specification. |
