// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

/// @title ProjectRegistry
/// @notice Deterministic registry for open-source projects, forks, release anchors, and maintainer custody.
contract ProjectRegistry {
    struct Project {
        bytes32 projectId;
        address maintainer;
        bytes32 parentId;
        bytes32 genesisCommitSha;
        bytes32 genesisFingerprintRoot;
        string repoUri;
        uint64 createdAt;
        bool exists;
    }

    struct Release {
        bytes32 commitSha;
        bytes32 fingerprintRoot;
        string tag;
        string metadataCid;
        uint64 anchoredAt;
        address anchoredBy;
    }

    address public immutable deployer;
    address public successionManager;

    mapping(address => uint256) public nonces;
    mapping(bytes32 => Project) private _projects;
    mapping(bytes32 => Release[]) private _releases;

    event ProjectRegistered(
        bytes32 indexed projectId,
        address indexed maintainer,
        bytes32 genesisCommitSha,
        bytes32 genesisFingerprintRoot,
        string repoUri
    );
    event ForkRegistered(
        bytes32 indexed projectId,
        bytes32 indexed parentId,
        address indexed maintainer,
        bytes32 genesisCommitSha,
        bytes32 genesisFingerprintRoot,
        string repoUri
    );
    event ReleaseAnchored(
        bytes32 indexed projectId,
        uint256 indexed releaseIndex,
        bytes32 commitSha,
        bytes32 fingerprintRoot,
        string tag,
        string metadataCid
    );
    event MaintainerChanged(
        bytes32 indexed projectId,
        address indexed previousMaintainer,
        address indexed newMaintainer
    );
    event SuccessionManagerSet(address indexed previousManager, address indexed newManager);

    error OnlyDeployer();
    error OnlySuccessionManager();
    error OnlyMaintainer();
    error ZeroAddress();
    error InvalidInput();
    error ProjectAlreadyExists();
    error ProjectNotFound();
    error ParentProjectNotFound();

    constructor() {
        deployer = msg.sender;
    }

    /// @notice Wires the SuccessionManager contract authorized to transfer maintainer custody.
    function setSuccessionManager(address _successionManager) external {
        if (msg.sender != deployer) revert OnlyDeployer();
        if (_successionManager == address(0)) revert ZeroAddress();
        address prev = successionManager;
        successionManager = _successionManager;
        emit SuccessionManagerSet(prev, _successionManager);
    }

    /// @notice Registers a root project with a deterministic projectId.
    function registerProject(
        bytes32 genesisCommitSha,
        bytes32 genesisFingerprintRoot,
        string calldata repoUri
    ) external returns (bytes32 projectId) {
        if (genesisCommitSha == bytes32(0) || genesisFingerprintRoot == bytes32(0)) {
            revert InvalidInput();
        }
        uint256 nonce = nonces[msg.sender]++;
        projectId = keccak256(
            abi.encodePacked(msg.sender, genesisCommitSha, genesisFingerprintRoot, nonce)
        );
        if (_projects[projectId].exists) revert ProjectAlreadyExists();

        _projects[projectId] = Project({
            projectId: projectId,
            maintainer: msg.sender,
            parentId: bytes32(0),
            genesisCommitSha: genesisCommitSha,
            genesisFingerprintRoot: genesisFingerprintRoot,
            repoUri: repoUri,
            createdAt: uint64(block.timestamp),
            exists: true
        });

        emit ProjectRegistered(
            projectId,
            msg.sender,
            genesisCommitSha,
            genesisFingerprintRoot,
            repoUri
        );
    }

    /// @notice Registers a fork linked to an existing parent projectId.
    function registerFork(
        bytes32 parentId,
        bytes32 genesisCommitSha,
        bytes32 genesisFingerprintRoot,
        string calldata repoUri
    ) external returns (bytes32 projectId) {
        if (!_projects[parentId].exists) revert ParentProjectNotFound();
        if (genesisCommitSha == bytes32(0) || genesisFingerprintRoot == bytes32(0)) {
            revert InvalidInput();
        }
        uint256 nonce = nonces[msg.sender]++;
        projectId = keccak256(
            abi.encodePacked(msg.sender, genesisCommitSha, genesisFingerprintRoot, nonce)
        );
        if (_projects[projectId].exists) revert ProjectAlreadyExists();

        _projects[projectId] = Project({
            projectId: projectId,
            maintainer: msg.sender,
            parentId: parentId,
            genesisCommitSha: genesisCommitSha,
            genesisFingerprintRoot: genesisFingerprintRoot,
            repoUri: repoUri,
            createdAt: uint64(block.timestamp),
            exists: true
        });

        emit ForkRegistered(
            projectId,
            parentId,
            msg.sender,
            genesisCommitSha,
            genesisFingerprintRoot,
            repoUri
        );
    }

    /// @notice Anchors an immutable release fingerprint for a project.
    function anchorRelease(
        bytes32 projectId,
        bytes32 commitSha,
        bytes32 fingerprintRoot,
        string calldata tag,
        string calldata metadataCid
    ) external returns (uint256 releaseIndex) {
        Project storage p = _projects[projectId];
        if (!p.exists) revert ProjectNotFound();
        if (p.maintainer != msg.sender) revert OnlyMaintainer();
        if (commitSha == bytes32(0) || fingerprintRoot == bytes32(0)) revert InvalidInput();

        releaseIndex = _releases[projectId].length;
        _releases[projectId].push(
            Release({
                commitSha: commitSha,
                fingerprintRoot: fingerprintRoot,
                tag: tag,
                metadataCid: metadataCid,
                anchoredAt: uint64(block.timestamp),
                anchoredBy: msg.sender
            })
        );

        emit ReleaseAnchored(
            projectId,
            releaseIndex,
            commitSha,
            fingerprintRoot,
            tag,
            metadataCid
        );
    }

    /// @notice Transfers project maintainer custody. Restricted exclusively to SuccessionManager.
    function setMaintainer(bytes32 projectId, address newMaintainer) external {
        if (msg.sender != successionManager) revert OnlySuccessionManager();
        if (newMaintainer == address(0)) revert ZeroAddress();
        Project storage p = _projects[projectId];
        if (!p.exists) revert ProjectNotFound();

        address previousMaintainer = p.maintainer;
        p.maintainer = newMaintainer;
        emit MaintainerChanged(projectId, previousMaintainer, newMaintainer);
    }

    function getProject(bytes32 projectId) external view returns (Project memory) {
        if (!_projects[projectId].exists) revert ProjectNotFound();
        return _projects[projectId];
    }

    function projectExists(bytes32 projectId) external view returns (bool) {
        return _projects[projectId].exists;
    }

    function maintainerOf(bytes32 projectId) external view returns (address) {
        if (!_projects[projectId].exists) revert ProjectNotFound();
        return _projects[projectId].maintainer;
    }

    function parentOf(bytes32 projectId) external view returns (bytes32) {
        if (!_projects[projectId].exists) revert ProjectNotFound();
        return _projects[projectId].parentId;
    }

    function getReleaseCount(bytes32 projectId) external view returns (uint256) {
        return _releases[projectId].length;
    }

    function getRelease(bytes32 projectId, uint256 index) external view returns (Release memory) {
        return _releases[projectId][index];
    }
}
