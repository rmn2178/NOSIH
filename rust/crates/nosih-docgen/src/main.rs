//! CLI entrypoint for `nosih-docgen`.
//!
//! Usage:
//!   nosih-docgen --repo <repo_path> --out <output_dir> [--threads <n>]

use nosih_docgen::markdown::{fmt_bytes, fmt_count};
use nosih_docgen::{run, RunConfig};
use std::env;
use std::path::PathBuf;
use std::process;

const VERSION: &str = env!("CARGO_PKG_VERSION");

fn print_usage() {
    println!(
        "nosih-docgen v{} — NOSIH monorepo multi-threaded static documentation generator

USAGE:
  nosih-docgen --repo <PATH> --out <DIR> [--threads <N>]

OPTIONS:
  --repo <PATH>     Repository root directory (default: .)
  --out <DIR>       Output catalog directory (required)
  --threads <N>     Worker thread count (default: auto)
  -h, --help        Show this help message
  -V, --version     Show version",
        VERSION
    );
}

fn parse_args() -> Result<RunConfig, String> {
    let mut repo_root = PathBuf::from(".");
    let mut out_dir: Option<PathBuf> = None;
    let mut threads: usize = 0;

    let mut args = env::args().skip(1);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "-h" | "--help" => {
                print_usage();
                process::exit(0);
            }
            "-V" | "--version" => {
                println!("nosih-docgen {}", VERSION);
                process::exit(0);
            }
            "--repo" => {
                let val = args
                    .next()
                    .ok_or_else(|| "missing value for --repo".to_string())?;
                repo_root = PathBuf::from(val);
            }
            "--out" => {
                let val = args
                    .next()
                    .ok_or_else(|| "missing value for --out".to_string())?;
                out_dir = Some(PathBuf::from(val));
            }
            "--threads" => {
                let val = args
                    .next()
                    .ok_or_else(|| "missing value for --threads".to_string())?;
                threads = val
                    .parse::<usize>()
                    .map_err(|_| format!("invalid --threads value: {}", val))?;
            }
            other => {
                if let Some(val) = other.strip_prefix("--repo=") {
                    repo_root = PathBuf::from(val);
                } else if let Some(val) = other.strip_prefix("--out=") {
                    out_dir = Some(PathBuf::from(val));
                } else if let Some(val) = other.strip_prefix("--threads=") {
                    threads = val
                        .parse::<usize>()
                        .map_err(|_| format!("invalid --threads value: {}", val))?;
                } else {
                    return Err(format!("unknown argument: {}", other));
                }
            }
        }
    }

    let out = out_dir.ok_or_else(|| "missing required argument: --out <DIR>".to_string())?;
    Ok(RunConfig {
        repo_root,
        out_dir: out,
        threads,
    })
}

fn main() {
    let config = match parse_args() {
        Ok(cfg) => cfg,
        Err(msg) => {
            eprintln!("Error: {}", msg);
            eprintln!();
            print_usage();
            process::exit(2);
        }
    };

    if !config.repo_root.is_dir() {
        eprintln!(
            "Error: repository path does not exist or is not a directory: {}",
            config.repo_root.display()
        );
        process::exit(1);
    }

    match run(&config) {
        Ok(report) => {
            let wr = &report.write_report;
            let pct = if wr.total_repo_files == 0 {
                100.0
            } else {
                (wr.total_documented_files as f64 / wr.total_repo_files as f64) * 100.0
            };
            println!(
                "nosih-docgen complete in {} ms | coverage: {}/{} files ({:.1}%) | {} LOC | {}",
                report.elapsed_ms,
                fmt_count(wr.total_documented_files),
                fmt_count(wr.total_repo_files),
                pct,
                fmt_count(wr.total_loc),
                fmt_bytes(wr.total_bytes)
            );
            for art in &wr.artifacts {
                println!(
                    "  - {:<30} {:>10}  ({} files)",
                    art.filename,
                    fmt_bytes(art.bytes),
                    fmt_count(art.documented_files)
                );
            }
        }
        Err(err) => {
            eprintln!("error: generation failed: {}", err);
            process::exit(1);
        }
    }
}
