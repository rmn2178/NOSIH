# Nosih — Smart Contracts, CodeTrace Algorithms, Event Sourcing & Verification Technical Specification

**Version:** 1.0.0-spec  
**System:** Nosih (Lineage, Attribution, Voluntary Revenue-Sharing & Maintainer Continuity Protocol)  
**Target Stack:** Solidity `^0.8.24` (OpenZeppelin v5.x, Foundry), Rust/TypeScript CodeTrace Engine (Tree-sitter, SHA-256), PostgreSQL Event Store (Rebuildable Cache), IPFS (CIDv1), `nosih` CLI.

---

## 0. Architectural Invariants & Layer Separation

Nosih enforces a strict three-layer separation across on-chain contracts, off-chain detection workers, and verification tooling:

| Layer | Mutability & Authority | Producers | Creates Financial Obligation? |
| --- | --- | --- | --- |
| **Evidence** | Deterministic, recomputable hashes, commit SHAs, Merkle roots, block timestamps | Anyone running `nosih` / CodeTrace | **Never** |
| **Claims** | Versioned assertions with trust tier (L0–L5, Tier A–F) and dispute state | CodeTrace workers, maintainers, contributors | **Never** |
| **Consent** | Dual-signed EIP-712 typed-data agreements and succession policies | Named counterparties only | **Yes (sole obligation source)** |

**Golden Rule:** Detection produces *Evidence* and *Claims*, never financial obligations. A repository identified by CodeTrace as reusing upstream code appears in the lineage DAG with verifiable proof, but owes `0` units of value unless its operator explicitly executes an EIP-712 `AgreementAcceptance` signature. No contract path may move or earmark funds without an `Accepted` agreement bound to that exact `(parentId, childId)` pair.

---

## 1. Solidity Smart Contract Suite (8 Contracts + OpenZeppelin + Foundry)

### 1.1 Contract Architecture & Cross-Contract Access Matrix

All eight contracts target EVM Shanghai/Cancun (`solc 0.8.24`, optimizer `200` runs) using OpenZeppelin v5.x (`AccessControl`, `ReentrancyGuard`, `EIP712`, `ECDSA`, `MerkleProof`, `SafeERC20`, `BitMaps`).

```mermaid
flowchart LR
    PR["ProjectRegistry"]
    AR["AttributionRegistry"]
    RC["ReuseClaims"]
    AM["AgreementManager"]
    RV["RevenueVault"]
    PD["PayoutDistributor"]
    SM["SuccessionManager"]
    EA["ExportAnchor"]

    SM -->|"setMaintainer (onlySuccessionManager)"| PR
    AR -->|"getMaintainer / projectExists"| PR
    AM -->|"getMaintainer / projectExists"| PR
    RV -->|"getExecutableTermsAt"| AM
    RV -->|"latestVersion"| AR
    RV -->|"loadDistributionRoot"| PD
    PD -->|"claim (pull-only ERC20)"| U["Contributors"]
    EA -->|"projectExists"| PR
```

| Contract | Privileged Caller(s) | OpenZeppelin Primitives | Core State Invariant |
| --- | --- | --- | --- |
| `ProjectRegistry` | Maintainer; `SuccessionManager` (`setMaintainer` only) | `AccessControl` | Immutable `projectId`; append-only releases |
| `AttributionRegistry` | Maintainer (publish); Contributors (cosign/contest) | `EIP712`, `ECDSA`, `MerkleProof` | Strictly versioned (`++v`); never overwrite |
| `ReuseClaims` | `SCANNER_ROLE` (submit/supersede); Candidate (reply) | `AccessControl` | 14-day reply window; non-destructive disputes |
| `AgreementManager` | Parent & Child via dual EIP-712 typed signatures | `EIP712`, `ECDSA` | Zero sub-fork inheritance; prospective-only edits |
| `RevenueVault` | Child (pay/report/sim); Parent (dispute); Any (settle) | `ReentrancyGuard`, `SafeERC20` | Reverts `NoAcceptedAgreement` without consent |
| `PayoutDistributor` | `RevenueVault` (load root); Recipients (pull `claim`) | `ReentrancyGuard`, `SafeERC20`, `BitMaps` | Zero push transfers; single-claim bitmap |
| `SuccessionManager` | Maintainer (policy/ping/vacation); Successors (accept/claim) | `AccessControl`, `EIP712`, `ECDSA`, `MerkleProof` | Ordered eligibility + challenge window |
| `ExportAnchor` | Anyone | None | Append-only bundle root timestamping |

---

### 1.2 `ProjectRegistry.sol`

Anchors URL-independent project identities invariant to repository renames, migrations, or account deletion.

**Deterministic Identity Formula:**
$$\text{projectId} = \text{keccak256}(\text{abi.encodePacked}(\text{creator},\; \text{genesisCommitSha},\; \text{genesisFingerprintRoot},\; \text{nonce}))$$

```solidity
interface IProjectRegistry {
    struct ProjectRecord {
        bytes32 projectId; address creator; address maintainer;
        bytes32 genesisCommitSha; bytes32 genesisFingerprintRoot;
        bytes32 parentId; string metadataCid; uint64 registeredAt; uint32 releaseCount; bool exists;
    }
    struct ReleaseAnchor {
        bytes32 tagHash; bytes32 commitSha; bytes32 fingerprintRoot; string manifestCid; uint64 anchoredAt;
    }

    event ProjectRegistered(bytes32 indexed projectId, address indexed creator, bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string metadataCid, uint64 timestamp);
    event ForkRegistered(bytes32 indexed childId, bytes32 indexed parentId, address indexed creator, bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string metadataCid, uint64 timestamp);
    event ReleaseAnchored(bytes32 indexed projectId, uint32 indexed releaseIndex, bytes32 tagHash, bytes32 commitSha, bytes32 fingerprintRoot, string manifestCid, uint64 timestamp);
    event MaintainerActivated(bytes32 indexed projectId, address indexed previousMaintainer, address indexed newMaintainer, uint64 timestamp);

    error ProjectAlreadyExists(bytes32 projectId);
    error ProjectNotFound(bytes32 projectId);
    error NotProjectMaintainer(bytes32 projectId, address caller);
    error OnlySuccessionManager(address caller);
    error InvalidGenesisData();

    function registerProject(bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string calldata metadataCid) external returns (bytes32 projectId);
    function registerFork(bytes32 parentId, bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string calldata metadataCid) external returns (bytes32 childId);
    function anchorRelease(bytes32 projectId, string calldata releaseTag, bytes32 commitSha, bytes32 fingerprintRoot, string calldata manifestCid) external returns (uint32 releaseIndex);
    function setMaintainer(bytes32 projectId, address newMaintainer) external; // Restricted: hasRole(SUCCESSION_MANAGER_ROLE, msg.sender)
    function getMaintainer(bytes32 projectId) external view returns (address);
    function projectExists(bytes32 projectId) external view returns (bool);
}
```

**Execution Rules:**
- `registerProject` / `registerFork`: Increments `creatorNonces[msg.sender]`, requires non-zero `genesisCommitSha` and `genesisFingerprintRoot` (and `parentId` existence for forks), initializes `maintainer = creator`, and emits `ProjectRegistered` or `ForkRegistered`.
- `anchorRelease`: Restricted to `p.maintainer`. Stores `anchoredAt = uint64(block.timestamp)` (authoritative timestamp used by CodeTrace Stage 4 directionality) under `releases[projectId][++p.releaseCount]`.
- `setMaintainer`: Reverts `OnlySuccessionManager` for any caller lacking `SUCCESSION_MANAGER_ROLE` and reverts `ZeroAddress` if `newMaintainer == address(0)`. Atomically updates `p.maintainer` and emits `MaintainerActivated`.

---

### 1.3 `AttributionRegistry.sol`

Stores immutable, append-only `AttributionSnapshot` versions per project. **Never-overwrite invariant:** `publishSnapshot` strictly increments `version = ++latestVersion[projectId]`; prior snapshots `snapshots[projectId][1..v-1]` cannot be modified or deleted.

**Double-Hashed Merkle Leaf (Second-Preimage Resistant):**
$$\text{leaf} = \text{keccak256}(\text{bytes.concat}(\text{keccak256}(\text{abi.encode}(\text{projectId},\; \text{version},\; \text{contributor},\; \text{weightBps},\; \text{evidenceHash}))))$$

```solidity
interface IAttributionRegistry {
    struct AttributionSnapshot {
        uint32 version; bytes32 merkleRoot; string snapshotCid;
        bytes32 releaseTagHash; uint32 contributorCount; uint64 publishedAt; address publisher;
    }
    struct ContestRecord {
        address claimant; string reasonCid; uint64 filedAt; bool resolved; bool accepted; string resolutionCid;
    }

    event AttributionPublished(bytes32 indexed projectId, uint32 indexed version, bytes32 merkleRoot, string snapshotCid, uint64 timestamp);
    event AttributionCosigned(bytes32 indexed projectId, uint32 indexed version, address indexed contributor, uint16 weightBps, uint64 timestamp);
    event AttributionContested(bytes32 indexed projectId, uint32 indexed version, uint256 indexed contestId, address claimant, string reasonCid);

    function publishSnapshot(bytes32 projectId, bytes32 merkleRoot, string calldata snapshotCid, bytes32 releaseTagHash, uint32 contributorCount) external returns (uint32 version);
    function cosignAttribution(bytes32 projectId, uint32 version, address contributor, uint16 weightBps, bytes32 evidenceHash, uint64 deadline, bytes32[] calldata merkleProof, bytes calldata sig) external;
    function contestAttribution(bytes32 projectId, uint32 version, string calldata reasonCid) external returns (uint256 contestId);
    function isContested(bytes32 projectId, uint32 version) external view returns (bool);
}
```

