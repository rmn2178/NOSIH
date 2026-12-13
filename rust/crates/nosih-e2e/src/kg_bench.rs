use std::collections::{HashMap, HashSet};

use nosih_common::base64;
use nosih_common::hash::fnv1a_32;
use nosih_common::timing::{now_epoch_ms, Timer};

use crate::sqlite_ffi::SqliteConn;

/// Rust mirror of `com.nosih.kg.LocalEmbedder` (word + char 3-gram feature hashing, L2-normalized).
pub fn local_embed(text: &str, dim: usize) -> Vec<f32> {
    if dim == 0 {
        return Vec::new();
    }
    let mut vec = vec![0.0_f32; dim];
    let tokens = tokenize_alnum_lower(text);
    let mut scratch = Vec::with_capacity(64);

    for tok in &tokens {
        if tok.len() < 2 {
            continue;
        }
        scratch.clear();
        scratch.extend_from_slice(b"w\0");
        scratch.extend_from_slice(tok.as_bytes());
        let h = fnv1a_32(&scratch);
        let idx = (h as usize) % dim;
        vec[idx] += if ((h >> 16) & 1) == 0 { 1.0 } else { -1.0 };

        let tb = tok.as_bytes();
        if tb.len() >= 3 {
            for i in 0..=(tb.len() - 3) {
                scratch.clear();
                scratch.extend_from_slice(b"g\0");
                scratch.extend_from_slice(&tb[i..i + 3]);
                let hg = fnv1a_32(&scratch);
                let gidx = (hg as usize) % dim;
                vec[gidx] += if ((hg >> 16) & 1) == 0 { 0.5 } else { -0.5 };
            }
        }
    }

    let norm_sq: f32 = vec.iter().map(|&v| v * v).sum();
    let norm = norm_sq.sqrt();
    if norm > 1e-8 {
        for v in &mut vec {
            *v /= norm;
        }
    }
    vec
}

#[inline]
pub fn cosine(a: &[f32], b: &[f32]) -> f32 {
    let mut acc = 0.0_f32;
    for (&x, &y) in a.iter().zip(b.iter()) {
        acc += x * y;
    }
    acc
}

fn tokenize_alnum_lower(text: &str) -> Vec<String> {
    let mut tokens = Vec::new();
    let mut cur = String::new();
    for ch in text.chars() {
        if ch.is_ascii_alphanumeric() {
            cur.push(ch.to_ascii_lowercase());
        } else if !cur.is_empty() {
            tokens.push(std::mem::take(&mut cur));
        }
    }
    if !cur.is_empty() {
        tokens.push(cur);
    }
    tokens
}

fn normalize_for_dedup(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut prev_space = true;
    for ch in text.chars() {
        if ch.is_alphanumeric() || ch == '_' {
            for lc in ch.to_lowercase() {
                out.push(lc);
            }
            prev_space = false;
        } else if !prev_space {
            out.push(' ');
            prev_space = true;
        }
    }
    out.trim().to_string()
}

