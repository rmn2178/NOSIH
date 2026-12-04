//! Complete Axum REST API router for NOSIH + embedded UI fallback.

use crate::assets::serve_embedded_asset;
use crate::state::{resolve_demo_persona, AppState, AuthSession};
use axum::body::Bytes;
use axum::extract::{Path as AxumPath, Query, State};
use axum::http::{header, StatusCode};
use axum::response::{IntoResponse, Response};
use axum::routing::{get, post};
use axum::{Json, Router};
use chrono::Utc;
use nosih_codetrace::{scan_repository, ReuseTier};
use nosih_core::archaeology::{build_evidence_report_md, seed_archaeology_snapshot, simulate_counterfactual};
use nosih_core::attribution::{compute_inherited_credit, split_revenue_bps};
use nosih_core::graph::{diff_states, fold_events_until};
use nosih_core::risk::compute_risk_radar;
use nosih_core::types::{EventEnvelope, EventSource, EventType, NodeType, TrustLevel};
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

pub fn build_router(state: Arc<AppState>) -> Router {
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
        .fallback(serve_embedded_asset)
        .layer(CorsLayer::permissive())
        .with_state(state)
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
        "clock_offset_days": clock_offset_secs / 86_400,
        "event_count": event_count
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
    let mut graph_state = fold_events_until(&events, query.at);
    if query.at.is_none() && offset != 0 {
        if let Some(as_of) = graph_state.as_of_ts {
            graph_state.as_of_ts = Some(as_of.saturating_add(offset));
        }
    }

    let state_root = graph_state.state_root();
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
    let events = state.events.read().await.clone();
    let graph_state = fold_events_until(&events, None);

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

    let events = state.events.read().await.clone();
    let graph_state = fold_events_until(&events, None);

    Json(json!({
        "ok": true,
        "finding": finding,
        "scan_event": scan_event,
        "reuse_event": reuse_event,
        "state_root": graph_state.state_root()
    }))
}

#[derive(Debug, Deserialize)]
struct OpenFundSimulateRequest {
    project_id: String,
    #[serde(default = "default_revenue_amount")]
    amount: u64,
    #[serde(default = "default_currency")]
    currency: String,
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
    let events_snapshot = state.events.read().await.clone();
    let graph_state = fold_events_until(&events_snapshot, None);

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
            source: EventSource::Simulated,
            trust_level: TrustLevel::L4,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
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
            source: EventSource::Simulated,
            trust_level: TrustLevel::L5,
            actor_id: actor,
            subject_id: pid.clone(),
            tx_hash: Some(format!("0x{:064x}", (now_ts + 1) as u128)),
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
                "allocations": allocations_json
            }),
        })
        .await;

    let updated_events = state.events.read().await.clone();
    let updated_root = fold_events_until(&updated_events, None).state_root();

    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "project_id": pid,
            "upstream_project_id": upstream_id,
            "currency": req.currency,
            "split": split,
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
}

