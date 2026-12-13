//! Rust port of `tools/release/release.py` — release verification for version parity,
//! changelog, Android manifests, license notices, and APK badging/certificate helpers.

use std::collections::BTreeMap;
use std::fs;
use std::path::Path;
use std::time::Instant;

use crate::i18n;
use crate::json::{JsonObjectBuilder, JsonValue};

pub const EXPECTED_PACKAGE: &str = "com.nosih.ai";
pub const RELEASE_CERT_SHA256: &str =
    "83a8dbc6ba68887997fe1842529e879eb68b1c2c39482ced4e3455e0596f27d2";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AppVersionInfo {
    pub application_id: Option<String>,
    pub version_name: String,
    pub version_code: u64,
    pub min_sdk: Option<u32>,
    pub target_sdk: Option<u32>,
    pub compile_sdk: Option<u32>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EngineVersionInfo {
    pub application_id: Option<String>,
    pub version_name: Option<String>,
    pub version_code: Option<u64>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ApkBadging {
    pub package: String,
    pub code: u64,
    pub name: String,
}

#[derive(Debug, Clone)]
pub struct ReleaseCheckReport {
    pub ok: bool,
    pub strict: bool,
    pub app_version: Option<AppVersionInfo>,
    pub engine_version: Option<EngineVersionInfo>,
    pub manifests_checked: usize,
    pub licenses_checked: usize,
    pub changelog_sections: usize,
    pub passed_checks: Vec<String>,
    pub warnings: Vec<String>,
    pub errors: Vec<String>,
    pub elapsed_ms: u128,
}

impl ReleaseCheckReport {
    pub fn to_json(&self) -> JsonValue {
        let app_val = match &self.app_version {
            Some(a) => JsonObjectBuilder::new()
                .opt_str_field("applicationId", a.application_id.clone())
                .str_field("versionName", &a.version_name)
                .int_field("versionCode", a.version_code as i64)
                .opt_int_field("minSdk", a.min_sdk.map(|v| v as i64))
                .opt_int_field("targetSdk", a.target_sdk.map(|v| v as i64))
                .opt_int_field("compileSdk", a.compile_sdk.map(|v| v as i64))
                .build(),
            None => JsonValue::Null,
        };
        let eng_val = match &self.engine_version {
            Some(e) => JsonObjectBuilder::new()
                .opt_str_field("applicationId", e.application_id.clone())
                .opt_str_field("versionName", e.version_name.clone())
                .opt_int_field("versionCode", e.version_code.map(|v| v as i64))
                .build(),
            None => JsonValue::Null,
        };
        let passed: Vec<JsonValue> = self
            .passed_checks
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();
        let warns: Vec<JsonValue> = self
            .warnings
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();
        let errs: Vec<JsonValue> = self
            .errors
            .iter()
            .map(|s| JsonValue::Str(s.clone()))
            .collect();

        JsonObjectBuilder::new()
            .bool_field("ok", self.ok)
            .bool_field("strict", self.strict)
            .field("app", app_val)
            .field("engine", eng_val)
            .int_field("manifestsChecked", self.manifests_checked as i64)
            .int_field("licensesChecked", self.licenses_checked as i64)
            .int_field("changelogSections", self.changelog_sections as i64)
            .int_field("passedCount", self.passed_checks.len() as i64)
            .int_field("warningCount", self.warnings.len() as i64)
            .int_field("errorCount", self.errors.len() as i64)
            .field("passed", JsonValue::Array(passed))
            .field("warnings", JsonValue::Array(warns))
            .field("errors", JsonValue::Array(errs))
            .int_field("elapsedMs", self.elapsed_ms as i64)
            .build()
    }
}

/// Extract quoted string assignment like `versionName = "2.0.0-nosih"`.
fn extract_quoted_assignment(text: &str, key: &str) -> Option<String> {
    for line in text.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix(key) {
            let rest = rest.trim_start();
            if let Some(after_eq) = rest.strip_prefix('=') {
                let val = after_eq.trim();
                if let Some(inner) = val.strip_prefix('"') {
                    if let Some(end) = inner.find('"') {
                        return Some(inner[..end].to_string());
                    }
                }
            }
        }
    }
    None
}

/// Extract unsigned integer assignment like `versionCode = 13`.
fn extract_int_assignment(text: &str, key: &str) -> Option<u64> {
    for line in text.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix(key) {
            let rest = rest.trim_start();
            if let Some(after_eq) = rest.strip_prefix('=') {
                let digits: String = after_eq
                    .trim()
                    .chars()
                    .take_while(|c| c.is_ascii_digit())
                    .collect();
                if !digits.is_empty() {
                    if let Ok(n) = digits.parse::<u64>() {
                        return Some(n);
                    }
                }
            }
        }
    }
    None
}

