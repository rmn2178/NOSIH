// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ReentrancyGuard} from "./NosihCrypto.sol";
import {ProjectRegistry} from "./ProjectRegistry.sol";
import {AgreementManager} from "./AgreementManager.sol";

interface IERC20Minimal {
    function transfer(address to, uint256 amount) external returns (bool);
    function transferFrom(address from, address to, uint256 amount) external returns (bool);
    function approve(address spender, uint256 amount) external returns (bool);
}

interface IPayoutDistributor {
    function loadDistributionRoot(uint256 distId, bytes32 merkleRoot, uint256 totalAmount) external;
}

/// @title RevenueVault
/// @notice Escrows and splits project revenue strictly under accepted AgreementManager terms
///         with a 7-day dispute window and prospective-only settlement guarantees.
contract RevenueVault is ReentrancyGuard {
    uint64 public constant DISPUTE_WINDOW = 7 days;
    uint16 public constant BPS_DENOMINATOR = 10_000;

    enum RevenueSource {
        Direct,
        Attested,
        Simulated
    }

    enum RecordStatus {
        Pending,
        Disputed,
        Settled
    }

    struct RevenueRecord {
        uint256 recordId;
        bytes32 childId;
        bytes32 parentId;
        uint256 agreementVersion;
        uint16 bps;
        uint256 grossAmount;
        uint256 parentShare;
        uint256 childRemainder;
        RevenueSource source;
        RecordStatus status;
        address reporter;
        uint64 recordedAt;
        uint64 disputeDeadline;
        string attestationCid;
    }

    IERC20Minimal public immutable token;
    ProjectRegistry public immutable projectRegistry;
    AgreementManager public immutable agreementManager;
    address public immutable deployer;
    IPayoutDistributor public payoutDistributor;

    uint256 public nextRecordId = 1;
    mapping(uint256 => RevenueRecord) private _records;

    event PayoutDistributorSet(
        address indexed previousDistributor,
        address indexed newDistributor
    );
    event RevenueRecorded(
        uint256 indexed recordId,
        bytes32 indexed childId,
        bytes32 indexed parentId,
        uint256 agreementVersion,
        uint16 bps,
        uint256 grossAmount,
        uint256 parentShare,
        uint256 childRemainder,
        RevenueSource source,
        string attestationCid
    );
    event RevenueDisputed(uint256 indexed recordId, address indexed challenger, string reasonCid);
    event RevenueSettled(
        uint256 indexed recordId,
        address indexed parentRecipient,
        uint256 parentShare,
        address indexed childRecipient,
        uint256 childRemainder
    );
    event RevenueSettledToDistributor(
        uint256 indexed recordId,
        bytes32 indexed merkleRoot,
        uint256 parentShare,
        uint256 childRemainder
    );

    error OnlyDeployer();
    error PayoutDistributorNotSet();
    error NoAcceptedAgreement();
    error InvalidInput();
    error ZeroAmount();
    error RecordNotFound();
    error RecordNotPending();
    error DisputeWindowActive();
    error DisputeWindowClosed();
    error Unauthorized();
    error UnauthorizedSettler();
    error ApproveFailed();
    error TransferFailed();

    constructor(address _token, address _projectRegistry, address _agreementManager) {
        if (
            _token == address(0) ||
            _projectRegistry == address(0) ||
            _agreementManager == address(0)
        ) {
            revert InvalidInput();
        }
        token = IERC20Minimal(_token);
        projectRegistry = ProjectRegistry(_projectRegistry);
        agreementManager = AgreementManager(_agreementManager);
        deployer = msg.sender;
    }

    /// @notice Wires the PayoutDistributor contract used for Merkle-based parent payouts.
    function setPayoutDistributor(address _distributor) external {
        if (msg.sender != deployer) revert OnlyDeployer();
        if (_distributor == address(0)) revert InvalidInput();
        address prev = address(payoutDistributor);
        payoutDistributor = IPayoutDistributor(_distributor);
        emit PayoutDistributorSet(prev, _distributor);
    }

    /// @notice Records direct revenue payment under an explicitly accepted agreement.
    function payDirect(
        bytes32 childId,
        bytes32 parentId,
        uint256 amount
    ) external nonReentrant returns (uint256 recordId) {
        recordId = _recordRevenue(childId, parentId, amount, RevenueSource.Direct, "");
    }

    /// @notice Reports attested off-chain revenue with an evidence CID under an accepted agreement.
    function reportAttestedRevenue(
        bytes32 childId,
        bytes32 parentId,
        uint256 amount,
        string calldata attestationCid
    ) external nonReentrant returns (uint256 recordId) {
        if (bytes(attestationCid).length == 0) revert InvalidInput();
        recordId = _recordRevenue(
            childId,
            parentId,
            amount,
            RevenueSource.Attested,
            attestationCid
        );
    }

    /// @notice Simulates demo revenue in tINR, emitting the `Simulated` source tag.
    function simulateDemoRevenue(
        bytes32 childId,
        bytes32 parentId,
        uint256 amount
    ) external nonReentrant returns (uint256 recordId) {
        recordId = _recordRevenue(childId, parentId, amount, RevenueSource.Simulated, "simulated");
    }

    /// @notice Disputes a pending revenue record during its 7-day dispute window.
    function disputeRevenue(uint256 recordId, string calldata reasonCid) external {
        RevenueRecord storage r = _records[recordId];
        if (r.recordId == 0) revert RecordNotFound();
        if (r.status != RecordStatus.Pending) revert RecordNotPending();
        if (block.timestamp > r.disputeDeadline) revert DisputeWindowClosed();
        if (bytes(reasonCid).length == 0) revert InvalidInput();

        address childMaintainer = projectRegistry.maintainerOf(r.childId);
        address parentMaintainer = projectRegistry.maintainerOf(r.parentId);
        if (msg.sender != childMaintainer && msg.sender != parentMaintainer) {
            revert Unauthorized();
        }

        r.status = RecordStatus.Disputed;
        emit RevenueDisputed(recordId, msg.sender, reasonCid);
    }

    /// @notice Settles an undisputed revenue record after the 7-day dispute window elapses.
    ///         Settlement honors the agreement version active at recording time (prospective-only termination).
    function settleRevenue(uint256 recordId) external nonReentrant {
        RevenueRecord storage r = _records[recordId];
        if (r.recordId == 0) revert RecordNotFound();
        if (r.status != RecordStatus.Pending) revert RecordNotPending();
        if (block.timestamp <= r.disputeDeadline) revert DisputeWindowActive();

        r.status = RecordStatus.Settled;

        address parentRecipient = projectRegistry.maintainerOf(r.parentId);
        address childRecipient = projectRegistry.maintainerOf(r.childId);

        if (r.parentShare > 0) {
            if (!token.transfer(parentRecipient, r.parentShare)) revert TransferFailed();
        }
        if (r.childRemainder > 0) {
            if (!token.transfer(childRecipient, r.childRemainder)) revert TransferFailed();
        }

        emit RevenueSettled(
            recordId,
            parentRecipient,
            r.parentShare,
            childRecipient,
            r.childRemainder
        );
    }

    /// @notice Settles an undisputed revenue record by loading the parent share into PayoutDistributor
    ///         under a contributor Merkle root and transferring the child remainder to the child maintainer.
    function settleToDistributor(uint256 recordId, bytes32 merkleRoot) external nonReentrant {
        if (address(payoutDistributor) == address(0)) revert PayoutDistributorNotSet();
        if (merkleRoot == bytes32(0)) revert InvalidInput();

        RevenueRecord storage r = _records[recordId];
        if (r.recordId == 0) revert RecordNotFound();
        if (
            msg.sender != deployer &&
            msg.sender != projectRegistry.maintainerOf(r.parentId)
        ) {
            revert UnauthorizedSettler();
        }
        if (r.status != RecordStatus.Pending) revert RecordNotPending();
        if (r.source != RevenueSource.Simulated && block.timestamp <= r.disputeDeadline) {
            revert DisputeWindowActive();
        }

        r.status = RecordStatus.Settled;

        if (r.parentShare > 0) {
            if (!token.approve(address(payoutDistributor), r.parentShare)) revert ApproveFailed();
            payoutDistributor.loadDistributionRoot(recordId, merkleRoot, r.parentShare);
        }

        address childRecipient = projectRegistry.maintainerOf(r.childId);
        if (r.childRemainder > 0) {
            if (!token.transfer(childRecipient, r.childRemainder)) revert TransferFailed();
        }

        emit RevenueSettledToDistributor(recordId, merkleRoot, r.parentShare, r.childRemainder);
    }

    function getRecord(uint256 recordId) external view returns (RevenueRecord memory) {
        if (_records[recordId].recordId == 0) revert RecordNotFound();
        return _records[recordId];
    }

    function _recordRevenue(
        bytes32 childId,
        bytes32 parentId,
        uint256 amount,
        RevenueSource source,
        string memory attestationCid
    ) internal returns (uint256 recordId) {
        if (amount == 0) revert ZeroAmount();

        (bool active, uint16 bps, uint256 version) = agreementManager.getActiveAgreement(
            childId,
            parentId
        );
        if (!active) revert NoAcceptedAgreement();

        if (!token.transferFrom(msg.sender, address(this), amount)) revert TransferFailed();

        recordId = nextRecordId++;
        RevenueRecord storage rec = _records[recordId];
        uint256 parentShare = (amount * bps) / BPS_DENOMINATOR;

        rec.recordId = recordId;
        rec.childId = childId;
        rec.parentId = parentId;
        rec.agreementVersion = version;
        rec.bps = bps;
        rec.grossAmount = amount;
        rec.parentShare = parentShare;
        rec.childRemainder = amount - parentShare;
        rec.source = source;
        rec.status = RecordStatus.Pending;
        rec.reporter = msg.sender;
        rec.recordedAt = uint64(block.timestamp);
        rec.disputeDeadline = uint64(block.timestamp) + DISPUTE_WINDOW;
        rec.attestationCid = attestationCid;

        _emitRevenueRecorded(recordId);
    }

    function _emitRevenueRecorded(uint256 recordId) internal {
        RevenueRecord storage rec = _records[recordId];
        emit RevenueRecorded(
            recordId,
            rec.childId,
            rec.parentId,
            rec.agreementVersion,
            rec.bps,
            rec.grossAmount,
            rec.parentShare,
            rec.childRemainder,
            rec.source,
            rec.attestationCid
        );
    }
}