**Execution Rules:**
- `cosignAttribution`: Verifies `block.timestamp <= deadline`, checks `!hasCosigned[projectId][version][contributor]`, verifies `MerkleProof.verifyCalldata(merkleProof, snap.merkleRoot, leaf)`, recovers `signer` from EIP-712 `AttributionCosign` digest with monotonic `nonces[contributor]++`, asserts `signer == contributor`, sets `hasCosigned = true`, and emits `AttributionCosigned`. Unsigned leaves remain labelled *"Claimed by maintainer"*.
- `isContested`: Returns `true` if any `ContestRecord` in `contests[projectId][version]` has `!resolved && block.timestamp >= filedAt + 30 days`.

---

### 1.4 `ReuseClaims.sol`

Registers CodeTrace findings as on-chain claims with a mandatory `REPLY_WINDOW = 14 days`. Disputes never delete original claims; counter-evidence is appended and versioned.

```solidity
interface IReuseClaims {
    enum EvidenceTier { TierA_Proven, TierB_Strong, TierC_Probable, TierD_Possible, TierE_Dependency, TierF_Cleared }
    enum ClaimStatus  { Detected, Notified, Acknowledged, Disputed, Unanswered, Superseded }

    struct ReuseClaim {
        bytes32 claimId; bytes32 parentId; bytes32 candidateRepoHash; address candidateController;
        string evidenceCid; bytes32 evidenceBundleHash; EvidenceTier tier; uint16 confidenceBps;
        ClaimStatus status; uint64 submittedAt; uint64 replyDeadline;
        string counterEvidenceCid; bytes32 supersededBy;
    }

    event ReuseDetected(bytes32 indexed claimId, bytes32 indexed parentId, bytes32 indexed candidateRepoHash, EvidenceTier tier, uint16 confidenceBps, string evidenceCid, uint64 replyDeadline);
    event ReuseAcknowledged(bytes32 indexed claimId, address indexed responder, uint64 timestamp);
    event ReuseDisputed(bytes32 indexed claimId, address indexed responder, string counterEvidenceCid, uint64 timestamp);
    event ReuseSuperseded(bytes32 indexed oldClaimId, bytes32 indexed newClaimId, uint64 timestamp);

    function submitClaim(bytes32 parentId, bytes32 candidateRepoHash, address candidateController, string calldata evidenceCid, bytes32 evidenceBundleHash, EvidenceTier tier, uint16 confidenceBps) external returns (bytes32 claimId);
    function acknowledge(bytes32 claimId) external;
    function dispute(bytes32 claimId, string calldata counterEvidenceCid) external;
    function markUnanswered(bytes32 claimId) external; // Callable once block.timestamp >= replyDeadline
    function supersede(bytes32 oldClaimId, bytes32 newClaimId) external;
}
```

**State Transitions:** `Notified` -> `Acknowledged` (candidate controller confirms; lineage upgrades to L4) | `Disputed` (stores `counterEvidenceCid` without clearing `evidenceCid`) | `Unanswered` (after `replyDeadline = submittedAt + 14 days`). Any state -> `Superseded` (sets `supersededBy = newClaimId` when a new release alters evidence).

---

### 1.5 `AgreementManager.sol`

Enforces the voluntary revenue-sharing state machine. Keys every agreement exclusively by `agreementId = keccak256(abi.encodePacked(parentId, childId))`.

```mermaid
stateDiagram-v2
    [*] --> Proposed: propose (Parent EIP-712)
    [*] --> Independent: declareIndependent (Child EIP-712)
    Proposed --> Accepted: accept (Child EIP-712)
    Proposed --> Declined: decline (Child)
    Proposed --> Independent: declareIndependent (Child EIP-712)
    Accepted --> Amended: amend (Dual EIP-712, vN+1 prospective)
    Amended --> Amended: amend (Dual EIP-712, vN+2 prospective)
    Accepted --> Terminated: terminate (Notice elapsed, prospective)
    Amended --> Terminated: terminate (Notice elapsed, prospective)
    Independent --> Proposed: propose (Optional future opt-in)
    Declined --> Proposed: propose (New proposal)
```

```solidity
interface IAgreementManager {
    enum AgreementState { None, Proposed, Accepted, Declined, Amended, Terminated, Independent }

    struct AgreementTerms {
        uint32 version; uint16 shareBps; address payoutAsset; uint256 cumulativeCap;
        uint64 effectiveFrom; uint64 termEnd; uint64 noticePeriod; bytes32 termsHash; string termsCid;
    }
    struct AgreementRecord {
        bytes32 agreementId; bytes32 parentId; bytes32 childId;
        AgreementState state; uint32 currentVersion; uint64 terminationEffectiveAt; bool exists;
    }

    event AgreementProposed(bytes32 indexed agreementId, bytes32 indexed parentId, bytes32 indexed childId, uint32 version, uint16 shareBps, string termsCid);
    event AgreementAccepted(bytes32 indexed agreementId, uint32 version, address indexed childSigner, uint64 effectiveFrom);
    event AgreementDeclined(bytes32 indexed agreementId, address indexed childSigner, uint64 timestamp);
    event AgreementAmended(bytes32 indexed agreementId, uint32 indexed newVersion, uint16 newShareBps, uint64 effectiveFrom, string termsCid);
    event AgreementTerminated(bytes32 indexed agreementId, address indexed initiator, uint64 effectiveAt);
    event IndependenceDeclared(bytes32 indexed agreementId, bytes32 indexed parentId, bytes32 indexed childId, string reasonCid, uint64 timestamp);

    function propose(bytes32 parentId, bytes32 childId, uint16 shareBps, address payoutAsset, uint256 cumulativeCap, uint64 termEnd, uint64 noticePeriod, bytes32 termsHash, string calldata termsCid, uint64 deadline, bytes calldata parentSig) external returns (bytes32 agreementId);
    function accept(bytes32 agreementId, uint64 deadline, bytes calldata childSig) external;
    function decline(bytes32 agreementId) external;
    function declareIndependent(bytes32 parentId, bytes32 childId, bytes32 reasonHash, string calldata reasonCid, uint64 deadline, bytes calldata childSig) external returns (bytes32 agreementId);
    function amend(bytes32 agreementId, uint16 shareBps, address payoutAsset, uint256 cumulativeCap, uint64 effectiveFrom, uint64 termEnd, uint64 noticePeriod, bytes32 termsHash, string calldata termsCid, uint64 deadline, bytes calldata parentSig, bytes calldata childSig) external;
    function terminate(bytes32 agreementId) external;
    function getExecutableTermsAt(bytes32 agreementId, uint64 revenueTs) external view returns (bool executable, AgreementTerms memory terms);
}
```

**Critical Invariants:**
1. **Strict Non-Inheritance:** `getExecutableTermsAt` reads strictly `agreements[keccak256(parentId, childId)]`. A sub-fork `grandChildId` of `childId` has no record under `(parentId, grandChildId)` or `(childId, grandChildId)` and defaults to `executable = false`.
2. **Prospective-Only Amendments:** `amend` requires `effectiveFrom >= uint64(block.timestamp)`, verifies dual EIP-712 signatures (`parentSig` from `getMaintainer(parentId)` and `childSig` from `getMaintainer(childId)`), and writes strictly to `versions[agreementId][++currentVersion]` without mutating `1..currentVersion-1`.
3. **Prospective-Only Termination:** `terminate` sets `terminationEffectiveAt = uint64(block.timestamp) + currentTerms.noticePeriod`. Revenue events with `revenueTs < terminationEffectiveAt` settle under the version active at `revenueTs`; `revenueTs >= terminationEffectiveAt` returns `executable = false` (zero clawback).

---

### 1.6 `RevenueVault.sol`

Executes voluntary revenue sharing across three entry modes with a 7-day dispute window for attested reports and strict `NoAcceptedAgreement` enforcement.

**Exact Basis-Point Arithmetic & Remainder Rule:**
$$\text{rawShare} = \left\lfloor \frac{\text{eligibleRevenue} \times \text{shareBps}}{10{,}000} \right\rfloor, \qquad \text{share} = \begin{cases} \min(\text{rawShare},\; \max(0,\; C - P_{\text{cum}})) & C > 0 \\ \text{rawShare} & C = 0 \end{cases}$$
For $m$ contributors with weights $w_1, \dots, w_m$ ($\sum w_i = 10{,}000$):
$$p_i = \left\lfloor \frac{\text{share} \times w_i}{10{,}000} \right\rfloor, \qquad r = \text{share} - \sum_{i=1}^{m} p_i \in [0, m - 1]$$
**Rounding Remainder Rule:** Exact wei remainder $r$ is deterministically added to the current parent maintainer's leaf allocation so $\sum_{i=1}^m p_i' = \text{share}$ holds with zero dust loss.

```solidity
interface IRevenueVault {
    enum RevenueSource { DirectOnChain, AttestedReport, SimulatedDemo }
    enum RevenueStatus { Reported, InDisputeWindow, Disputed, Settled }

    struct RevenueEvent {
        bytes32 revenueEventId; bytes32 childProjectId; bytes32 agreementId; address token;
        uint256 eligibleRevenue; uint256 computedShare; RevenueSource source; RevenueStatus status;
        uint64 reportedAt; uint64 disputeWindowEnd; string evidenceCid;
    }

    event RevenueReported(bytes32 indexed revenueEventId, bytes32 indexed childProjectId, bytes32 indexed agreementId, uint256 eligibleRevenue, uint256 computedShare, RevenueSource source, string evidenceCid);
    event RevenueDisputed(bytes32 indexed revenueEventId, address indexed disputer, string reasonCid);
    event DistributionExecuted(bytes32 indexed revenueEventId, bytes32 indexed parentProjectId, bytes32 indexed distId, uint256 shareAmount, uint32 attributionVersion, bool isSimulated);

    error NoAcceptedAgreement(bytes32 childProjectId, bytes32 agreementId);
    error DisputeWindowActive(uint64 windowEnd);
    error RevenueIsDisputed();
    error AssetMismatch(address expected, address actual);

    function payDirect(bytes32 childProjectId, bytes32 agreementId, address token, uint256 eligibleRevenue, bytes32 distributionMerkleRoot) external returns (bytes32 revenueEventId);
    function reportAttestedRevenue(bytes32 childProjectId, bytes32 agreementId, address token, uint256 eligibleRevenue, string calldata evidenceCid) external returns (bytes32 revenueEventId);
    function simulateDemoRevenue(bytes32 childProjectId, bytes32 agreementId, address mockToken, uint256 eligibleRevenue, bytes32 distributionMerkleRoot) external returns (bytes32 revenueEventId);
    function disputeRevenue(bytes32 revenueEventId, string calldata reasonCid) external;
    function settleAttestedRevenue(bytes32 revenueEventId, bytes32 distributionMerkleRoot) external;
}
```

