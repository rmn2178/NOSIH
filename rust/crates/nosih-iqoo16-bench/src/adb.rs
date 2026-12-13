//! Zero-dependency ADB bridge and Android / iQOO 16 (`SM8975`) telemetry parsers.
//! Parses `ro.soc.model`, `dumpsys battery` (including Bypass Charging detection),
//! `/sys/class/thermal/thermal_zone*/temp`, `dumpsys meminfo com.nosih.ai`,
//! and triggers NOSIH benchmark intents.

use std::env;
use std::process::Command;

pub const NOSIH_PKG: &str = "com.nosih.ai";
/// Broadcast action prefix registered in `NosihAccessibilityService` (`namespace = "com.nosih"`).
pub const NOSIH_ACTION_PREFIX: &str = "com.nosih";
/// Android logcat tag emitted by `AgentRunner` and `NosihAccessibilityService`.
pub const NOSIH_LOG_TAG: &str = "Nosih";

#[derive(Debug, Clone)]
pub struct AdbClient {
    adb_bin: String,
    serial: Option<String>,
}

#[derive(Debug, Clone, Default)]
pub struct DeviceIdentity {
    pub soc_model: String,
    pub product_model: String,
    pub board_platform: String,
    pub android_release: String,
}

#[derive(Debug, Clone, Default)]
pub struct BatteryStatus {
    pub level_pct: f64,
    pub temp_c: f64,
    pub voltage_mv: i64,
    pub current_ua: Option<i64>,
    pub status_code: i32, // 2=CHARGING, 3=DISCHARGING, 4=NOT_CHARGING, 5=FULL
    pub ac_powered: bool,
    pub usb_powered: bool,
    pub wireless_powered: bool,
    pub charge_counter_uah: Option<i64>,
    pub bypass_charging_active: bool,
}

#[derive(Debug, Clone, Default)]
pub struct ThermalSnapshot {
    pub skin_c: f64,
    pub soc_c: f64,
    pub battery_c: f64,
    pub npu_c: f64,
    pub gpu_c: f64,
    pub max_zone_name: String,
    pub max_temp_c: f64,
    pub zone_count: usize,
}

#[derive(Debug, Clone, Default)]
pub struct MemInfoSnapshot {
    pub total_pss_mb: f64,
    pub total_rss_mb: f64,
    pub native_heap_mb: f64,
    pub dalvik_heap_mb: f64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TurnTiming {
    pub step: u32,
    pub model_ms: u64,
    pub ttfb_ms: Option<u64>,
    pub out_ms: Option<u64>,
    pub tool: Option<String>,
    pub tool_ms: u64,
    pub settle_ms: u64,
    pub settle: Option<String>,
    pub read_ms: u64,
}

impl AdbClient {
    pub fn new(serial: Option<String>) -> Self {
        let adb_bin = env::var("ADB").unwrap_or_else(|_| "adb".to_string());
        Self { adb_bin, serial }
    }

    pub fn run(&self, args: &[&str]) -> Result<String, String> {
        let mut cmd = Command::new(&self.adb_bin);
        if let Some(ref s) = self.serial {
            cmd.arg("-s").arg(s);
        }
        cmd.args(args);
        let output = cmd
            .output()
            .map_err(|e| format!("Failed to invoke '{}': {}", self.adb_bin, e))?;
        if !output.status.success() {
            let stderr = String::from_utf8_lossy(&output.stderr);
            return Err(format!(
                "adb {:?} failed (exit {:?}): {}",
                args,
                output.status.code(),
                stderr.trim()
            ));
        }
        Ok(String::from_utf8_lossy(&output.stdout).into_owned())
    }

    pub fn shell(&self, command: &str) -> Result<String, String> {
        self.run(&["shell", command]).map(|s| s.trim().to_string())
    }

    pub fn probe_device_identity(&self) -> Result<DeviceIdentity, String> {
        let out = self.shell(
            "echo SOC=$(getprop ro.soc.model); \
             echo MODEL=$(getprop ro.product.model); \
             echo BOARD=$(getprop ro.board.platform); \
             echo REL=$(getprop ro.build.version.release)",
        )?;
        let mut id = DeviceIdentity::default();
        for line in out.lines() {
            let line = line.trim();
            if let Some(v) = line.strip_prefix("SOC=") {
                id.soc_model = v.trim().to_string();
            } else if let Some(v) = line.strip_prefix("MODEL=") {
                id.product_model = v.trim().to_string();
            } else if let Some(v) = line.strip_prefix("BOARD=") {
                id.board_platform = v.trim().to_string();
            } else if let Some(v) = line.strip_prefix("REL=") {
                id.android_release = v.trim().to_string();
            }
        }
        Ok(id)
    }

