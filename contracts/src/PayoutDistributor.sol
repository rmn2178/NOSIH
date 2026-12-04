// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ReentrancyGuard, MerkleProof} from "./NosihCrypto.sol";

interface IERC20Payout {
    function transfer(address to, uint256 amount) external returns (bool);
    function transferFrom(address from, address to, uint256 amount) external returns (bool);
}

/// @title PayoutDistributor
/// @notice Gas-efficient Merkle payout distributor with bitmap double-claim protection and ReentrancyGuard.
contract PayoutDistributor is ReentrancyGuard {
    struct Distribution {
        bytes32 merkleRoot;
        uint256 totalAmount;
        uint256 claimedAmount;
        address funder;
        uint64 loadedAt;
        bool exists;
    }

    IERC20Payout public immutable token;
    address public immutable deployer;
    address public authorizedVault;

    mapping(uint256 => Distribution) public distributions;
    mapping(uint256 => uint256) public totalClaimed;
    mapping(uint256 => mapping(uint256 => uint256)) private _claimedBitMap;

    event AuthorizedVaultSet(address indexed previousVault, address indexed newVault);
    event DistributionRootLoaded(
        uint256 indexed distId,
        bytes32 merkleRoot,
        uint256 totalAmount,
        address indexed funder
    );
    event PayoutClaimed(
        uint256 indexed distId,
        uint256 indexed index,
        address indexed account,
        uint256 amount
    );

    error OnlyDeployer();
    error Unauthorized();
    error InvalidInput();
    error DistributionAlreadyExists();
    error DistributionNotFound();
    error AlreadyClaimed();
    error InvalidProof();
    error ExceedsDistributionPool();
    error TransferFailed();

    constructor(address _token) {
        if (_token == address(0)) revert InvalidInput();
        token = IERC20Payout(_token);
        deployer = msg.sender;
    }

    /// @notice Authorizes the RevenueVault contract to call `loadDistributionRoot` directly.
    function setAuthorizedVault(address _vault) external {
        if (msg.sender != deployer) revert OnlyDeployer();
        if (_vault == address(0)) revert InvalidInput();
        address prev = authorizedVault;
        authorizedVault = _vault;
        emit AuthorizedVaultSet(prev, _vault);
    }

    /// @notice Loads a new Merkle distribution root and escrows totalAmount of tokens.
    function loadDistributionRoot(
        uint256 distId,
        bytes32 merkleRoot,
        uint256 totalAmount
    ) external nonReentrant {
        if (msg.sender != deployer && msg.sender != authorizedVault) revert Unauthorized();
        if (distributions[distId].exists) revert DistributionAlreadyExists();
        if (merkleRoot == bytes32(0) || totalAmount == 0) revert InvalidInput();

        if (!token.transferFrom(msg.sender, address(this), totalAmount)) revert TransferFailed();

        distributions[distId] = Distribution({
            merkleRoot: merkleRoot,
            totalAmount: totalAmount,
            claimedAmount: 0,
            funder: msg.sender,
            loadedAt: uint64(block.timestamp),
            exists: true
        });

        emit DistributionRootLoaded(distId, merkleRoot, totalAmount, msg.sender);
    }

    /// @notice Returns true if `index` has already been claimed for `distId`.
    function isClaimed(uint256 distId, uint256 index) public view returns (bool) {
        uint256 wordIndex = index >> 8;
        uint256 bitIndex = index & 0xff;
        uint256 mask = uint256(1) << bitIndex;
        return (_claimedBitMap[distId][wordIndex] & mask) == mask;
    }

    /// @notice Claims a contributor's Merkle-proven payout share.
    function claim(
        uint256 distId,
        uint256 index,
        address account,
        uint256 amount,
        bytes32[] calldata proof
    ) external nonReentrant {
        Distribution storage d = distributions[distId];
        if (!d.exists) revert DistributionNotFound();
        if (account == address(0) || amount == 0) revert InvalidInput();
        if (isClaimed(distId, index)) revert AlreadyClaimed();

        bytes32 leaf = keccak256(abi.encodePacked(index, account, amount));
        if (!MerkleProof.verifyCalldata(proof, d.merkleRoot, leaf)) revert InvalidProof();

        if (totalClaimed[distId] + amount > d.totalAmount) revert ExceedsDistributionPool();

        _setClaimed(distId, index);
        totalClaimed[distId] += amount;
        d.claimedAmount = totalClaimed[distId];

        if (!token.transfer(account, amount)) revert TransferFailed();

        emit PayoutClaimed(distId, index, account, amount);
    }

    function _setClaimed(uint256 distId, uint256 index) private {
        uint256 wordIndex = index >> 8;
        uint256 bitIndex = index & 0xff;
        _claimedBitMap[distId][wordIndex] |= (uint256(1) << bitIndex);
    }
}