/// Parse `versionName` and `versionCode` from `app/build.gradle.kts` (mirrors `release.py`).
pub fn read_version(gradle: &str) -> Result<(String, u64), String> {
    let name = extract_quoted_assignment(gradle, "versionName")
        .ok_or_else(|| "versionName not found in app/build.gradle.kts".to_string())?;
    let code = extract_int_assignment(gradle, "versionCode")
        .ok_or_else(|| "versionCode not found in app/build.gradle.kts".to_string())?;
    Ok((name, code))
}

pub fn read_app_version_info(gradle: &str) -> Result<AppVersionInfo, String> {
    let (version_name, version_code) = read_version(gradle)?;
    Ok(AppVersionInfo {
        application_id: extract_quoted_assignment(gradle, "applicationId"),
        version_name,
        version_code,
        min_sdk: extract_int_assignment(gradle, "minSdk").map(|v| v as u32),
        target_sdk: extract_int_assignment(gradle, "targetSdk").map(|v| v as u32),
        compile_sdk: extract_int_assignment(gradle, "compileSdk").map(|v| v as u32),
    })
}

/// Parse `buildConfigField("String", "VERSION_NAME", "\"...\"")` and `VERSION_CODE` from `nosih-engine/build.gradle.kts`.
pub fn read_engine_version_info(gradle: &str) -> EngineVersionInfo {
    let mut app_id = None;
    let mut ver_name = None;
    let mut ver_code = None;

    for line in gradle.lines() {
        let t = line.trim();
        if !t.starts_with("buildConfigField(") {
            continue;
        }
        if t.contains("\"APPLICATION_ID\"") {
            app_id = extract_escaped_buildconfig_str(t);
        } else if t.contains("\"VERSION_NAME\"") {
            ver_name = extract_escaped_buildconfig_str(t);
        } else if t.contains("\"VERSION_CODE\"") {
            ver_code = extract_buildconfig_int(t);
        }
    }

    EngineVersionInfo {
        application_id: app_id,
        version_name: ver_name,
        version_code: ver_code,
    }
}

fn extract_escaped_buildconfig_str(line: &str) -> Option<String> {
    let start = line.find("\\\"")? + 2;
    let rest = &line[start..];
    let end = rest.find("\\\"")?;
    Some(rest[..end].to_string())
}

fn extract_buildconfig_int(line: &str) -> Option<u64> {
    // Expects: buildConfigField("int", "VERSION_CODE", "60")
    let after_key = line.split("\"VERSION_CODE\"").nth(1)?;
    let quote_start = after_key.find('"')? + 1;
    let rest = &after_key[quote_start..];
    let quote_end = rest.find('"')?;
    rest[..quote_end].trim().parse::<u64>().ok()
}

/// Parse semantic core tuple `(major, minor, patch)` from `1.2.3` or `1.2.3-suffix`.
pub fn parse_semver_core(version: &str) -> Result<(u64, u64, u64), String> {
    let core = version.split('-').next().unwrap_or(version);
    let parts: Vec<&str> = core.split('.').collect();
    if parts.len() != 3 {
        return Err(format!("version must look like 1.2.3, got '{}'", version));
    }
    let major = parts[0]
        .parse::<u64>()
        .map_err(|_| format!("invalid major version in '{}'", version))?;
    let minor = parts[1]
        .parse::<u64>()
        .map_err(|_| format!("invalid minor version in '{}'", version))?;
    let patch = parts[2]
        .parse::<u64>()
        .map_err(|_| format!("invalid patch version in '{}'", version))?;
    Ok((major, minor, patch))
}

/// Compute next patch version (`1.2.3` -> `1.2.4`, `2.0.0-nosih` -> `2.0.1-nosih`).
pub fn next_version(version: &str) -> Result<String, String> {
    let (major, minor, patch) = parse_semver_core(version)?;
    let suffix = version
        .find('-')
        .map(|i| &version[i..])
        .unwrap_or("");
    Ok(format!("{}.{}.{}{}", major, minor, patch + 1, suffix))
}

