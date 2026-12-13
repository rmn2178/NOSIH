use std::env;
use std::path::PathBuf;
use std::process;

use nosih_e2e::run_e2e;

const VERSION: &str = env!("CARGO_PKG_VERSION");

fn print_usage() {
    println!(
        "nosih-e2e v{} — NOSIH End-to-End Verification & Benchmark Suite

USAGE:
  nosih-e2e [--repo <path>] [--iterations <N>] [--json]

OPTIONS:
  --repo <path>        Repository root directory (default: .)
  --iterations <N>     Benchmark iterations >= 1 (default: 1)
  --json               Emit machine-readable JSON report
  -h, --help           Show this help message
  -V, --version        Show version",
        VERSION
    );
}

fn main() {
    let args: Vec<String> = env::args().collect();
    let mut repo = PathBuf::from(".");
    let mut iterations: usize = 1;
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
            "--iterations" => {
                if i + 1 < args.len() {
                    match args[i + 1].parse::<usize>() {
                        Ok(n) if n >= 1 => {
                            iterations = n;
                            i += 2;
                        }
                        _ => {
                            eprintln!("Error: --iterations requires a positive integer");
                            process::exit(2);
                        }
                    }
                } else {
                    eprintln!("Error: --iterations requires a numeric argument");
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
                println!("nosih-e2e {}", VERSION);
                process::exit(0);
            }
            other => {
                eprintln!("Error: unknown argument '{}'", other);
                process::exit(2);
            }
        }
    }

    match run_e2e(&repo, iterations) {
        Ok(report) => {
            if json_mode {
                println!("{}", report.to_json().to_json_pretty());
            } else {
                println!("=== NOSIH End-to-End Verification & Benchmark Suite (Rust + libsqlite3 FFI) ===");
                println!(
                    "[PASS] SQLite ChatDbSchema v2->v10 migration & fresh create verified ({} tables + FTS4 triggers)",
                    report.sqlite_tables
                );
                println!(
                    "[PASS] Encrypted KG + 2-hop BFS + Ebbinghaus decay + Hybrid RRF Benchmark ({} iters, {} queries): Recall@1={:.1}%, Recall@5={:.1}%, MRR={:.3}, avg={:.2} us/query ({:.4} ms/query, {:.0} q/s)",
                    report.kg_bench.iterations,
                    report.kg_bench.total_queries,
                    report.kg_bench.recall_at_1 * 100.0,
                    report.kg_bench.recall_at_5 * 100.0,
                    report.kg_bench.mrr,
                    report.kg_bench.avg_us_per_query,
                    report.kg_bench.avg_ms_per_query,
                    report.kg_bench.queries_per_sec,
                );
                println!(
                    "[PASS] Full 1-to-1 JNI parity verified across all {}/{} native methods",
                    report.jni.java_count, report.jni.cpp_count
                );
                println!(
                    "[PASS] CMake ({} C++ sources), Gradle, and all {} deep live runtime hooks verified",
                    report.wiring.cpp_source_count, report.wiring.hook_checks_count
                );
                println!(
                    "=== ALL NOSIH E2E VERIFICATION CHECKS PASSED in {:.2} ms ===",
                    report.elapsed_ms
                );
            }
        }
        Err(err) => {
            eprintln!("[FAIL] {}", err);
            process::exit(1);
        }
    }
}
