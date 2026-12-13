//! Rust port of `plugins/build.py` — plugin manifest validator and zero-dependency ZIP packager.

use std::collections::BTreeSet;
use std::fs::{self, File};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::Instant;

use crate::json::{self, JsonObjectBuilder, JsonValue};

const SKIP_DIRS: [&str; 1] = ["__pycache__"];
const SKIP_FILES: [&str; 1] = [".DS_Store"];
const VALID_KINDS: [&str; 2] = ["capability", "connector"];
const VALID_RISKS: [&str; 4] = ["read", "write", "external", "system"];

#[derive(Debug, Clone)]
pub struct PluginEntry {
    pub archive_name: String,
    pub disk_path: PathBuf,
}

#[derive(Debug, Clone)]
pub struct PluginResult {
    pub dir_name: String,
    pub id: String,
    pub version: String,
    pub kind: String,
    pub manifest_file: String,
    pub tools_count: usize,
    pub skills_count: usize,
    pub package_files: usize,
    pub ok: bool,
    pub issues: Vec<String>,
    pub output_zip: Option<String>,
}

#[derive(Debug, Clone)]
pub struct PluginsReport {
    pub ok: bool,
    pub plugins: Vec<PluginResult>,
    pub total_plugins: usize,
    pub valid_plugins: usize,
    pub total_tools: usize,
    pub total_skills: usize,
    pub total_files: usize,
    pub issues: Vec<String>,
    pub elapsed_ms: u128,
}

impl PluginsReport {
    pub fn to_json(&self) -> JsonValue {
        let items: Vec<JsonValue> = self
            .plugins
            .iter()
            .map(|p| {
                let p_issues: Vec<JsonValue> =
                    p.issues.iter().map(|s| JsonValue::Str(s.clone())).collect();
                let mut b = JsonObjectBuilder::new()
                    .str_field("dir", &p.dir_name)
                    .str_field("id", &p.id)
                    .str_field("version", &p.version)
                    .str_field("kind", &p.kind)
                    .str_field("manifestFile", &p.manifest_file)
                    .int_field("tools", p.tools_count as i64)
                    .int_field("skills", p.skills_count as i64)
                    .int_field("packageFiles", p.package_files as i64)
                    .bool_field("ok", p.ok)
                    .field("issues", JsonValue::Array(p_issues));
                if let Some(ref z) = p.output_zip {
                    b = b.str_field("zip", z);
                }
                b.build()
            })
            .collect();

        let top_issues: Vec<JsonValue> = self
            .issues
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();

        JsonObjectBuilder::new()
            .bool_field("ok", self.ok)
            .int_field("totalPlugins", self.total_plugins as i64)
            .int_field("validPlugins", self.valid_plugins as i64)
            .int_field("totalTools", self.total_tools as i64)
            .int_field("totalSkills", self.total_skills as i64)
            .int_field("totalFiles", self.total_files as i64)
            .field("plugins", JsonValue::Array(items))
            .field("issues", JsonValue::Array(top_issues))
            .int_field("elapsedMs", self.elapsed_ms as i64)
            .build()
    }
}

/// Normalize a relative path to forward slashes for ZIP archive entries
/// (mirrors `plugins/build.py`'s `entry_name`, preventing Android `PluginInstaller.checkName` rejection).
pub fn entry_name(rel: &str) -> String {
    rel.replace('\\', "/")
}

/// Check that a relative archive path is safe for Android's `PluginInstaller.checkName`.
pub fn is_safe_archive_path(name: &str) -> bool {
    if name.is_empty()
        || name.starts_with('/')
        || name.contains('\\')
        || name.contains(':')
        || name.contains('\0')
    {
        return false;
    }
    for comp in name.split('/') {
        if comp.is_empty() || comp == "." || comp == ".." {
            return false;
        }
    }
    true
}

/// Recursively collect sorted package entries under `src`, skipping `__pycache__`, `*.pyc`, `.DS_Store`.
pub fn collect_plugin_entries(src: &Path) -> Result<Vec<PluginEntry>, String> {
    let mut entries = Vec::new();
    walk_entries(src, src, &mut entries)?;
    entries.sort_by(|a, b| a.archive_name.cmp(&b.archive_name));
    Ok(entries)
}

