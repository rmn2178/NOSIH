# Changelog

All notable changes to **NOSIH** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-12-04

Initial open-source release of NOSIH — the single-binary Rust runtime, Foundry smart-contract suite, CodeTrace reuse scanner, offline `.nosihbundle` verifier, and embedded Archival Engineering Instrument UI.

### Added

- **Rust Workspace (5 Crates, Edition 2021)**
  - `nosih-core`: Lineage graph types, Nova-family deterministic seed dataset, contributor attribution ledger, OpenFund voluntary revenue-split calculator, maintainer risk radar, and PS-BLK-03 Software & Transaction Archaeology models with explicit provenance labels (`On-chain verified`, `Source verified`, `Inferred`).
  - `nosih-env`: Bulk `.env` parser with line diagnostics, 7-group typed `NosihConfig` with secret masking (`mask_secret`), live subsystem health checks (`run_all_checks`), and ChaCha20-Poly1305 encrypted local vault (`~/.nosih/env.vault.json`).
  - `nosih-codetrace`: MOSS-style Winnowing fingerprinting, source normalizer, IDF-weighted similarity, Noisy-OR signal aggregation, and local/GitHub/fixture (`NovaW`, `NovaV`, `ControlRepo`) repository scanner.
  - `nosih-export`: Deterministic `.nosihbundle` ZIP archive bundler (`manifest.json` + SHA-256 per-file digests + `nosih-bundle-root-v1` root hash) and offline verifier.
  - `nosih-app`: Axum HTTP API server (27 `/api/*` endpoints), `rust-embed` static UI host, EVM JSON-RPC receipt verification and `eth_getLogs` contract sync (`sync.rs`), and Clap CLI (`serve`, `dev`, `env check`, `scan`, `verify`).
- **Solidity Smart Contracts (Foundry, Solidity `0.8.24`, Cancun EVM)**
  - 9 deployable contracts (`MockTINR`, `ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`) plus shared `NosihCrypto` library.
  - Zero-dependency Foundry deployment script (`contracts/script/DeployNosih.s.sol`) and local Anvil helper (`scripts/deploy-local.sh`).
  - Protocol invariant test suite (`contracts/test/NosihInvariants.t.sol`) covering 10 core invariants plus attribution co-signing, reuse claims, and export anchoring.
- **Embedded Zero-Dependency Web UI (`ui/`)**
  - 3-step onboarding launch gate: Paste `.env` All At Once, 7-probe live System Checks, and Sign-In & Launch (EIP-1193 wallet or local Judge Simulation Mode).
  - Pure-JS Ethereum Keccak-256 (`0x01` domain padding), Solidity ABI encoder/decoder, custom revert error decoder, and receipt waiter in `ui/web3.js` with zero external CDN dependencies.
  - Interactive lineage graph (`ui/graph.js`), visualizations (`ui/viz.js`), and Graphite/Paper archival instrument styling (`ui/styles.css`).
- **Packaging, Scripts & CI/CD**
  - GitHub Actions CI workflow (`.github/workflows/ci.yml`) running `cargo check --workspace`, `cargo test --workspace`, `forge build`, and `forge test -vv`.
  - Automated cross-platform GitHub Release workflow (`.github/workflows/release.yml`) building macOS (`arm64` & `x86_64` `.dmg`, `.app.zip`, `.tar.gz`), Linux (`x86_64` `.deb`, `.tar.gz`, standalone binary), Windows (`x86_64` `.exe`, `.zip`), and `SHA256SUMS.txt`.
  - Helper scripts: `scripts/build-macos-app.sh`, `scripts/deploy-local.sh`, `scripts/verify-bundle.sh` (with Python 3 and `jq` fallbacks).
- **Documentation & Governance Files**
  - Comprehensive `README.md`, verbatim `LICENSE` (Apache-2.0), `SECURITY.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, and `docs/INDEX.md`.

### Fixed

- Added contract address environment variable aliases in `nosih-env` (`config.rs`) so both `.env.example` names (`CONTRACT_LINEAGE_GRAPH`, `CONTRACT_REVENUE_SPLITTER`, etc.) and `DeployNosih.s.sol` / `*_ADDRESS` outputs (`CONTRACT_EXPORT_ANCHOR`, `CONTRACT_PAYOUT_DISTRIBUTOR`, `EXPORT_ANCHOR_ADDRESS`, etc.) bind cleanly to all 9 contract slots.
- Aligned `scripts/verify-bundle.sh` Python fallback root-hash verification with `nosih-bundle-root-v1` domain separation used by `nosih-export`.
