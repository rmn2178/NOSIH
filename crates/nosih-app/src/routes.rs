//! Complete Axum REST API router for NOSIH + embedded UI fallback.

use crate::assets::serve_embedded_asset;
use crate::state::{resolve_demo_persona, AppState, AuthSession};
use crate::sync;
use axum::body::Bytes;
use axum::extract::{DefaultBodyLimit, Path as AxumPath, Query, Request, State};
use axum::http::{header, HeaderValue, Method, StatusCode};
use axum::middleware::{self, Next};
use axum::response::{IntoResponse, Response};
use axum::routing::{get, post};
use axum::{Json, Router};
use chrono::Utc;
use nosih_codetrace::{scan_repository, ReuseTier};
use nosih_core::archaeology::{
    build_evidence_report_md, seed_archaeology_snapshot, simulate_counterfactual,
};
use nosih_core::attribution::{
    build_merkle_distribution, compute_inherited_credit, split_revenue_bps,
};
use nosih_core::graph::{diff_states, fold_events_until};
use nosih_core::risk::compute_risk_radar;
use nosih_core::types::{EventEnvelope, EventSource, EventType, NodeType, TrustLevel, TxStatus};
use nosih_env::checker::run_all_checks;
use nosih_env::config::NosihConfig;
use nosih_env::parser::parse_env_blob;
use nosih_env::vault::{default_vault_path, save_encrypted_vault};
use nosih_export::{build_lineage_bundle, verify_bundle_bytes};
use serde::Deserialize;
use serde_json::{json, Value};
use std::sync::Arc;
use tower_http::cors::CorsLayer;
use uuid::Uuid;

const SECONDS_PER_DAY: i64 = 86_400;
const BPS_DENOMINATOR: u16 = 10_000;
const DEFAULT_INACTIVITY_DAYS: u32 = 90;

async fn security_headers(req: Request, next: Next) -> Response {
    let mut res = next.run(req).await;
    let headers = res.headers_mut();
    headers.insert(
        header::X_CONTENT_TYPE_OPTIONS,
        HeaderValue::from_static("nosniff"),
    );
    headers.insert(header::X_FRAME_OPTIONS, HeaderValue::from_static("DENY"));
    headers.insert(
        header::REFERRER_POLICY,
        HeaderValue::from_static("no-referrer"),
    );
    headers.insert(
        header::CONTENT_SECURITY_POLICY,
        HeaderValue::from_static(
            "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'; img-src 'self' data: blob:; connect-src 'self' blob:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'",
        ),
    );
    headers.insert(
        header::HeaderName::from_static("permissions-policy"),
        HeaderValue::from_static("camera=(), microphone=(), geolocation=(), payment=()"),
    );
    headers.insert(
        header::HeaderName::from_static("cross-origin-opener-policy"),
        HeaderValue::from_static("same-origin"),
    );
    headers.insert(
        header::HeaderName::from_static("cross-origin-resource-policy"),
        HeaderValue::from_static("same-origin"),
    );
    res
}

pub fn build_router(state: Arc<AppState>) -> Router {
    let cors = CorsLayer::new()
        .allow_origin([
            HeaderValue::from_static("http://127.0.0.1:7878"),
            HeaderValue::from_static("http://localhost:7878"),
            HeaderValue::from_static("http://127.0.0.1:8787"),
            HeaderValue::from_static("http://localhost:8787"),
        ])
        .allow_methods([Method::GET, Method::POST, Method::OPTIONS])
        .allow_headers([header::CONTENT_TYPE, header::AUTHORIZATION]);

    Router::new()
        .route("/api/status", get(get_status))
        .route("/api/env/paste", post(post_env_paste))
        .route("/api/env/check", post(post_env_check))
        .route("/api/auth/signin", post(post_auth_signin))
        .route("/api/auth/switch-persona", post(post_switch_persona))
        .route("/api/graph", get(get_graph))
        .route("/api/graph/diff", get(get_graph_diff))
        .route("/api/nodes/:id", get(get_node_detail))
        .route("/api/codetrace/scan", post(post_codetrace_scan))
        .route("/api/openfund/simulate", post(post_openfund_simulate))
        .route("/api/succession/action", post(post_succession_action))
        .route("/api/succession/ping", post(post_succession_ping))
        .route("/api/succession/fast-forward", post(post_succession_fast_forward))
        .route("/api/succession/flag-inactive", post(post_succession_flag_inactive))
        .route("/api/succession/claim", post(post_succession_claim))
        .route("/api/succession/activate", post(post_succession_activate))
        .route("/api/admin/rebuild-cache", post(post_rebuild_cache))
        .route("/api/export/bundle", get(get_export_bundle))
        .route("/api/export/verify", post(post_export_verify))
        .route("/api/export/attribution-pack", get(get_export_attribution_pack))
        .route("/api/archaeology/overview", get(get_archaeology_overview))
        .route("/api/archaeology/simulate", post(post_archaeology_simulate))
        .route("/api/archaeology/report", get(get_archaeology_report))
        .route("/api/registry/project", post(post_registry_project))
        .route("/api/registry/fork", post(post_registry_fork))
        .route("/api/tx/verify", post(post_tx_verify))
        .route("/api/chain/sync", post(post_chain_sync))
        .fallback(serve_embedded_asset)
        .layer(DefaultBodyLimit::max(2 * 1024 * 1024))
        .layer(middleware::from_fn(security_headers))
        .layer(cors)
        .with_state(state)
}

/// Verified transaction provenance resolved against the configured EVM RPC (or simulated locally).
struct ResolvedTxProvenance {
    source: EventSource,
    tx_status: TxStatus,
    tx_hash: Option<String>,
    block_number: Option<u64>,
    chain_id: Option<u64>,
    contract_address: Option<String>,
    trust_level: TrustLevel,
    receipt: Option<sync::TxReceiptInfo>,
    warning: Option<String>,
}

/// Resolves an optional client-submitted `tx_hash` via `sync::verify_tx_receipt`.
///
/// Never fabricates a transaction hash: if no `tx_hash` was submitted, or if the receipt is not
/// confirmed on-chain (`TxStatus::Confirmed`), the event remains `EventSource::Simulated`.
async fn resolve_tx_provenance(
    state: &Arc<AppState>,
    tx_hash: Option<&str>,
    default_sim_trust: TrustLevel,
) -> ResolvedTxProvenance {
    let cleaned = tx_hash.map(|s| s.trim()).filter(|s| !s.is_empty());
    let Some(hash) = cleaned else {
        return ResolvedTxProvenance {
            source: EventSource::Simulated,
            tx_status: TxStatus::Simulated,
            tx_hash: None,
            block_number: None,
            chain_id: None,
            contract_address: None,
            trust_level: default_sim_trust,
            receipt: None,
            warning: None,
        };
    };

    let rpc_url = state.config.read().await.blockchain.rpc_url.clone();
    let Some(rpc) = rpc_url.filter(|s| !s.trim().is_empty()) else {
        return ResolvedTxProvenance {
            source: EventSource::Simulated,
            tx_status: TxStatus::Submitted,
            tx_hash: Some(hash.to_string()),
            block_number: None,
            chain_id: None,
            contract_address: None,
            trust_level: default_sim_trust,
            receipt: None,
            warning: Some(
                "No EVM_RPC_URL configured; transaction receipt could not be verified on-chain."
                    .to_string(),
            ),
        };
    };

    match sync::verify_tx_receipt(&rpc, hash).await {
        Ok(info) => {
            if info.status == TxStatus::Confirmed {
                ResolvedTxProvenance {
                    source: EventSource::OnChain,
                    tx_status: TxStatus::Confirmed,
                    tx_hash: Some(info.tx_hash.clone()),
                    block_number: info.block_number,
                    chain_id: info.chain_id,
                    contract_address: info.contract_address.clone(),
                    trust_level: TrustLevel::L5,
                    receipt: Some(info),
                    warning: None,
                }
            } else {
                let status = info.status;
                ResolvedTxProvenance {
                    source: EventSource::Simulated,
                    tx_status: status,
                    tx_hash: Some(info.tx_hash.clone()),
                    block_number: info.block_number,
                    chain_id: info.chain_id,
                    contract_address: info.contract_address.clone(),
                    trust_level: default_sim_trust,
                    receipt: Some(info),
                    warning: Some(format!(
                        "Transaction {} has status {:?}; only confirmed receipts are marked on_chain.",
                        hash, status
                    )),
                }
            }
        }
        Err(err) => ResolvedTxProvenance {
            source: EventSource::Simulated,
            tx_status: TxStatus::Failed,
            tx_hash: None,
            block_number: None,
            chain_id: None,
            contract_address: None,
            trust_level: default_sim_trust,
            receipt: None,
            warning: Some(format!("Receipt verification failed: {}", err)),
        },
    }
}