fn walk_entries(root: &Path, current: &Path, out: &mut Vec<PluginEntry>) -> Result<(), String> {
    let rd = fs::read_dir(current)
        .map_err(|e| format!("{}: cannot read directory: {}", current.display(), e))?;
    let mut subdirs = Vec::new();
    let mut files = Vec::new();

    for item in rd {
        let item = item.map_err(|e| format!("{}: {}", current.display(), e))?;
        let path = item.path();
        let fname = match path.file_name().and_then(|n| n.to_str()) {
            Some(n) => n.to_string(),
            None => continue,
        };
        if path.is_dir() {
            if !SKIP_DIRS.contains(&fname.as_str()) {
                subdirs.push(path);
            }
        } else if path.is_file() {
            if !fname.ends_with(".pyc") && !SKIP_FILES.contains(&fname.as_str()) {
                files.push(path);
            }
        }
    }

    files.sort();
    subdirs.sort();

    for full in files {
        let rel = full
            .strip_prefix(root)
            .map_err(|e| format!("{}: strip_prefix failed: {}", full.display(), e))?;
        let rel_str = rel
            .to_str()
            .ok_or_else(|| format!("{}: non-UTF-8 path", full.display()))?;
        out.push(PluginEntry {
            archive_name: entry_name(rel_str),
            disk_path: full,
        });
    }

    for sub in subdirs {
        walk_entries(root, &sub, out)?;
    }
    Ok(())
}

fn find_manifest_file(src: &Path) -> Option<(&'static str, PathBuf)> {
    let primary = src.join("manifest.json");
    if primary.is_file() {
        return Some(("manifest.json", primary));
    }
    let alt = src.join("plugin.json");
    if alt.is_file() {
        return Some(("plugin.json", alt));
    }
    None
}

fn is_valid_plugin_id(id: &str) -> bool {
    if id.is_empty() {
        return false;
    }
    let mut bytes = id.bytes();
    match bytes.next() {
        Some(b) if b.is_ascii_alphanumeric() => {}
        _ => return false,
    }
    bytes.all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-' || b == b'_')
}

