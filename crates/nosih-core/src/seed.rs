use crate::types::{EventEnvelope, EventSource, EventType, TrustLevel};
use serde_json::json;

/// Generates an 18-event chronological seed history for the Nova open-source ecosystem.
///
/// Includes:
/// - `nova` (core project) with Alice (50%), Dev A (30%), Dev B (20%), and a succession policy
/// - `novax` (10% funded fork)
/// - `novay` (independent fork)
/// - `novaz` (5% funded downstream fork of NovaX)
/// - `novav` (vendored component derived from Nova)
/// - `novaw` (CodeTrace Tier B 62% detected derivative of Nova)
/// - Revenue event of INR 10,00,000 (`1_000_000`) on NovaX -> 10% (`100_000`) split across
///   Alice (50,000), Dev A (30,000), and Dev B (20,000).
pub fn seed_nova_family() -> Vec<EventEnvelope> {
    // Base timestamp: 2026-01-15T09:00:00Z
    let base_ts: i64 = 1_768_467_600;
    let day: i64 = 86_400;

    vec![
        EventEnvelope {
            id: "evt-nova-001".to_string(),
            seq: 1,
            timestamp: base_ts,
            event_type: EventType::ProjectRegistered,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0001c4b2e87d11223344556677889900aabbccddeeff0011223344556601".to_string()),
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz01".to_string()),
            summary: "Registered Nova core project on-chain".to_string(),
            payload: json!({
                "name": "Nova",
                "license": "Apache-2.0",
                "repo": "https://github.com/nova-oss/nova",
                "ecosystem": "Nova Family"
            }),
        },
        EventEnvelope {
            id: "evt-nova-002".to_string(),
            seq: 2,
            timestamp: base_ts + day,
            event_type: EventType::MaintainerAppointed,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0002c4b2e87d11223344556677889900aabbccddeeff0011223344556602".to_string()),
            cid: None,
            summary: "Appointed Alice as lead maintainer of Nova".to_string(),
            payload: json!({
                "maintainer_id": "alice",
                "maintainer_name": "Alice"
            }),
        },
        EventEnvelope {
            id: "evt-nova-003".to_string(),
            seq: 3,
            timestamp: base_ts + 2 * day,
            event_type: EventType::ContributorAdded,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0003c4b2e87d11223344556677889900aabbccddeeff0011223344556603".to_string()),
            cid: None,
            summary: "Recorded 50% (5000 bps) attribution weight for Alice on Nova".to_string(),
            payload: json!({
                "contributor_id": "alice",
                "contributor_name": "Alice",
                "weight_bps": 5000,
                "role": "lead_maintainer"
            }),
        },
        EventEnvelope {
            id: "evt-nova-004".to_string(),
            seq: 4,
            timestamp: base_ts + 3 * day,
            event_type: EventType::ContributorAdded,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L4,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0004c4b2e87d11223344556677889900aabbccddeeff0011223344556604".to_string()),
            cid: None,
            summary: "Recorded 30% (3000 bps) attribution weight for Dev A on Nova".to_string(),
            payload: json!({
                "contributor_id": "dev-a",
                "contributor_name": "Dev A",
                "weight_bps": 3000,
                "role": "core_contributor"
            }),
        },
        EventEnvelope {
            id: "evt-nova-005".to_string(),
            seq: 5,
            timestamp: base_ts + 4 * day,
            event_type: EventType::ContributorAdded,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L4,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0005c4b2e87d11223344556677889900aabbccddeeff0011223344556605".to_string()),
            cid: None,
            summary: "Recorded 20% (2000 bps) attribution weight for Dev B on Nova".to_string(),
            payload: json!({
                "contributor_id": "dev-b",
                "contributor_name": "Dev B",
                "weight_bps": 2000,
                "role": "contributor"
            }),
        },
        EventEnvelope {
            id: "evt-nova-006".to_string(),
            seq: 6,
            timestamp: base_ts + 8 * day,
            event_type: EventType::SuccessionPolicyCreated,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: Some("0x9a1f0006c4b2e87d11223344556677889900aabbccddeeff0011223344556606".to_string()),
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz06".to_string()),
            summary: "Activated 90-day succession policy for Nova naming Dev A and Dev B".to_string(),
            payload: json!({
                "policy_id": "succ-nova-01",
                "primary_maintainer_id": "alice",
                "designated_successors": ["dev-a", "dev-b"],
                "inactivity_threshold_days": 90
            }),
        },
        EventEnvelope {
            id: "evt-nova-007".to_string(),
            seq: 7,
            timestamp: base_ts + 14 * day,
            event_type: EventType::ReleasePublished,
            source: EventSource::Attested,
            trust_level: TrustLevel::L4,
            actor_id: "alice".to_string(),
            subject_id: "nova".to_string(),
            tx_hash: None,
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz07".to_string()),
            summary: "Published Nova v1.0.0 signed release artifact".to_string(),
            payload: json!({
                "version": "v1.0.0",
                "tag": "v1.0.0"
            }),
        },
        EventEnvelope {
            id: "evt-nova-008".to_string(),
            seq: 8,
            timestamp: base_ts + 25 * day,
            event_type: EventType::ForkCreated,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "novax-team".to_string(),
            subject_id: "novax".to_string(),
            tx_hash: Some("0x9a1f0008c4b2e87d11223344556677889900aabbccddeeff0011223344556608".to_string()),
            cid: None,
            summary: "Created NovaX commercial fork from Nova (85% traced code share)".to_string(),
            payload: json!({
                "name": "NovaX",
                "parent_id": "nova",
                "traced_code_share": 0.85,
                "repo": "https://github.com/novax-labs/novax"
            }),
        },
        EventEnvelope {
            id: "evt-nova-009".to_string(),
            seq: 9,
            timestamp: base_ts + 27 * day,
            event_type: EventType::AgreementSigned,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "novax-team".to_string(),
            subject_id: "novax".to_string(),
            tx_hash: Some("0x9a1f0009c4b2e87d11223344556677889900aabbccddeeff0011223344556609".to_string()),
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz09".to_string()),
            summary: "Signed 10% (1000 bps) upstream revenue-share agreement between NovaX and Nova".to_string(),
            payload: json!({
                "agreement_id": "agr-novax-nova-10pct",
                "title": "NovaX -> Nova 10% Upstream Revenue Share",
                "upstream_project_id": "nova",
                "revenue_share_bps": 1000,
                "signatories": ["alice", "novax-team"]
            }),
        },
        EventEnvelope {
            id: "evt-nova-010".to_string(),
            seq: 10,
            timestamp: base_ts + 28 * day,
            event_type: EventType::ForkFunded,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "novax-team".to_string(),
            subject_id: "novax".to_string(),
            tx_hash: Some("0x9a1f0010c4b2e87d11223344556677889900aabbccddeeff0011223344556610".to_string()),
            cid: None,
            summary: "Activated 10% funded upstream pledge on NovaX".to_string(),
            payload: json!({
                "upstream_id": "nova",
                "revenue_share_bps": 1000
            }),
        },
        EventEnvelope {
            id: "evt-nova-011".to_string(),
            seq: 11,
            timestamp: base_ts + 40 * day,
            event_type: EventType::ForkCreated,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: "novay-org".to_string(),
            subject_id: "novay".to_string(),
            tx_hash: None,
            cid: None,
            summary: "Created NovaY fork from Nova (40% traced code share)".to_string(),
            payload: json!({
                "name": "NovaY",
                "parent_id": "nova",
                "traced_code_share": 0.40,
                "repo": "https://github.com/novay-org/novay"
            }),
        },
        EventEnvelope {
            id: "evt-nova-012".to_string(),
            seq: 12,
            timestamp: base_ts + 42 * day,
            event_type: EventType::ForkDeclaredIndependent,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: "novay-org".to_string(),
            subject_id: "novay".to_string(),
            tx_hash: None,
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz12".to_string()),
            summary: "NovaY declared independent governance with 0% revenue share".to_string(),
            payload: json!({
                "reason": "Clean-room divergence under Apache-2.0"
            }),
        },
        EventEnvelope {
            id: "evt-nova-013".to_string(),
            seq: 13,
            timestamp: base_ts + 55 * day,
            event_type: EventType::ForkCreated,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L4,
            actor_id: "novaz-guild".to_string(),
            subject_id: "novaz".to_string(),
            tx_hash: Some("0x9a1f0013c4b2e87d11223344556677889900aabbccddeeff0011223344556613".to_string()),
            cid: None,
            summary: "Created NovaZ downstream fork from NovaX (70% traced code share)".to_string(),
            payload: json!({
                "name": "NovaZ",
                "parent_id": "novax",
                "traced_code_share": 0.70,
                "repo": "https://github.com/novaz-guild/novaz"
            }),
        },
        EventEnvelope {
            id: "evt-nova-014".to_string(),
            seq: 14,
            timestamp: base_ts + 57 * day,
            event_type: EventType::ForkFunded,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L4,
            actor_id: "novaz-guild".to_string(),
            subject_id: "novaz".to_string(),
            tx_hash: Some("0x9a1f0014c4b2e87d11223344556677889900aabbccddeeff0011223344556614".to_string()),
            cid: None,
            summary: "Activated 5% (500 bps) funded upstream pledge on NovaZ".to_string(),
            payload: json!({
                "upstream_id": "novax",
                "revenue_share_bps": 500
            }),
        },
        EventEnvelope {
            id: "evt-nova-015".to_string(),
            seq: 15,
            timestamp: base_ts + 70 * day,
            event_type: EventType::ComponentVendored,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: "novav-maint".to_string(),
            subject_id: "novav".to_string(),
            tx_hash: None,
            cid: None,
            summary: "NovaV vendored core scheduler module from Nova (35% traced code share)".to_string(),
            payload: json!({
                "name": "NovaV",
                "source_project_id": "nova",
                "traced_code_share": 0.35,
                "vendored_path": "vendor/nova-scheduler"
            }),
        },
        EventEnvelope {
            id: "evt-nova-016".to_string(),
            seq: 16,
            timestamp: base_ts + 85 * day,
            event_type: EventType::CodeTraceScanCompleted,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: "codetrace-bot".to_string(),
            subject_id: "novaw".to_string(),
            tx_hash: None,
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz16".to_string()),
            summary: "Completed CodeTrace AST/token scan on NovaW repository".to_string(),
            payload: json!({
                "scan_id": "scan-novaw-001",
                "target_repo": "https://github.com/stealth-corp/novaw",
                "engine": "nosih-codetrace-v0.1"
            }),
        },
        EventEnvelope {
            id: "evt-nova-017".to_string(),
            seq: 17,
            timestamp: base_ts + 85 * day + 300,
            event_type: EventType::DerivativeDetected,
            source: EventSource::Attested,
            trust_level: TrustLevel::L3,
            actor_id: "codetrace-bot".to_string(),
            subject_id: "novaw".to_string(),
            tx_hash: None,
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz17".to_string()),
            summary: "CodeTrace Tier B detected NovaW as 62% unattributed derivative of Nova".to_string(),
            payload: json!({
                "name": "NovaW",
                "source_project_id": "nova",
                "tier": "Tier B",
                "similarity_score": 0.62,
                "matched_files": 31,
                "total_files": 50
            }),
        },
        EventEnvelope {
            id: "evt-nova-018".to_string(),
            seq: 18,
            timestamp: base_ts + 100 * day,
            event_type: EventType::RevenueSplitExecuted,
            source: EventSource::OnChain,
            trust_level: TrustLevel::L5,
            actor_id: "novax-treasury".to_string(),
            subject_id: "novax".to_string(),
            tx_hash: Some("0x9a1f0018c4b2e87d11223344556677889900aabbccddeeff0011223344556618".to_string()),
            cid: Some("bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbz18".to_string()),
            summary: "Executed INR 10,00,000 NovaX revenue split -> INR 1,00,000 to Nova contributors (Alice 50k, Dev A 30k, Dev B 20k)".to_string(),
            payload: json!({
                "revenue_id": "rev-novax-q1-2026",
                "currency": "INR",
                "gross_amount": 1000000,
                "upstream_share_bps": 1000,
                "distributed_amount": 100000,
                "allocations": [
                    { "recipient": "alice", "amount": 50000 },
                    { "recipient": "dev-a", "amount": 30000 },
                    { "recipient": "dev-b", "amount": 20000 }
                ]
            }),
        },
    ]
}
