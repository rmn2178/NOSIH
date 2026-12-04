# 06. Hackathon Pitch & 6-Minute Live Demo Script

## One-Line Pitch
**NOSIH (OpenLineage)** preserves verifiable code lineage, multi-generational contributor attribution, consent-based revenue sharing, and deterministic maintainer succession across open-source forks—without ever overriding open-source licenses.

## 6-Minute Live Demo Flow (The Nova Ecosystem)
| Time | Beat | Action & Visual Proof |
| :--- | :--- | :--- |
| **0:00 – 0:30** | **The Hook** | *"Git copies code. It doesn't copy credit, funding, or continuity."* Show the 4-link chain. |
| **0:30 – 1:15** | **Register Nova** | Register root project `Nova` (`Apache-2.0`) with Alice (50%), Dev A (30%), Dev B (20%) and a 90-day succession policy. |
| **1:15 – 1:45** | **Branching Forks** | Register `NovaX` and `NovaY`. Graph branches in 3D/2D; `NovaX` shows `L3 Platform-Verified`. |
| **1:45 – 2:45** | **CodeTrace Scan** | Paste `NovaW` (stripped history + renamed variables). Scanner detects **Tier B (62% containment, 41 files, 118 functions)** while an unrelated control repo clears as **Tier F**. |
| **2:45 – 3:15** | **Consent vs. Independence** | `NovaX` signs a **10% OpenFund agreement** (animated green edge). `NovaY` declares **Independence** (dashed grey edge, ₹0 owed). |
| **3:15 – 4:00** | **Revenue Split** | Trigger `SIMULATED` **₹10,00,000** revenue on `NovaX` → **₹1,00,000** routes automatically to Alice (₹50k), Dev A (₹30k), and Dev B (₹20k). Show `NovaY` revenue event produces ₹0 obligation. |
| **4:00 – 5:10** | **Succession & Continuity** | Fast-forward demo clock 91 days. Attacker's claim reverts; **Dev A** claims legitimately after the challenge window. Trigger a 2nd revenue event to prove agreements survive handover. |
| **5:10 – 6:00** | **Time Machine & Export** | Scrub timeline back to Day 1 and replay growth. Download `.olbundle` and run `openlineage verify` offline. |

## Anticipated Judge Q&A Defense
- **Q: Doesn't tracking derivatives violate open-source licenses like MIT/Apache-2.0?**
  - *A:* No. OpenLineage strictly separates **Evidence** from **Consent**. Detecting reuse or displaying attribution is informational; zero financial or governance obligation exists unless a fork explicitly signs an EIP-712 agreement.
- **Q: How do you prevent false plagiarism accusations from boilerplate code?**
  - *A:* CodeTrace combines 12 signals with Inverse Document Frequency (IDF) rarity weighting, minimum 21-token Winnowing guarantees, third-party vendor exclusions, and a mandatory 14-day right-of-reply window.
- **Q: How does the smart contract know real-world off-chain company revenue?**
  - *A:* It doesn't claim magical oracle omniscience. OpenFund supports direct on-chain payments, attested revenue reports with a 7-day dispute window + optional auditor co-signature, and clearly badged `SIMULATED` events for demos.
- **Q: What happens if your servers go down?**
  - *A:* PostgreSQL is just a rebuildable cache. All canonical state lives on-chain and on IPFS, and anyone can download a `.olbundle` to verify hashes and EIP-712 signatures completely offline.
