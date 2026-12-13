//! Multi-hour continuous soak engine for iQOO 16 (`SM8975`, Snapdragon 8 Elite Extreme Gen 6,
//! 8.5K VC Ice Dome, 8,400 mAh silicon-anode + Direct Bypass Charging).
//!
//! Strictly O(1) constant heap memory:
//! - Welford online statistics + fixed 64-bin stack histograms (zero unbounded `Vec` growth)
//! - Streaming JSONL telemetry flushed on every sample using a single reused scratch buffer
//! - Live ADB mode + high-precision physical thermal/LPDDR5X/ADPF `--dry-run` simulator

use std::fmt::Write as FmtWrite;
use std::fs::File;
use std::io::{BufWriter, Write};
use std::path::PathBuf;
use std::thread;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use crate::adb::{AdbClient, NOSIH_PKG};
use crate::json::escape_json_str;

pub const IQOO16_SOC_ID: &str = "SM8975";
pub const IQOO16_MARKETING_NAME: &str = "iQOO 16 (Snapdragon 8 Elite Extreme Gen 6)";
pub const IQOO16_VC_SPEC: &str = "8.5K VC Ice Dome (8,500 mm^2 Vapor Chamber)";
pub const IQOO16_BATTERY_MAH: f64 = 8400.0;
pub const IQOO16_BATTERY_WH: f64 = 32.42; // 8,400 mAh @ 3.86V nominal
pub const IQOO16_LPDDR5X_ULTRA_PRO_PEAK_GBPS: f64 = 102.4;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SoakMode {
    Auto,
    Npu,
    Gpu,
    Cpu,
    Matrix,
}

impl SoakMode {
    pub fn parse(s: &str) -> Result<Self, String> {
        match s.to_ascii_lowercase().as_str() {
            "auto" => Ok(SoakMode::Auto),
            "npu" => Ok(SoakMode::Npu),
            "gpu" => Ok(SoakMode::Gpu),
            "cpu" => Ok(SoakMode::Cpu),
            "matrix" => Ok(SoakMode::Matrix),
            other => Err(format!(
                "Invalid soak mode '{}': expected auto|npu|gpu|cpu|matrix",
                other
            )),
        }
    }

