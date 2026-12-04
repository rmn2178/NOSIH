# 01. Problem Statement & Global Open-Source Research

## The Core Pain
Open-source software powers modern infrastructure, yet Git only tracks explicit `Fork` button clicks. When projects are cloned, stripped of Git history, vendored, or commercialized:
1. **Broken Lineage:** Upstream maintainers cannot see downstream derivatives.
2. **Erased Attribution:** Original authors disappear from contributor lists in downstream products.
3. **Funding Asymmetry:** Commercial forks generate millions while foundational maintainers burn out unpaid.
4. **Single-Point Maintainer Collapse:** When a key maintainer vanishes or loses keys, critical ecosystems stall or face hostile takeovers.

## Global Ecosystem Research & Market Numbers
- **420M+ Public Repositories:** Massive global code velocity across GitHub and package registries, with millions of untracked copies and forks.
- **$8.8 Trillion Demand-Side Value:** Harvard Business School research estimates firms would spend ~$8.8T to recreate existing open-source software from scratch—yet supply-side maintainer funding remains a fraction of a percent.
- **96% Commercial Codebases Contain OSS:** Synopsys OSSRA reports 96% of scanned commercial applications rely on open-source components, averaging 500+ OSS dependencies per codebase.
- **>70% Untracked / Detached Reuse:** A huge share of real-world code reuse happens via copy-paste, vendoring (`vendor/`, `third_party/`), or stripped-history clones invisible to native Git fork graphs.
- **65%+ Maintainer Burnout & Abandonment Risk:** Critical packages frequently depend on 1–2 active maintainers with zero formal succession plan.

## Why Existing Workarounds Fall Short
| Workaround | Why It Fails |
| :--- | :--- |
| **GitHub Fork Graph** | Breaks immediately when history is stripped, files are copied, or repos are re-uploaded. |
| **GitHub Sponsors / OpenCollective** | Relies on ad-hoc charity; disconnected from actual downstream code reuse and multi-contributor splits. |
| **Restrictive License Changes (SSPL/BSL)** | Breaks open-source freedom, alienates communities, and triggers contentious ecosystem splits. |
| **Manual Repo Transfers** | Requires an active, reachable maintainer—impossible if the maintainer disappears unexpectedly. |

## The NOSIH Thesis
Keep three layers strictly separate:
- **Evidence:** Recomputable technical facts (commit SHAs, AST/Winnowing fingerprints, block timestamps). Creates **no obligation**.
- **Claims:** Assertions with trust levels (`L0` Claimed to `L5` Cryptographically Proven). Creates **no obligation**.
- **Consent:** Explicit EIP-712 signed agreements. **The only layer that creates obligations.**
