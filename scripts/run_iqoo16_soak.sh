#!/usr/bin/env bash
# NOSIH iQOO 16 (SM8975) Multi-Hour Sustained Soak Runner
# Launches the compiled zero-dependency Rust `nosih-iqoo16-bench` harness with
# O(1) constant memory streaming JSONL telemetry for 4-12+ hour NPU/GPU/CPU runs.
set -euo pipefail

usage() {
  cat <<'EOF'
Usage: run_iqoo16_soak.sh [HOURS] [MODE] [OUT_FILE] [EXTRA_ARGS...]

Arguments:
  HOURS       Positive soak duration in hours (default: 4)
  MODE        Soak mode: auto | npu | gpu | cpu | matrix (default: matrix)
  OUT_FILE    Output JSONL path (default: <repo>/iqoo16_soak_<HOURS>h_<MODE>.jsonl)
  EXTRA_ARGS  Forwarded to `nosih-iqoo16-bench soak` (e.g. --dry-run, --adb-serial <id>)

Environment:
  INTERVAL_MS Sampling interval in milliseconds (default: 5000)
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_DIR="${CARGO_TARGET_DIR:-${REPO_ROOT}/rust/target}"
BIN="${TARGET_DIR}/release/nosih-iqoo16-bench"

HOURS="${1:-4}"
MODE="${2:-matrix}"
OUT_FILE="${3:-${REPO_ROOT}/iqoo16_soak_${HOURS}h_${MODE}.jsonl}"
INTERVAL_MS="${INTERVAL_MS:-5000}"
shift $(( $# >= 3 ? 3 : $# ))

if [[ ! "${HOURS}" =~ ^[0-9]+([.][0-9]+)?$ ]] || ! awk "BEGIN { exit !(${HOURS} > 0) }"; then
  echo "[nosih] Error: HOURS must be a positive number, got '${HOURS}'" >&2
  exit 2
fi

case "${MODE}" in
  auto|npu|gpu|cpu|matrix) ;;
  *)
    echo "[nosih] Error: invalid MODE '${MODE}' (expected auto|npu|gpu|cpu|matrix)" >&2
    exit 2
    ;;
esac

if [[ ! "${INTERVAL_MS}" =~ ^[0-9]+$ ]] || [[ "${INTERVAL_MS}" -le 0 ]]; then
  echo "[nosih] Error: INTERVAL_MS must be a positive integer, got '${INTERVAL_MS}'" >&2
  exit 2
fi

if [[ ! -x "${BIN}" ]]; then
  if ! command -v cargo >/dev/null 2>&1; then
    echo "[nosih] Error: binary not found at ${BIN} and 'cargo' is not in PATH" >&2
    exit 1
  fi
  echo "[nosih] Building release binary ${BIN}..."
  cargo build --manifest-path "${REPO_ROOT}/rust/Cargo.toml" --bin nosih-iqoo16-bench --release --offline
fi

if [[ ! -x "${BIN}" ]]; then
  echo "[nosih] Error: expected executable binary at ${BIN}" >&2
  exit 1
fi

mkdir -p "$(dirname "${OUT_FILE}")"

echo "[nosih] Starting iQOO 16 (SM8975) ${HOURS}h soak (mode=${MODE}, interval=${INTERVAL_MS}ms) -> ${OUT_FILE}"
exec "${BIN}" soak --hours "${HOURS}" --interval-ms "${INTERVAL_MS}" --mode "${MODE}" --out "${OUT_FILE}" "$@"
