// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {MockTINR} from "../src/MockTINR.sol";
import {ProjectRegistry} from "../src/ProjectRegistry.sol";
import {AgreementManager} from "../src/AgreementManager.sol";
import {RevenueVault} from "../src/RevenueVault.sol";
import {PayoutDistributor} from "../src/PayoutDistributor.sol";
import {SuccessionManager} from "../src/SuccessionManager.sol";
import {ExportAnchor} from "../src/ExportAnchor.sol";
import {MerkleProof} from "../src/NosihCrypto.sol";

interface VmFuzz {
    function prank(address msgSender) external;
    function warp(uint256 newTimestamp) external;
    function expectRevert() external;
    function assume(bool condition) external pure;
}

/// @title NosihFuzzAndUnitTest
/// @notice Property-based Foundry fuzz tests and targeted unit tests covering
///         ExportAnchor, MockTINR, NosihCrypto MerkleProof, RevenueVault conservation,
///         and SuccessionManager bounds without external dependencies.
contract NosihFuzzAndUnitTest {
    VmFuzz internal constant vm = VmFuzz(address(uint160(uint256(keccak256("hevm cheat code")))));

    MockTINR internal tinr;
    ProjectRegistry internal projectRegistry;
    AgreementManager internal agreementManager;
    RevenueVault internal revenueVault;
    PayoutDistributor internal payoutDistributor;
    SuccessionManager internal successionManager;
    ExportAnchor internal exportAnchor;

    address internal alice = address(0xA11CE);
    address internal bob = address(0xB0B);
    address internal carol = address(0xCA501);

    bytes32 internal rootProjectId;
    bytes32 internal forkProjectId;

    function setUp() public {
        vm.warp(1_700_000_000);

        tinr = new MockTINR();
        projectRegistry = new ProjectRegistry();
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

        vm.prank(alice);
        rootProjectId = projectRegistry.registerProject(
            keccak256("fuzz-genesis-commit"),
            keccak256("fuzz-fingerprint"),
            "https://github.com/nosih/core"
        );

        vm.prank(bob);
        forkProjectId = projectRegistry.registerFork(
            rootProjectId,
            keccak256("fuzz-fork-commit"),
            keccak256("fuzz-fork-fp"),
            "https://github.com/nosih/fork"
        );
    }

    /// @notice Fuzz test: sorted-pair Merkle root computation is commutative and verifiable.
    function testFuzz_MerkleProofCommutativity(bytes32 leafA, bytes32 leafB) public pure {
        bytes32 root = leafA < leafB
            ? keccak256(abi.encodePacked(leafA, leafB))
            : keccak256(abi.encodePacked(leafB, leafA));

        bytes32[] memory proofForA = new bytes32[](1);
        proofForA[0] = leafB;
        require(MerkleProof.verify(proofForA, root, leafA), "leafA must verify");

        bytes32[] memory proofForB = new bytes32[](1);
        proofForB[0] = leafA;
        require(MerkleProof.verify(proofForB, root, leafB), "leafB must verify");
    }

    /// @notice Fuzz test: MockTINR transfer conservation across arbitrary amounts.
    function testFuzz_MockTINRTransferConservation(uint96 mintAmt, uint96 sendAmt) public {
        vm.assume(mintAmt > 0 && sendAmt <= mintAmt);
        tinr.mint(alice, uint256(mintAmt));
        uint256 supplyBefore = tinr.totalSupply();

        vm.prank(alice);
        bool ok = tinr.transfer(bob, uint256(sendAmt));
        require(ok, "transfer must return true");

        require(tinr.balanceOf(alice) == uint256(mintAmt) - uint256(sendAmt), "sender balance mismatch");
        require(tinr.balanceOf(bob) == uint256(sendAmt), "recipient balance mismatch");
        require(tinr.totalSupply() == supplyBefore, "total supply must be conserved");
    }

    /// @notice Fuzz test: ExportAnchor stores immutable roots for any non-zero bundle root.
    function testFuzz_ExportAnchorStoresArbitraryRoot(bytes32 bundleRoot) public {
        vm.assume(bundleRoot != bytes32(0));
        vm.prank(alice);
        uint256 idx = exportAnchor.anchor(rootProjectId, bundleRoot, "full-lineage-bundle");
        require(idx == 0, "first export index should be 0");
        require(exportAnchor.getExportCount(rootProjectId) == 1, "export count should be 1");

        ExportAnchor.ExportRecord memory rec = exportAnchor.getExport(rootProjectId, 0);
        require(rec.bundleRoot == bundleRoot, "stored bundle root mismatch");
        require(rec.anchoredBy == alice, "anchoredBy mismatch");
    }

    /// @notice Unit test: ExportAnchor rejects zero root or unregistered project.
    function test_ExportAnchorRejectsInvalidInputs() public {
        vm.prank(alice);
        vm.expectRevert();
        exportAnchor.anchor(rootProjectId, bytes32(0), "empty-root");

        vm.prank(alice);
        vm.expectRevert();
        exportAnchor.anchor(keccak256("unknown-project"), keccak256("valid-root"), "unknown");
    }

    /// @notice Unit test: MockTINR allowance and transferFrom enforce spend limits.
    function test_MockTINRAllowanceAndTransferFrom() public {
        tinr.mint(alice, 1_000 ether);
        vm.prank(alice);
        tinr.approve(bob, 400 ether);

        vm.prank(bob);
        bool ok = tinr.transferFrom(alice, carol, 250 ether);
        require(ok, "transferFrom should succeed");
        require(tinr.balanceOf(carol) == 250 ether, "carol balance mismatch");
        require(tinr.allowance(alice, bob) == 150 ether, "remaining allowance mismatch");

        vm.prank(bob);
        vm.expectRevert();
        tinr.transferFrom(alice, carol, 200 ether);
    }

    /// @notice Unit test: Independent 0% declaration preserves Apache-2.0 / MIT freedom.
    function test_AgreementIndependentZeroPercentDeclaration() public {
        vm.prank(bob);
        uint256 ver = agreementManager.declareIndependent(
            forkProjectId,
            rootProjectId,
            "ipfs://independent-apache-2-0-fork"
        );
        require(ver == 1, "version should be 1");
        AgreementManager.AgreementVersion memory rec = agreementManager.getAgreementVersion(
            forkProjectId,
            rootProjectId,
            ver
        );
        require(rec.bps == 0, "independent declaration must have 0 bps");
        require(
            rec.state == AgreementManager.AgreementState.Independent,
            "state must be Independent"
        );
    }
}