/// `GET /api/status`
async fn get_status(State(state): State<Arc<AppState>>) -> Json<Value> {
    let stage = state.bootstrap_stage().await;
    let cfg = state.config.read().await.clone();
    let last_check = state.last_check.read().await.clone();
    let auth = state.auth.read().await.clone();
    let clock_offset_secs = *state.clock_offset_secs.read().await;
    let env_configured = *state.env_configured.read().await;
    let checks_passed = *state.checks_passed.read().await;
    let signed_in = *state.signed_in.read().await;
    let event_count = state.events.read().await.len();
    let last_synced_block = *state.last_synced_block.read().await;

    Json(json!({
        "stage": stage,
        "env_configured": env_configured,
        "checks_passed": checks_passed,
        "signed_in": signed_in,
        "demo_mode": cfg.app.demo_mode,
        "config_summary": cfg.masked_summary(),
        "missing_required": cfg.required_missing(),
        "last_check": last_check,
        "auth": auth,
        "clock_offset_secs": clock_offset_secs,
        "clock_offset_days": clock_offset_secs / SECONDS_PER_DAY,
        "event_count": event_count,
        "last_synced_block": last_synced_block
    }))
}

#[derive(Debug, Deserialize)]
struct EnvPasteRequest {
    raw_env: String,
    #[serde(default)]
    persist: bool,
}

/// `POST /api/env/paste`
async fn post_env_paste(
    State(state): State<Arc<AppState>>,
    Json(req): Json<EnvPasteRequest>,
) -> (StatusCode, Json<Value>) {
    let parsed = parse_env_blob(&req.raw_env);
    let new_cfg = NosihConfig::from_map(&parsed.entries);
    let masked = new_cfg.masked_summary();
    let missing = new_cfg.required_missing();

    let mut persisted_path: Option<String> = None;
    let mut persist_error: Option<String> = None;

    if req.persist {
        let vault_path = default_vault_path();
        match save_encrypted_vault(
            &vault_path,
            &req.raw_env,
            new_cfg.app.encryption_master_key.as_deref(),
        ) {
            Ok(()) => persisted_path = Some(vault_path.display().to_string()),
            Err(e) => persist_error = Some(e.to_string()),
        }
    }

    {
        let mut cfg_guard = state.config.write().await;
        *cfg_guard = new_cfg;
    }
    *state.env_configured.write().await = true;
    // Re-running checks is encouraged after changing env
    *state.checks_passed.write().await = false;

    let stage = state.bootstrap_stage().await;
    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "stage": stage,
            "parsed_count": parsed.entries.len(),
            "parsed_keys": masked,
            "warnings": parsed.diagnostics,
            "missing_fields": missing,
            "persisted": persisted_path.is_some(),
            "vault_path": persisted_path,
            "persist_error": persist_error
        })),
    )
}

/// `POST /api/env/check`
async fn post_env_check(State(state): State<Arc<AppState>>) -> Json<Value> {
    let cfg_snapshot = state.config.read().await.clone();
    let report = run_all_checks(&cfg_snapshot).await;

    *state.env_configured.write().await = true;
    *state.checks_passed.write().await = report.ready_for_signin;
    *state.last_check.write().await = Some(report.clone());

    let stage = state.bootstrap_stage().await;
    Json(json!({
        "ok": report.ready_for_signin,
        "stage": stage,
        "report": report
    }))
}

#[derive(Debug, Deserialize)]
struct SignInRequest {
    #[serde(default = "default_signin_mode")]
    mode: String,
    #[serde(default)]
    address: String,
    #[serde(default)]
    persona: String,
    #[serde(default)]
    message: Option<String>,
    #[serde(default)]
    signature: Option<String>,
    #[serde(default)]
    chain_id: Option<u64>,
}

fn default_signin_mode() -> String {
    "demo".to_string()
}

/// `POST /api/auth/signin`
async fn post_auth_signin(
    State(state): State<Arc<AppState>>,
    Json(req): Json<SignInRequest>,
) -> Json<Value> {
    let persona_info = if req.persona.trim().is_empty() {
        resolve_demo_persona("alice")
    } else {
        resolve_demo_persona(&req.persona)
    };

    let address = if req.address.trim().is_empty() {
        persona_info.address.clone()
    } else {
        req.address.trim().to_string()
    };

    let cfg = state.config.read().await;
    let bound_contracts_count = cfg
        .blockchain
        .contract_entries()
        .into_iter()
        .filter(|(_, _, addr)| addr.is_some())
        .count();
    let contract_binding_verified =
        cfg.app.demo_mode || bound_contracts_count > 0 || req.signature.is_some();
    drop(cfg);

    let session = AuthSession {
        signed_in: true,
        mode: req.mode,
        address,
        persona: persona_info.name,
        role: persona_info.role,
        message: req.message,
        signature: req.signature,
        chain_id: req.chain_id,
        contract_binding_verified,
        bound_contracts_count,
        signed_in_at: Some(Utc::now().to_rfc3339()),
    };

    *state.auth.write().await = session.clone();
    *state.env_configured.write().await = true;
    *state.checks_passed.write().await = true;
    *state.signed_in.write().await = true;

    let stage = state.bootstrap_stage().await;
    Json(json!({
        "ok": true,
        "stage": stage,
        "auth": session
    }))
}

#[derive(Debug, Deserialize)]
struct SwitchPersonaRequest {
    persona: String,
}

/// `POST /api/auth/switch-persona`
async fn post_switch_persona(
    State(state): State<Arc<AppState>>,
    Json(req): Json<SwitchPersonaRequest>,
) -> Json<Value> {
    let info = resolve_demo_persona(&req.persona);
    let mut auth = state.auth.write().await;
    auth.signed_in = true;
    auth.mode = "demo".to_string();
    auth.persona = info.name;
    auth.role = info.role;
    auth.address = info.address;
    auth.signed_in_at = Some(Utc::now().to_rfc3339());
    let updated = auth.clone();
    drop(auth);

    *state.signed_in.write().await = true;

    Json(json!({
        "ok": true,
        "auth": updated
    }))
}

#[derive(Debug, Deserialize)]
struct GraphQuery {
    at: Option<i64>,
    view: Option<String>,
}

/// `GET /api/graph?at=<ts>&view=<view>`
async fn get_graph(
    State(state): State<Arc<AppState>>,
    Query(query): Query<GraphQuery>,
) -> Json<Value> {
    let events = state.events.read().await.clone();
    let offset = *state.clock_offset_secs.read().await;
    let (mut graph_state, state_root) = if query.at.is_none() {
        state.latest_graph().await
    } else {
        let gs = fold_events_until(&events, query.at);
        let root = gs.state_root();
        (gs, root)
    };
    if query.at.is_none() && offset != 0 {
        if let Some(as_of) = graph_state.as_of_ts {
            graph_state.as_of_ts = Some(as_of.saturating_add(offset));
        }
    }
    let risk_radar = compute_risk_radar(&graph_state);
    let view = query.view.unwrap_or_else(|| "full".to_string());

    let filtered_events: Vec<&EventEnvelope> = match query.at {
        Some(limit) => events.iter().filter(|e| e.timestamp <= limit).collect(),
        None => events.iter().collect(),
    };

    Json(json!({
        "view": view,
        "as_of_ts": graph_state.as_of_ts,
        "state_root": state_root,
        "graph": graph_state,
        "risk_radar": risk_radar,
        "events": filtered_events
    }))
}

#[derive(Debug, Deserialize)]
struct GraphDiffQuery {
    before: Option<i64>,
    after: Option<i64>,
}

/// `GET /api/graph/diff?before=<t1>&after=<t2>`
async fn get_graph_diff(
    State(state): State<Arc<AppState>>,
    Query(query): Query<GraphDiffQuery>,
) -> Json<Value> {
    let events = state.events.read().await.clone();
    let before_state = fold_events_until(&events, query.before);
    let after_state = fold_events_until(&events, query.after);
    let diff = diff_states(&before_state, &after_state);

    Json(json!({
        "before_ts": query.before,
        "after_ts": query.after,
        "diff": diff
    }))
}

/// `GET /api/nodes/:id`
async fn get_node_detail(
    State(state): State<Arc<AppState>>,
    AxumPath(id): AxumPath<String>,
) -> Response {
    let (graph_state, _) = state.latest_graph().await;
    let events = state.events.read().await.clone();

    let Some(node) = graph_state.nodes.get(&id).cloned() else {
        return (
            StatusCode::NOT_FOUND,
            Json(json!({
                "error": "NodeNotFound",
                "message": format!("No node found with id '{}'", id)
            })),
        )
            .into_response();
    };

    let connected_edges: Vec<_> = graph_state
        .edges
        .values()
        .filter(|e| e.from == id || e.to == id)
        .cloned()
        .collect();

    let node_events: Vec<_> = events
        .iter()
        .filter(|e| e.subject_id == id || e.actor_id == id)
        .cloned()
        .collect();

    let credit_report = if matches!(node.node_type, NodeType::Project | NodeType::Fork) {
        Some(compute_inherited_credit(&graph_state, &id))
    } else {
        None
    };

    let succession = graph_state.successions.get(&id).cloned();
    let agreements: Vec<_> = graph_state
        .agreements
        .values()
        .filter(|a| a.project_id == id || a.upstream_project_id.as_deref() == Some(id.as_str()))
        .cloned()
        .collect();

    (
        StatusCode::OK,
        Json(json!({
            "node": node,
            "connected_edges": connected_edges,
            "events": node_events,
            "credit_report": credit_report,
            "succession": succession,
            "agreements": agreements
        })),
    )
        .into_response()
}

