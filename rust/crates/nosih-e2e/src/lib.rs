pub mod kg_bench;
pub mod parity_wiring;
pub mod schema;
pub mod sqlite_ffi;

use std::path::Path;

use nosih_common::json::JsonValue;
use nosih_common::timing::Timer;

use crate::kg_bench::{test_kg_encrypted_storage_and_hybrid_benchmark, KgBenchmarkResult};
use crate::parity_wiring::{
    test_cmake_and_deep_runtime_wiring, test_jni_symbol_parity, CmakeWiringResult, JniParityResult,
};
use crate::schema::test_sqlite_schema_and_migrations;

#[derive(Debug, Clone)]
pub struct E2eReport {
    pub repo: String,
    pub passed: bool,
    pub elapsed_ms: f64,
    pub sqlite_tables: usize,
    pub kg_bench: KgBenchmarkResult,
    pub jni: JniParityResult,
    pub wiring: CmakeWiringResult,
}

impl E2eReport {
    pub fn to_json(&self) -> JsonValue {
        let mut root = JsonValue::object();
        root.insert("repo".to_string(), JsonValue::from_str_val(&self.repo));
        root.insert("passed".to_string(), JsonValue::Bool(self.passed));
        root.insert(
            "elapsed_ms".to_string(),
            JsonValue::Number((self.elapsed_ms * 1000.0).round() / 1000.0),
        );
        root.insert(
            "sqlite_tables".to_string(),
            JsonValue::from_usize(self.sqlite_tables),
        );

        let mut kg = JsonValue::object();
        kg.insert(
            "removed_memories".to_string(),
            JsonValue::from_usize(self.kg_bench.removed_memories),
        );
        kg.insert(
            "clean_memories".to_string(),
            JsonValue::from_usize(self.kg_bench.clean_memories),
        );
        kg.insert(
            "iterations".to_string(),
            JsonValue::from_usize(self.kg_bench.iterations),
        );
        kg.insert(
            "total_queries".to_string(),
            JsonValue::from_usize(self.kg_bench.total_queries),
        );
        kg.insert(
            "recall_at_1".to_string(),
            JsonValue::Number(self.kg_bench.recall_at_1),
        );
        kg.insert(
            "recall_at_5".to_string(),
            JsonValue::Number(self.kg_bench.recall_at_5),
        );
        kg.insert("mrr".to_string(), JsonValue::Number(self.kg_bench.mrr));
        kg.insert(
            "bench_elapsed_ms".to_string(),
            JsonValue::Number((self.kg_bench.bench_elapsed_ms * 1000.0).round() / 1000.0),
        );
        kg.insert(
            "avg_us_per_query".to_string(),
            JsonValue::Number((self.kg_bench.avg_us_per_query * 100.0).round() / 100.0),
        );
        kg.insert(
            "queries_per_sec".to_string(),
            JsonValue::Number((self.kg_bench.queries_per_sec * 10.0).round() / 10.0),
        );
        root.insert("kg_benchmark".to_string(), JsonValue::Object(kg));

        let mut jni = JsonValue::object();
        jni.insert(
            "java_methods".to_string(),
            JsonValue::from_usize(self.jni.java_count),
        );
        jni.insert(
            "cpp_exports".to_string(),
            JsonValue::from_usize(self.jni.cpp_count),
        );
        root.insert("jni_parity".to_string(), JsonValue::Object(jni));

        let mut wiring = JsonValue::object();
        wiring.insert(
            "cmake_cpp_sources".to_string(),
            JsonValue::from_usize(self.wiring.cpp_source_count),
        );
        wiring.insert(
            "runtime_hooks".to_string(),
            JsonValue::from_usize(self.wiring.hook_checks_count),
        );
        root.insert("cmake_and_wiring".to_string(), JsonValue::Object(wiring));

        JsonValue::Object(root)
    }
}

/// Runs the complete NOSIH E2E verification & benchmark suite.
pub fn run_e2e(repo_root: &Path, iterations: usize) -> Result<E2eReport, String> {
    let timer = Timer::start();
    let schema_res = test_sqlite_schema_and_migrations(repo_root)?;
    let kg_res = test_kg_encrypted_storage_and_hybrid_benchmark(&schema_res.conn_fresh, iterations)?;
    let jni_res = test_jni_symbol_parity(repo_root)?;
    let wiring_res = test_cmake_and_deep_runtime_wiring(repo_root)?;
    let elapsed_ms = timer.elapsed_ms();

    Ok(E2eReport {
        repo: repo_root.to_string_lossy().into_owned(),
        passed: true,
        elapsed_ms,
        sqlite_tables: schema_res.total_tables,
        kg_bench: kg_res,
        jni: jni_res,
        wiring: wiring_res,
    })
}
