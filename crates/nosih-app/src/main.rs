//! `nosih` — Main Axum web server, Clap CLI, and embedded UI host.

mod assets;
mod routes;
mod state;
mod sync;

use anyhow::{Context, Result};
use clap::{Parser, Subcommand};
use nosih_codetrace::scan_repository;
use nosih_env::checker::run_all_checks;
use nosih_env::config::NosihConfig;
use nosih_env::parser::parse_env_blob;
use nosih_env::vault::{default_vault_path, load_encrypted_vault};
use nosih_export::verify_bundle_bytes;
use state::AppState;
use std::fs;
use std::net::SocketAddr;
use std::path::PathBuf;
use std::process::Command;
use tracing_subscriber::EnvFilter;

#[derive(Debug, Parser)]
#[command(
    name = "nosih",
    version,
    about = "NOSIH — Open-Source Lineage, Attribution, OpenFund & Succession Governance"
)]
struct Cli {
    #[command(subcommand)]
    command: Option<Commands>,
}

#[derive(Debug, Subcommand)]
enum Commands {
    /// Start the NOSIH local web server and embedded UI (default when run with no arguments)
    Serve {
        /// Bind address (overrides BIND_ADDR env var; default 127.0.0.1:7878)
        #[arg(long)]
        bind: Option<String>,
        /// Do not automatically launch the default web browser
        #[arg(long)]
        no_open: bool,
    },
    /// Single-command local dev launcher (detects local Anvil/Foundry & starts Nosih)
    Dev {
        /// Bind address (default 127.0.0.1:7878)
        #[arg(long)]
        bind: Option<String>,
        /// Do not automatically open the browser
        #[arg(long)]
        no_open: bool,
    },
    /// Environment configuration utilities
    Env {
        #[command(subcommand)]
        action: EnvCommands,
    },
    /// Run CodeTrace repository reuse analysis locally or against a public repo
    Scan {
        /// Local directory path, GitHub URL, or built-in fixture (NovaW, NovaV, ControlRepo)
        target: String,
        /// Upstream reference project name or local path
        #[arg(long, default_value = "nova")]
        parent: String,
    },
    /// Verify a `.nosihbundle` archive offline (exits 0 if valid, 1 if invalid)
    Verify {
        /// Path to the `.nosihbundle` ZIP archive
        bundle: PathBuf,
    },
}

#[derive(Debug, Subcommand)]
enum EnvCommands {
    /// Parse a `.env` file and run all live subsystem checks
    Check {
        /// Path to `.env` file
        #[arg(long, default_value = ".env")]
        file: PathBuf,
    },
}

#[tokio::main]
async fn main() -> Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            EnvFilter::try_from_default_env().unwrap_or_else(|_| EnvFilter::new("info")),
        )
        .init();

    let cli = Cli::parse();

    match cli.command {
        None => run_serve(None, false).await,
        Some(Commands::Serve { bind, no_open }) => run_serve(bind, no_open).await,
        Some(Commands::Dev { bind, no_open }) => run_dev(bind, no_open).await,
        Some(Commands::Env {
            action: EnvCommands::Check { file },
        }) => run_env_check(&file).await,
        Some(Commands::Scan { target, parent }) => run_scan(&target, &parent).await,
        Some(Commands::Verify { bundle }) => run_verify(&bundle),
    }
}

async fn run_serve(bind_arg: Option<String>, no_open: bool) -> Result<()> {
    let bind_str = bind_arg
        .or_else(|| std::env::var("BIND_ADDR").ok().filter(|s| !s.trim().is_empty()))
        .unwrap_or_else(|| "127.0.0.1:7878".to_string());

    // Attempt to restore persisted encrypted vault on startup if present
    let vault_path = default_vault_path();
    let (initial_cfg, preconfigured) = if vault_path.exists() {
        match load_encrypted_vault(&vault_path, None) {
            Ok(raw_env) => {
                let parsed = parse_env_blob(&raw_env);
                tracing::info!("Loaded encrypted .env vault from {}", vault_path.display());
                (NosihConfig::from_map(&parsed.entries), true)
            }
            Err(e) => {
                tracing::warn!(
                    "Found vault at {} but could not decrypt ({}); starting fresh",
                    vault_path.display(),
                    e
                );
                (NosihConfig::default(), false)
            }
        }
    } else {
        (NosihConfig::default(), false)
    };

    let app_state = AppState::new(initial_cfg, preconfigured);
    let router = routes::build_router(app_state);

    let addr: SocketAddr = bind_str
        .parse()
        .with_context(|| format!("Invalid bind address '{}'", bind_str))?;
    let url = format!("http://{}", addr);

    println!();
    println!("============================================================");
    println!("  NOSIH — Open-Source Lineage & Governance Runtime");
    println!("  Listening on : {}", url);
    println!("  API Status   : {}/api/status", url);
    println!("  Press Ctrl+C to stop");
    println!("============================================================");
    println!();

    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .with_context(|| format!("Failed to bind TCP listener on {}", addr))?;

    if !no_open {
        open_default_browser(&url);
    }

    axum::serve(listener, router)
        .await
        .context("NOSIH HTTP server terminated with error")?;

    Ok(())
}

async fn run_env_check(file: &PathBuf) -> Result<()> {
    let raw = fs::read_to_string(file)
        .with_context(|| format!("Failed to read .env file '{}'", file.display()))?;
    let parsed = parse_env_blob(&raw);
    let cfg = NosihConfig::from_map(&parsed.entries);

    if !parsed.diagnostics.is_empty() {
        eprintln!("Parse diagnostics ({}):", parsed.diagnostics.len());
        for d in &parsed.diagnostics {
            eprintln!("  Line {}: [{:?}] {}", d.line, d.severity, d.message);
        }
    }

    let report = run_all_checks(&cfg).await;
    println!("{}", serde_json::to_string_pretty(&report)?);

    if !report.ready_for_signin {
        std::process::exit(1);
    }
    Ok(())
}

async fn run_scan(target: &str, parent: &str) -> Result<()> {
    let finding = scan_repository(target, parent).await;
    println!("{}", serde_json::to_string_pretty(&finding)?);
    Ok(())
}

fn run_verify(bundle_path: &PathBuf) -> Result<()> {
    let bytes = fs::read(bundle_path)
        .with_context(|| format!("Failed to read bundle '{}'", bundle_path.display()))?;
    let report = verify_bundle_bytes(&bytes);
    println!("{}", serde_json::to_string_pretty(&report)?);

    if !report.valid {
        std::process::exit(1);
    }
    Ok(())
}

fn open_default_browser(url: &str) {
    #[cfg(target_os = "macos")]
    {
        let _ = Command::new("open").arg(url).spawn();
    }
    #[cfg(target_os = "linux")]
    {
        let _ = Command::new("xdg-open").arg(url).spawn();
    }
    #[cfg(target_os = "windows")]
    {
        let _ = Command::new("cmd").args(["/C", "start", "", url]).spawn();
    }
}

async fn run_dev(bind_arg: Option<String>, no_open: bool) -> Result<()> {
    println!("NOSIH Dev Mode — checking local toolchain...");
    let has_anvil = Command::new("anvil").arg("--version").output().is_ok();
    let has_forge = Command::new("forge").arg("--version").output().is_ok();
    println!(
        "  • Foundry Anvil: {} | Forge: {}",
        if has_anvil { "detected" } else { "not installed (running in local event-ledger mode)" },
        if has_forge { "detected" } else { "not installed" }
    );
    println!("  • Starting Nosih server — paste your .env in the UI or click 'Load Local Demo Template'.");
    run_serve(bind_arg, no_open).await
}