#[derive(Debug, Deserialize)]
struct CodeTraceScanRequest {
    target: String,
    #[serde(default = "default_parent_name")]
    parent: String,
}

fn default_parent_name() -> String {
    "nova".to_string()
}

/// `POST /api/codetrace/scan`
async fn post_codetrace_scan(
    State(state): State<Arc<AppState>>,
    Json(req): Json<CodeTraceScanRequest>,
) -> Json<Value> {
    let finding = scan_repository(&req.target, &req.parent).await;
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();
    let subject_id = normalize_subject_id(&req.target);

    // Append CodeTraceScanCompleted event
    let scan_event = state
        .append_event(EventEnvelope {
            id: format!("evt-ct-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::CodeTraceScanCompleted,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: actor.clone(),
            subject_id: subject_id.clone(),
            tx_hash: None,
            block_number: None,
            chain_id: None,
            contract_address: None,
            tx_status: TxStatus::Simulated,
            cid: Some(format!("bafy{}", &finding.evidence_hash[..24])),
            summary: finding.summary.clone(),
            payload: json!({
                "scan_id": finding.scan_id,
                "target": finding.target,
                "reference_name": finding.reference_name,
                "tier": finding.tier.as_str(),
                "confidence": finding.confidence,
                "weighted_containment": finding.weighted_containment,
                "matched_files": finding.matched_files,
                "matched_functions": finding.matched_functions,
                "shared_commits": finding.shared_commits,
                "evidence_hash": finding.evidence_hash
            }),
        })
        .await;

    // Also append DerivativeDetected (ReuseDetected) if Tier A-D
    let mut reuse_event: Option<EventEnvelope> = None;
    if matches!(
        finding.tier,
        ReuseTier::A | ReuseTier::B | ReuseTier::C | ReuseTier::D
    ) {
        let ev = state
            .append_event(EventEnvelope {
                id: format!("evt-reuse-{}", &Uuid::new_v4().to_string()[..8]),
                seq: 0,
                timestamp: now_ts + 1,
                event_type: EventType::DerivativeDetected,
                source: EventSource::Attested,
                trust_level: TrustLevel::L3,
                actor_id: actor,
                subject_id: subject_id.clone(),
                tx_hash: None,
                block_number: None,
                chain_id: None,
                contract_address: None,
                tx_status: TxStatus::Simulated,
                cid: Some(format!("bafy{}", &finding.evidence_hash[..24])),
                summary: format!(
                    "ReuseDetected ({}): {} -> {} ({:.0}% containment)",
                    finding.tier.as_str(),
                    finding.target,
                    finding.reference_name,
                    finding.weighted_containment * 100.0
                ),
                payload: json!({
                    "name": req.target,
                    "source_project_id": req.parent.to_lowercase(),
                    "tier": finding.tier.as_str(),
                    "similarity_score": finding.weighted_containment,
                    "matched_files": finding.matched_files,
                    "total_files": finding.total_files_scanned,
                    "matched_functions": finding.matched_functions,
                    "shared_commits": finding.shared_commits,
                    "vendored_paths": finding.vendored_paths
                }),
            })
            .await;
        reuse_event = Some(ev);
    }

    let (_graph_state, state_root) = state.latest_graph().await;

    Json(json!({
        "ok": true,
        "finding": finding,
        "scan_event": scan_event,
        "reuse_event": reuse_event,
        "state_root": state_root
    }))
}

#[derive(Debug, Deserialize)]
struct OpenFundSimulateRequest {
    project_id: String,
    #[serde(default = "default_revenue_amount")]
    amount: u64,
    #[serde(default = "default_currency")]
    currency: String,
    #[serde(default)]
    tx_hash: Option<String>,
}

fn default_revenue_amount() -> u64 {
    1_000_000
}

fn default_currency() -> String {
    "INR".to_string()
}

/// `POST /api/openfund/simulate`
async fn post_openfund_simulate(
    State(state): State<Arc<AppState>>,
    Json(req): Json<OpenFundSimulateRequest>,
) -> Response {
    let pid = req.project_id.trim().to_lowercase();
    let (graph_state, _state_root) = state.latest_graph().await;

    // Check for an accepted/signed OpenFund agreement on this project
    let agreement = graph_state.agreements.values().find(|a| {
        a.project_id.eq_ignore_ascii_case(&pid)
            && a.revenue_share_bps > 0
            && !a.funding_status.eq_ignore_ascii_case("Independent")
            && !a.funding_status.eq_ignore_ascii_case("Terminated")
    });

    let Some(agr) = agreement else {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "NoAcceptedAgreement",
                "project_id": pid,
                "message": format!(
                    "Project '{}' has no accepted OpenFund revenue-sharing agreement (independent fork).",
                    req.project_id
                )
            })),
        )
            .into_response();
    };

    let upstream_id = agr
        .upstream_project_id
        .clone()
        .unwrap_or_else(|| "nova".to_string());
    let share_bps = agr.revenue_share_bps;

    // Fetch contributor weights from upstream project (defaulting to Alice 50%, Dev A 30%, Dev B 20%)
    let weights: Vec<(String, u16)> = graph_state
        .attributions
        .get(&upstream_id)
        .filter(|list| !list.is_empty())
        .map(|list| {
            list.iter()
                .map(|a| (a.contributor_id.clone(), a.weight_bps))
                .collect()
        })
        .unwrap_or_else(|| {
            vec![
                ("alice".to_string(), 5000),
                ("dev-a".to_string(), 3000),
                ("dev-b".to_string(), 2000),
            ]
        });

    let split = split_revenue_bps(req.amount, share_bps, &weights);
    let merkle_distribution = build_merkle_distribution(&split.allocations);
    let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();
    let rev_id = format!("rev-{}-{}", pid, &Uuid::new_v4().to_string()[..6]);

    let allocations_json: Vec<Value> = split
        .allocations
        .iter()
        .map(|a| {
            json!({
                "recipient": a.recipient_id,
                "weight_bps": a.weight_bps,
                "amount": a.amount
            })
        })
        .collect();

    let recorded_event = state
        .append_event(EventEnvelope {
            id: format!("evt-rev-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::RevenueRecorded,
            source: prov.source,
            trust_level: prov.trust_level,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: prov.tx_hash.clone(),
            block_number: prov.block_number,
            chain_id: prov.chain_id,
            contract_address: prov.contract_address.clone(),
            tx_status: prov.tx_status,
            cid: None,
            summary: format!(
                "RevenueReported: {} {} gross on {} ({}% upstream pledge)",
                req.currency,
                req.amount,
                pid,
                share_bps as f64 / 100.0
            ),
            payload: json!({
                "revenue_id": rev_id,
                "currency": req.currency,
                "gross_amount": req.amount,
                "upstream_share_bps": share_bps,
                "distributed_amount": split.distributable_pool,
                "merkle_root": merkle_distribution.root,
                "allocations": allocations_json
            }),
        })
        .await;

    let dist_event = state
        .append_event(EventEnvelope {
            id: format!("evt-dist-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts + 1,
            event_type: EventType::RevenueSplitExecuted,
            source: prov.source,
            trust_level: prov.trust_level,
            actor_id: actor,
            subject_id: pid.clone(),
            tx_hash: prov.tx_hash.clone(),
            block_number: prov.block_number,
            chain_id: prov.chain_id,
            contract_address: prov.contract_address.clone(),
            tx_status: prov.tx_status,
            cid: None,
            summary: format!(
                "DistributionExecuted: {} {} distributed from {} to {} upstream contributors",
                req.currency,
                split.distributable_pool,
                pid,
                split.allocations.len()
            ),
            payload: json!({
                "revenue_id": format!("{}-dist", rev_id),
                "currency": req.currency,
                "gross_amount": req.amount,
                "upstream_share_bps": share_bps,
                "distributed_amount": split.distributable_pool,
                "merkle_root": merkle_distribution.root,
                "allocations": allocations_json
            }),
        })
        .await;

    let (_updated_graph, updated_root) = state.latest_graph().await;

    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "project_id": pid,
            "upstream_project_id": upstream_id,
            "currency": req.currency,
            "split": split,
            "merkle_distribution": merkle_distribution,
            "source": prov.source,
            "tx_status": prov.tx_status,
            "tx_receipt": prov.receipt,
            "warning": prov.warning,
            "events": [recorded_event, dist_event],
            "state_root": updated_root
        })),
    )
        .into_response()
}

