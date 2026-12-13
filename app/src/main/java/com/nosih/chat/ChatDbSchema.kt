package com.nosih.chat

/**
 * Schema of the NOSIH personal intelligence database as plain SQL, testable on JVM SQLite.
 * Preserves v2-v9 compatibility and introduces v10 for NOSIH:
 * - Personal Knowledge Graph (kg_nodes, kg_edges)
 * - Local vector embeddings & episodic decay metadata (memory_vectors)
 * - NOSIH encrypted profile, topic/contact pools & app access rules
 * - Night Evolution Engine run telemetry & LoRA checkpoint audit logs (evolution_runs)
 */
object ChatDbSchema {
    const val VERSION = 10

    private val v2: List<String> = listOf(
        "CREATE TABLE conversations (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, " +
            "updated_at INTEGER NOT NULL)",
        "CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, conversation_id INTEGER NOT NULL, " +
            "role TEXT NOT NULL, text TEXT NOT NULL, steps_json TEXT NOT NULL, created_at INTEGER NOT NULL, " +
            "cards_json TEXT)",
        "CREATE INDEX idx_messages_conversation ON messages(conversation_id)",
    )

    private val v3: List<String> = listOf(
        "CREATE TABLE memories (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, kind TEXT NOT NULL, " +
            "confidence TEXT NOT NULL, conversation_id INTEGER, origin TEXT, date TEXT, due TEXT, " +
            "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
        "CREATE INDEX idx_memories_updated ON memories(updated_at)",
        "CREATE VIRTUAL TABLE memories_fts USING fts4(text)",
        "CREATE TRIGGER memories_fts_insert AFTER INSERT ON memories BEGIN " +
            "INSERT INTO memories_fts(docid, text) VALUES (new.id, new.text); END",
        "CREATE TRIGGER memories_fts_update AFTER UPDATE OF text ON memories BEGIN " +
            "UPDATE memories_fts SET text = new.text WHERE docid = old.id; END",
        "CREATE TRIGGER memories_fts_delete AFTER DELETE ON memories BEGIN " +
            "DELETE FROM memories_fts WHERE docid = old.id; END",
        "CREATE VIRTUAL TABLE messages_fts USING fts4(text)",
        "CREATE TRIGGER messages_fts_insert AFTER INSERT ON messages BEGIN " +
            "INSERT INTO messages_fts(docid, text) VALUES (new.id, new.text); END",
        "CREATE TRIGGER messages_fts_update AFTER UPDATE OF text ON messages BEGIN " +
            "UPDATE messages_fts SET text = new.text WHERE docid = old.id; END",
        "CREATE TRIGGER messages_fts_delete AFTER DELETE ON messages BEGIN " +
            "DELETE FROM messages_fts WHERE docid = old.id; END",
        "INSERT INTO messages_fts(docid, text) SELECT id, text FROM messages",
        "CREATE TABLE app_tips (id INTEGER PRIMARY KEY AUTOINCREMENT, package TEXT NOT NULL, task TEXT NOT NULL, " +
            "steps TEXT NOT NULL, created_at INTEGER NOT NULL)",
        "CREATE INDEX idx_app_tips_package ON app_tips(package)",
    )

    private val v4: List<String> = listOf("ALTER TABLE messages ADD COLUMN attachments_json TEXT")

    private val v5: List<String> = listOf(
        "CREATE TABLE notifications (key TEXT PRIMARY KEY, package TEXT NOT NULL, app_label TEXT NOT NULL, " +
            "title TEXT NOT NULL, text TEXT NOT NULL, posted_at INTEGER NOT NULL, is_group INTEGER NOT NULL DEFAULT 0)",
        "CREATE INDEX idx_notifications_posted ON notifications(posted_at)",
    )

    private val v6: List<String> = listOf(
        "ALTER TABLE conversations ADD COLUMN third_party_seen INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE notifications ADD COLUMN removed_at INTEGER",
    )