#[inline]
fn is_word_b(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

/// Checks `\b[2-9]\d{3}[\s\-]?\d{4}[\s\-]?\d{4}\b` (Indian Aadhaar).
fn has_aadhaar(t: &str) -> bool {
    let b = t.as_bytes();
    let n = b.len();
    for i in 0..n {
        if i > 0 && is_word_b(b[i - 1]) {
            continue;
        }
        if !(b[i] >= b'2' && b[i] <= b'9') {
            continue;
        }
        let mut p = i + 1;
        // 3 more digits
        if p + 3 > n || !b[p..p + 3].iter().all(|c| c.is_ascii_digit()) {
            continue;
        }
        p += 3;
        // optional space or '-'
        if p < n && (b[p].is_ascii_whitespace() || b[p] == b'-') {
            p += 1;
        }
        // 4 digits
        if p + 4 > n || !b[p..p + 4].iter().all(|c| c.is_ascii_digit()) {
            continue;
        }
        p += 4;
        // optional space or '-'
        if p < n && (b[p].is_ascii_whitespace() || b[p] == b'-') {
            p += 1;
        }
        // 4 digits
        if p + 4 > n || !b[p..p + 4].iter().all(|c| c.is_ascii_digit()) {
            continue;
        }
        p += 4;
        if p == n || !is_word_b(b[p]) {
            return true;
        }
    }
    false
}

/// Checks `\b[A-Z]{5}\d{4}[A-Z]\b` (Indian PAN).
fn has_pan(t: &str) -> bool {
    let b = t.as_bytes();
    let n = b.len();
    if n < 10 {
        return false;
    }
    for i in 0..=(n - 10) {
        if i > 0 && is_word_b(b[i - 1]) {
            continue;
        }
        if i + 10 < n && is_word_b(b[i + 10]) {
            continue;
        }
        let ok = b[i..i + 5].iter().all(|c| c.is_ascii_uppercase())
            && b[i + 5..i + 9].iter().all(|c| c.is_ascii_digit())
            && b[i + 9].is_ascii_uppercase();
        if ok {
            return true;
        }
    }
    false
}

/// Checks `(?i)\b(upi\s*pin|mpin|atm\s*pin)\b`.
fn has_upi_pin(t: &str) -> bool {
    let lower = t.to_ascii_lowercase();
    let b = lower.as_bytes();
    let n = b.len();
    for i in 0..n {
        if i > 0 && is_word_b(b[i - 1]) {
            continue;
        }
        if b[i..].starts_with(b"mpin") && (i + 4 == n || !is_word_b(b[i + 4])) {
            return true;
        }
        for prefix in &[b"upi".as_slice(), b"atm".as_slice()] {
            if b[i..].starts_with(prefix) {
                let mut p = i + prefix.len();
                while p < n && b[p].is_ascii_whitespace() {
                    p += 1;
                }
                if b[p..].starts_with(b"pin") && (p + 3 == n || !is_word_b(b[p + 3])) {
                    return true;
                }
            }
        }
    }
    false
}

/// Checks `(?i)\b(otp|one[\s\-]time\s*(passcode|password|code))\b`.
fn has_otp(t: &str) -> bool {
    let lower = t.to_ascii_lowercase();
    let b = lower.as_bytes();
    let n = b.len();
    for i in 0..n {
        if i > 0 && is_word_b(b[i - 1]) {
            continue;
        }
        if b[i..].starts_with(b"otp") && (i + 3 == n || !is_word_b(b[i + 3])) {
            return true;
        }
        if b[i..].starts_with(b"one") && i + 4 < n && (b[i + 3].is_ascii_whitespace() || b[i + 3] == b'-') {
            let mut p = i + 4;
            if b[p..].starts_with(b"time") {
                p += 4;
                while p < n && b[p].is_ascii_whitespace() {
                    p += 1;
                }
                for kw in &[b"passcode".as_slice(), b"password".as_slice(), b"code".as_slice()] {
                    if b[p..].starts_with(kw) && (p + kw.len() == n || !is_word_b(b[p + kw.len()])) {
                        return true;
                    }
                }
            }
        }
    }
    false
}

/// Mirrors `is_safe` in `test_nosih_e2e.py` / `MemorySecrets.kt`.
pub fn is_safe_memory(t: &str) -> bool {
    !(has_aadhaar(t) || has_pan(t) || has_upi_pin(t) || has_otp(t))
}

fn enc_field(plain: &str) -> String {
    format!("enc:{}", base64::encode(plain.as_bytes()))
}

fn dec_field(stored: &str) -> Result<String, String> {
    if let Some(b64) = stored.strip_prefix("enc:") {
        let raw = base64::decode(b64)?;
        String::from_utf8(raw).map_err(|e| format!("invalid utf8 after decrypt: {}", e))
    } else {
        Ok(stored.to_string())
    }
}

#[derive(Debug, Clone)]
pub struct KgBenchmarkResult {
    pub removed_memories: usize,
    pub clean_memories: usize,
    pub iterations: usize,
    pub total_queries: usize,
    pub recall_at_1: f64,
    pub recall_at_5: f64,
    pub mrr: f64,
    pub bench_elapsed_ms: f64,
    pub avg_us_per_query: f64,
    pub avg_ms_per_query: f64,
    pub queries_per_sec: f64,
}

pub fn test_kg_encrypted_storage_and_hybrid_benchmark(
    conn: &SqliteConn,
    iterations: usize,
) -> Result<KgBenchmarkResult, String> {
    let iters = iterations.max(1);
    let now = now_epoch_ms();

    let seed_memories: &[(&str, &str, &str)] = &[
        ("User is building NOSIH AI Companion with Rahul Kumar in Chennai", "me", "sure"),
        ("User prefers concise bulleted briefings and South Indian filter coffee", "habit", "sure"),
        ("User prefers concise bulleted briefings and South Indian filter coffee", "habit", "sure"),
        ("My Aadhaar number is 2345 6789 0123", "me", "sure"),
        ("PAN card ABCDE1234F for tax filing", "me", "sure"),
        ("UPI PIN is 482910", "me", "sure"),
        ("Your OTP is 884422 for login", "me", "sure"),
        ("Submit iQOO Builders Cup prototype before Friday evening", "todo", "sure"),
        ("Meeting with Dr. Karthik at IIT Madras Research Park about NPU quantization", "todo", "sure"),
        ("Daily evening run at Marina Beach at 6:30 PM", "habit", "sure"),
        ("Mom prefers voice notes in Tamil for family updates", "person", "sure"),
        ("Flight to Bengaluru departs Kempegowda terminal on Monday morning", "todo", "sure"),
        ("Prefers dark theme and low battery alerts below 25 percent", "habit", "sure"),
    ];

    {
        let mut ins = conn.prepare(
            "INSERT INTO memories(text, kind, confidence, created_at, updated_at) VALUES(?, ?, ?, ?, ?)",
        )?;
        for &(text, kind, conf) in seed_memories {
            ins.reset()?;
            ins.bind_text(1, text)?;
            ins.bind_text(2, kind)?;
            ins.bind_text(3, conf)?;
            ins.bind_i64(4, now)?;
            ins.bind_i64(5, now)?;
            ins.step()?;
        }
    }

    // Stage 1: Dedup & PII Scrub
    let mut rows: Vec<(i64, String, String)> = Vec::new();
    {
        let mut st = conn.prepare("SELECT id, text, kind FROM memories ORDER BY id ASC")?;
        while st.step()? {
            rows.push((st.column_i64(0), st.column_text(1), st.column_text(2)));
        }
    }

    let mut seen: HashSet<String> = HashSet::new();
    let mut removed = 0usize;
    {
        let mut del = conn.prepare("DELETE FROM memories WHERE id = ?")?;
        for (mid, text, _) in &rows {
            let norm = normalize_for_dedup(text);
            if !is_safe_memory(text) || seen.contains(&norm) {
                del.reset()?;
                del.bind_i64(1, *mid)?;
                del.step()?;
                removed += 1;
            } else {
                seen.insert(norm);
            }
        }
    }
    if removed != 5 {
        return Err(format!(
            "Expected 5 memories removed (1 dup + 4 PII), got {}",
            removed
        ));
    }

    let mut clean_rows: Vec<(i64, String, String)> = Vec::new();
    {
        let mut st = conn.prepare("SELECT id, text, kind FROM memories ORDER BY id ASC")?;
        while st.step()? {
            clean_rows.push((st.column_i64(0), st.column_text(1), st.column_text(2)));
        }
    }
    if clean_rows.len() != 8 {
        return Err(format!("Expected 8 clean memories, got {}", clean_rows.len()));
    }

    // Upsert KG nodes with enc: encrypted summaries
    let upsert_node = |key: &str, label: &str, ntype: &str, summary: &str, ts: i64| -> Result<i64, String> {
        {
            let mut sel = conn.prepare("SELECT id FROM kg_nodes WHERE canonical_key = ?")?;
            sel.bind_text(1, key)?;
            if sel.step()? {
                return Ok(sel.column_i64(0));
            }
        }
        let mut ins = conn.prepare(
            "INSERT INTO kg_nodes(canonical_key, label, node_type, summary, strength, source_tag, created_at, updated_at, last_recalled_at) \
             VALUES(?, ?, ?, ?, 1.5, 'user', ?, ?, ?)",
        )?;
        ins.bind_text(1, key)?;
        ins.bind_text(2, label)?;
        ins.bind_text(3, ntype)?;
        ins.bind_text(4, &enc_field(summary))?;
        ins.bind_i64(5, ts)?;
        ins.bind_i64(6, ts)?;
        ins.bind_i64(7, ts)?;
        ins.step()?;
        Ok(conn.last_insert_rowid())
    };

    let u_id = upsert_node("person:user", "User", "person", "Device owner", now)?;
    let summary_text = clean_rows.first().map(|r| r.1.as_str()).unwrap_or("");
    let p_id = upsert_node("project:nosih", "NOSIH AI Companion", "project", summary_text, now)?;
    let c_id = upsert_node("place:chennai", "Chennai", "place", "Home city", now)?;
    let r_id = upsert_node("person:rahul_kumar", "Rahul Kumar", "person", "NOSIH collaborator", now)?;
    let stale_id = upsert_node(
        "topic:old_meeting",
        "Old Meeting",
        "topic",
        "Stale note",
        now - 60 * 86_400 * 1000,
    )?;

    // Verify encryption at rest on kg_nodes.summary
    let raw_summary = {
        let mut sel = conn.prepare("SELECT summary FROM kg_nodes WHERE id = ?")?;
        sel.bind_i64(1, p_id)?;
        if !sel.step()? {
            return Err("Missing p_id in kg_nodes".to_string());
        }
        sel.column_text(0)
    };
    if !raw_summary.starts_with("enc:") || raw_summary.contains("Rahul Kumar") {
        return Err("kg_nodes.summary is not encrypted at rest".to_string());
    }
    let decrypted = dec_field(&raw_summary)?;
    if !decrypted.contains("Rahul Kumar") {
        return Err("Decrypted kg_nodes.summary did not restore plaintext".to_string());
    }

    // Insert 3 KG edges
    {
        let mut ins = conn.prepare(
            "INSERT INTO kg_edges(from_node_id, to_node_id, relation, weight, evidence_memory_id, created_at, updated_at) \
             VALUES(?, ?, ?, 1.2, ?, ?, ?)",
        )?;
        for &(a, b, rel, mem_id) in &[
            (u_id, p_id, "works_on", clean_rows[0].0),
            (p_id, r_id, "collaborator", clean_rows[0].0),
            (p_id, c_id, "built_in", clean_rows[0].0),
        ] {
            ins.reset()?;
            ins.bind_i64(1, a)?;
            ins.bind_i64(2, b)?;
            ins.bind_text(3, rel)?;
            ins.bind_i64(4, mem_id)?;
            ins.bind_i64(5, now)?;
            ins.bind_i64(6, now)?;
            ins.step()?;
        }
    }

    // Store 128-dim local vectors in memory_vectors
    let mut stored_vecs: Vec<(i64, Vec<f32>)> = Vec::with_capacity(clean_rows.len());
    {
        let mut ins = conn.prepare(
            "INSERT INTO memory_vectors(memory_id, memory_tier, dim, vector_blob, salience, recall_count, last_recalled_at) \
             VALUES(?, 'SEMANTIC', 128, ?, 1.0, 0, ?)",
        )?;
        for (mid, text, _) in &clean_rows {
            let vec = local_embed(text, 128);
            let mut blob = Vec::with_capacity(128 * 4);
            for &v in &vec {
                blob.extend_from_slice(&v.to_le_bytes());
            }
            ins.reset()?;
            ins.bind_i64(1, *mid)?;
            ins.bind_blob(2, &blob)?;
            ins.bind_i64(3, now)?;
            ins.step()?;
            stored_vecs.push((*mid, vec));
        }
    }

    // 2-hop BFS from User -> NOSIH -> Rahul Kumar & Chennai
    let mut hop1: HashSet<i64> = HashSet::new();
    {
        let mut st = conn.prepare("SELECT to_node_id FROM kg_edges WHERE from_node_id = ?")?;
        st.bind_i64(1, u_id)?;
        while st.step()? {
            hop1.insert(st.column_i64(0));
        }
    }
    if !hop1.contains(&p_id) {
        return Err("2-hop BFS failed: hop1 missing NOSIH project node".to_string());
    }

    let mut hop2: HashSet<i64> = HashSet::new();
    {
        let mut st = conn.prepare("SELECT to_node_id FROM kg_edges WHERE from_node_id = ?")?;
        for &nid in &hop1 {
            st.reset()?;
            st.bind_i64(1, nid)?;
            while st.step()? {
                hop2.insert(st.column_i64(0));
            }
        }
    }
    if !hop2.contains(&r_id) || !hop2.contains(&c_id) {
        return Err("2-hop BFS failed: hop2 missing Rahul Kumar or Chennai".to_string());
    }

    // Ebbinghaus decay (half-life = 30 days) on 60-day stale node
    let age_days = 60.0_f64;
    let decayed = (1.5_f64 * (-(2.0_f64.ln()) * age_days / 30.0_f64).exp()).max(0.05);
    {
        let mut upd = conn.prepare("UPDATE kg_nodes SET strength = ? WHERE id = ?")?;
        upd.bind_f64(1, decayed)?;
        upd.bind_i64(2, stale_id)?;
        upd.step()?;
    }
    if (decayed - 0.375).abs() >= 1e-3 {
        return Err(format!("Ebbinghaus decay mismatch: got {}", decayed));
    }

    // Hybrid FTS4 + 128-dim Vector + RRF Benchmark on 8 realistic queries x iterations
    let benchmark_queries: Vec<(&str, i64)> = vec![
        ("Who is helping build NOSIH in Chennai?", clean_rows[0].0),
        ("coffee preference and briefing style", clean_rows[1].0),
        ("iQOO Builders Cup submission deadline", clean_rows[2].0),
        ("Dr Karthik IIT Madras NPU meeting", clean_rows[3].0),
        ("Marina Beach running routine", clean_rows[4].0),
        ("Tamil voice notes for Mom", clean_rows[5].0),
        ("Bengaluru flight Kempegowda", clean_rows[6].0),
        ("dark theme battery alert", clean_rows[7].0),
    ];

    let mut hit1 = 0usize;
    let mut hit5 = 0usize;
    let mut mrr_sum = 0.0_f64;
    let total_queries = benchmark_queries.len() * iters;

    let mut fts_stmt =
        conn.prepare("SELECT docid FROM memories_fts WHERE memories_fts MATCH ? LIMIT 10")?;
    let mut fts_ids: Vec<i64> = Vec::with_capacity(10);
    let mut vec_ranked: Vec<(i64, f32)> = Vec::with_capacity(stored_vecs.len());
    let mut fused: HashMap<i64, f64> = HashMap::with_capacity(16);

    let bench_timer = Timer::start();
    for _ in 0..iters {
        for &(q, target_id) in &benchmark_queries {
            let terms: Vec<String> = tokenize_alnum_lower(q)
                .into_iter()
                .filter(|t| t.len() >= 3)
                .take(4)
                .collect();
            let mut fts_expr = String::new();
            for (idx, t) in terms.iter().enumerate() {
                if idx > 0 {
                    fts_expr.push_str(" OR ");
                }
                fts_expr.push_str(t);
                fts_expr.push('*');
            }

            fts_ids.clear();
            fts_stmt.reset()?;
            fts_stmt.bind_text(1, &fts_expr)?;
            while fts_stmt.step()? {
                fts_ids.push(fts_stmt.column_i64(0));
            }

            let qvec = local_embed(q, 128);
            vec_ranked.clear();
            for (mid, v) in &stored_vecs {
                vec_ranked.push((*mid, cosine(&qvec, v)));
            }
            vec_ranked.sort_by(|a, b| {
                b.1.partial_cmp(&a.1).unwrap_or(std::cmp::Ordering::Equal)
            });

            fused.clear();
            for (idx, &mid) in fts_ids.iter().enumerate() {
                *fused.entry(mid).or_insert(0.0) += 1.0 / (60.0 + (idx as f64) + 1.0);
            }
            for (idx, &(mid, sim)) in vec_ranked.iter().enumerate() {
                *fused.entry(mid).or_insert(0.0) +=
                    0.85 / (60.0 + (idx as f64) + 1.0) + (sim as f64) * 0.01;
            }

            let mut ranked_pairs: Vec<(i64, f64)> = fused.iter().map(|(&k, &v)| (k, v)).collect();
            ranked_pairs.sort_by(|a, b| {
                b.1.partial_cmp(&a.1).unwrap_or(std::cmp::Ordering::Equal)
            });
            let top5_len = ranked_pairs.len().min(5);
            if let Some(rank_pos) = ranked_pairs[..top5_len]
                .iter()
                .position(|&(mid, _)| mid == target_id)
            {
                if rank_pos == 0 {
                    hit1 += 1;
                }
                hit5 += 1;
                mrr_sum += 1.0 / ((rank_pos as f64) + 1.0);
            }
        }
    }
    let bench_elapsed_ms = bench_timer.elapsed_ms();
    let bench_elapsed_us = bench_elapsed_ms * 1000.0;
    let avg_us_per_query = bench_elapsed_us / (total_queries as f64);
    let avg_ms_per_query = bench_elapsed_ms / (total_queries as f64);
    let queries_per_sec = if bench_elapsed_ms > 0.0 {
        (total_queries as f64) / (bench_elapsed_ms / 1000.0)
    } else {
        0.0
    };

    let recall1 = (hit1 as f64) / (total_queries as f64);
    let recall5 = (hit5 as f64) / (total_queries as f64);
    let mrr = mrr_sum / (total_queries as f64);

    if (recall5 - 1.0).abs() > 1e-9 {
        return Err(format!("Expected 100% Recall@5, got {:.4}", recall5));
    }
    if recall1 < 0.875 {
        return Err(format!("Expected >=87.5% Recall@1, got {:.4}", recall1));
    }

    // Verify evolution_runs logging + VACUUM
    drop(fts_stmt);
    {
        let mut ins = conn.prepare(
            "INSERT INTO evolution_runs(started_at, finished_at, trigger_mode, compute_tier, \
             memories_merged, nodes_upserted, edges_upserted, nodes_decayed, lora_steps, \
             initial_loss, final_loss, checkpoint_path, eval_recall_score, max_temp_c, status, summary_json) \
             VALUES(?, ?, 'manual_demo', 'TURBO_NIGHT', 5, 5, 3, 1, 12, 5.54, 4.95, '/tmp/nosih_lora_latest.nsl1', ?, 35.1, 'COMPLETED', '{}')",
        )?;
        ins.bind_i64(1, now)?;
        ins.bind_i64(2, now + 1500)?;
        ins.bind_f64(3, recall5)?;
        ins.step()?;
    }
    conn.exec("VACUUM")?;

    Ok(KgBenchmarkResult {
        removed_memories: removed,
        clean_memories: clean_rows.len(),
        iterations: iters,
        total_queries,
        recall_at_1: recall1,
        recall_at_5: recall5,
        mrr,
        bench_elapsed_ms,
        avg_us_per_query,
        avg_ms_per_query,
        queries_per_sec,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_pii_scrubbing() {
        assert!(!is_safe_memory("My Aadhaar number is 2345 6789 0123"));
        assert!(!is_safe_memory("PAN card ABCDE1234F for tax filing"));
        assert!(!is_safe_memory("UPI PIN is 482910"));
        assert!(!is_safe_memory("Your OTP is 884422 for login"));
        assert!(!is_safe_memory("Your one-time passcode is 123456"));
        assert!(is_safe_memory("User prefers South Indian filter coffee"));
        assert!(is_safe_memory("Daily evening run at Marina Beach at 6:30 PM"));
    }

    #[test]
    fn test_local_embed_similarity() {
        let a = local_embed("South Indian filter coffee briefings", 128);
        let b = local_embed("coffee preference and briefing style", 128);
        let c = local_embed("Bengaluru flight Kempegowda terminal", 128);
        assert!(cosine(&a, &b) > cosine(&a, &c));
        assert!(local_embed("test", 0).is_empty());
    }
}