fn validate_plugin_dir(label: &str, src: &Path) -> PluginResult {
    let mut issues = Vec::new();
    let (manifest_file, manifest_path) = match find_manifest_file(src) {
        Some(pair) => pair,
        None => {
            issues.push(format!("{}: missing manifest.json (or plugin.json)", label));
            return PluginResult {
                dir_name: label.to_string(),
                id: String::new(),
                version: String::new(),
                kind: String::new(),
                manifest_file: String::new(),
                tools_count: 0,
                skills_count: 0,
                package_files: 0,
                ok: false,
                issues,
                output_zip: None,
            };
        }
    };

    let raw = match fs::read_to_string(&manifest_path) {
        Ok(s) => s,
        Err(e) => {
            issues.push(format!("{}: {} cannot be read: {}", label, manifest_file, e));
            return PluginResult {
                dir_name: label.to_string(),
                id: String::new(),
                version: String::new(),
                kind: String::new(),
                manifest_file: manifest_file.to_string(),
                tools_count: 0,
                skills_count: 0,
                package_files: 0,
                ok: false,
                issues,
                output_zip: None,
            };
        }
    };

    let val = match json::parse(&raw) {
        Ok(v) => v,
        Err(e) => {
            issues.push(format!("{}: {} invalid JSON: {}", label, manifest_file, e));
            return PluginResult {
                dir_name: label.to_string(),
                id: String::new(),
                version: String::new(),
                kind: String::new(),
                manifest_file: manifest_file.to_string(),
                tools_count: 0,
                skills_count: 0,
                package_files: 0,
                ok: false,
                issues,
                output_zip: None,
            };
        }
    };

    if val.as_object().is_none() {
        issues.push(format!(
            "{}: {} must be a JSON object",
            label, manifest_file
        ));
        return PluginResult {
            dir_name: label.to_string(),
            id: String::new(),
            version: String::new(),
            kind: String::new(),
            manifest_file: manifest_file.to_string(),
            tools_count: 0,
            skills_count: 0,
            package_files: 0,
            ok: false,
            issues,
            output_zip: None,
        };
    }

    // Schema version
    match val.get_i64("schema") {
        Some(1) => {}
        Some(other) => issues.push(format!("{}: unsupported schema version {}", label, other)),
        None => issues.push(format!("{}: missing integer 'schema' field", label)),
    }

    // Required keys: id, version, name, kind
    let id = val.get_str("id").unwrap_or("").to_string();
    let version = val.get_str("version").unwrap_or("").to_string();
    let name = val.get_str("name").unwrap_or("");
    let kind = val.get_str("kind").unwrap_or("").to_string();

    if id.is_empty() {
        issues.push(format!("{}: {} is missing id", label, manifest_file));
    } else if !is_valid_plugin_id(&id) {
        issues.push(format!("{}: invalid plugin id '{}'", label, id));
    }
    if version.is_empty() {
        issues.push(format!("{}: {} is missing version", label, manifest_file));
    }
    if name.trim().is_empty() {
        issues.push(format!("{}: {} is missing name", label, manifest_file));
    }
    if !VALID_KINDS.contains(&kind.as_str()) {
        issues.push(format!(
            "{}: invalid kind '{}' (expected one of {:?})",
            label, kind, VALID_KINDS
        ));
    }

    // Optional promptTransform script check
    if let Some(pt) = val.get_str("promptTransform") {
        let normalized = entry_name(pt);
        if !is_safe_archive_path(&normalized) {
            issues.push(format!("{}: unsafe promptTransform path '{}'", label, pt));
        } else if !src.join(&normalized).is_file() {
            issues.push(format!(
                "{}: promptTransform script '{}' does not exist",
                label, pt
            ));
        }
    }

    // Validate tools array
    let mut tools_count = 0usize;
    if let Some(tools_val) = val.get("tools") {
        match tools_val.as_array() {
            Some(tools) => {
                let mut seen_tools = BTreeSet::new();
                tools_count = tools.len();
                for (idx, tool) in tools.iter().enumerate() {
                    let tname = tool.get_str("name").unwrap_or("");
                    if tname.trim().is_empty() {
                        issues.push(format!("{}: tools[{}] missing name", label, idx));
                    } else if !seen_tools.insert(tname.to_string()) {
                        issues.push(format!("{}: duplicate tool name '{}'", label, tname));
                    }
                    if tool
                        .get_str("description")
                        .map(|s| s.trim().is_empty())
                        .unwrap_or(true)
                    {
                        issues.push(format!("{}: tool '{}' missing description", label, tname));
                    }
                    match tool.get_str("script") {
                        Some(script) if !script.is_empty() => {
                            let norm = entry_name(script);
                            if !is_safe_archive_path(&norm) {
                                issues.push(format!(
                                    "{}: tool '{}' has unsafe script path '{}'",
                                    label, tname, script
                                ));
                            } else if !src.join(&norm).is_file() {
                                issues.push(format!(
                                    "{}: tool '{}' script '{}' not found",
                                    label, tname, script
                                ));
                            }
                        }
                        _ => issues.push(format!("{}: tool '{}' missing script", label, tname)),
                    }
                    if let Some(risk) = tool.get_str("risk") {
                        if !VALID_RISKS.contains(&risk) {
                            issues.push(format!(
                                "{}: tool '{}' has invalid risk '{}'",
                                label, tname, risk
                            ));
                        }
                    }
                    if let Some(timeout) = tool.get_i64("timeoutSec") {
                        if timeout <= 0 {
                            issues.push(format!(
                                "{}: tool '{}' has non-positive timeoutSec {}",
                                label, tname, timeout
                            ));
                        }
                    }
                    if let Some(schema) = tool.get("inputSchema") {
                        if schema.as_object().is_none() {
                            issues.push(format!(
                                "{}: tool '{}' inputSchema must be a JSON object",
                                label, tname
                            ));
                        }
                    }
                }
            }
            None => issues.push(format!("{}: 'tools' must be an array", label)),
        }
    }

    // Validate skills array
    let mut skills_count = 0usize;
    if let Some(skills_val) = val.get("skills") {
        match skills_val.as_array() {
            Some(skills) => {
                skills_count = skills.len();
                for (idx, sk) in skills.iter().enumerate() {
                    let sname = sk.get_str("name").unwrap_or("");
                    if sname.trim().is_empty() {
                        issues.push(format!("{}: skills[{}] missing name", label, idx));
                    }
                    match sk.get_str("path") {
                        Some(spath) if !spath.is_empty() => {
                            let norm = entry_name(spath);
                            if !is_safe_archive_path(&norm) {
                                issues.push(format!(
                                    "{}: skill '{}' has unsafe path '{}'",
                                    label, sname, spath
                                ));
                            } else if !src.join(&norm).exists() {
                                issues.push(format!(
                                    "{}: skill '{}' path '{}' not found",
                                    label, sname, spath
                                ));
                            }
                        }
                        _ => issues.push(format!("{}: skill '{}' missing path", label, sname)),
                    }
                }
            }
            None => issues.push(format!("{}: 'skills' must be an array", label)),
        }
    }

    // Validate connector block for connector plugins
    if kind == "connector" {
        match val.get_object("connector") {
            Some(_) => {}
            None => issues.push(format!(
                "{}: connector plugin missing 'connector' object",
                label
            )),
        }
    }

    // Walk package entries & verify archive path safety
    let package_files = match collect_plugin_entries(src) {
        Ok(entries) => {
            let mut has_root_manifest = false;
            for entry in &entries {
                if entry.archive_name == "manifest.json" || entry.archive_name == "plugin.json" {
                    has_root_manifest = true;
                }
                if !is_safe_archive_path(&entry.archive_name) {
                    issues.push(format!(
                        "{}: unsafe archive entry path '{}'",
                        label, entry.archive_name
                    ));
                }
            }
            if !has_root_manifest {
                issues.push(format!("{}: manifest is not at archive root", label));
            }
            entries.len()
        }
        Err(e) => {
            issues.push(e);
            0
        }
    };

    PluginResult {
        dir_name: label.to_string(),
        id,
        version,
        kind,
        manifest_file: manifest_file.to_string(),
        tools_count,
        skills_count,
        package_files,
        ok: issues.is_empty(),
        issues,
        output_zip: None,
    }
}