    private val v7: List<String> = listOf("UPDATE conversations SET third_party_seen = 1")

    private val v8: List<String> = listOf(
        "CREATE TABLE notification_facts (key TEXT PRIMARY KEY, posted_at INTEGER NOT NULL, status TEXT NOT NULL, " +
            "ready_at INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, kind TEXT, amount INTEGER, currency TEXT, " +
            "merchant TEXT, instrument TEXT, sender TEXT, needs_reply INTEGER, summary TEXT, money_event INTEGER, " +
            "parcel_id INTEGER, model TEXT, analyzed_at INTEGER)",
        "CREATE INDEX idx_facts_status ON notification_facts(status, ready_at)",
        "CREATE TABLE money_events (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, amount INTEGER NOT NULL, " +
            "currency TEXT NOT NULL, merchant TEXT, instrument TEXT, first_at INTEGER NOT NULL, last_at INTEGER NOT NULL, " +
            "source_count INTEGER NOT NULL, cancelled_amount INTEGER NOT NULL DEFAULT 0, refund_of INTEGER)",
        "CREATE INDEX idx_money_events_first ON money_events(first_at)",
        "CREATE TABLE parcels (id INTEGER PRIMARY KEY AUTOINCREMENT, carrier TEXT, tracking TEXT, item_hint TEXT, " +
            "stage TEXT NOT NULL, first_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, delivered_at INTEGER)",
        "CREATE TABLE understand_calls (day TEXT PRIMARY KEY, n INTEGER NOT NULL, last_at INTEGER NOT NULL)",
    )

    private val v9: List<String> = listOf(
        "CREATE TABLE app_routes (id INTEGER PRIMARY KEY AUTOINCREMENT, task TEXT NOT NULL, actions TEXT NOT NULL, " +
            "slots INTEGER NOT NULL, outline TEXT NOT NULL, uses INTEGER NOT NULL DEFAULT 0, " +
            "fails INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)",
    )

