//! Builds deterministic, cryptographically verifiable `.nosihbundle` ZIP archives.

use anyhow::{Context, Result};
use chrono::Utc;
use nosih_core::graph::GraphState;
use nosih_core::types::EventEnvelope;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::collections::BTreeMap;
use std::io::{Cursor, Write};
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

/// Manifest embedded as `manifest.json` inside every `.nosihbundle` archive.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BundleManifest {
    pub schema_version: String,
    pub project_name: String,
    pub generated_at: String,
    pub state_root: String,
    pub node_count: usize,
    pub edge_count: usize,
    pub event_count: usize,
    /// Sorted map of archive-relative path -> lowercase hex SHA-256.
    pub files: BTreeMap<String, String>,
    /// Deterministic SHA-256 over sorted `<path>:<sha256>\n` entries of `files`.
    pub bundle_root_hash: String,
}

/// Compute lowercase hex SHA-256 digest of bytes.
pub fn sha256_hex(bytes: &[u8]) -> String {
    let mut hasher = Sha256::new();
    hasher.update(bytes);
    hex::encode(hasher.finalize())
}

/// Compute `bundleRootHash` over a sorted map of `(path -> sha256_hex)`.
pub fn compute_bundle_root_hash(files: &BTreeMap<String, String>) -> String {
    let mut hasher = Sha256::new();
    hasher.update(b"nosih-bundle-root-v1\n");
    for (path, digest) in files {
        hasher.update(path.as_bytes());
        hasher.update(b":");
        hasher.update(digest.as_bytes());
        hasher.update(b"\n");
    }
    hex::encode(hasher.finalize())
}

/// Produce an in-memory `.nosihbundle` ZIP archive containing:
/// - `manifest.json`
/// - `graph/graph.json`
/// - `graph/graph.graphml`
/// - `graph/family.mmd`
/// - `events/events.ndjson`
/// - `events/events.csv`
/// - `verify/README.md`
/// - `verify/verify.sh`
pub fn build_lineage_bundle(
    state: &GraphState,
    events: &[EventEnvelope],
    project_name: &str,
) -> Result<Vec<u8>> {
    let mut sorted_events: Vec<EventEnvelope> = events.to_vec();
    sorted_events.sort_by(|a, b| {
        a.timestamp
            .cmp(&b.timestamp)
            .then_with(|| a.seq.cmp(&b.seq))
            .then_with(|| a.id.cmp(&b.id))
    });

    let graph_json =
        serde_json::to_vec_pretty(state).context("failed to serialize GraphState to JSON")?;
    let graph_graphml = render_graphml(state).into_bytes();
    let family_mmd = render_mermaid(state, project_name).into_bytes();
    let events_ndjson = render_events_ndjson(&sorted_events)?.into_bytes();
    let events_csv = render_events_csv(&sorted_events).into_bytes();
    let verify_readme = render_verify_readme(project_name).into_bytes();
    let verify_sh = render_verify_sh().into_bytes();

    // Collect payload files in sorted order
    let mut payload_files: BTreeMap<String, Vec<u8>> = BTreeMap::new();
    payload_files.insert("events/events.csv".to_string(), events_csv);
    payload_files.insert("events/events.ndjson".to_string(), events_ndjson);
    payload_files.insert("graph/family.mmd".to_string(), family_mmd);
    payload_files.insert("graph/graph.graphml".to_string(), graph_graphml);
    payload_files.insert("graph/graph.json".to_string(), graph_json);
    payload_files.insert("verify/README.md".to_string(), verify_readme);
    payload_files.insert("verify/verify.sh".to_string(), verify_sh);

    let mut file_hashes: BTreeMap<String, String> = BTreeMap::new();
    for (path, bytes) in &payload_files {
        file_hashes.insert(path.clone(), sha256_hex(bytes));
    }
    let bundle_root_hash = compute_bundle_root_hash(&file_hashes);

    let manifest = BundleManifest {
        schema_version: "nosih.bundle.v1".to_string(),
        project_name: project_name.to_string(),
        generated_at: Utc::now().to_rfc3339(),
        state_root: state.state_root(),
        node_count: state.nodes.len(),
        edge_count: state.edges.len(),
        event_count: sorted_events.len(),
        files: file_hashes,
        bundle_root_hash,
    };
    let manifest_bytes =
        serde_json::to_vec_pretty(&manifest).context("failed to serialize manifest.json")?;

    let cursor = Cursor::new(Vec::new());
    let mut zip = ZipWriter::new(cursor);
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    zip.start_file("manifest.json", options)
        .context("failed to start manifest.json in zip")?;
    zip.write_all(&manifest_bytes)?;

    for (path, bytes) in &payload_files {
        let file_opts = if path.ends_with(".sh") {
            options.unix_permissions(0o755)
        } else {
            options
        };
        zip.start_file(path.as_str(), file_opts)
            .with_context(|| format!("failed to start {} in zip", path))?;
        zip.write_all(bytes)?;
    }

    let finished = zip.finish().context("failed to finalize .nosihbundle zip")?;
    Ok(finished.into_inner())
}

