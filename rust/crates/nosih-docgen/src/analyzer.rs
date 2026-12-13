//! Multi-threaded, language-aware static analyzer for the NOSIH monorepo.
//!
//! Uses `std::thread::scope` with lock-free atomic batch claiming for fast,
//! deterministic parallel scanning across 100% of repository files.

use crate::walker::DiscoveredFile;
use std::collections::BTreeSet;
use std::fs::{self, File};
use std::io::Read;
use std::path::Path;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::thread;

/// Maximum bytes read when inspecting a text file.
const MAX_TEXT_READ_BYTES: u64 = 12 * 1024 * 1024;
/// Header bytes peeked for binary artifacts (ELF/PNG/GIF inspection).
const BINARY_PEEK_BYTES: usize = 64;
/// Maximum displayed symbols per file in Markdown summaries.
const MAX_SYMBOLS: usize = 10;
/// Maximum displayed public/entry methods per file.
const MAX_METHODS: usize = 8;
/// Maximum displayed internal dependencies / local includes per file.
const MAX_INTERNAL_DEPS: usize = 6;
/// Maximum UTF-8 character length for a cleaned one-line summary.
const MAX_SUMMARY_CHARS: usize = 180;

/// Target catalog file bucket for each repository file.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum CatalogBucket {
    App,
    NosihCore,
    NosihEngine,
    MftSdkAndNative,
    RustWorkspace,
    EcosystemToolsAndDocs,
}

impl CatalogBucket {
    /// All six catalog buckets in canonical presentation order.
    pub const ALL: [CatalogBucket; 6] = [
        CatalogBucket::App,
        CatalogBucket::NosihCore,
        CatalogBucket::NosihEngine,
        CatalogBucket::MftSdkAndNative,
        CatalogBucket::RustWorkspace,
        CatalogBucket::EcosystemToolsAndDocs,
    ];

    /// Output Markdown filename for this catalog bucket.
    pub fn filename(self) -> &'static str {
        match self {
            CatalogBucket::App => "app.md",
            CatalogBucket::NosihCore => "nosih-core.md",
            CatalogBucket::NosihEngine => "nosih-engine.md",
            CatalogBucket::MftSdkAndNative => "mft-sdk-and-native.md",
            CatalogBucket::RustWorkspace => "rust-workspace.md",
            CatalogBucket::EcosystemToolsAndDocs => "ecosystem-tools-and-docs.md",
        }
    }

    /// Human-readable title for this catalog bucket.
    pub fn title(self) -> &'static str {
        match self {
            CatalogBucket::App => "NOSIH Android Application (`app/`)",
            CatalogBucket::NosihCore => "NOSIH Core Agent, Prompts & Knowledge (`nosih-core/`)",
            CatalogBucket::NosihEngine => "NOSIH Execution, Virtual Display & Shell Engine (`nosih-engine/`)",
            CatalogBucket::MftSdkAndNative => "MobileFineTuner SDK & Native C++17 Engine (`mft-sdk/` & `native/mobilefinetuner/`)",
            CatalogBucket::RustWorkspace => "NOSIH Rust Workspace (`rust/`)",
            CatalogBucket::EcosystemToolsAndDocs => "Ecosystem Companions, Tools, Plugins, Benchmarks, Evals, Tests & Docs",
        }
    }

    /// Short architectural role for INDEX.md.
    pub fn short_role(self) -> &'static str {
        match self {
            CatalogBucket::App => "Jetpack Compose UI, on-device LLM/KG/evolution orchestrator, Android app entrypoints & resources",
            CatalogBucket::NosihCore => "Platform-independent agent loop, prompt architecture, skills, app/site knowledge & tests",
            CatalogBucket::NosihEngine => "Android Accessibility, virtual-display execution, AIDL shell bridge, voice & runtime services",
            CatalogBucket::MftSdkAndNative => "JNI C++17 LoRA fine-tuning/inference bridge, MobileFineTuner autograd engine, examples & scripts",
            CatalogBucket::RustWorkspace => "Zero-dependency Rust developer tooling, benchmarks & static documentation generator crates",
            CatalogBucket::EcosystemToolsAndDocs => "Relay/Mika companions, plugins, eval suites, E2E tests, CI workflows, build config & documentation",
        }
    }
}

/// Complete extracted documentation metadata for a single repository file.
#[derive(Debug, Clone)]
pub struct FileDoc {
    pub rel_path: String,
    pub catalog: CatalogBucket,
    pub group: String,
    pub language: String,
    pub bytes: u64,
    pub loc: usize,
    pub is_binary: bool,
    pub package_or_ns: Option<String>,
    pub symbols: Vec<String>,
    pub total_symbols: usize,
    pub methods: Vec<String>,
    pub total_methods: usize,
    pub tags: Vec<String>,
    pub internal_dep_count: usize,
    pub internal_deps: Vec<String>,
    pub summary: String,
}

/// Assigns a repository-relative path to exactly one [`CatalogBucket`].
pub fn classify_catalog(rel_path: &str) -> CatalogBucket {
    if rel_path.starts_with("app/") {
        CatalogBucket::App
    } else if rel_path.starts_with("nosih-core/") {
        CatalogBucket::NosihCore
    } else if rel_path.starts_with("nosih-engine/") {
        CatalogBucket::NosihEngine
    } else if rel_path.starts_with("mft-sdk/") || rel_path.starts_with("native/") {
        CatalogBucket::MftSdkAndNative
    } else if rel_path.starts_with("rust/") {
        CatalogBucket::RustWorkspace
    } else {
        CatalogBucket::EcosystemToolsAndDocs
    }
}

/// Analyzes all discovered files in parallel using `std::thread::scope`.
///
/// The returned `Vec<FileDoc>` preserves the exact deterministic order of `files`.
pub fn analyze_files_parallel(files: &[DiscoveredFile], requested_threads: usize) -> Vec<FileDoc> {
    if files.is_empty() {
        return Vec::new();
    }

    let worker_count = if requested_threads == 0 {
        thread::available_parallelism()
            .map(|n| n.get())
            .unwrap_or(2)
            .max(1)
    } else {
        requested_threads
    }
    .min(files.len());

    if worker_count <= 1 {
        return files.iter().map(analyze_one_file).collect();
    }

    let next_idx = AtomicUsize::new(0);
    let batch_size = 32usize;
    let total = files.len();

    let mut collected: Vec<Option<FileDoc>> = Vec::with_capacity(total);
    collected.resize_with(total, || None);

    let per_thread_results: Vec<Vec<(usize, FileDoc)>> = thread::scope(|s| {
        let mut handles = Vec::with_capacity(worker_count);
        for _ in 0..worker_count {
            let next_ref = &next_idx;
            handles.push(s.spawn(move || {
                let mut local = Vec::with_capacity(total / worker_count + batch_size);
                loop {
                    let start = next_ref.fetch_add(batch_size, Ordering::Relaxed);
                    if start >= total {
                        break;
                    }
                    let end = (start + batch_size).min(total);
                    for idx in start..end {
                        local.push((idx, analyze_one_file(&files[idx])));
                    }
                }
                local
            }));
        }

        let mut out = Vec::with_capacity(worker_count);
        for handle in handles {
            out.push(handle.join().expect("analyzer worker thread panicked"));
        }
        out
    });

    for chunk in per_thread_results {
        for (idx, doc) in chunk {
            collected[idx] = Some(doc);
        }
    }

    collected
        .into_iter()
        .map(|opt| opt.expect("every discovered file must be analyzed"))
        .collect()
}

/// Analyzes a single file on disk and extracts structured documentation metadata.
pub fn analyze_one_file(file: &DiscoveredFile) -> FileDoc {
    let rel_path = file.rel_path.clone();
    let catalog = classify_catalog(&rel_path);
    let bytes = fs::metadata(&file.abs_path).map(|m| m.len()).unwrap_or(0);

    let ext = file_extension_lower(&rel_path);
    let fname = file_name_str(&rel_path);

    if is_known_binary_ext(&ext) {
        let header = read_header_bytes(&file.abs_path, BINARY_PEEK_BYTES);
        return analyze_binary_asset(&rel_path, catalog, bytes, &ext, fname, &header);
    }

    // For potentially text files, check for binary payload first if large or unknown extension.
    let raw_bytes = if bytes > MAX_TEXT_READ_BYTES {
        let header = read_header_bytes(&file.abs_path, BINARY_PEEK_BYTES);
        return analyze_binary_asset(&rel_path, catalog, bytes, &ext, fname, &header);
    } else {
        match fs::read(&file.abs_path) {
            Ok(b) => b,
            Err(_) => {
                return FileDoc {
                    rel_path: rel_path.clone(),
                    catalog,
                    group: compute_group(&rel_path, catalog, None),
                    language: "Unreadable".to_string(),
                    bytes,
                    loc: 0,
                    is_binary: true,
                    package_or_ns: None,
                    symbols: Vec::new(),
                    total_symbols: 0,
                    methods: Vec::new(),
                    total_methods: 0,
                    tags: Vec::new(),
                    internal_dep_count: 0,
                    internal_deps: Vec::new(),
                    summary: "File could not be read during static analysis.".to_string(),
                };
            }
        }
    };

    if looks_binary(&raw_bytes) {
        let peek_len = raw_bytes.len().min(BINARY_PEEK_BYTES);
        return analyze_binary_asset(&rel_path, catalog, bytes, &ext, fname, &raw_bytes[..peek_len]);
    }

    let text = String::from_utf8_lossy(&raw_bytes);
    let loc = count_lines(&text);

    let mut doc = match (fname, ext.as_str()) {
        (_, "kt") => analyze_kotlin(&rel_path, catalog, bytes, loc, &text),
        (_, "java") => analyze_java(&rel_path, catalog, bytes, loc, &text),
        (_, "aidl") => analyze_aidl(&rel_path, catalog, bytes, loc, &text),
        (_, "cpp" | "cc" | "cxx" | "c" | "h" | "hpp" | "hh") => {
            analyze_cpp(&rel_path, catalog, bytes, loc, &ext, &text)
        }
        (_, "rs") => analyze_rust(&rel_path, catalog, bytes, loc, &text),
        (_, "go") => analyze_go(&rel_path, catalog, bytes, loc, &text),
        (_, "py") => analyze_python(&rel_path, catalog, bytes, loc, &text),
        ("gradlew", _) | (_, "sh" | "bash" | "zsh" | "bat") => {
            analyze_shell(&rel_path, catalog, bytes, loc, fname, &ext, &text)
        }
        (_, "xml") => analyze_xml(&rel_path, catalog, bytes, loc, fname, &text),
        (_, "kts") => analyze_gradle_kts(&rel_path, catalog, bytes, loc, fname, &text),
        ("CMakeLists.txt", _) | (_, "cmake") => {
            analyze_cmake(&rel_path, catalog, bytes, loc, &text)
        }
        (_, "json" | "jsonl") => analyze_json(&rel_path, catalog, bytes, loc, &ext, &text),
        (_, "md") => analyze_markdown(&rel_path, catalog, bytes, loc, &text),
        (_, "toml") => analyze_toml(&rel_path, catalog, bytes, loc, fname, &text),
        (_, "pro") => analyze_proguard(&rel_path, catalog, bytes, loc, &text),
        (_, "yml" | "yaml" | "cff") => analyze_yaml(&rel_path, catalog, bytes, loc, &text),
        (_, "html" | "htm") => analyze_html(&rel_path, catalog, bytes, loc, &text),
        (_, "js" | "mjs" | "cjs" | "ts") => analyze_js(&rel_path, catalog, bytes, loc, &ext, &text),
        (_, "css") => analyze_css(&rel_path, catalog, bytes, loc, &text),
        _ => analyze_generic_text(&rel_path, catalog, bytes, loc, fname, &ext, &text),
    };

    doc.group = compute_group(&rel_path, catalog, doc.package_or_ns.as_deref());
    if doc.summary.trim().is_empty() {
        doc.summary = fallback_summary(&rel_path, &doc.language, &doc.symbols);
    }
    doc
}

// ---------------------------------------------------------------------------
// Grouping logic
// ---------------------------------------------------------------------------

