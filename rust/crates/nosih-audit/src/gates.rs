use std::collections::{BTreeMap, HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};

use nosih_common::json::JsonValue;
use nosih_common::parallel::par_map;
use nosih_common::timing::Timer;
use nosih_common::walker::{count_all_files_unfiltered, walk_files_excluding_exts, walk_files_with_options, WalkOptions};

use crate::lexer::{
    check_delimiters_and_strings, extract_internal_imports, extract_package,
    extract_top_level_symbols, strip_comments_preserving_strings,
};
use crate::xml::parse_xml;

const SKIP_EXTS: &[&str] = &[
    "aar", "so", "xz", "png", "jpg", "jpeg", "webp", "ogg", "wav", "ttf", "otf", "zip", "bin",
    "onnx", "gif", "ico", "jar", "class", "pdf", "apk",
];

#[derive(Debug, Clone)]
pub struct GateReport {
    pub id: String,
    pub label: String,
    pub passed: bool,
    pub detail: String,
}

#[derive(Debug, Clone)]
pub struct AuditReport {
    pub repo: String,
    pub passed: bool,
    pub gates_passed: usize,
    pub total_gates: usize,
    pub elapsed_ms: f64,
    pub gates: Vec<GateReport>,
    pub errors: Vec<String>,
}

impl AuditReport {
    pub fn to_json(&self) -> JsonValue {
        let mut root = JsonValue::object();
        root.insert("repo".to_string(), JsonValue::from_str_val(&self.repo));
        root.insert("passed".to_string(), JsonValue::Bool(self.passed));
        root.insert("gates_passed".to_string(), JsonValue::from_usize(self.gates_passed));
        root.insert("total_gates".to_string(), JsonValue::from_usize(self.total_gates));
        root.insert("error_count".to_string(), JsonValue::from_usize(self.errors.len()));
        root.insert(
            "elapsed_ms".to_string(),
            JsonValue::Number((self.elapsed_ms * 1000.0).round() / 1000.0),
        );

        let gate_arr: Vec<JsonValue> = self
            .gates
            .iter()
            .map(|g| {
                let mut m = JsonValue::object();
                m.insert("id".to_string(), JsonValue::from_str_val(&g.id));
                m.insert("label".to_string(), JsonValue::from_str_val(&g.label));
                m.insert("passed".to_string(), JsonValue::Bool(g.passed));
                m.insert("detail".to_string(), JsonValue::from_str_val(&g.detail));
                JsonValue::Object(m)
            })
            .collect();
        root.insert("gates".to_string(), JsonValue::Array(gate_arr));

        let err_arr: Vec<JsonValue> = self
            .errors
            .iter()
            .map(|e| JsonValue::from_str_val(e))
            .collect();
        root.insert("errors".to_string(), JsonValue::Array(err_arr));

        JsonValue::Object(root)
    }
}

#[inline]
fn is_word_byte(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

/// Checks whether `needle` occurs in `haystack` with ASCII word boundaries on both sides.
pub fn contains_word_bounded(haystack: &str, needle: &str) -> bool {
    find_word_bounded(haystack, needle, 0).is_some()
}

fn find_word_bounded(haystack: &str, needle: &str, mut from: usize) -> Option<usize> {
    let hb = haystack.as_bytes();
    let nlen = needle.len();
    while from <= hb.len() {
        let pos = match haystack[from..].find(needle) {
            Some(rel) => from + rel,
            None => return None,
        };
        let left_ok = pos == 0 || !is_word_byte(hb[pos - 1]);
        let right_pos = pos + nlen;
        let right_ok = right_pos == hb.len() || !is_word_byte(hb[right_pos]);
        if left_ok && right_ok {
            return Some(pos);
        }
        from = pos + 1;
    }
    None
}

/// Checks `(?<!github\.)\bcom/wangzan101/mika\b`.
fn has_stale_mika_slash(txt: &str) -> bool {
    let needle = "com/wangzan101/mika";
    let mut from = 0;
    while let Some(pos) = find_word_bounded(txt, needle, from) {
        let preceded_by_github = pos >= 7 && &txt.as_bytes()[pos - 7..pos] == b"github.";
        if !preceded_by_github {
            return true;
        }
        from = pos + 1;
    }
    false
}

/// Checks `\b(com\.phoneuse|PhoneUse|com\.mobilefinetuner|MOSAIC)\b` (excluding `OpenPhoneUse`).
fn find_app_legacy_identifiers(txt: &str) -> Vec<&'static str> {
    let mut hits = Vec::new();
    for &pat in &["com.phoneuse", "PhoneUse", "com.mobilefinetuner", "MOSAIC"] {
        let mut from = 0;
        while let Some(pos) = find_word_bounded(txt, pat, from) {
            hits.push(pat);
            from = pos + pat.len();
        }
    }
    hits
}

/// Checks `\b(com\.nosih\.mika|MikaApp|IMikaShell|nosih-mika)\b`.
fn find_stale_rebrand(txt: &str) -> Option<&'static str> {
    for &pat in &["com.nosih.mika", "MikaApp", "IMikaShell", "nosih-mika"] {
        if contains_word_bounded(txt, pat) {
            return Some(pat);
        }
    }
    None
}

fn rel_path_str(path: &Path, root: &Path) -> String {
    path.strip_prefix(root)
        .unwrap_or(path)
        .to_string_lossy()
        .replace('\\', "/")
}

fn read_lossy(path: &Path) -> Option<String> {
    fs::read(path)
        .ok()
        .map(|bytes| String::from_utf8_lossy(&bytes).into_owned())
}

struct SourceFileTask {
    ss_idx: usize,
    ss_name: &'static str,
    mod_name: &'static str,
    is_main: bool,
    path: PathBuf,
    rel: String,
    expected_pkg: String,
    stem: String,
    is_kt: bool,
    is_aidl: bool,
}

struct ParsedSourceFile {
    ss_idx: usize,
    ss_name: &'static str,
    mod_name: &'static str,
    is_main: bool,
    rel: String,
    expected_pkg: String,
    actual_pkg: String,
    stem: String,
    all_syms: HashSet<String>,
    public_syms: HashSet<String>,
    types_only: HashSet<String>,
    internal_imports: Vec<String>,
    lexer_errors: Vec<String>,
    checked_lexer: bool,
}

