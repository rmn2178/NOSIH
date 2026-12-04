// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ProjectRegistry} from "./ProjectRegistry.sol";

/// @title ExportAnchor
/// @notice Anchors deterministic compliance/audit export bundle roots on-chain.
contract ExportAnchor {
    struct ExportRecord {
        bytes32 projectId;
        bytes32 bundleRoot;
        string scope;
        address anchoredBy;
        uint64 anchoredAt;
    }

    ProjectRegistry public immutable projectRegistry;
    mapping(bytes32 => ExportRecord[]) private _exports;

    event ExportGenerated(
        bytes32 indexed projectId,
        uint256 indexed exportIndex,
        bytes32 bundleRoot,
        string scope,
        address indexed anchoredBy,
        uint64 anchoredAt
    );

    error InvalidInput();
    error ProjectNotFound();

    constructor(address _projectRegistry) {
        if (_projectRegistry == address(0)) revert InvalidInput();
        projectRegistry = ProjectRegistry(_projectRegistry);
    }

    /// @notice Anchors an export bundle Merkle/content root for a registered project.
    function anchor(
        bytes32 projectId,
        bytes32 bundleRoot,
        string calldata scope
    ) external returns (uint256 exportIndex) {
        if (!projectRegistry.projectExists(projectId)) revert ProjectNotFound();
        if (bundleRoot == bytes32(0) || bytes(scope).length == 0) revert InvalidInput();

        exportIndex = _exports[projectId].length;
        uint64 nowTs = uint64(block.timestamp);

        _exports[projectId].push(
            ExportRecord({
                projectId: projectId,
                bundleRoot: bundleRoot,
                scope: scope,
                anchoredBy: msg.sender,
                anchoredAt: nowTs
            })
        );

        emit ExportGenerated(projectId, exportIndex, bundleRoot, scope, msg.sender, nowTs);
    }

    function getExportCount(bytes32 projectId) external view returns (uint256) {
        return _exports[projectId].length;
    }

    function getExport(
        bytes32 projectId,
        uint256 index
    ) external view returns (ExportRecord memory) {
        return _exports[projectId][index];
    }
}