    pub fn read_battery_status(&self) -> Result<BatteryStatus, String> {
        let dumpsys = self.shell("dumpsys battery")?;
        // Also query optional iQOO / vivo / Qualcomm sysfs bypass indicators (best-effort)
        let sysfs = self
            .shell(
                "echo CUR=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); \
                 echo CHGEN=$(cat /sys/class/power_supply/battery/charging_enabled 2>/dev/null); \
                 echo SUSPEND=$(cat /sys/class/power_supply/battery/input_suspend 2>/dev/null); \
                 echo BYPASS=$(cat /sys/class/power_supply/battery/bypass_charging 2>/dev/null)",
            )
            .unwrap_or_default();
        Ok(parse_battery_status(&dumpsys, &sysfs))
    }

    pub fn read_thermal_zones(&self) -> Result<ThermalSnapshot, String> {
        let out = self.shell(
            "for z in /sys/class/thermal/thermal_zone*; do \
                t=$(cat \"$z/type\" 2>/dev/null); \
                v=$(cat \"$z/temp\" 2>/dev/null); \
                [ -n \"$t\" ] && [ -n \"$v\" ] && echo \"$t=$v\"; \
             done",
        )?;
        Ok(parse_thermal_zones(&out))
    }

    pub fn read_meminfo(&self, pkg: &str) -> Result<MemInfoSnapshot, String> {
        let out = self.shell(&format!("dumpsys meminfo {}", pkg))?;
        Ok(parse_meminfo(&out))
    }

    pub fn trigger_nosih_bench_probe(&self, mode: &str) -> Result<String, String> {
        let cmd = format!(
            "am broadcast -a {}.DEBUG_PROBE --es mode bench-{}",
            NOSIH_ACTION_PREFIX, mode
        );
        self.shell(&cmd)
    }

    pub fn trigger_nosih_stop(&self) -> Result<String, String> {
        self.shell(&format!("am broadcast -a {}.DEBUG_STOP", NOSIH_ACTION_PREFIX))
    }

