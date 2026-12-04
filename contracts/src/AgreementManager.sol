// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ProjectRegistry} from "./ProjectRegistry.sol";

/// @title AgreementManager
/// @notice Voluntary revenue-sharing state machine with immutable version history,
///         prospective-only termination, and strict non-inheritance to sub-forks.
contract AgreementManager {
    uint16 public constant MAX_BPS = 10_000;

    enum AgreementState {
        None,
        Proposed,
        Accepted,
        Declined,
        Independent,
        Amended,
        Terminated
    }

    struct AgreementVersion {
        uint256 version;
        bytes32 childId;
        bytes32 parentId;
        uint16 bps;
        string termsCid;
        AgreementState state;
        address proposedBy;
        uint64 createdAt;
        uint64 acceptedAt;
        uint64 terminatedAt;
    }

    ProjectRegistry public immutable projectRegistry;

    /// @dev Strictly keyed by keccak256(abi.encodePacked(childId, parentId)) — never inherited by sub-forks.
    mapping(bytes32 => AgreementVersion[]) private _versions;
    /// @dev Currently active (Accepted) 1-indexed version for a pair, or 0 if none active.
    mapping(bytes32 => uint256) public activeVersion;

    event AgreementProposed(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed version,
        uint16 bps,
        string termsCid,
        address proposedBy
    );
    event AgreementAccepted(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed version,
        uint16 bps,
        address acceptedBy
    );
    event AgreementDeclined(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed version,
        address declinedBy
    );
    event IndependenceDeclared(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed version,
        string rationaleCid,
        address declaredBy
    );
    event AgreementAmended(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed previousVersion,
        uint256 newVersion,
        uint16 newBps,
        string newTermsCid
    );
    event AgreementTerminated(
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 indexed version,
        uint64 terminatedAt,
        address terminatedBy
    );

    error InvalidInput();
    error InvalidBps();
    error ProjectNotFound();
    error OnlyChildMaintainer();
    error OnlyPartyMaintainer();
    error ProposalAlreadyPending();
    error AgreementAlreadyActive();
    error NoPendingProposal();
    error NoActiveAgreement();
    error InvalidVersion();

    constructor(address _projectRegistry) {
        if (_projectRegistry == address(0)) revert InvalidInput();
        projectRegistry = ProjectRegistry(_projectRegistry);
    }

    function pairKey(bytes32 childId, bytes32 parentId) public pure returns (bytes32) {
        return keccak256(abi.encodePacked(childId, parentId));
    }

    /// @notice Proposes a new voluntary revenue-sharing agreement between childId and parentId.
    function propose(
        bytes32 childId,
        bytes32 parentId,
        uint16 bps,
        string calldata termsCid
    ) external returns (uint256 version) {
        if (childId == parentId || bytes(termsCid).length == 0) revert InvalidInput();
        if (bps == 0 || bps > MAX_BPS) revert InvalidBps();
        if (!projectRegistry.projectExists(childId) || !projectRegistry.projectExists(parentId)) {
            revert ProjectNotFound();
        }

        address childMaintainer = projectRegistry.maintainerOf(childId);
        address parentMaintainer = projectRegistry.maintainerOf(parentId);
        if (msg.sender != childMaintainer && msg.sender != parentMaintainer) {
            revert OnlyPartyMaintainer();
        }

        bytes32 key = pairKey(childId, parentId);
        if (activeVersion[key] != 0) revert AgreementAlreadyActive();

        AgreementVersion[] storage history = _versions[key];
        if (history.length > 0 && history[history.length - 1].state == AgreementState.Proposed) {
            revert ProposalAlreadyPending();
        }

        version = history.length + 1;
        history.push(
            AgreementVersion({
                version: version,
                childId: childId,
                parentId: parentId,
                bps: bps,
                termsCid: termsCid,
                state: AgreementState.Proposed,
                proposedBy: msg.sender,
                createdAt: uint64(block.timestamp),
                acceptedAt: 0,
                terminatedAt: 0
            })
        );

        emit AgreementProposed(childId, parentId, version, bps, termsCid, msg.sender);
    }

    /// @notice Accepts the latest proposed agreement (initial or amendment). Must be called by child operator.
    function accept(bytes32 childId, bytes32 parentId) external returns (uint256 version) {
        if (!projectRegistry.projectExists(childId)) revert ProjectNotFound();
        if (msg.sender != projectRegistry.maintainerOf(childId)) revert OnlyChildMaintainer();

        bytes32 key = pairKey(childId, parentId);
        AgreementVersion[] storage history = _versions[key];
        if (history.length == 0) revert NoPendingProposal();

        AgreementVersion storage latest = history[history.length - 1];
        if (latest.state != AgreementState.Proposed) revert NoPendingProposal();

        // If superseding an active agreement via amendment, mark prior version Amended without mutating its terms.
        uint256 prevActive = activeVersion[key];
        if (prevActive != 0) {
            history[prevActive - 1].state = AgreementState.Amended;
        }

        latest.state = AgreementState.Accepted;
        latest.acceptedAt = uint64(block.timestamp);
        activeVersion[key] = latest.version;
        version = latest.version;

        emit AgreementAccepted(childId, parentId, version, latest.bps, msg.sender);
    }

    /// @notice Declines the latest pending proposal. Must be called by child operator.
    function decline(bytes32 childId, bytes32 parentId) external {
        if (!projectRegistry.projectExists(childId)) revert ProjectNotFound();
        if (msg.sender != projectRegistry.maintainerOf(childId)) revert OnlyChildMaintainer();

        bytes32 key = pairKey(childId, parentId);
        AgreementVersion[] storage history = _versions[key];
        if (history.length == 0) revert NoPendingProposal();

        AgreementVersion storage latest = history[history.length - 1];
        if (latest.state != AgreementState.Proposed) revert NoPendingProposal();

        latest.state = AgreementState.Declined;
        emit AgreementDeclined(childId, parentId, latest.version, msg.sender);
    }

    /// @notice Explicitly declares the child project independent of revenue sharing with parentId.
    function declareIndependent(
        bytes32 childId,
        bytes32 parentId,
        string calldata rationaleCid
    ) external returns (uint256 version) {
        if (!projectRegistry.projectExists(childId) || !projectRegistry.projectExists(parentId)) {
            revert ProjectNotFound();
        }
        if (msg.sender != projectRegistry.maintainerOf(childId)) revert OnlyChildMaintainer();

        bytes32 key = pairKey(childId, parentId);
        AgreementVersion[] storage history = _versions[key];

        uint256 prevActive = activeVersion[key];
        if (prevActive != 0) {
            AgreementVersion storage prev = history[prevActive - 1];
            prev.state = AgreementState.Terminated;
            prev.terminatedAt = uint64(block.timestamp);
            activeVersion[key] = 0;
        }

        // Close any dangling pending proposal in history before recording independence.
        if (history.length > 0 && history[history.length - 1].state == AgreementState.Proposed) {
            history[history.length - 1].state = AgreementState.Declined;
        }

        version = history.length + 1;
        history.push(
            AgreementVersion({
                version: version,
                childId: childId,
                parentId: parentId,
                bps: 0,
                termsCid: rationaleCid,
                state: AgreementState.Independent,
                proposedBy: msg.sender,
                createdAt: uint64(block.timestamp),
                acceptedAt: uint64(block.timestamp),
                terminatedAt: 0
            })
        );

        emit IndependenceDeclared(childId, parentId, version, rationaleCid, msg.sender);
    }

    /// @notice Proposes an immutable new version amending an active agreement.
    ///         The existing version's bps and termsCid are never mutated.
    function amend(
        bytes32 childId,
        bytes32 parentId,
        uint16 newBps,
        string calldata newTermsCid
    ) external returns (uint256 newVersion) {
        if (newBps == 0 || newBps > MAX_BPS) revert InvalidBps();
        if (bytes(newTermsCid).length == 0) revert InvalidInput();

        address childMaintainer = projectRegistry.maintainerOf(childId);
        address parentMaintainer = projectRegistry.maintainerOf(parentId);
        if (msg.sender != childMaintainer && msg.sender != parentMaintainer) {
            revert OnlyPartyMaintainer();
        }

        bytes32 key = pairKey(childId, parentId);
        uint256 currentActive = activeVersion[key];
        if (currentActive == 0) revert NoActiveAgreement();

        AgreementVersion[] storage history = _versions[key];
        if (history[history.length - 1].state == AgreementState.Proposed) {
            revert ProposalAlreadyPending();
        }

        newVersion = history.length + 1;
        history.push(
            AgreementVersion({
                version: newVersion,
                childId: childId,
                parentId: parentId,
                bps: newBps,
                termsCid: newTermsCid,
                state: AgreementState.Proposed,
                proposedBy: msg.sender,
                createdAt: uint64(block.timestamp),
                acceptedAt: 0,
                terminatedAt: 0
            })
        );

        emit AgreementAmended(childId, parentId, currentActive, newVersion, newBps, newTermsCid);
    }

    /// @notice Terminates an active agreement prospectively only.
    ///         Already-recorded revenue obligations remain unaffected, and any pending
    ///         amendment proposal is also cancelled so it cannot resurrect the agreement.
    function terminate(bytes32 childId, bytes32 parentId) external {
        address childMaintainer = projectRegistry.maintainerOf(childId);
        address parentMaintainer = projectRegistry.maintainerOf(parentId);
        if (msg.sender != childMaintainer && msg.sender != parentMaintainer) {
            revert OnlyPartyMaintainer();
        }

        bytes32 key = pairKey(childId, parentId);
        uint256 currentActive = activeVersion[key];
        if (currentActive == 0) revert NoActiveAgreement();

        AgreementVersion[] storage history = _versions[key];
        AgreementVersion storage v = history[currentActive - 1];
        uint64 nowTs = uint64(block.timestamp);
        v.state = AgreementState.Terminated;
        v.terminatedAt = nowTs;
        activeVersion[key] = 0;

        AgreementVersion storage latest = history[history.length - 1];
        if (latest.state == AgreementState.Proposed) {
            latest.state = AgreementState.Terminated;
            latest.terminatedAt = nowTs;
        }

        emit AgreementTerminated(childId, parentId, currentActive, nowTs, msg.sender);
    }

    /// @notice Returns the active agreement strictly for (childId, parentId).
    ///         Never traverses ancestor forks; sub-forks do not inherit parent agreements.
    function getActiveAgreement(
        bytes32 childId,
        bytes32 parentId
    ) external view returns (bool active, uint16 bps, uint256 version) {
        bytes32 key = pairKey(childId, parentId);
        uint256 currentActive = activeVersion[key];
        if (currentActive == 0) {
            return (false, 0, 0);
        }
        AgreementVersion storage v = _versions[key][currentActive - 1];
        if (v.state != AgreementState.Accepted) {
            return (false, 0, 0);
        }
        return (true, v.bps, v.version);
    }

    function getVersionCount(bytes32 childId, bytes32 parentId) external view returns (uint256) {
        return _versions[pairKey(childId, parentId)].length;
    }

    function getAgreementVersion(
        bytes32 childId,
        bytes32 parentId,
        uint256 version
    ) external view returns (AgreementVersion memory) {
        bytes32 key = pairKey(childId, parentId);
        if (version == 0 || version > _versions[key].length) revert InvalidVersion();
        return _versions[key][version - 1];
    }
}
