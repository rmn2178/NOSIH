#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONTRACTS_DIR="${SCRIPT_DIR}/../contracts"

RPC_URL="${EVM_RPC_URL:-${RPC_URL:-http://127.0.0.1:8545}}"
# Default Anvil account #0 private key for local development only
PRIVATE_KEY="${DEPLOYER_PRIVATE_KEY:-${PRIVATE_KEY:-0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80}}"

if ! command -v forge >/dev/null 2>&1; then
  echo "Error: 'forge' (Foundry) is not installed or not in PATH." >&2
  exit 1
fi

echo "Deploying Nosih contracts to ${RPC_URL}..."
cd "${CONTRACTS_DIR}"

OUTPUT="$(
  forge script script/DeployNosih.s.sol:DeployNosih \
    --rpc-url "${RPC_URL}" \
    --private-key "${PRIVATE_KEY}" \
    --broadcast \
    -vv
)"

echo ""
echo "${OUTPUT}" | grep -E '^(# --- Nosih|[A-Z0-9_]+_ADDRESS=0x[0-9a-fA-F]{40})' || {
  echo "${OUTPUT}"
}