    pub fn read_recent_phoneuse_timings(&self) -> Result<Vec<TurnTiming>, String> {
        let tag_filter = format!("{}:*", NOSIH_LOG_TAG);
        let log = self.run(&["logcat", "-d", "-t", "200", "-s", &tag_filter])?;
        Ok(parse_phoneuse_timings(&log))
    }
}

/// Parses `dumpsys battery` plus optional sysfs flags and detects Bypass Charging.
pub fn parse_battery_status(dumpsys: &str, sysfs: &str) -> BatteryStatus {
    let mut b = BatteryStatus::default();
    let mut scale: f64 = 100.0;
    let mut level: f64 = 0.0;

    for line in dumpsys.lines() {
        let trimmed = line.trim();
        let mut parts = trimmed.splitn(2, ':');
        let key = match parts.next() {
            Some(k) => k.trim(),
            None => continue,
        };
        let val = match parts.next() {
            Some(v) => v.trim(),
            None => continue,
        };
        match key {
            "AC powered" => b.ac_powered = val.eq_ignore_ascii_case("true"),
            "USB powered" => b.usb_powered = val.eq_ignore_ascii_case("true"),
            "Wireless powered" => b.wireless_powered = val.eq_ignore_ascii_case("true"),
            "status" => {
                if let Ok(code) = val.parse::<i32>() {
                    b.status_code = code;
                }
            }
            "level" => {
                if let Ok(l) = val.parse::<f64>() {
                    level = l;
                }
            }
            "scale" => {
                if let Ok(s) = val.parse::<f64>() {
                    if s > 0.0 {
                        scale = s;
                    }
                }
            }
            "voltage" => {
                if let Ok(v) = val.parse::<i64>() {
                    b.voltage_mv = v;
                }
            }
            "temperature" => {
                // dumpsys reports tenths of °C (e.g., 342 -> 34.2°C)
                if let Ok(t) = val.parse::<f64>() {
                    b.temp_c = if t > 100.0 { t / 10.0 } else { t };
                }
            }
            "Charge counter" => {
                if let Ok(cc) = val.parse::<i64>() {
                    b.charge_counter_uah = Some(cc);
                }
            }
            _ => {}
        }
    }
    b.level_pct = (level / scale) * 100.0;

    let mut sysfs_bypass_flag = false;
    let mut charging_disabled = false;
    for line in sysfs.lines() {
        let trimmed = line.trim();
        if let Some(v) = trimmed.strip_prefix("CUR=") {
            if let Ok(cur) = v.trim().parse::<i64>() {
                b.current_ua = Some(cur);
            }
        } else if let Some(v) = trimmed.strip_prefix("CHGEN=") {
            if v.trim() == "0" {
                charging_disabled = true;
            }
        } else if let Some(v) = trimmed.strip_prefix("BYPASS=") {
            if v.trim() == "1" || v.trim().eq_ignore_ascii_case("true") {
                sysfs_bypass_flag = true;
            }
        }
    }

    // Bypass Charging detection:
    // 1. Explicit iQOO / vivo sysfs flag `bypass_charging == 1`, OR
    // 2. External AC/USB power connected + charging_enabled == 0, OR
    // 3. External AC/USB power connected + Android battery status == NOT_CHARGING (4)
    //    while level < 98% (distinguishes active bypass from battery-full cutoff), OR
    // 4. External power connected + |battery current| < 150 mA while level < 98%.
    let external_power = b.ac_powered || b.usb_powered;
    let near_zero_batt_current = b
        .current_ua
        .map(|ua| ua.unsigned_abs() < 150_000)
        .unwrap_or(false);
    b.bypass_charging_active = sysfs_bypass_flag
        || (external_power && charging_disabled)
        || (external_power && b.status_code == 4 && b.level_pct < 98.0)
        || (external_power && near_zero_batt_current && b.level_pct < 98.0 && b.status_code != 2);

    b
}

/// Parses `type=temp` lines from `/sys/class/thermal/thermal_zone*`.
pub fn parse_thermal_zones(raw: &str) -> ThermalSnapshot {
    let mut snap = ThermalSnapshot::default();
    for line in raw.lines() {
        let trimmed = line.trim();
        let mut parts = trimmed.splitn(2, '=');
        let ztype = match parts.next() {
            Some(t) if !t.trim().is_empty() => t.trim(),
            _ => continue,
        };
        let raw_val = match parts.next().and_then(|v| v.trim().parse::<f64>().ok()) {
            Some(v) => v,
            None => continue,
        };
        let temp_c = if raw_val.abs() > 200.0 {
            raw_val / 1000.0
        } else {
            raw_val
        };
        // Ignore obviously bogus uninitialized sensors
        if !(-20.0..=140.0).contains(&temp_c) {
            continue;
        }
        snap.zone_count += 1;
        let lower = ztype.to_ascii_lowercase();
        if temp_c > snap.max_temp_c {
            snap.max_temp_c = temp_c;
            snap.max_zone_name = ztype.to_string();
        }
        if lower.contains("skin") || lower.contains("shell") || lower.contains("xo-therm") || lower.contains("quiet-therm") {
            if temp_c > snap.skin_c {
                snap.skin_c = temp_c;
            }
        }
        if lower.contains("cpu") || lower.contains("soc") || lower.contains("cpuss") {
            if temp_c > snap.soc_c {
                snap.soc_c = temp_c;
            }
        }
        if lower.contains("npu") || lower.contains("nsp") || lower.contains("htp") || lower.contains("cdsp") {
            if temp_c > snap.npu_c {
                snap.npu_c = temp_c;
            }
        }
        if lower.contains("gpu") || lower.contains("gpuss") {
            if temp_c > snap.gpu_c {
                snap.gpu_c = temp_c;
            }
        }
        if lower.contains("batt") {
            if temp_c > snap.battery_c {
                snap.battery_c = temp_c;
            }
        }
    }
    if snap.skin_c == 0.0 && snap.battery_c > 0.0 {
        snap.skin_c = snap.battery_c;
    }
    if snap.soc_c == 0.0 {
        snap.soc_c = snap.max_temp_c;
    }
    snap
}

/// Parses `dumpsys meminfo <pkg>` output into MiB figures.
pub fn parse_meminfo(raw: &str) -> MemInfoSnapshot {
    let mut snap = MemInfoSnapshot::default();
    for line in raw.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix("TOTAL PSS:") {
            if let Some(kb) = first_number_token(rest) {
                snap.total_pss_mb = kb / 1024.0;
            }
            if let Some(idx) = rest.find("TOTAL RSS:") {
                if let Some(kb) = first_number_token(&rest[idx + 10..]) {
                    snap.total_rss_mb = kb / 1024.0;
                }
            }
        } else if trimmed.starts_with("TOTAL ") && snap.total_pss_mb == 0.0 {
            let nums: Vec<f64> = trimmed
                .split_whitespace()
                .skip(1)
                .filter_map(|t| t.parse::<f64>().ok())
                .collect();
            if !nums.is_empty() {
                snap.total_pss_mb = nums[0] / 1024.0;
            }
            if nums.len() >= 2 && snap.total_rss_mb == 0.0 {
                snap.total_rss_mb = nums[1] / 1024.0;
            }
        } else if let Some(rest) = trimmed.strip_prefix("Native Heap") {
            if let Some(kb) = first_number_token(rest) {
                snap.native_heap_mb = kb / 1024.0;
            }
        } else if let Some(rest) = trimmed.strip_prefix("Dalvik Heap") {
            if let Some(kb) = first_number_token(rest) {
                snap.dalvik_heap_mb = kb / 1024.0;
            }
        }
    }
    snap
}