/// `POST /api/succession/action`
async fn post_succession_action(
    State(state): State<Arc<AppState>>,
    Json(req): Json<SuccessionActionRequest>,
) -> Response {
    let pid = req.project_id.trim().to_lowercase();
    let action = req.action.trim().to_lowercase();
    let current_persona = match req.actor.clone() {
        Some(actor) => actor,
        None => state.auth.read().await.persona.clone(),
    };
    let now_ts = state.effective_now_ts().await;

    match action.as_str() {
        "ping" => {
            let ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-hb-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::HeartbeatRecorded,
                    source: EventSource::OnChain,
                    trust_level: TrustLevel::L5,
                    actor_id: current_persona.clone(),
                    subject_id: pid.clone(),
                    tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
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
                    "event": ev
                })),
            )
                .into_response()
        }
        "fast_forward_days" => {
            let days = req.days.unwrap_or(95);
            let delta_secs = days.saturating_mul(86_400);
            let new_offset = {
                let mut guard = state.clock_offset_secs.write().await;
                *guard = guard.saturating_add(delta_secs);
                *guard
            };
            let effective_ts = state.effective_now_ts().await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "fast_forward_days",
                    "added_days": days,
                    "clock_offset_secs": new_offset,
                    "clock_offset_days": new_offset / 86_400,
                    "effective_ts": effective_ts
                })),
            )
                .into_response()
        }
        "flag_inactive" => {
            let ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-inact-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::SuccessionTriggered,
                    source: EventSource::OnChain,
                    trust_level: TrustLevel::L5,
                    actor_id: current_persona,
                    subject_id: pid.clone(),
                    tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
                    cid: None,
                    summary: format!(
                        "Primary maintainer flagged inactive on {}; succession window opened",
                        pid
                    ),
                    payload: json!({
                        "policy_id": format!("succ:{}", pid),
                        "primary_maintainer_id": "alice",
                        "designated_successors": ["dev-a", "dev-b"],
                        "inactivity_threshold_days": 90,
                        "status": "Triggered"
                    }),
                })
                .await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "flag_inactive",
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
            let completed_ev = state
                .append_event(EventEnvelope {
                    id: format!("evt-succ-{}", &Uuid::new_v4().to_string()[..8]),
                    seq: 0,
                    timestamp: now_ts,
                    event_type: EventType::SuccessionCompleted,
                    source: EventSource::OnChain,
                    trust_level: TrustLevel::L5,
                    actor_id: "dev-a".to_string(),
                    subject_id: pid.clone(),
                    tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
                    cid: None,
                    summary: format!(
                        "MaintainerActivated: Dev A claimed designated succession for {}",
                        pid
                    ),
                    payload: json!({
                        "policy_id": format!("succ:{}", pid),
                        "primary_maintainer_id": "dev-a",
                        "designated_successors": ["dev-a", "dev-b"],
                        "inactivity_threshold_days": 90,
                        "activated_maintainer": "dev-a",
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
                    source: EventSource::OnChain,
                    trust_level: TrustLevel::L5,
                    actor_id: "dev-a".to_string(),
                    subject_id: pid.clone(),
                    tx_hash: Some(format!("0x{:064x}", (now_ts + 1) as u128)),
                    cid: None,
                    summary: format!("MaintainerActivated: Dev A appointed active lead maintainer of {}", pid),
                    payload: json!({
                        "maintainer_id": "dev-a",
                        "maintainer_name": "Dev A"
                    }),
                })
                .await;

            (
                StatusCode::OK,
                Json(json!({
                    "ok": true,
                    "action": "successor_claim",
                    "activated_maintainer": "Dev A",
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
    let graph_state = fold_events_until(&events, None);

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
        let graph_state = fold_events_until(&events, None);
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
        }),
    )
    .await
}


/// `GET /api/export/attribution-pack` — generates ready-to-commit ATTRIBUTION.md & NOSIH_LINEAGE.json
async fn get_export_attribution_pack(State(state): State<Arc<AppState>>) -> Json<Value> {
    use sha2::{Digest, Sha256};

    let events = state.events.read().await.clone();
    let graph = fold_events_until(&events, None);
    let novax_credit = compute_inherited_credit(&graph, "novax");

    let mut md = String::from("# ATTRIBUTION.md — Generated by Nosih\n\n");
    md.push_str("> Voluntary lineage and contributor recognition record. Does not alter or restrict the repository's SPDX open-source licence.\n\n");
    md.push_str(&format!("- **State Root**: `{}`\n", graph.state_root()));
    md.push_str(&format!("- **Total Indexed Events**: `{}`\n\n", events.len()));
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
        "state_root": graph.state_root(),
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
    90
}

/// `POST /api/registry/project` — interactively register an original OSS project, contributors & succession policy
async fn post_registry_project(
    State(state): State<Arc<AppState>>,
    Json(req): Json<RegisterProjectRequest>,
) -> Json<Value> {
    let pid = normalize_subject_id(&req.name);
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();
    let mut created_events = Vec::new();

    let proj_ev = state
        .append_event(EventEnvelope {
            id: format!("evt-proj-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::ProjectRegistered,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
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
            ContributorInput { name: "Developer A".to_string(), weight_bps: 4000 },
            ContributorInput { name: "Developer B".to_string(), weight_bps: 2500 },
            ContributorInput { name: "Developer C".to_string(), weight_bps: 2000 },
            ContributorInput { name: "Developer D".to_string(), weight_bps: 1500 },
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
                source: EventSource::OnChain,
                trust_level: TrustLevel::L4,
                actor_id: actor.clone(),
                subject_id: pid.clone(),
                tx_hash: Some(format!("0x{:064x}", (now_ts + idx as i64 + 1) as u128)),
                cid: None,
                summary: format!("ContributorAdded: {} ({:.1}%) on {}", c.name, c.weight_bps as f64 / 100.0, req.name),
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
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: actor.clone(),
            subject_id: pid.clone(),
            tx_hash: Some(format!("0x{:064x}", (now_ts + 99) as u128)),
            cid: Some(format!("bafypol{}", &Uuid::new_v4().to_string()[..12])),
            summary: format!("SuccessionPolicyCreated: {}d inactivity -> {}", req.inactivity_days, req.successor),
            payload: json!({
                "primary_maintainer_id": actor,
                "designated_successors": [req.successor],
                "inactivity_threshold_days": req.inactivity_days
            }),
        })
        .await;
    created_events.push(succ_ev);

    let all_events = state.events.read().await.clone();
    let root_hash = fold_events_until(&all_events, None).state_root();

    Json(json!({
        "ok": true,
        "project_id": pid,
        "events_created": created_events.len(),
        "state_root": root_hash
    }))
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
}

/// `POST /api/registry/fork` — interactively create a fork with voluntary agreement or independence declaration
async fn post_registry_fork(
    State(state): State<Arc<AppState>>,
    Json(req): Json<RegisterForkRequest>,
) -> Json<Value> {
    let fid = normalize_subject_id(&req.name);
    let parent_id = normalize_subject_id(&req.parent_id);
    let now_ts = state.effective_now_ts().await;
    let actor = state.auth.read().await.persona.clone();

    let fork_ev = state
        .append_event(EventEnvelope {
            id: format!("evt-fork-{}", &Uuid::new_v4().to_string()[..8]),
            seq: 0,
            timestamp: now_ts,
            event_type: EventType::ForkCreated,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L4,
            actor_id: actor.clone(),
            subject_id: fid.clone(),
            tx_hash: Some(format!("0x{:064x}", now_ts as u128)),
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
                source: EventSource::OnChain,
                trust_level: TrustLevel::L5,
                actor_id: actor,
                subject_id: fid.clone(),
                tx_hash: Some(format!("0x{:064x}", (now_ts + 1) as u128)),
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
                source: EventSource::OnChain,
                trust_level: TrustLevel::L5,
                actor_id: actor,
                subject_id: fid.clone(),
                tx_hash: Some(format!("0x{:064x}", (now_ts + 1) as u128)),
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

    let all_events = state.events.read().await.clone();
    let root_hash = fold_events_until(&all_events, None).state_root();

    Json(json!({
        "ok": true,
        "fork_id": fid,
        "parent_id": parent_id,
        "mode": if req.accept_revenue_share && req.revenue_share_bps > 0 { "voluntary_revenue_share" } else { "independent" },
        "events": [fork_ev, agr_ev],
        "state_root": root_hash
    }))
}