**Execution Rules:**
- Every entry mode calls `_computeShare(agreementId, eligibleRevenue, token, block.timestamp)`. If `agreementManager.getExecutableTermsAt(agreementId, ts)` returns `executable == false` (covering `None`, `Proposed`, `Declined`, `Independent`, `Terminated`, or expired `termEnd`), the call **reverts with `NoAcceptedAgreement`**.
- `payDirect` and `simulateDemoRevenue` settle immediately (`isSimulated = true` for `simulateDemoRevenue`), transferring `share` via `SafeERC20.safeTransferFrom(msg.sender, address(distributor), share)` and calling `distributor.loadDistributionRoot(...)`.
- `reportAttestedRevenue` sets `status = InDisputeWindow` and `disputeWindowEnd = block.timestamp + 7 days`. Only the parent maintainer may call `disputeRevenue` during the window, pausing settlement (`status = Disputed`). After `disputeWindowEnd`, anyone may call `settleAttestedRevenue` if undisputed.

---

### 1.7 `PayoutDistributor.sol`

Pull-only Merkle distributor (`ReentrancyGuard`, `BitMaps.BitMap`, `SafeERC20`, zero push transfers).

```solidity
contract PayoutDistributor is ReentrancyGuard {
    using SafeERC20 for IERC20;
    using BitMaps for BitMaps.BitMap;

    struct Distribution {
        bytes32 distId; bytes32 revenueEventId; bytes32 projectId; address token;
        uint256 totalAmount; uint256 claimedAmount; bytes32 merkleRoot; uint32 attributionVersion; uint64 createdAt;
    }

    address public immutable revenueVault;
    mapping(bytes32 => Distribution) public distributions;
    mapping(bytes32 => BitMaps.BitMap) private _claimedBitMaps;

    event DistributionRootLoaded(bytes32 indexed distId, bytes32 indexed projectId, address token, uint256 totalAmount, bytes32 merkleRoot);
    event PayoutClaimed(bytes32 indexed distId, uint256 indexed index, address indexed account, uint256 amount);

    error OnlyRevenueVault(); error AlreadyClaimed(bytes32 distId, uint256 index);
    error InvalidMerkleProof(); error ExceedsDistributionTotal();

    function loadDistributionRoot(bytes32 revenueEventId, bytes32 projectId, address token, uint256 totalAmount, bytes32 merkleRoot, uint32 attributionVersion) external returns (bytes32 distId) {
        if (msg.sender != revenueVault) revert OnlyRevenueVault();
        distId = keccak256(abi.encodePacked(revenueEventId, projectId, merkleRoot));
        distributions[distId] = Distribution(distId, revenueEventId, projectId, token, totalAmount, 0, merkleRoot, attributionVersion, uint64(block.timestamp));
        emit DistributionRootLoaded(distId, projectId, token, totalAmount, merkleRoot);
    }

    function claim(bytes32 distId, uint256 index, address account, uint256 amount, bytes32[] calldata merkleProof) external nonReentrant {
        Distribution storage d = distributions[distId];
        require(d.createdAt != 0, "DIST_NOT_FOUND");
        if (_claimedBitMaps[distId].get(index)) revert AlreadyClaimed(distId, index);
        bytes32 leaf = keccak256(bytes.concat(keccak256(abi.encode(distId, index, account, amount))));
        if (!MerkleProof.verifyCalldata(merkleProof, d.merkleRoot, leaf)) revert InvalidMerkleProof();
        if (d.claimedAmount + amount > d.totalAmount) revert ExceedsDistributionTotal();

        _claimedBitMaps[distId].set(index);
        d.claimedAmount += amount;
        IERC20(d.token).safeTransfer(account, amount);
        emit PayoutClaimed(distId, index, account, amount);
    }
}
```

---

### 1.8 `SuccessionManager.sol`

Enforces liveness heartbeats, GitHub App attested activity, bounded non-chainable vacation pauses, challenge-windowed inactivity flagging, ordered successor eligibility verification, and atomic role handoff via `ProjectRegistry.setMaintainer()`.

```solidity
interface ISuccessionManager {
    enum ProcessState { Inactive, Flagged, Challenged, Completed }

    struct SuccessionPolicy {
        uint32 version; address[] successors; uint64 inactivityThreshold; uint64 challengePeriod;
        uint64 maxVacationDuration; uint16 minAttributionBps; bytes32 policyHash; string policyCid; uint64 registeredAt;
    }
    struct LivenessState { uint64 lastActiveAt; uint64 vacationUntil; uint64 lastVacationEndedAt; }
    struct SuccessionProcess { ProcessState state; uint64 flaggedAt; uint64 challengeWindowEnd; address flaggedBy; address challenger; string challengeReasonCid; }

    event PolicyRegistered(bytes32 indexed projectId, uint32 version, string policyCid, uint64 inactivityThreshold, uint64 challengePeriod);
    event SuccessorRoleAccepted(bytes32 indexed projectId, uint32 version, address indexed successor);
    event HeartbeatPinged(bytes32 indexed projectId, address indexed maintainer, uint64 timestamp, bool viaGitHubApp);
    event VacationSet(bytes32 indexed projectId, uint64 vacationUntil);
    event InactivityFlagged(bytes32 indexed projectId, address indexed flaggedBy, uint64 challengeWindowEnd);
    event SuccessionChallenged(bytes32 indexed projectId, address indexed challenger, string reasonCid);
    event SuccessionCancelled(bytes32 indexed projectId, address indexed cancelledBy, string reason);
    event SuccessorClaimed(bytes32 indexed projectId, address indexed newMaintainer, uint256 rankIndex, uint64 timestamp);

    error VacationTooLong(uint64 requested, uint64 maxAllowed);
    error VacationCooldownActive(uint64 nextAllowedAt);
    error MaintainerStillActive(uint64 silenceSeconds, uint64 threshold);
    error MaintainerOnVacation(uint64 vacationUntil);
    error ChallengeWindowNotElapsed(uint64 windowEnd, uint64 nowTs);
    error NotDesignatedSuccessor(address caller);
    error SuccessorDidNotAccept(address caller);
    error IdentityNotVerified(address caller);
    error InsufficientAttribution(uint16 actualBps, uint16 requiredBps);
    error HigherPrioritySuccessorPending(uint256 rankIndex, uint64 unlocksAt);
}
```

**Core State Logic:**
- `ping(projectId)` / `attestGitHubActivity(projectId, activityTs, activityHash, appSig)`: Updates `liveness[projectId].lastActiveAt`. If `processes[projectId].state ∈ {Flagged, Challenged}`, immediately resets `state = Inactive` and emits `SuccessionCancelled`. `attestGitHubActivity` recovers the EIP-712 `GitHubActivityAttestation` signer and requires `hasRole(GITHUB_APP_ATTESTER_ROLE, signer)` and `activityTs <= block.timestamp`.
- `setVacation(projectId, duration)`: Requires `duration <= policy.maxVacationDuration` and `block.timestamp >= lastVacationEndedAt + 90 days` (`VACATION_COOLDOWN`) so vacations cannot be chained indefinitely.
- `flagInactive(projectId)`: Callable by anyone. Reverts `MaintainerOnVacation` if `now < vacationUntil`. Computes `effectiveAnchor = max(lastActiveAt, vacationUntil)`; reverts `MaintainerStillActive` if `now - effectiveAnchor < policy.inactivityThreshold`. Sets `state = Flagged`, `challengeWindowEnd = now + policy.challengePeriod`.
- `claimMaintainer(projectId, weightBps, evidenceHash, attrProof)`: Evaluates **6 ordered eligibility checks** before executing the atomic handover:
  1. `proc.state == Flagged && now >= proc.challengeWindowEnd` -> else `ChallengeWindowNotElapsed`.
  2. `msg.sender == policy.successors[rank]` -> else `NotDesignatedSuccessor(msg.sender)` (logs rejected attacker attempts).
  3. `successorAccepted[projectId][policy.version][msg.sender] == true` -> else `SuccessorDidNotAccept(msg.sender)`.
  4. `verifiedIdentity[msg.sender] == true` -> else `IdentityNotVerified(msg.sender)`.
  5. If `minAttributionBps > 0`, `weightBps >= minAttributionBps` AND `MerkleProof.verify(attrProof, latestSnap.merkleRoot, leaf)` -> else `InsufficientAttribution`.
  6. Rank priority stagger (`RANK_CLAIM_STAGGER = 7 days`): if `now < challengeWindowEnd + rank * 7 days` and any higher-priority `j < rank` is accepted and identity-verified -> reverts `HigherPrioritySuccessorPending(rank, unlocksAt)`.
  7. **Atomic Handoff:** Sets `proc.state = Completed`, resets `liveness[projectId]`, calls `projectRegistry.setMaintainer(projectId, msg.sender)`, and emits `SuccessorClaimed`.