/// Runs all 18 Deep 4-Module Codebase Audit Gates against `repo_root`.
pub fn run_audit(repo_root: &Path) -> AuditReport {
    let timer = Timer::start();
    let mut errors: Vec<String> = Vec::new();
    let mut gates: Vec<GateReport> = Vec::new();

    // =========================================================================
    // Gate 1 & Gate 18 file collection (parallel scan)
    // =========================================================================
    let gate1_dirs = [
        "app/src",
        "nosih-core/src",
        "nosih-engine/src",
        "mft-sdk/src",
        "companions",
        "tools",
        "plugins",
        "eval",
    ];

    let mut scan_files: Vec<(String, PathBuf, String, String)> = Vec::new();
    let walk_opts = WalkOptions::default();
    for scan_dir in &gate1_dirs {
        let full_dir = repo_root.join(scan_dir);
        if !full_dir.is_dir() {
            continue;
        }
        if let Ok(files) = walk_files_excluding_exts(&full_dir, &walk_opts, SKIP_EXTS) {
            for fp in files {
                let ext = fp
                    .extension()
                    .and_then(|e| e.to_str())
                    .map(|s| s.to_ascii_lowercase())
                    .unwrap_or_default();
                let rel = rel_path_str(&fp, repo_root);
                scan_files.push(((*scan_dir).to_string(), fp, rel, ext));
            }
        }
    }

    // Scan Gate 1 and Gate 18 simultaneously in parallel over all scanned files!
    let scan_results = par_map(&scan_files, |(scan_dir, fp, rel, ext)| {
        let mut g1_errs: Vec<String> = Vec::new();
        let mut g1_leaks = 0usize;
        let mut g18_err: Option<String> = None;

        let txt = match read_lossy(fp) {
            Some(t) => t,
            None => return (g1_leaks, g1_errs, g18_err),
        };

        if contains_word_bounded(&txt, "com.wangzan101.mika") || has_stale_mika_slash(&txt) {
            g1_leaks += 1;
            g1_errs.push(format!("{}: Stale Mika upstream package path detected", rel));
        }

        if (scan_dir == "app/src" || scan_dir == "mft-sdk/src")
            && matches!(ext.as_str(), "kt" | "java" | "xml" | "cpp" | "h")
        {
            for hit in find_app_legacy_identifiers(&txt) {
                g1_leaks += 1;
                g1_errs.push(format!("{}: Legacy identifier '{}'", rel, hit));
            }
        }

        if scan_dir != "eval" {
            if let Some(stale) = find_stale_rebrand(&txt) {
                g18_err = Some(format!("{}: Stale legacy module/symbol '{}'", rel, stale));
            }
        }

        (g1_leaks, g1_errs, g18_err)
    });

    let mut leak_hits = 0usize;
    let mut rebrand_leaks = 0usize;
    let mut gate18_errors: Vec<String> = Vec::new();
    for (g1_l, g1_e, g18_e) in scan_results {
        leak_hits += g1_l;
        errors.extend(g1_e);
        if let Some(e) = g18_e {
            rebrand_leaks += 1;
            gate18_errors.push(e);
        }
    }
    gates.push(GateReport {
        id: "1/18".to_string(),
        label: "Brand & package leak scan across all 4 modules + ecosystem".to_string(),
        passed: leak_hits == 0,
        detail: format!("{} leaks", leak_hits),
    });

    // =========================================================================
    // Gates 2, 3, 4, 5, 6: Collect all Kotlin/Java/AIDL files & parse in parallel
    // =========================================================================
    let source_sets: &[(&str, &str)] = &[
        ("app:main", "app/src/main/java"),
        ("app:test", "app/src/test/java"),
        ("nosih-core:main", "nosih-core/src/main/kotlin"),
        ("nosih-core:test", "nosih-core/src/test/kotlin"),
        ("nosih-core:testFixtures", "nosih-core/src/testFixtures/kotlin"),
        ("nosih-engine:main", "nosih-engine/src/main/java"),
        ("nosih-engine:test", "nosih-engine/src/test/java"),
        ("nosih-engine:androidTest", "nosih-engine/src/androidTest/java"),
        ("nosih-engine:aidl", "nosih-engine/src/main/aidl"),
        ("mft-sdk:main", "mft-sdk/src/main/java"),
        ("mft-sdk:androidTest", "mft-sdk/src/androidTest/java"),
    ];

    let sorted_opts = WalkOptions::sorted();
    let mut source_tasks: Vec<SourceFileTask> = Vec::with_capacity(4096);

    for (ss_idx, &(ss_name, rel_root)) in source_sets.iter().enumerate() {
        let abs_root = repo_root.join(rel_root);
        if !abs_root.is_dir() {
            continue;
        }
        let mod_name = ss_name.split(':').next().unwrap_or("");
        let is_main = ss_name.ends_with(":main") || ss_name.ends_with(":aidl");
        if let Ok(files) = walk_files_with_options(&abs_root, &sorted_opts) {
            for fp in files {
                let is_kt;
                let is_aidl;
                {
                    let ext = fp.extension().and_then(|e| e.to_str()).unwrap_or("");
                    if ext != "kt" && ext != "java" && ext != "aidl" {
                        continue;
                    }
                    is_kt = ext == "kt";
                    is_aidl = ext == "aidl";
                }
                let rel = rel_path_str(&fp, repo_root);
                let rel_from_ss = fp.strip_prefix(&abs_root).unwrap_or(&fp);
                let expected_pkg = rel_from_ss
                    .parent()
                    .map(|p| {
                        let s = p.to_string_lossy().replace('\\', "/");
                        if s == "." {
                            String::new()
                        } else {
                            s.replace('/', ".")
                        }
                    })
                    .unwrap_or_default();
                let stem = fp
                    .file_stem()
                    .and_then(|s| s.to_str())
                    .unwrap_or("")
                    .to_string();
                source_tasks.push(SourceFileTask {
                    ss_idx,
                    ss_name,
                    mod_name,
                    is_main,
                    path: fp,
                    rel,
                    expected_pkg,
                    stem,
                    is_kt,
                    is_aidl,
                });
            }
        }
    }

    let parsed_files: Vec<ParsedSourceFile> = par_map(&source_tasks, |task| {
        let txt = read_lossy(&task.path).unwrap_or_default();
        let actual_pkg = extract_package(&txt);
        let cleaned = strip_comments_preserving_strings(&txt, task.is_kt);
        let mut syms = extract_top_level_symbols(&cleaned, task.is_kt);
        syms.all_syms.insert(task.stem.clone());
        syms.public_syms.insert(task.stem.clone());

        let internal_imports = if task.is_main {
            extract_internal_imports(&cleaned)
        } else {
            Vec::new()
        };

        let (checked_lexer, lexer_errors) = if task.is_aidl {
            (false, Vec::new())
        } else {
            (true, check_delimiters_and_strings(&task.rel, &txt, task.is_kt))
        };

        ParsedSourceFile {
            ss_idx: task.ss_idx,
            ss_name: task.ss_name,
            mod_name: task.mod_name,
            is_main: task.is_main,
            rel: task.rel.clone(),
            expected_pkg: task.expected_pkg.clone(),
            actual_pkg,
            stem: task.stem.clone(),
            all_syms: syms.all_syms,
            public_syms: syms.public_syms,
            types_only: syms.types_only,
            internal_imports,
            lexer_errors,
            checked_lexer,
        }
    });

    let total_src_files = parsed_files.len();
    let mut pkg_parity_errors = 0usize;
    let mut dup_hits = 0usize;

    let mut all_symbols_by_fqn: HashMap<String, String> = HashMap::with_capacity(16384);
    let mut public_by_module: HashMap<&str, HashSet<String>> = HashMap::new();
    let mut all_by_module: HashMap<&str, HashSet<String>> = HashMap::new();
    let mut all_pkgs_by_module: HashMap<&str, HashSet<String>> = HashMap::new();
    for m in &["app", "nosih-core", "nosih-engine", "mft-sdk"] {
        public_by_module.insert(*m, HashSet::new());
        all_by_module.insert(*m, HashSet::new());
        all_pkgs_by_module.insert(*m, HashSet::new());
    }

    let mut seen_types_per_ss: Vec<HashMap<(String, String), String>> =
        (0..source_sets.len()).map(|_| HashMap::new()).collect();

    for rec in &parsed_files {
        let _ = &rec.stem;
        if rec.actual_pkg != rec.expected_pkg {
            pkg_parity_errors += 1;
            errors.push(format!(
                "[{}] {}: package '{}' != directory '{}'",
                rec.ss_name, rec.rel, rec.actual_pkg, rec.expected_pkg
            ));
        }

        if rec.is_main {
            if let Some(pkgs) = all_pkgs_by_module.get_mut(rec.mod_name) {
                pkgs.insert(rec.actual_pkg.clone());
            }
            for s in &rec.all_syms {
                let fqn = if rec.actual_pkg.is_empty() {
                    s.clone()
                } else {
                    format!("{}.{}", rec.actual_pkg, s)
                };
                all_symbols_by_fqn.insert(fqn.clone(), rec.rel.clone());
                if let Some(set) = all_by_module.get_mut(rec.mod_name) {
                    set.insert(fqn);
                }
            }
            for s in &rec.public_syms {
                let fqn = if rec.actual_pkg.is_empty() {
                    s.clone()
                } else {
                    format!("{}.{}", rec.actual_pkg, s)
                };
                if let Some(set) = public_by_module.get_mut(rec.mod_name) {
                    set.insert(fqn);
                }
            }
        } else {
            for s in &rec.all_syms {
                let fqn = if rec.actual_pkg.is_empty() {
                    s.clone()
                } else {
                    format!("{}.{}", rec.actual_pkg, s)
                };
                if let Some(set) = all_by_module.get_mut(rec.mod_name) {
                    set.insert(fqn);
                }
            }
        }

        let seen_ss = &mut seen_types_per_ss[rec.ss_idx];
        for t in &rec.types_only {
            let key = (rec.actual_pkg.clone(), t.clone());
            if let Some(prev_rel) = seen_ss.get(&key) {
                dup_hits += 1;
                errors.push(format!(
                    "[{}] Duplicate top-level type '{}.{}' in {} and {}",
                    rec.ss_name, rec.actual_pkg, t, rec.rel, prev_rel
                ));
            } else {
                seen_ss.insert(key, rec.rel.clone());
            }
        }
    }

    // Generated BuildConfig, R, and INosihShell symbols
    for &(mod_name, ns_pkg) in &[
        ("app", "com.nosih"),
        ("nosih-engine", "com.nosih.engine"),
        ("mft-sdk", "com.nosih.mft"),
    ] {
        for gen in &["R", "BuildConfig"] {
            let fqn = format!("{}.{}", ns_pkg, gen);
            all_by_module
                .entry(mod_name)
                .or_default()
                .insert(fqn.clone());
            public_by_module
                .entry(mod_name)
                .or_default()
                .insert(fqn.clone());
            all_symbols_by_fqn.insert(fqn, format!("<generated:{}>", mod_name));
        }
    }
    all_by_module
        .entry("nosih-engine")
        .or_default()
        .insert("com.nosih.engine.shell.INosihShell".to_string());
    public_by_module
        .entry("nosih-engine")
        .or_default()
        .insert("com.nosih.engine.shell.INosihShell".to_string());

    gates.push(GateReport {
        id: "2/18".to_string(),
        label: "Package-to-dir parity verified".to_string(),
        passed: pkg_parity_errors == 0,
        detail: format!("{} Kotlin/Java/AIDL files across 4 modules", total_src_files),
    });
    gates.push(GateReport {
        id: "3/18".to_string(),
        label: "Duplicate top-level type check".to_string(),
        passed: dup_hits == 0,
        detail: format!("{} duplicates", dup_hits),
    });

    // =========================================================================
    // Gate 4: Internal com.nosih.* import resolution across all 4 modules
    // =========================================================================
    // Pre-compute package prefixes for O(1) wildcard resolution!
    let mut wildcard_prefixes_by_mod: HashMap<&str, HashSet<String>> = HashMap::new();
    for (&m, syms) in &all_by_module {
        let mut prefixes = all_pkgs_by_module.get(m).cloned().unwrap_or_default();
        for sym in syms {
            let mut idx = sym.len();
            while let Some(dot) = sym[..idx].rfind('.') {
                prefixes.insert(sym[..dot].to_string());
                idx = dot;
            }
        }
        wildcard_prefixes_by_mod.insert(m, prefixes);
    }

    let visible_deps = |m: &str| -> &'static [&'static str] {
        match m {
            "app" => &["app", "nosih-core", "nosih-engine", "mft-sdk"],
            "nosih-engine" => &["nosih-engine", "nosih-core"],
            "nosih-core" => &["nosih-core"],
            "mft-sdk" => &["mft-sdk"],
            _ => &[],
        }
    };

    let mut internal_imports = 0usize;
    let mut cross_mod_checks = 0usize;
    let mut import_errors = 0usize;

    for rec in &parsed_files {
        if !rec.is_main {
            continue;
        }
        let allowed_mods = visible_deps(rec.mod_name);
        let empty_set = HashSet::new();
        let same_all = all_by_module.get(rec.mod_name).unwrap_or(&empty_set);

        for imp in &rec.internal_imports {
            internal_imports += 1;
            if let Some(pkg_prefix) = imp.strip_suffix(".*") {
                let ok = allowed_mods.iter().any(|&dm| {
                    wildcard_prefixes_by_mod
                        .get(dm)
                        .map_or(false, |s| s.contains(pkg_prefix))
                });
                if !ok {
                    import_errors += 1;
                    errors.push(format!("{}: Unresolved wildcard internal import '{}'", rec.rel, imp));
                }
                continue;
            }

            let parts: Vec<&str> = imp.split('.').collect();
            let mut candidates: Vec<String> = Vec::with_capacity(3);
            candidates.push(imp.clone());
            if parts.len() > 3 {
                candidates.push(parts[..parts.len() - 1].join("."));
            }
            if parts.len() > 4 {
                candidates.push(parts[..parts.len() - 2].join("."));
            }

            if candidates.iter().any(|c| same_all.contains(c)) {
                continue;
            }

            let resolved_other = allowed_mods.iter().any(|&dm| {
                dm != rec.mod_name
                    && candidates
                        .iter()
                        .any(|c| public_by_module[dm].contains(c) || all_by_module[dm].contains(c))
            });

            if resolved_other {
                cross_mod_checks += 1;
                for &dm in allowed_mods {
                    if dm != rec.mod_name
                        && all_by_module[dm].contains(imp)
                        && !public_by_module[dm].contains(imp)
                    {
                        import_errors += 1;
                        errors.push(format!(
                            "{}: Cross-module import '{}' targets non-public symbol in :{}",
                            rec.rel, imp, dm
                        ));
                    }
                }
                continue;
            }

            import_errors += 1;
            errors.push(format!("{}: Unresolved internal import '{}'", rec.rel, imp));
        }
    }

    gates.push(GateReport {
        id: "4/18".to_string(),
        label: "Internal com.nosih.* imports verified".to_string(),
        passed: import_errors == 0,
        detail: format!(
            "{} (cross-module checks: {})",
            internal_imports, cross_mod_checks
        ),
    });

    // =========================================================================
    // Gates 5 & 6: Lexer delimiter & string-literal checks (already computed in parallel)
    // =========================================================================
    let mut checked_lexer = 0usize;
    let mut lexer_err_count = 0usize;
    for rec in &parsed_files {
        if rec.checked_lexer {
            checked_lexer += 1;
            if !rec.lexer_errors.is_empty() {
                lexer_err_count += rec.lexer_errors.len();
                errors.extend(rec.lexer_errors.iter().cloned());
            }
        }
    }
    gates.push(GateReport {
        id: "5-6/18".to_string(),
        label: "Lexer delimiter & string-literal checks completed".to_string(),
        passed: lexer_err_count == 0,
        detail: format!("{} Kotlin/Java files", checked_lexer),
    });

    // =========================================================================
    // Gate 7: Dual AndroidManifest.xml (:app + :nosih-engine) merge & resources
    // =========================================================================
    let g7_err_start = errors.len();
    let app_manifest_txt =
        read_lossy(&repo_root.join("app/src/main/AndroidManifest.xml")).unwrap_or_default();
    let engine_manifest_txt = read_lossy(&repo_root.join("nosih-engine/src/main/AndroidManifest.xml"))
        .unwrap_or_default();

    let app_tree = parse_xml(&app_manifest_txt);
    let engine_tree = parse_xml(&engine_manifest_txt);

    let mut manifest_comps = 0usize;
    let mut launchers: Vec<(String, String)> = Vec::new();
    let mut authorities: HashMap<String, String> = HashMap::new();

    match (app_tree, engine_tree) {
        (Ok(app_root), Ok(engine_root)) => {
            if let Some(mika_app_tag) = engine_root.find_child("application") {
                if !mika_app_tag.attrs.is_empty() {
                    errors.push(format!(
                        "nosih-engine/AndroidManifest.xml <application> must be attribute-free, found: {:?}",
                        mika_app_tag.attrs
                    ));
                }
            }

            let manifests = [
                ("app", &app_root, "com.nosih", "app/src/main/res"),
                ("nosih-engine", &engine_root, "com.nosih.engine", "nosih-engine/src/main/res"),
            ];

            for &(mod_label, tree, base_pkg, res_dir) in &manifests {
                if let Some(app_el) = tree.find_child("application") {
                    for &tag in &["activity", "activity-alias", "service", "receiver", "provider"] {
                        for elem in app_el.find_all_children(tag) {
                            let name = if tag == "activity-alias" {
                                elem.attr("android:targetActivity").unwrap_or("")
                            } else {
                                elem.attr("android:name").unwrap_or("")
                            };
                            let fqn = if name.starts_with('.') {
                                Some(format!("{}{}", base_pkg, name))
                            } else if name.starts_with("com.nosih.") {
                                Some(name.to_string())
                            } else {
                                None
                            };
                            if let Some(ref fqn_str) = fqn {
                                manifest_comps += 1;
                                if !all_symbols_by_fqn.contains_key(fqn_str) {
                                    errors.push(format!(
                                        "{}/AndroidManifest.xml references missing class: {}",
                                        mod_label, fqn_str
                                    ));
                                }
                            }
                            if tag == "provider" {
                                let auth = elem.attr("android:authorities").unwrap_or("").to_string();
                                if let Some(prev) = authorities.get(&auth) {
                                    errors.push(format!(
                                        "Duplicate provider authority '{}' in {} and {}",
                                        auth, prev, mod_label
                                    ));
                                } else {
                                    authorities.insert(auth, mod_label.to_string());
                                }
                            }
                            if tag == "activity" || tag == "activity-alias" {
                                for flt in elem.find_all_children("intent-filter") {
                                    let has_main = flt.find_all_children("action").iter().any(|a| {
                                        a.attr("android:name") == Some("android.intent.action.MAIN")
                                    });
                                    let has_launcher = flt.find_all_children("category").iter().any(|c| {
                                        c.attr("android:name")
                                            == Some("android.intent.category.LAUNCHER")
                                    });
                                    if has_main && has_launcher {
                                        launchers.push((mod_label.to_string(), name.to_string()));
                                    }
                                }
                            }
                        }
                    }
                }

                tree.walk(&mut |elem| {
                    for v in elem.attrs.values() {
                        if let Some(xml_stem) = v.strip_prefix("@xml/") {
                            let xml_path = repo_root
                                .join(res_dir)
                                .join("xml")
                                .join(format!("{}.xml", xml_stem));
                            if !xml_path.exists() {
                                errors.push(format!(
                                    "{}/AndroidManifest.xml references missing {}",
                                    mod_label, v
                                ));
                            }
                        }
                    }
                });
            }

            if launchers.len() != 1 {
                errors.push(format!(
                    "Expected exactly 1 MAIN/LAUNCHER activity across merged APK, found {:?}",
                    launchers
                ));
            }
        }
        (Err(e), _) => errors.push(format!("Failed to parse app/AndroidManifest.xml: {}", e)),
        (_, Err(e)) => errors.push(format!(
            "Failed to parse nosih-engine/AndroidManifest.xml: {}",
            e
        )),
    }

    let app_res = collect_non_values_res(&repo_root.join("app/src/main/res"));
    let engine_res = collect_non_values_res(&repo_root.join("nosih-engine/src/main/res"));
    let mut res_collisions: Vec<(String, String)> =
        app_res.intersection(&engine_res).cloned().collect();
    res_collisions.sort();
    if !res_collisions.is_empty() {
        errors.push(format!(
            "Non-values resource collisions between :app and :nosih-engine: {:?}",
            res_collisions
        ));
    }

    gates.push(GateReport {
        id: "7/18".to_string(),
        label: "Dual-manifest merge & resources verified".to_string(),
        passed: errors.len() == g7_err_start,
        detail: format!(
            "{} components, {} unique providers, {} launcher, {} resource collisions",
            manifest_comps,
            authorities.len(),
            launchers.len(),
            res_collisions.len()
        ),
    });

    // =========================================================================
    // Gates 8 & 9: Nested-type qualifier & Java destructuring checks
    // =========================================================================
    let g89_err_start = errors.len();
    let subpkgs = [
        "",
        "agent",
        "benchmark",
        "compute",
        "context",
        "diagnostics",
        "evolution",
        "kg",
        "llm",
        "privacy",
        "sensor",
        "skills",
        "ui",
        "vision",
        "voice",
        "bridge",
        "vdisplay",
        "taskengine",
        "takeover",
        "pocket",
        "learn",
        "backup",
    ];
    let bad_nested = [
        "AdaptiveComputeOrchestrator.ComputeTier",
        "AdaptiveComputeOrchestrator.ComputeDecision",
        "AgentActionPolicy.AutonomyMode",
        "AgentActionPolicy.AgentActionRequest",
        "AgentActionPolicy.PolicyDecisionKind",
        "NightDatasetBuilder.NightTrainingSample",
        "NightDatasetBuilder.TokenizedBatch",
    ];

    let mut nosih_core_app_files: Vec<PathBuf> = Vec::new();
    for subpkg in &subpkgs {
        let sub_dir = if subpkg.is_empty() {
            repo_root.join("app/src/main/java/com/nosih")
        } else {
            repo_root.join("app/src/main/java/com/nosih").join(subpkg)
        };
        if let Ok(rd) = fs::read_dir(&sub_dir) {
            let mut entries: Vec<PathBuf> = rd
                .flatten()
                .map(|e| e.path())
                .filter(|p| p.extension().and_then(|e| e.to_str()) == Some("kt") && p.is_file())
                .collect();
            entries.sort();
            nosih_core_app_files.extend(entries);
        }
    }

    for fp in &nosih_core_app_files {
        let rel = rel_path_str(fp, repo_root);
        let txt = read_lossy(fp).unwrap_or_default();
        for &bn in &bad_nested {
            if txt.contains(bn) {
                errors.push(format!("{}: Wrong nested type qualifier '{}'", rel, bn));
            }
        }
        if txt.contains("runNativeSelfTest") && has_on_success_destructuring(&txt) {
            errors.push(format!(
                "{}: Illegal Kotlin destructuring on Java NosihFineTuner.SelfTestResult",
                rel
            ));
        }
    }
    gates.push(GateReport {
        id: "8-9/18".to_string(),
        label: "Nested-type qualifier & Java-destructuring checks verified".to_string(),
        passed: errors.len() == g89_err_start,
        detail: format!("{} NOSIH :app files", nosih_core_app_files.len()),
    });

    // =========================================================================
    // Gate 10: JNI export parity between NosihFineTuner.java and nosih_finetuner_jni.cpp
    // =========================================================================
    let g10_err_start = errors.len();
    let java_txt = read_lossy(
        &repo_root.join("mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java"),
    )
    .unwrap_or_default();
    let cpp_txt = read_lossy(&repo_root.join("mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp"))
        .unwrap_or_default();
    let java_natives = extract_java_native_methods(&java_txt);
    let cpp_natives = extract_cpp_jni_exports(&cpp_txt);
    if java_natives != cpp_natives {
        let java_only: Vec<&String> = java_natives.difference(&cpp_natives).collect();
        let cpp_only: Vec<&String> = cpp_natives.difference(&java_natives).collect();
        errors.push(format!(
            "JNI mismatch: java_only={:?}, cpp_only={:?}",
            java_only, cpp_only
        ));
    }
    gates.push(GateReport {
        id: "10/18".to_string(),
        label: "JNI export parity verified".to_string(),
        passed: errors.len() == g10_err_start,
        detail: format!(
            "{}/{} native methods match 1:1",
            java_natives.len(),
            cpp_natives.len()
        ),
    });

    // =========================================================================
    // Gate 11: Gradle 4-module graph & full libs.* version catalog resolution
    // =========================================================================
    let g11_err_start = errors.len();
    let settings_txt = read_lossy(&repo_root.join("settings.gradle.kts")).unwrap_or_default();
    let toml_txt = read_lossy(&repo_root.join("gradle/libs.versions.toml")).unwrap_or_default();

    for m in &[":app", ":mft-sdk", ":nosih-core", ":nosih-engine"] {
        let needle = format!("\"{}\"", m);
        if !settings_txt.contains(&needle) {
            errors.push(format!("settings.gradle.kts missing module {}", m));
        }
    }

    let mut defined_libs: HashSet<String> = HashSet::new();
    let mut defined_plugins: HashSet<String> = HashSet::new();
    let mut defined_versions: HashSet<String> = HashSet::new();
    let mut sec = "";
    for line in toml_txt.lines() {
        let s = line.trim();
        if s.starts_with('[') {
            sec = s;
            continue;
        }
        if !s.starts_with('#') {
            if let Some((lhs, _)) = s.split_once('=') {
                let alias = lhs.trim().replace('-', ".").replace('_', ".");
                match sec {
                    "[libraries]" => {
                        defined_libs.insert(alias);
                    }
                    "[plugins]" => {
                        defined_plugins.insert(alias);
                    }
                    "[versions]" => {
                        defined_versions.insert(alias);
                    }
                    _ => {}
                }
            }
        }
    }

    let mut catalog_refs = 0usize;
    let gradle_files = [
        "build.gradle.kts",
        "app/build.gradle.kts",
        "nosih-core/build.gradle.kts",
        "nosih-engine/build.gradle.kts",
        "mft-sdk/build.gradle.kts",
    ];
    for gf in &gradle_files {
        let gt = read_lossy(&repo_root.join(gf)).unwrap_or_default();
        for (kind, alias) in extract_gradle_libs_refs(&gt) {
            catalog_refs += 1;
            match kind {
                "plugins" => {
                    if !defined_plugins.contains(&alias) {
                        errors.push(format!(
                            "{}: Unresolved plugin alias libs.plugins.{}",
                            gf, alias
                        ));
                    }
                }
                "versions" => {
                    let ref_name = alias.strip_suffix(".get").unwrap_or(&alias);
                    if !defined_versions.contains(ref_name) {
                        errors.push(format!(
                            "{}: Unresolved version alias libs.versions.{}",
                            gf, ref_name
                        ));
                    }
                }
                _ => {
                    if !defined_libs.contains(&alias) {
                        errors.push(format!("{}: Unresolved library alias libs.{}", gf, alias));
                    }
                }
            }
        }
    }
    gates.push(GateReport {
        id: "11/18".to_string(),
        label: "Gradle 4-module graph & version catalog verified".to_string(),
        passed: errors.len() == g11_err_start,
        detail: format!("{} catalog refs across 4 modules", catalog_refs),
    });

    // =========================================================================
    // Gate 12: VirtualScreenPort 13/13 abstract ScreenPort contract completeness
    // =========================================================================
    let g12_err_start = errors.len();
    let vsp_txt = read_lossy(
        &repo_root.join("app/src/main/java/com/nosih/vdisplay/VirtualScreenPort.kt"),
    )
    .unwrap_or_default();
    let required_overrides = [
        "snapshot",
        "screenshotPng",
        "tapRef",
        "tapXY",
        "typeText",
        "clearText",
        "scroll",
        "swipe",
        "back",
        "pressKey",
        "openApp",
        "waitStable",
        "listApps",
    ];
    let mut missing_vsp: Vec<&str> = Vec::new();
    for &m in &required_overrides {
        if !has_override_fun(&vsp_txt, m) {
            missing_vsp.push(m);
        }
    }
    if !missing_vsp.is_empty() {
        errors.push(format!(
            "VirtualScreenPort missing required ScreenPort overrides: {:?}",
            missing_vsp
        ));
    }
    gates.push(GateReport {
        id: "12/18".to_string(),
        label: "VirtualScreenPort ScreenPort contract verified".to_string(),
        passed: errors.len() == g12_err_start,
        detail: format!(
            "{}/{} abstract methods implemented",
            required_overrides.len() - missing_vsp.len(),
            required_overrides.len()
        ),
    });

    // =========================================================================
    // Gate 13: Deep NOSIH brain hooks inside :nosih-engine
    // =========================================================================
    let g13_err_start = errors.len();
    let hook_checks: &[(&str, &str)] = &[
        ("app/src/main/java/com/nosih/NosihApp.kt", "class NosihApp : NosihEngineApp()"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "NosihAgentBridge.attach("),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", "com.nosih.engine.ui.MainActivity::class.java"),
        ("nosih-core/src/main/kotlin/com/nosih/core/device/shell/HelperHandoff.kt", "HELPER_CLASS = \"com.nosih.engine.shell.HelperMain\""),
        ("nosih-engine/src/main/java/com/nosih/engine/NosihEngineApp.kt", "open class NosihEngineApp"),
        ("nosih-engine/src/main/java/com/nosih/engine/nosih/NosihAgentBridge.kt", "object NosihAgentBridge"),
        ("nosih-engine/src/main/java/com/nosih/engine/settings/ProviderModelFactory.kt", "NosihAgentBridge.shouldPreferLocalModel()"),
        ("nosih-engine/src/main/java/com/nosih/engine/task/TaskEnvironment.kt", "NosihAgentBridge.resolveLocalModel("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPrepStages.kt", "NosihAgentBridge.resolveLocalModel("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunToolStage.kt", "NosihAgentBridge.externalTools()"),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPhoneStage.kt", "NosihPrivacyGuardedScreenPort("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunTeardown.kt", "NosihAgentBridge.notifyTaskTrajectoryCompleted("),
    ];
    let mut g13_ok = 0usize;
    for &(rel, needle) in hook_checks {
        let txt = read_lossy(&repo_root.join(rel)).unwrap_or_default();
        if txt.contains(needle) {
            g13_ok += 1;
        } else {
            errors.push(format!("Deep brain hook missing '{}' in {}", needle, rel));
        }
    }
    gates.push(GateReport {
        id: "13/18".to_string(),
        label: "Deep NOSIH brain hooks verified".to_string(),
        passed: errors.len() == g13_err_start,
        detail: format!("{}/{} cross-module hooks wired", g13_ok, hook_checks.len()),
    });

    // =========================================================================
    // Gate 14: :nosih-engine native/binary assets integrity
    // =========================================================================
    let g14_err_start = errors.len();
    let required_binaries: &[(&str, u64)] = &[
        ("nosih-engine/src/main/assets/runtime/rootfs.tar.xz", 50_000_000),
        ("nosih-engine/libs/sherpa-onnx-2.0.3-static.aar", 35_000_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libmikarun.so", 10_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot.so", 100_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot_loader.so", 10_000),
        ("nosih-engine/src/main/aidl/com/nosih/engine/shell/INosihShell.aidl", 5_000),
    ];
    let mut g14_ok = 0usize;
    for &(rel, min_bytes) in required_binaries {
        let fp = repo_root.join(rel);
        let valid = fs::metadata(&fp)
            .map(|m| m.is_file() && m.len() >= min_bytes)
            .unwrap_or(false);
        if valid {
            g14_ok += 1;
        } else {
            errors.push(format!("Missing or truncated binary/AIDL asset: {}", rel));
        }
    }
    gates.push(GateReport {
        id: "14/18".to_string(),
        label: ":nosih-engine runtime binaries & AIDL verified".to_string(),
        passed: errors.len() == g14_err_start,
        detail: format!("{}/{} present", g14_ok, required_binaries.len()),
    });

    // =========================================================================
    // Gate 15: Ecosystem completeness
    // =========================================================================
    let g15_err_start = errors.len();
    let eco_specs: &[(&str, usize)] = &[
        ("companions", 65),
        ("tools", 30),
        ("plugins", 25),
        ("eval", 140),
        ("licenses", 4),
    ];
    let mut eco_counts: BTreeMap<&str, usize> = BTreeMap::new();
    let mut eco_total = 0usize;
    for &(eco_dir, min_cnt) in eco_specs {
        let cnt = count_all_files_unfiltered(&repo_root.join(eco_dir));
        eco_counts.insert(eco_dir, cnt);
        eco_total += cnt;
        if cnt < min_cnt {
            errors.push(format!(
                "Ecosystem directory {}/ has only {} files (expected >= {})",
                eco_dir, cnt, min_cnt
            ));
        }
    }
    gates.push(GateReport {
        id: "15/18".to_string(),
        label: "NOSIH ecosystem verified".to_string(),
        passed: errors.len() == g15_err_start,
        detail: format!("{} files ({:?})", eco_total, eco_counts),
    });

    // =========================================================================
    // Gate 16: Flagship LFM2.5-8B-A1B MoE + 8-slot Model Ecosystem + 16k ContextBudgetAdvisor
    // =========================================================================
    let g16_err_start = errors.len();
    let lfm_checks: &[(&str, &str)] = &[
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "FLAGSHIP_LLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "lfm2.5-8b-a1b-q4_k_m.gguf"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "enum class SpecializedModelRole"),
        ("app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt", "class ContextBudgetAdvisor"),
        ("app/src/main/java/com/nosih/compute/AdaptiveComputeOrchestrator.kt", "moeActiveParamsLabel"),
        ("app/src/main/java/com/nosih/benchmark/NosihBenchmarkSuite.kt", "LfmMobileBenchmarkResult"),
        ("nosih-core/src/main/kotlin/com/nosih/core/agent/HistoryPruner.kt", "MOBILE_MOE_16K_BUDGET"),
        ("nosih-core/src/main/kotlin/com/nosih/core/agent/ContextLimits.kt", "MOBILE_MOE_16K"),
        ("nosih-engine/src/main/java/com/nosih/engine/settings/ProviderPresets.kt", "LFM2.5-8B-A1B (Local MoE Q4_K_M)"),
    ];
    let mut g16_ok = 0usize;
    for &(rel, needle) in lfm_checks {
        let txt = read_lossy(&repo_root.join(rel)).unwrap_or_default();
        if txt.contains(needle) {
            g16_ok += 1;
        } else {
            errors.push(format!("LFM2.5-8B-A1B MoE hook missing '{}' in {}", needle, rel));
        }
    }
    gates.push(GateReport {
        id: "16/18".to_string(),
        label: "Flagship LFM2.5-8B-A1B MoE & 16k Context Budget verified".to_string(),
        passed: errors.len() == g16_err_start,
        detail: format!("{}/{} hooks", g16_ok, lfm_checks.len()),
    });

    // =========================================================================
    // Gate 17: NOSIH Project Concept Pillars (Privacy, 8 Models, 7 Sensors, 6 States, Night, Dual-Adapter, OEM Boundary)
    // =========================================================================
    let g17_err_start = errors.len();
    let npi_checks: &[(&str, &str)] = &[
        // 3 Privacy Modes with FULLY_OFFLINE default
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "enum class NosihOperatingMode"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "FULLY_OFFLINE"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "LOCAL_PLUS_INTERNET"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "EXTERNAL_API_AUTHORIZED"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "NosihOperatingMode.FULLY_OFFLINE.name"),
        // 8 Specialized Model Roles
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "MAIN_LLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "VISION_VLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "OCR_ENGINE"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "SPEECH_TO_TEXT"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "TEXT_TO_SPEECH"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "EMBEDDING"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "CLASSIFIER"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "LORA_ADAPTER"),
        // 7 Sensor Domains
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "class SensorIntelligenceEngine"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "MICROPHONE"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "CAMERA"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "ACCELEROMETER"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "GYROSCOPE"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "AMBIENT_LIGHT"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "LOCATION"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "BATTERY_THERMAL"),
        // 6 Persistent Agent States & Recovery
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "enum class PersistentTaskState"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "PENDING"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "RUNNING"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "WAITING_FOR_PERMISSION"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "PAUSED"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "COMPLETED"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "FAILED"),
        ("app/src/main/java/com/nosih/taskengine/NosihTaskRecoveryWorker.kt", "class NosihTaskRecoveryWorker"),
        // 8 Night Intelligence Tasks, 8 Adaptive Scheduling Controls & Learning History
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "data class NightSchedulePolicy"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "CHARGE_ONLY"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "CHARGE_AND_IDLE"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "wifiOnlyWebRetrieval"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxEnergyBudgetMah"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxTempCelsius"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxStorageAllocationMb"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "pauseAllLearning"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "onContinueEligibleTasks"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "data class LearningHistorySummary"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "fun learningHistorySummary"),
        // Dual-Adapter Personalization Demo
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "class PersonalizedStyleComparisonEngine"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "CONCISE_EXECUTIVE_ENGLISH"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "DETAILED_TAMIL_ENGLISH"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "persona_a_concise.nsl1"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "persona_b_tanglish.nsl1"),
        // Level 1 APK vs Level 2 iQOO OEM Integration Boundary
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "enum class IntegrationTier"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "LEVEL_1_NOSIH_APK"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "LEVEL_2_IQOO_OEM"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "fun level1Capabilities"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "fun level2OemCapabilities"),
        // Vision, Cross-App Workflows, Live Demo & Concept Doc
        ("app/src/main/java/com/nosih/vision/CameraDocumentIntelligenceEngine.kt", "class CameraDocumentIntelligenceEngine"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_message_intelligence"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_autonomous_research"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_project_commitment_tracker"),
        ("app/src/main/java/com/nosih/bridge/NosihCoreToolBridge.kt", "nosih_workflow_catalog"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "styleComparisonEngine"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "cameraDocumentEngine"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "sensorEngine"),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", "Two-Device Personalized LoRA Style Comparison"),
        ("app/src/main/java/com/nosih/benchmark/BuildersCupDemoOrchestrator.kt", "ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."),
        ("docs/NOSIH_PROJECT_CONCEPT.md", "ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."),
    ];
    let mut g17_ok = 0usize;
    for &(rel, needle) in npi_checks {
        let txt = read_lossy(&repo_root.join(rel)).unwrap_or_default();
        if txt.contains(needle) {
            g17_ok += 1;
        } else {
            errors.push(format!("NPI v2.1 concept pillar missing '{}' in {}", needle, rel));
        }
    }
    gates.push(GateReport {
        id: "17/18".to_string(),
        label: "NPI v2.1 concept pillars verified".to_string(),
        passed: errors.len() == g17_err_start,
        detail: format!("{}/{} pillars wired", g17_ok, npi_checks.len()),
    });

    // =========================================================================
    // Gate 18: Full NOSIH native rebrand hygiene (already computed in parallel with Gate 1)
    // =========================================================================
    errors.extend(gate18_errors);
    gates.push(GateReport {
        id: "18/18".to_string(),
        label: "Full NOSIH native rebrand hygiene verified".to_string(),
        passed: rebrand_leaks == 0,
        detail: format!("{} stale module/symbol leaks", rebrand_leaks),
    });

    let elapsed_ms = timer.elapsed_ms();
    // Gate 5-6 and Gate 8-9 are grouped in the display (16 rows representing 18 gates)
    let mut gates_passed = 0usize;
    for g in &gates {
        if g.passed {
            if g.id == "5-6/18" || g.id == "8-9/18" {
                gates_passed += 2;
            } else {
                gates_passed += 1;
            }
        }
    }

    AuditReport {
        repo: repo_root.to_string_lossy().into_owned(),
        passed: errors.is_empty(),
        gates_passed,
        total_gates: 18,
        elapsed_ms,
        gates,
        errors,
    }
}

