use std::time::{Instant, SystemTime, UNIX_EPOCH};

/// Monotonic wall-clock timer for benchmarking and telemetry.
#[derive(Debug, Clone, Copy)]
pub struct Timer {
    start: Instant,
}

impl Timer {
    pub fn start() -> Self {
        Self {
            start: Instant::now(),
        }
    }

    pub fn elapsed_ms(&self) -> f64 {
        self.start.elapsed().as_secs_f64() * 1000.0
    }

    pub fn elapsed_us(&self) -> f64 {
        self.start.elapsed().as_secs_f64() * 1_000_000.0
    }

    pub fn elapsed_ns(&self) -> u128 {
        self.start.elapsed().as_nanos()
    }

    pub fn reset(&mut self) {
        self.start = Instant::now();
    }
}

/// Runs `f` and returns `(result, elapsed_ms)`.
pub fn measure_ms<R, F: FnOnce() -> R>(f: F) -> (R, f64) {
    let t = Timer::start();
    let res = f();
    (res, t.elapsed_ms())
}

/// Returns current Unix epoch time in milliseconds.
pub fn now_epoch_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_timer_monotonic() {
        let t = Timer::start();
        let mut acc = 0u64;
        for i in 0..1000 {
            acc = acc.wrapping_add(i);
        }
        assert!(acc > 0);
        assert!(t.elapsed_ns() < 10_000_000_000);
        assert!(now_epoch_ms() > 1_000_000_000_000);
    }
}