---

### 1.9 `ExportAnchor.sol`

```solidity
contract ExportAnchor {
    struct AnchorRecord { bytes32 projectId; bytes32 bundleRootHash; bytes32 scopeHash; address anchoredBy; uint64 anchoredAt; }
    mapping(bytes32 => AnchorRecord) public anchors;

    event ExportGenerated(bytes32 indexed anchorId, bytes32 indexed projectId, bytes32 bundleRootHash, bytes32 scopeHash, address indexed anchoredBy, uint64 timestamp);

    function anchorBundle(bytes32 projectId, bytes32 bundleRootHash, bytes32 scopeHash) external returns (bytes32 anchorId) {
        require(bundleRootHash != bytes32(0), "ZERO_ROOT");
        anchorId = keccak256(abi.encodePacked(projectId, bundleRootHash, scopeHash, msg.sender, block.timestamp));
        anchors[anchorId] = AnchorRecord(projectId, bundleRootHash, scopeHash, msg.sender, uint64(block.timestamp));
        emit ExportGenerated(anchorId, projectId, bundleRootHash, scopeHash, msg.sender, uint64(block.timestamp));
    }
}
```

---

### 1.10 EIP-712 Domain & Typed Struct Definitions

All consent and attestation contracts share the EIP-712 v4 domain (`name: "NosihProtocol"`, `version: "1"`, `chainId`, `verifyingContract`) with per-signer monotonic nonces and explicit `deadline` expiry:

| Struct Name | Exact Solidity Typehash String |
| --- | --- |
| `AgreementProposal` | `AgreementProposal(bytes32 parentId,bytes32 childId,uint16 shareBps,address payoutAsset,uint256 cumulativeCap,uint64 termEnd,uint64 noticePeriod,bytes32 termsHash,uint256 nonce,uint64 deadline)` |
| `AgreementAcceptance` | `AgreementAcceptance(bytes32 agreementId,uint32 version,bytes32 termsHash,uint256 nonce,uint64 deadline)` |
| `AgreementAmendment` | `AgreementAmendment(bytes32 agreementId,uint32 newVersion,uint16 shareBps,address payoutAsset,uint256 cumulativeCap,uint64 effectiveFrom,uint64 termEnd,uint64 noticePeriod,bytes32 termsHash,uint256 nonce,uint64 deadline)` |
| `IndependenceDeclaration` | `IndependenceDeclaration(bytes32 parentId,bytes32 childId,bytes32 reasonHash,uint256 nonce,uint64 deadline)` |
| `AttributionCosign` | `AttributionCosign(bytes32 projectId,uint32 version,address contributor,uint16 weightBps,bytes32 evidenceHash,uint256 nonce,uint64 deadline)` |
| `GitHubActivityAttestation` | `GitHubActivityAttestation(bytes32 projectId,address maintainer,uint64 activityTimestamp,bytes32 activityHash)` |

---

### 1.11 Foundry Invariant & Fuzz Test Matrix

Executed via `forge test --fuzz-runs 10000 --invariant-runs 512 --invariant-depth 64` against a stateful `NosihHandler` interleaving all 8 contracts, `vm.warp` time jumps, and hostile attacker wallets:

| ID | Mandatory Invariant | Verification Assertion |
| --- | --- | --- |
| **I1** | No distribution without `Accepted` agreement | Every settled `RevenueEvent` satisfies `agm.getExecutableTermsAt(agId, ts).executable == true`; unconsented calls revert `NoAcceptedAgreement`. |
| **I2** | Exact bps conservation & remainder rule | `share == (rev * bps) / 10_000` (cap-clamped); `sum(leaves) == share`; `0 <= remainder < leafCount` routed to parent maintainer. |
| **I3** | Zero sub-fork agreement inheritance | Active `(A, B)` never yields `executable == true` for `(A, C)` or `(B, C)` where `C` is a fork of `B`. |
| **I4** | No premature successor claim | Any `claimMaintainer` at `ts < challengeWindowEnd` reverts `ChallengeWindowNotElapsed`. |
| **I5** | Only designated, accepting, eligible successor activates | Every `MaintainerActivated` target satisfies `in(successors) && accepted && verifiedIdentity && weightBps >= minAttributionBps`; attackers revert `NotDesignatedSuccessor`. |
| **I6** | Maintainer ping always cancels succession | `ping()` during `Flagged` or `Challenged` transitions `state == Inactive` unconditionally. |
| **I7** | Amendments never mutate prior versions | Ghost snapshot `ghostTerms[agId][v]` equals `agm.versions(agId, v)` for all historical `v < currentVersion`. |
| **I8** | Termination prospective-only (no clawback) | Pre-termination distributions remain claimable; post-`terminationEffectiveAt` revenue reverts `NoAcceptedAgreement`. |
| **I9** | No double-claim payouts | Second `claim(distId, index, ...)` reverts `AlreadyClaimed`; `d.claimedAmount <= d.totalAmount` globally. |
| **I10** | Attribution snapshots strictly append-only | Ghost `ghostSnapshots[pId][v]` never changes; `latestVersion` is strictly monotonic. |
| **I11** | Vacation non-chainable | Second `setVacation` before `lastVacationEndedAt + 90 days` reverts `VacationCooldownActive`. |

```solidity
contract NosihInvariants is StdInvariant, Test {
    NosihHandler internal handler; RevenueVault internal vault; AgreementManager internal agm; PayoutDistributor internal dist;

    function invariant_NoDistributionWithoutAcceptedAgreement() external view {
        bytes32[] memory ids = handler.recordedRevenueIds();
        for (uint256 i = 0; i < ids.length; ++i) {
            (,, bytes32 agId,, uint256 rev, uint256 share,, IRevenueVault.RevenueStatus st, uint64 ts,,) = vault.revenueEvents(ids[i]);
            if (st == IRevenueVault.RevenueStatus.Settled) {
                (bool ok, IAgreementManager.AgreementTerms memory t) = agm.getExecutableTermsAt(agId, ts);
                assertTrue(ok, "I1: Settled without accepted agreement");
                if (t.cumulativeCap == 0) assertEq(share, (rev * uint256(t.shareBps)) / 10_000, "I2: BPS drift");
            }
        }
    }
    function invariant_PayoutConservationAndNoDoubleSpend() external view {
        bytes32[] memory dIds = handler.recordedDistIds();
        for (uint256 i = 0; i < dIds.length; ++i) {
            (,,,, uint256 total, uint256 claimed,,,) = dist.distributions(dIds[i]);
            assertLe(claimed, total, "I9: Overclaimed distribution");
        }
    }
    function invariant_AmendmentsAndSnapshotsImmutable() external view {
        handler.assertAllGhostVersionsAndSnapshotsUnchanged(); // Enforces I7 & I10
    }
}
```

---

## 2. CodeTrace 12-Signal Detection Engine Logic

CodeTrace is a deterministic, reproducible static-analysis and provenance engine. Given reference project $N$ (anchored on-chain via `FingerprintManifest`) and candidate repository $C$, it emits a signed, verifiable `EvidenceBundle` without making legal rulings.

### 2.1 The 12 Detection Signals (S1–S12)

Each signal $i \in \{1..12\}$ produces a normalized score $s_i \in [0, 1]$ with calibrated reliability weight $w_i \in (0, 1)$:

| ID | Signal | Extraction & Computation | Normalized Score $s_i$ | Weight $w_i$ | Catches |
| --- | --- | --- | --- | --- | --- |
| **S1** | Fork Graph | GitHub/GitLab API `parent`/`source` network | $1.0$ if fork relationship exists, else $0.0$ | `0.50` | R1 (normal fork) |
| **S2** | Shared Commit SHAs | Intersection of non-empty, non-merge commit SHAs $H = \|C_{\text{commits}} \cap N_{\text{commits}}\|$ | $\min(1.0,\; H / 3)$ ($H \ge 1$ triggers Tier A) | `0.99` | R2, R3 (detached/re-pushed) |
| **S3** | Exact File Hash | SHA-256 of LF-normalized file bytes (`\r\n -> \n`) | $E = \frac{\sum_{f \in N_{\text{exact}} \cap C} \text{idf}(f)}{\sum_{f \in N} \text{idf}(f)}$ | `0.80` | R4, R5 (copied/vendored) |
| **S4** | Normalized Token Hash | SHA-256 of comment/whitespace-stripped token stream | IDF-weighted fraction of $N$ files matching S4 | `0.75` | R4, R7 (reformatted) |
| **S5** | Winnowing Fingerprints | MOSS-style `k=12, w=10` k-gram hashes over erased tokens | $\text{WC} = \frac{\sum_{h \in F(N) \cap F(C)} \text{idf}(h)}{\sum_{h \in F(N)} \text{idf}(h)}$ | `0.70` | R4, R6, R7 (partial/renamed) |
| **S6** | AST Structural Hash | Tree-sitter syntax tree hash with identifiers erased | IDF-weighted fraction of $N$ AST hashes matched | `0.60` | R7 (renamed vars) |
| **S7** | Function-Level Hash | Per-function AST + token hash ($\ge 8$ lines; $<30$ lines needs 2nd signal) | $Q = \frac{\sum_{fn \in N_{\text{fn}} \cap C} \text{loc}(fn)}{\sum_{fn \in N_{\text{fn}}} \text{loc}(fn)}$ | `0.65` | R6 (reordered/partial) |
| **S8** | Semantic Embedding | Cosine similarity of code embeddings (never standalone) | $\max(0,\; (\cos(\vec{v}_N, \vec{v}_C) - 0.80) / 0.20)$ | `0.15` | R9 (cross-lang/AI rewrite) |
| **S9** | Dependency Manifests | `package.json`, `Cargo.toml`, `go.mod`, lockfiles, CycloneDX/SPDX | $1.0$ if exact package+registry match, else $0.0$ | `0.80` | R8 (package consumer) |
| **S10** | Textual Markers | Rare error codes (`NOVA_ERR_*`), copyright/NOTICE, rare string literals ($\text{df} < 0.001$) | $\min(1.0,\; \|M_N \cap M_C\| / \max(3, 0.25\|M_N\|))$ | `0.50` | R4–R7 |
| **S11** | Artifact Match | Published package tarball / OCI image layer SHA-256 digests | $1.0$ if digest matches $N$ release artifact | `0.80` | R5, R8 (compiled/vendored) |
| **S12** | Author Metadata | Overlap of commit author email hashes from $N$ in $C$ | $\min(1.0,\; \|A_N \cap A_C\| / \max(2, \|A_N\|))$ | `0.35` | R2, R3 (supporting only) |