#[derive(Debug, Deserialize)]
struct SuccessionActionRequest {
    action: String,
    #[serde(default = "default_parent_name")]
    project_id: String,
    #[serde(default)]
    days: Option<i64>,
    #[serde(default)]
    actor: Option<String>,
    #[serde(default)]
    tx_hash: Option<String>,
}

/// Checks whether `actor` matches any entry in `designated_successors` (case-insensitive,
/// normalizing demo persona names like "Dev A" -> "dev-a").
fn is_authorized_successor(actor: &str, designated_successors: &[String]) -> bool {
    let raw_norm = normalize_subject_id(actor);
    let persona_id = resolve_demo_persona(actor).id;
    designated_successors.iter().any(|s| {
        let s_norm = normalize_subject_id(s);
        let s_persona = resolve_demo_persona(s).id;
        s_norm == raw_norm || s_norm == persona_id || s_persona == persona_id
    })
}

/// `POST /api/succession/action`
async fn post_succession_action(
    State(state): State<Arc<AppState>>,
    Json(req): Json<SuccessionActionRequest>,
) -> Response {
    let pid = req.project_id.trim().to_lowercase();
    let action = req.action.trim().to_lowercase();
    let current_persona = match req.actor.clone() {
        Some(actor) if !actor.trim().is_empty() => actor,
        _ => state.auth.read().await.persona.clone(),
    };
    let now_ts = state.effective_now_ts().await;

    match action.as_str() {
        "ping" => {
            let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;
            let ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-hb-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::HeartbeatRecorded,
                    source: prov.source,
                    trust_level: prov.trust_level,
                    actor_id: current_persona.clone(),
                    subject_id: pid.clone(),
                    tx_hash: prov.tx_hash,
                    block_number: prov.block_number,
                    chain_id: prov.chain_id,
                    contract_address: prov.contract_address,
                    tx_status: prov.tx_status,
                    cid: None,
                    summary: format!(
                        "Maintainer heartbeat ping recorded for {} by {}",
                        pid, current_persona
                    ),
                    payload: json!({ "action": "ping", "actor": current_persona }),
                })
                .await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "ping",
                    "tx_status": prov.tx_status,
                    "tx_receipt": prov.receipt,
                    "warning": prov.warning,
                    "event": ev
                })),
            )
                .into_response()
        }
        "fast_forward_days" => {
            let days = req.days.unwrap_or(95);
            let delta_secs = days.saturating_mul(SECONDS_PER_DAY);
            let new_offset = {
                let mut guard = state.clock_offset_secs.write().await;
                *guard = guard.saturating_add(delta_secs);
                *guard
            };
            let effective_ts = state.effective_now_ts().await;

            // Advance local Anvil EVM time in sync when configured against localhost RPC
            let rpc_url = state.config.read().await.blockchain.rpc_url.clone();
            let (anvil_synced, anvil_sync_note) = match rpc_url {
                Some(ref url) if !url.trim().is_empty() => {
                    match sync::advance_anvil_time(url, delta_secs).await {
                        Ok(synced) => (synced, None),
                        Err(e) => (false, Some(e)),
                    }
                }
                _ => (false, None),
            };

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "fast_forward_days",
                    "added_days": days,
                    "clock_offset_secs": new_offset,
                    "clock_offset_days": new_offset / SECONDS_PER_DAY,
                    "effective_ts": effective_ts,
                    "anvil_synced": anvil_synced,
                    "anvil_sync_note": anvil_sync_note
                })),
            )
                .into_response()
        }
        "flag_inactive" => {
            let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;
            let ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-inact-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::SuccessionTriggered,
                    source: prov.source,
                    trust_level: prov.trust_level,
                    actor_id: current_persona,
                    subject_id: pid.clone(),
                    tx_hash: prov.tx_hash,
                    block_number: prov.block_number,
                    chain_id: prov.chain_id,
                    contract_address: prov.contract_address,
                    tx_status: prov.tx_status,
                    cid: None,
                    summary: format!(
                        "Primary maintainer flagged inactive on {}; succession window opened",
                        pid
                    ),
                    payload: json!({
                        "policy_id": format!("succ:{}", pid),
                        "primary_maintainer_id": "alice",
                        "designated_successors": ["dev-a", "dev-b"],
                        "inactivity_threshold_days": DEFAULT_INACTIVITY_DAYS,
                        "status": "Triggered"
                    }),
                })
                .await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "flag_inactive",
                    "tx_status": prov.tx_status,
                    "tx_receipt": prov.receipt,
                    "warning": prov.warning,
                    "event": ev
                })),
            )
                .into_response()
        }
        "attacker_claim" => {
            // Log rejected unauthorized claim attempt on the audit timeline, then return 403 revert
            let rejected_ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-rej-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::AttestationIssued,
                    source: EventSource::Simulated,
                    trust_level: TrustLevel::L5,
                    actor_id: "attacker".to_string(),
                    subject_id: pid.clone(),
                    tx_hash: None,
                    block_number: None,
                    chain_id: None,
                    contract_address: None,
                    tx_status: TxStatus::Reverted,
                    cid: None,
                    summary: format!(
                        "REVERTED: Attacker succession claim on {} rejected with NotDesignatedSuccessor",
                        pid
                    ),
                    payload: json!({
                        "attestation_id": format!("att-rej-{}", &Uuid::new_v4().to_string()[..6]),
                        "result": "reverted",
                        "revert_reason": "NotDesignatedSuccessor",
                        "caller": "0xBAD000000000000000000000000000000000DEAD"
                    }),
                })
                .await;

            (
                StatusCode::FORBIDDEN,
                Json(json!({
                    "ok": false,
                    "action": "attacker_claim",
                    "error": "NotDesignatedSuccessor",
                    "message": "Transaction reverted: caller is not in designated_successors for this project.",
                    "audit_event": rejected_ev
                })),
            )
                .into_response()
        }
        "successor_claim" => {
            // Verify actor is an authorized designated successor for this project
            let (graph_state, _state_root) = state.latest_graph().await;
            let designated_successors: Vec<String> = graph_state
                .successions
                .get(&pid)
                .map(|p| p.designated_successors.clone())
                .unwrap_or_default();

            if !is_authorized_successor(&current_persona, &designated_successors) {
                let rejected_ev = state
                    .append_event(EventEnvelope {
                        id: format!("evt-rej-{}", &Uuid::new_v4().to_string()[..8]),
                        seq: 0,
                        timestamp: now_ts,
                        event_type: EventType::AttestationIssued,
                        source: EventSource::Simulated,
                        trust_level: TrustLevel::L4,
                        actor_id: current_persona.clone(),
                        subject_id: pid.clone(),
                        tx_hash: None,
                        block_number: None,
                        chain_id: None,
                        contract_address: None,
                        tx_status: TxStatus::Reverted,
                        cid: None,
                        summary: format!(
                            "REVERTED: Unauthorized succession claim on {} by {} (NotDesignatedSuccessor)",
                            pid, current_persona
                        ),
                        payload: json!({
                            "attestation_id": format!("att-rej-{}", &Uuid::new_v4().to_string()[..6]),
                            "result": "reverted",
                            "revert_reason": "NotDesignatedSuccessor",
                            "actor": current_persona,
                            "designated_successors": designated_successors
                        }),
                    })
                    .await;

                return (
                    StatusCode::FORBIDDEN,
                    Json(json!({
                        "ok": false,
                        "action": "successor_claim",
                        "error": "NotDesignatedSuccessor",
                        "message": format!(
                            "Actor '{}' is not an authorized designated successor for '{}'.",
                            current_persona, pid
                        ),
                        "designated_successors": designated_successors,
                        "audit_event": rejected_ev
                    })),
                )
                    .into_response();
            }

            let persona_info = resolve_demo_persona(&current_persona);
            let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;

            let completed_ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-succ-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::SuccessionCompleted,
                    source: prov.source,
                    trust_level: prov.trust_level,
                    actor_id: persona_info.id.clone(),
                    subject_id: pid.clone(),
                    tx_hash: prov.tx_hash.clone(),
                    block_number: prov.block_number,
                    chain_id: prov.chain_id,
                    contract_address: prov.contract_address.clone(),
                    tx_status: prov.tx_status,
                    cid: None,
                    summary: format!(
                        "MaintainerActivated: {} claimed designated succession for {}",
                        persona_info.name, pid
                    ),
                    payload: json!({
                        "policy_id": format!("succ:{}", pid),
                        "primary_maintainer_id": persona_info.id,
                        "designated_successors": designated_successors,
                        "inactivity_threshold_days": DEFAULT_INACTIVITY_DAYS,
                        "activated_maintainer": persona_info.id,
                        "event_alias": "MaintainerActivated"
                    }),
                })
                .await;

            let appointed_ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-maint-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts + 1,
                    event_type: EventType::MaintainerAppointed,
                    source: prov.source,
                    trust_level: prov.trust_level,
                    actor_id: persona_info.id.clone(),
                    subject_id: pid.clone(),
                    tx_hash: prov.tx_hash.clone(),
                    block_number: prov.block_number,
                    chain_id: prov.chain_id,
                    contract_address: prov.contract_address.clone(),
                    tx_status: prov.tx_status,
                    cid: None,
                    summary: format!(
                        "MaintainerActivated: {} appointed active lead maintainer of {}",
                        persona_info.name, pid
                    ),
                    payload: json!({
                        "maintainer_id": persona_info.id,
                        "maintainer_name": persona_info.name
                    }),
                })
                .await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "successor_claim",
                    "activated_maintainer": persona_info.name,
                    "tx_status": prov.tx_status,
                    "tx_receipt": prov.receipt,
                    "warning": prov.warning,
                    "events": [completed_ev, appointed_ev]
                })),
            )
                .into_response()
        }
        _ => (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "UnknownSuccessionAction",
                "message": format!(
                    "Unsupported succession action '{}'. Expected ping | fast_forward_days | flag_inactive | attacker_claim | successor_claim.",
                    req.action
                )
            })),
        )
            .into_response(),
    }
}

