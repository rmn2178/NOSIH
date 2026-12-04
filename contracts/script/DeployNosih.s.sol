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
    function startBroadcast() external;
    function stopBroadcast() external;
}

/// @title DeployNosih
/// @notice Zero-dependency Foundry deployment script for all 9 Nosih contracts.
///         Wires ProjectRegistry.setSuccessionManager, RevenueVault.setPayoutDistributor,
///         and PayoutDistributor.setAuthorizedVault, then prints a ready-to-paste .env block.
contract DeployNosih {
    bool public constant IS_SCRIPT = true;

    Vm internal constant vm = Vm(address(uint160(uint256(keccak256("hevm cheat code")))));
    address internal constant CONSOLE_ADDRESS = 0x000000000000000000636F6e736F6c652e6c6f67;

    struct DeployedAddresses {
        address mockTINR;
        address projectRegistry;
        address attributionRegistry;
        address reuseClaims;
        address agreementManager;
        address revenueVault;
        address payoutDistributor;
        address successionManager;
        address exportAnchor;
    }

    function run() external returns (DeployedAddresses memory deployed) {
        vm.startBroadcast();

        MockTINR tinr = new MockTINR();
        ProjectRegistry projectRegistry = new ProjectRegistry();
        AttributionRegistry attributionRegistry = new AttributionRegistry(address(projectRegistry));
        ReuseClaims reuseClaims = new ReuseClaims(address(projectRegistry));
        AgreementManager agreementManager = new AgreementManager(address(projectRegistry));
        RevenueVault revenueVault = new RevenueVault(
            address(tinr),
            address(projectRegistry),
            address(agreementManager)
        );
        PayoutDistributor payoutDistributor = new PayoutDistributor(address(tinr));
        SuccessionManager successionManager = new SuccessionManager(address(projectRegistry));
        ExportAnchor exportAnchor = new ExportAnchor(address(projectRegistry));

        projectRegistry.setSuccessionManager(address(successionManager));
        revenueVault.setPayoutDistributor(address(payoutDistributor));
        payoutDistributor.setAuthorizedVault(address(revenueVault));

        vm.stopBroadcast();

        deployed = DeployedAddresses({
            mockTINR: address(tinr),
            projectRegistry: address(projectRegistry),
            attributionRegistry: address(attributionRegistry),
            reuseClaims: address(reuseClaims),
            agreementManager: address(agreementManager),
            revenueVault: address(revenueVault),
            payoutDistributor: address(payoutDistributor),
            successionManager: address(successionManager),
            exportAnchor: address(exportAnchor)
        });

        _log("# --- Nosih Deployed Contract Addresses (.env) ---");
        _logEnv("CONTRACT_PROJECT_REGISTRY", deployed.projectRegistry);
        _logEnv("CONTRACT_ATTRIBUTION_REGISTRY", deployed.attributionRegistry);
        _logEnv("CONTRACT_REUSE_CLAIMS", deployed.reuseClaims);
        _logEnv("CONTRACT_AGREEMENT_MANAGER", deployed.agreementManager);
        _logEnv("CONTRACT_REVENUE_VAULT", deployed.revenueVault);
        _logEnv("CONTRACT_PAYOUT_DISTRIBUTOR", deployed.payoutDistributor);
        _logEnv("CONTRACT_SUCCESSION_MANAGER", deployed.successionManager);
        _logEnv("CONTRACT_EXPORT_ANCHOR", deployed.exportAnchor);
        _logEnv("CONTRACT_MOCK_TINR", deployed.mockTINR);
    }

    function _logEnv(string memory key, address addr) internal view {
        _log(string.concat(key, "=", _toHexString(addr)));
    }

    function _log(string memory message) internal view {
        (bool ok, ) = CONSOLE_ADDRESS.staticcall(abi.encodeWithSignature("log(string)", message));
        if (!ok) {}
    }

    function _toHexString(address addr) internal pure returns (string memory) {
        bytes16 hexSymbols = "0123456789abcdef";
        uint160 value = uint160(addr);
        bytes memory buffer = new bytes(42);
        buffer[0] = "0";
        buffer[1] = "x";
        for (uint256 i = 41; i > 1; --i) {
            buffer[i] = hexSymbols[value & 0xf];
            value >>= 4;
        }
        return string(buffer);
    }
}
