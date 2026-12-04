# NOSIH Security Control Checklist (v0.1.0)

> **Status Definitions (strictly enforced):**
> - **`Implemented and verified`** — Control is implemented in source code **and** covered by explicit unit tests (`cargo test --workspace`), Foundry invariant tests (`forge test -vv`), or CI checks (`.github/workflows/ci.yml`, `.github/workflows/release.yml`) inspected in this repository.
> - **`Needs verification`** — Control is implemented in source code, but lacks dedicated automated test coverage, requires live/runtime verification, or has partial gaps/edge cases.
> - **`Not implemented / planned`** — Control is not yet built in v0.1.0.
>
> **Audit Note:** No external third-party security audit has been performed on NOSIH v0.1.0.

---

## Summary Matrix

| # | Security Area | Status | Primary Code / Test Evidence |
| --- | --- | --- | --- |
| 1 | Secrets management | `Needs verification` | `crates/nosih-env/src/{vault,config}.rs`, `.gitignore` |
| 2 | Environment configuration | `Implemented and verified` (alias mapping) / `Needs verification` (parser & probes) | `crates/nosih-env/src/{config,parser,checker}.rs` |
| 3 | API authorization & HTTP hardening | `Needs verification` (localhost CORS, 2 MiB limit, security headers) / `Not implemented / planned` (session auth & rate limiting) | `crates/nosih-app/src/{routes,state}.rs` |
| 4 | Input validation | `Implemented and verified` (contributor weights) / `Needs verification` (API/paths/CIDs) | `crates/nosih-app/src/routes.rs`, `contracts/src/*.sol` |
| 5 | Wallet signatures | `Implemented and verified` (on-chain EIP-712) / `Not implemented / planned` (backend SIWE) | `contracts/src/{NosihCrypto,AttributionRegistry}.sol`, `routes.rs` |
| 6 | Replay protection | `Implemented and verified` (on-chain) / `Not implemented / planned` (backend auth) | `contracts/src/{NosihCrypto,AttributionRegistry,ProjectRegistry}.sol`, `routes.rs` |
| 7 | Smart-contract access control | `Implemented and verified` (core invariants + `RevenueVault` `UnauthorizedSettler`) / `Needs verification` (gaps in `AgreementManager`, `ReuseClaims`) | `contracts/src/*.sol`, `contracts/test/NosihInvariants.t.sol` |
| 8 | Reentrancy and withdrawal patterns | `Implemented and verified` (Merkle pull + guards) / `Needs verification` (push settlement & dispute lock) | `contracts/src/{NosihCrypto,RevenueVault,PayoutDistributor}.sol` |
| 9 | Revenue accounting | `Implemented and verified` (exact bps & Merkle tests) / `Needs verification` (Rust/Solidity hash alignment) | `contracts/src/RevenueVault.sol`, `crates/nosih-core/src/attribution.rs` |
| 10 | Succession authorization | `Implemented and verified` (on-chain + Rust helper) / `Needs verification` (API actor spoofing & clock) | `contracts/src/SuccessionManager.sol`, `crates/nosih-app/src/routes.rs` |
| 11 | IPFS storage | `Needs verification` (connectivity probe) / `Not implemented / planned` (live pinning & encryption) | `crates/nosih-env/src/checker.rs`, `crates/nosih-app/src/routes.rs` |
| 12 | Export integrity | `Needs verification` (hash & root verification) / `Not implemented / planned` (bundle signing & ZIP-bomb guards) | `crates/nosih-export/src/{bundler,verifier}.rs`, `contracts/src/ExportAnchor.sol` |
| 13 | Logging and error handling | `Needs verification` | `crates/nosih-app/src/{main,routes}.rs`, `ui/web3.js` |
| 14 | Dependency security | `Needs verification` (zero-CDN UI / inline Sol) / `Not implemented / planned` (`Cargo.lock`, `cargo audit`, Slither) | `Cargo.toml`, `.github/workflows/ci.yml` |
| 15 | Release integrity | `Needs verification` (`SHA256SUMS.txt` in workflow) / `Not implemented / planned` (signing/provenance) | `.github/workflows/release.yml` |

---

## Detailed Control Checklist

