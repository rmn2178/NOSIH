# 03. CodeTrace: Multi-Signal Code Reuse Detection Engine

CodeTrace uncovers downstream derivatives even when developers strip Git history, rename variables, reformat files, or vendor directories.

## 12 Independent Detection Signals
| ID | Signal | What It Detects | Strength | False-Positive Risk |
| :--- | :--- | :--- | :--- | :--- |
| **S1** | Fork Graph | Native GitHub/GitLab fork network | Medium | Very Low |
| **S2** | **Shared Commit SHAs** | Identical commit hashes across histories (clones/detached forks) | **Very High** | Near Zero |
| **S3** | Exact File Hash | SHA-256 of normalized files | High | Low |
| **S4** | Normalized Token Hash | Hash after stripping whitespace, comments, and formatting | High | Low |
| **S5** | **Winnowing Fingerprints** | MOSS-style k-gram (`k=12, w=10`) minimum hashes over token streams | High | Low-Medium |
| **S6** | **AST Structural Hash** | Tree-sitter syntax tree hash with variable identifiers erased | High | Medium |
| **S7** | Function-Level Hash | Per-function token and AST hashes | High | Medium |
| **S8** | Semantic Embedding | Vector similarity for cross-language ports (advisory only) | Low-Medium | High |
| **S9** | Dependency Manifests | `package.json`, `go.mod`, `Cargo.toml`, `requirements.txt`, CycloneDX/SPDX | High ("uses") | Low |
| **S10** | Textual Markers | Copyright headers, `NOTICE`, custom error codes (`NOVA_ERR_0042`) | Medium-High | Low |
| **S11** | Artifact Match | Published package tarballs & container image layer digests | High | Low |
| **S12** | Author Metadata | Upstream commit author emails/names in candidate history | Medium | Medium |

## Winnowing Algorithm Guarantee
- Tokenize source code (identifiers normalized to placeholders; comments/whitespace removed).
- Slide a window of **k = 12** tokens and select the rightmost minimum hash in every window of **w = 10** hashes.
- **Mathematical Guarantee:** Any shared stretch of `k + w - 1 = 21` tokens produces at least one matching fingerprint, while boilerplate snippets `< 12` tokens are ignored.

## Scoring & Evidence Tiers
Combined confidence uses a Noisy-OR probability over independent signals:
`Confidence = 1 − Π (1 − wᵢ · sᵢ)`

| Tier | Criteria | Graph Visual | Financial Impact |
| :--- | :--- | :--- | :--- |
| **Tier A: Proven** | Shared non-trivial commit SHA or ≥10 identical files with earlier on-chain anchor | Solid purple edge | **None** (requires signed agreement) |
| **Tier B: Strong** | Weighted containment `WC ≥ 40%` across ≥3 independent signals | Solid orange edge | **None** |
| **Tier C: Probable** | Weighted containment `15% – 40%` | Dashed orange edge | **None** |
| **Tier D: Possible** | Snippet overlap `3% – 15%` (hidden by default) | Dotted edge | **None** |
| **Tier E: Dependency** | Package manifest / lockfile match only | Thin grey arrow | **None** |
| **Tier F: Cleared** | `< 3%` or proven common third-party ancestor | No edge | **None** |

## Right of Reply & Fairness Safeguards
1. **Rarity Weighting (IDF):** Fingerprints appearing in `> 0.5%` of indexed repos are down-weighted to eliminate boilerplate false positives.
2. **Origin Direction Check:** Uses commit ancestry, on-chain anchor block timestamps, and Software Heritage first-seen dates—never mutable local Git dates.
3. **14-Day Reply Window:** Candidate maintainers are notified and can **Acknowledge**, **Dispute with counter-evidence**, or **Ignore** (labeled `Unanswered`).
