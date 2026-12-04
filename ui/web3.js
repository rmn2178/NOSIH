/* ============================================================================
   NOSIH — Real Web3 Keccak-256 + Solidity ABI Encoder/Decoder & Receipt Waiter
   Zero external CDN dependencies. Pure-JS Ethereum Keccak-256 (0x01 padding,
   NOT NIST SHA3-256), standard Solidity ABI encoding for bytes32, uint256,
   uint64, uint16, address, string, and address[] (32-byte head/tail offsets),
   custom revert error decoding, EIP-1193 chain validation, and receipt polling.
   ============================================================================ */
(function (root) {
  'use strict';

  // ==========================================================================
  // 1. PURE-JS ETHEREUM KECCAK-256 (BigInt 64-bit lanes, 0x01 domain padding)
  // ==========================================================================
  const MASK64 = 0xffffffffffffffffn;
  const RC = [
    0x0000000000000001n, 0x0000000000008082n, 0x800000000000808an, 0x8000000080008000n,
    0x000000000000808bn, 0x0000000080000001n, 0x8000000080008081n, 0x8000000000008009n,
    0x000000000000008an, 0x0000000000000088n, 0x0000000080008009n, 0x000000008000000an,
    0x000000008000808bn, 0x800000000000008bn, 0x8000000000008089n, 0x8000000000008003n,
    0x8000000000008002n, 0x8000000000000080n, 0x000000000000800an, 0x800000008000000an,
    0x8000000080008081n, 0x8000000000008080n, 0x0000000080000001n, 0x8000000080008008n
  ];
  const RHO = [
    0, 1, 62, 28, 27,
    36, 44, 6, 55, 20,
    3, 10, 43, 25, 39,
    41, 45, 15, 21, 8,
    18, 2, 61, 56, 14
  ];
  const PI = [
    0, 10, 20, 5, 15,
    16, 1, 11, 21, 6,
    7, 17, 2, 12, 22,
    23, 8, 18, 3, 13,
    14, 24, 9, 19, 4
  ];

  function rotl64(x, n) {
    if (n === 0) return x;
    const bn = BigInt(n);
    return ((x << bn) | (x >> (64n - bn))) & MASK64;
  }

  function keccakF1600(state) {
    const C = new Array(5);
    const D = new Array(5);
    const B = new Array(25);

    for (let round = 0; round < 24; round++) {
      // Theta
      for (let x = 0; x < 5; x++) {
        C[x] = state[x] ^ state[x + 5] ^ state[x + 10] ^ state[x + 15] ^ state[x + 20];
      }
      for (let x = 0; x < 5; x++) {
        D[x] = C[(x + 4) % 5] ^ rotl64(C[(x + 1) % 5], 1);
      }
      for (let i = 0; i < 25; i++) {
        state[i] ^= D[i % 5];
      }
      // Rho + Pi
      for (let i = 0; i < 25; i++) {
        B[PI[i]] = rotl64(state[i], RHO[i]);
      }
      // Chi
      for (let y = 0; y < 25; y += 5) {
        for (let x = 0; x < 5; x++) {
          state[y + x] = B[y + x] ^ ((~B[y + ((x + 1) % 5)] & MASK64) & B[y + ((x + 2) % 5)]);
        }
      }
      // Iota
      state[0] ^= RC[round];
    }
  }

  function utf8ToBytes(str) {
    if (typeof TextEncoder !== 'undefined') {
      return new TextEncoder().encode(String(str));
    }
    const s = unescape(encodeURIComponent(String(str)));
    const out = new Uint8Array(s.length);
    for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
    return out;
  }

  function hexToBytes(hex) {
    const clean = String(hex).replace(/^0x/i, '');
    const padded = clean.length % 2 === 0 ? clean : '0' + clean;
    const out = new Uint8Array(padded.length / 2);
    for (let i = 0; i < out.length; i++) {
      out[i] = parseInt(padded.slice(i * 2, i * 2 + 2), 16);
    }
    return out;
  }

  function bytesToHex(bytes) {
    let hex = '0x';
    for (let i = 0; i < bytes.length; i++) {
      hex += bytes[i].toString(16).padStart(2, '0');
    }
    return hex;
  }

  function keccak256Bytes(inputBytes) {
    const rate = 136; // 1088 bits for Keccak-256
    const state = new Array(25).fill(0n);

    // Pad with Ethereum Keccak domain separator 0x01 ... 0x80
    const padLen = rate - (inputBytes.length % rate);
    const padded = new Uint8Array(inputBytes.length + padLen);
    padded.set(inputBytes);
    padded[inputBytes.length] = 0x01;
    padded[padded.length - 1] |= 0x80;

    // Absorb
    for (let offset = 0; offset < padded.length; offset += rate) {
      for (let i = 0; i < rate / 8; i++) {
        let lane = 0n;
        const base = offset + i * 8;
        for (let b = 0; b < 8; b++) {
          lane |= BigInt(padded[base + b]) << BigInt(8 * b);
        }
        state[i] ^= lane;
      }
      keccakF1600(state);
    }

    // Squeeze 32 bytes
    const out = new Uint8Array(32);
    for (let i = 0; i < 4; i++) {
      let lane = state[i];
      for (let b = 0; b < 8; b++) {
        out[i * 8 + b] = Number((lane >> BigInt(8 * b)) & 0xffn);
      }
    }
    return out;
  }

  function keccak256(input) {
    const bytes = input instanceof Uint8Array ? input : utf8ToBytes(input);
    return bytesToHex(keccak256Bytes(bytes));
  }

  function keccak256Hex(hexStr) {
    return bytesToHex(keccak256Bytes(hexToBytes(hexStr)));
  }

  function functionSelector(signature) {
    return keccak256(signature).slice(0, 10);
  }

  // ==========================================================================
  // 2. SOLIDITY ABI ENCODER & DECODER (bytes32, uint256, uint64, uint16,
  //    address, string, address[], bytes32[])
  // ==========================================================================
  const ADDR_RE = /^0x[0-9a-fA-F]{40}$/;
  const BYTES32_RE = /^0x[0-9a-fA-F]{64}$/;

  function isValidAddress(addr) {
    return typeof addr === 'string' && ADDR_RE.test(addr.trim());
  }

  function toBytes32(val) {
    if (typeof val === 'string' && BYTES32_RE.test(val.trim())) {
      return val.trim().toLowerCase();
    }
    if (val === undefined || val === null || val === '') {
      return '0x' + '0'.repeat(64);
    }
    return keccak256(String(val));
  }

  function encodeUint(val, bits) {
    const max = (1n << BigInt(bits)) - 1n;
    const bn = BigInt(val ?? 0);
    if (bn < 0n || bn > max) {
      throw new Error(`Value ${val} out of range for uint${bits}`);
    }
    return bn.toString(16).padStart(64, '0');
  }

  function encodeUint256(val) {
    return encodeUint(val, 256);
  }

  function encodeUint64(val) {
    return encodeUint(val, 64);
  }

  function encodeUint16(val) {
    return encodeUint(val, 16);
  }

  function encodeAddress(addr) {
    const clean = String(addr || '').trim();
    if (!ADDR_RE.test(clean)) {
      throw new Error(`Invalid Ethereum address: "${addr}"`);
    }
    return clean.slice(2).toLowerCase().padStart(64, '0');
  }

  function encodeBytes32(val) {
    return toBytes32(val).slice(2);
  }

  function encodeString(str) {
    const bytes = utf8ToBytes(str ?? '');
    const lenWord = encodeUint256(bytes.length);
    const rawHex = bytesToHex(bytes).slice(2);
    const padLen = Math.ceil(rawHex.length / 64) * 64;
    return lenWord + rawHex.padEnd(padLen, '0');
  }

  function encodeAddressArray(addrs) {
    if (!Array.isArray(addrs)) {
      throw new Error('encodeAddressArray expects an array of addresses');
    }
    let out = encodeUint256(addrs.length);
    for (let i = 0; i < addrs.length; i++) {
      out += encodeAddress(addrs[i]);
    }
    return out;
  }

  function encodeBytes32Array(items) {
    if (!Array.isArray(items)) {
      throw new Error('encodeBytes32Array expects an array');
    }
    let out = encodeUint256(items.length);
    for (let i = 0; i < items.length; i++) {
      out += encodeBytes32(items[i]);
    }
    return out;
  }

  function isDynamicType(t) {
    return t === 'string' || t === 'bytes' || t.endsWith('[]');
  }

  function encodeAbiParams(types, values) {
    if (types.length !== values.length) {
      throw new Error(`ABI type/value count mismatch: ${types.length} vs ${values.length}`);
    }
    const headSlots = new Array(types.length);
    const tails = [];
    const headBytes = types.length * 32;
    let tailBytesOffset = 0;

    for (let i = 0; i < types.length; i++) {
      const t = types[i];
      const v = values[i];
      if (isDynamicType(t)) {
        headSlots[i] = encodeUint256(headBytes + tailBytesOffset);
        let encodedTail = '';
        if (t === 'string') encodedTail = encodeString(v);
        else if (t === 'address[]') encodedTail = encodeAddressArray(v);
        else if (t === 'bytes32[]') encodedTail = encodeBytes32Array(v);
        else throw new Error(`Unsupported dynamic ABI type: ${t}`);
        tails.push(encodedTail);
        tailBytesOffset += encodedTail.length / 2;
      } else {
        if (t === 'bytes32') headSlots[i] = encodeBytes32(v);
        else if (t === 'uint256') headSlots[i] = encodeUint256(v);
        else if (t === 'uint64') headSlots[i] = encodeUint64(v);
        else if (t === 'uint16') headSlots[i] = encodeUint16(v);
        else if (t === 'address') headSlots[i] = encodeAddress(v);
        else if (t === 'bool') headSlots[i] = encodeUint256(v ? 1 : 0);
        else throw new Error(`Unsupported static ABI type: ${t}`);
      }
    }

    return headSlots.join('') + tails.join('');
  }

  function encodeCall(signature, types, values) {
    return functionSelector(signature) + encodeAbiParams(types, values);
  }

  // ==========================================================================
  // 3. CUSTOM SOLIDITY ERROR SELECTOR DECODER
  // ==========================================================================
  const CUSTOM_ERRORS = [
    ['NoAcceptedAgreement()', 'NoAcceptedAgreement: Fork has no accepted voluntary revenue-sharing agreement (independent fork).'],
    ['NotDesignatedSuccessor()', 'NotDesignatedSuccessor: Caller is not a designated successor for this project.'],
    ['ChallengeWindowActive()', 'ChallengeWindowActive: Succession challenge window is still open; wait until it expires.'],
    ['AlreadyClaimed()', 'AlreadyClaimed: Contributor Merkle payout leaf has already been claimed.'],
    ['OnlyDeployer()', 'OnlyDeployer: Restricted to contract deployer.'],
    ['OnlySuccessionManager()', 'OnlySuccessionManager: Restricted to SuccessionManager contract.'],
    ['OnlyMaintainer()', 'OnlyMaintainer: Caller is not the registered project maintainer.'],
    ['ZeroAddress()', 'ZeroAddress: Zero address is not permitted.'],
    ['InvalidInput()', 'InvalidInput: One or more call parameters are invalid or empty.'],
    ['ProjectAlreadyExists()', 'ProjectAlreadyExists: Project with this deterministic ID already exists.'],
    ['ProjectNotFound()', 'ProjectNotFound: Referenced project ID was not found in ProjectRegistry.'],
    ['ParentProjectNotFound()', 'ParentProjectNotFound: Parent project ID does not exist in ProjectRegistry.'],
    ['InvalidBps()', 'InvalidBps: Basis points must be between 1 and 10,000.'],
    ['OnlyChildMaintainer()', 'OnlyChildMaintainer: Only the fork/child maintainer may perform this action.'],
    ['OnlyPartyMaintainer()', 'OnlyPartyMaintainer: Only the child or parent maintainer may call this.'],
    ['ProposalAlreadyPending()', 'ProposalAlreadyPending: An agreement proposal is already pending for this pair.'],
    ['AgreementAlreadyActive()', 'AgreementAlreadyActive: An active agreement already exists for this pair.'],
    ['NoPendingProposal()', 'NoPendingProposal: There is no pending agreement proposal to accept or decline.'],
    ['NoActiveAgreement()', 'NoActiveAgreement: No active agreement exists to amend or terminate.'],
    ['InvalidVersion()', 'InvalidVersion: Requested agreement version index is out of bounds.'],
    ['ZeroAmount()', 'ZeroAmount: Revenue amount must be greater than zero.'],
    ['RecordNotFound()', 'RecordNotFound: Revenue record ID not found.'],
    ['RecordNotPending()', 'RecordNotPending: Revenue record is no longer in Pending state.'],
    ['DisputeWindowActive()', 'DisputeWindowActive: 7-day dispute window has not yet elapsed.'],
    ['DisputeWindowClosed()', 'DisputeWindowClosed: 7-day dispute window has already closed.'],
    ['Unauthorized()', 'Unauthorized: Caller is not authorized for this revenue record.'],
    ['UnauthorizedSettler()', 'UnauthorizedSettler: Only the parent maintainer, revenue reporter, or deployer may settle to PayoutDistributor.'],
    ['TransferFailed()', 'TransferFailed: ERC-20 token transfer or transferFrom failed.'],
    ['DistributionAlreadyExists()', 'DistributionAlreadyExists: Merkle distribution ID already loaded.'],
    ['DistributionNotFound()', 'DistributionNotFound: Merkle distribution ID not found.'],
    ['InvalidProof()', 'InvalidProof: Supplied Merkle proof does not verify against distribution root.'],
    ['ExceedsDistributionPool()', 'ExceedsDistributionPool: Claim exceeds funded Merkle distribution pool.'],
    ['PayoutDistributorNotSet()', 'PayoutDistributorNotSet: RevenueVault has no PayoutDistributor configured.'],
    ['InvalidPolicy()', 'InvalidPolicy: Succession policy requires non-empty successors, thresholds, and CID.'],
    ['PolicyNotFound()', 'PolicyNotFound: No succession policy registered for this project.'],
    ['NotMaintainer()', 'NotMaintainer: Caller is not the current project maintainer.'],
    ['RoleNotAccepted()', 'RoleNotAccepted: Designated successor must call acceptRole() before claiming.'],
    ['VacationTooLong()', 'VacationTooLong: Vacation duration exceeds 60-day maximum.'],
    ['NotInactiveYet()', 'NotInactiveYet: Inactivity threshold has not yet elapsed since last ping/vacation.'],
    ['AlreadyFlagged()', 'AlreadyFlagged: Project is already flagged inactive.'],
    ['SuccessionNotFlagged()', 'SuccessionNotFlagged: Project must be flagged inactive before claiming or challenging.'],
    ['UnauthorizedChallenge()', 'UnauthorizedChallenge: Only maintainer or designated successor may challenge.']
  ];

  const ERROR_SELECTOR_MAP = {};
  CUSTOM_ERRORS.forEach(([sig, msg]) => {
    ERROR_SELECTOR_MAP[functionSelector(sig)] = { signature: sig, message: msg };
  });

  function decodeRevertData(rawHex) {
    if (!rawHex || typeof rawHex !== 'string') return null;
    const hex = rawHex.startsWith('0x') ? rawHex.toLowerCase() : '0x' + rawHex.toLowerCase();
    if (hex.length < 10) return null;
    const sel = hex.slice(0, 10);

    if (ERROR_SELECTOR_MAP[sel]) {
      return `${ERROR_SELECTOR_MAP[sel].message} (${sel})`;
    }

    // Standard Error(string) = 0x08c379a0
    if (sel === '0x08c379a0' && hex.length >= 138) {
      try {
        const lenHex = hex.slice(74, 138);
        const len = parseInt(lenHex, 16);
        const strHex = hex.slice(138, 138 + len * 2);
        const bytes = hexToBytes(strHex);
        const reason = typeof TextDecoder !== 'undefined'
          ? new TextDecoder().decode(bytes)
          : String.fromCharCode.apply(null, bytes);
        return `Revert: ${reason}`;
      } catch (_) {
        return `Revert Error(string) (${sel})`;
      }
    }

    // Standard Panic(uint256) = 0x4e487b71
    if (sel === '0x4e487b71' && hex.length >= 74) {
      const code = parseInt(hex.slice(10, 74), 16);
      return `Solidity Panic(0x${code.toString(16)})`;
    }

    return `Contract reverted with custom selector ${sel}`;
  }

  function extractRevertReason(err) {
    if (!err) return 'Transaction reverted';
    const candidates = [
      err.data && typeof err.data === 'string' ? err.data : null,
      err.data && err.data.data && typeof err.data.data === 'string' ? err.data.data : null,
      err.error && err.error.data && typeof err.error.data === 'string' ? err.error.data : null
    ];
    for (let i = 0; i < candidates.length; i++) {
      if (candidates[i] && /^0x[0-9a-fA-F]{8,}/.test(candidates[i])) {
        const decoded = decodeRevertData(candidates[i]);
        if (decoded) return decoded;
      }
    }
    const msg = (err.data && err.data.message) || err.shortMessage || err.message || String(err);
    const hexMatch = msg.match(/0x[0-9a-fA-F]{8,}/);
    if (hexMatch) {
      const decoded = decodeRevertData(hexMatch[0]);
      if (decoded) return decoded;
    }
    return msg;
  }

  // ==========================================================================
  // 4. NETWORK METADATA, EXPLORER LINKS & RECEIPT POLLING
  // ==========================================================================
  const CHAIN_INFO = {
    1: { name: 'Ethereum', explorer: 'https://etherscan.io/tx/' },
    11155111: { name: 'Sepolia', explorer: 'https://sepolia.etherscan.io/tx/' },
    137: { name: 'Polygon', explorer: 'https://polygonscan.com/tx/' },
    80002: { name: 'Polygon Amoy', explorer: 'https://amoy.polygonscan.com/tx/' },
    31337: { name: 'Anvil', explorer: null },
    1337: { name: 'Local EVM', explorer: null }
  };

  function getChainLabel(chainId) {
    const id = Number(chainId);
    const info = CHAIN_INFO[id];
    return info ? `${info.name} ${id}` : `Chain ${id || '?'}`;
  }

  function getExplorerUrl(chainId, txHash) {
    if (!txHash || !/^0x[0-9a-fA-F]{64}$/.test(txHash)) return null;
    const info = CHAIN_INFO[Number(chainId)];
    return info && info.explorer ? info.explorer + txHash : null;
  }

  function sleep(ms) {
    return new Promise((resolve) => setTimeout(resolve, ms));
  }

  async function waitForReceipt(txHash, maxWaitMs = 30000, intervalMs = 1200) {
    const deadline = Date.now() + maxWaitMs;
    while (Date.now() < deadline) {
      const receipt = await root.ethereum.request({
        method: 'eth_getTransactionReceipt',
        params: [txHash]
      });
      if (receipt) return receipt;
      await sleep(intervalMs);
    }
    return null;
  }

  async function sendEncodedTx({ to, data, expectedChainId, method, value = '0x0' }) {
    const contractAddress = typeof to === 'string' ? to.trim() : '';

    if (typeof root.ethereum === 'undefined') {
      return {
        ok: false,
        txHash: null,
        blockNumber: null,
        chainId: null,
        contractAddress: contractAddress || null,
        status: 'no_wallet',
        revertReason: 'No EIP-1193 wallet (MetaMask / Rabby / Frame) detected in browser.',
        explorerUrl: null,
        calldata: data,
        selector: data.slice(0, 10),
        method
      };
    }

    if (!isValidAddress(contractAddress)) {
      return {
        ok: false,
        txHash: null,
        blockNumber: null,
        chainId: null,
        contractAddress: contractAddress || null,
        status: 'reverted',
        revertReason: `Invalid or missing contract address for ${method || 'call'}: "${contractAddress || '(empty)'}". Configure deployed addresses in .env.`,
        explorerUrl: null,
        calldata: data,
        selector: data.slice(0, 10),
        method
      };
    }

    let chainIdNum = null;
    try {
      const chainHex = await root.ethereum.request({ method: 'eth_chainId' });
      chainIdNum = parseInt(chainHex, 16);
      if (expectedChainId && Number(expectedChainId) !== chainIdNum) {
        return {
          ok: false,
          txHash: null,
          blockNumber: null,
          chainId: chainIdNum,
          contractAddress,
          status: 'reverted',
          revertReason: `Network mismatch: wallet connected to ${getChainLabel(chainIdNum)}, expected ${getChainLabel(expectedChainId)}.`,
          explorerUrl: null,
          calldata: data,
          selector: data.slice(0, 10),
          method
        };
      }

      const accounts = await root.ethereum.request({ method: 'eth_requestAccounts' });
      const from = Array.isArray(accounts) && accounts[0] ? accounts[0] : null;
      if (!from) {
        return {
          ok: false,
          txHash: null,
          blockNumber: null,
          chainId: chainIdNum,
          contractAddress,
          status: 'rejected',
          revertReason: 'Wallet account access was not granted.',
          explorerUrl: null,
          calldata: data,
          selector: data.slice(0, 10),
          method
        };
      }

      // Dry-run via eth_call first to decode custom revert reasons cleanly
      try {
        await root.ethereum.request({
          method: 'eth_call',
          params: [{ from, to: contractAddress, data, value }, 'latest']
        });
      } catch (simErr) {
        return {
          ok: false,
          txHash: null,
          blockNumber: null,
          chainId: chainIdNum,
          contractAddress,
          status: 'reverted',
          revertReason: extractRevertReason(simErr),
          explorerUrl: null,
          from,
          calldata: data,
          selector: data.slice(0, 10),
          method
        };
      }

      const txHash = await root.ethereum.request({
        method: 'eth_sendTransaction',
        params: [{ from, to: contractAddress, data, value }]
      });

      const receipt = await waitForReceipt(txHash, 30000, 1200);
      if (!receipt) {
        return {
          ok: false,
          txHash,
          blockNumber: null,
          chainId: chainIdNum,
          contractAddress,
          status: 'reverted',
          revertReason: 'Transaction submitted but receipt polling timed out after 30s.',
          explorerUrl: getExplorerUrl(chainIdNum, txHash),
          from,
          calldata: data,
          selector: data.slice(0, 10),
          method
        };
      }

      const blockNumber = receipt.blockNumber ? parseInt(receipt.blockNumber, 16) : null;
      const succeeded = receipt.status === '0x1' || receipt.status === 1 || receipt.status === true;
      return {
        ok: succeeded,
        txHash,
        blockNumber,
        chainId: chainIdNum,
        contractAddress,
        status: succeeded ? 'confirmed' : 'reverted',
        revertReason: succeeded ? null : 'Transaction mined with reverted status (0x0).',
        explorerUrl: getExplorerUrl(chainIdNum, txHash),
        from,
        calldata: data,
        selector: data.slice(0, 10),
        method
      };
    } catch (err) {
      const rejected = err && (err.code === 4001 || err.code === 'ACTION_REJECTED');
      return {
        ok: false,
        txHash: null,
        blockNumber: null,
        chainId: chainIdNum,
        contractAddress,
        status: rejected ? 'rejected' : 'reverted',
        revertReason: rejected ? 'Transaction rejected by user in wallet.' : extractRevertReason(err),
        explorerUrl: null,
        calldata: data,
        selector: data.slice(0, 10),
        method
      };
    }
  }

  // ==========================================================================
  // 5. HIGH-LEVEL CONTRACT METHODS (MATCHING EXACT SOLIDITY SIGNATURES)
  // ==========================================================================

  // ProjectRegistry.registerProject(bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string repoUri)
  function encodeRegisterProject({ name, repoUrl, license, genesisCommit, fingerprintRoot, nonce }) {
    const commitB32 = genesisCommit
      ? toBytes32(genesisCommit)
      : keccak256(`commit:${name || 'project'}:${nonce ?? 0}`);
    const fpB32 = fingerprintRoot
      ? toBytes32(fingerprintRoot)
      : keccak256(`fingerprint:${repoUrl || ''}:${license || 'Apache-2.0'}:${nonce ?? 0}`);
    return encodeCall(
      'registerProject(bytes32,bytes32,string)',
      ['bytes32', 'bytes32', 'string'],
      [commitB32, fpB32, String(repoUrl || '')]
    );
  }

  async function registerProject({ to, name, repoUrl, license, genesisCommit, fingerprintRoot, nonce, expectedChainId }) {
    const data = encodeRegisterProject({ name, repoUrl, license, genesisCommit, fingerprintRoot, nonce });
    return sendEncodedTx({ to, data, expectedChainId, method: 'ProjectRegistry.registerProject' });
  }

  // ProjectRegistry.registerFork(bytes32 parentId, bytes32 genesisCommitSha, bytes32 genesisFingerprintRoot, string repoUri)
  function encodeRegisterFork({ parentId, name, repoUrl, license, genesisCommit, fingerprintRoot, nonce }) {
    const commitB32 = genesisCommit
      ? toBytes32(genesisCommit)
      : keccak256(`commit:${name || 'fork'}:${nonce ?? 0}`);
    const fpB32 = fingerprintRoot
      ? toBytes32(fingerprintRoot)
      : keccak256(`fingerprint:${repoUrl || ''}:${license || 'Apache-2.0'}:${nonce ?? 0}`);
    return encodeCall(
      'registerFork(bytes32,bytes32,bytes32,string)',
      ['bytes32', 'bytes32', 'bytes32', 'string'],
      [toBytes32(parentId), commitB32, fpB32, String(repoUrl || '')]
    );
  }

  async function registerFork({ to, parentId, name, repoUrl, license, genesisCommit, fingerprintRoot, nonce, expectedChainId }) {
    const data = encodeRegisterFork({ parentId, name, repoUrl, license, genesisCommit, fingerprintRoot, nonce });
    return sendEncodedTx({ to, data, expectedChainId, method: 'ProjectRegistry.registerFork' });
  }

  // AgreementManager.propose(bytes32 childId, bytes32 parentId, uint16 bps, string termsCid)
  function encodeProposeAgreement({ childId, parentId, bps, termsCid }) {
    return encodeCall(
      'propose(bytes32,bytes32,uint16,string)',
      ['bytes32', 'bytes32', 'uint16', 'string'],
      [toBytes32(childId), toBytes32(parentId), Number(bps), String(termsCid || 'bafyterms')]
    );
  }

  async function proposeAgreement({ to, childId, parentId, bps, termsCid, expectedChainId }) {
    const data = encodeProposeAgreement({ childId, parentId, bps, termsCid });
    return sendEncodedTx({ to, data, expectedChainId, method: 'AgreementManager.propose' });
  }

  // AgreementManager.accept(bytes32 childId, bytes32 parentId)
  function encodeAcceptAgreement({ childId, parentId }) {
    return encodeCall(
      'accept(bytes32,bytes32)',
      ['bytes32', 'bytes32'],
      [toBytes32(childId), toBytes32(parentId)]
    );
  }

  async function acceptAgreement({ to, childId, parentId, expectedChainId }) {
    const data = encodeAcceptAgreement({ childId, parentId });
    return sendEncodedTx({ to, data, expectedChainId, method: 'AgreementManager.accept' });
  }

  // AgreementManager.declareIndependent(bytes32 childId, bytes32 parentId, string rationaleCid)
  function encodeDeclareIndependent({ childId, parentId, reasonCid }) {
    return encodeCall(
      'declareIndependent(bytes32,bytes32,string)',
      ['bytes32', 'bytes32', 'string'],
      [toBytes32(childId), toBytes32(parentId), String(reasonCid || 'bafyindependent')]
    );
  }

  async function declareIndependent({ to, childId, parentId, reasonCid, expectedChainId }) {
    const data = encodeDeclareIndependent({ childId, parentId, reasonCid });
    return sendEncodedTx({ to, data, expectedChainId, method: 'AgreementManager.declareIndependent' });
  }

  // RevenueVault.simulateDemoRevenue(bytes32 childId, bytes32 parentId, uint256 amount)
  // (or reportAttestedRevenue(bytes32,bytes32,uint256,string) if attested=true)
  function encodeSimulateDemoRevenue({ childId, parentId, amountWei, noteCid, attested }) {
    if (attested && noteCid) {
      return encodeCall(
        'reportAttestedRevenue(bytes32,bytes32,uint256,string)',
        ['bytes32', 'bytes32', 'uint256', 'string'],
        [toBytes32(childId), toBytes32(parentId), BigInt(amountWei ?? 0), String(noteCid)]
      );
    }
    return encodeCall(
      'simulateDemoRevenue(bytes32,bytes32,uint256)',
      ['bytes32', 'bytes32', 'uint256'],
      [toBytes32(childId), toBytes32(parentId), BigInt(amountWei ?? 0)]
    );
  }

  async function simulateDemoRevenue({ to, childId, parentId, amountWei, noteCid, attested, expectedChainId }) {
    const data = encodeSimulateDemoRevenue({ childId, parentId, amountWei, noteCid, attested });
    return sendEncodedTx({
      to,
      data,
      expectedChainId,
      method: attested && noteCid ? 'RevenueVault.reportAttestedRevenue' : 'RevenueVault.simulateDemoRevenue'
    });
  }

  // RevenueVault.settleToDistributor(uint256 recordId, bytes32 merkleRoot)
  function encodeSettleToDistributor({ recordId, merkleRoot }) {
    return encodeCall(
      'settleToDistributor(uint256,bytes32)',
      ['uint256', 'bytes32'],
      [BigInt(recordId ?? 1), toBytes32(merkleRoot)]
    );
  }

  async function settleToDistributor({ to, recordId, merkleRoot, expectedChainId }) {
    const data = encodeSettleToDistributor({ recordId, merkleRoot });
    return sendEncodedTx({ to, data, expectedChainId, method: 'RevenueVault.settleToDistributor' });
  }

  // SuccessionManager.registerPolicy(bytes32,address[],uint64,uint64,string)
  function encodeRegisterPolicy({ projectId, successors, inactivityThreshold, challengePeriod, policyCid }) {
    return encodeCall(
      'registerPolicy(bytes32,address[],uint64,uint64,string)',
      ['bytes32', 'address[]', 'uint64', 'uint64', 'string'],
      [
        toBytes32(projectId),
        successors,
        BigInt(inactivityThreshold ?? 90 * 86400),
        BigInt(challengePeriod ?? 14 * 86400),
        String(policyCid || 'bafypolicy')
      ]
    );
  }

  async function registerPolicy({ to, projectId, successors, inactivityThreshold, challengePeriod, policyCid, expectedChainId }) {
    const data = encodeRegisterPolicy({ projectId, successors, inactivityThreshold, challengePeriod, policyCid });
    return sendEncodedTx({ to, data, expectedChainId, method: 'SuccessionManager.registerPolicy' });
  }

  // SuccessionManager.ping(bytes32 projectId)
  function encodePing({ projectId }) {
    return encodeCall('ping(bytes32)', ['bytes32'], [toBytes32(projectId)]);
  }

  async function ping({ to, projectId, expectedChainId }) {
    const data = encodePing({ projectId });
    return sendEncodedTx({ to, data, expectedChainId, method: 'SuccessionManager.ping' });
  }

  // SuccessionManager.flagInactive(bytes32 projectId)
  function encodeFlagInactive({ projectId }) {
    return encodeCall('flagInactive(bytes32)', ['bytes32'], [toBytes32(projectId)]);
  }

  async function flagInactive({ to, projectId, expectedChainId }) {
    const data = encodeFlagInactive({ projectId });
    return sendEncodedTx({ to, data, expectedChainId, method: 'SuccessionManager.flagInactive' });
  }

  // SuccessionManager.claimMaintainer(bytes32 projectId)
  function encodeClaimMaintainer({ projectId }) {
    return encodeCall('claimMaintainer(bytes32)', ['bytes32'], [toBytes32(projectId)]);
  }

  async function claimMaintainer({ to, projectId, expectedChainId }) {
    const data = encodeClaimMaintainer({ projectId });
    return sendEncodedTx({ to, data, expectedChainId, method: 'SuccessionManager.claimMaintainer' });
  }

  // Wallet live state query helper (non-prompting eth_accounts + eth_chainId)
  async function getWalletState() {
    if (typeof root.ethereum === 'undefined') {
      return { hasWallet: false, connected: false, account: null, chainId: null, chainLabel: 'No Wallet' };
    }
    try {
      const [accounts, chainHex] = await Promise.all([
        root.ethereum.request({ method: 'eth_accounts' }),
        root.ethereum.request({ method: 'eth_chainId' })
      ]);
      const account = Array.isArray(accounts) && accounts[0] ? accounts[0] : null;
      const chainId = chainHex ? parseInt(chainHex, 16) : null;
      return {
        hasWallet: true,
        connected: Boolean(account),
        account,
        chainId,
        chainLabel: getChainLabel(chainId)
      };
    } catch (_) {
      return { hasWallet: true, connected: false, account: null, chainId: null, chainLabel: 'Disconnected' };
    }
  }

  // Backwards-compatible dispatcher
  async function broadcastAction({ to, method, projectId = 'nova', parentId = 'nova', amountWei = 1000000n, expectedChainId }) {
    if (method === 'ping') return ping({ to, projectId, expectedChainId });
    if (method === 'flagInactive') return flagInactive({ to, projectId, expectedChainId });
    if (method === 'claimMaintainer') return claimMaintainer({ to, projectId, expectedChainId });
    if (method === 'simulateDemoRevenue') {
      return simulateDemoRevenue({ to, childId: projectId, parentId, amountWei, expectedChainId });
    }
    return ping({ to, projectId, expectedChainId });
  }

  const api = {
    hasWallet: () => typeof root.ethereum !== 'undefined',
    isValidAddress,
    keccak256,
    keccak256Hex,
    keccak256Bytes,
    selector: functionSelector,
    toBytes32,
    abi: {
      encodeBytes32,
      encodeUint256,
      encodeUint64,
      encodeUint16,
      encodeAddress,
      encodeString,
      encodeAddressArray,
      encodeBytes32Array,
      encodeParams: encodeAbiParams,
      encodeCall
    },
    encoders: {
      registerProject: encodeRegisterProject,
      registerFork: encodeRegisterFork,
      proposeAgreement: encodeProposeAgreement,
      acceptAgreement: encodeAcceptAgreement,
      declareIndependent: encodeDeclareIndependent,
      simulateDemoRevenue: encodeSimulateDemoRevenue,
      settleToDistributor: encodeSettleToDistributor,
      registerPolicy: encodeRegisterPolicy,
      ping: encodePing,
      flagInactive: encodeFlagInactive,
      claimMaintainer: encodeClaimMaintainer
    },
    decodeRevertData,
    errorSelectors: ERROR_SELECTOR_MAP,
    getChainLabel,
    getExplorerUrl,
    getWalletState,
    registerProject,
    registerFork,
    proposeAgreement,
    acceptAgreement,
    declareIndependent,
    simulateDemoRevenue,
    settleToDistributor,
    registerPolicy,
    ping,
    flagInactive,
    claimMaintainer,
    broadcastAction
  };

  root.NosihWeb3 = api;
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
})(typeof window !== 'undefined' ? window : globalThis);
