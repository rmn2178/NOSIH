use std::collections::HashSet;
use std::fs;
use std::path::Path;

use crate::sqlite_ffi::SqliteConn;

/// Extracts SQL string statements from `private val <val_name>: List<String> = listOf(...)`
/// in `ChatDbSchema.kt`, faithfully mirroring `extract_kotlin_string_list` in `test_nosih_e2e.py`.
pub fn extract_kotlin_string_list(src: &str, val_name: &str) -> Result<Vec<String>, String> {
    let start_idx = find_val_listof_start(src, val_name)
        .ok_or_else(|| format!("Could not find {} in ChatDbSchema.kt", val_name))?;

    let bytes = src.as_bytes();
    let mut idx = start_idx;
    let mut depth = 1usize;
    let mut in_str = false;
    let mut esc = false;

    while idx < bytes.len() && depth > 0 {
        let ch = bytes[idx];
        if esc {
            esc = false;
        } else if ch == b'\\' && in_str {
            esc = true;
        } else if ch == b'"' {
            in_str = !in_str;
        } else if !in_str {
            if ch == b'(' {
                depth += 1;
            } else if ch == b')' {
                depth -= 1;
            }
        }
        idx += 1;
    }

    if depth != 0 {
        return Err(format!("Unclosed listOf(...) for {}", val_name));
    }

    let body = &src[start_idx..idx - 1];

    // Split top-level comma-separated items respecting quotes & nested parens
    let mut items: Vec<String> = Vec::new();
    let mut cur = String::new();
    let mut in_s = false;
    let mut escape = false;
    let mut paren_depth = 0usize;

    for ch in body.chars() {
        if escape {
            cur.push(ch);
            escape = false;
            continue;
        }
        if ch == '\\' && in_s {
            cur.push(ch);
            escape = true;
            continue;
        }
        if ch == '"' {
            in_s = !in_s;
            cur.push(ch);
            continue;
        }
        if !in_s {
            if ch == '(' {
                paren_depth += 1;
            } else if ch == ')' {
                paren_depth = paren_depth.saturating_sub(1);
            } else if ch == ',' && paren_depth == 0 {
                items.push(cur.trim().to_string());
                cur.clear();
                continue;
            }
        }
        cur.push(ch);
    }
    let tail = cur.trim();
    if !tail.is_empty() {
        items.push(tail.to_string());
    }

    // Concatenate string literals inside each item (handles `"part1" + "part2"`)
    let mut sql_list = Vec::new();
    for item in items {
        if item.is_empty() {
            continue;
        }
        let sql = extract_and_concat_quoted_parts(&item);
        if !sql.is_empty() {
            sql_list.push(sql);
        }
    }

    Ok(sql_list)
}

fn find_val_listof_start(src: &str, val_name: &str) -> Option<usize> {
    let bytes = src.as_bytes();
    let mut from = 0;
    while let Some(rel) = src[from..].find("private") {
        let mut i = from + rel + "private".len();
        if !skip_ws(bytes, &mut i) {
            from += rel + 1;
            continue;
        }
        if !consume_kw(bytes, &mut i, b"val") || !skip_ws(bytes, &mut i) {
            from += rel + 1;
            continue;
        }
        if !consume_kw(bytes, &mut i, val_name.as_bytes()) {
            from += rel + 1;
            continue;
        }
        skip_ws_opt(bytes, &mut i);
        if i >= bytes.len() || bytes[i] != b':' {
            from += rel + 1;
            continue;
        }
        i += 1;
        skip_ws_opt(bytes, &mut i);
        if !bytes[i..].starts_with(b"List<String>") {
            from += rel + 1;
            continue;
        }
        i += b"List<String>".len();
        skip_ws_opt(bytes, &mut i);
        if i >= bytes.len() || bytes[i] != b'=' {
            from += rel + 1;
            continue;
        }
        i += 1;
        skip_ws_opt(bytes, &mut i);
        if bytes[i..].starts_with(b"listOf(") {
            return Some(i + b"listOf(".len());
        }
        from += rel + 1;
    }
    None
}

fn skip_ws(bytes: &[u8], i: &mut usize) -> bool {
    let s = *i;
    while *i < bytes.len() && bytes[*i].is_ascii_whitespace() {
        *i += 1;
    }
    *i > s
}

fn skip_ws_opt(bytes: &[u8], i: &mut usize) {
    while *i < bytes.len() && bytes[*i].is_ascii_whitespace() {
        *i += 1;
    }
}

fn consume_kw(bytes: &[u8], i: &mut usize, kw: &[u8]) -> bool {
    if bytes[*i..].starts_with(kw) {
        let after = *i + kw.len();
        if after == bytes.len()
            || !(bytes[after].is_ascii_alphanumeric() || bytes[after] == b'_')
        {
            *i = after;
            return true;
        }
    }
    false
}

