//! CLI entrypoint for `nosih-tools`.

use std::env;
use std::path::PathBuf;
use std::process;

use nosih_tools::companion::{self, CompanionCommonArgs};
use nosih_tools::i18n;
use nosih_tools::logs::{self, PullLogsOptions, PullMode};
use nosih_tools::mcp;
use nosih_tools::plugins;
use nosih_tools::release;

const VERSION: &str = env!("CARGO_PKG_VERSION");

fn print_usage() {
    println!(
        "nosih-tools {} — zero-dependency Rust developer tooling & companion CLI for NOSIH

USAGE:
  nosih-tools <SUBCOMMAND> [OPTIONS]

SUBCOMMANDS:
  i18n-check     --repo <path> [--res-dir <path>] [--json]
  mcp-check      --repo <path> [--catalog <path>] [--json]
  plugins-verify --repo <path> [--include-examples] [--json]
  plugins-build  --repo <path> [--out-dir <path>] [--include-examples] [--json]
  pull-logs      [--serial <id>] [--pkg <com.nosih.ai>] [--out <file>] [--mode <logcat|tar|all>] [--lines <n>] [--adb <path>] [--dry-run] [--json]
  release-check  --repo <path> [--strict] [--json]
  companion      <status|notify|health> [options]

FLAGS:
  -h, --help     Show help
  -V, --version  Show version",
        VERSION
    );
}

fn next_arg(args: &[String], idx: &mut usize, flag: &str) -> Result<String, String> {
    *idx += 1;
    args.get(*idx)
        .cloned()
        .ok_or_else(|| format!("missing value for {}", flag))
}

fn main() {
    let args: Vec<String> = env::args().skip(1).collect();
    if args.is_empty() {
        print_usage();
        process::exit(2);
    }

    let code = match args[0].as_str() {
        "-h" | "--help" | "help" => {
            print_usage();
            0
        }
        "-V" | "--version" => {
            println!("nosih-tools {}", VERSION);
            0
        }
        "i18n-check" => cmd_i18n_check(&args[1..]),
        "mcp-check" => cmd_mcp_check(&args[1..]),
        "plugins-verify" => cmd_plugins(&args[1..], false),
        "plugins-build" => cmd_plugins(&args[1..], true),
        "pull-logs" => cmd_pull_logs(&args[1..]),
        "release-check" => cmd_release_check(&args[1..]),
        "companion" => cmd_companion(&args[1..]),
        other => {
            eprintln!("Error: unknown subcommand '{}'\n", other);
            print_usage();
            2
        }
    };
    process::exit(code);
}

fn cmd_i18n_check(args: &[String]) -> i32 {
    let mut repo = PathBuf::from(".");
    let mut res_dir: Option<PathBuf> = None;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--repo" => match next_arg(args, &mut i, "--repo") {
                Ok(v) => repo = PathBuf::from(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--res-dir" => match next_arg(args, &mut i, "--res-dir") {
                Ok(v) => res_dir = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--json" => as_json = true,
            "-h" | "--help" => {
                println!("Usage: nosih-tools i18n-check --repo <path> [--res-dir <path>] [--json]");
                return 0;
            }
            other => {
                eprintln!("Error: unknown option '{}' for i18n-check", other);
                return 2;
            }
        }
        i += 1;
    }

    let report = i18n::run_check(&repo, res_dir.as_deref());
    if as_json {
        println!("{}", report.to_json().to_json_pretty(2));
    } else {
        for m in &report.modules {
            for issue in &m.issues {
                println!("{}", issue);
            }
            println!(
                "[i18n] {}: {} translatable resources ({} total) across {} languages, {} XML files | missing={} extra={} placeholders={} brand_leaks={} xml_errors={}",
                m.module_path,
                m.translatable_resources,
                m.total_base_resources,
                m.languages,
                m.xml_files,
                m.missing_keys,
                m.extra_keys,
                m.placeholder_mismatches,
                m.brand_leaks,
                m.xml_errors
            );
        }
        if report.ok {
            println!(
                "i18n-check OK: {} translatable resources across {} XML files ({} issues) in {} ms",
                report.total_translatable_resources,
                report.total_xml_files,
                report.total_issues,
                report.elapsed_ms
            );
        } else {
            eprintln!(
                "i18n-check FAILED: {} issue(s) across {} XML files in {} ms",
                report.total_issues, report.total_xml_files, report.elapsed_ms
            );
        }
    }

    if report.ok {
        0
    } else {
        1
    }
}