---

### 2.2 Stage 0–8 Pipeline Architecture

```text
Stage 0 (Reference Fingerprint) --> Classify files -> compute S2-S7,S9,S10 -> pin IPFS Manifest -> anchor Merkle root
Stage 1 (Candidate Discovery)   --> GitHub Forks + Code Search (S10) + SWHIDs + Registries + User URL + Webhooks
Stage 2 (Inverted Index Filter) --> Lookup rare hashes (df <= 0.5%) in index `hash -> repoIds`; drop if hits < 5
Stage 3 (Pairwise Deep Verify)  --> Align files (Exact S3 -> Token S4 -> Winnow S5 >= 0.25 -> AST S6 -> Func S7)
Stage 4 (Directionality)        --> (1) Git DAG -> (2) On-chain Anchor -> (3) SWH First-Seen -> (4) Unordered
Stage 5 (Scoring & Tiers)       --> Compute WC, RC, Noisy-OR Confidence -> assign Tier A-F + Relationship Class
Stage 6 (Evidence Bundle)       --> Emit canonical JCS finding.json, CSVs, diffs, timeline.json, reproduce.sh, sig
Stage 7 (Human Review / Reply)  --> Notify candidate controller -> 14-day reply window (Ack / Dispute / Unanswered)
Stage 8 (Graph & On-Chain)      --> ReuseClaims.submitClaim() -> insert typed lineage edge (zero financial effect)
```

---

### 2.3 File Classification, Token Normalization & Tree-Sitter AST Erasure

**7-Class Deterministic File Classifier:**
1. `binary`: NUL byte (`0x00`) in first 8 KiB or binary extension -> **Excluded**.
2. `generated`: First 20 lines match `(?i)(code generated by|do not edit|auto-generated|@generated|protoc-gen)` -> **Excluded**.
3. `vendored-third-party`: Path under `vendor/`, `third_party/`, `node_modules/` OR SWHID proves earlier unrelated origin -> **Excluded from parent credit**.
4. `docs`: `.md`, `.rst`, `.txt`, `docs/` -> **Scanned for S10 NOTICE/copyright markers only**.
5. `test`: `test`, `spec`, `__tests__`, `*_test.*` -> **Fingerprinted**.
6. `config`: `package.json`, `Cargo.toml`, `go.mod`, `requirements.txt`, `*.toml`, `*.yaml` -> **Fingerprinted (S9/S10)**.
7. `source`: Recognized programming language files -> **Fingerprinted (S3–S7, S10)**.

**Minimum Size & Corroboration Gates:**
- Minimum eligible unit: `tokens >= 40` **or** `nonBlankLines >= 8`. Smaller files/functions are discarded.
- Matched functions `< 30` lines require at least one corroborating signal (S5 file overlap, S10 marker, or adjacent matched function).

**Tree-Sitter AST Identifier Erasure (`nosih-norm/3`):**
```rust
pub fn compute_ast_structural_hash(root: tree_sitter::Node) -> [u8; 32] {
    let mut h = Sha256::new();
    fn visit(node: tree_sitter::Node, h: &mut Sha256) {
        if node.is_extra() || matches!(node.kind(), "comment" | "line_comment" | "block_comment") { return; }
        let sym = match node.kind() {
            "identifier" | "property_identifier" | "shorthand_property_identifier" => "ID",
            "type_identifier" | "predefined_type" => "TYPE",
            "string" | "template_string" | "string_literal" => "STR",
            "number" | "integer_literal" | "float_literal" => "NUM",
            other => other,
        };
        h.update(b"("); h.update(sym.as_bytes());
        h.update(&(node.named_child_count() as u32).to_be_bytes());
        let mut cursor = node.walk();
        for child in node.named_children(&mut cursor) { visit(child, h); }
        h.update(b")");
    }
    visit(root, &mut h);
    h.finalize().into()
}
```

---

### 2.4 MOSS-Style Winnowing (`k = 12, w = 10`) & Rarity IDF Weighting

- **Noise Floor:** Substrings shorter than $k = 12$ tokens never generate a k-gram hash.
- **21-Token Guarantee:** Any shared contiguous stretch of $t \ge k + w - 1 = 21$ normalized tokens is mathematically guaranteed to produce at least one identical selected fingerprint.
- **Rightmost-Minimum Tie-Breaking:** Picking the rightmost minimum (`val <= best_val`) stabilizes emission positions across sliding windows, yielding expected density $d = \frac{2}{w + 1} \approx 18.18\%$.

```rust
pub fn winnow(tokens: &[NormToken], k: usize, w: usize) -> Vec<(u64, usize)> {
    if tokens.len() < k { return Vec::new(); }
    let hashes: Vec<u64> = (0..=tokens.len() - k).map(|i| sha256_trunc64(&tokens[i..i + k])).collect();
    if hashes.len() <= w {
        let (idx, val) = rightmost_min(&hashes);
        return vec![(val, idx)];
    }
    let (mut picked, mut prev_abs) = (Vec::new(), None);
    for start in 0..=(hashes.len() - w) {
        let (rel, val) = rightmost_min(&hashes[start..start + w]);
        let abs = start + rel;
        if prev_abs != Some(abs) { picked.push((val, abs)); prev_abs = Some(abs); }
    }
    picked
}
fn rightmost_min(slice: &[u64]) -> (usize, u64) {
    slice.iter().enumerate().fold((0, slice[0]), |(bi, bv), (i, &v)| if v <= bv { (i, v) } else { (bi, bv) })
}
```

**Rarity IDF Weighting ($0.5\%$ Threshold) & Containment:**
For corpus size $R$ and document frequency ratio $f(h) = \text{df}(h) / R$:
$$\text{idf}(h) = \begin{cases} \ln\!\left(\dfrac{R + 1}{\text{df}(h) + 1}\right) & f(h) \le 0.005 \\[6pt] \ln\!\left(\dfrac{R + 1}{\text{df}(h) + 1}\right) \cdot \left(\dfrac{0.005}{f(h)}\right)^2 & 0.005 < f(h) \le 0.05 \\[6pt] 0 & f(h) > 0.05 \end{cases}$$
$$\text{WC}(N, C) = \frac{\sum_{h \in F(N) \cap F(C)} \text{idf}(h)}{\sum_{h \in F(N)} \text{idf}(h)}, \qquad \text{RC}(N, C) = \frac{\sum_{h \in F(N) \cap F(C)} \text{idf}(h)}{\sum_{h \in F(C)} \text{idf}(h)}$$

---

### 2.5 Noisy-OR Confidence, Tier A–F Classification & 4-Step Directionality

**Noisy-OR Confidence Formula:**
$$\text{Confidence}(N, C) = 1 - \prod_{i \in \mathcal{A}} \left(1 - w_i \cdot s_i\right)$$
To prevent correlated lexical signals (S3–S6) from double-counting identical files, S4/S5/S6 are scored over files not already matched by S3. Non-applicable signals are excluded from $\mathcal{A}$.

**Tier A–F Classification Rules (Evaluated Top-Down):**

| Tier | Condition | Edge Style | Publication Rule |
| --- | --- | --- | --- |
| **A: Proven** | $H \ge 1$ non-trivial shared commit SHA OR ($\text{exactFiles} \ge 10 \land \text{dir} = N \to C$ via chain anchor) | Solid purple | Auto-published |
| **B: Strong** | $\text{WC} \ge 0.40 \land \|\{i : s_i \ge 0.20\}\| \ge 3$ | Solid orange | Published after 14d reply window |
| **C: Probable** | $0.15 \le \text{WC} < 0.40$ (or $\text{WC} \ge 0.40$ with $< 3$ signals) | Dashed orange | Published, badged "Probable" |
| **D: Possible** | $0.03 \le \text{WC} < 0.15$ OR S8-only match | Dotted grey | Hidden unless opt-in enabled |
| **E: Dependency** | $(s_9 = 1.0 \lor s_{11} = 1.0) \land \text{WC} < 0.03$ | Thin grey (`depends-on`) | Published as Package Consumer |
| **F: Cleared** | $\text{WC} < 0.03$ (no S2/S9/S11) OR Common Ancestor $X$ proven | None | Logged as Cleared |

**4-Step Directionality Resolution (Never Uses Mutable Git Dates):**
1. **Shared Git Commit Ancestry:** Latest common commit $c^*$ establishes DAG ancestor -> descendant.
2. **Earlier On-Chain Anchored Manifest:** Compare `ReleaseAnchor.anchoredAt` (`block.timestamp`); earlier anchor containing the matched fingerprint root is origin.
3. **Software Heritage (SWHID) Archival First-Seen:** Earliest archival ingestion timestamp of matched `swh:1:cnt:`/`swh:1:dir:`; if third repo $X$ precedes both $N$ and $C$, classify as **Common-Ancestor Siblings** (Tier F).
4. **Unordered Fallback:** Emit `direction = "unordered"` and an undirected dotted `similar-to` edge.

---

