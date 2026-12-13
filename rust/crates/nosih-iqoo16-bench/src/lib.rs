//! `nosih-iqoo16-bench`: Zero-external-crate, `std`-only Rust 2021 toolkit for:
//! - High-speed heterogeneous compute verification (`verify`)
//! - O(1)-memory multi-hour continuous soak testing & iQOO 16 (`SM8975`) physics simulation (`soak`)
//! - Fast OpenPhoneUse / NOSIH benchmark grading & timing summarization (`bench_scorer`)
//! - ADB telemetry bridge (`adb`) and RFC-8259 JSON parser/serializer (`json`)

pub mod adb;
pub mod bench_scorer;
pub mod json;
pub mod soak;
pub mod verify;
