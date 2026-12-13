//! Fast Rust companion CLI port covering core diagnostics, notification formatting &
//! notification diagnostics, and device bridge health checks (`mika_cli.py` + `mika_notifications.py`).

use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::io::{Read, Write};
use std::net::{SocketAddr, TcpStream, ToSocketAddrs};
use std::process::{Command, Stdio};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use crate::json::{self, JsonObjectBuilder, JsonValue};
use crate::logs::is_valid_android_package;

pub const CLI_VERSION: &str = "0.1.0";
pub const API_PATH: &str = "/api/v1";
pub const DEFAULT_PACKAGE: &str = "com.nosih.ai";
pub const MAX_RESPONSE_BYTES: usize = 4 * 1024 * 1024;
pub const MAX_TITLE_CHARS: usize = 120;
pub const MAX_BODY_CHARS: usize = 1000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AdbDevice {
    pub serial: String,
    pub state: String,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackageNotificationState {
    pub package: String,
    pub installed: Option<bool>,
    pub stopped: Option<bool>,
    pub suspended: Option<bool>,
    pub hidden: Option<bool>,
    pub enabled_override: Option<i64>,
    pub uid: Option<i64>,
    pub effective_enabled: Option<bool>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct NotificationChannelSummary {
    pub found: bool,
    pub blocked: Option<bool>,
    pub channels: Option<usize>,
    pub enabled_channels: Option<usize>,
    pub appop: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ListenerState {
    pub component: String,
    pub access_granted: bool,
    pub bound: Option<bool>,
}

#[derive(Debug, Clone)]
pub struct HttpResponse {
    pub status: u16,
    pub headers: BTreeMap<String, String>,
    pub body: Vec<u8>,
}

/// Validate bearer token syntax (`^[A-Za-z0-9._~+/=-]+$`).
pub fn clean_token(value: &str) -> Result<String, String> {
    if value.is_empty()
        || !value.bytes().all(|b| {
            b.is_ascii_alphanumeric()
                || matches!(b, b'.' | b'_' | b'~' | b'+' | b'/' | b'=' | b'-')
        })
    {
        return Err(
            "The connection token is missing or invalid; reconnect to NOSIH.".to_string(),
        );
    }
    Ok(value.to_string())
}

/// Redact all occurrences of secret strings inside any `JsonValue` recursively.
pub fn redact_json(val: &JsonValue, secrets: &[String]) -> JsonValue {
    match val {
        JsonValue::Str(s) => {
            let mut out = s.clone();
            for sec in secrets {
                if !sec.is_empty() {
                    out = out.replace(sec, "[redacted]");
                }
            }
            JsonValue::Str(out)
        }
        JsonValue::Array(arr) => {
            JsonValue::Array(arr.iter().map(|v| redact_json(v, secrets)).collect())
        }
        JsonValue::Object(entries) => JsonValue::Object(
            entries
                .iter()
                .map(|(k, v)| (k.clone(), redact_json(v, secrets)))
                .collect(),
        ),
        other => other.clone(),
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ParsedHttpUrl {
    pub scheme: String,
    pub host: String,
    pub port: u16,
    pub normalized_api_url: String,
}

/// Validate and normalize `--url` (origin or `/api/v1`, no credentials, query, fragment, or control chars).
pub fn parse_base_url(raw: &str) -> Result<ParsedHttpUrl, String> {
    if raw.bytes().any(|b| b < 32) {
        return Err("--url must not contain control characters".to_string());
    }
    let (scheme, rest) = if let Some(r) = raw.strip_prefix("http://") {
        ("http", r)
    } else if let Some(r) = raw.strip_prefix("https://") {
        ("https", r)
    } else {
        return Err(
            "--url must be an HTTP(S) origin or /api/v1 URL, without credentials, query or fragment."
                .to_string(),
        );
    };
    if rest.contains('?') || rest.contains('#') {
        return Err("--url must not contain query or fragment".to_string());
    }
    let (netloc, path) = match rest.find('/') {
        Some(idx) => (&rest[..idx], &rest[idx..]),
        None => (rest, ""),
    };
    if netloc.is_empty() || netloc.contains('@') {
        return Err("--url must not contain embedded credentials or empty host".to_string());
    }
    let trimmed_path = path.trim_end_matches('/');
    if !trimmed_path.is_empty() && trimmed_path != API_PATH {
        return Err("--url path must be empty or /api/v1".to_string());
    }

    let default_port = if scheme == "https" { 443 } else { 80 };
    let (host, port) = if netloc.starts_with('[') {
        let close = netloc
            .find(']')
            .ok_or_else(|| "invalid IPv6 host in --url".to_string())?;
        let h = &netloc[1..close];
        let after = &netloc[close + 1..];
        let p = if let Some(pstr) = after.strip_prefix(':') {
            pstr.parse::<u16>()
                .map_err(|_| "invalid port in --url".to_string())?
        } else if after.is_empty() {
            default_port
        } else {
            return Err("invalid host/port in --url".to_string());
        };
        (h.to_string(), p)
    } else if let Some((h, pstr)) = netloc.rsplit_once(':') {
        let p = pstr
            .parse::<u16>()
            .map_err(|_| "invalid port in --url".to_string())?;
        (h.to_string(), p)
    } else {
        (netloc.to_string(), default_port)
    };

    if host.is_empty() || port == 0 {
        return Err("--url must have a valid host and non-zero port".to_string());
    }

    Ok(ParsedHttpUrl {
        scheme: scheme.to_string(),
        host,
        port,
        normalized_api_url: format!("{}://{}{}", scheme, netloc, API_PATH),
    })
}

/// Pure-std HTTP/1.1 GET over `TcpStream` for local/LAN `http://` companion endpoints.
pub fn http_get_json(
    url: &ParsedHttpUrl,
    subpath: &str,
    token: Option<&str>,
    timeout: Duration,
) -> Result<(HttpResponse, u128), String> {
    if url.scheme != "http" {
        return Err("pure-std HTTP probe supports http:// local/ADB-forwarded endpoints".to_string());
    }
    let start = Instant::now();
    let addr_spec = format!("{}:{}", url.host, url.port);
    let addrs: Vec<SocketAddr> = addr_spec
        .to_socket_addrs()
        .map_err(|e| format!("DNS/address error for {}: {}", addr_spec, e))?
        .collect();
    let addr = addrs
        .into_iter()
        .next()
        .ok_or_else(|| format!("no address resolved for {}", addr_spec))?;

    let mut stream = TcpStream::connect_timeout(&addr, timeout)
        .map_err(|e| format!("connection failed to {}: {}", addr_spec, e))?;
    let _ = stream.set_read_timeout(Some(timeout));
    let _ = stream.set_write_timeout(Some(timeout));

    let full_path = format!("{}{}", API_PATH, subpath);
    let mut req = format!(
        "GET {} HTTP/1.1\r\nHost: {}:{}\r\nAccept: application/json\r\nX-Mika-Client: nosih-tools/{}\r\nConnection: close\r\n",
        full_path, url.host, url.port, CLI_VERSION
    );
    if let Some(tok) = token {
        req.push_str(&format!("Authorization: Bearer {}\r\n", tok));
    }
    req.push_str("\r\n");

    stream
        .write_all(req.as_bytes())
        .map_err(|e| format!("failed sending HTTP request: {}", e))?;

    let mut raw = Vec::new();
    let mut buf = [0u8; 8192];
    loop {
        match stream.read(&mut buf) {
            Ok(0) => break,
            Ok(n) => {
                if raw.len() + n > MAX_RESPONSE_BYTES + 16384 {
                    return Err("response exceeded maximum allowed size".to_string());
                }
                raw.extend_from_slice(&buf[..n]);
            }
            Err(e) => return Err(format!("failed reading HTTP response: {}", e)),
        }
    }

    let elapsed_ms = start.elapsed().as_millis();
    let split = raw
        .windows(4)
        .position(|w| w == b"\r\n\r\n")
        .ok_or_else(|| "malformed HTTP response (no header terminator)".to_string())?;
    let header_text = String::from_utf8_lossy(&raw[..split]);
    let mut lines = header_text.lines();
    let status_line = lines
        .next()
        .ok_or_else(|| "empty HTTP status line".to_string())?;
    let status = status_line
        .split_whitespace()
        .nth(1)
        .and_then(|s| s.parse::<u16>().ok())
        .ok_or_else(|| format!("invalid HTTP status line: {}", status_line))?;

    let mut headers = BTreeMap::new();
    for line in lines {
        if let Some((k, v)) = line.split_once(':') {
            headers.insert(k.trim().to_ascii_lowercase(), v.trim().to_string());
        }
    }

    let body = raw[split + 4..].to_vec();
    Ok((
        HttpResponse {
            status,
            headers,
            body,
        },
        elapsed_ms,
    ))
}

/// Parse `adb devices` stdout into structured `(serial, state)` records.
pub fn parse_adb_devices(output: &str) -> Vec<AdbDevice> {
    let mut devices = Vec::new();
    for line in output.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with("List of devices") {
            continue;
        }
        let pair = if let Some((a, b)) = trimmed.split_once('\t') {
            Some((a.trim(), b.trim()))
        } else {
            let mut sp = trimmed.split_whitespace();
            match (sp.next(), sp.next()) {
                (Some(a), Some(b)) => Some((a, b)),
                _ => None,
            }
        };
        if let Some((serial, rest)) = pair {
            if serial != "List" && !rest.is_empty() {
                let state = rest.split_whitespace().next().unwrap_or("unknown");
                devices.push(AdbDevice {
                    serial: serial.to_string(),
                    state: state.to_string(),
                });
            }
        }
    }
    devices
}

// ---- Notification diagnostics (exact port of mika_notifications.py) ----

/// Validate notification-doctor arguments (prevents shell injection).
pub fn validate_notification_args(
    package: &str,
    dependencies: &[String],
    listener: Option<&str>,
    user: i32,
) -> Result<(), String> {
    if !is_valid_android_package(package)
        || dependencies.iter().any(|d| !is_valid_android_package(d))
    {
        return Err("Use Android package names, not shell commands.".to_string());
    }
    if user < 0 {
        return Err("The Android user must be nonnegative.".to_string());
    }
    if let Some(comp) = listener {
        let parts: Vec<&str> = comp.split('/').collect();
        if parts.len() != 2
            || !is_valid_android_package(parts[0])
            || !is_valid_class_name(parts[1].trim_start_matches('.'))
        {
            return Err(
                "Use a notification listener component in package/class form.".to_string(),
            );
        }
    }
    Ok(())
}

fn is_valid_class_name(name: &str) -> bool {
    if name.is_empty() {
        return false;
    }
    for seg in name.split('.') {
        let mut bytes = seg.bytes();
        match bytes.next() {
            Some(b) if b.is_ascii_alphabetic() => {}
            _ => return false,
        }
        if !bytes.all(|b| b.is_ascii_alphanumeric() || b == b'_') {
            return false;
        }
    }
    true
}

/// Canonicalize `pkg/.Cls` -> `pkg/pkg.Cls`.
pub fn canonical_component_name(value: &str) -> String {
    match value.trim().split_once('/') {
        Some((pkg, cls)) => {
            if cls.starts_with('.') {
                format!("{}/{}{}", pkg, pkg, cls)
            } else {
                format!("{}/{}", pkg, cls)
            }
        }
        None => value.trim().to_string(),
    }
}

/// Parse `dumpsys package <pkg>` output for a given Android user.
pub fn parse_package_state(
    dumpsys_text: &str,
    package: &str,
    user: i32,
    is_disabled: Option<bool>,
) -> PackageNotificationState {
    let active = dumpsys_text
        .split("Hidden system packages:")
        .next()
        .unwrap_or(dumpsys_text);

    let user_prefix = format!("User {}:", user);
    let mut fields: BTreeMap<String, String> = BTreeMap::new();
    for line in active.lines() {
        let trimmed = line.trim_start();
        if let Some(rest) = trimmed.strip_prefix(&user_prefix) {
            for token in rest.split_whitespace() {
                if let Some((k, v)) = token.split_once('=') {
                    let clean_v = v.trim_end_matches(|c: char| !c.is_ascii_alphanumeric());
                    fields.insert(k.to_string(), clean_v.to_string());
                }
            }
            break;
        }
    }

    let parse_bool = |k: &str| match fields.get(k).map(|s| s.as_str()) {
        Some("true") => Some(true),
        Some("false") => Some(false),
        _ => None,
    };

    let installed = parse_bool("installed");
    let stopped = parse_bool("stopped");
    let suspended = parse_bool("suspended");
    let hidden = parse_bool("hidden");
    let enabled_override = fields.get("enabled").and_then(|s| s.parse::<i64>().ok());

    // Match userId=<digits> (Android <=13) or appId=<digits> (Android 14+)
    let app_id = find_token_uint(active, "userId=").or_else(|| find_token_uint(active, "appId="));
    let uid = app_id.map(|id| (user as i64) * 100_000 + (id as i64) % 100_000);

    let effective_enabled = if installed == Some(false)
        || matches!(enabled_override, Some(2) | Some(3) | Some(4))
    {
        Some(false)
    } else if installed == Some(true) {
        is_disabled.map(|d| !d)
    } else {
        None
    };

    PackageNotificationState {
        package: package.to_string(),
        installed,
        stopped,
        suspended,
        hidden,
        enabled_override,
        uid,
        effective_enabled,
    }
}

fn find_token_uint(text: &str, key: &str) -> Option<u64> {
    let mut rest = text;
    while let Some(idx) = rest.find(key) {
        let boundary_ok = idx == 0
            || !rest.as_bytes()[idx - 1].is_ascii_alphanumeric()
                && rest.as_bytes()[idx - 1] != b'_';
        let after = &rest[idx + key.len()..];
        if boundary_ok {
            let digits: String = after.chars().take_while(|c| c.is_ascii_digit()).collect();
            if !digits.is_empty() {
                if let Ok(n) = digits.parse::<u64>() {
                    return Some(n);
                }
            }
        }
        rest = after;
    }
    None
}

/// Parse `dumpsys notification` output for `AppSettings: <package> (<uid>)`.
pub fn parse_notification_settings(
    dumpsys_text: &str,
    package: &str,
    uid: Option<i64>,
) -> NotificationChannelSummary {
    let uid_val = match uid {
        Some(u) => u,
        None => {
            return NotificationChannelSummary {
                found: false,
                blocked: None,
                channels: None,
                enabled_channels: None,
                appop: None,
            }
        }
    };

    let needle = format!("AppSettings: {} ({})", package, uid_val);
    let lines: Vec<&str> = dumpsys_text.lines().collect();
    for (idx, line) in lines.iter().enumerate() {
        let trimmed = line.trim_start();
        if let Some(after) = trimmed.strip_prefix(&needle) {
            let header_indent = line.len() - trimmed.len();
            let blocked = after.contains("importance=NONE") || after.contains("importance=0");
            let mut levels: Vec<i64> = Vec::new();
            for sub in &lines[idx + 1..] {
                let st = sub.trim_start();
                if !st.is_empty() && (sub.len() - st.len()) <= header_indent {
                    break;
                }
                if sub.contains("NotificationChannel{") && !sub.contains("mDeleted=true") {
                    if let Some(pos) = sub.find("mImportance=") {
                        let num_str: String = sub[pos + "mImportance=".len()..]
                            .chars()
                            .take_while(|c| *c == '-' || c.is_ascii_digit())
                            .collect();
                        if let Ok(lvl) = num_str.parse::<i64>() {
                            levels.push(lvl);
                        }
                    }
                }
            }
            let enabled = levels.iter().filter(|&&l| l > 0).count();
            return NotificationChannelSummary {
                found: true,
                blocked: Some(blocked),
                channels: Some(levels.len()),
                enabled_channels: Some(enabled),
                appop: None,
            };
        }
    }

    NotificationChannelSummary {
        found: false,
        blocked: None,
        channels: None,
        enabled_channels: None,
        appop: None,
    }
}

/// Parse `cmd appops get` output for an operation (`POST_NOTIFICATION`).
pub fn parse_appop_mode(text: &str, operation: &str) -> Option<String> {
    let uid_prefix = format!("Uid mode: {}:", operation);
    let op_prefix = format!("{}:", operation);
    for line in text.lines() {
        let t = line.trim();
        if let Some(rest) = t.strip_prefix(&uid_prefix) {
            if let Some(tok) = rest.split_whitespace().next() {
                return Some(tok.to_string());
            }
        }
    }
    for line in text.lines() {
        let t = line.trim();
        if let Some(rest) = t.strip_prefix(&op_prefix) {
            if let Some(tok) = rest.split_whitespace().next() {
                return Some(tok.to_string());
            }
        }
    }
    for line in text.lines() {
        if let Some(idx) = line.find("Default mode:") {
            let rest = &line[idx + "Default mode:".len()..];
            if let Some(tok) = rest.split_whitespace().next() {
                return Some(tok.to_string());
            }
        }
    }
    None
}

/// Parse `enabled_notification_listeners` setting and `dumpsys notification` live listeners.
pub fn parse_listener_state(
    settings_text: &str,
    dump_text: &str,
    component: &str,
    user: i32,
) -> ListenerState {
    let expected = canonical_component_name(component);
    let allowed: BTreeSet<String> = settings_text
        .trim()
        .split(':')
        .filter(|s| s.contains('/'))
        .map(canonical_component_name)
        .collect();

    let mut bound: Option<bool> = None;
    let lines: Vec<&str> = dump_text.lines().collect();
    for (idx, line) in lines.iter().enumerate() {
        if !line.contains("Live notification listeners") {
            continue;
        }
        let indent = line.len() - line.trim_start().len();
        let mut matched_users: BTreeSet<String> = BTreeSet::new();
        for entry in &lines[idx + 1..] {
            let trimmed = entry.trim_start();
            if !trimmed.is_empty() && (entry.len() - trimmed.len()) <= indent {
                break;
            }
            let mut rest = *entry;
            while let Some(pos) = rest.find("ComponentInfo{") {
                let after = &rest[pos + "ComponentInfo{".len()..];
                if let Some(end) = after.find('}') {
                    let comp_raw = &after[..end];
                    let tail = &after[end + 1..];
                    let prof = if let Some(u_start) = tail.trim_start().strip_prefix("(user ") {
                        u_start
                            .chars()
                            .take_while(|c| c.is_ascii_digit())
                            .collect::<String>()
                    } else {
                        String::new()
                    };
                    if comp_raw.contains('/') && canonical_component_name(comp_raw) == expected {
                        matched_users.insert(prof);
                    }
                    rest = tail;
                } else {
                    break;
                }
            }
        }
        let user_str = user.to_string();
        if matched_users.contains(&user_str) {
            bound = Some(true);
        } else if !matched_users.contains("") {
            bound = Some(false);
        }
        break;
    }

    ListenerState {
        access_granted: allowed.contains(&expected),
        component: expected,
        bound,
    }
}

/// Format and sanitize a structured NOSIH companion notification payload.
pub fn format_notification_payload(
    title: &str,
    body: &str,
    channel: &str,
    priority: &str,
    secrets: &[String],
) -> Result<JsonValue, String> {
    if !matches!(priority, "low" | "default" | "high") {
        return Err(format!(
            "invalid priority '{}' (expected low, default, or high)",
            priority
        ));
    }
    let clean_channel = channel.trim();
    if clean_channel.is_empty()
        || !clean_channel
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-' || b == b'.')
    {
        return Err(format!("invalid notification channel '{}'", channel));
    }

    let sanitize = |input: &str, max_chars: usize| -> (String, bool) {
        let filtered: String = input
            .chars()
            .filter(|c| !c.is_control() || *c == '\n' || *c == '\t')
            .collect();
        let trimmed = filtered.trim();
        let count = trimmed.chars().count();
        if count > max_chars {
            let mut trunc: String = trimmed.chars().take(max_chars.saturating_sub(1)).collect();
            trunc.push('…');
            (trunc, true)
        } else {
            (trimmed.to_string(), false)
        }
    };

    let (clean_title, title_trunc) = sanitize(title, MAX_TITLE_CHARS);
    let (clean_body, body_trunc) = sanitize(body, MAX_BODY_CHARS);
    if clean_title.is_empty() && clean_body.is_empty() {
        return Err("notification title and body cannot both be empty".to_string());
    }

    let epoch_secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);

    let payload = JsonObjectBuilder::new()
        .int_field("schemaVersion", 1)
        .str_field("channel", clean_channel)
        .str_field("priority", priority)
        .str_field("title", &clean_title)
        .str_field("body", &clean_body)
        .bool_field("truncated", title_trunc || body_trunc)
        .int_field("timestampEpochSec", epoch_secs as i64)
        .str_field("client", &format!("nosih-tools/{}", CLI_VERSION))
        .build();

    Ok(redact_json(&payload, secrets))
}

fn run_adb_cmd(adb: &str, device: Option<&str>, args: &[&str]) -> Result<String, String> {
    let mut cmd = Command::new(adb);
    if let Some(d) = device {
        cmd.arg("-s").arg(d);
    }
    cmd.args(args).stdin(Stdio::null());
    let out = cmd
        .output()
        .map_err(|_| "adb_unavailable: adb was not found or cannot be run".to_string())?;
    if !out.status.success() {
        let stderr = String::from_utf8_lossy(&out.stderr);
        return Err(format!("adb error: {}", stderr.trim()));
    }
    Ok(String::from_utf8_lossy(&out.stdout).trim().to_string())
}

#[derive(Debug, Clone)]
pub struct CompanionCommonArgs {
    pub adb: String,
    pub device: Option<String>,
    pub url: Option<String>,
    pub token_file: Option<String>,
    pub package: String,
    pub timeout_sec: u64,
}

impl Default for CompanionCommonArgs {
    fn default() -> Self {
        Self {
            adb: "adb".to_string(),
            device: None,
            url: None,
            token_file: None,
            package: DEFAULT_PACKAGE.to_string(),
            timeout_sec: 10,
        }
    }
}

/// Execute `companion status` (via HTTP `--url` + `--token-file` or via ADB).
pub fn run_status(args: &CompanionCommonArgs) -> (bool, JsonValue) {
    let start = Instant::now();
    let mut secrets = Vec::new();

    if let Some(ref raw_url) = args.url {
        let parsed = match parse_base_url(raw_url) {
            Ok(u) => u,
            Err(e) => {
                return (
                    false,
                    JsonObjectBuilder::new()
                        .bool_field("ok", false)
                        .str_field("code", "arguments")
                        .str_field("message", &e)
                        .build(),
                );
            }
        };
        let token = match &args.token_file {
            Some(tf) => match fs::read_to_string(tf) {
                Ok(t) => match clean_token(t.trim()) {
                    Ok(tok) => {
                        secrets.push(tok.clone());
                        tok
                    }
                    Err(e) => {
                        return (
                            false,
                            JsonObjectBuilder::new()
                                .bool_field("ok", false)
                                .str_field("code", "credentials")
                                .str_field("message", &e)
                                .build(),
                        );
                    }
                },
                Err(e) => {
                    return (
                        false,
                        JsonObjectBuilder::new()
                            .bool_field("ok", false)
                            .str_field("code", "credentials")
                            .str_field("message", &format!("Could not read token file: {}", e))
                            .build(),
                    );
                }
            },
            None => {
                return (
                    false,
                    JsonObjectBuilder::new()
                        .bool_field("ok", false)
                        .str_field("code", "arguments")
                        .str_field("message", "Use --url with --token-file.")
                        .build(),
                );
            }
        };

        let timeout = Duration::from_secs(args.timeout_sec.max(1));
        match http_get_json(&parsed, "", Some(&token), timeout) {
            Ok((resp, latency_ms)) if resp.status == 200 => {
                let body_str = String::from_utf8_lossy(&resp.body);
                match json::parse(&body_str) {
                    Ok(info) => {
                        let api_ver = info.get_i64("api_version").unwrap_or(0);
                        let has_tasks = info
                            .get_array("capabilities")
                            .map(|arr| arr.iter().any(|c| c.as_str() == Some("tasks")))
                            .unwrap_or(false);
                        let compatible = api_ver == 1 && has_tasks;
                        let out = JsonObjectBuilder::new()
                            .bool_field("ok", compatible)
                            .str_field("transport", "http")
                            .str_field("endpoint", &parsed.normalized_api_url)
                            .int_field("apiVersion", api_ver)
                            .bool_field("compatible", compatible)
                            .int_field("latencyMs", latency_ms as i64)
                            .field("info", info)
                            .build();
                        return (compatible, redact_json(&out, &secrets));
                    }
                    Err(e) => {
                        return (
                            false,
                            JsonObjectBuilder::new()
                                .bool_field("ok", false)
                                .str_field("code", "protocol")
                                .str_field("message", &format!("Invalid JSON response: {}", e))
                                .build(),
                        );
                    }
                }
            }
            Ok((resp, latency_ms)) => {
                return (
                    false,
                    JsonObjectBuilder::new()
                        .bool_field("ok", false)
                        .str_field("code", "http_error")
                        .int_field("httpStatus", resp.status as i64)
                        .int_field("latencyMs", latency_ms as i64)
                        .build(),
                );
            }
            Err(e) => {
                return (
                    false,
                    JsonObjectBuilder::new()
                        .bool_field("ok", false)
                        .str_field("code", "connection")
                        .str_field("message", &e)
                        .build(),
                );
            }
        }
    }

    // ADB transport status check
    let devices_out = match run_adb_cmd(&args.adb, None, &["devices"]) {
        Ok(s) => s,
        Err(e) => {
            return (
                false,
                JsonObjectBuilder::new()
                    .bool_field("ok", false)
                    .str_field("transport", "adb")
                    .str_field("code", "adb_unavailable")
                    .str_field("message", &e)
                    .int_field("elapsedMs", start.elapsed().as_millis() as i64)
                    .build(),
            );
        }
    };

    let devices = parse_adb_devices(&devices_out);
    let selected = match &args.device {
        Some(d) => Some(d.clone()),
        None => {
            let online: Vec<&AdbDevice> = devices.iter().filter(|d| d.state == "device").collect();
            if online.len() == 1 {
                Some(online[0].serial.clone())
            } else {
                None
            }
        }
    };

    let serial = match selected {
        Some(s) => s,
        None => {
            let dev_json: Vec<JsonValue> = devices
                .iter()
                .map(|d| {
                    JsonObjectBuilder::new()
                        .str_field("device", &d.serial)
                        .str_field("state", &d.state)
                        .build()
                })
                .collect();
            return (
                false,
                JsonObjectBuilder::new()
                    .bool_field("ok", false)
                    .str_field("transport", "adb")
                    .str_field("code", "device_selection")
                    .str_field(
                        "message",
                        "Expected one online phone. Connect a device or specify --device SERIAL.",
                    )
                    .field("devices", JsonValue::Array(dev_json))
                    .int_field("elapsedMs", start.elapsed().as_millis() as i64)
                    .build(),
            );
        }
    };

    let mcp_path = format!("/sdcard/Android/data/{}/files/mcp-usb.json", args.package);
    let conn_raw = run_adb_cmd(&args.adb, Some(&serial), &["shell", "cat", &mcp_path]);
    let boot_count = run_adb_cmd(
        &args.adb,
        Some(&serial),
        &["shell", "settings", "get", "global", "boot_count"],
    )
    .ok();

    match conn_raw {
        Ok(raw) => match json::parse(&raw) {
            Ok(info) => {
                if let Some(tok) = info.get_str("token") {
                    secrets.push(tok.to_string());
                }
                let api_ver = info.get_i64("api_version").unwrap_or(0);
                let port = info.get_i64("port").unwrap_or(0);
                let info_boot = info.get_str("boot").map(|s| s.to_string());
                let boot_fresh = boot_count.is_some() && info_boot == boot_count;
                let ok = api_ver == 1 && (1..=65535).contains(&port) && boot_fresh;
                let out = JsonObjectBuilder::new()
                    .bool_field("ok", ok)
                    .str_field("transport", "adb")
                    .str_field("device", &serial)
                    .str_field("package", &args.package)
                    .int_field("apiVersion", api_ver)
                    .int_field("port", port)
                    .bool_field("bootFresh", boot_fresh)
                    .int_field("elapsedMs", start.elapsed().as_millis() as i64)
                    .build();
                (ok, redact_json(&out, &secrets))
            }
            Err(_) => (
                false,
                JsonObjectBuilder::new()
                    .bool_field("ok", false)
                    .str_field("transport", "adb")
                    .str_field("device", &serial)
                    .str_field("code", "connection_info")
                    .str_field("message", "NOSIH connection info JSON on phone is invalid.")
                    .int_field("elapsedMs", start.elapsed().as_millis() as i64)
                    .build(),
            ),
        },
        Err(e) => (
            false,
            JsonObjectBuilder::new()
                .bool_field("ok", false)
                .str_field("transport", "adb")
                .str_field("device", &serial)
                .str_field("code", "connection_info")
                .str_field("message", &e)
                .int_field("elapsedMs", start.elapsed().as_millis() as i64)
                .build(),
        ),
    }
}

/// Execute `companion health` — ADB binary check, connected devices, and optional HTTP bridge probe.
pub fn run_health(args: &CompanionCommonArgs) -> (bool, JsonValue) {
    let start = Instant::now();
    let adb_version = run_adb_cmd(&args.adb, None, &["version"]).ok();
    let adb_available = adb_version.is_some();

    let devices = if adb_available {
        run_adb_cmd(&args.adb, None, &["devices"])
            .map(|s| parse_adb_devices(&s))
            .unwrap_or_default()
    } else {
        Vec::new()
    };
    let online_devices = devices.iter().filter(|d| d.state == "device").count();

    let dev_json: Vec<JsonValue> = devices
        .iter()
        .map(|d| {
            JsonObjectBuilder::new()
                .str_field("device", &d.serial)
                .str_field("state", &d.state)
                .build()
        })
        .collect();

    let mut http_ok: Option<bool> = None;
    let mut http_probe_val = JsonValue::Null;

    if let Some(ref raw_url) = args.url {
        let token = args
            .token_file
            .as_deref()
            .and_then(|p| fs::read_to_string(p).ok())
            .and_then(|s| clean_token(s.trim()).ok());
        match parse_base_url(raw_url) {
            Ok(parsed) => {
                let timeout = Duration::from_secs(args.timeout_sec.max(1));
                match http_get_json(&parsed, "", token.as_deref(), timeout) {
                    Ok((resp, latency_ms)) => {
                        let reachable = resp.status == 200 || resp.status == 401;
                        http_ok = Some(resp.status == 200);
                        http_probe_val = JsonObjectBuilder::new()
                            .str_field("endpoint", &parsed.normalized_api_url)
                            .bool_field("reachable", reachable)
                            .int_field("httpStatus", resp.status as i64)
                            .int_field("latencyMs", latency_ms as i64)
                            .build();
                    }
                    Err(e) => {
                        http_ok = Some(false);
                        http_probe_val = JsonObjectBuilder::new()
                            .str_field("endpoint", &parsed.normalized_api_url)
                            .bool_field("reachable", false)
                            .str_field("error", &e)
                            .build();
                    }
                }
            }
            Err(e) => {
                http_ok = Some(false);
                http_probe_val = JsonObjectBuilder::new()
                    .bool_field("reachable", false)
                    .str_field("error", &e)
                    .build();
            }
        }
    }

    let status_label = if http_ok == Some(true) || online_devices > 0 {
        "healthy"
    } else if adb_available {
        "degraded"
    } else {
        "unreachable"
    };

    let healthy = status_label == "healthy";
    let report = JsonObjectBuilder::new()
        .bool_field("ok", healthy)
        .str_field("status", status_label)
        .str_field("cliVersion", CLI_VERSION)
        .bool_field("adbAvailable", adb_available)
        .opt_str_field(
            "adbVersion",
            adb_version.map(|v| v.lines().next().unwrap_or("").to_string()),
        )
        .int_field("onlineDevices", online_devices as i64)
        .field("devices", JsonValue::Array(dev_json))
        .field("httpProbe", http_probe_val)
        .int_field("elapsedMs", start.elapsed().as_millis() as i64)
        .build();

    (healthy, report)
}

/// Run read-only Android notification diagnostics over ADB (port of `mika_notifications.py`).
pub fn run_notify_diagnose(
    args: &CompanionCommonArgs,
    dependencies: &[String],
    listener: Option<&str>,
    user: i32,
) -> (bool, JsonValue) {
    if let Err(e) = validate_notification_args(&args.package, dependencies, listener, user) {
        return (
            false,
            JsonObjectBuilder::new()
                .bool_field("ok", false)
                .str_field("code", "arguments")
                .str_field("message", &e)
                .build(),
        );
    }

    let user_str = user.to_string();
    let mut probe_errors: Vec<JsonValue> = Vec::new();
    let mut findings: Vec<JsonValue> = Vec::new();

    let mut probe = |name: &str, cmd_args: &[&str]| -> Option<String> {
        match run_adb_cmd(&args.adb, args.device.as_deref(), cmd_args) {
            Ok(out) => Some(out),
            Err(_) => {
                probe_errors.push(
                    JsonObjectBuilder::new()
                        .str_field("probe", name)
                        .str_field("error", "AdbError")
                        .build(),
                );
                None
            }
        }
    };

    let disabled_text = probe(
        "disabled_packages",
        &["shell", "pm", "list", "packages", "-d", "--user", &user_str],
    );
    let disabled_set: Option<BTreeSet<String>> = disabled_text.map(|txt| {
        txt.lines()
            .filter_map(|l| l.trim().strip_prefix("package:").map(|s| s.to_string()))
            .collect()
    });

    let inspect_pkg = |name: &str,
                       is_dep: bool,
                       raw_dump: Option<String>,
                       findings_out: &mut Vec<JsonValue>|
     -> PackageNotificationState {
        let is_dis = disabled_set.as_ref().map(|set| set.contains(name));
        let state = parse_package_state(raw_dump.as_deref().unwrap_or(""), name, user, is_dis);
        let prefix = if is_dep { "dependency" } else { "source" };
        if state.installed == Some(false) {
            findings_out.push(
                JsonObjectBuilder::new()
                    .str_field("code", &format!("{}_not_installed", prefix))
                    .str_field("package", name)
                    .build(),
            );
        } else {
            if state.effective_enabled == Some(false) {
                findings_out.push(
                    JsonObjectBuilder::new()
                        .str_field("code", &format!("{}_disabled", prefix))
                        .str_field("package", name)
                        .build(),
                );
            }
            if state.stopped == Some(true) {
                findings_out.push(
                    JsonObjectBuilder::new()
                        .str_field("code", &format!("{}_stopped", prefix))
                        .str_field("package", name)
                        .build(),
                );
            }
            if state.suspended == Some(true) {
                findings_out.push(
                    JsonObjectBuilder::new()
                        .str_field("code", &format!("{}_suspended", prefix))
                        .str_field("package", name)
                        .build(),
                );
            }
            if state.hidden == Some(true) {
                findings_out.push(
                    JsonObjectBuilder::new()
                        .str_field("code", &format!("{}_hidden", prefix))
                        .str_field("package", name)
                        .build(),
                );
            }
        }
        state
    };

    let src_dump = probe(
        &format!("package:{}", args.package),
        &["shell", "dumpsys", "package", &args.package],
    );
    let source = inspect_pkg(&args.package, false, src_dump, &mut findings);

    let mut dep_vals = Vec::new();
    for dep in dependencies {
        let d_dump = probe(
            &format!("package:{}", dep),
            &["shell", "dumpsys", "package", dep],
        );
        let st = inspect_pkg(dep, true, d_dump, &mut findings);
        dep_vals.push(package_state_to_json(&st));
    }

    let notif_dump = probe("notification_settings", &["shell", "dumpsys", "notification"]);
    let mut notif =
        parse_notification_settings(notif_dump.as_deref().unwrap_or(""), &args.package, source.uid);
    let appop_raw = probe(
        "post_notification_appop",
        &[
            "shell",
            "cmd",
            "appops",
            "get",
            "--user",
            &user_str,
            &args.package,
            "POST_NOTIFICATION",
        ],
    );
    notif.appop = parse_appop_mode(appop_raw.as_deref().unwrap_or(""), "POST_NOTIFICATION");

    if notif.blocked == Some(true)
        || matches!(
            notif.appop.as_deref(),
            Some("ignore") | Some("deny") | Some("errored")
        )
    {
        findings.push(
            JsonObjectBuilder::new()
                .str_field("code", "notifications_blocked")
                .str_field("package", &args.package)
                .build(),
        );
    }
    if notif.channels.unwrap_or(0) > 0 && notif.enabled_channels == Some(0) {
        findings.push(
            JsonObjectBuilder::new()
                .str_field("code", "all_channels_blocked")
                .str_field("package", &args.package)
                .build(),
        );
    }

    let listener_val = if let Some(comp) = listener {
        let setting = probe(
            "listener_access",
            &[
                "shell",
                "settings",
                "--user",
                &user_str,
                "get",
                "secure",
                "enabled_notification_listeners",
            ],
        );
        if let Some(s) = setting {
            let ls = parse_listener_state(&s, notif_dump.as_deref().unwrap_or(""), comp, user);
            if !ls.access_granted {
                findings.push(
                    JsonObjectBuilder::new()
                        .str_field("code", "listener_access_missing")
                        .str_field("component", &ls.component)
                        .build(),
                );
            } else if ls.bound == Some(false) {
                findings.push(
                    JsonObjectBuilder::new()
                        .str_field("code", "listener_not_bound")
                        .str_field("component", &ls.component)
                        .build(),
                );
            }
            JsonObjectBuilder::new()
                .str_field("component", &ls.component)
                .bool_field("access_granted", ls.access_granted)
                .opt_bool_field("bound", ls.bound)
                .build()
        } else {
            JsonValue::Null
        }
    } else {
        JsonValue::Null
    };

    let ok = probe_errors.is_empty() && findings.is_empty();
    let notif_json = JsonObjectBuilder::new()
        .bool_field("found", notif.found)
        .opt_bool_field("blocked", notif.blocked)
        .opt_int_field("channels", notif.channels.map(|v| v as i64))
        .opt_int_field("enabled_channels", notif.enabled_channels.map(|v| v as i64))
        .opt_str_field("appop", notif.appop)
        .build();

    let out = JsonObjectBuilder::new()
        .bool_field("ok", ok)
        .int_field("android_user", user as i64)
        .field("source", package_state_to_json(&source))
        .field("dependencies", JsonValue::Array(dep_vals))
        .field("notifications", notif_json)
        .field("listener", listener_val)
        .field("findings", JsonValue::Array(findings))
        .field("probe_errors", JsonValue::Array(probe_errors))
        .str_field("delivery_test", "not_run")
        .bool_field("message_content_included", false)
        .build();

    (ok, out)
}

fn package_state_to_json(st: &PackageNotificationState) -> JsonValue {
    JsonObjectBuilder::new()
        .str_field("package", &st.package)
        .opt_bool_field("installed", st.installed)
        .opt_bool_field("stopped", st.stopped)
        .opt_bool_field("suspended", st.suspended)
        .opt_bool_field("hidden", st.hidden)
        .opt_int_field("enabled_override", st.enabled_override)
        .opt_int_field("uid", st.uid)
        .opt_bool_field("effective_enabled", st.effective_enabled)
        .build()
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::net::TcpListener;
    use std::thread;

    #[test]
    fn validates_tokens_urls_and_redaction() {
        assert!(clean_token("abc_123.XYZ+=-").is_ok());
        assert!(clean_token("bad token with space").is_err());

        let u = parse_base_url("http://127.0.0.1:8765").unwrap();
        assert_eq!(u.host, "127.0.0.1");
        assert_eq!(u.port, 8765);
        assert_eq!(u.normalized_api_url, "http://127.0.0.1:8765/api/v1");
        assert!(parse_base_url("http://user:pass@127.0.0.1:8765").is_err());
        assert!(parse_base_url("http://127.0.0.1:8765/other").is_err());

        let v = JsonObjectBuilder::new()
            .str_field("msg", "Bearer secret123 leaked")
            .build();
        let redacted = redact_json(&v, &["secret123".to_string()]);
        assert_eq!(redacted.get_str("msg"), Some("Bearer [redacted] leaked"));
    }

    #[test]
    fn parses_dumpsys_package_notifications_and_listeners() {
        let pkg_dump = "\
  Package [com.nosih.ai] (12345):
    appId=10234
    User 0: ceDataInode=1 installed=true hidden=false suspended=false stopped=false enabled=0
Hidden system packages:
    User 0: installed=false
";
        let st = parse_package_state(pkg_dump, "com.nosih.ai", 0, Some(false));
        assert_eq!(st.installed, Some(true));
        assert_eq!(st.stopped, Some(false));
        assert_eq!(st.uid, Some(10234));
        assert_eq!(st.effective_enabled, Some(true));

        let notif_dump = "\
  AppSettings: com.nosih.ai (10234) importance=DEFAULT
    NotificationChannel{mId='tasks', mImportance=3, mDeleted=false}
    NotificationChannel{mId='muted', mImportance=0, mDeleted=false}
    NotificationChannel{mId='old', mImportance=3, mDeleted=true}
  AppSettings: com.other (10999) importance=NONE
  Live notification listeners (1):
    ComponentInfo{com.nosih.ai/.NotificationBridge} (user 0)
";
        let ns = parse_notification_settings(notif_dump, "com.nosih.ai", st.uid);
        assert!(ns.found);
        assert_eq!(ns.blocked, Some(false));
        assert_eq!(ns.channels, Some(2));
        assert_eq!(ns.enabled_channels, Some(1));

        let ls = parse_listener_state(
            "com.nosih.ai/com.nosih.ai.NotificationBridge",
            notif_dump,
            "com.nosih.ai/.NotificationBridge",
            0,
        );
        assert!(ls.access_granted);
        assert_eq!(ls.bound, Some(true));

        assert_eq!(
            parse_appop_mode("Uid mode: POST_NOTIFICATION: allow\n", "POST_NOTIFICATION"),
            Some("allow".to_string())
        );
    }

    #[test]
    fn formats_and_sanitizes_notification_payload() {
        let payload = format_notification_payload(
            "Night\x07 Evolution Done",
            "Token tok_secret_99 consolidated 3 memories.",
            "night_evolution",
            "high",
            &["tok_secret_99".to_string()],
        )
        .unwrap();
        assert_eq!(payload.get_str("title"), Some("Night Evolution Done"));
        assert_eq!(
            payload.get_str("body"),
            Some("Token [redacted] consolidated 3 memories.")
        );
        assert_eq!(payload.get_str("priority"), Some("high"));
    }

    #[test]
    fn probes_local_mock_companion_http_bridge() {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let port = listener.local_addr().unwrap().port();
        let server = thread::spawn(move || {
            if let Ok((mut stream, _)) = listener.accept() {
                let mut req_buf = [0u8; 1024];
                let _ = stream.read(&mut req_buf);
                let body = r#"{"api_version":1,"server_version":"2.0.0-nosih","capabilities":["tasks","device_state"]}"#;
                let resp = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                    body.len(),
                    body
                );
                let _ = stream.write_all(resp.as_bytes());
            }
        });

        let tok_file = std::env::temp_dir().join(format!("nosih-tok-{}.txt", std::process::id()));
        fs::write(&tok_file, "test_token_42\n").unwrap();

        let args = CompanionCommonArgs {
            url: Some(format!("http://127.0.0.1:{}", port)),
            token_file: Some(tok_file.display().to_string()),
            timeout_sec: 5,
            ..CompanionCommonArgs::default()
        };
        let (ok, report) = run_status(&args);
        let _ = fs::remove_file(&tok_file);
        server.join().unwrap();

        assert!(ok, "report: {}", report.to_json_pretty(2));
        assert_eq!(report.get_i64("apiVersion"), Some(1));
        assert_eq!(report.get_bool("compatible"), Some(true));
    }
}