/// Bump `versionName` and increment `versionCode` by 1 in Gradle script text.
pub fn bump_gradle(gradle: &str, new_version: &str) -> Result<(String, u64), String> {
    let (current, code) = read_version(gradle)?;
    let cur_tuple = parse_semver_core(&current)?;
    let new_tuple = parse_semver_core(new_version)?;
    if new_tuple <= cur_tuple {
        return Err(format!(
            "{} is not newer than the current {}",
            new_version, current
        ));
    }
    let old_name_needle = format!("versionName = \"{}\"", current);
    let new_name_repl = format!("versionName = \"{}\"", new_version);
    let old_code_needle = format!("versionCode = {}", code);
    let new_code_repl = format!("versionCode = {}", code + 1);
    let text = gradle
        .replacen(&old_name_needle, &new_name_repl, 1)
        .replacen(&old_code_needle, &new_code_repl, 1);
    Ok((text, code + 1))
}

pub fn apk_names(version: &str) -> Vec<String> {
    vec![
        format!("NOSIH-v{}.apk", version),
        format!("NOSIH-v{}-arm64.apk", version),
    ]
}

/// Parse `aapt2 dump badging` package line.
pub fn parse_badging(text: &str) -> Result<ApkBadging, String> {
    for line in text.lines() {
        if let Some(rest) = line.strip_prefix("package:") {
            let pkg = extract_single_quoted(rest, "name=")?;
            let code_str = extract_single_quoted(rest, "versionCode=")?;
            let name = extract_single_quoted(rest, "versionName=")?;
            let code = code_str
                .parse::<u64>()
                .map_err(|_| "invalid versionCode in aapt2 badging".to_string())?;
            return Ok(ApkBadging {
                package: pkg,
                code,
                name,
            });
        }
    }
    Err("cannot read package info from aapt2 output".to_string())
}

fn extract_single_quoted(haystack: &str, key: &str) -> Result<String, String> {
    let idx = haystack
        .find(key)
        .ok_or_else(|| format!("missing {} in badging", key))?;
    let after = &haystack[idx + key.len()..];
    let inner = after
        .strip_prefix('\'')
        .ok_or_else(|| format!("expected opening quote for {}", key))?;
    let end = inner
        .find('\'')
        .ok_or_else(|| format!("expected closing quote for {}", key))?;
    Ok(inner[..end].to_string())
}

/// Parse `apksigner verify --print-certs` SHA-256 certificate digests.
pub fn parse_certs(text: &str) -> Vec<String> {
    let mut certs = Vec::new();
    let marker = "certificate SHA-256 digest: ";
    for line in text.lines() {
        if line.contains("Signer #") {
            if let Some(idx) = line.find(marker) {
                let digest = line[idx + marker.len()..].trim();
                if digest.len() == 64 && digest.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
                {
                    certs.push(digest.to_string());
                }
            }
        }
    }
    certs
}

/// Parse Java `.properties` key=value lines.
pub fn read_properties(text: &str) -> BTreeMap<String, String> {
    let mut props = BTreeMap::new();
    for line in text.lines() {
        let t = line.trim();
        if t.is_empty() || t.starts_with('#') {
            continue;
        }
        if let Some((k, v)) = t.split_once('=') {
            props.insert(k.trim().to_string(), v.trim().to_string());
        }
    }
    props
}