### 2.6 Deterministic `finding.json`, `reproduce.sh` & 8-Mutation Benchmark

All JSON artifacts use **RFC 8785 JCS** canonical serialization (sorted keys, 4-decimal fixed floats) for byte-identical SHA-256 verification.

```json
{
  "schema": "nosih.codetrace.finding/1",
  "findingId": "fnd_8c4e91a2",
  "scanner": { "name": "nosih-codetrace", "version": "0.4.2", "normaliser": "nosih-norm/3", "k": 12, "w": 10 },
  "parent": { "projectId": "0x7a2f...c91", "release": "v1.2.0", "anchoredAt": 1772356320 },
  "candidate": { "repoUrl": "https://github.com/org/novaw", "commitSha": "9f11...3b2", "firstSeenSwh": 1776672000 },
  "direction": { "result": "parent_to_candidate", "decidedBy": "onchain_anchor_vs_swh" },
  "metrics": { "weightedContainment": 0.6214, "reverseContainment": 0.3805, "exactFileRatio": 0.4820, "functionCloneRatio": 0.5410, "sharedCommits": 0 },
  "signals": { "S2": 0.0000, "S3": 0.4820, "S4": 0.5910, "S5": 0.6214, "S6": 0.5830, "S7": 0.5410, "S10": 0.7500 },
  "confidence": 0.9142,
  "tier": "B",
  "relationshipClass": "DetachedDerivative",
  "notice": "Technical evidence of code similarity only; not a legal determination."
}
```

```bash
#!/usr/bin/env bash
set -euo pipefail
nosih codetrace verify-pair --scanner-version "0.4.2" --parent-manifest-cid "bafybeig...manifest" \
  --candidate-repo "https://github.com/org/novaw" --candidate-commit "9f11c8a0...3b2" \
  --winnow-k 12 --winnow-w 10 --normaliser "nosih-norm/3" --expected-finding-sha256 "e3b0c442..."
```

**8-Mutation Evaluation Benchmark Protocol** (measured against $N$ + $\ge 20$ unrelated controls):

| # | Controlled Mutation | Expected Active Signals | Expected Tier / Class | Pass Criterion |
| --- | --- | --- | --- | --- |
| M1 | Exact copy, `.git` stripped | S3, S4, S5, S6, S10 | Tier A/B — Detached Derivative | $\text{WC} \ge 0.95$, Conf $\ge 0.95$ |
| M2 | Rename 100% identifiers | S5, S6, S7, S10 | Tier B — Detached Derivative | $\text{WC} \ge 0.70$, S6 $\ge 0.85$ |
| M3 | Reformat + strip all comments | S4, S5, S6, S7 | Tier B — Detached Derivative | S4 $\ge 0.95$, $\text{WC} \ge 0.90$ |
| M4 | Randomly reorder functions | S5, S6, S7 | Tier B — Detached Derivative | S7 $\ge 0.90$, $\text{WC} \ge 0.80$ |
| M5 | Delete 50% of files randomly | S3, S4, S5, S6 | Tier B — Partial Reuse | $0.40 \le \text{WC} \le 0.60$ |
| M6 | Vendor `src/core/` (20%) into 10x host | S3, S5, S10 | Tier B/C — Vendored Component | $\text{WC} \approx 0.20$, dir match |
| M7 | 20 unrelated repos (controls) | None above noise floor | Tier F — Cleared | $0$ False Positives ($\text{FP} = 0$) |
| M8 | Two repos copying third lib $X$ | S3/S5 + SWH Stage 4 | Tier F — Common Ancestor ($X$) | Zero $N \to C$ edge emitted |

---

## 3. Event-Sourcing, Time Machine & Diff Engine Logic

Nosih's PostgreSQL graph store is strictly a **rebuildable materialized cache**. The authoritative state of any project family at any timestamp $T$ is a pure deterministic fold over the immutable event log reconstructed from EVM contract logs, IPFS documents, and signed attestations.

### 3.1 Canonical 31-Event Schema & Envelope Specification

Every event conforms to schema `nosih.event/1` and is totally ordered by the composite tuple:
$$\text{OrderKey}(e) = (\text{blockNumber},\; \text{txIndex},\; \text{logIndex},\; \text{eventSeq})$$
Off-chain attested events (GitHub App / CodeTrace) are anchored to the latest finalized block number observed at emission (`txIndex = u32::MAX`, ordered by monotonic `eventSeq`).

```json
{
  "schema": "nosih.event/1",
  "eventId": "evt_000147",
  "eventSeq": 147,
  "type": "AgreementAccepted",
  "projectId": "0x7a2f...c91",
  "subjectId": "0x91bc...4e2",
  "actor": { "wallet": "0xNovaxOp...", "githubHandle": "novax-maint" },
  "timestamp": 1773484800,
  "timestampUtc": "2026-03-14T10:40:00Z",
  "chain": { "chainId": 11155111, "block": 4812330, "txHash": "0x2c71...", "txIndex": 4, "logIndex": 12, "confirmations": 12 },
  "cid": "bafybeih...agv1",
  "payloadHash": "0x77c0...a19",
  "prevEvent": "evt_000146",
  "prevEventHash": "0x41de...80b",
  "eventHash": "0x9a02...f11",
  "source": "ON_CHAIN",
  "payload": { "agreementId": "0xab12...", "version": 1, "shareBps": 1000, "effectiveFrom": 1773484800 }
}
```

**Complete 31-Event Canonical Registry:**

| Domain | Count | Canonical Event Types | Source Authority |
| --- | --- | --- | --- |
| **Registry & Releases** | 2 | `ProjectRegistered`, `ReleaseAnchored` | On-chain (`ProjectRegistry`) |
| **Attribution** | 3 | `AttributionPublished`, `AttributionCosigned`, `AttributionContested` | On-chain (`AttributionRegistry`) |
| **Lineage & CodeTrace** | 5 | `ForkRegistered`, `LineageVerified`, `ReuseDetected`, `ReuseAcknowledged`, `ReuseDisputed` | On-chain (`ProjectRegistry`, `ReuseClaims`) + Attested (GitHub App / CodeTrace) |
| **Revenue Agreements** | 6 | `AgreementProposed`, `AgreementAccepted`, `AgreementDeclined`, `AgreementAmended`, `AgreementTerminated`, `IndependenceDeclared` | On-chain (`AgreementManager`) |
| **Revenue & Payouts** | 4 | `RevenueReported`, `RevenueDisputed`, `DistributionExecuted`, `PayoutClaimed` | On-chain (`RevenueVault`, `PayoutDistributor`) — badged `SIMULATED` if `isSimulated == true` |
| **Succession & Continuity** | 10 | `PolicyRegistered`, `PolicyAmended`, `HeartbeatPinged`, `VacationSet`, `InactivityFlagged`, `SuccessionChallenged`, `SuccessionCancelled`, `SuccessorClaimed`, `MaintainerActivated`, `RepoAdminTransferred` | On-chain (`SuccessionManager`, `ProjectRegistry`) + Attested (GitHub App) |
| **Exports** | 1 | `ExportGenerated` | On-chain (`ExportAnchor`) |

---

### 3.2 Hash-Chained `prevEvent` Integrity & Pure State-Fold Reducer

Each project family maintains a tamper-evident SHA-256 hash chain over its event stream. For event $e_k$ ($k \ge 1$) with canonical JCS payload excluding `eventHash`:
$$H_0 = \texttt{0x00}\dots\texttt{00}_{32}, \qquad H_k = \text{SHA-256}\!\left(\text{JCS}(e_k \setminus \{\text{eventHash}\}) \;\|\; H_{k-1}\right)$$
Any silent modification, deletion, or reordering of event $e_j$ invalidates every subsequent $H_k$ ($k \ge j$) and is detected immediately by `nosih verify`.

**Pure State-Fold Function:**
$$\text{graph}(T) = \text{fold}\!\left(\text{applyEvent},\; G_{\emptyset},\; [\,e \in E \mid e.\text{timestamp} \le T\,]\right)$$

```rust
pub struct GraphState {
    pub as_of_timestamp: u64,
    pub last_event_seq: u64,
    pub nodes: BTreeMap<NodeId, GraphNode>, // BTreeMap guarantees canonical key ordering
    pub edges: BTreeMap<EdgeId, GraphEdge>,
    pub governance_log: Vec<GovernanceDecision>,
}

pub fn apply_event(mut state: GraphState, ev: &CanonicalEvent) -> Result<GraphState, FoldError> {
    state.as_of_timestamp = ev.timestamp;
    state.last_event_seq = ev.event_seq;
    match ev.event_type {
        EventType::ProjectRegistered => {
            state.nodes.insert(ev.project_id, GraphNode::root_project(ev));
        }
        EventType::ForkRegistered => {
            state.nodes.insert(ev.subject_id, GraphNode::registered_fork(ev));
            // Cycle guard invoked before inserting any directed lineage edge (Section 4.1)
            insert_acyclic_edge(&mut state, GraphEdge::forked_from(ev.project_id, ev.subject_id, TrustLevel::L0, ev))?;
        }
        EventType::LineageVerified => {
            if let Some(edge) = state.edges.get_mut(&lineage_edge_id(ev.project_id, ev.subject_id)) {
                edge.trust_level = edge.trust_level.max(ev.payload.verified_level); // Monotonic L0..L5 upgrade
            }
        }
        EventType::ReuseDetected => {
            let tier = ev.payload.tier;
            if tier != EvidenceTier::TierF_Cleared {
                state.nodes.entry(ev.subject_id).or_insert_with(|| GraphNode::detected_derivative(ev));
                let edge_type = match ev.payload.relationship_class {
                    RelClass::VendoredComponent => EdgeType::Vendors,
                    RelClass::PackageConsumer   => EdgeType::DependsOn,
                    _ if ev.payload.direction == Direction::Unordered => EdgeType::SimilarTo,
                    _ => EdgeType::DerivedFrom,
                };
                insert_acyclic_edge(&mut state, GraphEdge::from_reuse(ev.project_id, ev.subject_id, edge_type, ev))?;
            }
        }
        EventType::ReuseAcknowledged => {
            if let Some(edge) = state.edges.get_mut(&lineage_edge_id(ev.project_id, ev.subject_id)) {
                edge.trust_level = edge.trust_level.max(TrustLevel::L4);
            }
        }
        EventType::AgreementAccepted | EventType::AgreementAmended => {
            let ag_edge = GraphEdge::funds_overlay(ev.subject_id, ev.project_id, ev.payload.share_bps, ev);
            state.edges.insert(ag_edge.id, ag_edge);
            state.governance_log.push(GovernanceDecision::from_event(ev));
        }
        EventType::AgreementTerminated => {
            if let Some(e) = state.edges.get_mut(&funds_edge_id(ev.subject_id, ev.project_id)) {
                e.status = EdgeStatus::Terminated { effective_at: ev.payload.effective_at };
            }
            state.governance_log.push(GovernanceDecision::from_event(ev));
        }
        EventType::IndependenceDeclared => {
            state.edges.insert(independent_edge_id(ev.subject_id, ev.project_id), GraphEdge::independent(ev));
            state.governance_log.push(GovernanceDecision::from_event(ev));
        }
        EventType::MaintainerActivated => {
            if let Some(node) = state.nodes.get_mut(&ev.project_id) {
                node.maintainer = ev.payload.new_maintainer;
            }
            state.governance_log.push(GovernanceDecision::from_event(ev));
        }
        // Remaining 21 event types update AttributionSnapshots, RevenueEvents, Distributions, SuccessionProcesses
        _ => apply_domain_state_update(&mut state, ev)?,
    }
    Ok(state)
}
```