fn cmd_mcp_check(args: &[String]) -> i32 {
    let mut repo = PathBuf::from(".");
    let mut catalog: Option<PathBuf> = None;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--repo" => match next_arg(args, &mut i, "--repo") {
                Ok(v) => repo = PathBuf::from(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--catalog" => match next_arg(args, &mut i, "--catalog") {
                Ok(v) => catalog = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--json" => as_json = true,
            "-h" | "--help" => {
                println!("Usage: nosih-tools mcp-check --repo <path> [--catalog <path>] [--json]");
                return 0;
            }
            other => {
                eprintln!("Error: unknown option '{}' for mcp-check", other);
                return 2;
            }
        }
        i += 1;
    }

    let report = mcp::run_check(&repo, catalog.as_deref());
    if as_json {
        println!("{}", report.to_json().to_json_pretty(2));
    } else {
        if let Some(ref err) = report.error {
            eprintln!("Error: {}", err);
        }
        for inv in &report.invalid_presets {
            println!(
                "invalid preset {:?}: {}",
                inv.id.as_deref().unwrap_or("<none>"),
                inv.reason
            );
        }
        for issue in &report.generator_issues {
            println!("generator mismatch: {}", issue);
        }
        for issue in &report.logos_issues {
            println!("logos issue: {}", issue);
        }
        for issue in &report.models_issues {
            println!("models catalog issue: {}", issue);
        }

        let gen_str = match report.generator_ids_matched {
            Some(true) => "parity=ok",
            Some(false) => "parity=MISMATCH",
            None => "parity=skipped",
        };
        if report.ok {
            println!(
                "mcp-check OK: {}/{} presets valid ({} stdio, {} remote), {}, {} logos, {} models across {} providers in {} ms",
                report.valid_presets,
                report.total_presets,
                report.stdio_presets,
                report.remote_presets,
                gen_str,
                report.logos_total,
                report.models_total,
                report.models_providers,
                report.elapsed_ms
            );
        } else {
            eprintln!(
                "mcp-check FAILED: {}/{} presets valid, {} invalid, {} generator issues, {} logo issues, {} model issues in {} ms",
                report.valid_presets,
                report.total_presets,
                report.invalid_presets.len(),
                report.generator_issues.len(),
                report.logos_issues.len(),
                report.models_issues.len(),
                report.elapsed_ms
            );
        }
    }

    if report.ok {
        0
    } else {
        1
    }
}

fn cmd_plugins(args: &[String], do_build: bool) -> i32 {
    let mut repo = PathBuf::from(".");
    let mut out_dir: Option<PathBuf> = None;
    let mut include_examples = false;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--repo" => match next_arg(args, &mut i, "--repo") {
                Ok(v) => repo = PathBuf::from(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--out-dir" => match next_arg(args, &mut i, "--out-dir") {
                Ok(v) => out_dir = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--include-examples" => include_examples = true,
            "--json" => as_json = true,
            "-h" | "--help" => {
                if do_build {
                    println!("Usage: nosih-tools plugins-build --repo <path> [--out-dir <path>] [--include-examples] [--json]");
                } else {
                    println!("Usage: nosih-tools plugins-verify --repo <path> [--include-examples] [--json]");
                }
                return 0;
            }
            other => {
                eprintln!("Error: unknown option '{}'", other);
                return 2;
            }
        }
        i += 1;
    }

    let report = if do_build {
        plugins::build_plugins(&repo, out_dir.as_deref(), include_examples)
    } else {
        plugins::verify_plugins(&repo, include_examples)
    };

    if as_json {
        println!("{}", report.to_json().to_json_pretty(2));
    } else {
        for p in &report.plugins {
            let status = if p.ok { "OK" } else { "FAIL" };
            let zip_note = match &p.output_zip {
                Some(z) => format!(" -> {}", z),
                None => String::new(),
            };
            println!(
                "[plugin {}] {} v{} ({}, {}, tools={}, skills={}, files={}){}",
                status,
                p.id,
                p.version,
                p.kind,
                p.manifest_file,
                p.tools_count,
                p.skills_count,
                p.package_files,
                zip_note
            );
            for issue in &p.issues {
                println!("  ! {}", issue);
            }
        }
        for issue in &report.issues {
            println!("! {}", issue);
        }
        let label = if do_build {
            "plugins-build"
        } else {
            "plugins-verify"
        };
        if report.ok {
            println!(
                "{} OK: {}/{} plugins valid ({} tools, {} skills, {} package files) in {} ms",
                label,
                report.valid_plugins,
                report.total_plugins,
                report.total_tools,
                report.total_skills,
                report.total_files,
                report.elapsed_ms
            );
        } else {
            eprintln!(
                "{} FAILED: {}/{} plugins valid in {} ms",
                label, report.valid_plugins, report.total_plugins, report.elapsed_ms
            );
        }
    }

    if report.ok {
        0
    } else {
        1
    }
}

