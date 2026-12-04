// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {MockTINR} from "../src/MockTINR.sol";
import {ProjectRegistry} from "../src/ProjectRegistry.sol";
import {AttributionRegistry} from "../src/AttributionRegistry.sol";
import {ReuseClaims} from "../src/ReuseClaims.sol";
import {AgreementManager} from "../src/AgreementManager.sol";
import {RevenueVault} from "../src/RevenueVault.sol";
import {PayoutDistributor} from "../src/PayoutDistributor.sol";
import {SuccessionManager} from "../src/SuccessionManager.sol";
import {ExportAnchor} from "../src/ExportAnchor.sol";

interface Vm {
    function prank(address msgSender) external;
    function startPrank(address msgSender) external;
    function stopPrank() external;
    function warp(uint256 newTimestamp) external;
    function expectRevert() external;
    function expectRevert(bytes4 revertData) external;
    function sign(uint256 privateKey, bytes32 digest)
        external
        pure
        returns (uint8 v, bytes32 r, bytes32 s);
    function addr(uint256 privateKey) external pure returns (address keyAddr);
}

/// @title NosihInvariantsTest
/// @notice Zero-dependency Foundry test suite verifying all 11 core Nosih protocol invariants.
contract NosihInvariantsTest {
    Vm internal constant vm = Vm(address(uint160(uint256(keccak256("hevm cheat code")))));

    MockTINR internal tinr;
    ProjectRegistry internal projectRegistry;
    AttributionRegistry internal attributionRegistry;
    ReuseClaims internal reuseClaims;
    AgreementManager internal agreementManager;
    RevenueVault internal revenueVault;
    PayoutDistributor internal payoutDistributor;
    SuccessionManager internal successionManager;
    ExportAnchor internal exportAnchor;

    address internal parentMaintainer = address(0xA11CE);
    address internal childMaintainer = address(0xB0B);
    address internal subForkMaintainer = address(0xC0DE);
    address internal successor1 = address(0x50CC1);
    address internal successor2 = address(0x50CC2);
    address internal attacker = address(0xBAD);
    address internal payer = address(0xF00D);

    bytes32 internal parentId;
    bytes32 internal childId;
    bytes32 internal subForkId;

    function setUp() public {
        vm.warp(1_700_000_000);

        tinr = new MockTINR();
        projectRegistry = new ProjectRegistry();
        attributionRegistry = new AttributionRegistry(address(projectRegistry));
        reuseClaims = new ReuseClaims(address(projectRegistry));
        agreementManager = new AgreementManager(address(projectRegistry));
        revenueVault = new RevenueVault(
            address(tinr),
            address(projectRegistry),
            address(agreementManager)
        );
        payoutDistributor = new PayoutDistributor(address(tinr));
        successionManager = new SuccessionManager(address(projectRegistry));
        exportAnchor = new ExportAnchor(address(projectRegistry));

        projectRegistry.setSuccessionManager(address(successionManager));
        revenueVault.setPayoutDistributor(address(payoutDistributor));
        payoutDistributor.setAuthorizedVault(address(revenueVault));

        vm.prank(parentMaintainer);
        parentId = projectRegistry.registerProject(
            keccak256("parent-commit-1"),
            keccak256("parent-fp-1"),
            "https://github.com/nosih/parent"
        );

        vm.prank(childMaintainer);
        childId = projectRegistry.registerFork(
            parentId,
            keccak256("child-commit-1"),
            keccak256("child-fp-1"),
            "https://github.com/nosih/child"
        );

        vm.prank(subForkMaintainer);
        subForkId = projectRegistry.registerFork(
            childId,
            keccak256("subfork-commit-1"),
            keccak256("subfork-fp-1"),
            "https://github.com/nosih/subfork"
        );

        tinr.mint(payer, 10_000_000 ether);
        vm.prank(payer);
        tinr.approve(address(revenueVault), type(uint256).max);
    }

    // -------------------------------------------------------------------------
    // Invariant 1: No revenue distribution without an explicitly accepted agreement
    // -------------------------------------------------------------------------
    function test_Invariant1_NoDistributionWithoutAcceptedAgreement() public {
        // 1a. No agreement exists -> revert
        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.payDirect(childId, parentId, 1_000 ether);

        // 1b. Agreement only Proposed (not accepted) -> revert
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 1_000, "ipfs://terms-v1");

        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.reportAttestedRevenue(childId, parentId, 1_000 ether, "ipfs://attest-1");

        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.simulateDemoRevenue(childId, parentId, 1_000 ether);

        // 1c. Agreement Declined -> revert
        vm.prank(childMaintainer);
        agreementManager.decline(childId, parentId);

        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.payDirect(childId, parentId, 1_000 ether);

        // 1d. Child declares Independent -> revert
        vm.prank(childMaintainer);
        agreementManager.declareIndependent(childId, parentId, "ipfs://independent-rationale");

        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.simulateDemoRevenue(childId, parentId, 1_000 ether);
    }

    // -------------------------------------------------------------------------
    // Invariant 2: Exact bps calculation and zero-dust sum (share + remainder == amount)
    // -------------------------------------------------------------------------
    function test_Invariant2_ExactBpsSum() public {
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 333, "ipfs://terms-333bps");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        uint256 amount = 100_001; // Odd wei amount to test integer division remainder
        vm.prank(payer);
        uint256 recordId = revenueVault.simulateDemoRevenue(childId, parentId, amount);

        RevenueVault.RevenueRecord memory rec = revenueVault.getRecord(recordId);
        uint256 expectedShare = (amount * 333) / 10_000;
        uint256 expectedRemainder = amount - expectedShare;

        _assertEq(rec.parentShare, expectedShare, "parentShare mismatch");
        _assertEq(rec.childRemainder, expectedRemainder, "childRemainder mismatch");
        _assertEq(rec.parentShare + rec.childRemainder, amount, "exact sum violated");
        _assertTrue(rec.source == RevenueVault.RevenueSource.Simulated, "expected Simulated tag");

        // Cannot settle before 7-day dispute window
        vm.expectRevert(RevenueVault.DisputeWindowActive.selector);
        revenueVault.settleRevenue(recordId);

        // Settle after 7-day dispute window
        vm.warp(block.timestamp + 7 days + 1);
        revenueVault.settleRevenue(recordId);

        _assertEq(tinr.balanceOf(parentMaintainer), expectedShare, "parent balance mismatch");
        _assertEq(tinr.balanceOf(childMaintainer), expectedRemainder, "child balance mismatch");
    }

    // -------------------------------------------------------------------------
    // Invariant 3: Strict non-inheritance of agreements to sub-forks
    // -------------------------------------------------------------------------
    function test_Invariant3_NoSubForkInheritance() public {
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 1_500, "ipfs://terms-child-parent");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        (bool childActive, uint16 childBps, uint256 childVer) = agreementManager.getActiveAgreement(
            childId,
            parentId
        );
        _assertTrue(childActive, "child->parent should be active");
        _assertEq(uint256(childBps), 1_500, "child->parent bps");
        _assertEq(childVer, 1, "child->parent version");

        // Sub-fork C (forked from child B) must NOT inherit B->A or have an implicit C->B agreement
        (bool subToParentActive, uint16 subToParentBps, ) = agreementManager.getActiveAgreement(
            subForkId,
            parentId
        );
        _assertFalse(subToParentActive, "sub-fork must not inherit ancestor agreement");
        _assertEq(uint256(subToParentBps), 0, "sub-fork bps must be 0");

        (bool subToChildActive, , ) = agreementManager.getActiveAgreement(subForkId, childId);
        _assertFalse(subToChildActive, "sub-fork must not have implicit agreement with child");

        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.payDirect(subForkId, parentId, 500 ether);
    }

    // -------------------------------------------------------------------------
    // Invariant 4: No maintainer claim before challenge window expires
    // -------------------------------------------------------------------------
    function test_Invariant4_NoClaimBeforeChallengeWindow() public {
        address[] memory succs = new address[](1);
        succs[0] = successor1;

        vm.prank(parentMaintainer);
        successionManager.registerPolicy(parentId, succs, 90 days, 14 days, "ipfs://policy-1");

        vm.prank(successor1);
        successionManager.acceptRole(parentId);

        // Cannot flag before inactivity threshold
        vm.warp(block.timestamp + 89 days);
        vm.expectRevert(SuccessionManager.NotInactiveYet.selector);
        successionManager.flagInactive(parentId);

        // Flag after inactivity threshold
        vm.warp(block.timestamp + 1 days);
        successionManager.flagInactive(parentId);

        // Attempt claim during challenge window -> revert
        vm.warp(block.timestamp + 14 days - 1);
        vm.prank(successor1);
        vm.expectRevert(SuccessionManager.ChallengeWindowActive.selector);
        successionManager.claimMaintainer(parentId);

        // After challenge window elapses -> claim succeeds and updates ProjectRegistry
        vm.warp(block.timestamp + 1);
        vm.prank(successor1);
        successionManager.claimMaintainer(parentId);

        _assertEq(projectRegistry.maintainerOf(parentId), successor1, "maintainer not updated");
    }

    // -------------------------------------------------------------------------
    // Invariant 5: Attacker takeover reverts (direct registry call, non-successor, unaccepted role)
    // -------------------------------------------------------------------------
    function test_Invariant5_AttackerTakeoverRevert() public {
        // 5a. Attacker cannot call ProjectRegistry.setMaintainer directly
        vm.prank(attacker);
        vm.expectRevert(ProjectRegistry.OnlySuccessionManager.selector);
        projectRegistry.setMaintainer(parentId, attacker);

        address[] memory succs = new address[](2);
        succs[0] = successor1;
        succs[1] = successor2;

        vm.prank(parentMaintainer);
        successionManager.registerPolicy(parentId, succs, 30 days, 7 days, "ipfs://policy-sec");

        // 5b. Attacker cannot acceptRole
        vm.prank(attacker);
        vm.expectRevert(SuccessionManager.NotDesignatedSuccessor.selector);
        successionManager.acceptRole(parentId);

        // Warp past inactivity + flag + challenge window
        vm.warp(block.timestamp + 30 days);
        successionManager.flagInactive(parentId);
        vm.warp(block.timestamp + 7 days);

        // 5c. Attacker cannot claimMaintainer
        vm.prank(attacker);
        vm.expectRevert(SuccessionManager.NotDesignatedSuccessor.selector);
        successionManager.claimMaintainer(parentId);

        // 5d. Designated successor who never accepted role cannot claimMaintainer
        vm.prank(successor2);
        vm.expectRevert(SuccessionManager.RoleNotAccepted.selector);
        successionManager.claimMaintainer(parentId);

        _assertEq(projectRegistry.maintainerOf(parentId), parentMaintainer, "custody compromised");
    }

    // -------------------------------------------------------------------------
    // Invariant 6: Maintainer ping cancels active succession (+ 60-day vacation cap)
    // -------------------------------------------------------------------------
    function test_Invariant6_MaintainerPingCancelsSuccession() public {
        address[] memory succs = new address[](1);
        succs[0] = successor1;

        vm.prank(parentMaintainer);
        successionManager.registerPolicy(parentId, succs, 30 days, 7 days, "ipfs://policy-ping");

        vm.prank(successor1);
        successionManager.acceptRole(parentId);

        // Vacation cap > 60 days must revert
        vm.prank(parentMaintainer);
        vm.expectRevert(SuccessionManager.VacationTooLong.selector);
        successionManager.setVacation(parentId, 61 days);

        // Valid 60-day vacation extends inactivity anchor
        vm.prank(parentMaintainer);
        successionManager.setVacation(parentId, 60 days);

        // After 60 + 30 days, project can be flagged
        vm.warp(block.timestamp + 90 days);
        successionManager.flagInactive(parentId);

        // Maintainer pings mid-challenge -> cancels succession
        vm.warp(block.timestamp + 3 days);
        vm.prank(parentMaintainer);
        successionManager.ping(parentId);

        // Even after original challenge deadline passes, successor cannot claim
        vm.warp(block.timestamp + 10 days);
        vm.prank(successor1);
        vm.expectRevert(SuccessionManager.SuccessionNotFlagged.selector);
        successionManager.claimMaintainer(parentId);

        _assertEq(projectRegistry.maintainerOf(parentId), parentMaintainer, "maintainer changed");
    }

    // -------------------------------------------------------------------------
    // Invariant 7: Immutable agreement versions across amendments
    // -------------------------------------------------------------------------
    function test_Invariant7_ImmutableAgreementVersions() public {
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 500, "ipfs://terms-v1");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        // Amend to version 2 (800 bps)
        vm.prank(parentMaintainer);
        uint256 v2 = agreementManager.amend(childId, parentId, 800, "ipfs://terms-v2");
        _assertEq(v2, 2, "expected version 2");

        // While v2 is pending, v1 remains active
        (bool activeBefore, uint16 bpsBefore, uint256 verBefore) = agreementManager
            .getActiveAgreement(childId, parentId);
        _assertTrue(activeBefore, "v1 should remain active before v2 acceptance");
        _assertEq(uint256(bpsBefore), 500, "v1 bps");
        _assertEq(verBefore, 1, "v1 version");

        // Child accepts v2
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        // Verify v2 is now active
        (bool activeAfter, uint16 bpsAfter, uint256 verAfter) = agreementManager
            .getActiveAgreement(childId, parentId);
        _assertTrue(activeAfter, "v2 should be active");
        _assertEq(uint256(bpsAfter), 800, "v2 bps");
        _assertEq(verAfter, 2, "v2 version");

        // Verify v1's historical terms are completely immutable
        AgreementManager.AgreementVersion memory histV1 = agreementManager.getAgreementVersion(
            childId,
            parentId,
            1
        );
        _assertEq(uint256(histV1.bps), 500, "v1 bps mutated");
        _assertEq(
            keccak256(bytes(histV1.termsCid)),
            keccak256(bytes("ipfs://terms-v1")),
            "v1 termsCid mutated"
        );
        _assertTrue(
            histV1.state == AgreementManager.AgreementState.Amended,
            "v1 state should be Amended"
        );
    }

    // -------------------------------------------------------------------------
    // Invariant 8: Prospective-only termination (pre-termination revenue still settles)
    // -------------------------------------------------------------------------
    function test_Invariant8_ProspectiveOnlyTermination() public {
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 1_000, "ipfs://terms-prospective");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        // Record revenue while agreement is active
        vm.prank(payer);
        uint256 preTermRecordId = revenueVault.payDirect(childId, parentId, 10_000 ether);

        // Propose an amendment before termination, then terminate
        vm.prank(parentMaintainer);
        agreementManager.amend(childId, parentId, 1_200, "ipfs://terms-pending-amend");

        // Terminate agreement
        vm.prank(childMaintainer);
        agreementManager.terminate(childId, parentId);

        // Pending amendment MUST be cancelled and cannot resurrect the terminated agreement
        vm.prank(childMaintainer);
        vm.expectRevert(AgreementManager.NoPendingProposal.selector);
        agreementManager.accept(childId, parentId);

        // Future revenue after termination MUST revert
        vm.prank(payer);
        vm.expectRevert(RevenueVault.NoAcceptedAgreement.selector);
        revenueVault.payDirect(childId, parentId, 5_000 ether);

        // Pre-termination revenue MUST still settle after 7-day dispute window
        vm.warp(block.timestamp + 7 days + 1);
        revenueVault.settleRevenue(preTermRecordId);

        _assertEq(tinr.balanceOf(parentMaintainer), 1_000 ether, "pre-term parent share missing");
        _assertEq(tinr.balanceOf(childMaintainer), 9_000 ether, "pre-term child remainder missing");
    }

    // -------------------------------------------------------------------------
    // Invariant 9: No double-claim in PayoutDistributor (Merkle + bitmap)
    // -------------------------------------------------------------------------
    function test_Invariant9_NoDoubleClaim() public {
        address alice = address(0x1111);
        address bob = address(0x2222);
        uint256 aliceAmt = 600 ether;
        uint256 bobAmt = 400 ether;

        bytes32 leaf0 = keccak256(abi.encodePacked(uint256(0), alice, aliceAmt));
        bytes32 leaf1 = keccak256(abi.encodePacked(uint256(1), bob, bobAmt));
        bytes32 root = _hashPair(leaf0, leaf1);

        tinr.mint(address(this), 1_000 ether);
        tinr.approve(address(payoutDistributor), 1_000 ether);
        payoutDistributor.loadDistributionRoot(1, root, 1_000 ether);

        bytes32[] memory proof0 = new bytes32[](1);
        proof0[0] = leaf1;

        // First claim succeeds
        payoutDistributor.claim(1, 0, alice, aliceAmt, proof0);
        _assertEq(tinr.balanceOf(alice), aliceAmt, "alice payout mismatch");
        _assertTrue(payoutDistributor.isClaimed(1, 0), "bitmap not marked");

        // Second claim with same index/proof MUST revert
        vm.expectRevert(PayoutDistributor.AlreadyClaimed.selector);
        payoutDistributor.claim(1, 0, alice, aliceAmt, proof0);
    }

    // -------------------------------------------------------------------------
    // Invariant 10: RevenueVault -> PayoutDistributor Merkle settlement & contributor claims
    // -------------------------------------------------------------------------
    function test_Invariant10_RevenueVaultToPayoutDistributorMerkleClaim() public {
        // 10% (1,000 bps) revenue-share agreement between child and parent
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 1_000, "ipfs://terms-10pct-merkle");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        // Simulate INR 10,00,000 gross revenue -> 10% parentShare = INR 1,00,000; childRemainder = INR 9,00,000
        uint256 grossAmount = 1_000_000 ether;
        vm.prank(payer);
        uint256 recordId = revenueVault.simulateDemoRevenue(childId, parentId, grossAmount);

        // Parent contributors: Alice (50k), Dev A (30k), Dev B (20k) => total 100k
        address alice = address(0x1001);
        address devA = address(0x1002);
        address devB = address(0x1003);
        uint256 aliceAmt = 50_000 ether;
        uint256 devAAmt = 30_000 ether;
        uint256 devBAmt = 20_000 ether;

        // Build 3-leaf sorted-pair Merkle tree: root = hashPair(hashPair(leaf0, leaf1), leaf2)
        bytes32 leaf0 = keccak256(abi.encodePacked(uint256(0), alice, aliceAmt));
        bytes32 leaf1 = keccak256(abi.encodePacked(uint256(1), devA, devAAmt));
        bytes32 leaf2 = keccak256(abi.encodePacked(uint256(2), devB, devBAmt));
        bytes32 node01 = _hashPair(leaf0, leaf1);
        bytes32 merkleRoot = _hashPair(node01, leaf2);

        // Settle simulated record directly to PayoutDistributor (no 7-day wait required for Simulated)
        revenueVault.settleToDistributor(recordId, merkleRoot);

        _assertEq(tinr.balanceOf(childMaintainer), 900_000 ether, "child remainder mismatch");
        _assertEq(
            tinr.balanceOf(address(payoutDistributor)),
            100_000 ether,
            "distributor escrow mismatch"
        );

        // Alice claims INR 50,000
        bytes32[] memory proofAlice = new bytes32[](2);
        proofAlice[0] = leaf1;
        proofAlice[1] = leaf2;
        payoutDistributor.claim(recordId, 0, alice, aliceAmt, proofAlice);
        _assertEq(tinr.balanceOf(alice), aliceAmt, "alice balance mismatch");
        _assertEq(payoutDistributor.totalClaimed(recordId), 50_000 ether, "totalClaimed after alice");

        // Dev A claims INR 30,000
        bytes32[] memory proofDevA = new bytes32[](2);
        proofDevA[0] = leaf0;
        proofDevA[1] = leaf2;
        payoutDistributor.claim(recordId, 1, devA, devAAmt, proofDevA);
        _assertEq(tinr.balanceOf(devA), devAAmt, "devA balance mismatch");
        _assertEq(payoutDistributor.totalClaimed(recordId), 80_000 ether, "totalClaimed after devA");

        // Dev B claims INR 20,000
        bytes32[] memory proofDevB = new bytes32[](1);
        proofDevB[0] = node01;
        payoutDistributor.claim(recordId, 2, devB, devBAmt, proofDevB);
        _assertEq(tinr.balanceOf(devB), devBAmt, "devB balance mismatch");
        _assertEq(
            payoutDistributor.totalClaimed(recordId),
            100_000 ether,
            "totalClaimed after devB"
        );
        _assertEq(tinr.balanceOf(address(payoutDistributor)), 0, "distributor should be empty");

        // Double-claim MUST revert with AlreadyClaimed
        vm.expectRevert(PayoutDistributor.AlreadyClaimed.selector);
        payoutDistributor.claim(recordId, 0, alice, aliceAmt, proofAlice);
    }

    // -------------------------------------------------------------------------
    // Invariant 11: Unauthorized caller cannot settleToDistributor with arbitrary Merkle root
    // -------------------------------------------------------------------------
    function test_Invariant11_UnauthorizedSettleToDistributorReverts() public {
        vm.prank(parentMaintainer);
        agreementManager.propose(childId, parentId, 1_000, "ipfs://terms-10pct-auth");
        vm.prank(childMaintainer);
        agreementManager.accept(childId, parentId);

        vm.prank(payer);
        uint256 recordId = revenueVault.simulateDemoRevenue(childId, parentId, 100_000 ether);

        bytes32 maliciousRoot = keccak256(abi.encodePacked(uint256(0), attacker, uint256(10_000 ether)));

        // Unauthorized attacker MUST revert with UnauthorizedSettler
        vm.prank(attacker);
        vm.expectRevert(RevenueVault.UnauthorizedSettler.selector);
        revenueVault.settleToDistributor(recordId, maliciousRoot);

        // Payer (r.reporter) MUST also revert with UnauthorizedSettler (closes payer self-drain)
        vm.prank(payer);
        vm.expectRevert(RevenueVault.UnauthorizedSettler.selector);
        revenueVault.settleToDistributor(recordId, maliciousRoot);

        // Record remains Pending and authorized parentMaintainer can still settle legitimately
        RevenueVault.RevenueRecord memory rec = revenueVault.getRecord(recordId);
        _assertTrue(rec.status == RevenueVault.RecordStatus.Pending, "record should remain Pending");

        bytes32 validRoot = keccak256(abi.encodePacked(uint256(0), parentMaintainer, uint256(10_000 ether)));
        vm.prank(parentMaintainer);
        revenueVault.settleToDistributor(recordId, validRoot);

        rec = revenueVault.getRecord(recordId);
        _assertTrue(rec.status == RevenueVault.RecordStatus.Settled, "record should be Settled");
    }

    // -------------------------------------------------------------------------
    // Additional coverage: AttributionRegistry EIP-712 cosign, ReuseClaims 14d window, ExportAnchor
    // -------------------------------------------------------------------------
    function test_AttributionCosignAndReuseClaimsAndExportAnchor() public {
        // AttributionRegistry snapshot + EIP-712 cosign
        vm.prank(parentMaintainer);
        uint256 ver = attributionRegistry.publishSnapshot(
            parentId,
            keccak256("attr-root-v1"),
            "ipfs://attr-v1"
        );
        _assertEq(ver, 1, "snapshot version");

        uint256 contribPk = 0xBEEF;
        address contrib = vm.addr(contribPk);
        bytes32 lineHash = keccak256("src/core.sol:L1-L50");
        bytes32 digest = attributionRegistry.getCosignDigest(parentId, ver, lineHash);
        (uint8 v, bytes32 r, bytes32 s) = vm.sign(contribPk, digest);
        bytes memory sig = abi.encodePacked(r, s, v);

        address recovered = attributionRegistry.cosign(parentId, ver, lineHash, sig);
        _assertEq(recovered, contrib, "cosign signer mismatch");
        _assertTrue(
            attributionRegistry.hasCosigned(parentId, ver, lineHash, contrib),
            "cosign not recorded"
        );

        // ReuseClaims 14-day reply window
        vm.prank(parentMaintainer);
        uint256 claimId = reuseClaims.submitClaim(
            parentId,
            keccak256("github.com/acme/candidate"),
            "ipfs://evidence-1",
            2
        );
        _assertTrue(reuseClaims.isReplyWindowOpen(claimId), "reply window should be open");

        vm.warp(block.timestamp + 14 days + 1);
        vm.prank(childMaintainer);
        vm.expectRevert(ReuseClaims.ReplyWindowExpired.selector);
        reuseClaims.dispute(claimId, "ipfs://late-counter");

        // ExportAnchor
        uint256 exportIdx = exportAnchor.anchor(
            parentId,
            keccak256("export-bundle-root"),
            "full-audit-2026"
        );
        _assertEq(exportIdx, 0, "export index");
        _assertEq(exportAnchor.getExportCount(parentId), 1, "export count");
    }

    // -------------------------------------------------------------------------
    // Minimal inline assertions & helpers (zero external forge-std dependency)
    // -------------------------------------------------------------------------
    function _hashPair(bytes32 a, bytes32 b) internal pure returns (bytes32) {
        return a < b ? keccak256(abi.encodePacked(a, b)) : keccak256(abi.encodePacked(b, a));
    }

    function _assertTrue(bool condition, string memory err) internal pure {
        if (!condition) revert(err);
    }

    function _assertFalse(bool condition, string memory err) internal pure {
        if (condition) revert(err);
    }

    function _assertEq(uint256 a, uint256 b, string memory err) internal pure {
        if (a != b) revert(err);
    }

    function _assertEq(address a, address b, string memory err) internal pure {
        if (a != b) revert(err);
    }

    function _assertEq(bytes32 a, bytes32 b, string memory err) internal pure {
        if (a != b) revert(err);
    }
}