/// `POST /api/admin/rebuild-cache`
async fn post_rebuild_cache(State(state): State<Arc<AppState>>) -> Json<Value> {
    let events = state.events.read().await.clone();
    let first_fold = fold_events_until(&events, None);
    let second_fold = fold_events_until(&events, None);
    let root_before = first_fold.state_root();
    let root_after = second_fold.state_root();
    let deterministic_match = root_before == root_after;

    Json(json!({
        "ok": deterministic_match,
        "event_count": events.len(),
        "node_count": second_fold.nodes.len(),
        "edge_count": second_fold.edges.len(),
        "state_root_before": root_before,
        "state_root_after": root_after,
        "deterministic_match": deterministic_match,
        "rebuilt_at": Utc::now().to_rfc3339()
    }))
}

/// `GET /api/export/bundle`
async fn get_export_bundle(State(state): State<Arc<AppState>>) -> Response {
    let events = state.events.read().await.clone();
    let (graph_state, _state_root) = state.latest_graph().await;

    match build_lineage_bundle(&graph_state, &events, "nova-family") {
        Ok(zip_bytes) => (
            StatusCode::OK,
            [
                (header::CONTENT_TYPE, "application/zip".to_string()),
                (
                    header::CONTENT_DISPOSITION,
                    "attachment; filename=\"nova-family.nosihbundle\"".to_string(),
                ),
            ],
            zip_bytes,
        )
            .into_response(),
        Err(e) => (
            StatusCode::INTERNAL_SERVER_ERROR,
            Json(json!({
                "ok": false,
                "error": "BundleGenerationFailed",
                "message": e.to_string()
            })),
        )
            .into_response(),
    }
}

/// `POST /api/export/verify`
///
/// Accepts raw `.nosihbundle` ZIP bytes in the request body; if body is empty,
/// builds a fresh bundle from current state and verifies it end-to-end.
async fn post_export_verify(State(state): State<Arc<AppState>>, body: Bytes) -> Response {
    let zip_bytes: Vec<u8> = if body.is_empty() {
        let events = state.events.read().await.clone();
        let (graph_state, _state_root) = state.latest_graph().await;
        match build_lineage_bundle(&graph_state, &events, "nova-family") {
            Ok(b) => b,
            Err(e) => {
                return (
                    StatusCode::INTERNAL_SERVER_ERROR,
                    Json(json!({ "ok": false, "error": e.to_string() })),
                )
                    .into_response();
            }
        }
    } else {
        body.to_vec()
    };

    let report = verify_bundle_bytes(&zip_bytes);
    let status = if report.valid {
        StatusCode::OK
    } else {
        StatusCode::UNPROCESSABLE_ENTITY
    };

    (status, Json(report)).into_response()
}

fn normalize_subject_id(target: &str) -> String {
    let trimmed = target.trim().trim_end_matches('/').trim_end_matches(".git");
    let tail = trimmed.rsplit('/').next().unwrap_or(trimmed);
    let cleaned: String = tail
        .to_lowercase()
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '-' })
        .collect();
    let trimmed_dashes = cleaned.trim_matches('-').to_string();
    if trimmed_dashes.is_empty() {
        "scanned-repo".to_string()
    } else {
        trimmed_dashes
    }
}

#[derive(Debug, Deserialize, Default)]
struct SuccessionAliasBody {
    #[serde(default = "default_parent_name")]
    project_id: String,
    #[serde(default)]
    days: Option<i64>,
    #[serde(default)]
    actor: Option<String>,
    #[serde(default)]
    tx_hash: Option<String>,
}

async fn post_succession_ping(
    State(state): State<Arc<AppState>>,
    Json(body): Json<SuccessionAliasBody>,
) -> Response {
    post_succession_action(
        State(state),
        Json(SuccessionActionRequest {
            action: "ping".to_string(),
            project_id: body.project_id,
            days: None,
            actor: body.actor,
            tx_hash: body.tx_hash,
        }),
    )
    .await
}

async fn post_succession_fast_forward(
    State(state): State<Arc<AppState>>,
    Json(body): Json<SuccessionAliasBody>,
) -> Response {
    post_succession_action(
        State(state),
        Json(SuccessionActionRequest {
            action: "fast_forward_days".to_string(),
            project_id: body.project_id,
            days: body.days.or(Some(91)),
            actor: body.actor,
            tx_hash: body.tx_hash,
        }),
    )
    .await
}

async fn post_succession_flag_inactive(
    State(state): State<Arc<AppState>>,
    Json(body): Json<SuccessionAliasBody>,
) -> Response {
    post_succession_action(
        State(state),
        Json(SuccessionActionRequest {
            action: "flag_inactive".to_string(),
            project_id: body.project_id,
            days: None,
            actor: body.actor,
            tx_hash: body.tx_hash,
        }),
    )
    .await
}

async fn post_succession_claim(
    State(state): State<Arc<AppState>>,
    Json(body): Json<SuccessionAliasBody>,
) -> Response {
    let is_attacker = body
        .actor
        .as_deref()
        .map(|a| a.to_lowercase().contains("attacker"))
        .unwrap_or(false);
    post_succession_action(
        State(state),
        Json(SuccessionActionRequest {
            action: if is_attacker {
                "attacker_claim".to_string()
            } else {
                "successor_claim".to_string()
            },
            project_id: body.project_id,
            days: None,
            actor: body.actor,
            tx_hash: body.tx_hash,
        }),
    )
    .await
}

async fn post_succession_activate(
    State(state): State<Arc<AppState>>,
    Json(body): Json<SuccessionAliasBody>,
) -> Response {
    post_succession_action(
        State(state),
        Json(SuccessionActionRequest {
            action: "successor_claim".to_string(),
            project_id: body.project_id,
            days: None,
            actor: body.actor.or_else(|| Some("Dev A".to_string())),
            tx_hash: body.tx_hash,
        }),
    )
    .await
}

/// `GET /api/export/attribution-pack` — generates ready-to-commit ATTRIBUTION.md & NOSIH_LINEAGE.json
async fn get_export_attribution_pack(State(state): State<Arc<AppState>>) -> Json<Value> {
    use sha2::{Digest, Sha256};

    let (graph, state_root) = state.latest_graph().await;
    let event_count = state.events.read().await.len();
    let novax_credit = compute_inherited_credit(&graph, "novax");

    let mut md = String::from("# ATTRIBUTION.md — Generated by Nosih\n\n");
    md.push_str("> Voluntary lineage and contributor recognition record. Does not alter or restrict the repository's SPDX open-source licence.\n\n");
    md.push_str(&format!("- **State Root**: `{}`\n", state_root));
    md.push_str(&format!("- **Total Indexed Events**: `{}`\n\n", event_count));
    md.push_str("## Inherited & Direct Credits (NovaX)\n\n| Contributor | Direct | Inherited | Source |\n| --- | --- | --- | --- |\n");
    for entry in &novax_credit.entries {
        md.push_str(&format!(
            "| {} | {:.1}% | {:.1}% | {} |\n",
            entry.contributor_name,
            entry.direct_weight_bps as f64 / 100.0,
            entry.inherited_weight_bps as f64 / 100.0,
            entry.source_projects.join(", ")
        ));
    }

    let mut hasher = Sha256::new();
    hasher.update(md.as_bytes());
    let sha256 = hex::encode(hasher.finalize());

    let lineage_json = json!({
        "schema": "nosih.lineage/1",
        "state_root": state_root,
        "project_count": graph.nodes.values().filter(|n| matches!(n.node_type, NodeType::Project | NodeType::Fork | NodeType::Component | NodeType::Repository)).count(),
        "novax_credit": novax_credit,
        "licence_override": false
    });

    Json(json!({
        "ok": true,
        "sha256": sha256,
        "project_count": lineage_json["project_count"],
        "attribution_md": md,
        "lineage_json": lineage_json
    }))
}