/// Run comprehensive static release readiness checks on a NOSIH repository.
pub fn run_release_check(repo: &Path, strict: bool) -> ReleaseCheckReport {
    let start = Instant::now();
    let mut passed = Vec::new();
    let mut warnings = Vec::new();
    let mut errors = Vec::new();

    // 1. Check app/build.gradle.kts
    let app_gradle_path = repo.join("app").join("build.gradle.kts");
    let app_version = match fs::read_to_string(&app_gradle_path) {
        Ok(text) => match read_app_version_info(&text) {
            Ok(info) => {
                if info.application_id.as_deref() == Some(EXPECTED_PACKAGE) {
                    passed.push(format!("app applicationId = {}", EXPECTED_PACKAGE));
                } else {
                    errors.push(format!(
                        "app/build.gradle.kts applicationId is {:?}, expected '{}'",
                        info.application_id, EXPECTED_PACKAGE
                    ));
                }
                if parse_semver_core(&info.version_name).is_ok() {
                    passed.push(format!(
                        "app versionName = {} (versionCode = {})",
                        info.version_name, info.version_code
                    ));
                } else {
                    errors.push(format!(
                        "app/build.gradle.kts has non-semver versionName '{}'",
                        info.version_name
                    ));
                }
                if let (Some(min_s), Some(tgt_s), Some(cmp_s)) =
                    (info.min_sdk, info.target_sdk, info.compile_sdk)
                {
                    if min_s <= tgt_s && tgt_s <= cmp_s {
                        passed.push(format!(
                            "SDK levels valid (min={}, target={}, compile={})",
                            min_s, tgt_s, cmp_s
                        ));
                    } else {
                        errors.push(format!(
                            "invalid SDK levels: min={}, target={}, compile={}",
                            min_s, tgt_s, cmp_s
                        ));
                    }
                }
                Some(info)
            }
            Err(e) => {
                errors.push(e);
                None
            }
        },
        Err(e) => {
            errors.push(format!("cannot read app/build.gradle.kts: {}", e));
            None
        }
    };

    // 2. Check nosih-engine/build.gradle.kts parity
    let engine_gradle_path = repo.join("nosih-engine").join("build.gradle.kts");
    let engine_version = if engine_gradle_path.is_file() {
        match fs::read_to_string(&engine_gradle_path) {
            Ok(text) => {
                let eng = read_engine_version_info(&text);
                if let Some(ref app) = app_version {
                    if eng.application_id == app.application_id {
                        passed.push("nosih-engine APPLICATION_ID matches app".to_string());
                    } else {
                        errors.push(format!(
                            "APPLICATION_ID mismatch: app={:?} vs nosih-engine={:?}",
                            app.application_id, eng.application_id
                        ));
                    }
                    if eng.version_name.as_deref() == Some(app.version_name.as_str()) {
                        passed.push(format!(
                            "nosih-engine VERSION_NAME matches app ({})",
                            app.version_name
                        ));
                    } else {
                        errors.push(format!(
                            "VERSION_NAME mismatch: app={} vs nosih-engine={:?}",
                            app.version_name, eng.version_name
                        ));
                    }
                    if eng.version_code == Some(app.version_code) {
                        passed.push(format!(
                            "nosih-engine VERSION_CODE matches app ({})",
                            app.version_code
                        ));
                    } else {
                        let msg = format!(
                            "versionCode drift between :app ({}) and :nosih-engine ({:?})",
                            app.version_code, eng.version_code
                        );
                        if strict {
                            errors.push(msg);
                        } else {
                            warnings.push(msg);
                        }
                    }
                }
                Some(eng)
            }
            Err(e) => {
                errors.push(format!("cannot read nosih-engine/build.gradle.kts: {}", e));
                None
            }
        }
    } else {
        None
    };

    // 3. Check CHANGELOG.md
    let changelog_path = repo.join("CHANGELOG.md");
    let mut changelog_sections = 0usize;
    match fs::read_to_string(&changelog_path) {
        Ok(text) => {
            if text.trim().is_empty() {
                errors.push("CHANGELOG.md is empty".to_string());
            } else {
                let headings: Vec<&str> = text
                    .lines()
                    .filter(|l| l.starts_with("## ["))
                    .collect();
                changelog_sections = headings.len();
                if headings.is_empty() {
                    errors.push("CHANGELOG.md has no '## [version]' sections".to_string());
                } else {
                    passed.push(format!(
                        "CHANGELOG.md present with {} release sections",
                        changelog_sections
                    ));
                    if let Some(ref app) = app_version {
                        let ver_marker = format!("## [{}]", app.version_name);
                        let core_ver = app.version_name.split('-').next().unwrap_or(&app.version_name);
                        let core_marker = format!("## [{}]", core_ver);
                        if headings
                            .iter()
                            .any(|h| h.starts_with(&ver_marker) || h.starts_with(&core_marker))
                        {
                            passed.push(format!(
                                "CHANGELOG.md contains entry for {}",
                                app.version_name
                            ));
                        } else {
                            let msg = format!(
                                "CHANGELOG.md does not yet list a released section for {} (only [Unreleased] / earlier tags)",
                                app.version_name
                            );
                            if strict {
                                errors.push(msg);
                            } else {
                                warnings.push(msg);
                            }
                        }
                    }
                }
            }
        }
        Err(e) => errors.push(format!("CHANGELOG.md missing or unreadable: {}", e)),
    }

    // 4. Validate all AndroidManifest.xml files across modules
    let manifest_rel_paths = [
        "app/src/main/AndroidManifest.xml",
        "nosih-engine/src/main/AndroidManifest.xml",
        "mft-sdk/src/main/AndroidManifest.xml",
        "nosih-engine/src/androidTest/AndroidManifest.xml",
    ];
    let mut manifests_checked = 0usize;
    for rel in &manifest_rel_paths {
        let p = repo.join(rel);
        if !p.is_file() {
            if rel.contains("androidTest") {
                continue;
            }
            errors.push(format!("missing required manifest: {}", rel));
            continue;
        }
        manifests_checked += 1;
        match fs::read_to_string(&p) {
            Ok(xml) => match i18n::parse_xml(&xml) {
                Ok(root) if root.tag == "manifest" => {
                    passed.push(format!("{} is well-formed XML", rel));
                }
                Ok(root) => {
                    errors.push(format!(
                        "{}: expected <manifest> root, got <{}>",
                        rel, root.tag
                    ));
                }
                Err(e) => errors.push(format!("{}: XML error: {}", rel, e)),
            },
            Err(e) => errors.push(format!("{}: cannot read: {}", rel, e)),
        }
    }

    // 5. Verify license & third-party notice files
    let required_licenses = [
        "LICENSE",
        "THIRD_PARTY_NOTICES.md",
        "licenses/THIRD_PARTY_NOTICES.md",
        "licenses/GPL-2.0.txt",
        "licenses/GPL-3.0.txt",
        "licenses/LGPL-3.0.txt",
    ];
    let optional_licenses = ["LICENSE-MOBILEFINETUNER"];
    let mut licenses_checked = 0usize;

    for rel in &required_licenses {
        let p = repo.join(rel);
        match fs::metadata(&p) {
            Ok(meta) if meta.is_file() && meta.len() > 0 => {
                licenses_checked += 1;
                passed.push(format!("{} present ({} bytes)", rel, meta.len()));
            }
            _ => errors.push(format!("missing or empty license/notice file: {}", rel)),
        }
    }
    for rel in &optional_licenses {
        let p = repo.join(rel);
        if let Ok(meta) = fs::metadata(&p) {
            if meta.is_file() && meta.len() > 0 {
                licenses_checked += 1;
                passed.push(format!("{} present ({} bytes)", rel, meta.len()));
            }
        }
    }

    let ok = errors.is_empty();
    ReleaseCheckReport {
        ok,
        strict,
        app_version,
        engine_version,
        manifests_checked,
        licenses_checked,
        changelog_sections,
        passed_checks: passed,
        warnings,
        errors,
        elapsed_ms: start.elapsed().as_millis(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_and_bumps_gradle_version() {
        let sample = r#"
android {
    defaultConfig {
        applicationId = "com.nosih.ai"
        minSdk = 30
        targetSdk = 36
        versionCode = 13
        versionName = "2.0.0-nosih"
    }
}
"#;
        let (name, code) = read_version(sample).unwrap();
        assert_eq!(name, "2.0.0-nosih");
        assert_eq!(code, 13);
        assert_eq!(next_version(&name).unwrap(), "2.0.1-nosih");

        let (bumped, new_code) = bump_gradle(sample, "2.0.1-nosih").unwrap();
        assert_eq!(new_code, 14);
        assert!(bumped.contains("versionCode = 14"));
        assert!(bumped.contains("versionName = \"2.0.1-nosih\""));
        assert!(bump_gradle(sample, "1.9.9").is_err());
    }

    #[test]
    fn parses_aapt2_badging_and_apksigner_certs() {
        let badging = "package: name='com.nosih.ai' versionCode='13' versionName='2.0.0-nosih' platformBuildVersionName='16'\n";
        let parsed = parse_badging(badging).unwrap();
        assert_eq!(parsed.package, "com.nosih.ai");
        assert_eq!(parsed.code, 13);
        assert_eq!(parsed.name, "2.0.0-nosih");

        let signer_out = format!(
            "Signer #1 certificate DN: CN=NOSIH\nSigner #1 certificate SHA-256 digest: {}\n",
            RELEASE_CERT_SHA256
        );
        assert_eq!(parse_certs(&signer_out), vec![RELEASE_CERT_SHA256.to_string()]);
    }

    #[test]
    fn reads_properties_file() {
        let props = read_properties("# comment\nsdk.dir=/opt/android-sdk\nfoo = bar\n");
        assert_eq!(
            props.get("sdk.dir").map(|s| s.as_str()),
            Some("/opt/android-sdk")
        );
        assert_eq!(props.get("foo").map(|s| s.as_str()), Some("bar"));
    }
}