fn collect_non_values_res(res_root: &Path) -> HashSet<(String, String)> {
    let mut items = HashSet::new();
    if !res_root.is_dir() {
        return items;
    }
    if let Ok(files) = walk_files_with_options(res_root, &WalkOptions::default()) {
        for fp in files {
            let parent = match fp.parent() {
                Some(p) => p,
                None => continue,
            };
            let rel_dir = parent
                .strip_prefix(res_root)
                .unwrap_or(parent)
                .to_string_lossy()
                .replace('\\', "/");
            if rel_dir.starts_with("values") {
                continue;
            }
            let rtype = rel_dir.split('-').next().unwrap_or("").to_string();
            let stem = fp
                .file_stem()
                .and_then(|s| s.to_str())
                .unwrap_or("")
                .to_string();
            items.insert((rtype, stem));
        }
    }
    items
}

/// Checks `onSuccess\s*=\s*\{\s*\(`.
fn has_on_success_destructuring(txt: &str) -> bool {
    let bytes = txt.as_bytes();
    let mut from = 0;
    while let Some(rel) = txt[from..].find("onSuccess") {
        let mut i = from + rel + "onSuccess".len();
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i < bytes.len() && bytes[i] == b'=' {
            i += 1;
            while i < bytes.len() && bytes[i].is_ascii_whitespace() {
                i += 1;
            }
            if i < bytes.len() && bytes[i] == b'{' {
                i += 1;
                while i < bytes.len() && bytes[i].is_ascii_whitespace() {
                    i += 1;
                }
                if i < bytes.len() && bytes[i] == b'(' {
                    return true;
                }
            }
        }
        from += rel + 1;
    }
    false
}