### 1. Secrets Management

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Encrypted at-rest `.env` vault using AEAD (`ChaCha20-Poly1305`) with random 96-bit nonces | `Needs verification` | Implemented in `crates/nosih-env/src/vault.rs` (`save_encrypted_vault`, `load_encrypted_vault`); no unit tests exist for `vault.rs`. |
| Secret masking in API responses (`/api/status`, `/api/env/paste`) | `Needs verification` | Implemented in `crates/nosih-env/src/config.rs` (`NosihConfig::masked_summary`, `mask_secret`); no dedicated unit test asserts secret redaction. |
| Git exclusion of `.env`, `.env.local`, and `.nosih-data/` | `Implemented and verified` | Verified in `.gitignore` lines 9–11. |
| `0o600` Unix owner-only permissions on vault key file (`~/.nosih/local.key`) | `Needs verification` | Implemented in `crates/nosih-env/src/vault.rs` via `std::os::unix::fs::PermissionsExt` (`0o600`); requires automated Unix permission unit test. |
| Strong password-based KDF (Argon2id/scrypt with salt) & memory zeroization | `Not implemented / planned` | `vault.rs::derive_sha256_key` still uses single-pass unsalted `SHA-256` without `zeroize`. |
| Prevent raw secrets from persisting in browser JS state | `Not implemented / planned` | `ui/app.js::handleSaveParseEnv` copies raw `.env` key-values (including secrets) into `state.envMap`. |

### 2. Environment Configuration

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Contract address alias resolution across all 9 NOSIH contracts | `Implemented and verified` | `crates/nosih-env/src/config.rs::NosihConfig::from_map` verified by `test_from_map_accepts_deploy_nosih_address_aliases` (run in `ci.yml` `cargo test --workspace`). |
| `.env` parser handling quotes, comments, multiline PEMs, and duplicate-key warnings | `Needs verification` | Implemented in `crates/nosih-env/src/parser.rs::parse_env_blob`; lacks unit tests in `crates/nosih-env`. |
| Live subsystem probes (RPC chain ID match, contract bytecode via `eth_getCode`, IPFS, GitHub, storage, Discord webhook URL format) | `Needs verification` | Implemented in `crates/nosih-env/src/checker.rs::run_all_checks` with 5s HTTP timeouts; requires live runtime verification and unit tests. |
| Restrict `POST /api/env/paste` from cross-origin/unauthenticated overwrites | `Needs verification` | Cross-origin browser overwrites are now blocked by the localhost CORS allowlist in `routes.rs::build_router`, though `post_env_paste` still lacks session auth. |

### 3. API Authorization

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Session-token / cookie authentication on mutating REST endpoints | `Not implemented / planned` | `crates/nosih-app/src/state.rs::AppState.auth` is a single global in-memory struct; no auth middleware protects any route in `routes.rs::build_router`. |
| Restrictive CORS policy (localhost allowlist) | `Needs verification` | Implemented in `crates/nosih-app/src/routes.rs::build_router` allowing only loopback/localhost origins (`127.0.0.1`, `localhost`, `[::1]`). |
| Explicit request body size limit (2 MiB `DefaultBodyLimit`) & HTTP security headers | `Needs verification` | Implemented in `crates/nosih-app/src/routes.rs::build_router` (`DefaultBodyLimit::max(2 * 1024 * 1024)` + `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Content-Security-Policy` headers). |
| Per-client rate-limiting middleware | `Not implemented / planned` | No rate-limiting middleware (`tower_governor`) is mounted yet in `routes.rs::build_router`. |
| Disable demo-only persona switching and clock fast-forward when `NOSIH_DEMO_MODE=false` | `Not implemented / planned` | `POST /api/auth/switch-persona` and `POST /api/succession/fast-forward` remain callable regardless of `cfg.app.demo_mode`. |

### 4. Input Validation

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Strict contributor attribution weight validation (`weight_bps > 0`, sum == `10_000` bps, non-empty names) | `Implemented and verified` | `crates/nosih-app/src/routes.rs::validate_contributors` verified by unit test `test_validate_contributors_strict_sum`. |
| Fork revenue-share bounds (`<= 10_000` bps), non-empty project/fork names, duplicate & parent existence checks | `Needs verification` | Implemented in `routes.rs::post_registry_project` and `post_registry_fork`; no HTTP handler integration tests yet. |
| EVM address and transaction hash format validation | `Needs verification` | Implemented in `checker.rs::is_hex_address`, `sync.rs::is_valid_tx_hash`, and `ui/web3.js::isValidAddress`; lacks dedicated unit tests. |
| Local path sandboxing & symlink/size/depth caps for CodeTrace scans | `Not implemented / planned` | `routes.rs::post_codetrace_scan` passes arbitrary `req.target` / `req.parent` to `scanner.rs::scan_local_path` without directory allowlisting, symlink blocking, or file-size limits. |
| SSRF prevention on `POST /api/tx/verify` (`rpc_url` parameter) | `Not implemented / planned` | `routes.rs::post_tx_verify` allows caller-supplied `req.rpc_url` to override configured `EVM_RPC_URL` without host/scheme allowlisting. |