---

### 3.3 Periodic Snapshot Checkpointing (Every 100 Events) & Incremental Replay

To serve Time Machine scrub queries (`GET /graph?at=<T>`) in sub-20ms without replaying thousands of historical events from genesis, the indexer persists deterministic **Snapshot Checkpoints** at every multiple of `CHECKPOINT_INTERVAL = 100` events (`eventSeq % 100 == 0`):

```sql
CREATE TABLE graph_snapshots (
    family_root_id  BYTEA       NOT NULL,
    event_seq       BIGINT      NOT NULL,
    as_of_ts        BIGINT      NOT NULL,
    state_root      BYTEA       NOT NULL,  -- 32-byte Merkle root stateRoot(T)
    state_blob_zstd BYTEA       NOT NULL,  -- Zstd-compressed canonical GraphState JSON
    PRIMARY KEY (family_root_id, event_seq)
);
CREATE INDEX idx_snapshots_ts ON graph_snapshots (family_root_id, as_of_ts DESC);
```

**Incremental Query Resolution Algorithm for Arbitrary Timestamp $T$:**
1. Execute `O(log S)` index seek: find snapshot $S^*$ with maximum `as_of_ts <= T` (falling back to $G_{\emptyset}$, `event_seq = 0` if $T$ precedes the first 100-event checkpoint).
2. Decompress $S^*$ into `state` and verify `compute_state_root(&state) == S*.state_root`.
3. Fetch the bounded delta stream `SELECT * FROM events WHERE family_root_id = $1 AND event_seq > S*.event_seq AND timestamp <= $2 ORDER BY block_number, tx_index, log_index, event_seq` (strictly $\le 99$ events).
4. Fold delta events via `apply_event`, compute `stateRoot(T)`, and return `(state, stateRoot(T))`.
5. **Rebuildability Guarantee:** Truncating `graph_snapshots`, `projects`, `edges`, and `events` and re-running the viem `getLogs` indexer from deployment block $B_0$ reproduces byte-identical `stateRoot(T)` for every historical timestamp $T$.

---

### 3.4 Deterministic `stateRoot(T)` Merkle Hash & Before-vs-After Diff Engine

**State Root Merkle Tree `stateRoot(T)`:**
Because `nodes` and `edges` are stored in lexicographically sorted `BTreeMap` structures:
1. Compute sorted node leaves: $L_{\text{nodes}} = [\,\text{SHA-256}(\texttt{"NODE:"} \| \text{JCS}(n)) \text{ for } n \in \text{nodes.values()}\,]$.
2. Compute sorted edge leaves: $L_{\text{edges}} = [\,\text{SHA-256}(\texttt{"EDGE:"} \| \text{JCS}(e)) \text{ for } e \in \text{edges.values()}\,]$.
3. Build two binary SHA-256 Merkle trees (duplicating odd trailing leaf at each level, empty root = `0x00..00`): $R_{\text{nodes}} = \text{MerkleRoot}(L_{\text{nodes}})$ and $R_{\text{edges}} = \text{MerkleRoot}(L_{\text{edges}})$.
4. Combine with domain separation:
   $$\text{stateRoot}(T) = \text{SHA-256}\!\left(\texttt{"NOSIH\_STATE\_V1:"} \;\|\; R_{\text{nodes}} \;\|\; R_{\text{edges}} \;\|\; \text{uint64\_be}(\text{lastEventSeq})\right)$$

**Before-vs-After Set-Difference Engine (`diff(G(T1), G(T2))`, $T_1 < T_2$):**

```rust
pub struct GraphDiff {
    pub t1: u64, pub t2: u64,
    pub state_root_t1: [u8; 32], pub state_root_t2: [u8; 32],
    pub added_nodes: Vec<GraphNode>,                       // Present in T2, absent in T1 (glow green)
    pub modified_nodes: Vec<(NodeId, Vec<FieldChange>)>,   // Present in both, JCS hash differs (glow amber)
    pub terminated_nodes: Vec<NodeId>,                     // Active in T1, Terminated/Superseded in T2 (glow red)
    pub added_edges: Vec<GraphEdge>,
    pub modified_edges: Vec<(EdgeId, Vec<FieldChange>)>,
    pub terminated_edges: Vec<EdgeId>,
    pub governance_summary: GovernanceDiffSummary,         // Decisions with T1 < ts <= T2
}

pub fn compute_graph_diff(g1: &GraphState, g2: &GraphState) -> GraphDiff {
    let mut diff = GraphDiff::new(g1, g2);
    for (id, n2) in &g2.nodes {
        match g1.nodes.get(id) {
            None => diff.added_nodes.push(n2.clone()),
            Some(n1) if jcs_sha256(n1) != jcs_sha256(n2) => {
                if n2.is_terminated() && !n1.is_terminated() { diff.terminated_nodes.push(*id); }
                else { diff.modified_nodes.push((*id, compute_field_patch(n1, n2))); }
            }
            _ => {}
        }
    }
    for (id, e2) in &g2.edges {
        match g1.edges.get(id) {
            None => diff.added_edges.push(e2.clone()),
            Some(e1) if jcs_sha256(e1) != jcs_sha256(e2) => {
                if e2.is_terminated() && !e1.is_terminated() { diff.terminated_edges.push(*id); }
                else { diff.modified_edges.push((*id, compute_field_patch(e1, e2))); }
            }
            _ => {}
        }
    }
    diff.governance_summary = summarize_governance_events(g1.last_event_seq, g2.last_event_seq, &g2.governance_log);
    diff
}
```

`GovernanceDiffSummary` aggregates exact counts and event references between $T_1$ and $T_2$ across five buckets: (1) Agreements Activated/Amended/Terminated, (2) Independence Declarations, (3) Maintainer Handovers & Cancelled Successions, (4) Attribution Snapshot Upgrades & Contests, and (5) Reuse Claims Acknowledged/Disputed.

---

## 4. Inherited Attribution & Offline Verification Logic

### 4.1 Multi-Generation Inherited Attribution DAG Walk & Cycle Prevention

Nosih separates **Direct Payout Weights** (governed strictly by a project's own latest `AttributionSnapshot` for splitting funds received by that project) from **Multi-Generation Inherited Credit** (displayed in the Credit View and Credit Report so upstream authors remain visible across arbitrary fork depths).

**Recursive Multi-Generation Credit Formula:**
Let $G_{\text{lin}} = (V, E_{\text{lin}})$ be the lineage subgraph restricted to directed ancestry edges $e = (A \to P)$ of type `forked-from`, `derived-from`, `vendors`, or `merged-from` with trust level $L(e) \ge L_1$. Let $\alpha(A \to P) \in [0, 1]$ be the **traced-code share**, defined as CodeTrace's Reverse Containment $\text{RC}(A, P)$ (the IDF-weighted fraction of $P$'s code tracing to $A$). If multiple parents contribute to $P$ such that $\sum_{A \in \text{Parents}(P)} \alpha(A \to P) > 1$, shares are proportionally normalized by $\tilde{\alpha}(A \to P) = \alpha(A \to P) / \sum_{A'} \alpha(A' \to P)$ to prevent >100% double-counting of overlapping upstream code.