fn xml_escape(s: &str) -> String {
    s.replace('&', "&amp;")
        .replace('<', "&lt;")
        .replace('>', "&gt;")
        .replace('"', "&quot;")
        .replace('\'', "&apos;")
}

fn render_graphml(state: &GraphState) -> String {
    let mut out = String::new();
    out.push_str(r#"<?xml version="1.0" encoding="UTF-8"?>"#);
    out.push('\n');
    out.push_str(r#"<graphml xmlns="http://graphml.graphdrawing.org/xmlns">"#);
    out.push('\n');
    out.push_str(r#"  <key id="d0" for="node" attr.name="label" attr.type="string"/>"#);
    out.push('\n');
    out.push_str(r#"  <key id="d1" for="node" attr.name="node_type" attr.type="string"/>"#);
    out.push('\n');
    out.push_str(r#"  <key id="d2" for="node" attr.name="trust_level" attr.type="string"/>"#);
    out.push('\n');
    out.push_str(r#"  <key id="d3" for="edge" attr.name="edge_type" attr.type="string"/>"#);
    out.push('\n');
    out.push_str(r#"  <key id="d4" for="edge" attr.name="trust_level" attr.type="string"/>"#);
    out.push('\n');
    out.push_str(r#"  <graph id="nosih_lineage" edgedefault="directed">"#);
    out.push('\n');

    for node in state.nodes.values() {
        out.push_str(&format!("    <node id=\"{}\">\n", xml_escape(&node.id)));
        out.push_str(&format!(
            "      <data key=\"d0\">{}</data>\n",
            xml_escape(&node.label)
        ));
        out.push_str(&format!(
            "      <data key=\"d1\">{:?}</data>\n",
            node.node_type
        ));
        out.push_str(&format!(
            "      <data key=\"d2\">{:?}</data>\n",
            node.trust_level
        ));
        out.push_str("    </node>\n");
    }

    for edge in state.edges.values() {
        out.push_str(&format!(
            "    <edge id=\"{}\" source=\"{}\" target=\"{}\">\n",
            xml_escape(&edge.id),
            xml_escape(&edge.from),
            xml_escape(&edge.to)
        ));
        out.push_str(&format!(
            "      <data key=\"d3\">{:?}</data>\n",
            edge.edge_type
        ));
        out.push_str(&format!(
            "      <data key=\"d4\">{:?}</data>\n",
            edge.trust_level
        ));
        out.push_str("    </edge>\n");
    }

    out.push_str("  </graph>\n</graphml>\n");
    out
}

fn sanitize_mermaid_id(id: &str) -> String {
    id.chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '_' })
        .collect()
}

fn render_mermaid(state: &GraphState, project_name: &str) -> String {
    let mut out = String::new();
    out.push_str(&format!("%% NOSIH Lineage Family Diagram: {}\n", project_name));
    out.push_str("graph TD\n");

    for node in state.nodes.values() {
        let mid = sanitize_mermaid_id(&node.id);
        let safe_label = node.label.replace('"', "'");
        out.push_str(&format!(
            "    {}[\"{} ({:?})\"]\n",
            mid, safe_label, node.trust_level
        ));
    }

    for edge in state.edges.values() {
        let from_id = sanitize_mermaid_id(&edge.from);
        let to_id = sanitize_mermaid_id(&edge.to);
        out.push_str(&format!(
            "    {} -->|\"{:?}\"| {}\n",
            from_id, edge.edge_type, to_id
        ));
    }

    out
}

fn render_events_ndjson(events: &[EventEnvelope]) -> Result<String> {
    let mut out = String::new();
    for ev in events {
        out.push_str(&serde_json::to_string(ev)?);
        out.push('\n');
    }
    Ok(out)
}

fn csv_escape(s: &str) -> String {
    let safe = if s.starts_with(['=', '+', '-', '@', '\t', '\r']) {
        format!("'{s}")
    } else {
        s.to_string()
    };
    if safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r') {
        format!("\"{}\"", safe.replace('"', "\"\""))
    } else {
        safe
    }
}

fn render_events_csv(events: &[EventEnvelope]) -> String {
    let mut out = String::from(
        "seq,id,timestamp,event_type,source,trust_level,actor_id,subject_id,tx_hash,summary\n",
    );
    for ev in events {
        let row = [
            ev.seq.to_string(),
            csv_escape(&ev.id),
            ev.timestamp.to_string(),
            csv_escape(&format!("{:?}", ev.event_type)),
            csv_escape(&format!("{:?}", ev.source)),
            csv_escape(&format!("{:?}", ev.trust_level)),
            csv_escape(&ev.actor_id),
            csv_escape(&ev.subject_id),
            csv_escape(ev.tx_hash.as_deref().unwrap_or("")),
            csv_escape(&ev.summary),
        ]
        .join(",");
        out.push_str(&row);
        out.push('\n');
    }
    out
}

fn render_verify_readme(project_name: &str) -> String {
    format!(
        "# NOSIH Lineage Bundle Verification ({project_name})\n\n\
        This `.nosihbundle` archive is a self-contained, cryptographically verifiable export of \
        the NOSIH lineage graph and append-only event log.\n\n\
        ## Contents\n\
        - `manifest.json` — SHA-256 digest of every file plus deterministic `bundleRootHash` and `stateRoot`.\n\
        - `graph/graph.json` — Full materialized `GraphState`.\n\
        - `graph/graph.graphml` — Standard GraphML representation for Gephi/Cytoscape/NetworkX.\n\
        - `graph/family.mmd` — Mermaid diagram of the lineage family.\n\
        - `events/events.ndjson` — Canonical newline-delimited JSON event log.\n\
        - `events/events.csv` — Spreadsheet-ready event table.\n\
        - `verify/verify.sh` — Offline shell verifier.\n\n\
        ## Offline Verification\n\
        Using the NOSIH CLI:\n\
        ```sh\n\
        nosih verify <bundle.nosihbundle>\n\
        ```\n\n\
        Or after unzipping this archive:\n\
        ```sh\n\
        sh verify/verify.sh\n\
        ```\n"
    )
}

fn render_verify_sh() -> String {
    r#"#!/usr/bin/env sh
set -eu

if [ ! -f "manifest.json" ]; then
  echo "ERROR: run verify/verify.sh from the extracted bundle root containing manifest.json" >&2
  exit 1
fi

if command -v python3 >/dev/null 2>&1; then
  python3 - <<'PY'
import hashlib, json, sys

with open("manifest.json", "r", encoding="utf-8") as f:
    manifest = json.load(f)

files = manifest.get("files", {})
root_hasher = hashlib.sha256()
root_hasher.update(b"nosih-bundle-root-v1\n")

failed = False
for path in sorted(files.keys()):
    expected = files[path]
    with open(path, "rb") as fh:
        actual = hashlib.sha256(fh.read()).hexdigest()
    if actual != expected:
        print(f"FAIL: {path} expected={expected} actual={actual}", file=sys.stderr)
        failed = True
    else:
        print(f"OK:   {path}")
    root_hasher.update(f"{path}:{expected}\n".encode("utf-8"))

computed_root = root_hasher.hexdigest()
if computed_root != manifest.get("bundleRootHash"):
    print(f"FAIL: bundleRootHash expected={manifest.get('bundleRootHash')} actual={computed_root}", file=sys.stderr)
    failed = True
else:
    print(f"OK:   bundleRootHash={computed_root}")

sys.exit(1 if failed else 0)
PY
else
  echo "ERROR: python3 is required for standalone verify.sh (or use 'nosih verify <bundle>')" >&2
  exit 1
fi
"#
    .to_string()
}
