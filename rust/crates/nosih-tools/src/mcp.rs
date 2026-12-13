//! Rust port of `tools/mcp/build_catalog.py --check`, `tools/mcp/check_catalog.py`,
//! and model catalog verification (`tools/models/refresh-catalog.py`).

use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::time::Instant;

use crate::json::{self, JsonObjectBuilder, JsonValue};

pub const FORMAT_VERSION: i64 = 1;
pub const LOCALES: [&str; 13] = [
    "en", "zh", "zh-Hant", "ar", "fa", "ja", "ko", "es", "pt", "ru", "id", "tr", "vi",
];
pub const RESERVED_HEADERS: [&str; 7] = [
    "authorization",
    "accept",
    "content-type",
    "content-length",
    "host",
    "mcp-session-id",
    "mcp-protocol-version",
];
pub const STDIO_UNPROBED: &str = "stdio runs locally";

#[derive(Debug, Clone)]
pub struct InvalidPreset {
    pub id: Option<String>,
    pub reason: String,
}

#[derive(Debug, Clone)]
pub struct McpCheckReport {
    pub ok: bool,
    pub format_version: i64,
    pub total_presets: usize,
    pub valid_presets: usize,
    pub stdio_presets: usize,
    pub remote_presets: usize,
    pub invalid_presets: Vec<InvalidPreset>,
    pub generator_ids_matched: Option<bool>,
    pub generator_issues: Vec<String>,
    pub logos_total: usize,
    pub logos_issues: Vec<String>,
    pub models_providers: usize,
    pub models_total: usize,
    pub models_issues: Vec<String>,
    pub error: Option<String>,
    pub elapsed_ms: u128,
}

impl McpCheckReport {
    pub fn to_json(&self) -> JsonValue {
        let invalid_json: Vec<JsonValue> = self
            .invalid_presets
            .iter()
            .map(|inv| {
                JsonObjectBuilder::new()
                    .opt_str_field("id", inv.id.clone())
                    .str_field("status", "invalid")
                    .str_field("reason", &inv.reason)
                    .build()
            })
            .collect();

        let gen_issues: Vec<JsonValue> = self
            .generator_issues
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();
        let logo_issues: Vec<JsonValue> = self
            .logos_issues
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();
        let model_issues: Vec<JsonValue> = self
            .models_issues
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();

        let mut b = JsonObjectBuilder::new()
            .bool_field("ok", self.ok)
            .int_field("formatVersion", self.format_version)
            .int_field("total", self.total_presets as i64)
            .int_field("valid", self.valid_presets as i64)
            .int_field("stdio", self.stdio_presets as i64)
            .int_field("remote", self.remote_presets as i64)
            .field("invalid", JsonValue::Array(invalid_json))
            .opt_bool_field("generatorParity", self.generator_ids_matched)
            .field("generatorIssues", JsonValue::Array(gen_issues))
            .int_field("logosTotal", self.logos_total as i64)
            .field("logosIssues", JsonValue::Array(logo_issues))
            .int_field("modelsProviders", self.models_providers as i64)
            .int_field("modelsTotal", self.models_total as i64)
            .field("modelsIssues", JsonValue::Array(model_issues))
            .int_field("elapsedMs", self.elapsed_ms as i64);

        if let Some(ref err) = self.error {
            b = b.str_field("error", err);
        }
        b.build()
    }
}

pub fn is_https_url(value: &str) -> bool {
    let rest = match value.strip_prefix("https://") {
        Some(r) => r,
        None => return false,
    };
    if rest.is_empty() || rest.bytes().any(|b| b <= 0x20 || b == 0x7f) {
        return false;
    }
    let authority = rest.split(&['/', '?', '#'][..]).next().unwrap_or("");
    let host_port = authority.rsplit('@').next().unwrap_or(authority);
    let host = if host_port.starts_with('[') {
        match host_port.find(']') {
            Some(end) => &host_port[1..end],
            None => return false,
        }
    } else {
        host_port.split(':').next().unwrap_or("")
    };
    !host.is_empty()
}