/// `GET /api/archaeology/overview` — PS-BLK-03 Transaction Archaeology snapshot
async fn get_archaeology_overview() -> Json<Value> {
    let snapshot = seed_archaeology_snapshot();
    Json(json!({
        "ok": true,
        "snapshot": snapshot
    }))
}

#[derive(Debug, Deserialize)]
struct ArchaeologySimulateRequest {
    #[serde(default = "default_arch_dep")]
    dependency_id: String,
}

fn default_arch_dep() -> String {
    "dep-keccak-tiny".to_string()
}

/// `POST /api/archaeology/simulate` — Counterfactual maintenance-risk simulation
async fn post_archaeology_simulate(Json(req): Json<ArchaeologySimulateRequest>) -> Json<Value> {
    let snapshot = seed_archaeology_snapshot();
    let result = simulate_counterfactual(&snapshot, &req.dependency_id);
    Json(json!({
        "ok": true,
        "simulation": result
    }))
}

/// `GET /api/archaeology/report` — Downloadable provenance-labeled Markdown evidence report
async fn get_archaeology_report() -> Json<Value> {
    let snapshot = seed_archaeology_snapshot();
    let (report_md, sha256) = build_evidence_report_md(&snapshot);
    Json(json!({
        "ok": true,
        "sha256": sha256,
        "report_md": report_md
    }))
}

#[derive(Debug, Deserialize)]
struct ContributorInput {
    name: String,
    weight_bps: u16,
}

#[derive(Debug, Deserialize)]
struct RegisterProjectRequest {
    name: String,
    #[serde(default = "default_repo_url")]
    repo_url: String,
    #[serde(default = "default_license")]
    license: String,
    #[serde(default = "default_successor")]
    successor: String,
    #[serde(default = "default_inactivity_days")]
    inactivity_days: u32,
    #[serde(default)]
    contributors: Vec<ContributorInput>,
    #[serde(default)]
    idempotency_key: Option<String>,
    #[serde(default)]
    tx_hash: Option<String>,
}

fn default_repo_url() -> String {
    "https://github.com/oss-org/framework".to_string()
}
fn default_license() -> String {
    "Apache-2.0".to_string()
}
fn default_successor() -> String {
    "Dev B".to_string()
}
fn default_inactivity_days() -> u32 {
    DEFAULT_INACTIVITY_DAYS
}

/// Validates a non-empty contributor attribution list: every contributor must have a non-empty
/// name and strictly positive `weight_bps`, and total weights must sum to exactly `10_000` bps.
fn validate_contributors(contributors: &[ContributorInput]) -> Result<(), String> {
    if contributors.is_empty() {
        return Ok(());
    }
    let mut sum_bps: u32 = 0;
    for (idx, c) in contributors.iter().enumerate() {
        if c.name.trim().is_empty() {
            return Err(format!("Contributor at index {} has an empty name", idx));
        }
        if c.weight_bps == 0 {
            return Err(format!(
                "Contributor '{}' must have weight_bps > 0",
                c.name.trim()
            ));
        }
        sum_bps = sum_bps.saturating_add(c.weight_bps as u32);
    }
    if sum_bps != u32::from(BPS_DENOMINATOR) {
        return Err(format!(
            "Contributor weights must sum to exactly 10000 bps (100%), got {} bps ({:.2}%)",
            sum_bps,
            sum_bps as f64 / 100.0
        ));
    }
    Ok(())
}

