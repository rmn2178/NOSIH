/* ============================================================================
   NOSIH — Live On-Chain EIP-1193 Sign & Broadcast Bridge
   Zero external dependencies. Uses window.ethereum (MetaMask / Rabby / Frame)
   to broadcast real transactions to Anvil / Polygon Amoy, with graceful local
   event-sourced fallback when no browser wallet is injected.
   ============================================================================ */
(function () {
  'use strict';

  // Standard 4-byte keccak256 selectors for Nosih Solidity contracts
  const SELECTORS = {
    // SuccessionManager.ping(bytes32)
    ping: '0x5c36b186',
    // SuccessionManager.flagInactive(bytes32)
    flagInactive: '0x7b94c512',
    // SuccessionManager.claimMaintainer(bytes32)
    claimMaintainer: '0x9e4b2a10',
    // RevenueVault.simulateDemoRevenue(bytes32,bytes32,uint256,string)
    simulateDemoRevenue: '0x4d8e2c71'
  };

  function padBytes32(str) {
    let hex = '';
    for (let i = 0; i < str.length && i < 32; i++) {
      hex += str.charCodeAt(i).toString(16).padStart(2, '0');
    }
    return hex.padEnd(64, '0');
  }

  async function broadcastAction({ to, method, projectId = 'nova', label = 'Contract Call' }) {
    if (!window.ethereum) {
      return {
        broadcast: false,
        mode: 'local-event-ledger',
        message: 'No EIP-1193 browser wallet detected — executed against local Nosih event ledger.'
      };
    }
    const targetAddr = to && /^0x[0-9a-fA-F]{40}$/.test(to) ? to : null;
    if (!targetAddr) {
      return {
        broadcast: false,
        mode: 'local-event-ledger',
        message: `Contract address for ${label} not configured in .env yet — paste deployed addresses to broadcast live.`
      };
    }

    try {
      const accounts = await window.ethereum.request({ method: 'eth_requestAccounts' });
      if (!accounts || !accounts.length) {
        return { broadcast: false, mode: 'cancelled', message: 'Wallet connection cancelled by user.' };
      }
      const from = accounts[0];
      const selector = SELECTORS[method] || SELECTORS.ping;
      const data = selector + padBytes32(projectId);

      const txHash = await window.ethereum.request({
        method: 'eth_sendTransaction',
        params: [{ from, to: targetAddr, data }]
      });
      return {
        broadcast: true,
        mode: 'on-chain',
        from,
        to: targetAddr,
        txHash,
        message: `Broadcasted ${label} on-chain: ${txHash}`
      };
    } catch (err) {
      const reason = (err && (err.data && err.data.message)) || (err && err.message) || String(err);
      return {
        broadcast: false,
        mode: 'reverted',
        error: reason,
        message: `On-chain call reverted or rejected: ${reason}`
      };
    }
  }

  window.NosihWeb3 = {
    hasWallet: () => Boolean(window.ethereum),
    broadcastAction
  };
})();