pub fn is_valid_id(s: &str) -> bool {
    let mut bytes = s.bytes();
    match bytes.next() {
        Some(b) if b.is_ascii_lowercase() || b.is_ascii_digit() => {}
        _ => return false,
    }
    bytes.all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'.' || b == b'-')
}

pub fn is_valid_field_id(s: &str) -> bool {
    let mut bytes = s.bytes();
    match bytes.next() {
        Some(b) if b.is_ascii_alphabetic() => {}
        _ => return false,
    }
    bytes.all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

pub fn is_valid_env_name(s: &str) -> bool {
    let mut bytes = s.bytes();
    match bytes.next() {
        Some(b) if b.is_ascii_alphabetic() || b == b'_' => {}
        _ => return false,
    }
    bytes.all(|b| b.is_ascii_alphanumeric() || b == b'_')
}

pub fn is_valid_header_name(s: &str) -> bool {
    if s.is_empty() {
        return false;
    }
    s.bytes().all(|b| {
        b.is_ascii_alphanumeric()
            || matches!(
                b,
                b'!' | b'#'
                    | b'$'
                    | b'%'
                    | b'&'
                    | b'\''
                    | b'*'
                    | b'+'
                    | b'.'
                    | b'^'
                    | b'_'
                    | b'`'
                    | b'|'
                    | b'~'
                    | b'-'
            )
    })
}

pub fn is_pinned_version(s: &str) -> bool {
    let mut bytes = s.bytes();
    match bytes.next() {
        Some(b) if b.is_ascii_digit() => {}
        _ => return false,
    }
    bytes.all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'+' || b == b'-')
}

/// Extract all `{{FieldId}}` references matching `\{\{([A-Za-z][A-Za-z0-9_-]*)\}\}`.
pub fn extract_template_refs(s: &str) -> Vec<String> {
    let mut refs = Vec::new();
    let bytes = s.as_bytes();
    let mut i = 0;
    while i + 4 < bytes.len() {
        if bytes[i] == b'{' && bytes[i + 1] == b'{' {
            if let Some(rel_end) = s[i + 2..].find("}}") {
                let candidate = &s[i + 2..i + 2 + rel_end];
                if is_valid_field_id(candidate) {
                    refs.push(candidate.to_string());
                    i = i + 2 + rel_end + 2;
                    continue;
                }
            }
        }
        i += 1;
    }
    refs
}

/// Mirrors `tools/mcp/check_catalog.py`'s `classify_probe`.
pub fn classify_probe(kind: &str, auth: Option<&str>) -> &'static str {
    match kind {
        "mcp_ok" => "verified",
        "oauth_ok" => "auth_required",
        "oauth_no_registration" => {
            if auth == Some("fields") {
                "auth_required"
            } else {
                "unsupported"
            }
        }
        "not_mcp" | "oauth_unusable" | "templated" => "unsupported",
        "network_error" | "http_error" | "timeout" => "unreachable",
        _ => "unsupported",
    }
}

