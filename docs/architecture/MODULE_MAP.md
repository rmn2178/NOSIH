# NOSIH Module Map & Dependency Matrix

This module map is verified directly against the root `Cargo.toml`, all five `crates/*/Cargo.toml` manifests, all ten Solidity files in `contracts/src/`, the embedded frontend files in `ui/`, the shell scripts in `scripts/`, and the GitHub Actions workflows in `.github/workflows/`.

---

## 1. Complete Module Dependency Table

| Module | Responsibility | Main files | Inputs | Outputs | Dependencies |
|---|---|---|---|---|---|
| **`nosih-core`** (Rust crate) | Pure domain types (19 `NodeType`, 9 `EdgeType`, 31 `EventType`, 6 `TrustLevel`), deterministic event-sourcing reducer (`fold_events_until`, `diff_states`, `state_root`), inherited credit & Merkle payout builder (`attribution.rs`), bus-factor risk radar (`risk.rs`), Nova family seed (`seed.rs`), and PS-BLK-03 Transaction Archaeology (`archaeology.rs`). | `crates/nosih-core/src/lib.rs`, `types.rs`, `graph.rs`, `attribution.rs`, `risk.rs`, `seed.rs`, `archaeology.rs` | `&[EventEnvelope]`, `until_ts: Option<i64>`, gross revenue amounts, basis-point weights, counterfactual dependency parameters | `GraphState`, SHA-256 `state_root`, `GraphDiff`, `CreditReport`, `SplitResult`, `MerkleDistribution`, `Vec<ProjectRiskScore>`, `ArchaeologySnapshot`, `CounterfactualSimulationResult` | Workspace crates: *none*<br>External (`Cargo.toml`): `serde`, `serde_json`, `sha2`, `hex` |
| **`nosih-env`** (Rust crate) | `.env` blob parser with line-level diagnostics (`parser.rs`), typed config & secret masking with contract env aliases (`config.rs`), `ChaCha20-Poly1305` local encrypted vault (`vault.rs`), and 7 live async subsystem probes (`checker.rs`). | `crates/nosih-env/src/lib.rs`, `parser.rs`, `config.rs`, `vault.rs`, `checker.rs` | Raw `.env` text, optional `ENCRYPTION_MASTER_KEY`, vault file path (`env.vault.json`), `NosihConfig` | `ParsedEnv` (entries + `ParseDiagnostic`), `NosihConfig`, `Vec<MaskedEnvVar>`, encrypted `VaultEnvelope` JSON, `SystemCheckReport` | Workspace crates: *none*<br>External (`Cargo.toml`): `serde`, `serde_json`, `tokio`, `reqwest`, `sha2`, `hex`, `chrono`, `thiserror`, `chacha20poly1305`, `rand`, `url`, `base64` |
| **`nosih-codetrace`** (Rust crate) | Forensic code reuse scanner: comment stripping & identifier alpha-normalization (`normalizer.rs`), MOSS Winnowing (`k=12, w=10`) & IDF rarity weighting (`winnow.rs`), Noisy-OR confidence & Tier A–F classification (`signals.rs`), offline fixtures + local dir + GitHub API scanner (`scanner.rs`). | `crates/nosih-codetrace/src/lib.rs`, `normalizer.rs`, `winnow.rs`, `signals.rs`, `scanner.rs` | Target repo (`NovaW`, `NovaV`, `ControlRepo`, local directory path, or GitHub URL) and upstream `reference_name` | `CodeTraceFinding` (`ReuseTier` A–F, `confidence`, `weighted_containment`, `signals`, `vendored_paths`, `textual_markers`, `evidence_hash`) | Workspace crates: *none*<br>External (`Cargo.toml`): `anyhow`, `chrono`, `hex`, `reqwest`, `serde`, `serde_json`, `sha2`, `tracing` |
| **`nosih-export`** (Rust crate) | Deterministic `.nosihbundle` ZIP archive builder (`bundler.rs`) and offline SHA-256 + `bundleRootHash` + NDJSON event-chain verifier (`verifier.rs`). | `crates/nosih-export/src/lib.rs`, `bundler.rs`, `verifier.rs` | `&GraphState`, `&[EventEnvelope]`, `project_name` (builder); raw `.nosihbundle` ZIP bytes (verifier) | `.nosihbundle` ZIP bytes (`manifest.json`, `graph/*`, `events/*`, `verify/*`), `BundleManifest`, `VerificationReport` | Workspace crates: `nosih-core`<br>External (`Cargo.toml`): `anyhow`, `chrono`, `hex`, `serde`, `serde_json`, `sha2`, `zip` |
| **`nosih-app`** (Rust binary `nosih`) | Clap CLI (`serve`, `dev`, `env check`, `scan`, `verify`), Axum REST server (27 `/api/*` routes), `rust-embed` static UI host (`../../ui/`), `AppState` event store/clock/auth, and EVM JSON-RPC verification & Anvil time sync (`sync.rs`). | `crates/nosih-app/src/main.rs`, `routes.rs`, `state.rs`, `assets.rs`, `sync.rs` | CLI flags, HTTP JSON/binary requests, encrypted vault on disk, EVM JSON-RPC responses | Embedded SPA HTTP responses, JSON API responses, `.nosihbundle` downloads, verified `TxReceiptInfo`, `Vec<SyncedLog>`, CLI JSON output | Workspace crates: `nosih-codetrace`, `nosih-core`, `nosih-env`, `nosih-export`<br>External (`Cargo.toml`): `anyhow`, `axum`, `chrono`, `clap`, `hex`, `mime_guess`, `reqwest`, `rust-embed`, `serde`, `serde_json`, `sha2`, `tokio`, `tower-http`, `tracing`, `tracing-subscriber`, `uuid` |
| **`NosihCrypto.sol`** (Solidity library/base) | Zero-dependency inline cryptographic and security primitives: `ReentrancyGuard`, `MerkleProof`, `ECDSA` (with EIP-2 `s`-value malleability guard), and `EIP712` domain/typed-data hashing. | `contracts/src/NosihCrypto.sol` | Merkle proofs/roots/leaves, 65-byte ECDSA signatures, EIP-712 domain & struct hashes | Boolean proof verification, recovered signer `address`, EIP-712 digests, `nonReentrant` modifier | Solidity `^0.8.24` (zero external imports) |
| **`MockTINR.sol`** (Solidity contract) | Demo ERC-20 token (`Test INR`, symbol `tINR`, 18 decimals) with open `mint` for local testing and OpenFund simulation. | `contracts/src/MockTINR.sol` | `mint`, `approve`, `transfer`, `transferFrom` calls | Token balances, allowances, `Transfer` and `Approval` events | Solidity `^0.8.24` (standalone) |
| **`ProjectRegistry.sol`** (Solidity contract) | Deterministic root project & fork registration (`keccak256(msg.sender, genesisCommitSha, genesisFingerprintRoot, nonce)`), release fingerprint anchoring, and `SuccessionManager`-gated `setMaintainer`. | `contracts/src/ProjectRegistry.sol` | `registerProject`, `registerFork`, `anchorRelease`, `setSuccessionManager`, `setMaintainer` | `projectId` (`bytes32`), `Project` & `Release` storage, `ProjectRegistered`, `ForkRegistered`, `ReleaseAnchored`, `MaintainerChanged` events | Solidity `^0.8.24` (wired at deploy time to `SuccessionManager` address via `setSuccessionManager`) |
| **`AttributionRegistry.sol`** (Solidity contract) | Append-only versioned attribution snapshots (Merkle root + IPFS CID), EIP-712 contributor `cosign`, and `contestAttribution`. | `contracts/src/AttributionRegistry.sol` | `publishSnapshot`, `cosign` (with EIP-712 signature), `contestAttribution` | Versioned `AttributionSnapshot`, `hasCosigned`/`cosignCount`, `Contestation[]`, `SnapshotPublished`, `AttributionCosigned`, `AttributionContested` events | `NosihCrypto.sol` (`ECDSA`, `EIP712`), `ProjectRegistry.sol` |
| **`AgreementManager.sol`** (Solidity contract) | Voluntary revenue-sharing state machine (`None`, `Proposed`, `Accepted`, `Declined`, `Independent`, `Amended`, `Terminated`) keyed strictly by `pairKey(childId, parentId)` with non-inheritance to sub-forks and prospective-only termination. | `contracts/src/AgreementManager.sol` | `propose`, `accept`, `decline`, `declareIndependent`, `amend`, `terminate` | Immutable `AgreementVersion[]` history, `activeVersion`, `getActiveAgreement(childId, parentId)`, agreement lifecycle events | `ProjectRegistry.sol` |
| **`RevenueVault.sol`** (Solidity contract) | Escrows ERC-20 revenue strictly under active `AgreementManager` terms with a 7-day dispute window; settles to maintainers (`settleRevenue`) or loads parent share into `PayoutDistributor` (`settleToDistributor`). | `contracts/src/RevenueVault.sol` | `payDirect`, `reportAttestedRevenue`, `simulateDemoRevenue`, `disputeRevenue`, `settleRevenue`, `settleToDistributor`, `setPayoutDistributor` | `RevenueRecord` escrow state, ERC-20 transfers/approvals, `PayoutDistributor.loadDistributionRoot` call, `RevenueRecorded`, `RevenueDisputed`, `RevenueSettled`, `RevenueSettledToDistributor` events | `NosihCrypto.sol` (`ReentrancyGuard`), `ProjectRegistry.sol`, `AgreementManager.sol`, `IERC20Minimal` (`MockTINR.sol`), `IPayoutDistributor` (`PayoutDistributor.sol`) |
| **`PayoutDistributor.sol`** (Solidity contract) | Gas-efficient Merkle pull-claim payout distributor with 256-bit word bitmap (`_claimedBitMap`) double-claim protection. | `contracts/src/PayoutDistributor.sol` | `setAuthorizedVault`, `loadDistributionRoot`, `claim(distId, index, account, amount, proof)` | Escrowed `Distribution` pools, `_claimedBitMap` bits, ERC-20 `transfer`, `DistributionRootLoaded`, `PayoutClaimed` events | `NosihCrypto.sol` (`ReentrancyGuard`, `MerkleProof`), `IERC20Payout` (`MockTINR.sol`) |
| **`ReuseClaims.sol`** (Solidity contract) | Evidence-backed reuse claim ledger (`Open`, `Acknowledged`, `Disputed`, `Superseded`) with a 14-day reply window. | `contracts/src/ReuseClaims.sol` | `submitClaim`, `acknowledge`, `dispute`, `supersede` | `ReuseClaim` records (tiers 1–3, reply deadlines, evidence/counter CIDs), `ReuseClaim*` events | `ProjectRegistry.sol` |
| **`SuccessionManager.sol`** (Solidity contract) | Maintainer continuity protocol with designated successors, opt-in `acceptRole`, liveness `ping`, capped 60-day `setVacation`, `flagInactive`, `challenge`, and `claimMaintainer`. | `contracts/src/SuccessionManager.sol` | `registerPolicy`, `acceptRole`, `ping`, `setVacation`, `flagInactive`, `challenge`, `claimMaintainer` | `SuccessionPolicy` state, calls `ProjectRegistry.setMaintainer`, emits `PolicyRegistered`, `MaintainerPinged`, `InactivityFlagged`, `MaintainerClaimed`, etc. | `ProjectRegistry.sol` |
| **`ExportAnchor.sol`** (Solidity contract) | On-chain anchoring of deterministic `.nosihbundle` root hashes and export scopes per registered project. | `contracts/src/ExportAnchor.sol` | `anchor(projectId, bundleRoot, scope)` | Append-only `ExportRecord[]`, `ExportGenerated` event | `ProjectRegistry.sol` |
| **Frontend: `ui/index.html`** | SPA shell defining the 3-step onboarding overlay, workspace top bar, 2D/3D graph canvas, Time Machine scrubber, OpenFund, CodeTrace, Succession, Archaeology, and Export panels. | `ui/index.html` | Loaded via `nosih-app` `assets.rs` (`rust-embed`) | DOM structure mounted by `app.js`, `graph.js`, `viz.js`, `web3.js` | `ui/styles.css`, `ui/web3.js`, `ui/graph.js`, `ui/viz.js`, `ui/app.js` |
| **Frontend: `ui/styles.css`** | Dual-theme (`graphite` and `paper`) editorial design system tokens, layout grid, cards, tables, and visualization styling. | `ui/styles.css` | CSS custom properties & `[data-theme]` attribute on `<html>` | Visual styling for all UI components and inline SVGs | None (zero external CSS frameworks) |
| **Frontend: `ui/graph.js`** | Interactive 2D and 3D orbital DAG canvas renderer (`NosihGraph`) with pan/zoom, lens filtering, node collapse/expand, and Time Machine diff highlighting. | `ui/graph.js` | Graph nodes/edges array, `lens`, `projection` (`2d`/`3d`), `timeIndex`, `diffHighlights` | HTML5 Canvas 2D/3D projection rendering and node/edge selection callbacks | None (zero external JS dependencies; Browser Canvas 2D API) |
| **Frontend: `ui/viz.js`** | Inline SVG visualization suite: OpenFund Sankey + licence boundary card, CodeTrace provenance treemap, Succession Gantt countdown strip, and 2×2 Maintainer Risk Radar matrix. | `ui/viz.js` | Structured OpenFund, CodeTrace, Succession, and Risk Radar data objects | Responsive inline `<svg>` DOM elements using `styles.css` theme variables | `ui/styles.css` CSS variables (zero external JS dependencies) |
| **Frontend: `ui/web3.js`** | Pure-JS Ethereum Keccak-256 (`0x01` padding), Solidity ABI encoder/decoder (`bytes32`, `uint256`, `uint64`, `uint16`, `address`, `string`, `address[]`, `bytes32[]`), custom revert decoder, and EIP-1193 wallet tx broadcaster (`window.NosihWeb3`). | `ui/web3.js` | Contract address, method arguments, expected `chainId`, `window.ethereum` provider | ABI-encoded calldata, signed `txHash`, polled transaction receipt, decoded custom Solidity error names | Browser EIP-1193 provider (`window.ethereum`, optional; zero external JS/CDN dependencies) |
| **Frontend: `ui/app.js`** | Main SPA application controller wiring onboarding, REST API calls (`/api/*`), persona/wallet state, graph/viz updates, live vs. simulated execution mode, and export downloads. | `ui/app.js` | User interactions, `/api/*` JSON responses, `window.NosihWeb3` receipts | State synchronization across `index.html`, `NosihGraph`, `viz.js`, and backend REST endpoints | `ui/index.html`, `ui/graph.js`, `ui/viz.js`, `ui/web3.js`, `nosih-app` REST API |
| **Script: `scripts/build-macos-app.sh`** | Packages compiled `nosih` binary into a standalone macOS `Nosih.app` bundle with launcher wrapper (`Contents/MacOS/nosih`), `Info.plist`, and `.app.zip` archive. | `scripts/build-macos-app.sh` | `--binary`, `--output-dir`, `--zip-name`, `--version` (defaults to `target/release/nosih`) | `dist/Nosih.app`, `dist/Nosih-macos-<arch>.app.zip` | `bash`, compiled `nosih` binary, `ditto` (or `zip`) |
| **Script: `scripts/deploy-local.sh`** | Deploys all 9 Solidity contracts via `contracts/script/DeployNosih.s.sol` to local Anvil/EVM RPC and extracts `CONTRACT_*` `.env` output. | `scripts/deploy-local.sh` | `EVM_RPC_URL` (default `http://127.0.0.1:8545`), `DEPLOYER_PRIVATE_KEY` (default Anvil account #0) | Broadcasted on-chain deployments + printed `CONTRACT_*_ADDRESS=0x...` lines | `bash`, Foundry `forge`, `contracts/script/DeployNosih.s.sol` |
| **Script: `scripts/verify-bundle.sh`** | Offline CLI verifier for `.nosihbundle` archives preferring `nosih verify`, with fallbacks to Python 3 SHA-256 + `bundleRootHash` verification or `jq` + `sha256sum`/`shasum`. | `scripts/verify-bundle.sh` | `<path/to/file.nosihbundle>` | Per-file SHA-256 & `bundleRootHash` verification status (exit `0` valid, `1` invalid) | `bash`, `nosih` binary (or `python3` / `jq` + `sha256sum`/`shasum`) |
| **CI/CD: `.github/workflows/ci.yml`** | Continuous integration on all pushes and pull requests verifying Rust workspace compilation/tests and Foundry contract compilation/invariant tests. | `.github/workflows/ci.yml` | Git push / PR events | CI pass/fail status for `rust-check-and-test` and `solidity-foundry-test` | `actions/checkout@v4`, `dtolnay/rust-toolchain@stable`, `Swatinem/rust-cache@v2`, `foundry-rs/foundry-toolchain@v1` |
| **CI/CD: `.github/workflows/release.yml`** | Multi-platform release pipeline building `nosih` for `macos-arm64`, `macos-x64`, `linux-x64`, and `windows-x64`, packaging installers/archives, computing `SHA256SUMS.txt`, and publishing a GitHub Release. | `.github/workflows/release.yml` | Push to `main`/`master`, `v*` tag, or `workflow_dispatch` | `.dmg`, `.app.zip`, `.tar.gz`, `.deb`, `.exe`, `.zip`, `SHA256SUMS.txt`, GitHub Release | `actions/checkout@v4`, `dtolnay/rust-toolchain@stable`, `Swatinem/rust-cache@v2`, `actions/upload-artifact@v4`, `actions/download-artifact@v4`, `softprops/action-gh-release@v2`, `scripts/build-macos-app.sh`, `hdiutil`, `dpkg-deb` |

---

## 2. Rust Workspace Dependency Graph

Verified directly from `crates/*/Cargo.toml`:

```mermaid
graph TD
    App["nosih-app (bin: nosih)"]
    Export["nosih-export"]
    Core["nosih-core"]
    Env["nosih-env"]
    Trace["nosih-codetrace"]

    App --> Core
    App --> Env
    App --> Trace
    App --> Export
    Export --> Core
```

- `nosih-core`, `nosih-env`, and `nosih-codetrace` have **zero internal workspace dependencies**, allowing independent unit testing and clean compilation boundaries.
- `nosih-export` depends only on `nosih-core` (for `GraphState` and `EventEnvelope`).
- `nosih-app` is the sole composition root, uniting all four library crates and embedding `ui/` at compile time.

---

## 3. Solidity Contract Import & Wiring Graph

Verified directly from `contracts/src/*.sol` imports and `contracts/script/DeployNosih.s.sol`:

```mermaid
graph TD
    Crypto["NosihCrypto.sol (ReentrancyGuard, MerkleProof, ECDSA, EIP712)"]
    TINR["MockTINR.sol (ERC-20 tINR)"]
    PR["ProjectRegistry.sol"]
    AR["AttributionRegistry.sol"]
    AM["AgreementManager.sol"]
    RV["RevenueVault.sol"]
    PD["PayoutDistributor.sol"]
    RC["ReuseClaims.sol"]
    SM["SuccessionManager.sol"]
    EA["ExportAnchor.sol"]

    AR --> Crypto
    AR --> PR
    AM --> PR
    RC --> PR
    SM --> PR
    EA --> PR
    RV --> Crypto
    RV --> PR
    RV --> AM
    RV -.->|"IERC20Minimal"| TINR
    RV -.->|"IPayoutDistributor (wired via setPayoutDistributor)"| PD
    PD --> Crypto
    PD -.->|"IERC20Payout"| TINR
    PR -.->|"setSuccessionManager (wired at deploy)"| SM
    PD -.->|"setAuthorizedVault (wired at deploy)"| RV
```
