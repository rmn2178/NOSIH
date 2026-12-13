use std::env;
use std::path::PathBuf;
use std::process;

use nosih_audit::gates::run_audit;

const VERSION: &str = env!("CARGO_PKG_VERSION");

fn print_usage() {
    println!(
        "nosih-audit v{} — NOSIH Deep 4-Module Codebase Auditor (18 Gates)

USAGE:
  nosih-audit [--repo <path>] [--json]

OPTIONS:
  --repo <path>    Repository root directory (default: .)
  --json           Emit machine-readable JSON report
  -h, --help       Show this help message
  -V, --version    Show version",
        VERSION
    );
}

fn main() {
    let args: Vec<String> = env::args().collect();
    let mut repo = PathBuf::from(".");
    let mut json_mode = false;

    let mut i = 1;
    while i < args.len() {
        match args[i].as_str() {
            "--repo" => {
                if i + 1 < args.len() {
                    repo = PathBuf::from(&args[i + 1]);
                    i += 2;
                } else {
                    eprintln!("Error: --repo requires a path argument");
                    process::exit(2);
                }
            }
            "--json" => {
                json_mode = true;
                i += 1;
            }
            "--help" | "-h" => {
                print_usage();
                process::exit(0);
            }
            "--version" | "-V" => {
                println!("nosih-audit {}", VERSION);
                process::exit(0);
            }
            other => {
                eprintln!("Error: unknown argument '{}'", other);
                process::exit(2);
            }
        }
    }

    let report = run_audit(&repo);

    if json_mode {
        println!("{}", report.to_json().to_json_pretty());
    } else {
        println!("====================================================================");
        println!("  NOSIH Deep 4-Module Codebase Auditor (Rust, 18 Gates)");
        println!("====================================================================");
        for g in &report.gates {
            let status = if g.passed { "PASS" } else { "FAIL" };
            println!("[{}] [{}] {}: {}", g.id, status, g.label, g.detail);
        }
        if !report.errors.is_empty() {
            println!("--------------------------------------------------------------------");
            for err in &report.errors {
                println!("  [FAIL] {}", err);
            }
        }
        println!("--------------------------------------------------------------------");
        if report.passed {
            println!(
                "ALL {}/{} DEEP 4-MODULE CODEBASE AUDIT GATES PASSED (0 ERRORS) in {:.2} ms!",
                report.gates_passed, report.total_gates, report.elapsed_ms
            );
        } else {
            println!(
                "AUDIT FAILED with {} error(s) ({}/{} gates passed) in {:.2} ms!",
                report.errors.len(),
                report.gates_passed,
                report.total_gates,
                report.elapsed_ms
            );
        }
    }

    if !report.passed {
        process::exit(1);
    }
}