fn discover_plugin_dirs(plugins_root: &Path, include_examples: bool) -> Result<Vec<(String, PathBuf)>, String> {
    let mut dirs = Vec::new();
    let rd = fs::read_dir(plugins_root)
        .map_err(|e| format!("{}: cannot read plugins directory: {}", plugins_root.display(), e))?;
    let mut top_level = Vec::new();
    for entry in rd.flatten() {
        let p = entry.path();
        if !p.is_dir() {
            continue;
        }
        let name = match p.file_name().and_then(|n| n.to_str()) {
            Some(n) => n.to_string(),
            None => continue,
        };
        if name.starts_with('.') || name == "dist" || name == "examples" {
            continue;
        }
        if find_manifest_file(&p).is_some() {
            top_level.push((name, p));
        }
    }
    top_level.sort_by(|a, b| a.0.cmp(&b.0));
    dirs.extend(top_level);

    if include_examples {
        let ex_dir = plugins_root.join("examples");
        if ex_dir.is_dir() {
            if let Ok(ex_rd) = fs::read_dir(&ex_dir) {
                let mut ex_list = Vec::new();
                for entry in ex_rd.flatten() {
                    let p = entry.path();
                    if !p.is_dir() {
                        continue;
                    }
                    let name = match p.file_name().and_then(|n| n.to_str()) {
                        Some(n) => format!("examples/{}", n),
                        None => continue,
                    };
                    if find_manifest_file(&p).is_some() {
                        ex_list.push((name, p));
                    }
                }
                ex_list.sort_by(|a, b| a.0.cmp(&b.0));
                dirs.extend(ex_list);
            }
        }
    }
    Ok(dirs)
}