For any project $P \in V$ and contributor $c$:
$$\text{TotalCredit}(P, c) = \text{Own}(P, c) + \sum_{A \in \text{Parents}(P),\; L(A \to P) \ge L_1} \text{InheritedFrom}(A \to P, c)$$
where:
- $\text{Own}(P, c) = w_{P, c} / 10{,}000 \in [0, 1]$ is $c$'s co-signed/published weight in $P$'s latest `AttributionSnapshot` (representing $100\%$ of $P$'s *own* authored layer).
- $\text{InheritedFrom}(A \to P, c) = \tilde{\alpha}(A \to P) \cdot \text{NormalizedUpstreamCredit}(A, c)$, where $\text{NormalizedUpstreamCredit}(A, c)$ propagates recursively upward through $A$'s own contributors and $A$'s ancestors (attenuated by each generation's $\tilde{\alpha}$).

**Cycle Prevention (Two-Layer Defense):**
1. **Fold-Time Admission Guard (`insert_acyclic_edge`):** Before inserting any directed edge $(u \to v)$ into `GraphState`, run a bounded DFS from $v$ along outgoing lineage edges. If $u$ is reachable from $v$, adding $(u \to v)$ would create a cycle; the reducer rejects the directed edge and downgrades it to an undirected `similar-to` edge with `CycleRejected` diagnostic metadata.
2. **Walk-Time Topological Sort + 3-Color DFS Verification:** `compute_inherited_credit` executes Kahn's topological sort (`in_degree == 0` queue) across the ancestor cone of $P$ and asserts `processed_count == cone.len()` (failing closed with `CycleDetectedError` if a corrupted snapshot ever bypasses Layer 1).

```rust
pub struct CreditBreakdown {
    pub own_weights: BTreeMap<Address, f64>,                       // Sums to 1.0000 for P's own layer
    pub inherited_by_ancestor: BTreeMap<ProjectId, BTreeMap<Address, f64>>, // Per-ancestor provenance shares
    pub combined_provenance: BTreeMap<Address, f64>,               // Own + sum(inherited)
}

pub fn compute_inherited_credit(graph: &GraphState, target: ProjectId) -> Result<CreditBreakdown, DagError> {
    // 1. Collect ancestor cone via reverse BFS with 3-color cycle check (White=0, Gray=1, Black=2)
    let topo_order = kahn_topological_sort_ancestors(graph, target)?;
    let mut memo: BTreeMap<ProjectId, BTreeMap<Address, f64>> = BTreeMap::new();
    let mut inherited_by_ancestor: BTreeMap<ProjectId, BTreeMap<Address, f64>> = BTreeMap::new();

    // 2. Dynamic programming in topological order (roots -> target)
    for pid in topo_order {
        let own = graph.latest_own_weights(pid); // BTreeMap<Address, f64> from AttributionSnapshot
        let parents: Vec<(ProjectId, f64)> = graph.incoming_lineage_edges(pid)
            .filter(|e| e.trust_level >= TrustLevel::L1 && e.edge_type.is_directed_ancestry())
            .map(|e| (e.from_id, e.traced_code_share))
            .collect();

        let sum_alpha: f64 = parents.iter().map(|(_, a)| *a).sum();
        let norm_factor = if sum_alpha > 1.0 { 1.0 / sum_alpha } else { 1.0 };

        let mut total = own.clone();
        for (parent_id, raw_alpha) in parents {
            let alpha = raw_alpha * norm_factor;
            if let Some(parent_credit) = memo.get(&parent_id) {
                let mut contrib_from_parent = BTreeMap::new();
                for (&addr, &p_share) in parent_credit {
                    let propagated = p_share * alpha;
                    if propagated >= 1e-6 {
                        *total.entry(addr).or_insert(0.0) += propagated;
                        *contrib_from_parent.entry(addr).or_insert(0.0) += propagated;
                    }
                }
                if pid == target { inherited_by_ancestor.insert(parent_id, contrib_from_parent); }
            }
        }
        memo.insert(pid, total);
    }
    Ok(CreditBreakdown {
        own_weights: graph.latest_own_weights(target),
        inherited_by_ancestor,
        combined_provenance: memo.remove(&target).unwrap_or_default(),
    })
}
```

**Worked 3-Generation Numerical Trace:**
- **Gen 0 (`Nova`):** Own weights = `{Alice: 0.50, DevA: 0.30, DevB: 0.20}`.
- **Gen 1 (`NovaX`):** Fork of `Nova` with `traced_code_share = 0.62`. Own weights = `{Carol: 1.00}`.
  - Inherited from `Nova`: `Alice = 0.50 * 0.62 = 31.0%`, `DevA = 0.30 * 0.62 = 18.6%`, `DevB = 0.20 * 0.62 = 12.4%` (sum = `62.0%` of `NovaX` code).
- **Gen 2 (`NovaX-Pro`):** Fork of `NovaX` with `traced_code_share = 0.50`. Own weights = `{Dave: 1.00}`.
  - `NovaX-Pro` inherits `50%` of `NovaX`'s own layer (`Carol = 50.0%`) and `50% * 62% = 31.0%` of `Nova`'s layer (`Alice = 15.5%`, `DevA = 9.3%`, `DevB = 6.2%`).

---

### 4.2 Offline & Hybrid Verification Algorithm (`nosih verify <bundle.nosihbundle>`)

`nosih verify` enables any auditor, judge, or contributor to independently verify a downloaded `.nosihbundle` archive **completely offline** (Steps 1–7), with an optional `--rpc <url>` flag for live on-chain cross-checking (Step 8) without trusting Nosih's API or indexer.

```rust
pub enum VerifyExitCode {
    Verified = 0,
    IntegrityOrHashMismatch = 1,
    SignatureOrProofFailure = 2,
    RpcCrossCheckMismatch = 3,
    MalformedBundleOrSecurityViolation = 4,
}

pub fn verify_bundle(bundle_path: &Path, rpc_url: Option<&str>) -> VerifyReport {
    // STEP 1: Safe Archive Extraction & Zip-Slip Guard
    // Reject any zip entry containing "..", leading "/", symlinks, or uncompressed size > 2 GiB.
    let workdir = extract_zip_safely(bundle_path)?;

    // STEP 2: Manifest Schema & Per-File SHA-256 Recomputation
    let manifest: BundleManifest = parse_json(&workdir.join("manifest.json"))?;
    assert_eq!(manifest.schema, "nosih.bundle/1");
    let mut file_leaves = Vec::new();
    for entry in manifest.files.iter() { // manifest.files MUST be sorted lexicographically by relative path
        let actual_sha256 = sha256_file(&workdir.join(&entry.path))?;
        if actual_sha256 != entry.sha256 {
            return VerifyReport::fail(VerifyExitCode::IntegrityOrHashMismatch, format!("SHA-256 mismatch: {}", entry.path));
        }
        file_leaves.push(sha256_concat(entry.path.as_bytes(), &actual_sha256));
    }

    // STEP 3: Bundle Root Hash Merkle Verification
    let computed_root = compute_binary_merkle_root(&file_leaves);
    if computed_root != manifest.bundle_root_hash {
        return VerifyReport::fail(VerifyExitCode::IntegrityOrHashMismatch, "bundleRootHash mismatch");
    }

    // STEP 4: Event Log Hash-Chain & Deterministic stateRoot(T) Replay
    let events: Vec<CanonicalEvent> = read_ndjson(&workdir.join("events/events.ndjson"))?;
    let mut prev_hash = [0u8; 32];
    let mut state = GraphState::empty();
    for ev in &events {
        if ev.prev_event_hash != prev_hash {
            return VerifyReport::fail(VerifyExitCode::IntegrityOrHashMismatch, format!("Broken prevEvent chain at {}", ev.event_id));
        }
        let recomputed_hash = sha256_concat(&jcs_without_event_hash(ev), &prev_hash);
        if recomputed_hash != ev.event_hash {
            return VerifyReport::fail(VerifyExitCode::IntegrityOrHashMismatch, format!("Tampered event {}", ev.event_id));
        }
        prev_hash = recomputed_hash;
        state = apply_event(state, ev)?;
    }
    let folded_state_root = compute_state_root(&state);
    if folded_state_root != manifest.expected_state_root {
        return VerifyReport::fail(VerifyExitCode::IntegrityOrHashMismatch, "Folded stateRoot(T) does not match graph/graph.json");
    }

    // STEP 5: Local IPFS CIDv1 Verification
    // For every document in projects/, agreements/, succession/, evidence/ carrying a CIDv1 (multihash sha2-256):
    // Recompute multihash from local file bytes and verify exact CID equivalence.
    verify_all_local_cidv1_digests(&workdir, &events)?;

    // STEP 6: EIP-712 Typed-Data Digest & ECDSA Signer Recovery
    // For every Agreement (Proposal, Acceptance, Amendment, Independence), AttributionCosign, and SuccessionPolicy:
    // Reconstruct domainSeparator(chainId, verifyingContract) + structHash -> digest -> secp256k1 ecrecover -> match named party.
    verify_all_eip712_signatures(&workdir, &state)?;

    // STEP 7: Merkle Proof Verification (Attribution, Fingerprints, Payouts)
    // Recompute double-hashed leaves and verify every proof against the corresponding root in events/transactions.json.
    verify_all_merkle_proofs(&workdir, &state)?;

    // STEP 8: Optional Online Public RPC Cross-Check (--rpc <url>)
    if let Some(url) = rpc_url {
        // Fetch tx receipts for chain/transactions.json directly from independent RPC:
        // Confirm blockNumber, txStatus == 1, emitted log topics/data, and ExportAnchor.anchors[anchorId] == computed_root.
        verify_transactions_and_anchor_on_rpc(&workdir, url, computed_root)?;
    }

    VerifyReport::pass(computed_root, folded_state_root, events.len(), rpc_url.is_some())
}
```

**Canonical Verification Report Output (`--json`):**
```json
{
  "status": "VERIFIED",
  "exitCode": 0,
  "mode": "offline",
  "bundleRootHash": "0x8b4a...c01",
  "stateRoot": "0x3f91...e72",
  "checks": {
    "manifestFilesHashed": { "passed": 48, "failed": 0 },
    "eventHashChain": { "eventsVerified": 147, "intact": true },
    "ipfsCidIntegrity": { "documentsVerified": 19, "failed": 0 },
    "eip712Signatures": { "signaturesRecovered": 11, "mismatches": 0 },
    "merkleProofs": { "attribution": 3, "fingerprints": 2, "payouts": 3, "failed": 0 },
    "onChainRpcCheck": "SKIPPED_OFFLINE"
  }
}
```