/// Validate a single MCP preset JSON object. Returns `None` when valid, or `Some(reason)`.
pub fn validate_preset(preset: &JsonValue) -> Option<String> {
    let pid = preset.get_str("id").unwrap_or("");
    if !is_valid_id(pid) {
        return Some("invalid id".to_string());
    }
    let name = preset.get_str("name").unwrap_or("");
    let category = preset.get_str("category").unwrap_or("");
    if name.trim().is_empty() || category.trim().is_empty() {
        return Some("blank name/category".to_string());
    }

    let summary = match preset.get_object("summary") {
        Some(entries) if !entries.is_empty() => entries,
        _ => return Some("missing summary".to_string()),
    };
    for (_, val) in summary {
        match val.as_str() {
            Some(s) if !s.trim().is_empty() => {}
            _ => return Some("missing summary".to_string()),
        }
    }

    let transport = preset.get_str("transport").unwrap_or("");
    if transport != "streamable-http" && transport != "http-sse" && transport != "stdio" {
        return Some(format!("unsupported transport '{}'", transport));
    }

    let auth = preset.get_str("auth").unwrap_or("");
    if auth != "none" && auth != "oauth" && auth != "fields" {
        return Some(format!("unsupported auth '{}'", auth));
    }

    let official_source = preset.get_str("officialSource").unwrap_or("");
    if !is_https_url(official_source) {
        return Some("official source must be an https URL".to_string());
    }

    let is_stdio = transport == "stdio";
    let endpoint = preset.get_str("endpoint").unwrap_or("");
    let command_vals: Vec<&str> = match preset.get("command") {
        Some(JsonValue::Array(arr)) => {
            let mut v = Vec::with_capacity(arr.len());
            for item in arr {
                match item.as_str() {
                    Some(s) => v.push(s),
                    None => return Some("invalid stdio argv".to_string()),
                }
            }
            v
        }
        Some(JsonValue::Null) | None => Vec::new(),
        _ => return Some("invalid stdio argv".to_string()),
    };

    if is_stdio {
        if !endpoint.is_empty() || command_vals.is_empty() {
            return Some("stdio preset needs argv only".to_string());
        }
        for c in &command_vals {
            if c.trim().is_empty() || c.contains('\0') {
                return Some("invalid stdio argv".to_string());
            }
        }
    } else {
        if !endpoint.starts_with("https://") || !command_vals.is_empty() {
            return Some("remote preset needs an official https endpoint".to_string());
        }
        if let Some(pkg) = preset.get("packageSpec") {
            if !pkg.is_null() {
                return Some("remote preset cannot declare a stdio package".to_string());
            }
        }
    }

    if let Some(spec) = preset.get("packageSpec") {
        if !spec.is_null() {
            if !is_stdio {
                return Some("package declared for non-stdio preset".to_string());
            }
            let eco = spec.get_str("ecosystem").unwrap_or("");
            if eco != "npm" && eco != "pypi" {
                return Some("unsupported package ecosystem".to_string());
            }
            let pname = spec.get_str("name").unwrap_or("");
            let pver = spec.get_str("version").unwrap_or("");
            if pname.trim().is_empty() || !is_pinned_version(pver) {
                return Some("package version must be exact".to_string());
            }
            let psrc = spec.get_str("source").unwrap_or("");
            if !is_https_url(psrc) {
                return Some("package source must be an https URL".to_string());
            }
        }
    }

    let fields = match preset.get("fields") {
        Some(JsonValue::Array(arr)) => arr.as_slice(),
        Some(JsonValue::Null) | None => &[],
        _ => return Some("fields must be a list".to_string()),
    };

    let mut field_ids = BTreeSet::new();
    let mut fields_by_id: BTreeMap<&str, (&str, bool)> = BTreeMap::new();

    for f in fields {
        let fid = f.get_str("id").unwrap_or("");
        if !is_valid_field_id(fid) || !field_ids.insert(fid.to_string()) {
            return Some(format!("invalid or duplicate field id '{}'", fid));
        }
        let label = match f.get_object("label") {
            Some(entries) if !entries.is_empty() => entries,
            _ => return Some("field label missing".to_string()),
        };
        for (_, val) in label {
            match val.as_str() {
                Some(s) if !s.trim().is_empty() => {}
                _ => return Some("field label missing".to_string()),
            }
        }

        let target = f.get_str("target").unwrap_or("");
        if !matches!(target, "bearer" | "header" | "env" | "url" | "argv") {
            return Some(format!("unsupported field target '{}'", target));
        }
        let secret = f.get_bool("secret").unwrap_or(false);
        let required = f.get_bool("required").unwrap_or(false);
        if secret {
            if !matches!(target, "bearer" | "header" | "env") {
                return Some("secrets cannot enter url or argv".to_string());
            }
            if auth != "fields" {
                return Some("oauth/no-auth presets cannot require secret fields".to_string());
            }
        }
        let fname = f.get_str("name").unwrap_or("");
        match target {
            "bearer" => {
                if is_stdio || !secret || !fname.is_empty() {
                    return Some("invalid bearer target".to_string());
                }
            }
            "header" => {
                if is_stdio || !is_valid_header_name(fname) {
                    return Some("invalid header target".to_string());
                }
                let lower = fname.to_ascii_lowercase();
                if !secret && RESERVED_HEADERS.contains(&lower.as_str()) {
                    return Some("reserved header cannot be replaced".to_string());
                }
                if secret && lower == "authorization" {
                    return Some("use bearer for Authorization".to_string());
                }
            }
            "env" => {
                if !is_stdio || !is_valid_env_name(fname) {
                    return Some("invalid environment target".to_string());
                }
            }
            "url" => {
                if is_stdio || secret || !fname.is_empty() {
                    return Some("invalid url field".to_string());
                }
            }
            "argv" => {
                if !is_stdio || secret || !fname.is_empty() {
                    return Some("invalid argv field".to_string());
                }
            }
            _ => {}
        }

        fields_by_id.insert(fid, (target, required));
    }

    let endpoint_refs = extract_template_refs(endpoint);
    for r in &endpoint_refs {
        match fields_by_id.get(r.as_str()) {
            Some(&("url", true)) => {}
            _ => return Some(format!("url template uses the wrong field '{}'", r)),
        }
    }

    let mut argv_refs = Vec::new();
    for c in &command_vals {
        for r in extract_template_refs(c) {
            match fields_by_id.get(r.as_str()) {
                Some(&("argv", true)) => {}
                _ => return Some(format!("argv template uses the wrong field '{}'", r)),
            }
            argv_refs.push(r);
        }
    }

    for (fid, &(target, _)) in &fields_by_id {
        if target == "url" && !endpoint_refs.iter().any(|r| r == fid) {
            return Some(format!("url field '{}' is not referenced", fid));
        }
        if target == "argv" && !argv_refs.iter().any(|r| r == fid) {
            return Some(format!("argv field '{}' is not referenced", fid));
        }
    }

    if let Some(headers) = preset.get_object("headers") {
        for (hname, hval) in headers {
            let lower = hname.to_ascii_lowercase();
            if !is_valid_header_name(hname) || RESERVED_HEADERS.contains(&lower.as_str()) {
                return Some("invalid fixed header".to_string());
            }
            let s = hval.as_str().unwrap_or("");
            if s.trim().is_empty() || s.contains('\r') || s.contains('\n') || s.contains("{{") {
                return Some("fixed headers must be non-secret literals".to_string());
            }
        }
    }

    None
}

