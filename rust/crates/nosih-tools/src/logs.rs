//! Fast Rust ADB logcat / crash / ANR / trace collector (replaces `tools/pull-logs.py`).

use std::env;
use std::fs::{self, File};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::time::{Instant, SystemTime, UNIX_EPOCH};

use crate::json::{JsonObjectBuilder, JsonValue};

pub const DEFAULT_PACKAGE: &str = "com.nosih.ai";
pub const DEFAULT_LINES: usize = 2000;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PullMode {
    Logcat,
    Tar,
    All,
}

#[derive(Debug, Clone)]
pub struct PullLogsOptions {
    pub adb: String,
    pub serial: Option<String>,
    pub package: String,
    pub output: Option<PathBuf>,
    pub mode: PullMode,
    pub lines: usize,
    pub dry_run: bool,
}

impl Default for PullLogsOptions {
    fn default() -> Self {
        Self {
            adb: "adb".to_string(),
            serial: None,
            package: DEFAULT_PACKAGE.to_string(),
            output: None,
            mode: PullMode::Logcat,
            lines: DEFAULT_LINES,
            dry_run: false,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct LogAnalysis {
    pub total_lines: usize,
    pub package_lines: usize,
    pub fatal_exceptions: usize,
    pub anr_events: usize,
    pub native_crashes: usize,
    pub error_lines: usize,
}

#[derive(Debug, Clone)]
pub struct PullLogsReport {
    pub ok: bool,
    pub mode: String,
    pub serial: Option<String>,
    pub package: String,
    pub output_path: Option<String>,
    pub bytes_written: usize,
    pub planned_commands: Vec<String>,
    pub analysis: Option<LogAnalysis>,
    pub message: String,
    pub elapsed_ms: u128,
}

impl PullLogsReport {
    pub fn to_json(&self) -> JsonValue {
        let cmds: Vec<JsonValue> = self
            .planned_commands
            .iter()
            .map(|c| JsonValue::Str(c.clone()))
            .collect();
        let analysis_val = match &self.analysis {
            Some(a) => JsonObjectBuilder::new()
                .int_field("totalLines", a.total_lines as i64)
                .int_field("packageLines", a.package_lines as i64)
                .int_field("fatalExceptions", a.fatal_exceptions as i64)
                .int_field("anrEvents", a.anr_events as i64)
                .int_field("nativeCrashes", a.native_crashes as i64)
                .int_field("errorLines", a.error_lines as i64)
                .build(),
            None => JsonValue::Null,
        };

        JsonObjectBuilder::new()
            .bool_field("ok", self.ok)
            .str_field("mode", &self.mode)
            .opt_str_field("serial", self.serial.clone())
            .str_field("package", &self.package)
            .opt_str_field("output", self.output_path.clone())
            .int_field("bytesWritten", self.bytes_written as i64)
            .field("commands", JsonValue::Array(cmds))
            .field("analysis", analysis_val)
            .str_field("message", &self.message)
            .int_field("elapsedMs", self.elapsed_ms as i64)
            .build()
    }
}

/// Strictly validate an Android application/package ID:
/// `^[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+$`
pub fn is_valid_android_package(pkg: &str) -> bool {
    let segments: Vec<&str> = pkg.split('.').collect();
    if segments.len() < 2 {
        return false;
    }
    for seg in segments {
        let mut bytes = seg.bytes();
        match bytes.next() {
            Some(b) if b.is_ascii_alphabetic() => {}
            _ => return false,
        }
        if !bytes.all(|b| b.is_ascii_alphanumeric() || b == b'_') {
            return false;
        }
    }
    true
}

/// Prefer ADB's own stderr message; fall back only when stderr is empty.
pub fn adb_message(stderr: &[u8], fallback: &str) -> String {
    let text = String::from_utf8_lossy(stderr);
    let trimmed = text.trim();
    if trimmed.is_empty() {
        fallback.to_string()
    } else {
        trimmed.to_string()
    }
}

/// Analyze a collected logcat / crash / ANR text bundle for fatal crashes, ANRs, and errors.
pub fn analyze_log_bundle(text: &str, package: &str) -> LogAnalysis {
    let mut total_lines = 0usize;
    let mut package_lines = 0usize;
    let mut fatal_exceptions = 0usize;
    let mut anr_events = 0usize;
    let mut native_crashes = 0usize;
    let mut error_lines = 0usize;

    for line in text.lines() {
        total_lines += 1;
        if line.contains(package) {
            package_lines += 1;
        }
        if line.contains("FATAL EXCEPTION:") {
            fatal_exceptions += 1;
        }
        if line.contains("ANR in ") || line.contains("Application Not Responding") {
            anr_events += 1;
        }
        if line.contains("Fatal signal ") || line.contains("*** *** *** *** ***") {
            native_crashes += 1;
        }
        if line.contains(" E ") || line.contains(" F ") || line.contains("AndroidRuntime") {
            error_lines += 1;
        }
    }

    LogAnalysis {
        total_lines,
        package_lines,
        fatal_exceptions,
        anr_events,
        native_crashes,
        error_lines,
    }
}

fn build_adb_prefix(adb: &str, serial: Option<&str>) -> Vec<String> {
    let mut args = vec![adb.to_string()];
    if let Some(s) = serial {
        args.push("-s".to_string());
        args.push(s.to_string());
    }
    args
}

fn format_cmd(prefix: &[String], extra: &[&str]) -> String {
    let mut all: Vec<&str> = prefix.iter().map(|s| s.as_str()).collect();
    all.extend_from_slice(extra);
    all.join(" ")
}

fn detect_single_device(adb: &str) -> Result<String, String> {
    let output = Command::new(adb)
        .arg("devices")
        .stdin(Stdio::null())
        .output()
        .map_err(|e| format!("Cannot run {}: {}", adb, e))?;
    if !output.status.success() {
        return Err(adb_message(&output.stderr, "adb devices failed"));
    }
    let stdout = String::from_utf8_lossy(&output.stdout);
    let mut online = Vec::new();
    for line in stdout.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with("List of devices") {
            continue;
        }
        let mut parts = trimmed.split_whitespace();
        if let (Some(serial), Some(state)) = (parts.next(), parts.next()) {
            if state == "device" {
                online.push(serial.to_string());
            }
        }
    }
    match online.len() {
        1 => Ok(online.remove(0)),
        0 => Err("No online ADB devices found. Connect a phone or pass --serial <id>.".to_string()),
        n => Err(format!(
            "Found {} online ADB devices ({}); specify one with --serial <id>.",
            n,
            online.join(", ")
        )),
    }
}

fn run_adb_capture(adb: &str, serial: Option<&str>, args: &[&str]) -> Result<Vec<u8>, String> {
    let mut cmd = Command::new(adb);
    if let Some(s) = serial {
        cmd.arg("-s").arg(s);
    }
    cmd.args(args).stdin(Stdio::null());
    let out = cmd
        .output()
        .map_err(|e| format!("Cannot run {}: {}", adb, e))?;
    if !out.status.success() {
        let fallback = format!("adb {} exited with {:?}", args.join(" "), out.status.code());
        return Err(adb_message(&out.stderr, &fallback));
    }
    Ok(out.stdout)
}

fn atomic_write_bytes(target: &Path, data: &[u8]) -> Result<(), String> {
    if let Some(parent) = target.parent() {
        if !parent.as_os_str().is_empty() {
            fs::create_dir_all(parent)
                .map_err(|e| format!("cannot create {}: {}", parent.display(), e))?;
        }
    }
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let tmp_name = format!(
        ".{}.tmp.{}.{}",
        target
            .file_name()
            .and_then(|n| n.to_str())
            .unwrap_or("pull-logs"),
        std::process::id(),
        nanos
    );
    let tmp_path = match target.parent() {
        Some(p) if !p.as_os_str().is_empty() => p.join(tmp_name),
        _ => PathBuf::from(tmp_name),
    };
    let write_res = File::create(&tmp_path).and_then(|mut f| {
        f.write_all(data)?;
        f.flush()
    });
    if let Err(e) = write_res {
        let _ = fs::remove_file(&tmp_path);
        return Err(format!("failed writing temp file: {}", e));
    }
    if let Err(e) = fs::rename(&tmp_path, target) {
        let _ = fs::remove_file(&tmp_path);
        return Err(format!("failed finalizing {}: {}", target.display(), e));
    }
    Ok(())
}

/// Execute `pull-logs` (supports `tar` run-record export matching `tools/pull-logs.py`,
/// `logcat` crash/ANR diagnostics, or `all`, plus `--dry-run`).
pub fn run_pull_logs(opts: &PullLogsOptions) -> PullLogsReport {
    let start = Instant::now();
    let mode_str = match opts.mode {
        PullMode::Logcat => "logcat",
        PullMode::Tar => "tar",
        PullMode::All => "all",
    }
    .to_string();

    if !is_valid_android_package(&opts.package) {
        return PullLogsReport {
            ok: false,
            mode: mode_str,
            serial: opts.serial.clone(),
            package: opts.package.clone(),
            output_path: opts.output.as_ref().map(|p| p.display().to_string()),
            bytes_written: 0,
            planned_commands: Vec::new(),
            analysis: None,
            message: format!("Invalid Android package name: {}", opts.package),
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let resolved_serial = opts
        .serial
        .clone()
        .or_else(|| env::var("ANDROID_SERIAL").ok().filter(|s| !s.is_empty()));

    if let Some(ref s) = resolved_serial {
        if s.bytes().any(|b| b <= 0x20 || b == 0x7f) {
            return PullLogsReport {
                ok: false,
                mode: mode_str,
                serial: Some(s.clone()),
                package: opts.package.clone(),
                output_path: opts.output.as_ref().map(|p| p.display().to_string()),
                bytes_written: 0,
                planned_commands: Vec::new(),
                analysis: None,
                message: "Invalid ADB device serial".to_string(),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    }

    let prefix = build_adb_prefix(&opts.adb, resolved_serial.as_deref());
    let lines_arg = opts.lines.to_string();
    let planned = match opts.mode {
        PullMode::Tar => vec![
            format_cmd(&prefix, &["shell", "-T", "run-as", &opts.package, "pwd"]),
            format_cmd(
                &prefix,
                &["shell", "-T", "run-as", &opts.package, "test", "-d", "files/runs"],
            ),
            format_cmd(
                &prefix,
                &[
                    "shell",
                    "-T",
                    "run-as",
                    &opts.package,
                    "test",
                    "-d",
                    "no_backup/harness-traces",
                ],
            ),
            format_cmd(
                &prefix,
                &[
                    "shell",
                    "-T",
                    "run-as",
                    &opts.package,
                    "tar",
                    "-cf",
                    "-",
                    "files/runs",
                    "no_backup/harness-traces",
                ],
            ),
        ],
        PullMode::Logcat | PullMode::All => {
            let mut cmds = vec![
                format_cmd(&prefix, &["shell", "getprop", "ro.product.model"]),
                format_cmd(&prefix, &["shell", "getprop", "ro.build.version.release"]),
                format_cmd(&prefix, &["shell", "pidof", &opts.package]),
                format_cmd(
                    &prefix,
                    &["logcat", "-d", "-v", "threadtime", "-t", &lines_arg],
                ),
                format_cmd(
                    &prefix,
                    &["logcat", "-b", "crash", "-d", "-v", "threadtime"],
                ),
                format_cmd(&prefix, &["shell", "dumpsys", "activity", "anr"]),
            ];
            if opts.mode == PullMode::All {
                cmds.push(format_cmd(
                    &prefix,
                    &["shell", "-T", "run-as", &opts.package, "pwd"],
                ));
            }
            cmds
        }
    };

    if opts.dry_run {
        return PullLogsReport {
            ok: true,
            mode: mode_str,
            serial: resolved_serial,
            package: opts.package.clone(),
            output_path: opts.output.as_ref().map(|p| p.display().to_string()),
            bytes_written: 0,
            planned_commands: planned,
            analysis: None,
            message: "dry-run validated package and ADB command plan".to_string(),
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let serial = match resolved_serial {
        Some(s) => s,
        None => match detect_single_device(&opts.adb) {
            Ok(s) => s,
            Err(e) => {
                return PullLogsReport {
                    ok: false,
                    mode: mode_str,
                    serial: None,
                    package: opts.package.clone(),
                    output_path: opts.output.as_ref().map(|p| p.display().to_string()),
                    bytes_written: 0,
                    planned_commands: planned,
                    analysis: None,
                    message: e,
                    elapsed_ms: start.elapsed().as_millis(),
                };
            }
        },
    };

    if opts.mode == PullMode::Tar {
        return run_tar_export(opts, &serial, planned, start);
    }

    run_logcat_collect(opts, &serial, mode_str, planned, start)
}

fn run_tar_export(
    opts: &PullLogsOptions,
    serial: &str,
    planned: Vec<String>,
    start: Instant,
) -> PullLogsReport {
    let output_path = match &opts.output {
        Some(p) => p.clone(),
        None => {
            return PullLogsReport {
                ok: false,
                mode: "tar".to_string(),
                serial: Some(serial.to_string()),
                package: opts.package.clone(),
                output_path: None,
                bytes_written: 0,
                planned_commands: planned,
                analysis: None,
                message: "tar mode requires --out <file>".to_string(),
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };

    if let Err(e) = run_adb_capture(
        &opts.adb,
        Some(serial),
        &["shell", "-T", "run-as", &opts.package, "pwd"],
    ) {
        return PullLogsReport {
            ok: false,
            mode: "tar".to_string(),
            serial: Some(serial.to_string()),
            package: opts.package.clone(),
            output_path: Some(output_path.display().to_string()),
            bytes_written: 0,
            planned_commands: planned,
            analysis: None,
            message: if e.is_empty() {
                format!("Android does not allow run-as for {}", opts.package)
            } else {
                e
            },
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let mut present_paths: Vec<&str> = Vec::new();
    for remote in &["files/runs", "no_backup/harness-traces"] {
        let res = Command::new(&opts.adb)
            .args([
                "-s",
                serial,
                "shell",
                "-T",
                "run-as",
                &opts.package,
                "test",
                "-d",
                remote,
            ])
            .stdin(Stdio::null())
            .output();
        match res {
            Ok(out) if out.status.success() => present_paths.push(*remote),
            Ok(out)
                if out.status.code() == Some(1)
                    && String::from_utf8_lossy(&out.stderr).trim().is_empty() =>
            {
                // Absent directory; continue
            }
            Ok(out) => {
                let fallback = format!(
                    "adb test -d {} exited {:?}",
                    remote,
                    out.status.code()
                );
                return PullLogsReport {
                    ok: false,
                    mode: "tar".to_string(),
                    serial: Some(serial.to_string()),
                    package: opts.package.clone(),
                    output_path: Some(output_path.display().to_string()),
                    bytes_written: 0,
                    planned_commands: planned,
                    analysis: None,
                    message: adb_message(&out.stderr, &fallback),
                    elapsed_ms: start.elapsed().as_millis(),
                };
            }
            Err(e) => {
                return PullLogsReport {
                    ok: false,
                    mode: "tar".to_string(),
                    serial: Some(serial.to_string()),
                    package: opts.package.clone(),
                    output_path: Some(output_path.display().to_string()),
                    bytes_written: 0,
                    planned_commands: planned,
                    analysis: None,
                    message: format!("Cannot run {}: {}", opts.adb, e),
                    elapsed_ms: start.elapsed().as_millis(),
                };
            }
        }
    }

    if present_paths.is_empty() {
        return PullLogsReport {
            ok: false,
            mode: "tar".to_string(),
            serial: Some(serial.to_string()),
            package: opts.package.clone(),
            output_path: Some(output_path.display().to_string()),
            bytes_written: 0,
            planned_commands: planned,
            analysis: None,
            message: "No records yet. Run a task in NOSIH first.".to_string(),
            elapsed_ms: start.elapsed().as_millis(),
        };
    }

    let mut tar_args = vec!["shell", "-T", "run-as", &opts.package, "tar", "-cf", "-"];
    tar_args.extend_from_slice(&present_paths);

    match run_adb_capture(&opts.adb, Some(serial), &tar_args) {
        Ok(bytes) => {
            if let Err(e) = atomic_write_bytes(&output_path, &bytes) {
                return PullLogsReport {
                    ok: false,
                    mode: "tar".to_string(),
                    serial: Some(serial.to_string()),
                    package: opts.package.clone(),
                    output_path: Some(output_path.display().to_string()),
                    bytes_written: 0,
                    planned_commands: planned,
                    analysis: None,
                    message: e,
                    elapsed_ms: start.elapsed().as_millis(),
                };
            }
            PullLogsReport {
                ok: true,
                mode: "tar".to_string(),
                serial: Some(serial.to_string()),
                package: opts.package.clone(),
                output_path: Some(output_path.display().to_string()),
                bytes_written: bytes.len(),
                planned_commands: planned,
                analysis: None,
                message: format!(
                    "exported {} bytes ({}) to {}",
                    bytes.len(),
                    present_paths.join(", "),
                    output_path.display()
                ),
                elapsed_ms: start.elapsed().as_millis(),
            }
        }
        Err(e) => PullLogsReport {
            ok: false,
            mode: "tar".to_string(),
            serial: Some(serial.to_string()),
            package: opts.package.clone(),
            output_path: Some(output_path.display().to_string()),
            bytes_written: 0,
            planned_commands: planned,
            analysis: None,
            message: e,
            elapsed_ms: start.elapsed().as_millis(),
        },
    }
}

fn run_logcat_collect(
    opts: &PullLogsOptions,
    serial: &str,
    mode_str: String,
    planned: Vec<String>,
    start: Instant,
) -> PullLogsReport {
    let mut bundle = String::new();
    let model = run_adb_capture(&opts.adb, Some(serial), &["shell", "getprop", "ro.product.model"])
        .map(|b| String::from_utf8_lossy(&b).trim().to_string())
        .unwrap_or_else(|_| "unknown".to_string());
    let android_ver = run_adb_capture(
        &opts.adb,
        Some(serial),
        &["shell", "getprop", "ro.build.version.release"],
    )
    .map(|b| String::from_utf8_lossy(&b).trim().to_string())
    .unwrap_or_else(|_| "unknown".to_string());
    let pid = run_adb_capture(&opts.adb, Some(serial), &["shell", "pidof", &opts.package])
        .map(|b| String::from_utf8_lossy(&b).trim().to_string())
        .unwrap_or_else(|_| "not-running".to_string());

    bundle.push_str(&format!(
        "=== NOSIH DIAGNOSTIC LOG BUNDLE ===\ndevice: {}\nmodel: {}\nandroid: {}\npackage: {}\npid: {}\n\n",
        serial, model, android_ver, opts.package, pid
    ));

    let lines_arg = opts.lines.to_string();
    let logcat_main = match run_adb_capture(
        &opts.adb,
        Some(serial),
        &["logcat", "-d", "-v", "threadtime", "-t", &lines_arg],
    ) {
        Ok(b) => String::from_utf8_lossy(&b).into_owned(),
        Err(e) => {
            return PullLogsReport {
                ok: false,
                mode: mode_str,
                serial: Some(serial.to_string()),
                package: opts.package.clone(),
                output_path: opts.output.as_ref().map(|p| p.display().to_string()),
                bytes_written: 0,
                planned_commands: planned,
                analysis: None,
                message: e,
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
    };
    bundle.push_str("=== LOGCAT (MAIN/SYSTEM) ===\n");
    bundle.push_str(&logcat_main);
    bundle.push('\n');

    if let Ok(crash_bytes) = run_adb_capture(
        &opts.adb,
        Some(serial),
        &["logcat", "-b", "crash", "-d", "-v", "threadtime"],
    ) {
        bundle.push_str("=== LOGCAT (CRASH BUFFER) ===\n");
        bundle.push_str(&String::from_utf8_lossy(&crash_bytes));
        bundle.push('\n');
    }

    if let Ok(anr_bytes) = run_adb_capture(
        &opts.adb,
        Some(serial),
        &["shell", "dumpsys", "activity", "anr"],
    ) {
        bundle.push_str("=== ANR DIAGNOSTICS ===\n");
        bundle.push_str(&String::from_utf8_lossy(&anr_bytes));
        bundle.push('\n');
    }

    let analysis = analyze_log_bundle(&bundle, &opts.package);
    let mut bytes_written = bundle.len();
    let out_str = if let Some(ref target) = opts.output {
        if let Err(e) = atomic_write_bytes(target, bundle.as_bytes()) {
            return PullLogsReport {
                ok: false,
                mode: mode_str,
                serial: Some(serial.to_string()),
                package: opts.package.clone(),
                output_path: Some(target.display().to_string()),
                bytes_written: 0,
                planned_commands: planned,
                analysis: Some(analysis),
                message: e,
                elapsed_ms: start.elapsed().as_millis(),
            };
        }
        Some(target.display().to_string())
    } else {
        bytes_written = 0;
        None
    };

    PullLogsReport {
        ok: true,
        mode: mode_str,
        serial: Some(serial.to_string()),
        package: opts.package.clone(),
        output_path: out_str,
        bytes_written,
        planned_commands: planned,
        analysis: Some(analysis),
        message: "collected logcat, crash buffer, and ANR diagnostics".to_string(),
        elapsed_ms: start.elapsed().as_millis(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn validates_android_package_names() {
        assert!(is_valid_android_package("com.nosih.ai"));
        assert!(is_valid_android_package("com.nosih.ai.logs"));
        assert!(!is_valid_android_package("nosih"));
        assert!(!is_valid_android_package("com.nosih;rm -rf /"));
        assert!(!is_valid_android_package("123.bad.pkg"));
        assert!(!is_valid_android_package("com..nosih"));
    }

    #[test]
    fn analyzes_crash_and_anr_logs() {
        let sample = "\
12-13 09:00:00.001  1000  1001 I ActivityManager: Start proc com.nosih.ai
12-13 09:00:01.002  1000  1001 E AndroidRuntime: FATAL EXCEPTION: main
12-13 09:00:01.003  1000  1001 E AndroidRuntime: Process: com.nosih.ai, PID: 1234
12-13 09:00:05.000  1000  1001 E ActivityManager: ANR in com.nosih.ai
12-13 09:00:06.000  1000  1001 F libc    : Fatal signal 11 (SIGSEGV)
";
        let analysis = analyze_log_bundle(sample, "com.nosih.ai");
        assert_eq!(analysis.total_lines, 5);
        assert_eq!(analysis.package_lines, 3);
        assert_eq!(analysis.fatal_exceptions, 1);
        assert_eq!(analysis.anr_events, 1);
        assert_eq!(analysis.native_crashes, 1);
        assert_eq!(analysis.error_lines, 4);
    }

    #[test]
    fn dry_run_plans_commands_without_device() {
        let opts = PullLogsOptions {
            serial: Some("emulator-5554".to_string()),
            package: "com.nosih.ai".to_string(),
            mode: PullMode::Tar,
            dry_run: true,
            ..PullLogsOptions::default()
        };
        let report = run_pull_logs(&opts);
        assert!(report.ok);
        assert_eq!(report.planned_commands.len(), 4);
        assert!(report.planned_commands[0].contains("-s emulator-5554"));
        assert!(report.planned_commands[0].contains("run-as com.nosih.ai"));
    }

    #[test]
    fn adb_message_prefers_stderr() {
        assert_eq!(
            adb_message(b"  device offline\n", "fallback"),
            "device offline"
        );
        assert_eq!(adb_message(b"   \n", "fallback"), "fallback");
    }
}
