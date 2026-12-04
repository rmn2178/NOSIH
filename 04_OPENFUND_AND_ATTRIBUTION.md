# 04. Inherited Attribution & OpenFund Voluntary Revenue Sharing

## Module A: Inherited Attribution Registry
When a downstream project builds on upstream code, original contributors often vanish from visibility. NOSIH preserves multi-generational credit:

1. **Snapshot Creation:** Maintainers publish an Attribution Snapshot JSON to IPFS and anchor its Merkle root on-chain.
2. **Suggested Weight Formula:**
   `suggestedWeight = 0.5 · survivingLines + 0.2 · commitsWeighted + 0.2 · reviews + 0.1 · nonCode`
3. **EIP-712 Co-Signatures:** Contributors sign their own attribution entry. Unsigned entries display transparently as *Claimed by maintainer*.
4. **Multi-Hop Inheritance:** If `NovaX` contains `62%` traced code from `Nova`, `NovaX`'s credit view displays both `NovaX`'s direct developers and `Nova`'s original contributors (`Alice`, `Dev A`, `Dev B`) scaled by traced share.

## Module B: OpenFund Agreement State Machine
```
Proposed ──▶ Accepted ──▶ Active ──▶ Amended (vN) ──▶ Terminated (prospective only)
    │
    └──▶ Declined / Independent (First-class state; ₹0 owed; license intact)
```

### Key Safeguards
- **Explicit Consent Only:** `RevenueVault` reverts with `NoAcceptedAgreement` unless a valid dual-signed EIP-712 agreement exists.
- **No Sub-Fork Inheritance:** If `NovaX-Pro` forks `NovaX`, it inherits zero financial obligations unless `NovaX-Pro` signs its own agreement.
- **Immutable Versioning:** Amendments create `v2, v3...` with both signatures; prior versions are never overwritten.
- **No Clawbacks:** Termination stops future obligations only; past distributions remain final.

## Worked Revenue Flow Example (Nova → NovaX)
1. **Agreement:** `NovaX` voluntarily signs a **10% (1,000 bps)** eligible revenue share agreement with `Nova`.
2. **Revenue Event:** `NovaX` reports **₹10,00,000** in eligible revenue (`SIMULATED` `tINR` in demo mode; direct on-chain or audited report in production).
3. **Vault Calculation:**
   - Upstream Share (`10%`): **₹1,00,000** → routed to `Nova`'s `PayoutDistributor`
   - Retained by `NovaX` (`90%`): **₹9,00,000**
4. **Contributor Merkle Split:**
   - **Alice (50%):** ₹50,000
   - **Dev A (30%):** ₹30,000
   - **Dev B (20%):** ₹20,000
5. **Pull-Based Claims:** Each contributor claims their share independently (`ReentrancyGuard` protected), preventing one blocked address from stalling payouts for others.
