# Nosih — Testing & Verification Guide (`v0.1.0`)

This document provides the exact verification commands, a complete inventory of every automated test in the repository, CI coverage details, and an honest accounting of current test gaps.

---

## 1. Exact Verification Commands

All commands below are run from the repository root unless otherwise noted.

### 1.1 Rust Workspace Checks & Unit Tests

```bash
# Type-check and compile all 5 workspace crates (nosih-core, nosih-env, nosih-codetrace, nosih-export, nosih-app)
cargo check --workspace

# Execute all Rust unit tests across the workspace
cargo test --workspace

# Optional: verbose output showing every passing test name
cargo test --workspace -- --nocapture
```

Makefile shortcut: `make test`

### 1.2 Solidity Smart Contract Build & Foundry Invariant Tests

The Solidity suite (`contracts/`, Solidity `0.8.24`, `via_ir = true`) has **zero external submodule or `forge-std` dependencies** and builds/tests completely offline.

```bash
cd contracts && forge build && forge test -vv
```

Makefile shortcut: `make contracts-test`

### 1.3 Frontend JavaScript Syntax Checks

```bash
# Check every embedded UI script (zero-dependency vanilla JS)
node --check ui/*.js
```

> **Note:** On shells or environments where `node --check` accepts only one file per invocation or glob expansion varies, verify each file explicitly:
> ```bash
> for f in ui/*.js; do node --check "$f" && echo "OK: $f"; done
> ```

### 1.4 Shell Script Syntax Checks

```bash
bash -n scripts/*.sh
```

Covers `scripts/build-macos-app.sh`, `scripts/deploy-local.sh`, and `scripts/verify-bundle.sh`.

### 1.5 Offline `.nosihbundle` Cryptographic Verification

After exporting a lineage bundle (e.g., `nova-family.nosihbundle` from `GET /api/export/bundle` or the UI Export Center):

```bash
# Using the compiled Rust binary (exits 0 if valid, 1 if tampered or invalid)
nosih verify nova-family.nosihbundle

# Or via Cargo directly
cargo run --bin nosih -- verify nova-family.nosihbundle

# Or via the standalone wrapper script (uses `nosih` binary if present, falls back to Python 3 / jq SHA-256 verifier)
./scripts/verify-bundle.sh nova-family.nosihbundle
```

---

## 2. CI / CD Automated Verification (`.github/workflows/`)

| Workflow | Trigger | Jobs & Commands Executed |
| :--- | :--- | :--- |
| `.github/workflows/ci.yml` | `push` (all branches), `pull_request` | **1. `rust-check-and-test`** (`ubuntu-latest`): `cargo check --workspace`, `cargo test --workspace`<br>**2. `solidity-foundry-test`** (`ubuntu-latest`, `working-directory: contracts`): `forge build`, `forge test -vv` |
| `.github/workflows/release.yml` | `push` (`main`, `master`, `v*`), `workflow_dispatch` | Compiles `cargo build --release --bin nosih --target <target>` across 4 targets (`aarch64-apple-darwin`, `x86_64-apple-darwin`, `x86_64-unknown-linux-gnu`, `x86_64-pc-windows-msvc`), packages `.dmg`/`.app.zip`/`.deb`/`.exe`/`.zip`/`.tar.gz`, generates `SHA256SUMS.txt`, and publishes to GitHub Releases. |

> **CI Note:** `ci.yml` requires zero secrets or external API keys. JS syntax checks (`node --check ui/*.js`) and Bash checks (`bash -n scripts/*.sh`) are not currently wired into `ci.yml` (listed under Test Gaps below).

---

## 3. Complete Inventory of Rust Unit Tests (`10` `#[test]` Functions)

Every `#[cfg(test)]` module across `crates/` in `v0.1.0`:

