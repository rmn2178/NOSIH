//! Native desktop application shell for NOSIH.
//!
//! - **macOS**: Native `WKWebView` window via `tao` + `wry` (zero external C dependencies)
//! - **Windows**: Native `WebView2` window via `tao` + `wry` (zero external C dependencies)
//! - **Linux**: Pure-Rust standalone frameless desktop app window (`--app` mode) with zero
//!   GTK/GLib C build dependencies.

use crate::routes;
use crate::state::AppState;
use anyhow::{anyhow, Context, Result};
use nosih_env::config::NosihConfig;
use nosih_env::parser::parse_env_blob;
use nosih_env::vault::{default_vault_path, load_encrypted_vault};
use std::net::SocketAddr;
use std::sync::mpsc;
use std::thread;

/// Loads the persisted encrypted `.env` vault if present on disk.
pub fn load_initial_config() -> (NosihConfig, bool) {
    let vault_path = default_vault_path();
    if vault_path.exists() {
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
    }
}

/// Returns `true` when running on Linux without an active X11 or Wayland display.
pub fn is_headless_environment() -> bool {
    #[cfg(target_os = "linux")]
    {
        let has_x11 = std::env::var_os("DISPLAY").is_some();
        let has_wayland = std::env::var_os("WAYLAND_DISPLAY").is_some();
        !(has_x11 || has_wayland)
    }
    #[cfg(not(target_os = "linux"))]
    {
        false
    }
}

/// Starts the internal embedded Axum runtime on an OS-assigned ephemeral loopback port
/// (`127.0.0.1:0`) and returns the bound local URL.
fn start_internal_runtime() -> Result<String> {
    let (addr_tx, addr_rx) = mpsc::channel::<Result<SocketAddr>>();

    thread::Builder::new()
        .name("nosih-runtime".to_string())
        .spawn(move || {
            let rt = match tokio::runtime::Builder::new_multi_thread()
                .enable_all()
                .build()
            {
                Ok(rt) => rt,
                Err(e) => {
                    let _ = addr_tx.send(Err(anyhow!("Failed to initialize Tokio runtime: {e}")));
                    return;
                }
            };

            rt.block_on(async move {
                let (initial_cfg, preconfigured) = load_initial_config();
                let app_state = AppState::new(initial_cfg, preconfigured);
                let router = routes::build_router(app_state);

                let listener = match tokio::net::TcpListener::bind("127.0.0.1:0").await {
                    Ok(l) => l,
                    Err(e) => {
                        let _ = addr_tx.send(Err(anyhow!("Failed to bind internal runtime: {e}")));
                        return;
                    }
                };

                let bound_addr = match listener.local_addr() {
                    Ok(a) => a,
                    Err(e) => {
                        let _ = addr_tx.send(Err(anyhow!("Failed to read bound address: {e}")));
                        return;
                    }
                };

                let _ = addr_tx.send(Ok(bound_addr));

                if let Err(e) = axum::serve(listener, router).await {
                    tracing::error!("Internal NOSIH runtime stopped: {e}");
                }
            });
        })
        .context("Failed to spawn internal NOSIH runtime thread")?;

    let bound_addr = addr_rx
        .recv()
        .context("Internal NOSIH runtime exited before binding")??;
    Ok(format!("http://{}", bound_addr))
}

/// Launches the standalone NOSIH native desktop window on macOS (WKWebView) and Windows (WebView2).
#[cfg(any(target_os = "macos", target_os = "windows"))]
pub fn launch_native_app() -> Result<()> {
    use tao::dpi::LogicalSize;
    use tao::event::{Event, StartCause, WindowEvent};
    use tao::event_loop::{ControlFlow, EventLoop};
    use tao::window::WindowBuilder;
    use wry::WebViewBuilder;

    let internal_url = start_internal_runtime()?;
    tracing::info!("Launching native NOSIH desktop window");

    let event_loop = EventLoop::new();
    let window = WindowBuilder::new()
        .with_title("NOSIH — Open-Source Lineage & Governance")
        .with_inner_size(LogicalSize::new(1380.0, 860.0))
        .with_min_inner_size(LogicalSize::new(960.0, 640.0))
        .build(&event_loop)
        .context("Failed to create native NOSIH application window")?;

    let webview = WebViewBuilder::new()
        .with_url(&internal_url)
        .with_background_color((14, 17, 22, 255))
        .build(&window)
        .context("Failed to initialize native OS WebView")?;

    event_loop.run(move |event, _, control_flow| {
        let _ = (&window, &webview);
        *control_flow = ControlFlow::Wait;

        match event {
            Event::NewEvents(StartCause::Init) => {
                tracing::debug!("NOSIH native desktop event loop initialized");
            }
            Event::WindowEvent {
                event: WindowEvent::CloseRequested,
                ..
            } => {
                *control_flow = ControlFlow::Exit;
            }
            _ => {}
        }
    });
}

/// Pure-Rust Linux desktop launcher: starts the ephemeral internal runtime
/// and opens a standalone frameless `--app` window with zero C/GLib dependencies.
#[cfg(not(any(target_os = "macos", target_os = "windows")))]
pub fn launch_native_app() -> Result<()> {
    use std::process::Command;

    let internal_url = start_internal_runtime()?;
    let app_flag = format!("--app={internal_url}");

    let candidates = [
        "google-chrome",
        "chromium",
        "chromium-browser",
        "brave-browser",
        "microsoft-edge",
    ];

    let mut launched_child = None;
    for bin in candidates {
        if let Ok(child) = Command::new(bin)
            .args([&app_flag, "--window-size=1380,860", "--class=NOSIH"])
            .spawn()
        {
            tracing::info!("Launched NOSIH standalone app window via {bin}");
            launched_child = Some(child);
            break;
        }
    }

    if let Some(mut child) = launched_child {
        let _ = child.wait();
        return Ok(());
    }

    let _ = Command::new("xdg-open").arg(&internal_url).spawn();
    println!("NOSIH running in desktop mode. Press Ctrl+C to stop.");
    loop {
        thread::sleep(std::time::Duration::from_secs(3600));
    }
}
