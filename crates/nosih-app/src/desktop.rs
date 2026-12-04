//! Native desktop application shell for NOSIH powered by `tao` + `wry`.
//!
//! Launches a true standalone OS window (WKWebView on macOS, WebView2 on Windows,
//! WebKitGTK 4.1 on Linux) backed by an internal ephemeral-port Axum runtime so
//! users never interact with a browser tab or `localhost` URL.

use crate::routes;
use crate::state::AppState;
use anyhow::{anyhow, Context, Result};
use nosih_env::config::NosihConfig;
use nosih_env::parser::parse_env_blob;
use nosih_env::vault::{default_vault_path, load_encrypted_vault};
use std::net::SocketAddr;
use std::sync::mpsc;
use std::thread;
use tao::dpi::LogicalSize;
use tao::event::{Event, StartCause, WindowEvent};
use tao::event_loop::{ControlFlow, EventLoop};
use tao::window::WindowBuilder;
use wry::WebViewBuilder;

#[cfg(target_os = "linux")]
use tao::platform::unix::WindowExtUnix;
#[cfg(target_os = "linux")]
use wry::WebViewBuilderExtUnix;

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
/// (`127.0.0.1:0`) and opens the native NOSIH desktop window on the main OS thread.
pub fn launch_native_app() -> Result<()> {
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
    let internal_url = format!("http://{}", bound_addr);

    tracing::info!("Launching native NOSIH desktop window");

    let event_loop = EventLoop::new();
    let window = WindowBuilder::new()
        .with_title("NOSIH — Open-Source Lineage & Governance")
        .with_inner_size(LogicalSize::new(1380.0, 860.0))
        .with_min_inner_size(LogicalSize::new(960.0, 640.0))
        .build(&event_loop)
        .context("Failed to create native NOSIH application window")?;

    let builder = WebViewBuilder::new()
        .with_url(&internal_url)
        .with_background_color((14, 17, 22, 255));

    #[cfg(not(target_os = "linux"))]
    let webview = builder
        .build(&window)
        .context("Failed to initialize native OS WebView")?;

    #[cfg(target_os = "linux")]
    let webview = {
        let vbox = window
            .default_vbox()
            .ok_or_else(|| anyhow!("GTK window container unavailable"))?;
        builder
            .build_gtk(vbox)
            .context("Failed to initialize WebKitGTK native WebView")?
    };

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