| # | Crate & File | Test Function | What It Verifies |
| :-: | :--- | :--- | :--- |
| 1 | `crates/nosih-codetrace/src/normalizer.rs:229` | `test_strip_comments_and_normalize` | Verifies that `normalize_source` strips `/* ... */` and `// ...` comments and alpha-normalizes renamed function/parameter identifiers so structurally identical functions produce identical normalized token streams. |
| 2 | `crates/nosih-codetrace/src/winnow.rs:159` | `test_winnowing_rightmost_tie_breaking_and_containment` | Verifies MOSS-style Winnowing (`k = 12, w = 10`, rightmost-minimum tie-breaking) plus IDF weighting (`compute_idf_weights` and `weighted_containment`) returns `1.0` containment (within `1e-9`) when all identifiers in a Rust function are renamed. |
| 3 | `crates/nosih-codetrace/src/signals.rs:131` | `test_noisy_or_formula` | Verifies `noisy_or_confidence` matches exact $1 - \prod_i (1 - w_i \cdot s_i)$ arithmetic within `1e-9` and that `classify_tier` maps a 62% containment / 12-file / 0-commit finding to `ReuseTier::B`. |
| 4 | `crates/nosih-core/src/attribution.rs:453` | `test_merkle_distribution_root_and_proofs` | Verifies `split_revenue_bps(1_000_000, 1000, ...)` and `build_merkle_distribution` produce a deterministic 32-byte `0x`-prefixed Merkle root, `total_amount == 100_000`, valid proofs for all 3 leaves (`alice`, `dev-a`, `dev-b`), and rejection of a tampered root (`0xffff...`). |
| 5 | `crates/nosih-core/src/attribution.rs:490` | `test_merkle_distribution_empty_and_single` | Verifies edge cases for `build_merkle_distribution`: an empty allocation slice yields a zero-hash root (`0x0000...`), and a single allocation yields an empty proof where `leaf_hash == root` and verifies cleanly. |
| 6 | `crates/nosih-core/src/archaeology.rs:485` | `test_archaeology_seed_and_counterfactual` | Verifies `seed_archaeology_snapshot` totals (`total_promised_inr == 8_000_000`, `total_executed_inr == 7_200_000`, `funding_gap_inr == 800_000`, `underfunded_critical_count == 2`), `simulate_counterfactual("dep-keccak-tiny")` yields `CRITICAL` band with score `>= 0.75`, and `build_evidence_report_md` includes provenance labels (`On-chain verified`, `Inferred`) with a 64-char SHA-256 hex digest. |
| 7 | `crates/nosih-env/src/config.rs:569` | `test_from_map_accepts_deploy_nosih_address_aliases` | Verifies `NosihConfig::from_map` accepts all 9 `*_ADDRESS` aliases printed by `DeployNosih.s.sol` (`MOCK_TINR_ADDRESS`, `PROJECT_REGISTRY_ADDRESS`, `ATTRIBUTION_REGISTRY_ADDRESS`, `REUSE_CLAIMS_ADDRESS`, `AGREEMENT_MANAGER_ADDRESS`, `REVENUE_VAULT_ADDRESS`, `PAYOUT_DISTRIBUTOR_ADDRESS`, `SUCCESSION_MANAGER_ADDRESS`, `EXPORT_ANCHOR_ADDRESS`) and binds all 9 contract entries. |
| 8 | `crates/nosih-app/src/routes.rs:2124` | `test_validate_contributors_strict_sum` | Verifies `validate_contributors` rejects sums != `10_000` bps (e.g., 120%), rejects whitespace-only names, rejects zero-weight contributors, accepts exact `10_000` bps splits, and allows an empty list (which falls back to default contributors). |
| 9 | `crates/nosih-app/src/routes.rs:2184` | `test_is_authorized_successor` | Verifies `is_authorized_successor` authorizes matching designated successors across case/persona normalization (`"dev-a"`, `"Dev A"`, `"dev-b"`) and rejects unauthorized actors (`"attacker"`, `"alice"`). |
| 10 | `crates/nosih-app/src/routes.rs:2194` | `test_openfund_split_and_merkle_distribution` | Verifies end-to-end route-level integration between `split_revenue_bps`, `build_merkle_distribution`, and `verify_merkle_proof` for a `1_000_000` gross revenue / `1000` bps (10%) split across 3 contributors. |

> **Crate with 0 unit tests:** `crates/nosih-export` currently has **no** `#[cfg(test)]` unit tests.

---

## 4. Complete Inventory of Solidity Foundry Tests (`contracts/test/NosihInvariants.t.sol`)