### 5. Wallet Signatures

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| On-chain EIP-712 typed-data digest and ECDSA recovery with EIP-2 low-`s` malleability guard | `Implemented and verified` | `contracts/src/NosihCrypto.sol` (`ECDSA.recover`, `EIP712`) and `contracts/src/AttributionRegistry.sol::cosign` verified by Foundry test `test_AttributionCosignAndReuseClaimsAndExportAnchor` (run in `ci.yml` `forge test -vv`). |
| Client-side EIP-1193 `eth_chainId` verification and `eth_call` dry-run before `eth_sendTransaction` | `Needs verification` | Implemented in `ui/web3.js::sendEncodedTx`; requires live browser-wallet runtime verification. |
| Backend receipt verification (`eth_getTransactionReceipt`) before marking events `OnChain` / `L5` | `Needs verification` | Implemented in `crates/nosih-app/src/sync.rs::verify_tx_receipt` and `routes.rs::resolve_tx_provenance`; requires live RPC/Anvil integration tests. |
| Backend cryptographic verification of `personal_sign` / SIWE payloads in `POST /api/auth/signin` | `Not implemented / planned` | `routes.rs::post_auth_signin` stores `req.signature` without ECDSA recovery and sets `contract_binding_verified = true` whenever `req.signature.is_some()`. |

### 6. Replay Protection

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| On-chain EIP-712 domain binding (`block.chainid`, `verifyingContract`) and per-signer cosign tracking (`hasCosigned`) | `Implemented and verified` | `NosihCrypto.sol::EIP712.buildDomainSeparator` and `AttributionRegistry.sol::cosign` (`AlreadyCosigned`), verified by `test_AttributionCosignAndReuseClaimsAndExportAnchor`. |
| Per-sender nonce in deterministic `ProjectRegistry` IDs | `Implemented and verified` | `ProjectRegistry.sol` (`nonces[msg.sender]++`) exercised across `NosihInvariants.t.sol::setUp`. |
| Idempotency-key deduplication on project/fork registration and `(tx_hash, log_index)` deduplication on chain log sync | `Needs verification` | Implemented in `routes.rs::post_registry_project`, `post_registry_fork`, and `post_chain_sync`; in-memory cache is unbounded and untested. |
| Server-issued single-use expiring nonces for wallet sign-in | `Not implemented / planned` | `ui/app.js::handleWalletSignIn` generates a client-side `Math.random()` nonce that the backend never issues, validates, or invalidates. |

### 7. Smart-Contract Access Control

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| `ProjectRegistry.setMaintainer` restricted to `SuccessionManager`; `anchorRelease` restricted to `maintainer` | `Implemented and verified` | Verified by `NosihInvariants.t.sol::test_Invariant5_AttackerTakeoverRevert` (`OnlySuccessionManager`). |
| `AgreementManager` non-inheritance to sub-forks, immutable versions, and prospective-only termination | `Implemented and verified` | Verified by `NosihInvariants.t.sol::test_Invariant3_NoSubForkInheritance`, `test_Invariant7_ImmutableAgreementVersions`, and `test_Invariant8_ProspectiveOnlyTermination`. |
| `PayoutDistributor.loadDistributionRoot` restricted to `deployer` or `authorizedVault` | `Implemented and verified` | Implemented in `PayoutDistributor.sol:76` and exercised in `test_Invariant9_NoDoubleClaim` and `test_Invariant10_RevenueVaultToPayoutDistributorMerkleClaim` (negative unauthorized-caller test should also be added). |
| Access control on `RevenueVault.settleToDistributor(recordId, merkleRoot)` (`UnauthorizedSettler`) | `Implemented and verified` | Implemented in `contracts/src/RevenueVault.sol` (`error UnauthorizedSettler()`) and verified by Foundry test `NosihInvariants.t.sol::test_Invariant11_UnauthorizedSettleToDistributorReverts`. *(Remaining hardening: bind `merkleRoot` to `AttributionRegistry` snapshot root.)* |
| Bilateral consent on `AgreementManager` amendments | `Not implemented / planned` | **Gap:** `AgreementManager.sol::accept` only checks `OnlyChildMaintainer`, allowing `childMaintainer` to unilaterally propose an amendment via `amend()` and immediately `accept()` it. |
| Responder authorization on `ReuseClaims.acknowledge` / `dispute` | `Not implemented / planned` | **Gap:** Any address (including `claimant`) can call `acknowledge()` or `dispute()` on an open claim in `ReuseClaims.sol`. |
| Timelock / multisig governance over `deployer` admin setters (`setSuccessionManager`, `setPayoutDistributor`, `setAuthorizedVault`) | `Not implemented / planned` | All three wiring setters remain permanently mutable by a single `deployer` EOA. |