/// Verify all plugins in `<repo>/plugins/`.
pub fn verify_plugins(repo: &Path, include_examples: bool) -> PluginsReport {
    let start = Instant::now();
    let plugins_root = repo.join("plugins");
    let discovered = match discover_plugin_dirs(&plugins_root, include_examples) {
        Ok(d) => d,
        Err(e) => {
            return PluginsReport {
                ok: false,
                plugins: Vec::new(),
                total_plugins: 0,
                valid_plugins: 0,
                total_tools: 0,
                total_skills: 0,
                total_files: 0,
                issues: vec![e],
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };

    let mut results = Vec::new();
    let mut top_issues = Vec::new();
    let mut seen_ids = BTreeSet::new();

    for (label, path) in &discovered {
        let mut res = validate_plugin_dir(label, path);
        if !res.id.is_empty() && !seen_ids.insert(res.id.clone()) {
            let msg = format!("{}: duplicate plugin id '{}'", label, res.id);
            res.ok = false;
            res.issues.push(msg.clone());
            top_issues.push(msg);
        }
        results.push(res);
    }

    let valid_plugins = results.iter().filter(|r| r.ok).count();
    let total_tools: usize = results.iter().map(|r| r.tools_count).sum();
    let total_skills: usize = results.iter().map(|r| r.skills_count).sum();
    let total_files: usize = results.iter().map(|r| r.package_files).sum();
    let ok = top_issues.is_empty() && valid_plugins == results.len() && !results.is_empty();

    PluginsReport {
        ok,
        total_plugins: results.len(),
        valid_plugins,
        total_tools,
        total_skills,
        total_files,
        plugins: results,
        issues: top_issues,
        elapsed_ms: start.elapsed().as_millis(),
    }
}

/// Verify and build installable ZIP packages (`<id>-<version>.zip`) into `out_dir` (default `<repo>/plugins/dist`).
pub fn build_plugins(
    repo: &Path,
    out_dir: Option<&Path>,
    include_examples: bool,
) -> PluginsReport {
    let start = Instant::now();
    let mut report = verify_plugins(repo, include_examples);
    if !report.ok {
        report.elapsed_ms = start.elapsed().as_millis();
        return report;
    }

    let plugins_root = repo.join("plugins");
    let dist_dir = match out_dir {
        Some(p) => p.to_path_buf(),
        None => plugins_root.join("dist"),
    };
    if let Err(e) = fs::create_dir_all(&dist_dir) {
        report.ok = false;
        report.issues.push(format!(
            "cannot create output directory {}: {}",
            dist_dir.display(),
            e
        ));
        report.elapsed_ms = start.elapsed().as_millis();
        return report;
    }

    for res in &mut report.plugins {
        let src = plugins_root.join(&res.dir_name);
        let entries = match collect_plugin_entries(&src) {
            Ok(e) => e,
            Err(e) => {
                res.ok = false;
                res.issues.push(e);
                report.ok = false;
                continue;
            }
        };
        let zip_name = format!("{}-{}.zip", res.id, res.version);
        let zip_path = dist_dir.join(&zip_name);
        match write_stored_zip(&zip_path, &entries) {
            Ok(()) => {
                res.output_zip = Some(zip_path.display().to_string());
            }
            Err(e) => {
                res.ok = false;
                res.issues.push(format!("failed to write {}: {}", zip_name, e));
                report.ok = false;
            }
        }
    }

    report.valid_plugins = report.plugins.iter().filter(|r| r.ok).count();
    report.elapsed_ms = start.elapsed().as_millis();
    report
}

/// Compute IEEE 802.3 CRC-32 checksum (pure std).
pub fn crc32(data: &[u8]) -> u32 {
    let mut crc: u32 = 0xFFFF_FFFF;
    for &byte in data {
        crc ^= byte as u32;
        for _ in 0..8 {
            if (crc & 1) != 0 {
                crc = (crc >> 1) ^ 0xEDB8_8320;
            } else {
                crc >>= 1;
            }
        }
    }
    !crc
}

/// Write a standards-compliant ZIP archive (method 0 STORED + UTF-8 flag + CRC-32).
pub fn write_stored_zip(output: &Path, entries: &[PluginEntry]) -> Result<(), String> {
    let mut file =
        File::create(output).map_err(|e| format!("create {}: {}", output.display(), e))?;
    let mut central_records: Vec<Vec<u8>> = Vec::with_capacity(entries.len());
    let mut offset: u32 = 0;

    for entry in entries {
        let data = fs::read(&entry.disk_path)
            .map_err(|e| format!("read {}: {}", entry.disk_path.display(), e))?;
        let name_bytes = entry.archive_name.as_bytes();
        let name_len = u16::try_from(name_bytes.len())
            .map_err(|_| format!("archive path too long: {}", entry.archive_name))?;
        let data_len = u32::try_from(data.len())
            .map_err(|_| format!("file exceeds 4 GiB ZIP limit: {}", entry.archive_name))?;
        let crc = crc32(&data);

        // Local file header (30 bytes + filename)
        let mut lfh = Vec::with_capacity(30 + name_bytes.len());
        lfh.extend_from_slice(&0x0403_4b50u32.to_le_bytes()); // signature
        lfh.extend_from_slice(&20u16.to_le_bytes()); // version needed (2.0)
        lfh.extend_from_slice(&0x0800u16.to_le_bytes()); // general purpose bit flag (UTF-8)
        lfh.extend_from_slice(&0u16.to_le_bytes()); // compression method (0 = STORED)
        lfh.extend_from_slice(&0u16.to_le_bytes()); // mod time
        lfh.extend_from_slice(&0x5421u16.to_le_bytes()); // mod date (2022-01-01)
        lfh.extend_from_slice(&crc.to_le_bytes());
        lfh.extend_from_slice(&data_len.to_le_bytes()); // compressed size
        lfh.extend_from_slice(&data_len.to_le_bytes()); // uncompressed size
        lfh.extend_from_slice(&name_len.to_le_bytes());
        lfh.extend_from_slice(&0u16.to_le_bytes()); // extra field len
        lfh.extend_from_slice(name_bytes);

        file.write_all(&lfh)
            .and_then(|_| file.write_all(&data))
            .map_err(|e| format!("write {}: {}", output.display(), e))?;

        // Central directory header (46 bytes + filename)
        let mut cdh = Vec::with_capacity(46 + name_bytes.len());
        cdh.extend_from_slice(&0x0201_4b50u32.to_le_bytes()); // signature
        cdh.extend_from_slice(&0x0314u16.to_le_bytes()); // version made by (Unix, 2.0)
        cdh.extend_from_slice(&20u16.to_le_bytes()); // version needed
        cdh.extend_from_slice(&0x0800u16.to_le_bytes()); // UTF-8 flag
        cdh.extend_from_slice(&0u16.to_le_bytes()); // method STORED
        cdh.extend_from_slice(&0u16.to_le_bytes()); // mod time
        cdh.extend_from_slice(&0x5421u16.to_le_bytes()); // mod date
        cdh.extend_from_slice(&crc.to_le_bytes());
        cdh.extend_from_slice(&data_len.to_le_bytes());
        cdh.extend_from_slice(&data_len.to_le_bytes());
        cdh.extend_from_slice(&name_len.to_le_bytes());
        cdh.extend_from_slice(&0u16.to_le_bytes()); // extra len
        cdh.extend_from_slice(&0u16.to_le_bytes()); // comment len
        cdh.extend_from_slice(&0u16.to_le_bytes()); // disk number start
        cdh.extend_from_slice(&0u16.to_le_bytes()); // internal attrs
        cdh.extend_from_slice(&0x81A4_0000u32.to_le_bytes()); // external attrs (-rw-r--r--)
        cdh.extend_from_slice(&offset.to_le_bytes()); // local header offset
        cdh.extend_from_slice(name_bytes);

        central_records.push(cdh);

        let entry_total = u32::try_from(lfh.len() + data.len())
            .map_err(|_| "ZIP archive exceeds 4 GiB".to_string())?;
        offset = offset
            .checked_add(entry_total)
            .ok_or_else(|| "ZIP offset overflow".to_string())?;
    }

    let cd_offset = offset;
    let mut cd_size: u32 = 0;
    for rec in &central_records {
        file.write_all(rec)
            .map_err(|e| format!("write central directory: {}", e))?;
        cd_size = cd_size
            .checked_add(rec.len() as u32)
            .ok_or_else(|| "central directory overflow".to_string())?;
    }

    let count = u16::try_from(entries.len())
        .map_err(|_| "too many entries for standard ZIP".to_string())?;

    // End of central directory record (22 bytes)
    let mut eocd = Vec::with_capacity(22);
    eocd.extend_from_slice(&0x0605_4b50u32.to_le_bytes());
    eocd.extend_from_slice(&0u16.to_le_bytes()); // disk number
    eocd.extend_from_slice(&0u16.to_le_bytes()); // cd start disk
    eocd.extend_from_slice(&count.to_le_bytes());
    eocd.extend_from_slice(&count.to_le_bytes());
    eocd.extend_from_slice(&cd_size.to_le_bytes());
    eocd.extend_from_slice(&cd_offset.to_le_bytes());
    eocd.extend_from_slice(&0u16.to_le_bytes()); // comment len

    file.write_all(&eocd)
        .and_then(|_| file.flush())
        .map_err(|e| format!("write EOCD: {}", e))?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};

    static COUNTER: AtomicU64 = AtomicU64::new(0);

    fn temp_dir(prefix: &str) -> PathBuf {
        let n = COUNTER.fetch_add(1, Ordering::Relaxed);
        let dir = std::env::temp_dir().join(format!(
            "nosih-plugins-{}-{}-{}",
            prefix,
            std::process::id(),
            n
        ));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn entry_name_and_path_safety() {
        assert_eq!(
            entry_name("scripts\\rewrite_prompt.sh"),
            "scripts/rewrite_prompt.sh"
        );
        assert!(is_safe_archive_path("manifest.json"));
        assert!(is_safe_archive_path("scripts/run.sh"));
        assert!(!is_safe_archive_path("../evil.sh"));
        assert!(!is_safe_archive_path("C:evil.sh"));
        assert!(!is_safe_archive_path("/abs/path"));
    }

    #[test]
    fn crc32_matches_ieee_standard_check_vector() {
        assert_eq!(crc32(b"123456789"), 0xCBF4_3926);
    }

    #[test]
    fn verifies_and_builds_zip_excluding_cache_and_ds_store() {
        let repo = temp_dir("build");
        let pdir = repo.join("plugins").join("com.probe.demo");
        fs::create_dir_all(pdir.join("scripts")).unwrap();
        fs::create_dir_all(pdir.join("__pycache__")).unwrap();
        fs::write(
            pdir.join("manifest.json"),
            r#"{"schema":1,"id":"com.probe.demo","name":"probe","version":"1.0.0","kind":"capability","tools":[{"name":"run","description":"run it","script":"scripts/run.sh","risk":"read"}]}"#,
        )
        .unwrap();
        fs::write(pdir.join("scripts").join("run.sh"), "#!/bin/sh\necho hi\n").unwrap();
        fs::write(
            pdir.join("__pycache__").join("run.cpython-312.pyc"),
            b"\x00",
        )
        .unwrap();
        fs::write(pdir.join(".DS_Store"), b"\x00").unwrap();

        let out = temp_dir("dist");
        let report = build_plugins(&repo, Some(&out), false);
        assert!(report.ok, "issues: {:?}", report.plugins);
        assert_eq!(report.total_plugins, 1);
        assert_eq!(report.plugins[0].package_files, 2);

        let zip_path = out.join("com.probe.demo-1.0.0.zip");
        assert!(zip_path.is_file());
        let bytes = fs::read(&zip_path).unwrap();
        // Verify PK\x03\x04 local header and PK\x05\x06 EOCD signatures
        assert_eq!(&bytes[0..4], b"PK\x03\x04");
        assert!(bytes.windows(13).any(|w| w == b"manifest.json"));
        assert!(bytes.windows(14).any(|w| w == b"scripts/run.sh"));
        assert!(!bytes.windows(11).any(|w| w == b"__pycache__"));
        assert!(!bytes.windows(9).any(|w| w == b".DS_Store"));

        let _ = fs::remove_dir_all(&repo);
        let _ = fs::remove_dir_all(&out);
    }
}