/// Extracts `private static native <ret> (native\w+)\s*\(` from Java source.
pub fn extract_java_native_methods(java_txt: &str) -> HashSet<String> {
    let mut out = HashSet::new();
    let bytes = java_txt.as_bytes();
    let mut from = 0;
    while let Some(pos) = find_word_bounded(java_txt, "private", from) {
        let mut i = pos + "private".len();
        if !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        if !consume_word(bytes, &mut i, b"static") || !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        if !consume_word(bytes, &mut i, b"native") || !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        // Return type: \S+
        let ret_start = i;
        while i < bytes.len() && !bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i == ret_start || !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        // Method name: native\w+
        let name_start = i;
        while i < bytes.len() && is_word_byte(bytes[i]) {
            i += 1;
        }
        let name = &java_txt[name_start..i];
        if name.starts_with("native") && name.len() > "native".len() {
            let mut j = i;
            while j < bytes.len() && bytes[j].is_ascii_whitespace() {
                j += 1;
            }
            if j < bytes.len() && bytes[j] == b'(' {
                out.insert(name.to_string());
            }
        }
        from = i.max(pos + 1);
    }
    out
}

/// Extracts `Java_com_nosih_mft_NosihFineTuner_(native\w+)\s*\(` from C++ source.
pub fn extract_cpp_jni_exports(cpp_txt: &str) -> HashSet<String> {
    let prefix = "Java_com_nosih_mft_NosihFineTuner_";
    let mut out = HashSet::new();
    let bytes = cpp_txt.as_bytes();
    let mut from = 0;
    while let Some(rel) = cpp_txt[from..].find(prefix) {
        let start = from + rel + prefix.len();
        let mut i = start;
        while i < bytes.len() && is_word_byte(bytes[i]) {
            i += 1;
        }
        let name = &cpp_txt[start..i];
        if name.starts_with("native") && name.len() > "native".len() {
            let mut j = i;
            while j < bytes.len() && bytes[j].is_ascii_whitespace() {
                j += 1;
            }
            if j < bytes.len() && bytes[j] == b'(' {
                out.insert(name.to_string());
            }
        }
        from = i.max(start);
    }
    out
}