### 8. Reentrancy and Withdrawal Patterns

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| `ReentrancyGuard` (`nonReentrant`) on `RevenueVault` and `PayoutDistributor` value-transfer functions | `Implemented and verified` | Inline `ReentrancyGuard` in `NosihCrypto.sol` applied to `payDirect`, `reportAttestedRevenue`, `simulateDemoRevenue`, `settleRevenue`, `settleToDistributor`, `loadDistributionRoot`, and `claim`, exercised in `NosihInvariants.t.sol`. |
| Checks-Effects-Interactions + pull-based Merkle claims with bitmap double-claim guard | `Implemented and verified` | `PayoutDistributor.sol::claim` sets `_setClaimed` and updates `totalClaimed` before `token.transfer`; verified by `test_Invariant9_NoDoubleClaim` and `test_Invariant10_RevenueVaultToPayoutDistributorMerkleClaim`. |
| Safe handling of non-standard ERC-20 tokens (e.g., SafeERC20 for missing bool return) | `Not implemented / planned` | `RevenueVault.sol` and `PayoutDistributor.sol` expect standard `bool` returns from `transfer`/`transferFrom`/`approve`. |
| Dispute-resolution / refund withdrawal path for `Disputed` records in `RevenueVault` | `Not implemented / planned` | Once `RevenueVault.disputeRevenue` sets `RecordStatus.Disputed`, escrowed tokens have no resolution or refund exit path. |

### 9. Revenue Accounting

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| No revenue distribution without an explicitly accepted agreement | `Implemented and verified` | Verified by `NosihInvariants.t.sol::test_Invariant1_NoDistributionWithoutAcceptedAgreement` (`NoAcceptedAgreement`); also enforced in `routes.rs::post_openfund_simulate`. |
| Exact integer basis-point arithmetic (`parentShare + childRemainder == amount`, zero dust loss) | `Implemented and verified` | Verified on-chain by `test_Invariant2_ExactBpsSum` and in Rust by `crates/nosih-core/src/attribution.rs::test_merkle_distribution_root_and_proofs` and `routes.rs::test_openfund_split_and_merkle_distribution`. |
| On-chain Merkle pool cap (`totalClaimed[distId] + amount <= d.totalAmount`) | `Implemented and verified` | Enforced in `PayoutDistributor.sol:118` (`ExceedsDistributionPool`) and exercised in `test_Invariant10_RevenueVaultToPayoutDistributorMerkleClaim`. |
| Cross-layer Merkle hash compatibility between Rust backend and Solidity `PayoutDistributor` | `Not implemented / planned` | **Mismatch:** `attribution.rs::build_merkle_distribution` uses SHA-256 with string preimage `"nosih:payout:..."`, whereas `PayoutDistributor.sol` uses `keccak256(abi.encodePacked(index, account, amount))`. |

### 10. Succession Authorization

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Designated successor opt-in (`acceptRole`), inactivity threshold, 60-day vacation cap, challenge window, and maintainer `ping()` cancellation | `Implemented and verified` | Verified by Foundry tests `test_Invariant4_NoClaimBeforeChallengeWindow`, `test_Invariant5_AttackerTakeoverRevert`, and `test_Invariant6_MaintainerPingCancelsSuccession`. |
| Backend designated-successor authorization check (`is_authorized_successor`) | `Implemented and verified` | `crates/nosih-app/src/routes.rs::is_authorized_successor` verified by unit test `test_is_authorized_successor`. |
| Prevent caller-supplied `req.actor` spoofing and enforce inactivity/challenge timers in backend succession routes | `Not implemented / planned` | `routes.rs::post_succession_action` trusts `req.actor` over `state.auth.persona`, `post_succession_activate` defaults to `"Dev A"`, and `flag_inactive` does not verify elapsed inactivity duration. |