fn first_number_token(s: &str) -> Option<f64> {
    s.split_whitespace()
        .find_map(|tok| tok.trim_end_matches(',').parse::<f64>().ok())
}

/// Zero-dependency port of `parse_timings(log)` from `bench/run.py`.
/// Matches `step=<n> model=<n>ms [ttfb=<n>ms] [out=<n>ms]` and
/// `| <tool> <n>ms settle=<n>ms[(...)] read=<n>ms`.
pub fn parse_phoneuse_timings(log: &str) -> Vec<TurnTiming> {
    let mut out = Vec::new();
    for line in log.lines() {
        let trimmed = line.trim();
        let step_idx = match trimmed.find("step=") {
            Some(idx) => idx,
            None => continue,
        };
        let sub = &trimmed[step_idx..];
        let step = match parse_u64_after_prefix(sub, "step=") {
            Some(v) => v as u32,
            None => continue,
        };
        let model_ms = match find_and_parse_ms(sub, "model=") {
            Some(v) => v,
            None => continue,
        };
        let ttfb_ms = find_and_parse_ms(sub, "ttfb=");
        let out_ms = find_and_parse_ms(sub, "out=");

        let mut tool = None;
        let mut tool_ms = 0u64;
        let mut settle_ms = 0u64;
        let mut settle = None;
        let mut read_ms = 0u64;

        if let Some(pipe_idx) = sub.find("| ") {
            let after_pipe = sub[pipe_idx + 2..].trim_start();
            let mut toks = after_pipe.split_whitespace();
            if let (Some(t_name), Some(t_dur)) = (toks.next(), toks.next()) {
                if let Some(ms) = parse_ms_token(t_dur) {
                    if let (Some(s_ms), Some(r_ms)) = (
                        find_and_parse_ms(after_pipe, "settle="),
                        find_and_parse_ms(after_pipe, "read="),
                    ) {
                        tool = Some(t_name.to_string());
                        tool_ms = ms;
                        settle_ms = s_ms;
                        read_ms = r_ms;
                        if let Some(si) = after_pipe.find("settle=") {
                            let s_tail = &after_pipe[si..];
                            if let Some(open) = s_tail.find('(') {
                                if let Some(close) = s_tail[open + 1..].find(')') {
                                    settle = Some(s_tail[open + 1..open + 1 + close].to_string());
                                }
                            }
                        }
                    }
                }
            }
        }

        out.push(TurnTiming {
            step,
            model_ms,
            ttfb_ms,
            out_ms,
            tool,
            tool_ms,
            settle_ms,
            settle,
            read_ms,
        });
    }
    out
}

