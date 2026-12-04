// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ECDSA, EIP712} from "./NosihCrypto.sol";
import {ProjectRegistry} from "./ProjectRegistry.sol";

/// @title AttributionRegistry
/// @notice Immutable versioned attribution snapshots with EIP-712 contributor cosigning and contestations.
contract AttributionRegistry {
    struct AttributionSnapshot {
        uint256 version;
        bytes32 merkleRoot;
        string cid;
        address publisher;
        uint64 publishedAt;
    }

    struct Contestation {
        address challenger;
        string evidenceCid;
        uint64 contestedAt;
    }

    bytes32 public constant COSIGN_TYPEHASH =
        keccak256("CosignAttribution(bytes32 projectId,uint256 version,bytes32 lineHash)");

    ProjectRegistry public immutable projectRegistry;

    /// @dev Append-only snapshot history per projectId (version `v` stored at index `v - 1`).
    mapping(bytes32 => AttributionSnapshot[]) private _snapshots;
    mapping(bytes32 => mapping(uint256 => mapping(bytes32 => mapping(address => bool))))
        public hasCosigned;
    mapping(bytes32 => mapping(uint256 => mapping(bytes32 => uint256))) public cosignCount;
    mapping(bytes32 => mapping(uint256 => Contestation[])) private _contestations;

    event SnapshotPublished(
        bytes32 indexed projectId,
        uint256 indexed version,
        bytes32 merkleRoot,
        string cid,
        address indexed publisher
    );
    event AttributionCosigned(
        bytes32 indexed projectId,
        uint256 indexed version,
        bytes32 indexed lineHash,
        address signer
    );
    event AttributionContested(
        bytes32 indexed projectId,
        uint256 indexed version,
        address indexed challenger,
        string evidenceCid
    );

    error OnlyMaintainer();
    error InvalidInput();
    error InvalidVersion();
    error AlreadyCosigned();

    constructor(address _projectRegistry) {
        if (_projectRegistry == address(0)) revert InvalidInput();
        projectRegistry = ProjectRegistry(_projectRegistry);
    }

    function domainSeparator() public view returns (bytes32) {
        return EIP712.buildDomainSeparator("NosihAttributionRegistry", "1", address(this));
    }

    function getCosignDigest(
        bytes32 projectId,
        uint256 version,
        bytes32 lineHash
    ) public view returns (bytes32) {
        bytes32 structHash = keccak256(abi.encode(COSIGN_TYPEHASH, projectId, version, lineHash));
        return EIP712.toTypedDataHash(domainSeparator(), structHash);
    }

    /// @notice Publishes a new immutable attribution snapshot version for a project.
    function publishSnapshot(
        bytes32 projectId,
        bytes32 merkleRoot,
        string calldata cid
    ) external returns (uint256 version) {
        if (projectRegistry.maintainerOf(projectId) != msg.sender) revert OnlyMaintainer();
        if (merkleRoot == bytes32(0) || bytes(cid).length == 0) revert InvalidInput();

        version = _snapshots[projectId].length + 1;
        _snapshots[projectId].push(
            AttributionSnapshot({
                version: version,
                merkleRoot: merkleRoot,
                cid: cid,
                publisher: msg.sender,
                publishedAt: uint64(block.timestamp)
            })
        );

        emit SnapshotPublished(projectId, version, merkleRoot, cid, msg.sender);
    }

    /// @notice Records an EIP-712 contributor cosignature on a specific attribution line.
    function cosign(
        bytes32 projectId,
        uint256 version,
        bytes32 lineHash,
        bytes calldata sig
    ) external returns (address signer) {
        if (version == 0 || version > _snapshots[projectId].length) revert InvalidVersion();
        if (lineHash == bytes32(0)) revert InvalidInput();

        bytes32 digest = getCosignDigest(projectId, version, lineHash);
        signer = ECDSA.recover(digest, sig);

        if (hasCosigned[projectId][version][lineHash][signer]) revert AlreadyCosigned();
        hasCosigned[projectId][version][lineHash][signer] = true;
        unchecked {
            ++cosignCount[projectId][version][lineHash];
        }

        emit AttributionCosigned(projectId, version, lineHash, signer);
    }

    /// @notice Contests a specific immutable attribution snapshot version with off-chain evidence.
    function contestAttribution(
        bytes32 projectId,
        uint256 version,
        string calldata evidenceCid
    ) external {
        if (version == 0 || version > _snapshots[projectId].length) revert InvalidVersion();
        if (bytes(evidenceCid).length == 0) revert InvalidInput();

        _contestations[projectId][version].push(
            Contestation({
                challenger: msg.sender,
                evidenceCid: evidenceCid,
                contestedAt: uint64(block.timestamp)
            })
        );

        emit AttributionContested(projectId, version, msg.sender, evidenceCid);
    }

    function getLatestVersion(bytes32 projectId) external view returns (uint256) {
        return _snapshots[projectId].length;
    }

    function getSnapshot(
        bytes32 projectId,
        uint256 version
    ) external view returns (AttributionSnapshot memory) {
        if (version == 0 || version > _snapshots[projectId].length) revert InvalidVersion();
        return _snapshots[projectId][version - 1];
    }

    function getContestationCount(
        bytes32 projectId,
        uint256 version
    ) external view returns (uint256) {
        return _contestations[projectId][version].length;
    }

    function getContestation(
        bytes32 projectId,
        uint256 version,
        uint256 index
    ) external view returns (Contestation memory) {
        return _contestations[projectId][version][index];
    }
}
