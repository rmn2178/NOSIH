// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ProjectRegistry} from "./ProjectRegistry.sol";

/// @title SuccessionManager
/// @notice Deterministic maintainer continuity protocol with designated successors,
///         liveness pings, capped vacation windows (60 days max), and a challenge period.
contract SuccessionManager {
    uint64 public constant MAX_VACATION_DURATION = 60 days;

    struct SuccessionPolicy {
        address[] successors;
        uint64 inactivityThreshold;
        uint64 challengePeriod;
        string policyCid;
        uint64 lastPingAt;
        uint64 vacationUntil;
        uint64 flaggedAt;
        bool exists;
    }

    ProjectRegistry public immutable projectRegistry;

    mapping(bytes32 => SuccessionPolicy) private _policies;
    mapping(bytes32 => mapping(address => bool)) public isDesignatedSuccessor;
    mapping(bytes32 => mapping(address => bool)) public roleAccepted;

    event PolicyRegistered(
        bytes32 indexed projectId,
        address[] successors,
        uint64 inactivityThreshold,
        uint64 challengePeriod,
        string policyCid
    );
    event SuccessorRoleAccepted(bytes32 indexed projectId, address indexed successor);
    event MaintainerPinged(bytes32 indexed projectId, address indexed maintainer, uint64 pingAt);
    event VacationSet(bytes32 indexed projectId, address indexed maintainer, uint64 vacationUntil);
    event InactivityFlagged(
        bytes32 indexed projectId,
        address indexed flaggedBy,
        uint64 flaggedAt,
        uint64 challengeEndsAt
    );
    event SuccessionCancelled(bytes32 indexed projectId, address indexed maintainer);
    event SuccessionChallenged(
        bytes32 indexed projectId,
        address indexed challenger,
        string reason
    );
    event MaintainerClaimed(bytes32 indexed projectId, address indexed newMaintainer);

    error InvalidInput();
    error InvalidPolicy();
    error PolicyNotFound();
    error NotMaintainer();
    error NotDesignatedSuccessor();
    error RoleNotAccepted();
    error VacationTooLong();
    error NotInactiveYet();
    error AlreadyFlagged();
    error SuccessionNotFlagged();
    error ChallengeWindowActive();
    error UnauthorizedChallenge();

    constructor(address _projectRegistry) {
        if (_projectRegistry == address(0)) revert InvalidInput();
        projectRegistry = ProjectRegistry(_projectRegistry);
    }

    /// @notice Registers or updates the succession policy for a project. Only current maintainer.
    function registerPolicy(
        bytes32 projectId,
        address[] calldata successors,
        uint64 inactivityThreshold,
        uint64 challengePeriod,
        string calldata policyCid
    ) external {
        if (projectRegistry.maintainerOf(projectId) != msg.sender) revert NotMaintainer();
        if (
            successors.length == 0 ||
            inactivityThreshold == 0 ||
            challengePeriod == 0 ||
            bytes(policyCid).length == 0
        ) {
            revert InvalidPolicy();
        }

        SuccessionPolicy storage policy = _policies[projectId];

        // Clear any previously designated successors if updating policy.
        uint256 oldLen = policy.successors.length;
        for (uint256 i = 0; i < oldLen; ) {
            address oldSucc = policy.successors[i];
            isDesignatedSuccessor[projectId][oldSucc] = false;
            roleAccepted[projectId][oldSucc] = false;
            unchecked {
                ++i;
            }
        }
        delete policy.successors;

        uint256 newLen = successors.length;
        for (uint256 i = 0; i < newLen; ) {
            address succ = successors[i];
            if (succ == address(0) || succ == msg.sender || isDesignatedSuccessor[projectId][succ]) {
                revert InvalidPolicy();
            }
            isDesignatedSuccessor[projectId][succ] = true;
            policy.successors.push(succ);
            unchecked {
                ++i;
            }
        }

        policy.inactivityThreshold = inactivityThreshold;
        policy.challengePeriod = challengePeriod;
        policy.policyCid = policyCid;
        policy.lastPingAt = uint64(block.timestamp);
        policy.vacationUntil = 0;
        policy.flaggedAt = 0;
        policy.exists = true;

        emit PolicyRegistered(
            projectId,
            successors,
            inactivityThreshold,
            challengePeriod,
            policyCid
        );
    }

    /// @notice Designated successor opts in by accepting their succession role.
    function acceptRole(bytes32 projectId) external {
        if (!_policies[projectId].exists) revert PolicyNotFound();
        if (!isDesignatedSuccessor[projectId][msg.sender]) revert NotDesignatedSuccessor();

        roleAccepted[projectId][msg.sender] = true;
        emit SuccessorRoleAccepted(projectId, msg.sender);
    }

    /// @notice Maintainer liveness heartbeat; cancels any active inactivity flag.
    function ping(bytes32 projectId) external {
        if (projectRegistry.maintainerOf(projectId) != msg.sender) revert NotMaintainer();
        SuccessionPolicy storage policy = _policies[projectId];
        if (!policy.exists) revert PolicyNotFound();

        uint64 nowTs = uint64(block.timestamp);
        policy.lastPingAt = nowTs;

        if (policy.flaggedAt != 0) {
            policy.flaggedAt = 0;
            emit SuccessionCancelled(projectId, msg.sender);
        }

        emit MaintainerPinged(projectId, msg.sender, nowTs);
    }

    /// @notice Sets a temporary vacation window (capped at 60 days). Only current maintainer.
    function setVacation(bytes32 projectId, uint64 duration) external {
        if (projectRegistry.maintainerOf(projectId) != msg.sender) revert NotMaintainer();
        if (duration > MAX_VACATION_DURATION) revert VacationTooLong();

        SuccessionPolicy storage policy = _policies[projectId];
        if (!policy.exists) revert PolicyNotFound();

        uint64 nowTs = uint64(block.timestamp);
        policy.lastPingAt = nowTs;
        policy.vacationUntil = nowTs + duration;

        if (policy.flaggedAt != 0) {
            policy.flaggedAt = 0;
            emit SuccessionCancelled(projectId, msg.sender);
        }

        emit VacationSet(projectId, msg.sender, policy.vacationUntil);
    }

    /// @notice Flags a project as inactive once inactivityThreshold has elapsed past lastPing/vacation.
    function flagInactive(bytes32 projectId) external {
        SuccessionPolicy storage policy = _policies[projectId];
        if (!policy.exists) revert PolicyNotFound();
        if (policy.flaggedAt != 0) revert AlreadyFlagged();

        uint64 activeAnchor = policy.vacationUntil > policy.lastPingAt
            ? policy.vacationUntil
            : policy.lastPingAt;

        if (block.timestamp < uint256(activeAnchor) + uint256(policy.inactivityThreshold)) {
            revert NotInactiveYet();
        }

        uint64 nowTs = uint64(block.timestamp);
        policy.flaggedAt = nowTs;

        emit InactivityFlagged(projectId, msg.sender, nowTs, nowTs + policy.challengePeriod);
    }

    /// @notice Challenges an active inactivity flag (by maintainer or designated successor), cancelling succession.
    function challenge(bytes32 projectId, string calldata reason) external {
        SuccessionPolicy storage policy = _policies[projectId];
        if (!policy.exists) revert PolicyNotFound();
        if (policy.flaggedAt == 0) revert SuccessionNotFlagged();
        if (bytes(reason).length == 0) revert InvalidInput();

        address currentMaintainer = projectRegistry.maintainerOf(projectId);
        bool isMaintainer = (msg.sender == currentMaintainer);
        if (!isMaintainer && !isDesignatedSuccessor[projectId][msg.sender]) {
            revert UnauthorizedChallenge();
        }

        policy.flaggedAt = 0;
        if (isMaintainer) {
            policy.lastPingAt = uint64(block.timestamp);
        }

        emit SuccessionChallenged(projectId, msg.sender, reason);
    }

    /// @notice Claims maintainer custody after inactivity flag + challenge period have elapsed.
    function claimMaintainer(bytes32 projectId) external {
        SuccessionPolicy storage policy = _policies[projectId];
        if (!policy.exists) revert PolicyNotFound();
        if (!isDesignatedSuccessor[projectId][msg.sender]) revert NotDesignatedSuccessor();
        if (!roleAccepted[projectId][msg.sender]) revert RoleNotAccepted();
        if (policy.flaggedAt == 0) revert SuccessionNotFlagged();
        if (block.timestamp < uint256(policy.flaggedAt) + uint256(policy.challengePeriod)) {
            revert ChallengeWindowActive();
        }

        policy.flaggedAt = 0;
        policy.lastPingAt = uint64(block.timestamp);
        policy.vacationUntil = 0;

        projectRegistry.setMaintainer(projectId, msg.sender);
        emit MaintainerClaimed(projectId, msg.sender);
    }

    function getPolicy(bytes32 projectId) external view returns (SuccessionPolicy memory) {
        if (!_policies[projectId].exists) revert PolicyNotFound();
        return _policies[projectId];
    }
}