/// `POST /api/registry/project` — interactively register an original OSS project, contributors & succession policy
async fn post_registry_project(
    State(state): State<Arc<AppState>>,
    Json(req): Json<RegisterProjectRequest>,
) -> Response {
    // Idempotency replay check
    let idem_cache_key = req
        .idempotency_key
        .as_deref()
        .map(|k| k.trim())
        .filter(|k| !k.is_empty())
        .map(|k| format!("registry:project:{}", k));

    if let Some(ref key) = idem_cache_key {
        if let Some(cached) = state.idempotency_cache.read().await.get(key).cloned() {
            return (StatusCode::OK, Json(cached)).into_response();
        }
    }

    if req.name.trim().is_empty() {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "InvalidProjectName",
                "message": "Project name must not be empty."
            })),
        )
            .into_response();
    }

    if let Err(msg) = validate_contributors(&req.contributors) {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "InvalidContributorWeights",
                "message": msg
            })),
        )
            .into_response();
    }

    let pid = normalize_subject_id(&req.name);
    let (existing_graph, _state_root) = state.latest_graph().await;
    if existing_graph.nodes.contains_key(&pid) {
        return (
            StatusCode::CONFLICT,
            Json(json!({
                "ok": false,
                "error": "DuplicateProject",
                "project_id": pid,
                "message": format!("Project '{}' is already registered.", pid)
            })),
        )
            .into_response();
    }

    let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();
    let mut created_events = Vec::new();

    let proj_ev = state
        .append_event(EventEnvelope {
            id: format!("evt-proj-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::ProjectRegistered,
            source: prov.source,
            trust_level: prov.trust_level,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: prov.tx_hash.clone(),
            block_number: prov.block_number,
            chain_id: prov.chain_id,
            contract_address: prov.contract_address.clone(),
            tx_status: prov.tx_status,
            cid: Some(format!("bafyproj{}", &Uuid::new_v4().to_string()[..12])),
            summary: format!("ProjectRegistered: {} ({})", req.name, req.license),
            payload: json!({
                "name": req.name,
                "repo_url": req.repo_url,
                "license": req.license
            }),
        })
        .await;
    created_events.push(proj_ev);

    let contributors = if req.contributors.is_empty() {
        vec![
            ContributorInput {
                name: "Developer A".to_string(),
                weight_bps: 4000,
            },
            ContributorInput {
                name: "Developer B".to_string(),
                weight_bps: 2500,
            },
            ContributorInput {
                name: "Developer C".to_string(),
                weight_bps: 2000,
            },
            ContributorInput {
                name: "Developer D".to_string(),
                weight_bps: 1500,
            },
        ]
    } else {
        req.contributors
    };

    for (idx, c) in contributors.iter().enumerate() {
        let cid = normalize_subject_id(&c.name);
        let ev = state
            .append_event(EventEnvelope {
                id: format!("evt-contrib-{}", &Uuid::new_v4().to_string()[..8]),
                seq: 0,
                timestamp: now_ts + (idx as i64) + 1,
                event_type: EventType::ContributorAdded,
                source: prov.source,
                trust_level: prov.trust_level,
                actor_id: actor.clone(),
                subject_id: pid.clone(),
                tx_hash: prov.tx_hash.clone(),
                block_number: prov.block_number,
                chain_id: prov.chain_id,
                contract_address: prov.contract_address.clone(),
                tx_status: prov.tx_status,
                cid: None,
                summary: format!(
                    "ContributorAdded: {} ({:.1}%) on {}",
                    c.name,
                    c.weight_bps as f64 / 100.0,
                    req.name
                ),
                payload: json!({
                    "contributor_id": cid,
                    "contributor_name": c.name,
                    "weight_bps": c.weight_bps,
                    "role": if idx == 0 { "Lead Maintainer" } else { "Core Contributor" }
                }),
            })
            .await;
        created_events.push(ev);
    }

    let succ_ev = state
        .append_event(EventEnvelope {
            id: format!("evt-pol-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts + (contributors.len() as i64) + 2,
            event_type: EventType::SuccessionPolicyCreated,
            source: prov.source,
            trust_level: prov.trust_level,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: prov.tx_hash.clone(),
            block_number: prov.block_number,
            chain_id: prov.chain_id,
            contract_address: prov.contract_address.clone(),
            tx_status: prov.tx_status,
            cid: Some(format!("bafypol{}", &Uuid::new_v4().to_string()[..12])),
            summary: format!(
                "SuccessionPolicyCreated: {}d inactivity -> {}",
                req.inactivity_days, req.successor
            ),
            payload: json!({
                "primary_maintainer_id": actor,
                "designated_successors": [req.successor],
                "inactivity_threshold_days": req.inactivity_days
            }),
        })
        .await;
    created_events.push(succ_ev);

    let (_graph, root_hash) = state.latest_graph().await;

    let response_body = json!({
        "ok": true,
        "project_id": pid,
        "events_created": created_events.len(),
        "source": prov.source,
        "tx_status": prov.tx_status,
        "tx_receipt": prov.receipt,
        "warning": prov.warning,
        "state_root": root_hash
    });

    if let Some(key) = idem_cache_key {
        state
            .idempotency_cache
            .write()
            .await
            .insert(key, response_body.clone());
    }

    (StatusCode::OK, Json(response_body)).into_response()
}

#[derive(Debug, Deserialize)]
struct RegisterForkRequest {
    name: String,
    #[serde(default = "default_parent_name")]
    parent_id: String,
    #[serde(default = "default_repo_url")]
    repo_url: String,
    /// If true, voluntarily accepts revenue-sharing agreement; if false, operates independently
    #[serde(default)]
    accept_revenue_share: bool,
    #[serde(default)]
    revenue_share_bps: u16,
    #[serde(default)]
    idempotency_key: Option<String>,
    #[serde(default)]
    tx_hash: Option<String>,
}

/// `POST /api/registry/fork` — interactively create a fork with voluntary agreement or independence declaration
async fn post_registry_fork(
    State(state): State<Arc<AppState>>,
    Json(req): Json<RegisterForkRequest>,
) -> Response {
    // Idempotency replay check
    let idem_cache_key = req
        .idempotency_key
        .as_deref()
        .map(|k| k.trim())
        .filter(|k| !k.is_empty())
        .map(|k| format!("registry:fork:{}", k));

    if let Some(ref key) = idem_cache_key {
        if let Some(cached) = state.idempotency_cache.read().await.get(key).cloned() {
            return (StatusCode::OK, Json(cached)).into_response();
        }
    }

    if req.name.trim().is_empty() {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "InvalidForkName",
                "message": "Fork name must not be empty."
            })),
        )
            .into_response();
    }

    if req.revenue_share_bps > BPS_DENOMINATOR {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "InvalidRevenueShareBps",
                "message": format!(
                    "revenue_share_bps cannot exceed 10000 (100%), got {}",
                    req.revenue_share_bps
                )
            })),
        )
            .into_response();
    }

    let fid = normalize_subject_id(&req.name);
    let parent_id = normalize_subject_id(&req.parent_id);
    let (existing_graph, _state_root) = state.latest_graph().await;

    if !existing_graph.nodes.contains_key(&parent_id) {
        return (
            StatusCode::NOT_FOUND,
            Json(json!({
                "ok": false,
                "error": "ParentProjectNotFound",
                "parent_id": parent_id,
                "message": format!("Parent project '{}' does not exist in the lineage graph.", parent_id)
            })),
        )
            .into_response();
    }

    if existing_graph.nodes.contains_key(&fid) {
        return (
            StatusCode::CONFLICT,
            Json(json!({
                "ok": false,
                "error": "DuplicateFork",
                "fork_id": fid,
                "message": format!("Fork '{}' already exists in the lineage graph.", fid)
            })),
        )
            .into_response();
    }

    let prov = resolve_tx_provenance(&state, req.tx_hash.as_deref(), TrustLevel::L3).await;
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();

    let fork_ev = state
        .append_event(EventEnvelope {
            id: format!("evt-fork-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::ForkCreated,
            source: prov.source,
            trust_level: prov.trust_level,
            actor_id: actor.clone(),
            subject_id: fid.clone(),
            tx_hash: prov.tx_hash.clone(),
            block_number: prov.block_number,
            chain_id: prov.chain_id,
            contract_address: prov.contract_address.clone(),
            tx_status: prov.tx_status,
            cid: None,
            summary: format!("ForkCreated: {} forked from {}", req.name, parent_id),
            payload: json!({
                "name": req.name,
                "parent_id": parent_id,
                "repo_url": req.repo_url
            }),
        })
        .await;

    let agr_ev = if req.accept_revenue_share && req.revenue_share_bps > 0 {
        state
            .append_event(EventEnvelope {
                id: format!("evt-agr-{}", &Uuid::new_v4().to_string()[..8]),
                seq: 0,
                timestamp: now_ts + 1,
                event_type: EventType::AgreementSigned,
                source: prov.source,
                trust_level: prov.trust_level,
                actor_id: actor,
                subject_id: fid.clone(),
                tx_hash: prov.tx_hash.clone(),
                block_number: prov.block_number,
                chain_id: prov.chain_id,
                contract_address: prov.contract_address.clone(),
                tx_status: prov.tx_status,
                cid: Some(format!("bafyagr{}", &Uuid::new_v4().to_string()[..12])),
                summary: format!(
                    "AgreementSigned: {} voluntarily shares {:.1}% ({} bps) with {}",
                    req.name,
                    req.revenue_share_bps as f64 / 100.0,
                    req.revenue_share_bps,
                    parent_id
                ),
                payload: json!({
                    "agreement_id": format!("agr-{}", fid),
                    "upstream_project_id": parent_id,
                    "title": format!("{} Voluntary Revenue Share", req.name),
                    "revenue_share_bps": req.revenue_share_bps,
                    "funding_status": "Active"
                }),
            })
            .await
    } else {
        state
            .append_event(EventEnvelope {
                id: format!("evt-ind-{}", &Uuid::new_v4().to_string()[..8]),
                seq: 0,
                timestamp: now_ts + 1,
                event_type: EventType::ForkDeclaredIndependent,
                source: prov.source,
                trust_level: prov.trust_level,
                actor_id: actor,
                subject_id: fid.clone(),
                tx_hash: prov.tx_hash.clone(),
                block_number: prov.block_number,
                chain_id: prov.chain_id,
                contract_address: prov.contract_address.clone(),
                tx_status: prov.tx_status,
                cid: Some(format!("bafyind{}", &Uuid::new_v4().to_string()[..12])),
                summary: format!(
                    "ForkDeclaredIndependent: {} operates independently under OSS licence (0% revenue share)",
                    req.name
                ),
                payload: json!({
                    "upstream_project_id": parent_id,
                    "funding_status": "Independent"
                }),
            })
            .await
    };

    let (_graph, root_hash) = state.latest_graph().await;

    let response_body = json!({
        "ok": true,
        "fork_id": fid,
        "parent_id": parent_id,
        "mode": if req.accept_revenue_share && req.revenue_share_bps > 0 { "voluntary_revenue_share" } else { "independent" },
        "source": prov.source,
        "tx_status": prov.tx_status,
        "tx_receipt": prov.receipt,
        "warning": prov.warning,
        "events": [fork_ev, agr_ev],
        "state_root": root_hash
    });

    if let Some(key) = idem_cache_key {
        state
            .idempotency_cache
            .write()
            .await
            .insert(key, response_body.clone());
    }

    (StatusCode::OK, Json(response_body)).into_response()
}

#[derive(Debug, Deserialize)]
struct TxVerifyRequest {
    tx_hash: String,
}

/// `POST /api/tx/verify` — verify an EVM transaction hash against the configured RPC
async fn post_tx_verify(
    State(state): State<Arc<AppState>>,
    Json(req): Json<TxVerifyRequest>,
) -> Response {
    let resolved_rpc = state
        .config
        .read()
        .await
        .blockchain
        .rpc_url
        .clone()
        .filter(|s| !s.trim().is_empty());

    let Some(rpc) = resolved_rpc else {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "NoRpcConfigured",
                "message": "No EVM_RPC_URL is configured in .env."
            })),
        )
            .into_response();
    };

    match sync::verify_tx_receipt(&rpc, &req.tx_hash).await {
        Ok(receipt) => (
            StatusCode::OK,
            Json(json!({
                "ok": true,
                "receipt": receipt
            })),
        )
            .into_response(),
        Err(err) => (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "TxVerificationFailed",
                "message": err
            })),
        )
            .into_response(),
    }
}

#[derive(Debug, Deserialize, Default)]
struct ChainSyncRequest {
    #[serde(default)]
    from_block: Option<u64>,
}

