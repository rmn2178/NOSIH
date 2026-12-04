//! Shared application state for the NOSIH Axum server.

use chrono::Utc;
use nosih_core::graph::{fold_events_until, GraphState};
use nosih_core::seed::seed_nova_family;
use nosih_core::types::EventEnvelope;
use nosih_env::checker::SystemCheckReport;
use nosih_env::config::NosihConfig;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::Arc;
use tokio::sync::RwLock;

/// Active authenticated wallet or demo persona session.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AuthSession {
    pub signed_in: bool,
    pub mode: String,
    pub address: String,
    pub persona: String,
    pub role: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub message: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub signature: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub chain_id: Option<u64>,
    pub contract_binding_verified: bool,
    pub bound_contracts_count: usize,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub signed_in_at: Option<String>,
}

impl Default for AuthSession {
    fn default() -> Self {
        Self {
            signed_in: false,
            mode: "unauthenticated".to_string(),
            address: String::new(),
            persona: "Guest".to_string(),
            role: "viewer".to_string(),
            message: None,
            signature: None,
            chain_id: None,
            contract_binding_verified: false,
            bound_contracts_count: 0,
            signed_in_at: None,
        }
    }
}

/// Built-in demo persona profile for instant role switching.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DemoPersona {
    pub id: String,
    pub name: String,
    pub role: String,
    pub address: String,
}

/// Resolve a demo persona by name or ID (case-insensitive).
pub fn resolve_demo_persona(name_or_id: &str) -> DemoPersona {
    let key = name_or_id.trim().to_lowercase();
    match key.as_str() {
        "alice" | "lead_maintainer" => DemoPersona {
            id: "alice".to_string(),
            name: "Alice".to_string(),
            role: "Nova Lead Maintainer (50% Attribution)".to_string(),
            address: "0xA11CE00000000000000000000000000000000001".to_string(),
        },
        "dev a" | "dev-a" | "deva" | "successor" => DemoPersona {
            id: "dev-a".to_string(),
            name: "Dev A".to_string(),
            role: "Core Contributor & Designated Successor (30%)".to_string(),
            address: "0xDEVA000000000000000000000000000000000002".to_string(),
        },
        "dev b" | "dev-b" | "devb" => DemoPersona {
            id: "dev-b".to_string(),
            name: "Dev B".to_string(),
            role: "Core Contributor (20%)".to_string(),
            address: "0xDEVB000000000000000000000000000000000003".to_string(),
        },
        "novax operator" | "novax" | "novax-op" => DemoPersona {
            id: "novax-operator".to_string(),
            name: "NovaX Operator".to_string(),
            role: "Funded Fork Operator (10% OpenFund Pledge)".to_string(),
            address: "0x90a1000000000000000000000000000000000004".to_string(),
        },
        "novay operator" | "novay" | "novay-op" => DemoPersona {
            id: "novay-operator".to_string(),
            name: "NovaY Operator".to_string(),
            role: "Independent Fork Operator (No Agreement)".to_string(),
            address: "0x90a2000000000000000000000000000000000005".to_string(),
        },
        "attacker" | "unauthorized" => DemoPersona {
            id: "attacker".to_string(),
            name: "Attacker".to_string(),
            role: "Unauthorized Third Party".to_string(),
            address: "0xBAD000000000000000000000000000000000DEAD".to_string(),
        },
        _ => DemoPersona {
            id: key.replace(' ', "-"),
            name: name_or_id.trim().to_string(),
            role: "Custom Wallet Signer".to_string(),
            address: "0xC057000000000000000000000000000000000099".to_string(),
        },
    }
}

/// Thread-safe shared state for the NOSIH server.
pub struct AppState {
    pub config: RwLock<NosihConfig>,
    pub last_check: RwLock<Option<SystemCheckReport>>,
    pub events: RwLock<Vec<EventEnvelope>>,
    pub auth: RwLock<AuthSession>,
    pub clock_offset_secs: RwLock<i64>,
    pub env_configured: RwLock<bool>,
    pub checks_passed: RwLock<bool>,
    pub signed_in: RwLock<bool>,
    pub idempotency_cache: RwLock<HashMap<String, serde_json::Value>>,
    pub last_synced_block: RwLock<u64>,
    pub cached_latest_graph: RwLock<Option<(usize, GraphState, String)>>,
}

impl AppState {
    pub fn new(initial_config: NosihConfig, preconfigured: bool) -> Arc<Self> {
        Arc::new(Self {
            config: RwLock::new(initial_config),
            last_check: RwLock::new(None),
            events: RwLock::new(seed_nova_family()),
            auth: RwLock::new(AuthSession::default()),
            clock_offset_secs: RwLock::new(0),
            env_configured: RwLock::new(preconfigured),
            checks_passed: RwLock::new(false),
            signed_in: RwLock::new(false),
            idempotency_cache: RwLock::new(HashMap::new()),
            last_synced_block: RwLock::new(0),
            cached_latest_graph: RwLock::new(None),
        })
    }

    /// Compute the current bootstrap stage (`needs_env`, `needs_check`, `needs_signin`, `running`).
    pub async fn bootstrap_stage(&self) -> &'static str {
        let env_ok = *self.env_configured.read().await;
        let checks_ok = *self.checks_passed.read().await;
        let auth_ok = *self.signed_in.read().await;

        if !env_ok {
            "needs_env"
        } else if !checks_ok {
            "needs_check"
        } else if !auth_ok {
            "needs_signin"
        } else {
            "running"
        }
    }

    /// Return the current effective Unix timestamp including the demo clock offset.
    pub async fn effective_now_ts(&self) -> i64 {
        let offset = *self.clock_offset_secs.read().await;
        let max_event_ts = self
            .events
            .read()
            .await
            .iter()
            .map(|e| e.timestamp)
            .max()
            .unwrap_or_else(|| Utc::now().timestamp());
        let base = Utc::now().timestamp().max(max_event_ts);
        base.saturating_add(offset)
    }

    /// Return the materialized latest `(GraphState, state_root)` in O(1) when the event log
    /// length matches the cached fold; otherwise fold once and cache the result.
    pub async fn latest_graph(&self) -> (GraphState, String) {
        let event_len = self.events.read().await.len();
        {
            let cache = self.cached_latest_graph.read().await;
            if let Some((cached_len, ref graph, ref root)) = *cache {
                if cached_len == event_len {
                    return (graph.clone(), root.clone());
                }
            }
        }

        let events = self.events.read().await.clone();
        let len = events.len();
        let graph = fold_events_until(&events, None);
        let root = graph.state_root();
        *self.cached_latest_graph.write().await = Some((len, graph.clone(), root.clone()));
        (graph, root)
    }

    /// Append a new event to the in-memory append-only log, assigning the next monotonic `seq`.
    pub async fn append_event(&self, mut event: EventEnvelope) -> EventEnvelope {
        let mut events = self.events.write().await;
        let next_seq = events.iter().map(|e| e.seq).max().unwrap_or(0) + 1;
        event.seq = next_seq;
        events.push(event.clone());
        drop(events);
        *self.cached_latest_graph.write().await = None;
        event
    }
}