fn cmd_pull_logs(args: &[String]) -> i32 {
    let mut opts = PullLogsOptions::default();
    let mut mode_explicit = false;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--serial" | "--device" => match next_arg(args, &mut i, "--serial") {
                Ok(v) => opts.serial = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--pkg" | "--package" => match next_arg(args, &mut i, "--pkg") {
                Ok(v) => opts.package = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--out" | "--output" => match next_arg(args, &mut i, "--out") {
                Ok(v) => opts.output = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--adb" => match next_arg(args, &mut i, "--adb") {
                Ok(v) => opts.adb = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--lines" => match next_arg(args, &mut i, "--lines") {
                Ok(v) => match v.parse::<usize>() {
                    Ok(n) if n > 0 => opts.lines = n,
                    _ => {
                        eprintln!("Error: --lines must be a positive integer");
                        return 2;
                    }
                },
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--mode" => match next_arg(args, &mut i, "--mode") {
                Ok(v) => {
                    mode_explicit = true;
                    opts.mode = match v.as_str() {
                        "logcat" => PullMode::Logcat,
                        "tar" => PullMode::Tar,
                        "all" => PullMode::All,
                        other => {
                            eprintln!("Error: unknown --mode '{}' (expected logcat|tar|all)", other);
                            return 2;
                        }
                    };
                }
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--dry-run" => opts.dry_run = true,
            "--json" => as_json = true,
            "-h" | "--help" => {
                println!("Usage: nosih-tools pull-logs [--serial <id>] [--pkg com.nosih.ai] [--out <file>] [--mode logcat|tar|all] [--lines 2000] [--adb adb] [--dry-run] [--json]");
                return 0;
            }
            other => {
                eprintln!("Error: unknown option '{}' for pull-logs", other);
                return 2;
            }
        }
        i += 1;
    }

    if !mode_explicit {
        if let Some(ref p) = opts.output {
            if p.extension().and_then(|e| e.to_str()) == Some("tar") {
                opts.mode = PullMode::Tar;
            }
        }
    }

    let report = logs::run_pull_logs(&opts);
    if as_json {
        println!("{}", report.to_json().to_json_pretty(2));
    } else if report.ok {
        println!(
            "pull-logs OK [mode={} pkg={}]: {} ({} ms)",
            report.mode, report.package, report.message, report.elapsed_ms
        );
        if opts.dry_run {
            for cmd in &report.planned_commands {
                println!("  $ {}", cmd);
            }
        }
        if let Some(ref a) = report.analysis {
            println!(
                "  lines={} pkg_lines={} fatal={} anr={} native_crashes={} errors={}",
                a.total_lines,
                a.package_lines,
                a.fatal_exceptions,
                a.anr_events,
                a.native_crashes,
                a.error_lines
            );
        }
    } else {
        eprintln!("pull-logs FAILED: {}", report.message);
    }

    if report.ok {
        0
    } else {
        1
    }
}

fn cmd_release_check(args: &[String]) -> i32 {
    let mut repo = PathBuf::from(".");
    let mut strict = false;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--repo" => match next_arg(args, &mut i, "--repo") {
                Ok(v) => repo = PathBuf::from(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--strict" => strict = true,
            "--json" => as_json = true,
            "-h" | "--help" => {
                println!("Usage: nosih-tools release-check --repo <path> [--strict] [--json]");
                return 0;
            }
            other => {
                eprintln!("Error: unknown option '{}' for release-check", other);
                return 2;
            }
        }
        i += 1;
    }

    let report = release::run_release_check(&repo, strict);
    if as_json {
        println!("{}", report.to_json().to_json_pretty(2));
    } else {
        for p in &report.passed_checks {
            println!("  [PASS] {}", p);
        }
        for w in &report.warnings {
            println!("  [WARN] {}", w);
        }
        for e in &report.errors {
            println!("  [FAIL] {}", e);
        }
        if report.ok {
            println!(
                "release-check OK: {} checks passed, {} warning(s), 0 errors (manifests={}, licenses={}, changelog_sections={}) in {} ms",
                report.passed_checks.len(),
                report.warnings.len(),
                report.manifests_checked,
                report.licenses_checked,
                report.changelog_sections,
                report.elapsed_ms
            );
        } else {
            eprintln!(
                "release-check FAILED: {} passed, {} warning(s), {} error(s) in {} ms",
                report.passed_checks.len(),
                report.warnings.len(),
                report.errors.len(),
                report.elapsed_ms
            );
        }
    }

    if report.ok {
        0
    } else {
        1
    }
}

