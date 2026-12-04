// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ProjectRegistry} from "./ProjectRegistry.sol";

/// @title ReuseClaims
/// @notice Evidence-backed reuse claim ledger with a 14-day reply window for acknowledgement or dispute.
contract ReuseClaims {
    uint64 public constant REPLY_WINDOW = 14 days;

    enum ClaimStatus {
        Open,
        Acknowledged,
        Disputed,
        Superseded
    }

    struct ReuseClaim {
        uint256 claimId;
        bytes32 parentId;
        bytes32 candidateRepoHash;
        address claimant;
        string evidenceCid;
        uint8 tier;
        ClaimStatus status;
        uint64 createdAt;
        uint64 replyDeadline;
        address responder;
        string counterCid;
        string supersededCid;
    }

    ProjectRegistry public immutable projectRegistry;
    uint256 public nextClaimId = 1;

    mapping(uint256 => ReuseClaim) private _claims;

    event ReuseClaimSubmitted(
        uint256 indexed claimId,
        bytes32 indexed parentId,
        bytes32 indexed candidateRepoHash,
        address claimant,
        string evidenceCid,
        uint8 tier,
        uint64 replyDeadline
    );
    event ReuseClaimAcknowledged(uint256 indexed claimId, address indexed responder);
    event ReuseClaimDisputed(
        uint256 indexed claimId,
        address indexed responder,
        string counterCid
    );
    event ReuseClaimSuperseded(
        uint256 indexed claimId,
        address indexed actor,
        string newCid
    );

    error InvalidInput();
    error InvalidTier();
    error ProjectNotFound();
    error ClaimNotFound();
    error ClaimNotOpen();
    error ClaimAlreadySuperseded();
    error ReplyWindowExpired();
    error Unauthorized();

    constructor(address _projectRegistry) {
        if (_projectRegistry == address(0)) revert InvalidInput();
        projectRegistry = ProjectRegistry(_projectRegistry);
    }

    /// @notice Submits a reuse claim linking a parent project to a candidate repository hash.
    function submitClaim(
        bytes32 parentId,
        bytes32 candidateRepoHash,
        string calldata evidenceCid,
        uint8 tier
    ) external returns (uint256 claimId) {
        if (!projectRegistry.projectExists(parentId)) revert ProjectNotFound();
        if (candidateRepoHash == bytes32(0) || bytes(evidenceCid).length == 0) {
            revert InvalidInput();
        }
        if (tier < 1 || tier > 3) revert InvalidTier();

        claimId = nextClaimId++;
        uint64 nowTs = uint64(block.timestamp);
        uint64 deadline = nowTs + REPLY_WINDOW;

        _claims[claimId] = ReuseClaim({
            claimId: claimId,
            parentId: parentId,
            candidateRepoHash: candidateRepoHash,
            claimant: msg.sender,
            evidenceCid: evidenceCid,
            tier: tier,
            status: ClaimStatus.Open,
            createdAt: nowTs,
            replyDeadline: deadline,
            responder: address(0),
            counterCid: "",
            supersededCid: ""
        });

        emit ReuseClaimSubmitted(
            claimId,
            parentId,
            candidateRepoHash,
            msg.sender,
            evidenceCid,
            tier,
            deadline
        );
    }

    /// @notice Acknowledges an open reuse claim.
    function acknowledge(uint256 claimId) external {
        ReuseClaim storage c = _claims[claimId];
        if (c.claimId == 0) revert ClaimNotFound();
        if (c.status != ClaimStatus.Open) revert ClaimNotOpen();

        c.status = ClaimStatus.Acknowledged;
        c.responder = msg.sender;

        emit ReuseClaimAcknowledged(claimId, msg.sender);
    }

    /// @notice Disputes an open reuse claim within the 14-day reply window.
    function dispute(uint256 claimId, string calldata counterCid) external {
        ReuseClaim storage c = _claims[claimId];
        if (c.claimId == 0) revert ClaimNotFound();
        if (c.status != ClaimStatus.Open) revert ClaimNotOpen();
        if (block.timestamp > c.replyDeadline) revert ReplyWindowExpired();
        if (bytes(counterCid).length == 0) revert InvalidInput();

        c.status = ClaimStatus.Disputed;
        c.responder = msg.sender;
        c.counterCid = counterCid;

        emit ReuseClaimDisputed(claimId, msg.sender, counterCid);
    }

    /// @notice Supersedes an existing claim with updated evidence CID.
    function supersede(uint256 claimId, string calldata newCid) external {
        ReuseClaim storage c = _claims[claimId];
        if (c.claimId == 0) revert ClaimNotFound();
        if (c.status == ClaimStatus.Superseded) revert ClaimAlreadySuperseded();
        if (bytes(newCid).length == 0) revert InvalidInput();
        if (
            msg.sender != c.claimant &&
            msg.sender != projectRegistry.maintainerOf(c.parentId)
        ) {
            revert Unauthorized();
        }

        c.status = ClaimStatus.Superseded;
        c.supersededCid = newCid;

        emit ReuseClaimSuperseded(claimId, msg.sender, newCid);
    }

    function getClaim(uint256 claimId) external view returns (ReuseClaim memory) {
        if (_claims[claimId].claimId == 0) revert ClaimNotFound();
        return _claims[claimId];
    }

    function isReplyWindowOpen(uint256 claimId) external view returns (bool) {
        ReuseClaim storage c = _claims[claimId];
        if (c.claimId == 0) revert ClaimNotFound();
        return c.status == ClaimStatus.Open && block.timestamp <= c.replyDeadline;
    }
}
