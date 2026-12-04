# Contributing to NOSIH

Thank you for your interest in contributing to **NOSIH** — the continuity layer for open-source software. Every contribution should preserve NOSIH's core architectural principle: **strict separation between Evidence, Claims, and Consent** (detection never creates financial obligations without explicit EIP-712 consent).

## Development Setup

1. **Fork and clone** the repository:
   ```bash
   git clone https://github.com/<your-username>/<repo-name>.git
   cd nosih
   ```
2. **Install required toolchains:**
   - **Rust** (stable, edition 2021) via [rustup](https://rustup.rs/)
   - **Foundry** (`forge`, `anvil`, `cast`) via [foundryup](https://book.getfoundry.sh/getting-started/installation)
   - **Node.js** (optional, used only for `node --check` syntax validation of `ui/*.js`; the UI has no npm build step)
3. **Create a topic branch** from `main`:
   ```bash
   git checkout -b feat/short-description
   ```

## Coding Standards & Required Checks

Before opening a pull request, run all checks that apply to the files you touched. CI runs Rust and Solidity checks automatically on every push and pull request (`.github/workflows/ci.yml`).

### Rust (`crates/*`)

- Follow idiomatic Rust (edition 2021) and keep workspace dependencies centralized in the root `Cargo.toml`.
- Avoid unwrapping untrusted network, file, or user input in server handlers (`nosih-app`) or parsers (`nosih-env`, `nosih-export`).
- Never log raw secrets (`DEPLOYER_PRIVATE_KEY`, `GITHUB_PAT`, `PINATA_JWT`, `ENCRYPTION_MASTER_KEY`, `SMTP_PASS`, `DISCORD_WEBHOOK_URL`); always use `mask_secret` for UI/API responses.
- Run:
  ```bash
  cargo fmt --all -- --check
  cargo check --workspace
  cargo test --workspace
  ```

### Solidity (`contracts/*`)

- Target Solidity `0.8.24` (`evm_version = "cancun"`, `via_ir = true`) as configured in `contracts/foundry.toml`.
- Format contracts according to `[fmt]` in `contracts/foundry.toml` (`forge fmt --check`).
- Preserve and add tests for protocol invariants in `contracts/test/NosihInvariants.t.sol` (e.g., no distribution without accepted agreement, exact basis-point sums, no sub-fork inheritance, succession challenge window, anti-double-claim).
- Run:
  ```bash
  cd contracts
  forge build
  forge test -vv
  ```

### Embedded Vanilla JavaScript UI (`ui/*`)

- Keep `ui/` **zero-dependency** (no external CDN scripts, no bundler required) so `rust-embed` serves a completely self-contained offline UI.
- Preserve the Archival Engineering Instrument design system (`Graphite` and `Paper` themes) and honesty labels (`On-chain verified`, `Source verified`, `Inferred`).
- Syntax-check every modified `.js` file with Node.js:
  ```bash
  node --check ui/app.js
  node --check ui/graph.js
  node --check ui/viz.js
  node --check ui/web3.js
  ```

### Shell Scripts (`scripts/*`)

- Use `#!/usr/bin/env bash` with `set -euo pipefail`.
- Validate syntax with `bash -n scripts/<script>.sh` (and `shellcheck` if installed).

## Commit & Pull Request Guidelines

- **Commit messages:** Use clear, imperative Conventional Commits style (e.g., `feat(codetrace): add IDF weighting for common boilerplate`, `fix(env): accept CONTRACT_REVENUE_VAULT alias`, `docs: align README with actual CLI flags`).
- **Focused PRs:** Keep pull requests scoped to a single feature, bug fix, or documentation improvement.
- **PR description:** Summarize *what* changed, *why* it is needed, how you tested it (paste `cargo test --workspace`, `forge test -vv`, and `node --check` results), and note any changes to `.env.example`, CLI flags, API routes, or smart-contract ABIs.
- **Documentation sync:** If you add or rename a CLI subcommand, API endpoint, environment variable, or contract, update `README.md`, `.env.example`, and the relevant files under `docs/`.

## Licensing of Contributions

By submitting a contribution to NOSIH, you agree that your contribution will be licensed under the repository's [Apache License 2.0](LICENSE) (see Section 5 of `LICENSE`).

## Security Disclosure Reminder

If you discover a security vulnerability while developing or reviewing code, **do not** report it in a public issue or PR. Follow [SECURITY.md](SECURITY.md) and report it privately via **GitHub Security Advisories**.