/// Extract ordered preset IDs declared in `tools/mcp/build_catalog.py` (`stdio("id", ...)` and `remote("id", ...)`).
fn extract_generator_preset_ids(script: &str) -> Vec<String> {
    let mut ids = Vec::new();
    let mut in_services = false;
    for line in script.lines() {
        let trimmed = line.trim();
        if trimmed.starts_with("SERVICES = [") {
            in_services = true;
            continue;
        }
        if in_services && trimmed == "]" {
            break;
        }
        if !in_services || trimmed.starts_with('#') {
            continue;
        }
        let rest = if let Some(r) = trimmed.strip_prefix("stdio(\"") {
            Some(r)
        } else {
            trimmed.strip_prefix("remote(\"")
        };
        if let Some(r) = rest {
            if let Some(end) = r.find('"') {
                ids.push(r[..end].to_string());
            }
        }
    }
    ids
}

fn check_logos_file(path: &Path, valid_preset_ids: &BTreeSet<String>) -> (usize, Vec<String>) {
    let mut issues = Vec::new();
    if !path.is_file() {
        return (0, issues);
    }
    let text = match fs::read_to_string(path) {
        Ok(t) => t,
        Err(e) => {
            issues.push(format!("{}: cannot read: {}", path.display(), e));
            return (0, issues);
        }
    };
    let val = match json::parse(&text) {
        Ok(v) => v,
        Err(e) => {
            issues.push(format!("{}: {}", path.display(), e));
            return (0, issues);
        }
    };
    if val.get_i64("formatVersion").unwrap_or(0) < 1 {
        issues.push(format!("{}: missing or invalid formatVersion", path.display()));
    }
    let logos = match val.get_object("logos") {
        Some(entries) => entries,
        None => {
            issues.push(format!("{}: missing 'logos' object", path.display()));
            return (0, issues);
        }
    };
    for (id, entry) in logos {
        if !valid_preset_ids.contains(id) {
            issues.push(format!("mcp-logos.json: orphan logo id '{}' not in catalog.json", id));
        }
        match entry.get_array("paths") {
            Some(paths) if !paths.is_empty() => {
                if paths
                    .iter()
                    .any(|p| p.as_str().map(|s| s.trim().is_empty()).unwrap_or(true))
                {
                    issues.push(format!("mcp-logos.json: logo '{}' has blank SVG path", id));
                }
            }
            _ => issues.push(format!("mcp-logos.json: logo '{}' missing non-empty paths", id)),
        }
    }
    (logos.len(), issues)
}

