#!/usr/bin/env bash
set -euo pipefail

# Verify a .nosihbundle file using the `nosih` binary, falling back to a Python/jq SHA-256 verifier.
#
# Usage:
#   ./scripts/verify-bundle.sh <path/to/file.nosihbundle>

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <path/to/file.nosihbundle>" >&2
  exit 1
fi

BUNDLE_PATH="$1"

if [[ ! -f "${BUNDLE_PATH}" ]]; then
  echo "Error: bundle file not found: ${BUNDLE_PATH}" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

# 1. Prefer the compiled `nosih` binary if available in PATH or local build targets.
if command -v nosih >/dev/null 2>&1; then
  exec nosih verify "${BUNDLE_PATH}"
elif [[ -x "${REPO_ROOT}/target/release/nosih" ]]; then
  exec "${REPO_ROOT}/target/release/nosih" verify "${BUNDLE_PATH}"
elif [[ -x "${REPO_ROOT}/target/debug/nosih" ]]; then
  exec "${REPO_ROOT}/target/debug/nosih" verify "${BUNDLE_PATH}"
fi

echo "Notice: 'nosih' binary not found in PATH; running fallback SHA-256 verifier..." >&2

# 2. Fallback verifier using Python 3 (supports JSON bundles as well as tar/zip archives with manifest.json).
if command -v python3 >/dev/null 2>&1; then
  python3 - "${BUNDLE_PATH}" << 'PYEOF'
import hashlib
import json
import sys
import tarfile
import zipfile

bundle_path = sys.argv[1]

def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

with open(bundle_path, "rb") as f:
    raw = f.read()

bundle_digest = sha256_bytes(raw)
print(f"Bundle file: {bundle_path}")
print(f"Bundle SHA-256: {bundle_digest}")

def verify_manifest(manifest: dict, reader):
    entries = manifest.get("files") or manifest.get("artifacts") or {}
    checked = 0
    failures = 0

    if isinstance(entries, dict):
        for path, expected_raw in sorted(entries.items()):
            expected = str(expected_raw or "").lower().removeprefix("sha256:")
            if not path or not expected:
                continue
            data = reader(path)
            if data is None:
                print(f"[FAIL] Missing entry in archive: {path}", file=sys.stderr)
                failures += 1
                continue
            actual = sha256_bytes(data)
            checked += 1
            if actual != expected:
                print(f"[FAIL] {path}: expected {expected}, got {actual}", file=sys.stderr)
                failures += 1
            else:
                print(f"[OK]   {path}")

        expected_bundle_root = (manifest.get("bundleRootHash") or manifest.get("bundle_root_hash") or "").lower().removeprefix("sha256:")
        if expected_bundle_root:
            h = hashlib.sha256()
            h.update(b"nosih-bundle-root-v1\n")
            for path in sorted(entries.keys()):
                h.update(f"{path}:{str(entries[path]).lower().removeprefix('sha256:')}\n".encode("utf-8"))
            actual_bundle_root = h.hexdigest()
            checked += 1
            if actual_bundle_root != expected_bundle_root:
                print(f"[FAIL] bundleRootHash: expected {expected_bundle_root}, got {actual_bundle_root}", file=sys.stderr)
                failures += 1
            else:
                print("[OK]   bundleRootHash")
    elif isinstance(entries, list):
        for item in entries:
            if not isinstance(item, dict):
                continue
            path = item.get("path") or item.get("name")
            expected = (item.get("sha256") or item.get("hash") or "").lower().removeprefix("sha256:")
            if not path or not expected:
                continue
            data = reader(path)
            if data is None:
                print(f"[FAIL] Missing entry in archive: {path}", file=sys.stderr)
                failures += 1
                continue
            actual = sha256_bytes(data)
            checked += 1
            if actual != expected:
                print(f"[FAIL] {path}: expected {expected}, got {actual}", file=sys.stderr)
                failures += 1
            else:
                print(f"[OK]   {path}")

    # Optional self-contained payload digest check for JSON bundles.
    payload = manifest.get("payload")
    expected_root = (manifest.get("payload_sha256") or manifest.get("sha256") or "").lower().removeprefix("sha256:")
    if payload is not None and expected_root:
        canonical = json.dumps(payload, sort_keys=True, separators=(",", ":")).encode("utf-8")
        actual_root = sha256_bytes(canonical)
        checked += 1
        if actual_root != expected_root:
            print(f"[FAIL] payload: expected {expected_root}, got {actual_root}", file=sys.stderr)
            failures += 1
        else:
            print("[OK]   payload")

    if failures > 0:
        sys.exit(1)
    if checked == 0:
        print("[OK]   Bundle structure is valid (no per-entry digests listed).")
    else:
        print(f"[PASS] Verified {checked} SHA-256 digest(s).")

# Try ZIP archive
if zipfile.is_zipfile(bundle_path):
    with zipfile.ZipFile(bundle_path, "r") as zf:
        names = set(zf.namelist())
        if "manifest.json" not in names:
            print("[FAIL] ZIP bundle is missing manifest.json", file=sys.stderr)
            sys.exit(1)
        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        verify_manifest(manifest, lambda p: zf.read(p) if p in names else None)
    sys.exit(0)

# Try TAR archive
if tarfile.is_tarfile(bundle_path):
    with tarfile.open(bundle_path, "r:*") as tf:
        members = {m.name.lstrip("./"): m for m in tf.getmembers() if m.isfile()}
        if "manifest.json" not in members:
            print("[FAIL] TAR bundle is missing manifest.json", file=sys.stderr)
            sys.exit(1)
        manifest = json.loads(tf.extractfile(members["manifest.json"]).read().decode("utf-8"))
        def read_tar(p):
            key = p.lstrip("./")
            return tf.extractfile(members[key]).read() if key in members else None
        verify_manifest(manifest, read_tar)
    sys.exit(0)

# Try raw JSON bundle
try:
    manifest = json.loads(raw.decode("utf-8"))
    if not isinstance(manifest, dict):
        raise ValueError("Top-level JSON must be an object")
    verify_manifest(manifest, lambda _: None)
    sys.exit(0)
except Exception as exc:
    print(f"[FAIL] Unrecognized or invalid bundle format: {exc}", file=sys.stderr)
    sys.exit(1)
PYEOF
  exit $?
fi

# 3. Minimal jq + shasum/sha256sum fallback if Python 3 is unavailable.
if command -v jq >/dev/null 2>&1; then
  if command -v sha256sum >/dev/null 2>&1; then
    HASH_CMD=(sha256sum)
  elif command -v shasum >/dev/null 2>&1; then
    HASH_CMD=(shasum -a 256)
  else
    echo "Error: neither sha256sum nor shasum is installed." >&2
    exit 1
  fi
  echo "Bundle SHA-256: $("${HASH_CMD[@]}" "${BUNDLE_PATH}" | awk '{print $1}')"
  jq -e 'type == "object"' "${BUNDLE_PATH}" >/dev/null
  echo "[OK] Valid JSON bundle structure."
  exit 0
fi

echo "Error: 'nosih', 'python3', and 'jq' were not found; cannot verify bundle." >&2
exit 1