fn cmd_companion(args: &[String]) -> i32 {
    if args.is_empty() || matches!(args[0].as_str(), "-h" | "--help") {
        println!(
            "Usage: nosih-tools companion <status|notify|health> [options]

  status  [--url <http://host:port> --token-file <file>] [--device <serial>] [--package <pkg>] [--adb <path>] [--json]
  notify  [--title <text> --body <text> --channel <ch> --priority <low|default|high>]
          [--diagnose --package <pkg> [--dependency <pkg>] [--listener <pkg/cls>] [--user <n>] [--device <serial>]] [--json]
  health  [--url <http://host:port> --token-file <file>] [--device <serial>] [--adb <path>] [--timeout <sec>] [--json]"
        );
        return 0;
    }

    let sub = args[0].as_str();
    let rest = &args[1..];
    let mut common = CompanionCommonArgs::default();
    let mut compact_json = false;

    // Notify-specific options
    let mut title: Option<String> = None;
    let mut body: Option<String> = None;
    let mut channel = "nosih_general".to_string();
    let mut priority = "default".to_string();
    let mut diagnose = false;
    let mut dependencies: Vec<String> = Vec::new();
    let mut listener: Option<String> = None;
    let mut user: i32 = 0;

    let mut i = 0;
    while i < rest.len() {
        match rest[i].as_str() {
            "--adb" => match next_arg(rest, &mut i, "--adb") {
                Ok(v) => common.adb = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--device" | "--serial" => match next_arg(rest, &mut i, "--device") {
                Ok(v) => common.device = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--url" => match next_arg(rest, &mut i, "--url") {
                Ok(v) => common.url = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--token-file" => match next_arg(rest, &mut i, "--token-file") {
                Ok(v) => common.token_file = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--package" | "--pkg" => match next_arg(rest, &mut i, "--package") {
                Ok(v) => common.package = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--timeout" => match next_arg(rest, &mut i, "--timeout") {
                Ok(v) => match v.parse::<u64>() {
                    Ok(t) if (1..=120).contains(&t) => common.timeout_sec = t,
                    _ => {
                        eprintln!("Error: --timeout must be between 1 and 120 seconds");
                        return 2;
                    }
                },
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--title" => match next_arg(rest, &mut i, "--title") {
                Ok(v) => title = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--body" => match next_arg(rest, &mut i, "--body") {
                Ok(v) => body = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--channel" => match next_arg(rest, &mut i, "--channel") {
                Ok(v) => channel = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--priority" => match next_arg(rest, &mut i, "--priority") {
                Ok(v) => priority = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--diagnose" => diagnose = true,
            "--dependency" => match next_arg(rest, &mut i, "--dependency") {
                Ok(v) => dependencies.push(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--listener" => match next_arg(rest, &mut i, "--listener") {
                Ok(v) => listener = Some(v),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--user" => match next_arg(rest, &mut i, "--user") {
                Ok(v) => match v.parse::<i32>() {
                    Ok(u) => user = u,
                    Err(_) => {
                        eprintln!("Error: --user must be an integer");
                        return 2;
                    }
                },
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--json" => compact_json = true,
            other => {
                eprintln!("Error: unknown option '{}' for companion {}", other, sub);
                return 2;
            }
        }
        i += 1;
    }

    let (ok, val) = match sub {
        "status" => companion::run_status(&common),
        "health" => companion::run_health(&common),
        "notify" => {
            if !diagnose && (title.is_some() || body.is_some()) {
                match companion::format_notification_payload(
                    title.as_deref().unwrap_or(""),
                    body.as_deref().unwrap_or(""),
                    &channel,
                    &priority,
                    &[],
                ) {
                    Ok(payload) => (true, payload),
                    Err(e) => (
                        false,
                        nosih_tools::json::JsonObjectBuilder::new()
                            .bool_field("ok", false)
                            .str_field("code", "arguments")
                            .str_field("message", &e)
                            .build(),
                    ),
                }
            } else {
                companion::run_notify_diagnose(&common, &dependencies, listener.as_deref(), user)
            }
        }
        other => {
            eprintln!("Error: unknown companion action '{}' (expected status|notify|health)", other);
            return 2;
        }
    };

    if compact_json {
        println!("{}", val.to_json_compact());
    } else {
        println!("{}", val.to_json_pretty(2));
    }

    if ok {
        0
    } else {
        1
    }
}
