//! CLI entry point for `nosih-iqoo16-bench`.
//! Zero-dependency pure-`std` Rust 2021 binary (`rustc 1.63.0` compatible).

use std::env;
use std::fs;
use std::path::PathBuf;
use std::process;

use nosih_iqoo16_bench::bench_scorer;
use nosih_iqoo16_bench::soak::{self, BypassPolicy, SoakConfig, SoakMode};
use nosih_iqoo16_bench::verify;

const VERSION: &str = env!("CARGO_PKG_VERSION");

fn print_usage() {
    println!(
        "nosih-iqoo16-bench v{} — Zero-dependency NOSIH verifier, iQOO 16 soak runner & scorer\n\
\n\
USAGE:\n\
  nosih-iqoo16-bench verify [--repo <path>]\n\
  nosih-iqoo16-bench soak [--hours <f64>] [--interval-ms <u64>] [--mode <auto|npu|gpu|cpu|matrix>]\n\
                          [--adb-serial <id>] [--dry-run] [--out <jsonl>]\n\
                          [--cutoff-c <f64>] [--soft-throttle-c <f64>]\n\
                          [--bypass-charging <auto|on|off>] [--context <usize>]\n\
  nosih-iqoo16-bench score --input <path> [--input <path2> ...] [--judge <dir>] [--out <file>] [--json]\n\
\n\
SUBCOMMANDS:\n\
  verify   High-speed Rust verification of heterogeneous assets, nosih_soc_profiles.json,\n\
           LFM2.5-8B-A1B KV-cache & LPDDR5X Ultra Pro math, 20/20 JNI parity & perf hooks.\n\
  soak     O(1)-memory multi-hour continuous soak test for iQOO 16 (SM8975, 8.5K VC Ice Dome,\n\
           8,400 mAh + Bypass Charging) over live ADB or high-precision --dry-run simulation.\n\
  score    Fast Rust benchmark scorer porting bench/score.py and bench/run.py metrics.

FLAGS:
  -h, --help       Show this help message
  -V, --version    Show version",
        VERSION
    );
}

fn next_arg<'a>(args: &'a [String], i: &mut usize, flag: &str) -> Result<&'a str, String> {
    *i += 1;
    match args.get(*i) {
        Some(v) => Ok(v.as_str()),
        None => Err(format!("Missing value for {}", flag)),
    }
}

fn cmd_verify(args: &[String]) -> i32 {
    let mut repo = PathBuf::from(".");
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
            "-h" | "--help" => {
                print_usage();
                return 0;
            }
            other => {
                eprintln!("Unknown argument for verify: {}", other);
                return 2;
            }
        }
        i += 1;
    }

    let summary = verify::run_verify(&repo);
    if summary.all_passed() {
        0
    } else {
        1
    }
}

fn cmd_soak(args: &[String]) -> i32 {
    let mut cfg = SoakConfig::default();
    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--hours" => match next_arg(args, &mut i, "--hours").and_then(|v| {
                v.parse::<f64>()
                    .map_err(|_| format!("Invalid float for --hours: '{}'", v))
            }) {
                Ok(v) => cfg.hours = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--interval-ms" => match next_arg(args, &mut i, "--interval-ms").and_then(|v| {
                v.parse::<u64>()
                    .map_err(|_| format!("Invalid integer for --interval-ms: '{}'", v))
            }) {
                Ok(v) => cfg.interval_ms = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--mode" => match next_arg(args, &mut i, "--mode").and_then(SoakMode::parse) {
                Ok(m) => cfg.mode = m,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--adb-serial" => match next_arg(args, &mut i, "--adb-serial") {
                Ok(v) => cfg.adb_serial = Some(v.to_string()),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--dry-run" => {
                cfg.dry_run = true;
            }
            "--out" => match next_arg(args, &mut i, "--out") {
                Ok(v) => cfg.out_jsonl = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--cutoff-c" => match next_arg(args, &mut i, "--cutoff-c").and_then(|v| {
                v.parse::<f64>()
                    .map_err(|_| format!("Invalid float for --cutoff-c: '{}'", v))
            }) {
                Ok(v) => cfg.hard_cutoff_c = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--soft-throttle-c" => {
                match next_arg(args, &mut i, "--soft-throttle-c").and_then(|v| {
                    v.parse::<f64>()
                        .map_err(|_| format!("Invalid float for --soft-throttle-c: '{}'", v))
                }) {
                    Ok(v) => cfg.soft_throttle_c = v,
                    Err(e) => {
                        eprintln!("Error: {}", e);
                        return 2;
                    }
                }
            }
            "--bypass-charging" => {
                match next_arg(args, &mut i, "--bypass-charging").and_then(BypassPolicy::parse) {
                    Ok(p) => cfg.bypass_policy = p,
                    Err(e) => {
                        eprintln!("Error: {}", e);
                        return 2;
                    }
                }
            }
            "--context" => match next_arg(args, &mut i, "--context").and_then(|v| {
                v.parse::<usize>()
                    .map_err(|_| format!("Invalid integer for --context: '{}'", v))
            }) {
                Ok(v) => cfg.context_tokens = v,
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "-h" | "--help" => {
                print_usage();
                return 0;
            }
            other => {
                eprintln!("Unknown argument for soak: {}", other);
                return 2;
            }
        }
        i += 1;
    }

    match soak::run_soak(&cfg) {
        Ok(_) => 0,
        Err(e) => {
            eprintln!("Soak failed: {}", e);
            1
        }
    }
}

fn cmd_score(args: &[String]) -> i32 {
    let mut inputs: Vec<PathBuf> = Vec::new();
    let mut judge_dir: Option<PathBuf> = None;
    let mut out_path: Option<PathBuf> = None;
    let mut as_json = false;

    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--input" => match next_arg(args, &mut i, "--input") {
                Ok(v) => inputs.push(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--judge" => match next_arg(args, &mut i, "--judge") {
                Ok(v) => judge_dir = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--out" => match next_arg(args, &mut i, "--out") {
                Ok(v) => out_path = Some(PathBuf::from(v)),
                Err(e) => {
                    eprintln!("Error: {}", e);
                    return 2;
                }
            },
            "--json" => {
                as_json = true;
            }
            "-h" | "--help" => {
                print_usage();
                return 0;
            }
            other => {
                eprintln!("Unknown argument for score: {}", other);
                return 2;
            }
        }
        i += 1;
    }

    if inputs.is_empty() {
        eprintln!("Error: score requires at least one --input <path>");
        return 2;
    }

    match bench_scorer::score_runs(&inputs, judge_dir.as_deref()) {
        Ok(res) => {
            let output_text = if as_json { &res.json } else { &res.markdown };
            if let Some(ref p) = out_path {
                if let Err(e) = fs::write(p, output_text) {
                    eprintln!("Failed writing {}: {}", p.display(), e);
                    return 1;
                }
            }
            println!("{}", output_text);
            0
        }
        Err(e) => {
            eprintln!("Score failed: {}", e);
            1
        }
    }
}

fn main() {
    let args: Vec<String> = env::args().skip(1).collect();
    if args.is_empty() {
        print_usage();
        process::exit(2);
    }

    let code = match args[0].as_str() {
        "verify" => cmd_verify(&args[1..]),
        "soak" => cmd_soak(&args[1..]),
        "score" => cmd_score(&args[1..]),
        "-h" | "--help" => {
            print_usage();
            0
        }
        "-V" | "--version" => {
            println!("nosih-iqoo16-bench {}", VERSION);
            0
        }
        other => {
            eprintln!("Unknown subcommand: '{}'\n", other);
            print_usage();
            2
        }
    };
    process::exit(code);
}