    /**
     * v10 (NOSIH): Personal Knowledge Graph, local vector index + episodic decay, encrypted profile,
     * NOSIH notification topic/contact pools, per-app privacy access rules, and Night Evolution logs.
     */
    private val v10: List<String> = listOf(
        "CREATE TABLE kg_nodes (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "canonical_key TEXT NOT NULL UNIQUE, " +
            "label TEXT NOT NULL, " +
            "node_type TEXT NOT NULL, " +
            "summary TEXT NOT NULL DEFAULT '', " +
            "strength REAL NOT NULL DEFAULT 1.0, " +
            "source_tag TEXT NOT NULL DEFAULT 'user', " +
            "created_at INTEGER NOT NULL, " +
            "updated_at INTEGER NOT NULL, " +
            "last_recalled_at INTEGER NOT NULL)",
        "CREATE INDEX idx_kg_nodes_type ON kg_nodes(node_type, strength DESC)",
        "CREATE TABLE kg_edges (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "from_node_id INTEGER NOT NULL, " +
            "to_node_id INTEGER NOT NULL, " +
            "relation TEXT NOT NULL, " +
            "weight REAL NOT NULL DEFAULT 1.0, " +
            "evidence_memory_id INTEGER, " +
            "created_at INTEGER NOT NULL, " +
            "updated_at INTEGER NOT NULL, " +
            "UNIQUE(from_node_id, to_node_id, relation))",
        "CREATE INDEX idx_kg_edges_from ON kg_edges(from_node_id, weight DESC)",
        "CREATE INDEX idx_kg_edges_to ON kg_edges(to_node_id, weight DESC)",
        "CREATE TABLE memory_vectors (" +
            "memory_id INTEGER PRIMARY KEY, " +
            "memory_tier TEXT NOT NULL DEFAULT 'SEMANTIC', " +
            "dim INTEGER NOT NULL, " +
            "vector_blob BLOB NOT NULL, " +
            "salience REAL NOT NULL DEFAULT 1.0, " +
            "recall_count INTEGER NOT NULL DEFAULT 0, " +
            "last_recalled_at INTEGER NOT NULL)",
        "CREATE TABLE user_profile (" +
            "profile_key TEXT PRIMARY KEY, " +
            "encrypted_value TEXT NOT NULL, " +
            "source_tag TEXT NOT NULL DEFAULT 'user', " +
            "updated_at INTEGER NOT NULL)",
        "CREATE TABLE topic_pool (" +
            "topic_key TEXT PRIMARY KEY, " +
            "label TEXT NOT NULL, " +
            "app_package TEXT NOT NULL, " +
            "mention_count INTEGER NOT NULL DEFAULT 1, " +
            "last_seen_at INTEGER NOT NULL)",
        "CREATE TABLE contact_pool (" +
            "contact_key TEXT PRIMARY KEY, " +
            "display_name TEXT NOT NULL, " +
            "app_package TEXT NOT NULL, " +
            "interaction_count INTEGER NOT NULL DEFAULT 1, " +
            "last_seen_at INTEGER NOT NULL)",
        "CREATE TABLE app_access_rules (" +
            "package_name TEXT PRIMARY KEY, " +
            "allow_read_context INTEGER NOT NULL DEFAULT 1, " +
            "allow_ui_control INTEGER NOT NULL DEFAULT 1, " +
            "allow_night_learning INTEGER NOT NULL DEFAULT 1, " +
            "updated_at INTEGER NOT NULL)",
        "CREATE TABLE evolution_runs (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "started_at INTEGER NOT NULL, " +
            "finished_at INTEGER NOT NULL, " +
            "trigger_mode TEXT NOT NULL, " +
            "compute_tier TEXT NOT NULL, " +
            "memories_merged INTEGER NOT NULL DEFAULT 0, " +
            "nodes_upserted INTEGER NOT NULL DEFAULT 0, " +
            "edges_upserted INTEGER NOT NULL DEFAULT 0, " +
            "nodes_decayed INTEGER NOT NULL DEFAULT 0, " +
            "lora_steps INTEGER NOT NULL DEFAULT 0, " +
            "initial_loss REAL, " +
            "final_loss REAL, " +
            "checkpoint_path TEXT, " +
            "eval_recall_score REAL NOT NULL DEFAULT 0.0, " +
            "max_temp_c REAL, " +
            "status TEXT NOT NULL, " +
            "summary_json TEXT NOT NULL DEFAULT '{}')",
        "CREATE INDEX idx_evolution_runs_started ON evolution_runs(started_at DESC)",
    )

    private val v8Seed: List<String> = listOf(
        "INSERT INTO notification_facts (key, posted_at, status, ready_at) SELECT key, posted_at, " +
            "CASE WHEN posted_at >= CAST(strftime('%s','now') AS INTEGER) * 1000 - 172800000 THEN 'pending' ELSE 'skipped' END, 0 " +
            "FROM notifications",
    )

    val create: List<String> = v2 + v3 + v4 + v5 + v6 + v7 + v8 + v9 + v10

    val compact: List<String> = listOf(
        "INSERT INTO messages_fts(messages_fts) VALUES('optimize')",
        "INSERT INTO memories_fts(memories_fts) VALUES('optimize')",
        "VACUUM",
    )

    private val steps: Map<Int, List<String>> = mapOf(
        2 to listOf("ALTER TABLE messages ADD COLUMN cards_json TEXT"),
        3 to v3,
        4 to v4,
        5 to v5,
        6 to v6,
        7 to v7,
        8 to v8 + v8Seed,
        9 to v9,
        10 to v10,
    )

    fun migrations(from: Int, to: Int): List<String> {
        require(from in 1..to && to <= VERSION) { "no migration from $from to $to" }
        return (from + 1..to).flatMap { steps[it] ?: error("missing migration to $it") }
    }
}