fn check_models_catalog(path: &Path) -> (usize, usize, Vec<String>) {
    let mut issues = Vec::new();
    if !path.is_file() {
        return (0, 0, issues);
    }
    let text = match fs::read_to_string(path) {
        Ok(t) => t,
        Err(e) => {
            issues.push(format!("{}: cannot read: {}", path.display(), e));
            return (0, 0, issues);
        }
    };
    let val = match json::parse(&text) {
        Ok(v) => v,
        Err(e) => {
            issues.push(format!("{}: {}", path.display(), e));
            return (0, 0, issues);
        }
    };
    if val
        .get_str("source")
        .map(|s| s.trim().is_empty())
        .unwrap_or(true)
    {
        issues.push("models/catalog.json: missing 'source' string".to_string());
    }
    let providers = match val.get_object("providers") {
        Some(p) => p,
        None => {
            issues.push("models/catalog.json: missing 'providers' object".to_string());
            return (0, 0, issues);
        }
    };
    let mut total_models = 0usize;
    for (url, models_val) in providers {
        if !url.starts_with("https://") {
            issues.push(format!(
                "models/catalog.json: provider '{}' must be an https URL",
                url
            ));
        }
        let models = match models_val.as_object() {
            Some(m) if !m.is_empty() => m,
            _ => {
                issues.push(format!(
                    "models/catalog.json: provider '{}' has empty/invalid models object",
                    url
                ));
                continue;
            }
        };
        for (mid, facts) in models {
            total_models += 1;
            if mid != &mid.to_ascii_lowercase() {
                issues.push(format!(
                    "models/catalog.json: model '{}' under '{}' is not lowercase",
                    mid, url
                ));
            }
            let obj = match facts.as_object() {
                Some(o) if !o.is_empty() => o,
                _ => {
                    issues.push(format!(
                        "models/catalog.json: model '{}' has empty facts",
                        mid
                    ));
                    continue;
                }
            };
            for (k, v) in obj {
                match k.as_str() {
                    "c" | "o" => {
                        if v.as_i64().map(|n| n <= 0).unwrap_or(true) {
                            issues.push(format!(
                                "models/catalog.json: model '{}' has non-positive '{}'",
                                mid, k
                            ));
                        }
                    }
                    "v" | "t" | "r" => {
                        if v.as_bool().is_none() {
                            issues.push(format!(
                                "models/catalog.json: model '{}' has non-bool '{}'",
                                mid, k
                            ));
                        }
                    }
                    other => {
                        issues.push(format!(
                            "models/catalog.json: model '{}' has unexpected fact key '{}'",
                            mid, other
                        ));
                    }
                }
            }
        }
    }
    (providers.len(), total_models, issues)
}