### 11. IPFS Storage

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Pinata JWT and Kubo daemon (`/api/v0/id`) health checks | `Needs verification` | Implemented in `crates/nosih-env/src/checker.rs::check_ipfs`; requires live Pinata/Kubo runtime verification. |
| Live IPFS upload/pinning of evidence, terms, and bundles | `Not implemented / planned` | `routes.rs` currently emits synthetic placeholder CIDs (`bafyproj...`, `bafyagr...`, `bafy<hash>`) without uploading to Pinata or Kubo. |
| CID format validation and optional client-side encryption for sensitive evidence | `Not implemented / planned` | Neither contracts nor backend validate CIDv0/CIDv1 syntax or encrypt sensitive payloads before public IPFS publication. |

### 12. Export Integrity

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Per-file SHA-256 digests, deterministic `bundleRootHash`, and offline verification (Rust CLI + `verify/verify.sh` + `scripts/verify-bundle.sh`) | `Needs verification` | Implemented in `crates/nosih-export/src/{bundler,verifier}.rs` and `scripts/verify-bundle.sh`, but `nosih-export` currently has **zero unit tests**. |
| On-chain `ExportAnchor` root anchoring | `Implemented and verified` | `contracts/src/ExportAnchor.sol::anchor` verified by `NosihInvariants.t.sol::test_AttributionCosignAndReuseClaimsAndExportAnchor` (note: permissionless caller risk remains). |
| Cryptographic publisher signature on `.nosihbundle` manifests | `Not implemented / planned` | `manifest.json` has no Ed25519 or EIP-712 signature; self-consistent tampered bundles pass offline verification unless cross-checked against `ExportAnchor`. |
| ZIP-bomb decompression limits, unmanifested-file rejection, and `state_root` re-folding verification | `Not implemented / planned` | `verifier.rs::verify_bundle_bytes` reads ZIP entries unbounded (`read_to_end`), ignores extra files not in `manifest.files`, and does not recompute `state_root` from `events.ndjson`. |

### 13. Logging and Error Handling

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Structured `tracing` initialization with `EnvFilter` (`RUST_LOG`) and custom Solidity revert selector decoding | `Needs verification` | Implemented in `crates/nosih-app/src/main.rs` and `ui/web3.js::decodeRevertData` / `extractRevertReason`; no automated tests verify that secrets are never logged in error/diagnostic strings. |
| Avoid exposing internal filesystem paths or raw upstream error details in API responses | `Needs verification` | `routes.rs::post_env_paste` returns `vault_path`, and `checker.rs` / `sync.rs` forward raw `reqwest` / JSON-RPC error strings in JSON responses. |
| Immutable security audit log for auth, config, and admin actions | `Not implemented / planned` | Only domain events (and simulated succession rejections) are appended to in-memory `AppState.events`; auth/config mutations are not audit-logged. |

### 14. Dependency Security

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Zero external CDN/npm runtime dependencies in UI; zero external Solidity imports; `rustls-tls` for Rust HTTP | `Needs verification` | Verified by inspection of `ui/web3.js`, `contracts/src/*.sol`, and `Cargo.toml` (`reqwest` with `default-features = false, features = ["json", "rustls-tls"]`). |
| Committed `Cargo.lock` for deterministic dependency pinning | `Not implemented / planned` | No `Cargo.lock` file exists in the repository root. |
| Automated vulnerability scanning (`cargo audit`, `cargo deny`, Dependabot) and Solidity static analysis (Slither/Aderyn) in CI | `Not implemented / planned` | `.github/workflows/ci.yml` runs only `cargo check`, `cargo test`, `forge build`, and `forge test -vv`. |

### 15. Release Integrity

| Control | Status | Evidence & Gap Notes |
| --- | --- | --- |
| Multi-platform automated builds with `SHA256SUMS.txt` and least-privilege workflow permissions | `Needs verification` | Implemented in `.github/workflows/release.yml` (`permissions: contents: read` at workflow level, `contents: write` scoped to `publish-release`, `sha256sum * > SHA256SUMS.txt`); requires live release-run verification. |
| Pin GitHub Actions to immutable commit SHAs | `Not implemented / planned` | `ci.yml` and `release.yml` reference mutable tags (`@v4`, `@v2`, `@v1`, `@stable`). |
| Artifact signing (GPG / Sigstore Cosign), SLSA build provenance, and macOS/Windows code signing & notarization | `Not implemented / planned` | Release binaries, `.dmg`, `.deb`, and `.exe` packages are unsigned in v0.1.0. |