fn skip_ws_required(bytes: &[u8], i: &mut usize) -> bool {
    let start = *i;
    while *i < bytes.len() && bytes[*i].is_ascii_whitespace() {
        *i += 1;
    }
    *i > start
}

fn consume_word(bytes: &[u8], i: &mut usize, word: &[u8]) -> bool {
    if bytes[*i..].starts_with(word) {
        let after = *i + word.len();
        if after == bytes.len() || !is_word_byte(bytes[after]) {
            *i = after;
            return true;
        }
    }
    false
}

/// Extracts all `\blibs.(plugins|versions|lib).<alias>` references from Gradle Kotlin DSL.
fn extract_gradle_libs_refs(gt: &str) -> Vec<(&'static str, String)> {
    let mut out = Vec::new();
    let bytes = gt.as_bytes();
    let mut from = 0;
    while let Some(rel) = gt[from..].find("libs.") {
        let pos = from + rel;
        let left_ok = pos == 0 || !is_word_byte(bytes[pos - 1]);
        if !left_ok {
            from = pos + 5;
            continue;
        }
        let after_libs = pos + 5;
        let mut end = after_libs;
        while end < bytes.len()
            && (bytes[end].is_ascii_alphanumeric() || bytes[end] == b'_' || bytes[end] == b'.')
        {
            end += 1;
        }
        let full = &gt[after_libs..end];
        if !full.is_empty() {
            if let Some(rest) = full.strip_prefix("plugins.") {
                if !rest.is_empty() {
                    out.push(("plugins", rest.to_string()));
                }
            } else if let Some(rest) = full.strip_prefix("versions.") {
                if !rest.is_empty() {
                    out.push(("versions", rest.to_string()));
                }
            } else {
                out.push(("lib", full.to_string()));
            }
        }
        from = end.max(pos + 5);
    }
    out
}