/// `POST /api/chain/sync` — pull `eth_getLogs` from configured contracts and append deduplicated OnChain events
async fn post_chain_sync(State(state): State<Arc<AppState>>, body: Bytes) -> Response {
    let req: ChainSyncRequest = if body.is_empty() {
        ChainSyncRequest::default()
    } else {
        serde_json::from_slice(&body).unwrap_or_default()
    };

    let (rpc_url, contract_addresses) = {
        let cfg = state.config.read().await;
        let addrs: Vec<String> = cfg
            .blockchain
            .contract_entries()
            .into_iter()
            .filter_map(|(_, _, addr)| addr.map(|s| s.trim().to_string()))
            .filter(|s| !s.is_empty())
            .collect();
        (
            cfg.blockchain
                .rpc_url
                .clone()
                .filter(|s| !s.trim().is_empty()),
            addrs,
        )
    };

    let Some(rpc) = rpc_url else {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({
                "ok": false,
                "error": "NoRpcConfigured",
                "message": "No EVM_RPC_URL is configured for chain log synchronization."
            })),
        )
            .into_response();
    };

    let from_block = match req.from_block {
        Some(b) => b,
        None => *state.last_synced_block.read().await,
    };

    let logs = match sync::sync_contract_logs(&rpc, &contract_addresses, from_block).await {
        Ok(logs) => logs,
        Err(err) => {
            return (
                StatusCode::BAD_GATEWAY,
                Json(json!({
                    "ok": false,
                    "error": "ChainSyncFailed",
                    "message": err
                })),
            )
                .into_response();
        }
    };

    let now_ts = state.effective_now_ts().await;
    let mut added_events: Vec<EventEnvelope> = Vec::new();
    let mut max_block = from_block;

    for log in &logs {
        if log.block_number > max_block {
            max_block = log.block_number;
        }

        // Deduplicate by (tx_hash, log_index)
        let already_exists = {
            let existing = state.events.read().await;
            existing.iter().any(|e| {
                e.tx_hash.as_deref() == Some(log.tx_hash.as_str())
                    && e.payload.get("log_index").and_then(|v| v.as_u64()) == Some(log.log_index)
            })
        };

        if already_exists {
            continue;
        }

        let ev = state
            .append_event(EventEnvelope {
                id: format!("evt-chain-{}", &Uuid::new_v4().to_string()[..8]),
                seq: 0,
                timestamp: now_ts,
                event_type: EventType::AttestationIssued,
                source: EventSource::OnChain,
                trust_level: TrustLevel::L5,
                actor_id: log.contract_address.clone(),
                subject_id: log.contract_address.to_lowercase(),
                tx_hash: Some(log.tx_hash.clone()),
                block_number: Some(log.block_number),
                chain_id: log.chain_id,
                contract_address: Some(log.contract_address.clone()),
                tx_status: TxStatus::Confirmed,
                cid: None,
                summary: log.summary.clone(),
                payload: json!({
                    "log_index": log.log_index,
                    "block_number": log.block_number,
                    "contract_address": log.contract_address,
                    "topics": log.topics,
                    "data": log.data
                }),
            })
            .await;
        added_events.push(ev);
    }

    let next_block = if !logs.is_empty() {
        max_block.saturating_add(1)
    } else {
        from_block
    };
    *state.last_synced_block.write().await = next_block;

    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "from_block": from_block,
            "last_synced_block": next_block,
            "contracts_watched": contract_addresses.len(),
            "logs_fetched": logs.len(),
            "events_added": added_events.len(),
            "events": added_events
        })),
    )
        .into_response()
}

#[cfg(test)]
mod tests {
    use super::*;
    use nosih_core::attribution::verify_merkle_proof;

    #[test]
    fn test_validate_contributors_strict_sum() {
        // 50% + 30% + 40% = 120% -> must be rejected
        let over_100 = vec![
            ContributorInput {
                name: "Alice".to_string(),
                weight_bps: 5000,
            },
            ContributorInput {
                name: "Dev A".to_string(),
                weight_bps: 3000,
            },
            ContributorInput {
                name: "Dev B".to_string(),
                weight_bps: 4000,
            },
        ];
        assert!(validate_contributors(&over_100).is_err());

        // Empty name -> rejected
        let empty_name = vec![ContributorInput {
            name: "   ".to_string(),
            weight_bps: 10_000,
        }];
        assert!(validate_contributors(&empty_name).is_err());

        // Zero weight -> rejected
        let zero_weight = vec![
            ContributorInput {
                name: "Alice".to_string(),
                weight_bps: 10_000,
            },
            ContributorInput {
                name: "Bob".to_string(),
                weight_bps: 0,
            },
        ];
        assert!(validate_contributors(&zero_weight).is_err());

        // Exact 10,000 bps -> accepted
        let valid = vec![
            ContributorInput {
                name: "Alice".to_string(),
                weight_bps: 5000,
            },
            ContributorInput {
                name: "Dev A".to_string(),
                weight_bps: 3000,
            },
            ContributorInput {
                name: "Dev B".to_string(),
                weight_bps: 2000,
            },
        ];
        assert!(validate_contributors(&valid).is_ok());

        // Empty list falls back to default contributors -> accepted
        assert!(validate_contributors(&[]).is_ok());
    }

    #[test]
    fn test_is_authorized_successor() {
        let successors = vec!["dev-a".to_string(), "dev-b".to_string()];
        assert!(is_authorized_successor("dev-a", &successors));
        assert!(is_authorized_successor("Dev A", &successors));
        assert!(is_authorized_successor("dev-b", &successors));
        assert!(!is_authorized_successor("attacker", &successors));
        assert!(!is_authorized_successor("alice", &successors));
    }

    #[test]
    fn test_openfund_split_and_merkle_distribution() {
        let weights = vec![
            ("alice".to_string(), 5000),
            ("dev-a".to_string(), 3000),
            ("dev-b".to_string(), 2000),
        ];
        let split = split_revenue_bps(1_000_000, 1000, &weights);
        let merkle = build_merkle_distribution(&split.allocations);
        assert_eq!(merkle.total_amount, 100_000);
        assert_eq!(merkle.leaves.len(), 3);
        for leaf in &merkle.leaves {
            assert!(verify_merkle_proof(&leaf.leaf_hash, &leaf.proof, &merkle.root));
        }
    }
}

#[cfg(test)]
mod http_route_tests {
    use super::*;

    async fn spawn_test_server() -> String {
        let state = AppState::new(NosihConfig::default(), false);
        let router = build_router(state);
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0")
            .await
            .expect("bind ephemeral test port");
        let addr = listener.local_addr().expect("local addr");
        tokio::spawn(async move {
            let _ = axum::serve(listener, router).await;
        });
        format!("http://{}", addr)
    }

    #[tokio::test]
    async fn root_and_status_emit_hardened_security_headers() {
        let base = spawn_test_server().await;
        let client = reqwest::Client::new();

        let root_res = client.get(format!("{base}/")).send().await.expect("GET /");
        assert_eq!(root_res.status(), reqwest::StatusCode::OK);
        let hdrs = root_res.headers();
        assert_eq!(hdrs.get("x-content-type-options").and_then(|v| v.to_str().ok()), Some("nosniff"));
        assert_eq!(hdrs.get("x-frame-options").and_then(|v| v.to_str().ok()), Some("DENY"));
        assert_eq!(hdrs.get("referrer-policy").and_then(|v| v.to_str().ok()), Some("no-referrer"));
        assert!(hdrs.contains_key("content-security-policy"));
        assert!(hdrs.contains_key("permissions-policy"));
        assert_eq!(hdrs.get("cross-origin-opener-policy").and_then(|v| v.to_str().ok()), Some("same-origin"));

        let status_res = client.get(format!("{base}/api/status")).send().await.expect("GET /api/status");
        assert_eq!(status_res.status(), reqwest::StatusCode::OK);
        let body: Value = status_res.json().await.expect("status json");
        assert!(body.get("event_count").is_some());
    }

    #[tokio::test]
    async fn graph_nodes_codetrace_archaeology_and_export_roundtrip() {
        let base = spawn_test_server().await;
        let client = reqwest::Client::new();

        // Graph & 404 node check
        let g = client.get(format!("{base}/api/graph")).send().await.expect("GET /api/graph");
        assert_eq!(g.status(), reqwest::StatusCode::OK);
        let g_json: Value = g.json().await.expect("graph json");
        assert!(g_json.get("state_root").and_then(|v| v.as_str()).is_some());

        let missing = client.get(format!("{base}/api/nodes/nonexistent_id")).send().await.expect("GET missing node");
        assert_eq!(missing.status(), reqwest::StatusCode::NOT_FOUND);

        // CodeTrace scan fixture
        let ct = client
            .post(format!("{base}/api/codetrace/scan"))
            .json(&json!({ "target": "NovaW", "parent": "nova" }))
            .send()
            .await
            .expect("POST /api/codetrace/scan");
        assert_eq!(ct.status(), reqwest::StatusCode::OK);

        // Archaeology overview
        let arch = client.get(format!("{base}/api/archaeology/overview")).send().await.expect("GET /api/archaeology/overview");
        assert_eq!(arch.status(), reqwest::StatusCode::OK);

        // Export bundle -> verify roundtrip
        let zip_res = client.get(format!("{base}/api/export/bundle")).send().await.expect("GET /api/export/bundle");
        assert_eq!(zip_res.status(), reqwest::StatusCode::OK);
        let zip_bytes = zip_res.bytes().await.expect("bundle bytes");
        assert!(!zip_bytes.is_empty());

        let verify_res = client
            .post(format!("{base}/api/export/verify"))
            .body(zip_bytes)
            .send()
            .await
            .expect("POST /api/export/verify");
        assert_eq!(verify_res.status(), reqwest::StatusCode::OK);
        let verify_json: Value = verify_res.json().await.expect("verify json");
        assert_eq!(verify_json.get("valid").and_then(|v| v.as_bool()), Some(true));
    }
}