/// Validate an MCP catalog JSON string directly (mirrors `check_catalog.py`'s `validate_catalog`).
pub fn validate_catalog_text(text: &str) -> McpCheckReport {
    let start = Instant::now();
    let catalog = match json::parse(text) {
        Ok(v) => v,
        Err(e) => {
            return McpCheckReport {
                ok: false,
                format_version: 0,
                total_presets: 0,
                valid_presets: 0,
                stdio_presets: 0,
                remote_presets: 0,
                invalid_presets: Vec::new(),
                generator_ids_matched: None,
                generator_issues: Vec::new(),
                logos_total: 0,
                logos_issues: Vec::new(),
                models_providers: 0,
                models_total: 0,
                models_issues: Vec::new(),
                error: Some(format!("invalid JSON: {}", e)),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };
    validate_catalog_value(&catalog, start)
}

fn validate_catalog_value(catalog: &JsonValue, start: Instant) -> McpCheckReport {
    if catalog.as_object().is_none() {
        return McpCheckReport {
            ok: false,
            format_version: 0,
            total_presets: 0,
            valid_presets: 0,
            stdio_presets: 0,
            remote_presets: 0,
            invalid_presets: Vec::new(),
            generator_ids_matched: None,
            generator_issues: Vec::new(),
            logos_total: 0,
            logos_issues: Vec::new(),
            models_providers: 0,
            models_total: 0,
            models_issues: Vec::new(),
            error: Some("not a JSON object".to_string()),
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let fv = catalog.get_i64("formatVersion").unwrap_or(-1);
    if fv != FORMAT_VERSION {
        return McpCheckReport {
            ok: false,
            format_version: fv,
            total_presets: 0,
            valid_presets: 0,
            stdio_presets: 0,
            remote_presets: 0,
            invalid_presets: Vec::new(),
            generator_ids_matched: None,
            generator_issues: Vec::new(),
            logos_total: 0,
            logos_issues: Vec::new(),
            models_providers: 0,
            models_total: 0,
            models_issues: Vec::new(),
            error: Some(format!("unsupported formatVersion {}", fv)),
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let presets = match catalog.get_array("presets") {
        Some(arr) => arr,
        None => {
            return McpCheckReport {
                ok: false,
                format_version: fv,
                total_presets: 0,
                valid_presets: 0,
                stdio_presets: 0,
                remote_presets: 0,
                invalid_presets: Vec::new(),
                generator_ids_matched: None,
                generator_issues: Vec::new(),
                logos_total: 0,
                logos_issues: Vec::new(),
                models_providers: 0,
                models_total: 0,
                models_issues: Vec::new(),
                error: Some("presets is not a list".to_string()),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };

    let mut seen: BTreeSet<String> = BTreeSet::new();
    let mut invalid = Vec::new();
    let mut valid = 0usize;
    let mut stdio_count = 0usize;
    let mut remote_count = 0usize;

    for p in presets {
        if p.as_object().is_none() {
            invalid.push(InvalidPreset {
                id: None,
                reason: "not an object".to_string(),
            });
            continue;
        }
        let pid = p.get_str("id").map(|s| s.to_string());
        if let Some(ref id) = pid {
            if !seen.insert(id.clone()) {
                invalid.push(InvalidPreset {
                    id: Some(id.clone()),
                    reason: "duplicate id".to_string(),
                });
                continue;
            }
        }
        match validate_preset(p) {
            Some(reason) => {
                invalid.push(InvalidPreset { id: pid, reason });
            }
            None => {
                // Check locale completeness on summary and field labels.
                let mut missing_summary = Vec::new();
                if let Some(sum) = p.get("summary") {
                    for loc in &LOCALES {
                        if sum.get(loc).is_none() {
                            missing_summary.push(*loc);
                        }
                    }
                }
                let mut missing_field_labels = Vec::new();
                if let Some(fields) = p.get_array("fields") {
                    for f in fields {
                        if let Some(lbl) = f.get("label") {
                            for loc in &LOCALES {
                                if lbl.get(loc).is_none() {
                                    missing_field_labels.push(*loc);
                                }
                            }
                        }
                    }
                }
                if !missing_summary.is_empty() || !missing_field_labels.is_empty() {
                    invalid.push(InvalidPreset {
                        id: pid,
                        reason: format!(
                            "missing locales summary={:?} fieldLabels={:?}",
                            missing_summary, missing_field_labels
                        ),
                    });
                } else {
                    valid += 1;
                    if p.get_str("transport") == Some("stdio") {
                        stdio_count += 1;
                    } else {
                        remote_count += 1;
                    }
                }
            }
        }
    }

    McpCheckReport {
        ok: invalid.is_empty(),
        format_version: fv,
        total_presets: presets.len(),
        valid_presets: valid,
        stdio_presets: stdio_count,
        remote_presets: remote_count,
        invalid_presets: invalid,
        generator_ids_matched: None,
        generator_issues: Vec::new(),
        logos_total: 0,
        logos_issues: Vec::new(),
        models_providers: 0,
        models_total: 0,
        models_issues: Vec::new(),
        error: None,
        elapsed_ms: start.elapsed().as_millis(),
    }
}

/// Run full `mcp-check` against a NOSIH repository or an explicit catalog path.
pub fn run_check(repo: &Path, explicit_catalog: Option<&Path>) -> McpCheckReport {
    let start = Instant::now();
    let catalog_path: PathBuf = match explicit_catalog {
        Some(p) => p.to_path_buf(),
        None => repo
            .join("nosih-engine")
            .join("src")
            .join("main")
            .join("assets")
            .join("mcp")
            .join("catalog.json"),
    };

    let text = match fs::read_to_string(&catalog_path) {
        Ok(t) => t,
        Err(e) => {
            return McpCheckReport {
                ok: false,
                format_version: 0,
                total_presets: 0,
                valid_presets: 0,
                stdio_presets: 0,
                remote_presets: 0,
                invalid_presets: Vec::new(),
                generator_ids_matched: None,
                generator_issues: Vec::new(),
                logos_total: 0,
                logos_issues: Vec::new(),
                models_providers: 0,
                models_total: 0,
                models_issues: Vec::new(),
                error: Some(format!(
                    "cannot read {}: {}",
                    catalog_path.display(),
                    e
                )),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };

    let catalog = match json::parse(&text) {
        Ok(v) => v,
        Err(e) => {
            return McpCheckReport {
                ok: false,
                format_version: 0,
                total_presets: 0,
                valid_presets: 0,
                stdio_presets: 0,
                remote_presets: 0,
                invalid_presets: Vec::new(),
                generator_ids_matched: None,
                generator_issues: Vec::new(),
                logos_total: 0,
                logos_issues: Vec::new(),
                models_providers: 0,
                models_total: 0,
                models_issues: Vec::new(),
                error: Some(format!("invalid JSON: {}", e)),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };

    let mut report = validate_catalog_value(&catalog, start);

    // Collect catalog preset IDs in declared order.
    let catalog_ids: Vec<String> = catalog
        .get_array("presets")
        .map(|arr| {
            arr.iter()
                .filter_map(|p| p.get_str("id").map(|s| s.to_string()))
                .collect()
        })
        .unwrap_or_default();
    let catalog_id_set: BTreeSet<String> = catalog_ids.iter().cloned().collect();

    if explicit_catalog.is_none() {
        // Cross-check preset IDs & ordering against tools/mcp/build_catalog.py
        let gen_path = repo.join("tools").join("mcp").join("build_catalog.py");
        if gen_path.is_file() {
            if let Ok(gen_src) = fs::read_to_string(&gen_path) {
                let gen_ids = extract_generator_preset_ids(&gen_src);
                if gen_ids == catalog_ids {
                    report.generator_ids_matched = Some(true);
                } else {
                    report.generator_ids_matched = Some(false);
                    let gen_set: BTreeSet<String> = gen_ids.iter().cloned().collect();
                    for id in gen_set.difference(&catalog_id_set) {
                        report.generator_issues.push(format!(
                            "preset '{}' declared in build_catalog.py missing from catalog.json",
                            id
                        ));
                    }
                    for id in catalog_id_set.difference(&gen_set) {
                        report.generator_issues.push(format!(
                            "preset '{}' in catalog.json missing from build_catalog.py",
                            id
                        ));
                    }
                    if report.generator_issues.is_empty() {
                        report.generator_issues.push(
                            "preset ordering differs between build_catalog.py and catalog.json"
                                .to_string(),
                        );
                    }
                }
            }
        }

        // Validate companion mcp-logos.json
        let logos_path = repo
            .join("nosih-engine")
            .join("src")
            .join("main")
            .join("assets")
            .join("mcp")
            .join("mcp-logos.json");
        let (logos_total, logos_issues) = check_logos_file(&logos_path, &catalog_id_set);
        report.logos_total = logos_total;
        report.logos_issues = logos_issues;

        // Validate nosih-core/src/main/resources/models/catalog.json
        let models_path = repo
            .join("nosih-core")
            .join("src")
            .join("main")
            .join("resources")
            .join("models")
            .join("catalog.json");
        let (providers, models, models_issues) = check_models_catalog(&models_path);
        report.models_providers = providers;
        report.models_total = models;
        report.models_issues = models_issues;
    }

    report.ok = report.error.is_none()
        && report.invalid_presets.is_empty()
        && report.generator_issues.is_empty()
        && report.logos_issues.is_empty()
        && report.models_issues.is_empty();
    report.elapsed_ms = start.elapsed().as_millis();
    report
}

#[cfg(test)]
mod tests {
    use super::*;

    fn full_locales_json(val: &str) -> String {
        let mut parts = Vec::new();
        for loc in &LOCALES {
            parts.push(format!("\"{}\": \"{}\"", loc, val));
        }
        format!("{{{}}}", parts.join(", "))
    }

    #[test]
    fn validates_good_remote_and_stdio_presets() {
        let sum = full_locales_json("Test summary");
        let lbl = full_locales_json("API Key");
        let raw = format!(
            r#"{{
  "formatVersion": 1,
  "presets": [
    {{
      "id": "demo-remote",
      "name": "Demo Remote",
      "summary": {},
      "category": "search",
      "transport": "streamable-http",
      "auth": "fields",
      "officialSource": "https://example.com/docs",
      "endpoint": "https://mcp.example.com/mcp",
      "fields": [
        {{"id": "api_key", "label": {}, "secret": true, "required": true, "target": "bearer", "name": ""}}
      ]
    }},
    {{
      "id": "demo-stdio",
      "name": "Demo Stdio",
      "summary": {},
      "category": "files",
      "transport": "stdio",
      "auth": "none",
      "officialSource": "https://www.npmjs.com/package/demo",
      "command": ["mcp-demo", "/workspace"],
      "packageSpec": {{"ecosystem": "npm", "name": "demo", "version": "1.2.3", "source": "https://www.npmjs.com/package/demo"}}
    }}
  ]
}}"#,
            sum, lbl, sum
        );
        let report = validate_catalog_text(&raw);
        assert!(report.ok, "unexpected invalid: {:?}", report.invalid_presets);
        assert_eq!(report.total_presets, 2);
        assert_eq!(report.valid_presets, 2);
        assert_eq!(report.stdio_presets, 1);
        assert_eq!(report.remote_presets, 1);
    }

    #[test]
    fn rejects_secret_in_url_and_duplicate_id() {
        let sum = full_locales_json("Summary");
        let lbl = full_locales_json("Key");
        let raw = format!(
            r#"{{
  "formatVersion": 1,
  "presets": [
    {{
      "id": "bad-one",
      "name": "Bad",
      "summary": {},
      "category": "web",
      "transport": "streamable-http",
      "auth": "fields",
      "officialSource": "https://example.com",
      "endpoint": "https://example.com/{{{{key}}}}",
      "fields": [
        {{"id": "key", "label": {}, "secret": true, "required": true, "target": "url", "name": ""}}
      ]
    }},
    {{
      "id": "bad-one",
      "name": "Dup",
      "summary": {},
      "category": "web",
      "transport": "streamable-http",
      "auth": "none",
      "officialSource": "https://example.com",
      "endpoint": "https://example.com/mcp"
    }}
  ]
}}"#,
            sum, lbl, sum
        );
        let report = validate_catalog_text(&raw);
        assert!(!report.ok);
        assert_eq!(report.invalid_presets.len(), 2);
        assert!(report.invalid_presets[0].reason.contains("secrets cannot enter url"));
        assert_eq!(report.invalid_presets[1].reason, "duplicate id");
    }

    #[test]
    fn probe_classification_matches_python() {
        assert_eq!(classify_probe("mcp_ok", None), "verified");
        assert_eq!(classify_probe("oauth_ok", Some("oauth")), "auth_required");
        assert_eq!(
            classify_probe("oauth_no_registration", Some("fields")),
            "auth_required"
        );
        assert_eq!(
            classify_probe("oauth_no_registration", Some("oauth")),
            "unsupported"
        );
        assert_eq!(classify_probe("timeout", None), "unreachable");
    }
}