fn extract_and_concat_quoted_parts(item: &str) -> String {
    let mut out = String::new();
    let chars: Vec<char> = item.chars().collect();
    let mut i = 0;
    while i < chars.len() {
        if chars[i] == '"' {
            i += 1;
            while i < chars.len() {
                if chars[i] == '\\' && i + 1 < chars.len() {
                    if chars[i + 1] == '"' {
                        out.push('"');
                    } else {
                        out.push('\\');
                        out.push(chars[i + 1]);
                    }
                    i += 2;
                    continue;
                }
                if chars[i] == '"' {
                    i += 1;
                    break;
                }
                out.push(chars[i]);
                i += 1;
            }
        } else {
            i += 1;
        }
    }
    out
}

pub struct SchemaTestResult {
    pub conn_fresh: SqliteConn,
    pub total_tables: usize,
    pub fts_hits: usize,
}

/// Runs real SQLite3 `ChatDbSchema.kt` fresh v10 creation and sequential v2 -> v10 migration.
pub fn test_sqlite_schema_and_migrations(repo_root: &Path) -> Result<SchemaTestResult, String> {
    let schema_path = repo_root.join("app/src/main/java/com/nosih/chat/ChatDbSchema.kt");
    let src = fs::read_to_string(&schema_path)
        .map_err(|e| format!("Failed to read {}: {}", schema_path.display(), e))?;

    if !src.contains("const val VERSION = 10") {
        return Err("ChatDbSchema.VERSION must be 10".to_string());
    }

    let v2 = extract_kotlin_string_list(&src, "v2")?;
    let v3 = extract_kotlin_string_list(&src, "v3")?;
    let v4 = extract_kotlin_string_list(&src, "v4")?;
    let v5 = extract_kotlin_string_list(&src, "v5")?;
    let v6 = extract_kotlin_string_list(&src, "v6")?;
    let v7 = extract_kotlin_string_list(&src, "v7")?;
    let v8 = extract_kotlin_string_list(&src, "v8")?;
    let v8_seed = extract_kotlin_string_list(&src, "v8Seed")?;
    let v9 = extract_kotlin_string_list(&src, "v9")?;
    let v10 = extract_kotlin_string_list(&src, "v10")?;

    // Fresh v10 creation
    let conn_fresh = SqliteConn::open_in_memory()?;
    for step in &[&v2, &v3, &v4, &v5, &v6, &v7, &v8, &v9, &v10] {
        for stmt in *step {
            conn_fresh.exec(stmt)?;
        }
    }

    // Sequential v2 -> v10 migration with existing data
    let conn_mig = SqliteConn::open_in_memory()?;
    for stmt in &v2 {
        conn_mig.exec(stmt)?;
    }
    conn_mig.exec("INSERT INTO conversations(title, updated_at) VALUES('Welcome', 1000)")?;
    conn_mig.exec(
        "INSERT INTO messages(conversation_id, role, text, steps_json, created_at) \
         VALUES(1, 'user', 'Remember I prefer filter coffee', '[]', 1000)",
    )?;
    for step in &[&v3, &v4, &v5, &v6, &v7, &v8, &v8_seed, &v9, &v10] {
        for stmt in *step {
            conn_mig.exec(stmt)?;
        }
    }

    let mut tables = HashSet::new();
    {
        let mut st = conn_mig.prepare("SELECT name FROM sqlite_master WHERE type='table'")?;
        while st.step()? {
            tables.insert(st.column_text(0));
        }
    }

    let expected_nosih_tables = [
        "kg_nodes",
        "kg_edges",
        "memory_vectors",
        "user_profile",
        "topic_pool",
        "contact_pool",
        "app_access_rules",
        "evolution_runs",
        "memories",
        "memories_fts",
    ];
    let missing: Vec<&str> = expected_nosih_tables
        .iter()
        .copied()
        .filter(|t| !tables.contains(*t))
        .collect();
    if !missing.is_empty() {
        return Err(format!("Missing SQLite tables after migration: {:?}", missing));
    }

    let mut fts_hits = 0usize;
    {
        let mut st = conn_mig
            .prepare("SELECT docid FROM messages_fts WHERE messages_fts MATCH 'coffee'")?;
        while st.step()? {
            fts_hits += 1;
        }
    }
    if fts_hits != 1 {
        return Err(format!("Expected 1 FTS4 hit for 'coffee', got {}", fts_hits));
    }

    Ok(SchemaTestResult {
        conn_fresh,
        total_tables: tables.len(),
        fts_hits,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_extract_kotlin_list() {
        let sample = r#"
        object Demo {
            private val v2: List<String> = listOf(
                "CREATE TABLE a (id INT, " +
                    "name TEXT)",
                "CREATE INDEX idx_a ON a(id)",
            )
        }
        "#;
        let items = extract_kotlin_string_list(sample, "v2").unwrap();
        assert_eq!(items.len(), 2);
        assert_eq!(items[0], "CREATE TABLE a (id INT, name TEXT)");
        assert_eq!(items[1], "CREATE INDEX idx_a ON a(id)");
    }
}