/// Checks `\boverride\s+(?:suspend\s+)?fun\s+{method}\b`.
fn has_override_fun(txt: &str, method: &str) -> bool {
    let bytes = txt.as_bytes();
    let mut from = 0;
    while let Some(pos) = find_word_bounded(txt, "override", from) {
        let mut i = pos + "override".len();
        if !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        if consume_word(bytes, &mut i, b"suspend") && !skip_ws_required(bytes, &mut i) {
            from = pos + 1;
            continue;
        }
        if consume_word(bytes, &mut i, b"fun") && skip_ws_required(bytes, &mut i) {
            if consume_word(bytes, &mut i, method.as_bytes()) {
                return true;
            }
        }
        from = pos + 1;
    }
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_word_boundaries_and_legacy_scan() {
        assert!(contains_word_bounded("import com.wangzan101.mika.Foo", "com.wangzan101.mika"));
        assert!(!contains_word_bounded("https://github.com/wangzan101/mika/blob", "com.wangzan101.mika"));
        assert!(!has_stale_mika_slash("https://github.com/wangzan101/mika/issues"));
        assert!(has_stale_mika_slash("path/com/wangzan101/mika/Foo.kt"));

        // OpenPhoneUse should NOT trigger PhoneUse
        assert!(find_app_legacy_identifiers("Adapted from OpenPhoneUse docs").is_empty());
        assert_eq!(find_app_legacy_identifiers("class PhoneUse {"), vec!["PhoneUse"]);
        assert!(find_app_legacy_identifiers("class PhoneUseApp").is_empty());
        assert_eq!(find_app_legacy_identifiers("pkg com.phoneuse.x"), vec!["com.phoneuse"]);
    }

    #[test]
    fn test_override_fun_and_gradle_refs() {
        let kt = "override suspend fun tapRef(id: String) {}\noverride fun snapshot() {}";
        assert!(has_override_fun(kt, "tapRef"));
        assert!(has_override_fun(kt, "snapshot"));
        assert!(!has_override_fun(kt, "swipe"));

        let gradle = "alias(libs.plugins.android.application)\nval v = libs.versions.kotlin.get()\nimplementation(libs.compose.ui)";
        let refs = extract_gradle_libs_refs(gradle);
        assert_eq!(refs.len(), 3);
        assert_eq!(refs[0], ("plugins", "android.application".to_string()));
        assert_eq!(refs[1], ("versions", "kotlin.get".to_string()));
        assert_eq!(refs[2], ("lib", "compose.ui".to_string()));
    }
}