fn compute_group(rel_path: &str, catalog: CatalogBucket, pkg_or_ns: Option<&str>) -> String {
    match catalog {
        CatalogBucket::App | CatalogBucket::NosihCore | CatalogBucket::NosihEngine => {
            let prefix = match catalog {
                CatalogBucket::App => "app/",
                CatalogBucket::NosihCore => "nosih-core/",
                CatalogBucket::NosihEngine => "nosih-engine/",
                _ => "",
            };
            let rest = rel_path.strip_prefix(prefix).unwrap_or(rel_path);
            let is_test = rest.starts_with("src/test/")
                || rest.starts_with("src/androidTest/");
            let is_fixtures = rest.starts_with("src/testFixtures/");
            let is_aidl = rest.starts_with("src/main/aidl/");

            if let Some(pkg) = pkg_or_ns {
                if !pkg.is_empty() {
                    if is_aidl {
                        return format!("AIDL IPC: {}", pkg);
                    } else if is_fixtures {
                        return format!("Test Fixtures: {}", pkg);
                    } else if is_test {
                        return format!("Tests: {}", pkg);
                    } else {
                        return format!("Package: {}", pkg);
                    }
                }
            }

            if let Some(res_sub) = rest.strip_prefix("src/main/res/") {
                let dir = res_sub.split('/').next().unwrap_or("res");
                return format!("Android Resources: res/{}", dir);
            }
            if let Some(res_sub) = rest.strip_prefix("src/main/resources/") {
                let mut parts = res_sub.split('/');
                let p1 = parts.next().unwrap_or("resources");
                let p2 = parts.next();
                return match p2 {
                    Some(sub) if res_sub.matches('/').count() >= 2 => {
                        format!("Resources: {}/{}", p1, sub)
                    }
                    _ => format!("Resources: {}", p1),
                };
            }
            if let Some(test_res) = rest.strip_prefix("src/test/resources/") {
                let p1 = test_res.split('/').next().unwrap_or("resources");
                return format!("Test Resources: {}", p1);
            }
            if let Some(assets_sub) = rest.strip_prefix("src/main/assets/") {
                let p1 = assets_sub.split('/').next().unwrap_or("assets");
                return if assets_sub.contains('/') {
                    format!("Android Assets: {}", p1)
                } else {
                    "Android Assets".to_string()
                };
            }
            if rest.starts_with("libs/") {
                return "Prebuilt Libraries (`libs/`)".to_string();
            }
            if rest.starts_with("src/main/jniLibs/") {
                return "Prebuilt Native Libraries (`jniLibs/`)".to_string();
            }
            if rest == "src/main/AndroidManifest.xml" || !rest.contains('/') {
                return "Module Root, Build & Manifest".to_string();
            }
            let first = rest.split('/').next().unwrap_or("misc");
            format!("Subsystem: {}", first)
        }
        CatalogBucket::MftSdkAndNative => {
            if let Some(rest) = rel_path.strip_prefix("mft-sdk/") {
                if rest.starts_with("src/main/cpp/") {
                    return "mft-sdk / Native JNI C++ Bridge".to_string();
                } else if rest.starts_with("src/main/java/") || rest.starts_with("src/main/kotlin/") {
                    return "mft-sdk / Kotlin Android SDK".to_string();
                } else if rest.starts_with("src/androidTest/") || rest.starts_with("src/test/") {
                    return "mft-sdk / Instrumented & Unit Tests".to_string();
                } else {
                    return "mft-sdk / Build, Manifest & ProGuard".to_string();
                }
            }
            if let Some(rest) = rel_path.strip_prefix("native/mobilefinetuner/") {
                if let Some(op_rest) = rest.strip_prefix("operator/") {
                    let sub = op_rest.split('/').next().unwrap_or("root");
                    if op_rest.starts_with("finetune_ops/") {
                        let sub2 = op_rest
                            .strip_prefix("finetune_ops/")
                            .unwrap_or("")
                            .split('/')
                            .next()
                            .unwrap_or("ops");
                        return format!("native/mobilefinetuner / operator/finetune_ops/{}", sub2);
                    }
                    if op_rest.contains('/') {
                        return format!("native/mobilefinetuner / operator/{}", sub);
                    }
                    return "native/mobilefinetuner / operator (Root)".to_string();
                }
                if let Some(ex_rest) = rest.strip_prefix("examples/") {
                    let ex = ex_rest.split('/').next().unwrap_or("examples");
                    return format!("native/mobilefinetuner / examples/{}", ex);
                }
                if rest.starts_with("android-visualizer/") {
                    return "native/mobilefinetuner / android-visualizer".to_string();
                }
                if rest.contains('/') {
                    let top = rest.split('/').next().unwrap_or("misc");
                    return format!("native/mobilefinetuner / {}", top);
                }
                return "native/mobilefinetuner / Root".to_string();
            }
            "native / Other".to_string()
        }
        CatalogBucket::RustWorkspace => {
            if let Some(rest) = rel_path.strip_prefix("rust/crates/") {
                let crate_name = rest.split('/').next().unwrap_or("crate");
                return format!("Crate: {}", crate_name);
            }
            "Rust Workspace Root".to_string()
        }
        CatalogBucket::EcosystemToolsAndDocs => {
            if !rel_path.contains('/') {
                return "Repository Root & Governance".to_string();
            }
            let mut parts = rel_path.split('/');
            let top = parts.next().unwrap_or("root");
            let second = parts.next();
            match top {
                "companions" => format!("Companions: {}", second.unwrap_or("root")),
                "tools" => {
                    if rel_path.matches('/').count() >= 2 {
                        format!("Tools: {}", second.unwrap_or("root"))
                    } else {
                        "Tools: Root Scripts".to_string()
                    }
                }
                "plugins" => {
                    if rel_path.matches('/').count() >= 2 {
                        format!("Plugins: {}", second.unwrap_or("root"))
                    } else {
                        "Plugins: Build & Tests".to_string()
                    }
                }
                "eval" => {
                    if rel_path.starts_with("eval/tasks/") {
                        let task_cat = rel_path
                            .strip_prefix("eval/tasks/")
                            .unwrap_or("")
                            .split('/')
                            .next()
                            .unwrap_or("tasks");
                        format!("Evals: tasks/{}", task_cat)
                    } else {
                        "Evals: Framework & Docs".to_string()
                    }
                }
                "bench" => "Benchmarks (`bench/`)".to_string(),
                "tests" => format!("Verification Tests: {}", second.unwrap_or("root")),
                "docs" => {
                    if rel_path.matches('/').count() >= 2 {
                        format!("Documentation: docs/{}", second.unwrap_or("root"))
                    } else {
                        "Documentation: docs/ Root".to_string()
                    }
                }
                "licenses" => "Third-Party Licenses (`licenses/`)".to_string(),
                ".github" => format!("GitHub Automation: .github/{}", second.unwrap_or("root")),
                "gradle" => "Gradle Wrapper & Version Catalog (`gradle/`)".to_string(),
                other => format!("Ecosystem: {}/", other),
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Kotlin / Java / AIDL analyzers
// ---------------------------------------------------------------------------

fn analyze_kotlin(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut package: Option<String> = None;
    let mut internal_deps_set: BTreeSet<String> = BTreeSet::new();
    let mut internal_dep_count = 0usize;
    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();

    if rel_path.contains("/src/test/") || rel_path.contains("/src/androidTest/") {
        tags.insert("Unit Test".to_string());
    }

    let summary = extract_kdoc_or_line_doc(text);
    let cleaned = strip_c_style_comments_preserve_lines(text);

    for raw_line in cleaned.lines() {
        let line = raw_line.trim();
        if line.is_empty() {
            continue;
        }

        if package.is_none() {
            if let Some(rest) = line.strip_prefix("package ") {
                let pkg = rest
                    .split(|c: char| c.is_whitespace() || c == ';')
                    .next()
                    .unwrap_or("")
                    .trim();
                if !pkg.is_empty() {
                    package = Some(pkg.to_string());
                }
            }
        }

        if let Some(rest) = line.strip_prefix("import ") {
            let imp = rest
                .split(|c: char| c.is_whitespace() || c == ';')
                .next()
                .unwrap_or("")
                .trim();
            if imp.starts_with("com.nosih.") {
                internal_dep_count += 1;
                internal_deps_set.insert(shorten_kotlin_import(imp));
            }
            continue;
        }

        if line.contains("@Composable") {
            tags.insert("@Composable".to_string());
        }
        if line.contains("@Test") || line.contains("@ParameterizedTest") {
            tags.insert("@Test".to_string());
        }
        if line.contains("@Serializable") {
            tags.insert("@Serializable".to_string());
        }
        if line.contains("external fun ") || line.starts_with("external ") {
            tags.insert("JNI external".to_string());
        }
        if line.contains("suspend fun ") {
            tags.insert("Coroutines".to_string());
        }

        if let Some(sym) = extract_kotlin_type_decl(line) {
            if !symbols.contains(&sym) {
                symbols.push(sym);
            }
        } else if let Some(m) = extract_kotlin_fun_decl(line) {
            if !methods.contains(&m) {
                methods.push(m);
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let internal_deps: Vec<String> = internal_deps_set
        .into_iter()
        .take(MAX_INTERNAL_DEPS)
        .collect();

    let final_summary = if !summary.is_empty() {
        summary
    } else if !symbols.is_empty() {
        format!(
            "Kotlin source defining {}.",
            symbols.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
        )
    } else if !methods.is_empty() {
        format!(
            "Kotlin module providing top-level functions ({}).",
            methods.iter().take(4).cloned().collect::<Vec<_>>().join(", ")
        )
    } else {
        fallback_summary(rel_path, "Kotlin", &symbols)
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Kotlin".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: package,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count,
        internal_deps,
        summary: final_summary,
    }
}

fn analyze_java(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut package: Option<String> = None;
    let mut internal_deps_set: BTreeSet<String> = BTreeSet::new();
    let mut internal_dep_count = 0usize;
    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();

    if rel_path.contains("/src/test/") || rel_path.contains("/src/androidTest/") {
        tags.insert("Unit Test".to_string());
    }

    let summary = extract_kdoc_or_line_doc(text);
    let cleaned = strip_c_style_comments_preserve_lines(text);

    for raw_line in cleaned.lines() {
        let line = raw_line.trim();
        if line.is_empty() {
            continue;
        }
        if package.is_none() {
            if let Some(rest) = line.strip_prefix("package ") {
                let pkg = rest.trim_end_matches(';').trim();
                if !pkg.is_empty() {
                    package = Some(pkg.to_string());
                }
            }
        }
        if let Some(rest) = line.strip_prefix("import ") {
            let imp = rest
                .trim_start_matches("static ")
                .trim_end_matches(';')
                .trim();
            if imp.starts_with("com.nosih.") {
                internal_dep_count += 1;
                internal_deps_set.insert(shorten_kotlin_import(imp));
            }
            continue;
        }
        if line.contains("@Test") {
            tags.insert("@Test".to_string());
        }
        if line.contains(" native ") {
            tags.insert("JNI native".to_string());
        }

        if let Some(sym) = extract_java_type_decl(line) {
            if !symbols.contains(&sym) {
                symbols.push(sym);
            }
        } else if let Some(m) = extract_java_public_method(line) {
            if !methods.contains(&m) {
                methods.push(m);
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let internal_deps: Vec<String> = internal_deps_set
        .into_iter()
        .take(MAX_INTERNAL_DEPS)
        .collect();

    let final_summary = if !summary.is_empty() {
        summary
    } else if !symbols.is_empty() {
        format!(
            "Java source declaring {}.",
            symbols.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
        )
    } else {
        fallback_summary(rel_path, "Java", &symbols)
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Java".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: package,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count,
        internal_deps,
        summary: final_summary,
    }
}

fn analyze_aidl(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut package: Option<String> = None;
    let mut internal_deps_set: BTreeSet<String> = BTreeSet::new();
    let mut internal_dep_count = 0usize;
    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags = vec!["AIDL IPC".to_string()];

    let summary = extract_kdoc_or_line_doc(text);
    let cleaned = strip_c_style_comments_preserve_lines(text);

    for raw_line in cleaned.lines() {
        let line = raw_line.trim();
        if line.is_empty() {
            continue;
        }
        if package.is_none() {
            if let Some(rest) = line.strip_prefix("package ") {
                let pkg = rest.trim_end_matches(';').trim();
                if !pkg.is_empty() {
                    package = Some(pkg.to_string());
                }
            }
        }
        if let Some(rest) = line.strip_prefix("import ") {
            let imp = rest.trim_end_matches(';').trim();
            if imp.starts_with("com.nosih.") {
                internal_dep_count += 1;
                internal_deps_set.insert(shorten_kotlin_import(imp));
            }
            continue;
        }
        if let Some(sym) = extract_aidl_type_decl(line) {
            if !symbols.contains(&sym) {
                symbols.push(sym);
            }
        } else if let Some(m) = extract_aidl_method(line) {
            if !methods.contains(&m) {
                methods.push(m);
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    if total_methods > 0 {
        tags.push(format!("{} RPCs", total_methods));
    }
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let internal_deps: Vec<String> = internal_deps_set
        .into_iter()
        .take(MAX_INTERNAL_DEPS)
        .collect();

    let final_summary = if !summary.is_empty() {
        format!("{} ({} Binder RPC methods).", summary.trim_end_matches('.'), total_methods)
    } else {
        format!(
            "Android Binder AIDL interface ({}) defining {} IPC methods.",
            symbols.first().map(|s| s.as_str()).unwrap_or("IPC"),
            total_methods
        )
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "AIDL".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: package,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags,
        internal_dep_count,
        internal_deps,
        summary: final_summary,
    }
}

// ---------------------------------------------------------------------------
// C / C++ / Header analyzer
// ---------------------------------------------------------------------------

fn analyze_cpp(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    ext: &str,
    text: &str,
) -> FileDoc {
    let language = match ext {
        "c" => "C",
        "h" | "hpp" | "hh" => "C/C++ Header",
        _ => "C++",
    }
    .to_string();

    let summary = extract_cpp_leading_doc(text);
    let mut namespaces: BTreeSet<String> = BTreeSet::new();
    let mut symbols: Vec<String> = Vec::new();
    let mut jni_exports: Vec<String> = Vec::new();
    let mut local_includes: BTreeSet<String> = BTreeSet::new();
    let mut local_include_count = 0usize;
    let mut tags: BTreeSet<String> = BTreeSet::new();

    // Hardware & acceleration feature detection
    if text.contains("arm_neon.h")
        || text.contains("__ARM_NEON")
        || text.contains("vfmaq_")
        || text.contains("vmlaq_")
        || text.contains("vld1q_")
        || text.contains("float32x4_t")
    {
        tags.insert("ARM64 NEON".to_string());
    }
    if text.contains("vdotq_")
        || text.contains("HWCAP_ASIMDDP")
        || text.contains("__ARM_FEATURE_DOTPROD")
        || text.contains("ASIMDDP")
    {
        tags.insert("DotProd".to_string());
    }
    if text.contains("__ARM_FEATURE_FP16")
        || text.contains("float16_t")
        || text.contains("HWCAP_FPHP")
        || text.contains("HWCAP_ASIMDHP")
        || text.contains("vcvt_f16_f32")
    {
        tags.insert("FP16".to_string());
    }
    if text.contains("immintrin.h") || text.contains("__AVX2__") || text.contains("_mm256_") {
        tags.insert("AVX2".to_string());
    }
    if text.contains("sched_setaffinity") || text.contains("CPU_SET(") {
        tags.insert("sched_setaffinity".to_string());
    }
    if text.contains("__CUDACC__")
        || text.contains("cuda_runtime")
        || text.contains("cudaMalloc")
        || text.contains("__global__")
    {
        tags.insert("CUDA".to_string());
    }
    if text.contains("vulkan/vulkan.h")
        || text.contains("VkInstance")
        || text.contains("VkDevice")
        || text.contains("VK_SUCCESS")
    {
        tags.insert("Vulkan".to_string());
    }
    if text.contains("QnnInterface")
        || text.contains("QnnBackend")
        || text.contains("libQnn")
        || text.contains("QnnContext")
    {
        tags.insert("QNN".to_string());
    }
    if text.contains("NeuralNetworks.h") || text.contains("ANeuralNetworks") {
        tags.insert("NNAPI".to_string());
    }
    if text.contains("#include <omp.h>") || text.contains("#pragma omp") {
        tags.insert("OpenMP".to_string());
    }
    if rel_path.contains("test_") || rel_path.contains("/tests/") {
        tags.insert("C++ Test".to_string());
    }

    let cleaned = strip_c_style_comments_preserve_lines(text);

    for raw_line in cleaned.lines() {
        let line = raw_line.trim();
        if line.is_empty() {
            continue;
        }

        if let Some(rest) = line.strip_prefix("#include") {
            let trimmed = rest.trim();
            if let Some(after_q) = trimmed.strip_prefix('"') {
                if let Some(end_q) = after_q.find('"') {
                    let inc = &after_q[..end_q];
                    if !inc.is_empty() {
                        local_include_count += 1;
                        local_includes.insert(inc.to_string());
                    }
                }
            }
            continue;
        }

        // Namespaces
        if let Some(rest) = line.strip_prefix("namespace ") {
            let ns = rest
                .split(|c: char| c.is_whitespace() || c == '{' || c == ';')
                .next()
                .unwrap_or("")
                .trim();
            if !ns.is_empty() && ns != "{" && is_valid_cpp_ns(ns) {
                namespaces.insert(ns.to_string());
            }
        }

        // Class / struct / enum definitions (skip forward declarations ending with ';')
        if let Some(sym) = extract_cpp_type_decl(line) {
            if !symbols.contains(&sym) {
                symbols.push(sym);
            }
        }

        // Scan for JNI Java_* exports
        extract_jni_exports_from_line(line, &mut jni_exports);
    }

    if !jni_exports.is_empty() {
        tags.insert(format!("JNI ({} exports)", jni_exports.len()));
    }

    let mut methods: Vec<String> = Vec::new();
    if !jni_exports.is_empty() {
        for j in &jni_exports {
            methods.push(shorten_jni_name(j));
        }
    } else if text.contains("int main(") || text.contains("int main (") {
        methods.push("main".to_string());
        tags.insert("Executable Entrypoint".to_string());
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let ns_string = if namespaces.is_empty() {
        None
    } else {
        Some(
            namespaces
                .iter()
                .take(3)
                .cloned()
                .collect::<Vec<_>>()
                .join(", "),
        )
    };

    let internal_deps: Vec<String> = local_includes.into_iter().take(MAX_INTERNAL_DEPS).collect();

    let final_summary = if !summary.is_empty() {
        summary
    } else if !jni_exports.is_empty() {
        format!(
            "Native JNI bridge exporting {} Java_* entrypoints into the MobileFineTuner C++17 runtime.",
            jni_exports.len()
        )
    } else if !symbols.is_empty() {
        format!(
            "{} defining {}.",
            language,
            symbols.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
        )
    } else {
        fallback_summary(rel_path, &language, &symbols)
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language,
        bytes,
        loc,
        is_binary: false,
        package_or_ns: ns_string,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count: local_include_count,
        internal_deps,
        summary: final_summary,
    }
}

// ---------------------------------------------------------------------------
// Rust analyzer
// ---------------------------------------------------------------------------

fn analyze_rust(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut doc_lines: Vec<String> = Vec::new();
    let mut saw_inner_doc = false;
    for raw in text.lines() {
        let t = raw.trim();
        if let Some(rest) = t.strip_prefix("//!") {
            saw_inner_doc = true;
            let s = rest.trim();
            if !s.is_empty() {
                doc_lines.push(s.to_string());
            } else if !doc_lines.is_empty() {
                break;
            }
        } else if saw_inner_doc {
            break;
        } else if !t.is_empty() && !t.starts_with("#![") {
            break;
        }
    }
    let summary = if !doc_lines.is_empty() {
        truncate_utf8(&collapse_ws(&doc_lines.join(" ")), MAX_SUMMARY_CHARS)
    } else {
        extract_rust_outer_doc(text)
    };

    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();
    let mut internal_deps_set: BTreeSet<String> = BTreeSet::new();
    let mut internal_dep_count = 0usize;

    let role = if rel_path.ends_with("/src/main.rs") || rel_path == "src/main.rs" {
        tags.insert("Binary Entrypoint".to_string());
        "CLI binary entrypoint"
    } else if rel_path.ends_with("/src/lib.rs") || rel_path == "src/lib.rs" {
        tags.insert("Crate Root".to_string());
        "Library crate root"
    } else if rel_path.ends_with("/build.rs") {
        tags.insert("Build Script".to_string());
        "Cargo build script"
    } else if rel_path.contains("/tests/") {
        tags.insert("Integration Test".to_string());
        "Integration test module"
    } else {
        "Rust library module"
    };

    if text.contains("#[cfg(test)]") {
        tags.insert("Unit Tests".to_string());
    }

    for raw in text.lines() {
        let line = raw.trim();
        if line.starts_with("//") || line.is_empty() {
            continue;
        }
        if let Some(rest) = line.strip_prefix("use crate::") {
            let target = rest.trim_end_matches(';').trim();
            if !target.is_empty() {
                internal_dep_count += 1;
                internal_deps_set.insert(format!("crate::{}", target));
            }
        }
        if let Some(sym) = extract_rust_pub_item(line) {
            if !symbols.contains(&sym) {
                symbols.push(sym);
            }
        } else if let Some(func) = extract_rust_pub_fn(line) {
            if !methods.contains(&func) {
                methods.push(func);
            }
        } else if line.starts_with("fn main(") {
            if !methods.contains(&"main".to_string()) {
                methods.push("main".to_string());
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let final_summary = if !summary.is_empty() {
        summary
    } else if !symbols.is_empty() {
        format!(
            "{} exporting {}.",
            role,
            symbols.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
        )
    } else {
        format!("{} ({}).", role, file_name_str(rel_path))
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Rust".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: extract_rust_crate_name(rel_path),
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count,
        internal_deps: internal_deps_set.into_iter().take(MAX_INTERNAL_DEPS).collect(),
        summary: final_summary,
    }
}

// ---------------------------------------------------------------------------
// Go / Python / Shell analyzers
// ---------------------------------------------------------------------------

fn analyze_go(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut package: Option<String> = None;
    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();

    if rel_path.ends_with("_test.go") {
        tags.insert("Go Test".to_string());
    }
    if text.contains("net/http") {
        tags.insert("HTTP".to_string());
    }
    if text.contains("websocket") {
        tags.insert("WebSocket".to_string());
    }

    let summary = extract_kdoc_or_line_doc(text);

    for raw in text.lines() {
        let line = raw.trim();
        if package.is_none() {
            if let Some(rest) = line.strip_prefix("package ") {
                let p = rest.split_whitespace().next().unwrap_or("");
                if !p.is_empty() {
                    package = Some(p.to_string());
                }
            }
        }
        if let Some(rest) = line.strip_prefix("type ") {
            let mut parts = rest.split_whitespace();
            if let (Some(name), Some(kind)) = (parts.next(), parts.next()) {
                if kind == "struct" || kind == "interface" {
                    let s = format!("{} {}", kind, name);
                    if !symbols.contains(&s) {
                        symbols.push(s);
                    }
                }
            }
        } else if let Some(rest) = line.strip_prefix("func ") {
            let fn_name = if let Some(after_recv) = rest.strip_prefix('(') {
                after_recv
                    .split_once(')')
                    .map(|(_, tail)| tail.trim())
                    .and_then(|t| t.split('(').next())
                    .map(|n| n.trim())
            } else {
                rest.split('(').next().map(|n| n.trim())
            };
            if let Some(name) = fn_name {
                if !name.is_empty() && is_ident(name) {
                    if name == "main" {
                        tags.insert("CLI/Server Entrypoint".to_string());
                    }
                    if !methods.contains(&name.to_string()) {
                        methods.push(name.to_string());
                    }
                }
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let final_summary = if !summary.is_empty() {
        summary
    } else {
        format!(
            "Go package `{}` source ({} types, {} functions).",
            package.as_deref().unwrap_or("main"),
            total_symbols,
            total_methods
        )
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Go".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: package,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary: final_summary,
    }
}

fn analyze_python(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let summary = extract_python_docstring(text);
    let mut symbols: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();

    if text.contains("if __name__ == \"__main__\"") || text.contains("if __name__ == '__main__'") {
        tags.insert("CLI Entrypoint".to_string());
    }
    if text.contains("argparse") || text.contains("click.") {
        tags.insert("CLI Tool".to_string());
    }
    if rel_path.contains("test_") || text.contains("import unittest") || text.contains("import pytest") {
        tags.insert("Python Test".to_string());
    }

    for raw in text.lines() {
        // Top-level only (no leading indentation)
        if raw.starts_with(' ') || raw.starts_with('\t') {
            continue;
        }
        let line = raw.trim();
        if let Some(rest) = line.strip_prefix("class ") {
            let name = rest
                .split(|c: char| c == '(' || c == ':' || c.is_whitespace())
                .next()
                .unwrap_or("");
            if is_ident(name) {
                let s = format!("class {}", name);
                if !symbols.contains(&s) {
                    symbols.push(s);
                }
            }
        } else if let Some(rest) = line
            .strip_prefix("def ")
            .or_else(|| line.strip_prefix("async def "))
        {
            let name = rest.split('(').next().unwrap_or("").trim();
            if is_ident(name) && !methods.contains(&name.to_string()) {
                methods.push(name.to_string());
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let final_summary = if !summary.is_empty() {
        summary
    } else if tags.contains("Python Test") {
        format!("Python automated test/audit suite ({} functions).", total_methods)
    } else if tags.contains("CLI Entrypoint") {
        format!("Executable Python CLI script ({} top-level functions).", total_methods)
    } else {
        format!("Python module ({} classes, {} functions).", total_symbols, total_methods)
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Python".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary: final_summary,
    }
}

fn analyze_shell(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    fname: &str,
    ext: &str,
    text: &str,
) -> FileDoc {
    let language = if ext == "bat" { "Batch Script" } else { "Shell" }.to_string();
    let mut doc_lines: Vec<String> = Vec::new();
    let mut methods: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();

    if fname == "gradlew" || fname == "gradlew.bat" {
        tags.insert("Gradle Wrapper".to_string());
    }
    if text.contains("adb ") {
        tags.insert("ADB".to_string());
    }
    if text.contains("cmake") || text.contains("ANDROID_NDK") {
        tags.insert("Native Build".to_string());
    }
    if text.contains("docker") {
        tags.insert("Docker".to_string());
    }

    let mut started_doc = false;
    for (idx, raw) in text.lines().enumerate() {
        let line = raw.trim();
        if idx == 0 && line.starts_with("#!") {
            continue;
        }
        if doc_lines.len() < 3 {
            if let Some(rest) = line.strip_prefix('#') {
                let c = rest.trim().trim_start_matches('=').trim_start_matches('-').trim();
                if !c.is_empty() && !c.starts_with("!/") && !is_license_line(c) {
                    started_doc = true;
                    doc_lines.push(c.to_string());
                }
            } else if started_doc && !line.is_empty() {
                // stop collecting header doc once code begins
                started_doc = false;
            }
        }

        // Shell function declarations
        if let Some(rest) = line.strip_prefix("function ") {
            let name = rest
                .split(|c: char| c == '(' || c == '{' || c.is_whitespace())
                .next()
                .unwrap_or("");
            if is_ident(name) && !methods.contains(&name.to_string()) {
                methods.push(name.to_string());
            }
        } else if line.contains("()") && (line.ends_with('{') || line.ends_with("()")) {
            let name = line.split("()").next().unwrap_or("").trim();
            if is_ident(name) && !methods.contains(&name.to_string()) {
                methods.push(name.to_string());
            }
        }
    }

    let total_methods = methods.len();
    methods.truncate(MAX_METHODS);

    let summary = if fname == "gradlew" || fname == "gradlew.bat" {
        "Gradle Wrapper launcher script bootstrapping the project Gradle distribution.".to_string()
    } else if !doc_lines.is_empty() {
        truncate_utf8(&collapse_ws(&doc_lines.join(" ")), MAX_SUMMARY_CHARS)
    } else {
        format!("Automation shell script (`{}`).", fname)
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language,
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols: Vec::new(),
        total_symbols: 0,
        methods,
        total_methods,
        tags: tags.into_iter().collect(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

// ---------------------------------------------------------------------------
// XML / Gradle / CMake / JSON / Markdown / TOML / ProGuard / Web analyzers
// ---------------------------------------------------------------------------

fn analyze_xml(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    fname: &str,
    text: &str,
) -> FileDoc {
    let root_tag = extract_xml_root_tag(text).unwrap_or_else(|| "xml".to_string());
    let mut symbols: Vec<String> = vec![format!("<{}>", root_tag)];
    let mut tags: BTreeSet<String> = BTreeSet::new();
    let summary: String;

    if fname == "AndroidManifest.xml" || root_tag == "manifest" {
        tags.insert("AndroidManifest".to_string());
        let perms = count_xml_tag(text, "uses-permission");
        let activities = extract_xml_component_names(text, "activity");
        let services = extract_xml_component_names(text, "service");
        let receivers = extract_xml_component_names(text, "receiver");
        let providers = extract_xml_component_names(text, "provider");

        for a in activities.iter().take(4) {
            symbols.push(format!("activity:{}", a));
        }
        for s in services.iter().take(4) {
            symbols.push(format!("service:{}", s));
        }
        for r in receivers.iter().take(2) {
            symbols.push(format!("receiver:{}", r));
        }
        for p in providers.iter().take(2) {
            symbols.push(format!("provider:{}", p));
        }

        summary = format!(
            "Android manifest declaring {} {}, {} {}, {} {}, {} {}, {} {}.",
            perms,
            plural(perms, "permission", "permissions"),
            activities.len(),
            plural(activities.len(), "activity", "activities"),
            services.len(),
            plural(services.len(), "service", "services"),
            receivers.len(),
            plural(receivers.len(), "receiver", "receivers"),
            providers.len(),
            plural(providers.len(), "provider", "providers")
        );
    } else if root_tag == "resources" {
        tags.insert("Android Resources".to_string());
        let strings = count_xml_tag(text, "string");
        let plurals = count_xml_tag(text, "plurals");
        let arrays = count_xml_tag(text, "string-array");
        let colors = count_xml_tag(text, "color");
        let styles = count_xml_tag(text, "style");
        let dimens = count_xml_tag(text, "dimen");
        let mut parts: Vec<String> = Vec::new();
        if strings > 0 {
            parts.push(format!("{} strings", strings));
        }
        if plurals > 0 {
            parts.push(format!("{} plurals", plurals));
        }
        if arrays > 0 {
            parts.push(format!("{} arrays", arrays));
        }
        if colors > 0 {
            parts.push(format!("{} colors", colors));
        }
        if styles > 0 {
            parts.push(format!("{} styles", styles));
        }
        if dimens > 0 {
            parts.push(format!("{} dimens", dimens));
        }
        if parts.is_empty() {
            summary = "Android XML resource definitions.".to_string();
        } else {
            summary = format!("Android XML resources containing {}.", parts.join(", "));
        }
    } else if root_tag == "vector" || root_tag == "shape" || root_tag == "selector" || root_tag == "adaptive-icon" || root_tag == "layer-list" {
        tags.insert("Android Drawable".to_string());
        summary = format!("Android `<{}>` drawable/icon resource.", root_tag);
    } else if root_tag == "accessibility-service" {
        tags.insert("Accessibility Config".to_string());
        summary = "Android AccessibilityService XML capability & event filter configuration.".to_string();
    } else if root_tag == "urlset" {
        let urls = count_xml_tag(text, "url");
        summary = format!("XML sitemap listing {} URLs.", urls);
    } else {
        summary = format!("XML document with root `<{}>`.", root_tag);
    }

    let total_symbols = symbols.len();
    symbols.truncate(MAX_SYMBOLS);

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "XML".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: tags.into_iter().collect(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_gradle_kts(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    fname: &str,
    text: &str,
) -> FileDoc {
    let mut symbols: Vec<String> = Vec::new();
    let mut internal_deps_set: BTreeSet<String> = BTreeSet::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();
    tags.insert("Gradle".to_string());

    let mut namespace: Option<String> = None;
    let mut app_id: Option<String> = None;
    let mut libs_dep_count = 0usize;

    for raw in text.lines() {
        let line = raw.trim();
        if let Some(v) = extract_quoted_after(line, "namespace =") {
            namespace = Some(v.clone());
            symbols.push(format!("namespace={}", v));
        }
        if let Some(v) = extract_quoted_after(line, "applicationId =") {
            app_id = Some(v.clone());
            symbols.push(format!("appId={}", v));
        }
        if line.contains("project(\":") {
            for dep in extract_all_quoted_prefixes(line, "project(\"") {
                internal_deps_set.insert(dep);
            }
        }
        if fname == "settings.gradle.kts" && line.starts_with("include(") {
            for part in line.split('"').skip(1).step_by(2) {
                internal_deps_set.insert(part.to_string());
            }
        }
        if line.starts_with("alias(libs.plugins.") {
            if let Some(p) = line.strip_prefix("alias(libs.plugins.") {
                let name = p.trim_end_matches(')').trim();
                if !name.is_empty() {
                    symbols.push(format!("plugin:{}", name));
                }
            }
        }
        if line.contains("implementation(libs.")
            || line.contains("api(libs.")
            || line.contains("testImplementation(libs.")
        {
            libs_dep_count += 1;
        }
    }

    let internal_dep_count = internal_deps_set.len();
    let internal_deps: Vec<String> = internal_deps_set.into_iter().take(MAX_INTERNAL_DEPS).collect();

    let summary = if fname == "settings.gradle.kts" {
        format!(
            "Gradle multi-module settings including {} modules ({}).",
            internal_dep_count,
            internal_deps.join(", ")
        )
    } else if let Some(ref aid) = app_id {
        format!(
            "Android application Gradle build (`{}` / `{}`) with {} internal modules and {} catalog dependencies.",
            aid,
            namespace.as_deref().unwrap_or("com.nosih"),
            internal_dep_count,
            libs_dep_count
        )
    } else if let Some(ref ns) = namespace {
        format!(
            "Gradle module build (`{}`) with {} internal project deps and {} library dependencies.",
            ns, internal_dep_count, libs_dep_count
        )
    } else {
        format!(
            "Gradle Kotlin DSL build script with {} internal module links and {} library declarations.",
            internal_dep_count, libs_dep_count
        )
    };

    let total_symbols = symbols.len();
    symbols.truncate(MAX_SYMBOLS);

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Gradle Kotlin DSL".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: namespace,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: tags.into_iter().collect(),
        internal_dep_count,
        internal_deps,
        summary,
    }
}

fn analyze_cmake(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut project_name: Option<String> = None;
    let mut symbols: Vec<String> = Vec::new();
    let mut tags: BTreeSet<String> = BTreeSet::new();
    tags.insert("CMake".to_string());

    for raw in text.lines() {
        let line = raw.trim();
        if line.starts_with('#') || line.is_empty() {
            continue;
        }
        let lower = line.to_ascii_lowercase();
        if project_name.is_none() && lower.starts_with("project(") {
            if let Some(arg) = extract_cmake_first_arg(line) {
                project_name = Some(arg.clone());
                symbols.push(format!("project({})", arg));
            }
        } else if lower.starts_with("add_library(") {
            if let Some(arg) = extract_cmake_first_arg(line) {
                symbols.push(format!("lib:{}", arg));
            }
        } else if lower.starts_with("add_executable(") {
            if let Some(arg) = extract_cmake_first_arg(line) {
                symbols.push(format!("exe:{}", arg));
            }
        }
        if line.contains("CMAKE_CXX_STANDARD 17") || line.contains("cxx_std_17") {
            tags.insert("C++17".to_string());
        }
        if line.contains("ANDROID") || line.contains("ndk") {
            tags.insert("Android NDK".to_string());
        }
    }

    let total_symbols = symbols.len();
    symbols.truncate(MAX_SYMBOLS);

    let summary = if let Some(ref p) = project_name {
        let t = total_symbols.saturating_sub(1);
        format!("CMake build configuration for `{}` ({} {}).", p, t, plural(t, "target", "targets"))
    } else {
        format!("CMake native build script declaring {} {}.", total_symbols, plural(total_symbols, "target", "targets"))
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "CMake".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: project_name,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: tags.into_iter().collect(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_json(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    ext: &str,
    text: &str,
) -> FileDoc {
    let language = if ext == "jsonl" { "JSONL" } else { "JSON" }.to_string();
    let (symbols, summary) = if ext == "jsonl" {
        let non_empty = text.lines().filter(|l| !l.trim().is_empty()).count();
        let first_line = text.lines().find(|l| !l.trim().is_empty()).unwrap_or("");
        let keys = extract_json_top_level_keys(first_line, MAX_SYMBOLS);
        let sum = format!(
            "JSON Lines dataset with {} records (fields: {}).",
            non_empty,
            if keys.is_empty() {
                "structured entries".to_string()
            } else {
                keys.iter().take(5).cloned().collect::<Vec<_>>().join(", ")
            }
        );
        (keys, sum)
    } else {
        let trimmed = text.trim_start();
        if trimmed.starts_with('{') {
            let keys = extract_json_top_level_keys(trimmed, 32);
            let total_k = keys.len();
            let shown: Vec<String> = keys.into_iter().take(MAX_SYMBOLS).collect();
            let sum = if shown.is_empty() {
                "Empty or minimal JSON object.".to_string()
            } else {
                format!(
                    "JSON configuration/data object with {} top-level keys ({}).",
                    total_k,
                    shown.iter().take(5).cloned().collect::<Vec<_>>().join(", ")
                )
            };
            (shown, sum)
        } else if trimmed.starts_with('[') {
            let item_count = count_json_top_level_array_items(trimmed);
            let sum = format!("JSON array containing {} top-level items.", item_count);
            (vec![format!("array[{}]", item_count)], sum)
        } else {
            (Vec::new(), "JSON data file.".to_string())
        }
    };

    let total_symbols = symbols.len();

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language,
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_markdown(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut h1: Option<String> = None;
    let mut h2s: Vec<String> = Vec::new();
    let mut lead_para: Option<String> = None;
    let mut in_fence = false;
    let mut in_frontmatter = false;

    for (idx, raw) in text.lines().enumerate() {
        let line = raw.trim();
        if idx == 0 && line == "---" {
            in_frontmatter = true;
            continue;
        }
        if in_frontmatter {
            if line == "---" {
                in_frontmatter = false;
            }
            continue;
        }
        if line.starts_with("```") {
            in_fence = !in_fence;
            continue;
        }
        if in_fence {
            continue;
        }
        if h1.is_none() {
            if let Some(rest) = line.strip_prefix("# ") {
                let t = rest.trim();
                if !t.is_empty() {
                    h1 = Some(truncate_utf8(t, 90));
                    continue;
                }
            }
        }
        if let Some(rest) = line.strip_prefix("## ") {
            let t = rest.trim();
            if !t.is_empty() {
                h2s.push(truncate_utf8(t, 60));
                continue;
            }
        }
        if lead_para.is_none()
            && !line.is_empty()
            && !line.starts_with('#')
            && !line.starts_with('!')
            && !line.starts_with('<')
            && !line.starts_with('|')
            && !line.starts_with("---")
        {
            lead_para = Some(truncate_utf8(&collapse_ws(line), 130));
        }
    }

    let total_symbols = h2s.len();
    let mut symbols: Vec<String> = h2s.into_iter().take(6).collect();
    if symbols.is_empty() {
        if let Some(ref title) = h1 {
            symbols.push(title.clone());
        }
    }

    let summary = match (&h1, &lead_para) {
        (Some(title), Some(para)) => {
            truncate_utf8(&format!("{} — {}", title, para), MAX_SUMMARY_CHARS)
        }
        (Some(title), None) => format!("Markdown documentation: {}.", title),
        (None, Some(para)) => para.clone(),
        (None, None) => format!("Markdown document (`{}`).", file_name_str(rel_path)),
    };

    let mut tags = Vec::new();
    if rel_path.contains("/prompts/") {
        tags.push("Agent Prompt".to_string());
    } else if rel_path.contains("/skills/") {
        tags.push("Skill Playbook".to_string());
    } else if rel_path.contains("/knowledge/") {
        tags.push("App/Site Knowledge".to_string());
    }

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "Markdown".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags,
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_toml(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    fname: &str,
    text: &str,
) -> FileDoc {
    let mut sections: Vec<String> = Vec::new();
    let mut pkg_name: Option<String> = None;
    let mut pkg_ver: Option<String> = None;
    let mut versions_cnt = 0usize;
    let mut libs_cnt = 0usize;
    let mut plugins_cnt = 0usize;
    let mut current_section = String::new();

    for raw in text.lines() {
        let line = raw.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        if line.starts_with('[') && line.ends_with(']') {
            let sec = line.trim_matches(|c| c == '[' || c == ']').trim().to_string();
            current_section = sec.clone();
            if !sections.contains(&sec) {
                sections.push(sec);
            }
            continue;
        }
        if current_section == "package" {
            if pkg_name.is_none() {
                if let Some(v) = extract_quoted_after(line, "name =") {
                    pkg_name = Some(v);
                }
            }
            if pkg_ver.is_none() {
                if let Some(v) = extract_quoted_after(line, "version =") {
                    pkg_ver = Some(v);
                }
            }
        } else if current_section == "versions" && line.contains('=') {
            versions_cnt += 1;
        } else if current_section == "libraries" && line.contains('=') {
            libs_cnt += 1;
        } else if current_section == "plugins" && line.contains('=') {
            plugins_cnt += 1;
        }
    }

    let total_symbols = sections.len();
    sections.truncate(MAX_SYMBOLS);

    let summary = if fname == "Cargo.toml" {
        match (&pkg_name, &pkg_ver) {
            (Some(n), Some(v)) => format!("Cargo package manifest for `{}` v{}.", n, v),
            (Some(n), None) => format!("Cargo package manifest for `{}`.", n),
            _ => "Cargo workspace/package manifest.".to_string(),
        }
    } else if fname == "libs.versions.toml" {
        format!(
            "Gradle version catalog defining {} versions, {} libraries, and {} plugins.",
            versions_cnt, libs_cnt, plugins_cnt
        )
    } else {
        format!("TOML configuration with sections: {}.", sections.join(", "))
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "TOML".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: pkg_name,
        symbols: sections,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_proguard(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut keep_cnt = 0usize;
    let mut dontwarn_cnt = 0usize;
    let mut symbols: Vec<String> = Vec::new();
    let mut first_comment: Option<String> = None;

    for raw in text.lines() {
        let line = raw.trim();
        if let Some(rest) = line.strip_prefix('#') {
            let c = rest.trim();
            if first_comment.is_none() && !c.is_empty() {
                first_comment = Some(truncate_utf8(c, 120));
            }
            continue;
        }
        if line.starts_with("-keep") {
            keep_cnt += 1;
            if symbols.len() < 6 {
                // Capture class target if present
                if let Some(idx) = line.find("class ") {
                    let target = line[idx + 6..]
                        .split(|c: char| c.is_whitespace() || c == '{')
                        .next()
                        .unwrap_or("");
                    if !target.is_empty() {
                        symbols.push(format!("keep:{}", target));
                    }
                }
            }
        } else if line.starts_with("-dontwarn") {
            dontwarn_cnt += 1;
        }
    }

    let total_symbols = symbols.len();
    let summary = if let Some(c) = first_comment {
        format!(
            "ProGuard/R8 shrinking rules ({} -keep, {} -dontwarn): {}.",
            keep_cnt, dontwarn_cnt, c
        )
    } else {
        format!(
            "ProGuard/R8 obfuscation & keep rules ({} -keep rules, {} -dontwarn rules).",
            keep_cnt, dontwarn_cnt
        )
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "ProGuard".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: vec!["R8/ProGuard".to_string()],
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_yaml(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let mut top_keys: Vec<String> = Vec::new();
    let mut name_val: Option<String> = None;

    for raw in text.lines() {
        if raw.starts_with(' ') || raw.starts_with('\t') || raw.starts_with('#') || raw.starts_with('-') {
            continue;
        }
        if let Some((k, v)) = raw.split_once(':') {
            let key = k.trim();
            if !key.is_empty() && !key.starts_with('{') {
                if key == "name" && name_val.is_none() {
                    let val = v.trim().trim_matches('"').trim_matches('\'');
                    if !val.is_empty() {
                        name_val = Some(val.to_string());
                    }
                }
                if !top_keys.contains(&key.to_string()) {
                    top_keys.push(key.to_string());
                }
            }
        }
    }

    let mut tags = Vec::new();
    if rel_path.starts_with(".github/workflows/") {
        tags.push("GitHub Actions".to_string());
    }

    let summary = if rel_path.starts_with(".github/workflows/") {
        format!(
            "GitHub Actions CI/CD workflow `{}`.",
            name_val.as_deref().unwrap_or(file_name_str(rel_path))
        )
    } else if rel_path.ends_with(".cff") {
        "Citation File Format (CFF) academic citation metadata.".to_string()
    } else if let Some(n) = name_val {
        format!("YAML configuration `{}` (keys: {}).", n, top_keys.iter().take(5).cloned().collect::<Vec<_>>().join(", "))
    } else {
        format!("YAML configuration (keys: {}).", top_keys.iter().take(6).cloned().collect::<Vec<_>>().join(", "))
    };

    let total_symbols = top_keys.len();
    top_keys.truncate(MAX_SYMBOLS);

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "YAML".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols: top_keys,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags,
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_html(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let title = extract_between_case_insensitive(text, "<title>", "</title>")
        .map(|s| truncate_utf8(&collapse_ws(&s), 100));
    let summary = match &title {
        Some(t) if !t.is_empty() => format!("HTML page: {}.", t),
        _ => format!("HTML document/template (`{}`).", file_name_str(rel_path)),
    };
    let symbols = title.into_iter().collect::<Vec<_>>();
    let total_symbols = symbols.len();

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "HTML".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods: Vec::new(),
        total_methods: 0,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_js(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    ext: &str,
    text: &str,
) -> FileDoc {
    let language = if ext == "ts" { "TypeScript" } else { "JavaScript" }.to_string();
    let summary = extract_kdoc_or_line_doc(text);
    let mut methods: Vec<String> = Vec::new();
    let mut symbols: Vec<String> = Vec::new();

    for raw in text.lines() {
        let line = raw.trim();
        let trimmed = line.strip_prefix("export ").unwrap_or(line);
        let trimmed = trimmed.strip_prefix("default ").unwrap_or(trimmed);
        let trimmed = trimmed.strip_prefix("async ").unwrap_or(trimmed);

        if let Some(rest) = trimmed.strip_prefix("function ") {
            let name = rest.split('(').next().unwrap_or("").trim();
            if is_ident(name) && !methods.contains(&name.to_string()) {
                methods.push(name.to_string());
            }
        } else if let Some(rest) = trimmed.strip_prefix("class ") {
            let name = rest
                .split(|c: char| c.is_whitespace() || c == '{')
                .next()
                .unwrap_or("");
            if is_ident(name) {
                let s = format!("class {}", name);
                if !symbols.contains(&s) {
                    symbols.push(s);
                }
            }
        }
    }

    let total_symbols = symbols.len();
    let total_methods = methods.len();
    symbols.truncate(MAX_SYMBOLS);
    methods.truncate(MAX_METHODS);

    let final_summary = if !summary.is_empty() {
        summary
    } else {
        format!(
            "{} module (`{}`: {} classes, {} functions).",
            language,
            file_name_str(rel_path),
            total_symbols,
            total_methods
        )
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language,
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols,
        total_symbols,
        methods,
        total_methods,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary: final_summary,
    }
}

fn analyze_css(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    text: &str,
) -> FileDoc {
    let vars = text.matches("--").count();
    let rules = text.matches('{').count();
    let summary = format!(
        "Stylesheet (`{}`) with ~{} rule blocks and {} CSS variable tokens.",
        file_name_str(rel_path),
        rules,
        vars
    );
    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language: "CSS".to_string(),
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols: Vec::new(),
        total_symbols: 0,
        methods: Vec::new(),
        total_methods: 0,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

fn analyze_generic_text(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    loc: usize,
    fname: &str,
    ext: &str,
    text: &str,
) -> FileDoc {
    let language = match (fname, ext) {
        ("Dockerfile", _) => "Dockerfile",
        ("Caddyfile", _) => "Caddyfile",
        ("LICENSE" | "NOTICE", _) | (_, "mit") => "License / Legal",
        (_, "properties") => "Properties",
        (_, "patch") => "Patch / Diff",
        (_, "mmd") => "Mermaid Diagram",
        (_, "svg") => "SVG Vector",
        (_, "txt") => "Plain Text",
        (_, "mod") => "Go Module",
        (_, "sum") => "Go Checksums",
        (_, "lock") => "Lockfile",
        (_, "gitignore" | "gitattributes" | "gitmodules" | "dockerignore") => "VCS / Ignore Config",
        (_, "example" | "conf" | "in") => "Config Template",
        (_, "log") => "Log File",
        _ => "Text / Config",
    }
    .to_string();

    let first_line = text
        .lines()
        .map(|l| l.trim())
        .find(|l| !l.is_empty() && !l.starts_with("---"))
        .map(|l| truncate_utf8(&collapse_ws(l), 120))
        .unwrap_or_default();

    let summary = match (fname, ext) {
        ("Dockerfile", _) => format!("Container image build specification ({} lines).", loc),
        ("Caddyfile", _) => "Caddy reverse-proxy TLS configuration.".to_string(),
        ("LICENSE", _) => format!("Software license text ({}).", first_line),
        ("llms.txt", _) => "LLM-friendly repository index and navigation summary.".to_string(),
        (".gitignore", _) => "Git ignore rules.".to_string(),
        (".gitattributes", _) => "Git path attributes and line-ending/LFS rules.".to_string(),
        (".nojekyll", _) => "GitHub Pages marker disabling Jekyll static processing.".to_string(),
        (_, "svg") => "Scalable Vector Graphics (SVG) architecture/brand illustration.".to_string(),
        (_, "properties") => format!("Key-value properties configuration ({} lines).", loc),
        (_, "patch") => format!("Source diff/patch file ({} lines).", loc),
        (_, "mmd") => format!("Mermaid architecture/flow diagram ({} lines).", loc),
        _ if !first_line.is_empty() => format!("{} — {}", language, first_line),
        _ => format!("{} file (`{}`).", language, fname),
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: String::new(),
        language,
        bytes,
        loc,
        is_binary: false,
        package_or_ns: None,
        symbols: Vec::new(),
        total_symbols: 0,
        methods: Vec::new(),
        total_methods: 0,
        tags: Vec::new(),
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary,
    }
}

// ---------------------------------------------------------------------------
// Binary / Asset analyzer
// ---------------------------------------------------------------------------

fn analyze_binary_asset(
    rel_path: &str,
    catalog: CatalogBucket,
    bytes: u64,
    ext: &str,
    fname: &str,
    header: &[u8],
) -> FileDoc {
    let mut tags: Vec<String> = vec!["Binary / Asset".to_string()];
    let (language, purpose) = match ext {
        "so" => {
            let arch = detect_elf_arch(header);
            if let Some(a) = arch {
                tags.push(a.to_string());
                (
                    "Native Shared Library (.so)",
                    format!("Compiled {} ELF shared library loaded at runtime via JNI/dlopen.", a),
                )
            } else {
                (
                    "Native Shared Library (.so)",
                    "Compiled native shared library loaded at runtime.".to_string(),
                )
            }
        }
        "aar" => {
            tags.push("Android Archive".to_string());
            (
                "Android Archive (.aar)",
                format!("Prebuilt Android AAR library bundle (`{}`).", fname),
            )
        }
        "jar" => {
            tags.push("JVM Archive".to_string());
            if fname == "gradle-wrapper.jar" {
                (
                    "JAR Archive (.jar)",
                    "Gradle Wrapper bootstrapper JAR archive.".to_string(),
                )
            } else {
                (
                    "JAR Archive (.jar)",
                    format!("Compiled JVM JAR archive (`{}`).", fname),
                )
            }
        }
        "xz" | "gz" | "tar" | "zip" | "zst" => {
            tags.push("Archive".to_string());
            if rel_path.contains("rootfs") {
                (
                    "Compressed Archive",
                    "Compressed Linux rootfs runtime payload bundled in app assets.".to_string(),
                )
            } else {
                (
                    "Compressed Archive",
                    format!("Compressed binary payload/archive (`.{}`).", ext),
                )
            }
        }
        "png" => {
            let dims = detect_png_dims(header);
            let dim_str = match dims {
                Some((w, h)) => format!(" ({}x{} px)", w, h),
                None => String::new(),
            };
            (
                "Image Asset (PNG)",
                format!("PNG raster image asset{} for UI/docs/branding.", dim_str),
            )
        }
        "webp" => (
            "Image Asset (WebP)",
            "WebP raster image/icon asset bundled for Android UI or docs.".to_string(),
        ),
        "jpg" | "jpeg" => (
            "Image Asset (JPEG)",
            "JPEG photographic/logo image asset.".to_string(),
        ),
        "gif" => {
            let dims = detect_gif_dims(header);
            let dim_str = match dims {
                Some((w, h)) => format!(" ({}x{} px)", w, h),
                None => String::new(),
            };
            (
                "Animated Image (GIF)",
                format!("Animated GIF demonstration/hero media asset{}.", dim_str),
            )
        }
        "mp4" | "webm" => (
            "Video Asset",
            "Video demonstration/hero media asset.".to_string(),
        ),
        "wav" | "ogg" | "mp3" => (
            "Audio Asset",
            "Audio fixture/sample asset (voice/ASR testing or playback).".to_string(),
        ),
        "ttf" | "otf" | "woff2" => (
            "Font Asset",
            "TrueType/OpenType typography font file.".to_string(),
        ),
        "bin" | "safetensors" | "gguf" | "onnx" | "pt" => {
            tags.push("Model / Tensor Data".to_string());
            (
                "Binary Tensor / Model Data",
                "Binary model weights, golden tensor fixture, or serialized ML artifact.".to_string(),
            )
        }
        _ => (
            "Binary / Asset",
            format!("Opaque binary asset (`{}`).", fname),
        ),
    };

    FileDoc {
        rel_path: rel_path.to_string(),
        catalog,
        group: compute_group(rel_path, catalog, None),
        language: language.to_string(),
        bytes,
        loc: 0,
        is_binary: true,
        package_or_ns: None,
        symbols: Vec::new(),
        total_symbols: 0,
        methods: Vec::new(),
        total_methods: 0,
        tags,
        internal_dep_count: 0,
        internal_deps: Vec::new(),
        summary: purpose,
    }
}

// ---------------------------------------------------------------------------
// Parsing & extraction helpers
// ---------------------------------------------------------------------------

fn file_name_str(rel_path: &str) -> &str {
    rel_path.rsplit('/').next().unwrap_or(rel_path)
}

fn file_extension_lower(rel_path: &str) -> String {
    let fname = file_name_str(rel_path);
    match fname.rsplit_once('.') {
        Some((stem, ext)) if !stem.is_empty() => ext.to_ascii_lowercase(),
        Some((_, ext)) => ext.to_ascii_lowercase(),
        None => String::new(),
    }
}

fn is_known_binary_ext(ext: &str) -> bool {
    matches!(
        ext,
        "so" | "aar"
            | "jar"
            | "xz"
            | "gz"
            | "zip"
            | "tar"
            | "zst"
            | "png"
            | "webp"
            | "jpg"
            | "jpeg"
            | "gif"
            | "ico"
            | "mp4"
            | "webm"
            | "mov"
            | "wav"
            | "mp3"
            | "ogg"
            | "ttf"
            | "otf"
            | "woff"
            | "woff2"
            | "bin"
            | "safetensors"
            | "gguf"
            | "onnx"
            | "apk"
            | "dex"
            | "class"
            | "pyc"
            | "o"
            | "a"
            | "pdf"
    )
}

fn looks_binary(bytes: &[u8]) -> bool {
    let sample_len = bytes.len().min(4096);
    bytes[..sample_len].contains(&0)
}

fn read_header_bytes(path: &Path, max_len: usize) -> Vec<u8> {
    let mut buf = vec![0u8; max_len];
    if let Ok(mut f) = File::open(path) {
        if let Ok(n) = f.read(&mut buf) {
            buf.truncate(n);
            return buf;
        }
    }
    Vec::new()
}

fn detect_elf_arch(header: &[u8]) -> Option<&'static str> {
    if header.len() >= 20 && &header[0..4] == b"\x7fELF" {
        let is_le = header[5] == 1;
        let e_machine = if is_le {
            u16::from_le_bytes([header[18], header[19]])
        } else {
            u16::from_be_bytes([header[18], header[19]])
        };
        return match e_machine {
            0xB7 => Some("ARM64/AArch64"),
            0x28 => Some("ARM32"),
            0x3E => Some("x86_64"),
            0x03 => Some("x86"),
            0xF3 => Some("RISC-V"),
            _ => Some("ELF"),
        };
    }
    None
}

fn detect_png_dims(header: &[u8]) -> Option<(u32, u32)> {
    if header.len() >= 24 && &header[0..8] == b"\x89PNG\r\n\x1a\n" && &header[12..16] == b"IHDR" {
        let w = u32::from_be_bytes([header[16], header[17], header[18], header[19]]);
        let h = u32::from_be_bytes([header[20], header[21], header[22], header[23]]);
        return Some((w, h));
    }
    None
}

fn detect_gif_dims(header: &[u8]) -> Option<(u16, u16)> {
    if header.len() >= 10 && (&header[0..6] == b"GIF89a" || &header[0..6] == b"GIF87a") {
        let w = u16::from_le_bytes([header[6], header[7]]);
        let h = u16::from_le_bytes([header[8], header[9]]);
        return Some((w, h));
    }
    None
}

fn count_lines(text: &str) -> usize {
    if text.is_empty() {
        return 0;
    }
    text.lines().count()
}

fn is_license_line(s: &str) -> bool {
    let lower = s.to_ascii_lowercase();
    lower.contains("copyright")
        || lower.contains("licensed under")
        || lower.contains("apache license")
        || lower.contains("spdx-license-identifier")
        || lower.contains("all rights reserved")
        || lower.contains("permission is hereby granted")
}

fn extract_kdoc_or_line_doc(text: &str) -> String {
    // Try up to the first 3 block doc comments `/** ... */`, skipping pure license headers.
    let mut search_from = 0usize;
    let mut attempts = 0usize;
    while attempts < 3 {
        let slice = &text[search_from..];
        let start_rel = match slice.find("/**") {
            Some(i) => i,
            None => break,
        };
        // Don't pick a KDoc buried deep inside the file (keep within first ~4000 bytes).
        if search_from + start_rel > 4500 {
            break;
        }
        let after_open = &slice[start_rel + 3..];
        let end_rel = match after_open.find("*/") {
            Some(i) => i,
            None => break,
        };
        let block = &after_open[..end_rel];
        search_from = search_from + start_rel + 3 + end_rel + 2;
        attempts += 1;

        let cleaned = clean_block_doc(block);
        if !cleaned.is_empty() && !is_license_line(&cleaned) {
            return truncate_utf8(&cleaned, MAX_SUMMARY_CHARS);
        }
    }

    // Fallback: leading `//` comment lines near the top of the file (before declarations).
    let mut lines_buf: Vec<String> = Vec::new();
    for (idx, raw) in text.lines().enumerate() {
        if idx > 45 {
            break;
        }
        let line = raw.trim();
        if line.is_empty()
            || line.starts_with("package ")
            || line.starts_with("import ")
            || line.starts_with("@file:")
        {
            if !lines_buf.is_empty() {
                break;
            }
            continue;
        }
        if let Some(rest) = line.strip_prefix("//") {
            let c = rest.trim().trim_start_matches('/').trim();
            if !c.is_empty() && !is_license_line(c) {
                lines_buf.push(c.to_string());
                if lines_buf.len() >= 2 {
                    break;
                }
            }
        } else {
            break;
        }
    }
    if !lines_buf.is_empty() {
        return truncate_utf8(&collapse_ws(&lines_buf.join(" ")), MAX_SUMMARY_CHARS);
    }

    String::new()
}

fn extract_cpp_leading_doc(text: &str) -> String {
    // Check block comments in top 2500 bytes, skipping license banners.
    let mut search_from = 0usize;
    let mut attempts = 0usize;
    while attempts < 3 {
        let slice = &text[search_from..];
        let start_rel = match slice.find("/*") {
            Some(i) => i,
            None => break,
        };
        if search_from + start_rel > 2500 {
            break;
        }
        let after_open = &slice[start_rel + 2..];
        let end_rel = match after_open.find("*/") {
            Some(i) => i,
            None => break,
        };
        let block = after_open[..end_rel].trim_start_matches('*');
        search_from = search_from + start_rel + 2 + end_rel + 2;
        attempts += 1;
        let cleaned = clean_block_doc(block);
        if !cleaned.is_empty() && !is_license_line(&cleaned) {
            return truncate_utf8(&cleaned, MAX_SUMMARY_CHARS);
        }
    }

    let mut lines_buf: Vec<String> = Vec::new();
    for (idx, raw) in text.lines().enumerate() {
        if idx > 30 {
            break;
        }
        let line = raw.trim();
        if line.is_empty()
            || line.starts_with("#pragma")
            || line.starts_with("#ifndef")
            || line.starts_with("#define")
            || line.starts_with("#endif")
            || line.starts_with("#include")
        {
            if !lines_buf.is_empty() {
                break;
            }
            continue;
        }
        if let Some(rest) = line.strip_prefix("//") {
            let c = rest.trim().trim_start_matches('/').trim();
            if !c.is_empty()
                && !is_license_line(c)
                && !c.chars().all(|ch| ch == '=' || ch == '-' || ch == '*')
            {
                lines_buf.push(c.to_string());
                if lines_buf.len() >= 2 {
                    break;
                }
            }
        } else {
            break;
        }
    }
    if !lines_buf.is_empty() {
        truncate_utf8(&collapse_ws(&lines_buf.join(" ")), MAX_SUMMARY_CHARS)
    } else {
        String::new()
    }
}

fn extract_rust_outer_doc(text: &str) -> String {
    let mut lines_buf: Vec<String> = Vec::new();
    for raw in text.lines().take(40) {
        let t = raw.trim();
        if let Some(rest) = t.strip_prefix("///") {
            let s = rest.trim();
            if !s.is_empty() {
                lines_buf.push(s.to_string());
                if lines_buf.len() >= 2 {
                    break;
                }
            }
        } else if !lines_buf.is_empty() {
            break;
        }
    }
    if lines_buf.is_empty() {
        String::new()
    } else {
        truncate_utf8(&collapse_ws(&lines_buf.join(" ")), MAX_SUMMARY_CHARS)
    }
}

fn extract_python_docstring(text: &str) -> String {
    let mut lines = text.lines().peekable();
    // Skip shebang, encoding, blank lines, and leading comments while collecting fallback comments.
    let mut leading_comments: Vec<String> = Vec::new();
    while let Some(&raw) = lines.peek() {
        let t = raw.trim();
        if t.is_empty() {
            lines.next();
            continue;
        }
        if t.starts_with("#!") || t.contains("coding:") {
            lines.next();
            continue;
        }
        if let Some(rest) = t.strip_prefix('#') {
            let c = rest.trim();
            if !c.is_empty() && !is_license_line(c) && leading_comments.len() < 2 {
                leading_comments.push(c.to_string());
            }
            lines.next();
            continue;
        }
        break;
    }

    if let Some(first) = lines.next() {
        let t = first.trim();
        let delim = if t.starts_with("\"\"\"") {
            Some("\"\"\"")
        } else if t.starts_with("'''") {
            Some("'''")
        } else if t.starts_with("r\"\"\"") {
            Some("\"\"\"")
        } else {
            None
        };

        if let Some(d) = delim {
            let after_start = t.trim_start_matches('r').strip_prefix(d).unwrap_or("");
            if let Some(end_idx) = after_start.find(d) {
                let single = after_start[..end_idx].trim();
                if !single.is_empty() {
                    return truncate_utf8(&collapse_ws(single), MAX_SUMMARY_CHARS);
                }
            } else {
                let mut buf = Vec::new();
                if !after_start.trim().is_empty() {
                    buf.push(after_start.trim().to_string());
                }
                for next_line in lines {
                    let nt = next_line.trim();
                    if let Some(end_idx) = nt.find(d) {
                        let tail = nt[..end_idx].trim();
                        if !tail.is_empty() {
                            buf.push(tail.to_string());
                        }
                        break;
                    }
                    if nt.is_empty() && !buf.is_empty() {
                        break;
                    }
                    if !nt.is_empty() {
                        buf.push(nt.to_string());
                    }
                }
                if !buf.is_empty() {
                    return truncate_utf8(&collapse_ws(&buf.join(" ")), MAX_SUMMARY_CHARS);
                }
            }
        }
    }

    if !leading_comments.is_empty() {
        truncate_utf8(&collapse_ws(&leading_comments.join(" ")), MAX_SUMMARY_CHARS)
    } else {
        String::new()
    }
}

fn strip_javadoc_inline_tags(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    let mut rest = s;
    while let Some(pos) = rest.find("{@") {
        out.push_str(&rest[..pos]);
        let after = &rest[pos + 2..];
        if let Some(close) = after.find('}') {
            let inner = &after[..close];
            if let Some((_, val)) = inner.split_once(char::is_whitespace) {
                out.push_str(val.trim());
            } else {
                out.push_str(inner.trim());
            }
            rest = &after[close + 1..];
        } else {
            out.push_str("{@");
            rest = after;
        }
    }
    out.push_str(rest);
    out
}

fn plural<'a>(n: usize, singular: &'a str, plural_word: &'a str) -> &'a str {
    if n == 1 {
        singular
    } else {
        plural_word
    }
}

fn clean_block_doc(block: &str) -> String {
    let mut parts: Vec<String> = Vec::new();
    for raw in block.lines() {
        let cleaned = raw.trim().trim_start_matches('*').trim();
        if cleaned.is_empty() {
            if !parts.is_empty() {
                break;
            }
            continue;
        }
        if cleaned.starts_with('@') {
            break;
        }
        parts.push(strip_javadoc_inline_tags(cleaned));
        if parts.len() >= 3 {
            break;
        }
    }
    collapse_ws(&parts.join(" "))
}

/// Strips `/* ... */` and `// ...` comments while keeping newlines aligned and
/// respecting double-quoted strings.
fn strip_c_style_comments_preserve_lines(src: &str) -> String {
    let bytes = src.as_bytes();
    let len = bytes.len();
    let mut out = Vec::with_capacity(len);
    let mut i = 0usize;
    let mut in_block = false;
    let mut in_line = false;
    let mut in_string = false;

    while i < len {
        if in_line {
            if bytes[i] == b'\n' {
                in_line = false;
                out.push(b'\n');
            }
            i += 1;
            continue;
        }
        if in_block {
            if bytes[i] == b'\n' {
                out.push(b'\n');
                i += 1;
            } else if bytes[i] == b'*' && i + 1 < len && bytes[i + 1] == b'/' {
                in_block = false;
                out.push(b' ');
                i += 2;
            } else {
                i += 1;
            }
            continue;
        }
        if in_string {
            out.push(bytes[i]);
            if bytes[i] == b'\\' && i + 1 < len {
                out.push(bytes[i + 1]);
                i += 2;
                continue;
            }
            if bytes[i] == b'"' {
                in_string = false;
            }
            i += 1;
            continue;
        }

        if bytes[i] == b'"' {
            in_string = true;
            out.push(b'"');
            i += 1;
        } else if bytes[i] == b'/' && i + 1 < len && bytes[i + 1] == b'/' {
            in_line = true;
            i += 2;
        } else if bytes[i] == b'/' && i + 1 < len && bytes[i + 1] == b'*' {
            in_block = true;
            i += 2;
        } else {
            out.push(bytes[i]);
            i += 1;
        }
    }

    String::from_utf8_lossy(&out).into_owned()
}

fn shorten_kotlin_import(imp: &str) -> String {
    let trimmed = imp.strip_prefix("com.nosih.").unwrap_or(imp);
    trimmed.to_string()
}

fn extract_kotlin_type_decl(line: &str) -> Option<String> {
    // Strip leading annotations on the same line (e.g. `@Serializable data class Foo`).
    let mut tokens: Vec<&str> = line.split_whitespace().collect();
    while let Some(&first) = tokens.first() {
        if first.starts_with('@') {
            tokens.remove(0);
        } else {
            break;
        }
    }
    if tokens.is_empty() {
        return None;
    }

    // Walk modifiers
    let mut idx = 0usize;
    let mut kind_prefix: Option<&str> = None;
    while idx < tokens.len() {
        match tokens[idx] {
            "public" | "internal" | "private" | "protected" | "expect" | "actual" | "inner"
            | "fun" => {
                // `fun interface` is valid Kotlin; `fun foo()` is a function, not a type.
                if tokens[idx] == "fun" {
                    if idx + 1 < tokens.len() && tokens[idx + 1] == "interface" {
                        kind_prefix = Some("fun interface");
                        idx += 2;
                        break;
                    } else {
                        return None;
                    }
                }
                idx += 1;
            }
            "data" | "sealed" | "enum" | "annotation" | "value" | "inline" | "abstract"
            | "open" => {
                let modifier = tokens[idx];
                if idx + 1 < tokens.len()
                    && (tokens[idx + 1] == "class" || tokens[idx + 1] == "interface" || tokens[idx + 1] == "object")
                {
                    kind_prefix = Some(match (modifier, tokens[idx + 1]) {
                        ("data", "class") => "data class",
                        ("sealed", "class") => "sealed class",
                        ("sealed", "interface") => "sealed interface",
                        ("enum", "class") => "enum class",
                        ("annotation", "class") => "annotation class",
                        ("value", "class") => "value class",
                        ("inline", "class") => "inline class",
                        ("abstract", "class") => "abstract class",
                        ("open", "class") => "open class",
                        ("data", "object") => "data object",
                        _ => tokens[idx + 1],
                    });
                    idx += 2;
                    break;
                }
                idx += 1;
            }
            "class" | "interface" | "object" | "typealias" => {
                if tokens[idx] == "object" {
                    // Ignore anonymous `object : ...` and `companion object`
                    if idx > 0 && tokens[idx - 1] == "companion" {
                        return None;
                    }
                    if idx + 1 < tokens.len() && (tokens[idx + 1] == ":" || tokens[idx + 1] == "{") {
                        return None;
                    }
                }
                kind_prefix = Some(tokens[idx]);
                idx += 1;
                break;
            }
            "companion" => return None,
            _ => return None,
        }
    }

    let kind = kind_prefix?;
    let raw_name = *tokens.get(idx)?;
    let name = raw_name
        .split(|c: char| c == '(' || c == '<' || c == ':' || c == '{' || c == '=' || c == ',')
        .next()
        .unwrap_or("");
    if is_ident(name) && name.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
        Some(format!("{} {}", kind, name))
    } else {
        None
    }
}

fn extract_kotlin_fun_decl(line: &str) -> Option<String> {
    if line.starts_with("private ") || line.starts_with("protected ") {
        return None;
    }
    let fun_pos = if line.starts_with("fun ") {
        0
    } else if let Some(p) = line.find(" fun ") {
        // Ensure nothing before ` fun ` is a string or control keyword
        let prefix = &line[..p];
        if prefix.contains('=') || prefix.contains('(') || prefix.contains("private") || prefix.contains("protected") {
            return None;
        }
        p + 1
    } else {
        return None;
    };

    let after_fun = line[fun_pos + 4..].trim();
    // Skip optional generic `<T, R>` before function name
    let after_gen = if after_fun.starts_with('<') {
        let mut depth = 0i32;
        let mut end_idx = None;
        for (i, ch) in after_fun.char_indices() {
            if ch == '<' {
                depth += 1;
            } else if ch == '>' {
                depth -= 1;
                if depth == 0 {
                    end_idx = Some(i + 1);
                    break;
                }
            }
        }
        match end_idx {
            Some(i) => after_fun[i..].trim(),
            None => return None,
        }
    } else {
        after_fun
    };

    let head = after_gen.split('(').next()?.trim();
    // Handle extension receiver `Foo.bar`
    let name = head.rsplit('.').next().unwrap_or(head).trim();
    let name = name.split('<').next().unwrap_or(name).trim();
    if is_ident(name) && !is_control_keyword(name) {
        Some(name.to_string())
    } else {
        None
    }
}

fn extract_java_type_decl(line: &str) -> Option<String> {
    let tokens: Vec<&str> = line.split_whitespace().collect();
    for i in 0..tokens.len() {
        let kind = match tokens[i] {
            "class" => "class",
            "interface" => "interface",
            "enum" => "enum",
            "record" => "record",
            "@interface" => "@interface",
            _ => continue,
        };
        if let Some(raw_name) = tokens.get(i + 1) {
            let name = raw_name
                .split(|c: char| c == '<' || c == '{' || c == '(' || c == ',')
                .next()
                .unwrap_or("");
            if is_ident(name)
                && name
                    .chars()
                    .next()
                    .map(|c| c.is_ascii_uppercase())
                    .unwrap_or(false)
            {
                return Some(format!("{} {}", kind, name));
            }
        }
    }
    None
}

fn extract_java_public_method(line: &str) -> Option<String> {
    if !line.starts_with("public ") {
        return None;
    }
    if line.contains(" class ") || line.contains(" interface ") || line.contains(" enum ") {
        return None;
    }
    let paren = line.find('(')?;
    let before = line[..paren].trim();
    let name = before.split_whitespace().last()?;
    if is_ident(name) && !is_control_keyword(name) {
        Some(name.to_string())
    } else {
        None
    }
}

fn extract_aidl_type_decl(line: &str) -> Option<String> {
    for kw in &["interface ", "parcelable ", "enum ", "union "] {
        if let Some(rest) = line.strip_prefix(kw) {
            let name = rest
                .split(|c: char| c.is_whitespace() || c == '{' || c == ';')
                .next()
                .unwrap_or("");
            if is_ident(name) {
                return Some(format!("{} {}", kw.trim(), name));
            }
        }
    }
    None
}

fn extract_aidl_method(line: &str) -> Option<String> {
    if !line.ends_with(';') || !line.contains('(') {
        return None;
    }
    let paren = line.find('(')?;
    let before = line[..paren].trim();
    let name = before.split_whitespace().last()?;
    if is_ident(name) && !is_control_keyword(name) {
        Some(name.to_string())
    } else {
        None
    }
}

fn extract_cpp_type_decl(line: &str) -> Option<String> {
    if line.ends_with(';') && !line.contains('{') {
        // Forward declaration like `class Foo;`
        return None;
    }
    let tokens: Vec<&str> = line.split_whitespace().collect();
    if tokens.is_empty() {
        return None;
    }
    // Skip template prefix or friend/typedef noise
    if tokens[0] == "friend" || tokens[0] == "return" || tokens[0] == "using" {
        return None;
    }
    let mut i = 0usize;
    while i < tokens.len() {
        let (kind, next_i) = if tokens[i] == "enum" && tokens.get(i + 1) == Some(&"class") {
            ("enum class", i + 2)
        } else if tokens[i] == "class" {
            ("class", i + 1)
        } else if tokens[i] == "struct" {
            ("struct", i + 1)
        } else {
            i += 1;
            continue;
        };
        // Only match top-level or clean type declarations (preceded by empty, template, alignas, or visibility)
        if i > 0 && tokens[i - 1] != "template" && !tokens[i - 1].ends_with('>') && !tokens[i - 1].starts_with("alignas") && tokens[i - 1] != "MFT_API" {
            return None;
        }
        if let Some(raw_name) = tokens.get(next_i) {
            let name = raw_name
                .split(|c: char| c == ':' || c == '{' || c == '<' || c == ';')
                .next()
                .unwrap_or("");
            if is_ident(name) && name != "final" && name != "override" {
                return Some(format!("{} {}", kind, name));
            }
        }
        return None;
    }
    None
}

fn is_valid_cpp_ns(ns: &str) -> bool {
    ns.split("::").all(is_ident)
}

fn extract_jni_exports_from_line(line: &str, out: &mut Vec<String>) {
    let mut rest = line;
    while let Some(pos) = rest.find("Java_") {
        let tail = &rest[pos..];
        let end = tail
            .find(|c: char| !(c.is_ascii_alphanumeric() || c == '_'))
            .unwrap_or(tail.len());
        let ident = &tail[..end];
        if ident.len() > 5 && ident.matches('_').count() >= 2 && !out.contains(&ident.to_string()) {
            out.push(ident.to_string());
        }
        rest = &tail[end..];
    }
}

fn shorten_jni_name(full: &str) -> String {
    // Keep class + method tail, e.g. `Java_com_nosih_mft_NosihFineTuner_nativeInit` -> `Java_..._nativeInit`
    // Actually preserving the method suffix + full name clarity:
    full.to_string()
}

fn extract_rust_pub_item(line: &str) -> Option<String> {
    let rest = line
        .strip_prefix("pub ")
        .or_else(|| line.strip_prefix("pub(crate) "))?;
    for kw in &["struct ", "enum ", "trait ", "type ", "mod "] {
        if let Some(after) = rest.strip_prefix(kw) {
            let name = after
                .split(|c: char| c == '<' || c == '(' || c == '{' || c == ';' || c == ':' || c.is_whitespace())
                .next()
                .unwrap_or("");
            if is_ident(name) {
                return Some(format!("pub {} {}", kw.trim(), name));
            }
        }
    }
    None
}

fn extract_rust_pub_fn(line: &str) -> Option<String> {
    let rest = line
        .strip_prefix("pub ")
        .or_else(|| line.strip_prefix("pub(crate) "))?;
    let rest = rest.strip_prefix("async ").unwrap_or(rest);
    let rest = rest.strip_prefix("unsafe ").unwrap_or(rest);
    let rest = rest.strip_prefix("const ").unwrap_or(rest);
    let after = rest.strip_prefix("fn ")?;
    let name = after
        .split(|c: char| c == '(' || c == '<' || c.is_whitespace())
        .next()
        .unwrap_or("");
    if is_ident(name) {
        Some(name.to_string())
    } else {
        None
    }
}

fn extract_rust_crate_name(rel_path: &str) -> Option<String> {
    rel_path
        .strip_prefix("rust/crates/")
        .and_then(|rest| rest.split('/').next())
        .map(|s| s.to_string())
}

fn extract_xml_root_tag(text: &str) -> Option<String> {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut i = 0usize;
    while i < len {
        if bytes[i] == b'<' {
            if i + 1 < len && (bytes[i + 1] == b'?' || bytes[i + 1] == b'!') {
                // Skip <?xml ...?> or <!-- ... --> or <!DOCTYPE ...>
                if text[i..].starts_with("<!--") {
                    if let Some(end) = text[i + 4..].find("-->") {
                        i += 4 + end + 3;
                        continue;
                    } else {
                        break;
                    }
                } else if let Some(end) = text[i + 1..].find('>') {
                    i += 1 + end + 1;
                    continue;
                } else {
                    break;
                }
            }
            let start = i + 1;
            let mut end = start;
            while end < len
                && !bytes[end].is_ascii_whitespace()
                && bytes[end] != b'>'
                && bytes[end] != b'/'
            {
                end += 1;
            }
            if end > start {
                return Some(text[start..end].to_string());
            }
        }
        i += 1;
    }
    None
}

fn count_xml_tag(text: &str, tag: &str) -> usize {
    let pat_space = format!("<{} ", tag);
    let pat_nl = format!("<{}\n", tag);
    let pat_gt = format!("<{}>", tag);
    text.matches(&pat_space).count()
        + text.matches(&pat_nl).count()
        + text.matches(&pat_gt).count()
}

fn extract_xml_component_names(text: &str, tag: &str) -> Vec<String> {
    let mut out = Vec::new();
    let needle = format!("<{}", tag);
    let mut search = text;
    while let Some(pos) = search.find(&needle) {
        let after = &search[pos + needle.len()..];
        let next_ch = after.chars().next().unwrap_or(' ');
        if !next_ch.is_whitespace() && next_ch != '>' {
            search = after;
            continue;
        }
        let end_tag = after.find('>').unwrap_or(after.len().min(600));
        let tag_body = &after[..end_tag];
        if let Some(name_pos) = tag_body.find("android:name=\"") {
            let val_start = &tag_body[name_pos + 14..];
            if let Some(q_end) = val_start.find('"') {
                let full = &val_start[..q_end];
                let short = full.rsplit('.').next().unwrap_or(full);
                if !short.is_empty() && !out.contains(&short.to_string()) {
                    out.push(short.to_string());
                }
            }
        }
        search = &after[end_tag..];
    }
    out
}

fn extract_quoted_after(line: &str, key: &str) -> Option<String> {
    let pos = line.find(key)?;
    let rest = line[pos + key.len()..].trim();
    let after_q = rest.strip_prefix('"')?;
    let end = after_q.find('"')?;
    Some(after_q[..end].to_string())
}

fn extract_all_quoted_prefixes(line: &str, prefix: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut rest = line;
    while let Some(pos) = rest.find(prefix) {
        let after = &rest[pos + prefix.len()..];
        if let Some(end) = after.find('"') {
            out.push(after[..end].to_string());
            rest = &after[end + 1..];
        } else {
            break;
        }
    }
    out
}

fn extract_cmake_first_arg(line: &str) -> Option<String> {
    let open = line.find('(')?;
    let rest = &line[open + 1..];
    let arg = rest
        .split(|c: char| c.is_whitespace() || c == ')')
        .find(|s| !s.is_empty())?;
    let cleaned = arg.trim_matches('"');
    if !cleaned.is_empty() && !cleaned.starts_with('$') {
        Some(cleaned.to_string())
    } else {
        None
    }
}

/// Lexer-based extraction of top-level keys from a JSON object.
fn extract_json_top_level_keys(text: &str, max_keys: usize) -> Vec<String> {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut i = 0usize;
    let mut depth = 0i32;
    let mut keys = Vec::new();

    while i < len && keys.len() < max_keys {
        match bytes[i] {
            b'{' | b'[' => {
                depth += 1;
                i += 1;
            }
            b'}' | b']' => {
                depth -= 1;
                i += 1;
                if depth <= 0 {
                    break;
                }
            }
            b'"' => {
                let start = i + 1;
                i += 1;
                while i < len {
                    if bytes[i] == b'\\' {
                        i += 2;
                        continue;
                    }
                    if bytes[i] == b'"' {
                        break;
                    }
                    i += 1;
                }
                let end = i.min(len);
                i += 1;
                if depth == 1 {
                    // Check if followed by whitespace and ':'
                    let mut j = i;
                    while j < len && bytes[j].is_ascii_whitespace() {
                        j += 1;
                    }
                    if j < len && bytes[j] == b':' {
                        if let Ok(k) = std::str::from_utf8(&bytes[start..end]) {
                            if !k.is_empty() {
                                keys.push(k.to_string());
                            }
                        }
                    }
                }
            }
            _ => {
                i += 1;
            }
        }
    }
    keys
}

fn count_json_top_level_array_items(text: &str) -> usize {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut i = 0usize;
    let mut depth = 0i32;
    let mut items = 0usize;
    let mut saw_value_at_1 = false;
    let mut in_string = false;

    while i < len {
        let b = bytes[i];
        if in_string {
            if b == b'\\' {
                i += 2;
                continue;
            }
            if b == b'"' {
                in_string = false;
            }
            i += 1;
            continue;
        }
        match b {
            b'"' => {
                if depth == 1 {
                    saw_value_at_1 = true;
                }
                in_string = true;
            }
            b'[' | b'{' => {
                if depth == 1 {
                    saw_value_at_1 = true;
                }
                depth += 1;
            }
            b']' | b'}' => {
                if depth == 1 && saw_value_at_1 {
                    items += 1;
                    saw_value_at_1 = false;
                }
                depth -= 1;
                if depth <= 0 {
                    break;
                }
            }
            b',' => {
                if depth == 1 {
                    items += 1;
                    saw_value_at_1 = false;
                }
            }
            c if !c.is_ascii_whitespace() => {
                if depth == 1 {
                    saw_value_at_1 = true;
                }
            }
            _ => {}
        }
        i += 1;
    }
    items
}

fn extract_between_case_insensitive(text: &str, open: &str, close: &str) -> Option<String> {
    let lower = text.to_ascii_lowercase();
    let start = lower.find(&open.to_ascii_lowercase())? + open.len();
    let end = lower[start..].find(&close.to_ascii_lowercase())? + start;
    Some(text[start..end].to_string())
}

fn is_ident(s: &str) -> bool {
    let mut chars = s.chars();
    match chars.next() {
        Some(c) if c.is_ascii_alphabetic() || c == '_' => {}
        _ => return false,
    }
    chars.all(|c| c.is_ascii_alphanumeric() || c == '_')
}

fn is_control_keyword(s: &str) -> bool {
    matches!(
        s,
        "if" | "for" | "while" | "when" | "switch" | "catch" | "return" | "throw" | "try" | "else"
    )
}

fn collapse_ws(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    let mut prev_ws = false;
    for ch in s.chars() {
        if ch.is_whitespace() {
            if !prev_ws && !out.is_empty() {
                out.push(' ');
                prev_ws = true;
            }
        } else {
            out.push(ch);
            prev_ws = false;
        }
    }
    out.trim().to_string()
}

/// UTF-8-safe string truncation preserving char boundaries (rustc 1.63.0 compatible).
pub fn truncate_utf8(s: &str, max_chars: usize) -> String {
    let mut count = 0usize;
    for (idx, _) in s.char_indices() {
        if count == max_chars {
            let mut trimmed = s[..idx].trim_end().to_string();
            trimmed.push_str("...");
            return trimmed;
        }
        count += 1;
    }
    s.to_string()
}

fn fallback_summary(rel_path: &str, lang: &str, symbols: &[String]) -> String {
    if !symbols.is_empty() {
        format!(
            "{} source defining {}.",
            lang,
            symbols.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
        )
    } else {
        format!("{} file (`{}`).", lang, file_name_str(rel_path))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn analyzes_kotlin_kdoc_types_methods_tags_and_deps() {
        let src = r#"
package com.nosih.compute

import android.content.Context
import com.nosih.llm.LlmModelProfile
import com.nosih.mft.NosihFineTuner

/**
 * Hardware-aware execution tier orchestrator.
 * Computes live thermal and battery budgets.
 * @param ctx Android context
 */
enum class ComputeTier { TURBO_NIGHT, BALANCED }

@Composable
fun TelemetryHudBar() {}

class AdaptiveComputeOrchestrator {
    suspend fun evaluateTier(): ComputeTier = ComputeTier.BALANCED
    private fun internalHelper() {}
}
"#;
        let doc = analyze_kotlin("app/src/main/java/com/nosih/compute/AdaptiveComputeOrchestrator.kt", CatalogBucket::App, src.len() as u64, src.lines().count(), src);
        assert_eq!(doc.package_or_ns.as_deref(), Some("com.nosih.compute"));
        assert!(doc.summary.contains("Hardware-aware execution tier orchestrator."));
        assert!(doc.symbols.contains(&"enum class ComputeTier".to_string()));
        assert!(doc.symbols.contains(&"class AdaptiveComputeOrchestrator".to_string()));
        assert!(doc.methods.contains(&"TelemetryHudBar".to_string()));
        assert!(doc.methods.contains(&"evaluateTier".to_string()));
        assert!(!doc.methods.contains(&"internalHelper".to_string()));
        assert!(doc.tags.contains(&"@Composable".to_string()));
        assert!(doc.tags.contains(&"Coroutines".to_string()));
        assert_eq!(doc.internal_dep_count, 2);
    }

    #[test]
    fn analyzes_cpp_jni_simd_and_includes() {
        let src = r#"
// Native C++17 LoRA fine-tuning JNI bridge.
#include <jni.h>
#include <arm_neon.h>
#include <sched.h>
#include "mobile_finetuner/mobile_finetuner.h"
#include "finetune_ops/core/lm_loss.h"

namespace nosih {
struct TrainerSession {
    int rank;
};
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeInit(JNIEnv* env, jobject thiz) {
    cpu_set_t mask;
    CPU_SET(0, &mask);
    sched_setaffinity(0, sizeof(mask), &mask);
    float16_t h = 0;
    return vdotq_s32(0, 0, 0);
}
"#;
        let doc = analyze_cpp("mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp", CatalogBucket::MftSdkAndNative, src.len() as u64, src.lines().count(), "cpp", src);
        assert_eq!(doc.package_or_ns.as_deref(), Some("nosih"));
        assert!(doc.symbols.contains(&"struct TrainerSession".to_string()));
        assert!(doc.methods.contains(&"Java_com_nosih_mft_NosihFineTuner_nativeInit".to_string()));
        assert!(doc.tags.contains(&"ARM64 NEON".to_string()));
        assert!(doc.tags.contains(&"DotProd".to_string()));
        assert!(doc.tags.contains(&"FP16".to_string()));
        assert!(doc.tags.contains(&"sched_setaffinity".to_string()));
        assert_eq!(doc.internal_dep_count, 2);
    }

    #[test]
    fn analyzes_json_top_level_keys_nested() {
        let src = r#"{
            "schema": "1.0",
            "nested": { "inner_key": [1, 2, 3] },
            "tasks": [{"a": 1}],
            "enabled": true
        }"#;
        let doc = analyze_json("bench/tasks.json", CatalogBucket::EcosystemToolsAndDocs, src.len() as u64, 5, "json", src);
        assert_eq!(doc.symbols, vec!["schema", "nested", "tasks", "enabled"]);
    }

    #[test]
    fn analyzes_rust_and_elf_header() {
        let rs = "//! Core module docs.\npub struct Engine {}\npub fn run_scan() {}\n#[cfg(test)]\nmod tests {}";
        let doc = analyze_rust("rust/crates/nosih-docgen/src/lib.rs", CatalogBucket::RustWorkspace, rs.len() as u64, 5, rs);
        assert_eq!(doc.summary, "Core module docs.");
        assert!(doc.symbols.contains(&"pub struct Engine".to_string()));
        assert!(doc.methods.contains(&"run_scan".to_string()));
        assert!(doc.tags.contains(&"Crate Root".to_string()));
        assert!(doc.tags.contains(&"Unit Tests".to_string()));

        let mut elf = [0u8; 24];
        elf[0..4].copy_from_slice(b"\x7fELF");
        elf[5] = 1; // little endian
        elf[18] = 0xB7; // AArch64
        assert_eq!(detect_elf_arch(&elf), Some("ARM64/AArch64"));
    }

    #[test]
    fn utf8_truncation_never_panics_on_multibyte() {
        let s = "运行在 shell 身份进程里的常驻服务：测试多字节安全截断";
        let t = truncate_utf8(s, 8);
        assert!(t.ends_with("..."));
        assert!(t.chars().count() <= 11);
    }
}