fn parse_u64_after_prefix(s: &str, prefix: &str) -> Option<u64> {
    let tail = s.strip_prefix(prefix)?;
    let digits: String = tail.chars().take_while(|c| c.is_ascii_digit()).collect();
    digits.parse::<u64>().ok()
}

fn parse_ms_token(tok: &str) -> Option<u64> {
    let trimmed = tok.strip_suffix("ms")?;
    trimmed.parse::<u64>().ok()
}

fn find_and_parse_ms(s: &str, key: &str) -> Option<u64> {
    let idx = s.find(key)?;
    let tail = &s[idx + key.len()..];
    let digit_len = tail.bytes().take_while(|b| b.is_ascii_digit()).count();
    if digit_len == 0 {
        return None;
    }
    if !tail[digit_len..].starts_with("ms") {
        return None;
    }
    tail[..digit_len].parse::<u64>().ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_iqoo16_bypass_charging() {
        let dumpsys = r#"
Current Battery Service state:
  AC powered: true
  USB powered: false
  Wireless powered: false
  status: 4
  level: 78
  scale: 100
  voltage: 4120
  temperature: 334
  Charge counter: 6552000
"#;
        let sysfs = "CUR=12000\nCHGEN=0\nBYPASS=1\n";
        let batt = parse_battery_status(dumpsys, sysfs);
        assert!(batt.ac_powered);
        assert!(batt.bypass_charging_active);
        assert!((batt.level_pct - 78.0).abs() < 1e-6);
        assert!((batt.temp_c - 33.4).abs() < 1e-6);
        assert_eq!(batt.current_ua, Some(12_000));
    }

    #[test]
    fn parses_thermal_zones_and_meminfo() {
        let zones = "\
skin-therm=38400\n\
cpuss-0=67200\n\
nsp-0=61500\n\
gpuss-0=58900\n\
battery=35200\n";
        let t = parse_thermal_zones(zones);
        assert_eq!(t.zone_count, 5);
        assert!((t.skin_c - 38.4).abs() < 1e-6);
        assert!((t.soc_c - 67.2).abs() < 1e-6);
        assert!((t.npu_c - 61.5).abs() < 1e-6);
        assert!((t.gpu_c - 58.9).abs() < 1e-6);
        assert!((t.battery_c - 35.2).abs() < 1e-6);

        let mem = "\
  Native Heap   542720   512000        0\n\
  Dalvik Heap    40960    38000        0\n\
  TOTAL PSS:   614400            TOTAL RSS:   768000\n";
        let m = parse_meminfo(mem);
        assert!((m.total_pss_mb - 600.0).abs() < 1e-6);
        assert!((m.total_rss_mb - 750.0).abs() < 1e-6);
        assert!((m.native_heap_mb - 530.0).abs() < 1e-6);
    }

    #[test]
    fn parses_phoneuse_timings() {
        let log = "12-13 10:00:01.123 I Nosih: timing step=3 model=1420ms ttfb=210ms out=180ms | tap 45ms settle=310ms(idle) read=95ms\n\
                   12-13 10:00:04.456 I Nosih: timing step=4 model=980ms ttfb=150ms\n";
        let ts = parse_phoneuse_timings(log);
        assert_eq!(ts.len(), 2);
        assert_eq!(ts[0].step, 3);
        assert_eq!(ts[0].model_ms, 1420);
        assert_eq!(ts[0].ttfb_ms, Some(210));
        assert_eq!(ts[0].out_ms, Some(180));
        assert_eq!(ts[0].tool.as_deref(), Some("tap"));
        assert_eq!(ts[0].tool_ms, 45);
        assert_eq!(ts[0].settle_ms, 310);
        assert_eq!(ts[0].settle.as_deref(), Some("idle"));
        assert_eq!(ts[0].read_ms, 95);
        assert_eq!(ts[1].step, 4);
        assert_eq!(ts[1].tool, None);
    }

    #[test]
    fn nosih_adb_constants_match_manifest_namespace() {
        assert_eq!(NOSIH_PKG, "com.nosih.ai");
        assert_eq!(NOSIH_ACTION_PREFIX, "com.nosih");
        assert_eq!(NOSIH_LOG_TAG, "Nosih");
    }
}