`NosihInvariantsTest` deploys all 9 protocol contracts (`MockTINR`, `ProjectRegistry`, `AttributionRegistry`, `ReuseClaims`, `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `SuccessionManager`, `ExportAnchor`), registers a 3-tier lineage (`parentId` → `childId` → `subForkId`), and runs **10 invariant tests + 1 additional protocol coverage test (11 total)**:

| # | Test Function | Contracts Exercised | What It Verifies |
| :-: | :--- | :--- | :--- |
| 1 | `test_Invariant1_NoDistributionWithoutAcceptedAgreement` | `RevenueVault`, `AgreementManager` | Verifies `payDirect`, `reportAttestedRevenue`, and `simulateDemoRevenue` all revert with `NoAcceptedAgreement()` when no agreement exists, when an agreement is only `Proposed`, when `Declined`, or when the child calls `declareIndependent()`. |
| 2 | `test_Invariant2_ExactBpsSum` | `AgreementManager`, `RevenueVault`, `MockTINR` | Verifies integer basis-point arithmetic on an odd wei amount (`100_001` wei at `333` bps) satisfies `parentShare + childRemainder == amount` with zero dust, tags the record `RevenueSource.Simulated`, enforces the 7-day dispute window (`DisputeWindowActive()`), and settles exact balances after `vm.warp(+7 days + 1)`. |
| 3 | `test_Invariant3_NoSubForkInheritance` | `AgreementManager`, `RevenueVault`, `ProjectRegistry` | Verifies that an active `1,500` bps agreement between `childId` and `parentId` is **never** inherited by `subForkId` (neither `subFork → parent` nor `subFork → child` is active), and `RevenueVault.payDirect(subForkId, parentId, ...)` reverts with `NoAcceptedAgreement()`. |
| 4 | `test_Invariant4_NoClaimBeforeChallengeWindow` | `SuccessionManager`, `ProjectRegistry` | Verifies a 90-day inactivity / 14-day challenge policy: `flagInactive` reverts with `NotInactiveYet()` at day 89, succeeds at day 90; `claimMaintainer` reverts with `ChallengeWindowActive()` 1 second before expiry, and succeeds 1 second later—updating `projectRegistry.maintainerOf(parentId)` to `successor1`. |
| 5 | `test_Invariant5_AttackerTakeoverRevert` | `ProjectRegistry`, `SuccessionManager` | Verifies four takeover paths revert cleanly: (a) direct `ProjectRegistry.setMaintainer` by attacker reverts with `OnlySuccessionManager()`, (b) attacker `acceptRole` reverts with `NotDesignatedSuccessor()`, (c) attacker `claimMaintainer` after expiry reverts with `NotDesignatedSuccessor()`, and (d) designated `successor2` who never called `acceptRole` reverts with `RoleNotAccepted()`. |
| 6 | `test_Invariant6_MaintainerPingCancelsSuccession` | `SuccessionManager`, `ProjectRegistry` | Verifies `setVacation` rejects durations `> 60 days` (`VacationTooLong()`), accepts `60 days` to extend the inactivity anchor, allows `ping()` mid-challenge window to cancel an active succession, and ensures a subsequent `claimMaintainer()` reverts with `SuccessionNotFlagged()`. |
| 7 | `test_Invariant7_ImmutableAgreementVersions` | `AgreementManager` | Verifies that proposing a `v2` amendment (`800` bps) keeps `v1` (`500` bps) active until accepted, activates `v2` upon child acceptance, and preserves `v1`'s historical `bps`, `termsCid`, and `Amended` state immutably via `getAgreementVersion`. |
| 8 | `test_Invariant8_ProspectiveOnlyTermination` | `AgreementManager`, `RevenueVault`, `MockTINR` | Verifies that terminating an active agreement cancels any pending amendment (`accept` reverts with `NoPendingProposal()`), blocks future revenue (`payDirect` reverts with `NoAcceptedAgreement()`), yet allows pre-termination revenue to settle normally after the 7-day dispute window. |
| 9 | `test_Invariant9_NoDoubleClaim` | `PayoutDistributor`, `MockTINR` | Verifies sorted-pair Merkle proof verification and 256-bit claimed bitmap: first `claim()` transfers exact `600 ether` to Alice and sets `isClaimed(1, 0) == true`; a second identical `claim()` reverts with `AlreadyClaimed()`. |
| 10 | `test_Invariant10_RevenueVaultToPayoutDistributorMerkleClaim` | `AgreementManager`, `RevenueVault`, `PayoutDistributor`, `MockTINR` | Verifies end-to-end ₹10,00,000 (`1_000_000 ether`) 10% (`1_000` bps) simulated revenue split settled via `settleToDistributor(recordId, merkleRoot)` (child receives `900,000 ether`, distributor escrows `100,000 ether`), followed by 3-leaf Merkle claims by Alice (`50k`), Dev A (`30k`), and Dev B (`20k`) emptying escrow to `0` and reverting double-claim with `AlreadyClaimed()`. |
| 11 | `test_AttributionCosignAndReuseClaimsAndExportAnchor` | `AttributionRegistry`, `ReuseClaims`, `ExportAnchor` | Additional coverage test verifying: (a) `AttributionRegistry.publishSnapshot` + EIP-712 `getCosignDigest` + `cosign()` ECDSA recovery, (b) `ReuseClaims.submitClaim` + 14-day reply window expiry (`ReplyWindowExpired()`), and (c) `ExportAnchor.anchor` + `getExportCount`. |

---

## 5. Honest List of Current Test Gaps

To maintain full engineering transparency for reviewers and judges, the following test coverage gaps exist in `v0.1.0`:

1. **No Automated Browser E2E Tests:** There is no Playwright, Cypress, or Selenium suite exercising the 5-zone UI, 3-step onboarding modal, Judge Simulation Mode stages, or EIP-1193 MetaMask transaction flows.
2. **No Live Mainnet or Public Testnet Integration Tests in CI:** `ci.yml` runs offline unit/Foundry tests only; there is no CI job deploying to Polygon Amoy, Sepolia, or a live Anvil instance to test `POST /api/tx/verify` and `POST /api/chain/sync` end-to-end against a live RPC node.
3. **Zero Unit Tests in `crates/nosih-export`:** Neither `bundler.rs` (`.nosihbundle` ZIP generation) nor `verifier.rs` (offline tamper detection, `bundleRootHash` recomputation, event chain ordering) has automated `#[test]` coverage yet.
4. **No Automated HTTP Router / API Integration Tests:** None of the 27 Axum endpoints in `crates/nosih-app/src/routes.rs` are tested via `tower::ServiceExt::oneshot` or a live test server (only 3 helper functions in `routes.rs` have unit tests).
5. **Untested Rust Core/Env Modules:** No unit tests exist yet for:
   - `nosih-core/src/graph.rs` (`fold_events_until`, `diff_states`, `state_root` determinism)
   - `nosih-core/src/risk.rs` (`compute_risk_radar`)
   - `nosih-env/src/parser.rs` (BOM, multiline PEM, quotes, diagnostics)
   - `nosih-env/src/vault.rs` (ChaCha20-Poly1305 encrypt/decrypt round-trip)
   - `nosih-env/src/checker.rs` (async health probes)
   - `nosih-app/src/sync.rs` (receipt parsing, `eth_getLogs` decoding, Anvil time sync)
   - `nosih-codetrace/src/scanner.rs` (local filesystem scan and GitHub API tree scan)
6. **No Stateful Foundry Fuzz / Invariant Campaign:** `NosihInvariants.t.sol` verifies all 10 invariants via deterministic unit test scenarios rather than randomized `forge` stateful handler fuzzing (`invariant_*` with 256+ runs).
7. **No Automated JS Unit Tests for `ui/web3.js`:** The pure-JS Keccak-256 implementation, Solidity ABI encoder, and custom error selector decoder in `ui/web3.js` are syntax-checked with `node --check` but lack automated test vectors against Foundry/ethers reference encodings.
8. **CI Does Not Yet Run JS/Bash/Bundle Checks:** `node --check ui/*.js`, `bash -n scripts/*.sh`, and a round-trip `nosih verify` smoke test are not yet included in `.github/workflows/ci.yml`.