    pub fn as_str(&self) -> &'static str {
        match self {
            SoakMode::Auto => "auto",
            SoakMode::Npu => "npu",
            SoakMode::Gpu => "gpu",
            SoakMode::Cpu => "cpu",
            SoakMode::Matrix => "matrix",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ActiveBackend {
    Auto = 0,
    Npu = 1,
    Gpu = 2,
    Cpu = 3,
}

impl ActiveBackend {
    pub fn as_str(&self) -> &'static str {
        match self {
            ActiveBackend::Auto => "auto",
            ActiveBackend::Npu => "npu",
            ActiveBackend::Gpu => "gpu",
            ActiveBackend::Cpu => "cpu",
        }
    }

    pub fn idx(&self) -> usize {
        *self as usize
    }

    pub fn all() -> [ActiveBackend; 4] {
        [
            ActiveBackend::Auto,
            ActiveBackend::Npu,
            ActiveBackend::Gpu,
            ActiveBackend::Cpu,
        ]
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BypassPolicy {
    Auto,
    On,
    Off,
}

impl BypassPolicy {
    pub fn parse(s: &str) -> Result<Self, String> {
        match s.to_ascii_lowercase().as_str() {
            "auto" => Ok(BypassPolicy::Auto),
            "on" | "true" | "1" => Ok(BypassPolicy::On),
            "off" | "false" | "0" => Ok(BypassPolicy::Off),
            other => Err(format!(
                "Invalid bypass-charging policy '{}': expected auto|on|off",
                other
            )),
        }
    }
}

#[derive(Debug, Clone)]
pub struct SoakConfig {
    pub hours: f64,
    pub interval_ms: u64,
    pub mode: SoakMode,
    pub adb_serial: Option<String>,
    pub dry_run: bool,
    pub out_jsonl: Option<PathBuf>,
    pub soft_throttle_c: f64,
    pub hard_cutoff_c: f64,
    pub bypass_policy: BypassPolicy,
    pub context_tokens: usize,
}

impl Default for SoakConfig {
    fn default() -> Self {
        Self {
            hours: 4.0,
            interval_ms: 5000,
            mode: SoakMode::Auto,
            adb_serial: None,
            dry_run: false,
            out_jsonl: None,
            soft_throttle_c: 41.0,
            hard_cutoff_c: 45.0,
            bypass_policy: BypassPolicy::Auto,
            context_tokens: 16384,
        }
    }
}

/// Strictly O(1) memory streaming statistics (Welford's online algorithm + 64-bin fixed histogram).
#[derive(Debug, Clone)]
pub struct OnlineStats {
    pub count: u64,
    pub mean: f64,
    m2: f64,
    pub min: f64,
    pub max: f64,
    hist_lo: f64,
    hist_hi: f64,
    bins: [u64; 64],
}

impl OnlineStats {
    pub fn new(hist_lo: f64, hist_hi: f64) -> Self {
        Self {
            count: 0,
            mean: 0.0,
            m2: 0.0,
            min: f64::INFINITY,
            max: f64::NEG_INFINITY,
            hist_lo,
            hist_hi,
            bins: [0u64; 64],
        }
    }

    pub fn push(&mut self, x: f64) {
        if !x.is_finite() {
            return;
        }
        self.count += 1;
        if x < self.min {
            self.min = x;
        }
        if x > self.max {
            self.max = x;
        }
        let delta = x - self.mean;
        self.mean += delta / (self.count as f64);
        let delta2 = x - self.mean;
        self.m2 += delta * delta2;

        let span = self.hist_hi - self.hist_lo;
        let idx = if span <= 0.0 || x <= self.hist_lo {
            0
        } else if x >= self.hist_hi {
            63
        } else {
            (((x - self.hist_lo) / span) * 64.0).floor().clamp(0.0, 63.0) as usize
        };
        self.bins[idx] += 1;
    }

    pub fn stddev(&self) -> f64 {
        if self.count < 2 {
            0.0
        } else {
            (self.m2 / ((self.count - 1) as f64)).sqrt()
        }
    }

    /// Approximate quantile (`q` in `0.0..=1.0`) from fixed 64-bin histogram (O(1) memory).
    pub fn quantile(&self, q: f64) -> f64 {
        if self.count == 0 {
            return 0.0;
        }
        let target = ((self.count as f64) * q.clamp(0.0, 1.0)).ceil() as u64;
        let target = target.max(1);
        let mut acc = 0u64;
        let bin_w = (self.hist_hi - self.hist_lo) / 64.0;
        for (i, &c) in self.bins.iter().enumerate() {
            acc += c;
            if acc >= target {
                let est = self.hist_lo + (i as f64 + 0.5) * bin_w;
                return est.clamp(self.min, self.max);
            }
        }
        self.max
    }
}

/// Fixed-size O(1) accumulator per backend mode.
#[derive(Debug, Clone)]
pub struct ModeAccumulator {
    pub tps: OnlineStats,
    pub skin_c: OnlineStats,
    pub die_c: OnlineStats,
    pub throttle_pct: OnlineStats,
    pub power_w: OnlineStats,
    pub pss_mb: OnlineStats,
    pub samples: u64,
    pub throttled_samples: u64,
    pub safety_cutoffs: u64,
}

impl ModeAccumulator {
    pub fn new() -> Self {
        Self {
            tps: OnlineStats::new(0.0, 96.0),
            skin_c: OnlineStats::new(20.0, 56.0),
            die_c: OnlineStats::new(25.0, 105.0),
            throttle_pct: OnlineStats::new(0.0, 100.0),
            power_w: OnlineStats::new(0.0, 16.0),
            pss_mb: OnlineStats::new(0.0, 8192.0),
            samples: 0,
            throttled_samples: 0,
            safety_cutoffs: 0,
        }
    }

    pub fn record(&mut self, s: &TelemetrySample) {
        self.samples += 1;
        self.tps.push(s.decode_tps);
        self.skin_c.push(s.skin_temp_c);
        self.die_c.push(s.die_temp_c);
        self.throttle_pct.push(s.throttle_pct);
        self.power_w.push(s.soc_power_w);
        self.pss_mb.push(s.app_pss_mb);
        if s.throttle_pct > 1.0 {
            self.throttled_samples += 1;
        }
        if s.safety_cutoff_active {
            self.safety_cutoffs += 1;
        }
    }

    pub fn throttled_time_pct(&self) -> f64 {
        if self.samples == 0 {
            0.0
        } else {
            (self.throttled_samples as f64 / self.samples as f64) * 100.0
        }
    }
}

/// Fixed-size O(1) overall soak accumulator. Size is strictly constant regardless of duration!
#[derive(Debug, Clone)]
pub struct SoakAccumulator {
    pub overall: ModeAccumulator,
    pub per_mode: [ModeAccumulator; 4],
    pub bypass_samples: u64,
    pub start_battery_pct: Option<f64>,
    pub end_battery_pct: Option<f64>,
    pub cumulative_drain_pct: f64,
    pub has_cumulative_drain: bool,
    pub simulated_seconds: f64,
}

impl SoakAccumulator {
    pub fn new() -> Self {
        Self {
            overall: ModeAccumulator::new(),
            per_mode: [
                ModeAccumulator::new(),
                ModeAccumulator::new(),
                ModeAccumulator::new(),
                ModeAccumulator::new(),
            ],
            bypass_samples: 0,
            start_battery_pct: None,
            end_battery_pct: None,
            cumulative_drain_pct: 0.0,
            has_cumulative_drain: false,
            simulated_seconds: 0.0,
        }
    }

    pub fn record(&mut self, sample: &TelemetrySample) {
        self.overall.record(sample);
        self.per_mode[sample.backend.idx()].record(sample);
        if sample.bypass_charging {
            self.bypass_samples += 1;
        }
        if self.start_battery_pct.is_none() {
            self.start_battery_pct = Some(sample.battery_pct);
        }
        self.end_battery_pct = Some(sample.battery_pct);
        self.simulated_seconds = sample.elapsed_s;
    }

    pub fn record_with_step_drain(&mut self, sample: &TelemetrySample, step_drain_pct: f64) {
        self.record(sample);
        self.has_cumulative_drain = true;
        self.cumulative_drain_pct += step_drain_pct.max(0.0);
    }

    pub fn battery_drain_pct_per_hr(&self) -> f64 {
        let hrs = self.simulated_seconds / 3600.0;
        if hrs <= 1e-6 {
            return 0.0;
        }
        if self.has_cumulative_drain {
            return self.cumulative_drain_pct / hrs;
        }
        match (self.start_battery_pct, self.end_battery_pct) {
            (Some(s), Some(e)) => (s - e).max(0.0) / hrs,
            _ => 0.0,
        }
    }
}

#[derive(Debug, Clone)]
pub struct TelemetrySample {
    pub seq: u64,
    pub timestamp_ms: u128,
    pub elapsed_s: f64,
    pub soc_model: String,
    pub backend: ActiveBackend,
    pub decode_tps: f64,
    pub skin_temp_c: f64,
    pub die_temp_c: f64,
    pub vc_temp_c: f64,
    pub battery_temp_c: f64,
    pub battery_pct: f64,
    pub bypass_charging: bool,
    pub throttle_pct: f64,
    pub adpf_headroom: f64,
    pub soc_power_w: f64,
    pub app_pss_mb: f64,
    pub safety_cutoff_active: bool,
}

#[derive(Debug, Clone)]
pub struct BypassDeltaReport {
    pub bypass_sustained_tps: f64,
    pub non_bypass_sustained_tps: f64,
    pub delta_tps: f64,
    pub bypass_peak_skin_c: f64,
    pub non_bypass_peak_skin_c: f64,
    pub delta_peak_skin_c: f64,
    pub bypass_throttle_pct: f64,
    pub non_bypass_throttle_pct: f64,
    pub delta_throttle_pct: f64,
    pub bypass_drain_pct_hr: f64,
    pub non_bypass_drain_pct_hr: f64,
    pub delta_drain_pct_hr: f64,
}

#[derive(Debug, Clone)]
pub struct SoakReport {
    pub dry_run: bool,
    pub device_label: String,
    pub soc_model: String,
    pub mode: SoakMode,
    pub accumulator: SoakAccumulator,
    pub bypass_delta: Option<BypassDeltaReport>,
    pub wall_elapsed_ms: f64,
    pub jsonl_path: Option<PathBuf>,
    pub accumulator_bytes: usize,
}

/// Deterministic xorshift64* PRNG for reproducible dry-run micro-jitter.
struct Rng64 {
    state: u64,
}

impl Rng64 {
    fn new(seed: u64) -> Self {
        Self {
            state: if seed == 0 { 0x9E37_79B9_7F4A_7C15 } else { seed },
        }
    }

    fn next_u64(&mut self) -> u64 {
        let mut x = self.state;
        x ^= x >> 12;
        x ^= x << 25;
        x ^= x >> 27;
        self.state = x;
        x.wrapping_mul(0x2545_F491_4F6C_DD1D)
    }

    /// Returns a zero-mean triangular-distributed noise value in `[-1.0, 1.0]`.
    fn next_tri(&mut self) -> f64 {
        let u1 = (self.next_u64() >> 11) as f64 / ((1u64 << 53) as f64);
        let u2 = (self.next_u64() >> 11) as f64 / ((1u64 << 53) as f64);
        u1 - u2
    }
}

/// Physical thermal + LPDDR5X Ultra Pro + ADPF predictive throttling state for iQOO 16 (`SM8975`).
struct Iqoo16ThermalSim {
    t_ambient: f64,
    t_die: f64,
    t_vc: f64,
    t_skin: f64,
    t_batt: f64,
    prev_t_skin: f64,
    battery_pct: f64,
    cutoff_latched: bool,
    context_tokens: usize,
    soft_throttle_c: f64,
    hard_cutoff_c: f64,
    bypass_charging: bool,
    rng: Rng64,
}

impl Iqoo16ThermalSim {
    fn new(cfg: &SoakConfig, bypass_charging: bool, seed: u64) -> Self {
        Self {
            t_ambient: 25.0,
            t_die: 34.0,
            t_vc: 30.0,
            t_skin: 29.0,
            t_batt: 29.5,
            prev_t_skin: 29.0,
            battery_pct: 92.0,
            cutoff_latched: false,
            context_tokens: cfg.context_tokens,
            soft_throttle_c: cfg.soft_throttle_c,
            hard_cutoff_c: cfg.hard_cutoff_c,
            bypass_charging,
            rng: Rng64::new(seed),
        }
    }

    /// Unthrottled `LFM2.5-8B-A1B Q4_K_M` (Q8_0 KV) decode tok/s & peak SoC power for each mode.
    fn backend_envelope(&self, backend: ActiveBackend) -> (f64, f64, f64) {
        // Active weights: 1085 MiB + Q8_0 KV (6528 B/tok * ctx)
        let active_gb = 1085.0 / 1024.0;
        let kv_gb = (6528.0 * (self.context_tokens as f64)) / (1024.0 * 1024.0 * 1024.0);
        let gb_per_tok = active_gb + kv_gb;

        // (bw_efficiency_of_102.4_gbps, peak_soc_power_w, steady_pss_mb)
        let (eff, power_w, pss_mb) = match backend {
            ActiveBackend::Auto => (0.65, 5.75, 5580.0),
            ActiveBackend::Npu => (0.61, 4.85, 5420.0),
            ActiveBackend::Gpu => (0.64, 7.65, 5790.0),
            ActiveBackend::Cpu => (0.46, 8.45, 5340.0),
        };
        let eff_bw = IQOO16_LPDDR5X_ULTRA_PRO_PEAK_GBPS * eff;
        let peak_tps = eff_bw / gb_per_tok;
        (peak_tps, power_w, pss_mb)
    }

    fn step(
        &mut self,
        seq: u64,
        elapsed_s: f64,
        dt_s: f64,
        backend: ActiveBackend,
        base_ts_ms: u128,
    ) -> (TelemetrySample, f64) {
        let (peak_tps, peak_soc_w, base_pss_mb) = self.backend_envelope(backend);

        // ADPF predictive thermal headroom controller (mirroring AdpfThermalPerformanceBridge.kt)
        let dt_skin_rate = if dt_s > 0.0 {
            (self.t_skin - self.prev_t_skin) / dt_s
        } else {
            0.0
        };
        self.prev_t_skin = self.t_skin;

        // Hysteresis hard safety cutoff (releases once cooled 2.0 C below hard cutoff)
        if self.t_skin >= self.hard_cutoff_c {
            self.cutoff_latched = true;
        } else if self.cutoff_latched && self.t_skin <= (self.hard_cutoff_c - 2.0) {
            self.cutoff_latched = false;
        }

        let span_c = (self.hard_cutoff_c - self.soft_throttle_c).max(1.0);
        let predicted_skin = self.t_skin + (dt_skin_rate.max(0.0) * 45.0);
        let adpf_headroom = ((predicted_skin - 30.0) / (self.hard_cutoff_c - 30.0).max(1.0)).clamp(0.0, 1.25);

        let throttle_frac = if self.cutoff_latched {
            1.0
        } else if predicted_skin > self.soft_throttle_c {
            let over = (predicted_skin - self.soft_throttle_c) / span_c;
            (over * 0.62).clamp(0.0, 0.60)
        } else {
            0.0
        };

        // DVFS super-linear power scaling: P ~ (1 - 0.72 * throttle)^1.35
        let soc_power_w = if self.cutoff_latched {
            0.85
        } else {
            let scale = (1.0 - 0.72 * throttle_frac).max(0.28);
            peak_soc_w * scale.powf(1.35) + self.rng.next_tri() * 0.14
        };

        // Bypass Charging eliminates battery I^2*R + PMIC charge/discharge conversion heat
        let batt_self_heat_w = if self.bypass_charging {
            0.14
        } else {
            1.95 + 0.08 * soc_power_w
        };
        let system_overhead_w = 0.75; // Modem/display-dim/RAM refresh

        // 3-node lumped RC thermal network for iQOO 16 8.5K VC Ice Dome
        // Integrate in <= 1.0s substeps for unconditional numerical stability
        let substeps = (dt_s.ceil() as u32).max(1);
        let h = dt_s / (substeps as f64);

        let c_die = 6.5; // J/K
        let c_vc = 52.0; // J/K (8,500 mm^2 vapor chamber reservoir)
        let c_skin = 78.0; // J/K (chassis + frame)
        let c_batt = 95.0; // J/K (8,400 mAh silicon-anode cell mass)

        let g_die_vc = 0.24; // W/K
        let g_vc_skin = 0.88; // W/K
        let g_skin_amb = 0.42; // W/K (8.5K VC uniform spreading raises effective chassis area)
        let g_batt_skin = 0.36; // W/K
        let g_batt_amb = 0.10; // W/K

        for _ in 0..substeps {
            let q_die_vc = g_die_vc * (self.t_die - self.t_vc);
            let q_vc_skin = g_vc_skin * (self.t_vc - self.t_skin);
            let q_batt_skin = g_batt_skin * (self.t_batt - self.t_skin);
            let q_skin_amb = g_skin_amb * (self.t_skin - self.t_ambient);
            let q_batt_amb = g_batt_amb * (self.t_batt - self.t_ambient);

            let d_die = (soc_power_w - q_die_vc) / c_die;
            let d_vc = (q_die_vc - q_vc_skin) / c_vc;
            let d_skin = (q_vc_skin + q_batt_skin - q_skin_amb) / c_skin;
            let d_batt = (batt_self_heat_w - q_batt_skin - q_batt_amb) / c_batt;

            self.t_die += d_die * h;
            self.t_vc += d_vc * h;
            self.t_skin += d_skin * h;
            self.t_batt += d_batt * h;
        }

        // Battery SoC depletion
        let total_batt_draw_w = if self.bypass_charging {
            0.025 // Tiny parasitic self-discharge / BMS telemetry while wall supplies SoC directly
        } else {
            soc_power_w + system_overhead_w + batt_self_heat_w * 0.5
        };
        let delta_wh = total_batt_draw_w * (dt_s / 3600.0);
        let step_drain_pct = (delta_wh / IQOO16_BATTERY_WH) * 100.0;
        self.battery_pct = (self.battery_pct - step_drain_pct).max(5.0);

        // Decode throughput (memory-bandwidth bound -> softens throttle penalty vs pure compute)
        let decode_tps = if self.cutoff_latched {
            0.0
        } else {
            let bw_retention = 1.0 - 0.48 * throttle_frac;
            let jitter = 1.0 + self.rng.next_tri() * 0.018;
            (peak_tps * bw_retention * jitter).max(1.0)
        };

        let pss_mb = base_pss_mb + self.rng.next_tri() * 24.0;

        let sample = TelemetrySample {
            seq,
            timestamp_ms: base_ts_ms + (elapsed_s * 1000.0) as u128,
            elapsed_s,
            soc_model: IQOO16_SOC_ID.to_string(),
            backend,
            decode_tps,
            skin_temp_c: self.t_skin,
            die_temp_c: self.t_die,
            vc_temp_c: self.t_vc,
            battery_temp_c: self.t_batt,
            battery_pct: self.battery_pct,
            bypass_charging: self.bypass_charging,
            throttle_pct: throttle_frac * 100.0,
            adpf_headroom,
            soc_power_w,
            app_pss_mb: pss_mb,
            safety_cutoff_active: self.cutoff_latched,
        };
        (sample, step_drain_pct)
    }
}

/// Formats one JSONL telemetry line into a reused scratch `String` (zero heap growth across hours).
pub fn format_sample_jsonl(buf: &mut String, s: &TelemetrySample) {
    buf.clear();
    let _ = write!(
        buf,
        "{{\"seq\":{},\"ts_ms\":{},\"elapsed_s\":{:.2},\"soc\":{},\"mode\":\"{}\",\
\"decode_tps\":{:.2},\"skin_c\":{:.2},\"die_c\":{:.2},\"vc_c\":{:.2},\"batt_c\":{:.2},\
\"batt_pct\":{:.2},\"bypass_charging\":{},\"throttle_pct\":{:.2},\"adpf_headroom\":{:.3},\
\"soc_power_w\":{:.2},\"pss_mb\":{:.1},\"safety_cutoff\":{}}}\n",
        s.seq,
        s.timestamp_ms,
        s.elapsed_s,
        escape_json_str(&s.soc_model),
        s.backend.as_str(),
        s.decode_tps,
        s.skin_temp_c,
        s.die_temp_c,
        s.vc_temp_c,
        s.battery_temp_c,
        s.battery_pct,
        s.bypass_charging,
        s.throttle_pct,
        s.adpf_headroom,
        s.soc_power_w,
        s.app_pss_mb,
        s.safety_cutoff_active,
    );
}

fn select_backend_for_elapsed(mode: SoakMode, elapsed_s: f64, total_s: f64) -> ActiveBackend {
    match mode {
        SoakMode::Auto => ActiveBackend::Auto,
        SoakMode::Npu => ActiveBackend::Npu,
        SoakMode::Gpu => ActiveBackend::Gpu,
        SoakMode::Cpu => ActiveBackend::Cpu,
        SoakMode::Matrix => {
            // Divide the soak into 4 equal phases (NPU -> GPU -> CPU -> Auto)
            // For multi-hour runs (>= 2h), cycle every 30 min so each mode sees both cold and heat-soaked states.
            let phase_s = if total_s >= 7200.0 {
                1800.0
            } else {
                (total_s / 4.0).max(1.0)
            };
            let slot = ((elapsed_s / phase_s).floor() as usize) % 4;
            match slot {
                0 => ActiveBackend::Npu,
                1 => ActiveBackend::Gpu,
                2 => ActiveBackend::Cpu,
                _ => ActiveBackend::Auto,
            }
        }
    }
}

fn now_epoch_ms() -> u128 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_else(|_| Duration::from_secs(0))
        .as_millis()
}

/// Runs either the live ADB continuous soak or the accelerated `--dry-run` iQOO 16 physics simulation.
pub fn run_soak(cfg: &SoakConfig) -> Result<SoakReport, String> {
    if !cfg.hours.is_finite() || cfg.hours <= 0.0 {
        return Err(format!("--hours must be > 0, got {}", cfg.hours));
    }
    if cfg.interval_ms == 0 {
        return Err("--interval-ms must be > 0".to_string());
    }
    if !cfg.soft_throttle_c.is_finite()
        || !cfg.hard_cutoff_c.is_finite()
        || cfg.soft_throttle_c >= cfg.hard_cutoff_c
    {
        return Err(format!(
            "--soft-throttle-c ({}) must be finite and < --cutoff-c ({})",
            cfg.soft_throttle_c, cfg.hard_cutoff_c
        ));
    }

    if cfg.dry_run {
        run_dry_soak(cfg)
    } else {
        run_live_adb_soak(cfg)
    }
}

fn run_dry_soak(cfg: &SoakConfig) -> Result<SoakReport, String> {
    let wall_start = Instant::now();
    let total_s = cfg.hours * 3600.0;
    let dt_s = (cfg.interval_ms as f64) / 1000.0;
    let total_samples = ((total_s / dt_s).ceil() as u64).max(1);
    let base_ts_ms = now_epoch_ms();

    let primary_bypass = match cfg.bypass_policy {
        BypassPolicy::Auto | BypassPolicy::On => true,
        BypassPolicy::Off => false,
    };

    let mut writer: Option<BufWriter<File>> = match &cfg.out_jsonl {
        Some(path) => {
            if let Some(parent) = path.parent() {
                if !parent.as_os_str().is_empty() {
                    std::fs::create_dir_all(parent).map_err(|e| {
                        format!("Failed creating directory {}: {}", parent.display(), e)
                    })?;
                }
            }
            let f = File::create(path)
                .map_err(|e| format!("Failed creating JSONL output {}: {}", path.display(), e))?;
            Some(BufWriter::with_capacity(4096, f))
        }
        None => None,
    };

    let mut primary_sim = Iqoo16ThermalSim::new(cfg, primary_bypass, 0x1600_8975_2026_1213);
    let mut twin_sim = Iqoo16ThermalSim::new(cfg, !primary_bypass, 0x1600_8975_2026_1213);

    let mut acc = SoakAccumulator::new();
    let mut twin_acc = SoakAccumulator::new();

    // Single reusable scratch buffer -> O(1) constant heap memory across arbitrary hours!
    let mut line_buf = String::with_capacity(512);

    for seq in 1..=total_samples {
        let elapsed_s = ((seq as f64) * dt_s).min(total_s);
        let backend = select_backend_for_elapsed(cfg.mode, elapsed_s, total_s);

        let (sample, step_drain) = primary_sim.step(seq, elapsed_s, dt_s, backend, base_ts_ms);
        acc.record_with_step_drain(&sample, step_drain);

        let (twin_sample, twin_drain) = twin_sim.step(seq, elapsed_s, dt_s, backend, base_ts_ms);
        twin_acc.record_with_step_drain(&twin_sample, twin_drain);

        if let Some(ref mut w) = writer {
            format_sample_jsonl(&mut line_buf, &sample);
            w.write_all(line_buf.as_bytes())
                .map_err(|e| format!("Failed writing JSONL telemetry: {}", e))?;
            w.flush()
                .map_err(|e| format!("Failed flushing JSONL telemetry: {}", e))?;
        }
    }

    let (bypass_acc, non_bypass_acc) = if primary_bypass {
        (&acc, &twin_acc)
    } else {
        (&twin_acc, &acc)
    };

    let bypass_delta = BypassDeltaReport {
        bypass_sustained_tps: bypass_acc.overall.tps.mean,
        non_bypass_sustained_tps: non_bypass_acc.overall.tps.mean,
        delta_tps: bypass_acc.overall.tps.mean - non_bypass_acc.overall.tps.mean,
        bypass_peak_skin_c: bypass_acc.overall.skin_c.max,
        non_bypass_peak_skin_c: non_bypass_acc.overall.skin_c.max,
        delta_peak_skin_c: bypass_acc.overall.skin_c.max - non_bypass_acc.overall.skin_c.max,
        bypass_throttle_pct: bypass_acc.overall.throttle_pct.mean,
        non_bypass_throttle_pct: non_bypass_acc.overall.throttle_pct.mean,
        delta_throttle_pct: bypass_acc.overall.throttle_pct.mean
            - non_bypass_acc.overall.throttle_pct.mean,
        bypass_drain_pct_hr: bypass_acc.battery_drain_pct_per_hr(),
        non_bypass_drain_pct_hr: non_bypass_acc.battery_drain_pct_per_hr(),
        delta_drain_pct_hr: bypass_acc.battery_drain_pct_per_hr()
            - non_bypass_acc.battery_drain_pct_per_hr(),
    };

    let report = SoakReport {
        dry_run: true,
        device_label: format!(
            "{} | {} | {:.0} mAh + Bypass Charging",
            IQOO16_MARKETING_NAME, IQOO16_VC_SPEC, IQOO16_BATTERY_MAH
        ),
        soc_model: IQOO16_SOC_ID.to_string(),
        mode: cfg.mode,
        accumulator: acc,
        bypass_delta: Some(bypass_delta),
        wall_elapsed_ms: wall_start.elapsed().as_secs_f64() * 1000.0,
        jsonl_path: cfg.out_jsonl.clone(),
        accumulator_bytes: std::mem::size_of::<SoakAccumulator>(),
    };

    print_soak_report(&report, cfg);
    Ok(report)
}

fn run_live_adb_soak(cfg: &SoakConfig) -> Result<SoakReport, String> {
    let wall_start = Instant::now();
    let adb = AdbClient::new(cfg.adb_serial.clone());
    let ident = adb.probe_device_identity()?;
    let soc_model = if ident.soc_model.is_empty() {
        "UNKNOWN_SOC".to_string()
    } else {
        ident.soc_model.clone()
    };
    let device_label = format!(
        "{} ({}, board={}, Android {})",
        if ident.product_model.is_empty() {
            "Android Device"
        } else {
            ident.product_model.as_str()
        },
        soc_model,
        ident.board_platform,
        ident.android_release
    );

    let mut writer: Option<BufWriter<File>> = match &cfg.out_jsonl {
        Some(path) => {
            if let Some(parent) = path.parent() {
                if !parent.as_os_str().is_empty() {
                    std::fs::create_dir_all(parent).map_err(|e| {
                        format!("Failed creating directory {}: {}", parent.display(), e)
                    })?;
                }
            }
            let f = File::create(path)
                .map_err(|e| format!("Failed creating JSONL output {}: {}", path.display(), e))?;
            Some(BufWriter::with_capacity(4096, f))
        }
        None => None,
    };

    println!("=== NOSIH Live ADB Continuous Soak Runner ===");
    println!("Device : {}", device_label);
    println!(
        "Target : {:.2} hr | interval={} ms | mode={} | cutoff={:.1} C",
        cfg.hours,
        cfg.interval_ms,
        cfg.mode.as_str(),
        cfg.hard_cutoff_c
    );

    let total_s = cfg.hours * 3600.0;
    let interval = Duration::from_millis(cfg.interval_ms);
    let mut acc = SoakAccumulator::new();
    let mut line_buf = String::with_capacity(512);
    let mut seq: u64 = 0;
    let mut cutoff_latched = false;

    loop {
        let elapsed_s = wall_start.elapsed().as_secs_f64();
        if elapsed_s >= total_s {
            break;
        }
        let loop_start = Instant::now();
        seq += 1;

        let backend = select_backend_for_elapsed(cfg.mode, elapsed_s, total_s);
        let batt = adb.read_battery_status().unwrap_or_default();
        let therm = adb.read_thermal_zones().unwrap_or_default();
        let mem = adb.read_meminfo(NOSIH_PKG).unwrap_or_default();

        let skin_c = if therm.skin_c > 0.0 {
            therm.skin_c
        } else {
            batt.temp_c
        };

        // Thermal safety enforcement
        if skin_c >= cfg.hard_cutoff_c {
            if !cutoff_latched {
                let _ = adb.trigger_nosih_stop();
                eprintln!(
                    "[SAFETY] Thermal hard cutoff triggered at {:.1} C >= {:.1} C; pausing NOSIH workload",
                    skin_c, cfg.hard_cutoff_c
                );
            }
            cutoff_latched = true;
        } else if cutoff_latched && skin_c <= (cfg.hard_cutoff_c - 2.0) {
            cutoff_latched = false;
            println!(
                "[SAFETY] Thermal cooldown complete ({:.1} C); resuming NOSIH workload",
                skin_c
            );
        }

        // Trigger NOSIH benchmark probe periodically when below thermal cutoff
        if !cutoff_latched && (seq == 1 || seq % 6 == 0) {
            let _ = adb.trigger_nosih_bench_probe(backend.as_str());
        }

        // Derive live throughput estimate from recent PhoneUse logcat timings when available
        let decode_tps = if cutoff_latched {
            0.0
        } else {
            adb.read_recent_phoneuse_timings()
                .ok()
                .and_then(|ts| ts.last().cloned())
                .map(|last| {
                    if last.model_ms > 0 {
                        (64_000.0 / (last.model_ms as f64)).clamp(1.0, 120.0)
                    } else {
                        0.0
                    }
                })
                .unwrap_or(0.0)
        };

        let span = (cfg.hard_cutoff_c - cfg.soft_throttle_c).max(1.0);
        let throttle_pct = if cutoff_latched {
            100.0
        } else if skin_c > cfg.soft_throttle_c {
            (((skin_c - cfg.soft_throttle_c) / span) * 60.0).clamp(0.0, 60.0)
        } else {
            0.0
        };

        let est_power_w = batt
            .current_ua
            .map(|ua| ((ua.unsigned_abs() as f64) * (batt.voltage_mv as f64)) / 1_000_000_000.0)
            .unwrap_or(0.0);

        let sample = TelemetrySample {
            seq,
            timestamp_ms: now_epoch_ms(),
            elapsed_s,
            soc_model: soc_model.clone(),
            backend,
            decode_tps,
            skin_temp_c: skin_c,
            die_temp_c: therm.soc_c,
            vc_temp_c: (skin_c + therm.soc_c) * 0.5,
            battery_temp_c: batt.temp_c,
            battery_pct: batt.level_pct,
            bypass_charging: batt.bypass_charging_active,
            throttle_pct,
            adpf_headroom: ((skin_c - 30.0) / (cfg.hard_cutoff_c - 30.0).max(1.0)).clamp(0.0, 1.25),
            soc_power_w: est_power_w,
            app_pss_mb: mem.total_pss_mb,
            safety_cutoff_active: cutoff_latched,
        };

        acc.record(&sample);

        if let Some(ref mut w) = writer {
            format_sample_jsonl(&mut line_buf, &sample);
            w.write_all(line_buf.as_bytes())
                .map_err(|e| format!("Failed writing JSONL telemetry: {}", e))?;
            w.flush()
                .map_err(|e| format!("Failed flushing JSONL telemetry: {}", e))?;
        }

        let spent = loop_start.elapsed();
        if spent < interval {
            thread::sleep(interval - spent);
        }
    }

    let report = SoakReport {
        dry_run: false,
        device_label,
        soc_model,
        mode: cfg.mode,
        accumulator: acc,
        bypass_delta: None,
        wall_elapsed_ms: wall_start.elapsed().as_secs_f64() * 1000.0,
        jsonl_path: cfg.out_jsonl.clone(),
        accumulator_bytes: std::mem::size_of::<SoakAccumulator>(),
    };

    print_soak_report(&report, cfg);
    Ok(report)
}

pub fn print_soak_report(r: &SoakReport, cfg: &SoakConfig) {
    let run_kind = if r.dry_run {
        "DRY-RUN PHYSICS SIMULATION"
    } else {
        "LIVE ADB ENDURANCE RUN"
    };
    println!("=== NOSIH iQOO 16 Continuous Soak Report ({}) ===", run_kind);
    println!("Device            : {}", r.device_label);
    println!(
        "Config            : {:.2} hr simulated | interval={} ms | mode={} | ctx={} tok | ADPF soft={:.1} C / cutoff={:.1} C",
        cfg.hours,
        cfg.interval_ms,
        r.mode.as_str(),
        cfg.context_tokens,
        cfg.soft_throttle_c,
        cfg.hard_cutoff_c
    );
    println!(
        "Telemetry         : {} samples | O(1) accumulator={} bytes (0 B unbounded heap growth) | wall={:.2} ms",
        r.accumulator.overall.samples, r.accumulator_bytes, r.wall_elapsed_ms
    );
    if let Some(ref p) = r.jsonl_path {
        println!("Streamed JSONL    : {}", p.display());
    }

    let ov = &r.accumulator.overall;
    let bypass_pct = if ov.samples > 0 {
        (r.accumulator.bypass_samples as f64 / ov.samples as f64) * 100.0
    } else {
        0.0
    };

    println!("\n[OVERALL ENDURANCE SUMMARY]");
    println!(
        "  Sustained Decode : {:.2} tok/s (p50={:.2}, p95={:.2}, min={:.2}, max={:.2}, std={:.2})",
        ov.tps.mean,
        ov.tps.quantile(0.50),
        ov.tps.quantile(0.95),
        ov.tps.min,
        ov.tps.max,
        ov.tps.stddev()
    );
    println!(
        "  Thermal Envelope : Peak Skin={:.2} C (mean {:.2} C) | Peak Die={:.2} C | Avg SoC Power={:.2} W",
        ov.skin_c.max, ov.skin_c.mean, ov.die_c.max, ov.power_w.mean
    );
    println!(
        "  ADPF Throttling  : Mean Throttle={:.2}% | Time Throttled={:.1}% | Safety Cutoffs={}",
        ov.throttle_pct.mean,
        ov.throttled_time_pct(),
        ov.safety_cutoffs
    );
    println!(
        "  Power & Memory   : Bypass Charging={:.1}% of run | Battery Drain={:.2} %/hr | Mean App PSS={:.1} MiB",
        bypass_pct,
        r.accumulator.battery_drain_pct_per_hr(),
        ov.pss_mb.mean
    );

    println!("\n[PER-BACKEND BREAKDOWN]");
    println!(
        "  Backend | Samples | Sustained tok/s | Peak Skin C | Peak Die C | Mean Throttle % | Power W | Cutoffs"
    );
    for b in ActiveBackend::all() {
        let m = &r.accumulator.per_mode[b.idx()];
        if m.samples == 0 {
            continue;
        }
        println!(
            "  {:7} | {:7} | {:15.2} | {:11.2} | {:10.2} | {:15.2} | {:7.2} | {:7}",
            b.as_str(),
            m.samples,
            m.tps.mean,
            m.skin_c.max,
            m.die_c.max,
            m.throttle_pct.mean,
            m.power_w.mean,
            m.safety_cutoffs
        );
    }

    if let Some(ref d) = r.bypass_delta {
        println!("\n[BYPASS CHARGING DELTA (8,400 mAh Direct Bypass ON vs. Battery-Only Reference)]");
        println!(
            "  Sustained tok/s  : {:.2} (Bypass ON) vs {:.2} (Battery)  -> Delta {:+.2} tok/s",
            d.bypass_sustained_tps, d.non_bypass_sustained_tps, d.delta_tps
        );
        println!(
            "  Peak Skin Temp   : {:.2} C (Bypass ON) vs {:.2} C (Battery) -> Delta {:+.2} C",
            d.bypass_peak_skin_c, d.non_bypass_peak_skin_c, d.delta_peak_skin_c
        );
        println!(
            "  Mean Throttle    : {:.2}% (Bypass ON) vs {:.2}% (Battery)  -> Delta {:+.2}%",
            d.bypass_throttle_pct, d.non_bypass_throttle_pct, d.delta_throttle_pct
        );
        println!(
            "  Battery Drain    : {:.2} %/hr (Bypass ON) vs {:.2} %/hr (Battery) -> Delta {:+.2} %/hr",
            d.bypass_drain_pct_hr, d.non_bypass_drain_pct_hr, d.delta_drain_pct_hr
        );
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn online_stats_and_o1_memory_hold_over_12h_soak() {
        let cfg = SoakConfig {
            hours: 12.0,
            interval_ms: 5000, // 8,640 samples
            mode: SoakMode::Matrix,
            dry_run: true,
            out_jsonl: None,
            ..SoakConfig::default()
        };
        let report = run_soak(&cfg).expect("12h dry-run soak succeeds");
        assert_eq!(report.accumulator.overall.samples, 8640);
        // All 4 modes sampled in matrix mode
        for b in ActiveBackend::all() {
            assert!(report.accumulator.per_mode[b.idx()].samples > 0);
        }
        // Strictly bounded fixed struct size
        assert!(report.accumulator_bytes < 65_536);

        // Bypass charging must reduce peak skin temp, ADPF throttle, and battery drain
        let delta = report.bypass_delta.expect("bypass delta present");
        assert!(
            delta.delta_peak_skin_c < -0.8,
            "Expected Bypass Charging to run cooler, got delta={}",
            delta.delta_peak_skin_c
        );
        assert!(
            delta.delta_throttle_pct < -5.0,
            "Expected Bypass Charging to significantly cut ADPF throttling, got delta={}",
            delta.delta_throttle_pct
        );
        assert!(
            delta.bypass_drain_pct_hr < 0.2 && delta.non_bypass_drain_pct_hr > 20.0,
            "Unexpected battery drain rates: bypass={}, non_bypass={}",
            delta.bypass_drain_pct_hr,
            delta.non_bypass_drain_pct_hr
        );
        assert!(
            delta.delta_tps > 1.0,
            "Expected Bypass Charging to sustain higher tok/s, got delta={}",
            delta.delta_tps
        );
    }

    #[test]
    fn streams_valid_jsonl_telemetry_file() {
        let tmp = std::env::temp_dir().join("nosih_soak_stream_unit_test.jsonl");
        let _ = std::fs::remove_file(&tmp);
        let cfg = SoakConfig {
            hours: 0.25, // 15 minutes
            interval_ms: 15_000, // 60 samples
            mode: SoakMode::Auto,
            dry_run: true,
            out_jsonl: Some(tmp.clone()),
            ..SoakConfig::default()
        };
        let report = run_soak(&cfg).expect("streaming dry-run succeeds");
        assert_eq!(report.accumulator.overall.samples, 60);
        let content = std::fs::read_to_string(&tmp).expect("jsonl exists");
        let lines: Vec<&str> = content.lines().collect();
        assert_eq!(lines.len(), 60);
        for line in &lines {
            let obj = crate::json::parse(line).expect("every JSONL line parses cleanly");
            assert_eq!(obj.get("soc").and_then(|v| v.as_str()), Some("SM8975"));
        }
        let _ = std::fs::remove_file(&tmp);
    }

    #[test]
    fn jsonl_formatter_produces_valid_json_without_growing_buffer() {
        let mut buf = String::with_capacity(512);
        let sample = TelemetrySample {
            seq: 1,
            timestamp_ms: 1_765_600_000_000,
            elapsed_s: 5.0,
            soc_model: "SM8975".to_string(),
            backend: ActiveBackend::Npu,
            decode_tps: 53.42,
            skin_temp_c: 37.8,
            die_temp_c: 58.2,
            vc_temp_c: 41.0,
            battery_temp_c: 32.1,
            battery_pct: 91.9,
            bypass_charging: true,
            throttle_pct: 0.0,
            adpf_headroom: 0.52,
            soc_power_w: 4.85,
            app_pss_mb: 5420.0,
            safety_cutoff_active: false,
        };
        for _ in 0..1000 {
            format_sample_jsonl(&mut buf, &sample);
        }
        assert!(buf.capacity() <= 1024, "Scratch buffer unexpectedly grew");
        let parsed = crate::json::parse(buf.trim()).expect("valid JSONL line");
        assert_eq!(parsed.get("soc").and_then(|v| v.as_str()), Some("SM8975"));
        assert_eq!(
            parsed.get("bypass_charging").and_then(|v| v.as_bool()),
            Some(true)
        );
    }
}
