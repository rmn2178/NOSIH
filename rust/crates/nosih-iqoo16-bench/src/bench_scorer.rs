//! Fast zero-dependency Rust port of `bench/score.py` and `bench/run.py` scoring & summarization.
//! Supports scoring a single `results.json`, one or more benchmark run directories (with optional
//! `run.json`), and optional blind judge directories (`scores.json` + `key.json`).

use std::collections::BTreeMap;
use std::fmt::Write as FmtWrite;
use std::fs;
use std::path::{Path, PathBuf};

use crate::json::{self, escape_json_str, JsonValue};

#[derive(Debug, Clone)]
pub struct RubricItem {
    pub id: String,
    pub kind: String,
    pub points: f64,
    pub score: Option<f64>,
}

#[derive(Debug, Clone)]
pub struct TimingEntry {
    pub model_ms: f64,
    pub ttfb_ms: f64,
    pub out_ms: f64,
    pub tool_ms: f64,
    pub settle_ms: f64,
    pub read_ms: f64,
}

#[derive(Debug, Clone)]
pub struct TaskResult {
    pub id: String,
    pub category: String,
    pub difficulty: String,
    pub verdict: String,
    pub wall_s: f64,
    pub model_turns: u64,
    pub confirms: u64,
    pub timed_out: bool,
    pub rubric: Vec<RubricItem>,
    pub timings: Vec<TimingEntry>,
}

#[derive(Debug, Clone)]
pub struct RunData {
    pub label: String,
    pub dir_abs: PathBuf,
    pub tasks: BTreeMap<String, TaskResult>,
    pub task_order: Vec<String>,
}

#[derive(Debug, Clone)]
pub struct AvgTurnMs {
    pub model: i64,
    pub ttfb: i64,
    pub first_out: i64,
    pub tool: i64,
    pub settle: i64,
    pub read: i64,
}

#[derive(Debug, Clone)]
pub struct RunSummary {
    pub label: String,
    pub tasks: usize,
    pub verdicts: BTreeMap<String, usize>,
    pub avg_ms_per_turn: AvgTurnMs,
    pub avg_score: f64,
    pub graded_tasks: usize,
    pub avg_wall_s: f64,
    pub avg_model_turns: f64,
}

#[derive(Debug, Clone)]
pub struct ScoreOutput {
    pub summaries: Vec<RunSummary>,
    pub markdown: String,
    pub json: String,
}

/// Exact port of `task_score(r, judged)` from `bench/score.py`.
pub fn task_score(rubric: &[RubricItem], judged: &BTreeMap<String, JsonValue>) -> (f64, usize) {
    let mut earned = 0.0;
    let mut total = 0.0;
    let mut pending = 0usize;

    for it in rubric {
        total += it.points;
        let resolved = match judged.get(&it.id) {
            Some(v) => v.as_f64(),
            None => it.score,
        };
        match resolved {
            None => pending += 1,
            Some(s) => {
                let clamped = s.clamp(0.0, 1.0);
                earned += it.points * clamped;
            }
        }
    }

    let pct = if total > 0.0 {
        100.0 * earned / total
    } else {
        0.0
    };
    (pct, pending)
}

/// Exact port of `summarize(results)` from `bench/run.py`.
pub fn summarize_run(run: &RunData, graded_scores: &[f64]) -> RunSummary {
    let mut verdicts: BTreeMap<String, usize> = BTreeMap::new();
    let mut sum_model = 0.0;
    let mut sum_ttfb = 0.0;
    let mut sum_out = 0.0;
    let mut sum_tool = 0.0;
    let mut sum_settle = 0.0;
    let mut sum_read = 0.0;
    let mut turns: usize = 0;

    let mut sum_wall = 0.0;
    let mut sum_model_turns = 0.0;

    for r in run.tasks.values() {
        *verdicts.entry(r.verdict.clone()).or_insert(0) += 1;
        sum_wall += r.wall_s;
        sum_model_turns += r.model_turns as f64;
        for t in &r.timings {
            turns += 1;
            sum_model += t.model_ms;
            sum_ttfb += t.ttfb_ms;
            sum_out += t.out_ms;
            sum_tool += t.tool_ms;
            sum_settle += t.settle_ms;
            sum_read += t.read_ms;
        }
    }

    let denom = (turns.max(1)) as f64;
    let n_tasks = run.tasks.len();
    let avg_score = if graded_scores.is_empty() {
        0.0
    } else {
        graded_scores.iter().sum::<f64>() / (graded_scores.len() as f64)
    };

    RunSummary {
        label: run.label.clone(),
        tasks: n_tasks,
        verdicts,
        avg_ms_per_turn: AvgTurnMs {
            model: (sum_model / denom).round() as i64,
            ttfb: (sum_ttfb / denom).round() as i64,
            first_out: (sum_out / denom).round() as i64,
            tool: (sum_tool / denom).round() as i64,
            settle: (sum_settle / denom).round() as i64,
            read: (sum_read / denom).round() as i64,
        },
        avg_score,
        graded_tasks: graded_scores.len(),
        avg_wall_s: if n_tasks > 0 {
            sum_wall / (n_tasks as f64)
        } else {
            0.0
        },
        avg_model_turns: if n_tasks > 0 {
            sum_model_turns / (n_tasks as f64)
        } else {
            0.0
        },
    }
}

pub fn load_run(input: &Path) -> Result<RunData, String> {
    let (results_path, run_dir) = if input.is_dir() {
        (input.join("results.json"), input.to_path_buf())
    } else {
        let parent = input
            .parent()
            .map(Path::to_path_buf)
            .unwrap_or_else(|| PathBuf::from("."));
        (input.to_path_buf(), parent)
    };

    if !results_path.is_file() {
        return Err(format!("Benchmark results file not found: {}", results_path.display()));
    }

    let raw = fs::read_to_string(&results_path)
        .map_err(|e| format!("Failed reading {}: {}", results_path.display(), e))?;
    let doc = json::parse(&raw)
        .map_err(|e| format!("Failed parsing {}: {}", results_path.display(), e))?;

    // Optional run.json metadata
    let mut model_label: Option<String> = None;
    let run_json_path = run_dir.join("run.json");
    if run_json_path.is_file() {
        if let Ok(meta_raw) = fs::read_to_string(&run_json_path) {
            if let Ok(meta_val) = json::parse(&meta_raw) {
                if let Some(m) = meta_val.get("model").and_then(JsonValue::as_str) {
                    if !m.trim().is_empty() {
                        model_label = Some(m.to_string());
                    }
                }
            }
        }
    }

    let label = model_label.unwrap_or_else(|| {
        input
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or("run")
            .to_string()
    });

    // Accept {"results": [...]}, raw array [...], or single task object {"id": ...}
    let result_items: Vec<&JsonValue> = if let Some(arr) = doc.get("results").and_then(JsonValue::as_array) {
        arr.iter().collect()
    } else if let Some(arr) = doc.as_array() {
        arr.iter().collect()
    } else if doc.get("id").is_some() {
        vec![&doc]
    } else {
        return Err(format!(
            "Unrecognized results format in {} (expected object with 'results' array or task array)",
            results_path.display()
        ));
    };

    let mut tasks = BTreeMap::new();
    let mut task_order = Vec::new();
    for item in result_items {
        let tr = parse_task_result(item)?;
        task_order.push(tr.id.clone());
        tasks.insert(tr.id.clone(), tr);
    }

    let dir_abs = fs::canonicalize(&run_dir).unwrap_or(run_dir);
    Ok(RunData {
        label,
        dir_abs,
        tasks,
        task_order,
    })
}

fn parse_task_result(v: &JsonValue) -> Result<TaskResult, String> {
    let id = v
        .get("id")
        .and_then(JsonValue::as_str)
        .ok_or_else(|| "Task result missing string 'id'".to_string())?
        .to_string();
    let category = v
        .get("category")
        .and_then(JsonValue::as_str)
        .unwrap_or("uncategorized")
        .to_string();
    let difficulty = v
        .get("difficulty")
        .and_then(JsonValue::as_str)
        .unwrap_or("-")
        .to_string();
    let verdict = v
        .get("verdict")
        .and_then(JsonValue::as_str)
        .unwrap_or("unknown")
        .to_string();
    let wall_s = v.get("wall_s").and_then(JsonValue::as_f64).unwrap_or(0.0);
    let model_turns = v.get("model_turns").and_then(JsonValue::as_u64).unwrap_or(0);
    let confirms = v.get("confirms").and_then(JsonValue::as_u64).unwrap_or(0);
    let timed_out = v.get("timed_out").and_then(JsonValue::as_bool).unwrap_or(false);

    let mut rubric = Vec::new();
    if let Some(arr) = v.get("rubric").and_then(JsonValue::as_array) {
        for r in arr {
            let rid = r
                .get("id")
                .and_then(JsonValue::as_str)
                .unwrap_or("")
                .to_string();
            let kind = r
                .get("kind")
                .and_then(JsonValue::as_str)
                .unwrap_or("auto")
                .to_string();
            let points = r.get("points").and_then(JsonValue::as_f64).unwrap_or(1.0);
            let score = r.get("score").and_then(JsonValue::as_f64);
            rubric.push(RubricItem {
                id: rid,
                kind,
                points,
                score,
            });
        }
    }

    let mut timings = Vec::new();
    if let Some(arr) = v.get("timings").and_then(JsonValue::as_array) {
        for t in arr {
            timings.push(TimingEntry {
                model_ms: t.get("model_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
                ttfb_ms: t.get("ttfb_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
                out_ms: t.get("out_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
                tool_ms: t.get("tool_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
                settle_ms: t.get("settle_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
                read_ms: t.get("read_ms").and_then(JsonValue::as_f64).unwrap_or(0.0),
            });
        }
    }

    Ok(TaskResult {
        id,
        category,
        difficulty,
        verdict,
        wall_s,
        model_turns,
        confirms,
        timed_out,
        rubric,
        timings,
    })
}

fn load_judge_bundle(judge_dir: &Path) -> Result<(JsonValue, JsonValue), String> {
    let scores_path = judge_dir.join("scores.json");
    let key_path = judge_dir.join("key.json");
    let scores_raw = fs::read_to_string(&scores_path)
        .map_err(|e| format!("Failed reading {}: {}", scores_path.display(), e))?;
    let key_raw = fs::read_to_string(&key_path)
        .map_err(|e| format!("Failed reading {}: {}", key_path.display(), e))?;
    let scores = json::parse(&scores_raw)
        .map_err(|e| format!("Failed parsing {}: {}", scores_path.display(), e))?;
    let key = json::parse(&key_raw)
        .map_err(|e| format!("Failed parsing {}: {}", key_path.display(), e))?;
    Ok((scores, key))
}

fn judged_for<'a>(
    tid: &str,
    run_abs: &Path,
    scores: &'a JsonValue,
    key: &JsonValue,
) -> BTreeMap<String, JsonValue> {
    if let Some(tid_map) = key.get(tid).and_then(JsonValue::as_object) {
        for (lab, dir_val) in tid_map {
            if let Some(dir_str) = dir_val.as_str() {
                let candidate = fs::canonicalize(dir_str).unwrap_or_else(|_| PathBuf::from(dir_str));
                if candidate == run_abs {
                    if let Some(obj) = scores
                        .get(tid)
                        .and_then(|t| t.get(lab))
                        .and_then(JsonValue::as_object)
                    {
                        return obj.clone();
                    }
                }
            }
        }
    }
    BTreeMap::new()
}

fn avg(xs: &[f64]) -> f64 {
    if xs.is_empty() {
        0.0
    } else {
        xs.iter().sum::<f64>() / (xs.len() as f64)
    }
}

/// Scores one or more benchmark inputs and generates Markdown + JSON reports.
pub fn score_runs(inputs: &[PathBuf], judge_dir: Option<&Path>) -> Result<ScoreOutput, String> {
    if inputs.is_empty() {
        return Err("At least one --input path is required".to_string());
    }

    let mut runs = Vec::with_capacity(inputs.len());
    for inp in inputs {
        runs.push(load_run(inp)?);
    }

    let (scores_doc, key_doc) = match judge_dir {
        Some(jd) => load_judge_bundle(jd)?,
        None => (JsonValue::Object(BTreeMap::new()), JsonValue::Object(BTreeMap::new())),
    };

    let names: Vec<&str> = runs.iter().map(|r| r.label.as_str()).collect();

    // Collect ordered unique task IDs (graded tasks first, or all tasks if none have rubrics)
    let any_rubrics = runs
        .iter()
        .any(|r| r.tasks.values().any(|t| !t.rubric.is_empty()));

    let mut task_ids: Vec<String> = Vec::new();
    for run in &runs {
        for tid in &run.task_order {
            if let Some(t) = run.tasks.get(tid) {
                if (!any_rubrics || !t.rubric.is_empty()) && !task_ids.contains(tid) {
                    task_ids.push(tid.clone());
                }
            }
        }
    }

    let mut sums: Vec<Vec<f64>> = vec![Vec::new(); runs.len()];
    let mut walls: Vec<Vec<f64>> = vec![Vec::new(); runs.len()];
    let mut turns: Vec<Vec<f64>> = vec![Vec::new(); runs.len()];
    let mut by_cat: BTreeMap<String, Vec<Vec<f64>>> = BTreeMap::new();
    let mut notes: Vec<String> = Vec::new();

    let mut md = String::new();
    let _ = writeln!(md, "# NOSIH Benchmark Score Report\n");
    let _ = writeln!(md, "| Task | Diff. | {} |", names.join(" | "));
    let _ = writeln!(md, "|---|---|{}", "---|".repeat(names.len()));

    for tid in &task_ids {
        let mut cells: Vec<String> = Vec::with_capacity(runs.len());
        let mut diff = String::from("-");
        for (i, run) in runs.iter().enumerate() {
            match run.tasks.get(tid) {
                None => cells.push("—".to_string()),
                Some(r) => {
                    diff = r.difficulty.clone();
                    walls[i].push(r.wall_s);
                    turns[i].push(r.model_turns as f64);

                    if !r.rubric.is_empty() {
                        let j = judged_for(tid, &run.dir_abs, &scores_doc, &key_doc);
                        let (sc, pending) = task_score(&r.rubric, &j);
                        sums[i].push(sc);
                        by_cat
                            .entry(r.category.clone())
                            .or_insert_with(|| vec![Vec::new(); runs.len()])[i]
                            .push(sc);

                        let mut cell = format!("{:.0}", sc);
                        if r.timed_out {
                            cell.push_str(" (timeout)");
                        }
                        if pending > 0 {
                            let _ = write!(cell, " [{} unjudged]", pending);
                        }
                        let _ = write!(cell, " · {:.0}s/{}t", r.wall_s, r.model_turns);
                        cells.push(cell);

                        if let Some(note) = j.get("_note").and_then(JsonValue::as_str) {
                            notes.push(format!("- **{} / {}**: {}", tid, names[i], note));
                        }
                    } else {
                        let score_equiv = match r.verdict.as_str() {
                            "pass" | "pass*" => 100.0,
                            "partial" => 50.0,
                            _ => 0.0,
                        };
                        sums[i].push(score_equiv);
                        by_cat
                            .entry(r.category.clone())
                            .or_insert_with(|| vec![Vec::new(); runs.len()])[i]
                            .push(score_equiv);
                        cells.push(format!(
                            "**{}** · {:.1}s/{}t",
                            r.verdict, r.wall_s, r.model_turns
                        ));
                    }
                }
            }
        }
        let _ = writeln!(md, "| {} | {} | {} |", tid, diff, cells.join(" | "));
    }

    let avg_cells: Vec<String> = sums.iter().map(|s| format!("**{:.1}**", avg(s))).collect();
    let _ = writeln!(md, "| **Average** | | {} |", avg_cells.join(" | "));

    if !by_cat.is_empty() {
        let _ = writeln!(md, "\n| Category | {} |", names.join(" | "));
        let _ = writeln!(md, "|---|{}", "---|".repeat(names.len()));
        for (cat, cols) in &by_cat {
            let row: Vec<String> = cols.iter().map(|c| format!("{:.1}", avg(c))).collect();
            let _ = writeln!(md, "| {} | {} |", cat, row.join(" | "));
        }
    }

    let wall_cells: Vec<String> = walls.iter().map(|w| format!("{:.1}", avg(w))).collect();
    let turn_cells: Vec<String> = turns.iter().map(|t| format!("{:.1}", avg(t))).collect();
    let _ = writeln!(md, "\n| Metric | {} |", names.join(" | "));
    let _ = writeln!(md, "|---|{}", "---|".repeat(names.len()));
    let _ = writeln!(md, "| Avg time per task (s) | {} |", wall_cells.join(" | "));
    let _ = writeln!(md, "| Avg model turns per task | {} |", turn_cells.join(" | "));

    let mut summaries = Vec::with_capacity(runs.len());
    for (i, run) in runs.iter().enumerate() {
        summaries.push(summarize_run(run, &sums[i]));
    }

    let _ = writeln!(md, "\n## Turn Timing & Verdict Summary (`bench/run.py` parity)\n");
    for s in &summaries {
        let v_str: Vec<String> = s
            .verdicts
            .iter()
            .map(|(k, v)| format!("{}: {}", k, v))
            .collect();
        let _ = writeln!(
            md,
            "- **{}** ({} tasks · {}): avg_ms_per_turn -> model {}ms, ttfb {}ms, first_out {}ms, tool {}ms, settle {}ms, read {}ms",
            s.label,
            s.tasks,
            v_str.join(" · "),
            s.avg_ms_per_turn.model,
            s.avg_ms_per_turn.ttfb,
            s.avg_ms_per_turn.first_out,
            s.avg_ms_per_turn.tool,
            s.avg_ms_per_turn.settle,
            s.avg_ms_per_turn.read,
        );
    }

    if !notes.is_empty() {
        let _ = writeln!(md, "\n## Judge notes\n");
        for n in &notes {
            let _ = writeln!(md, "{}", n);
        }
    }

    // Build compact JSON summary
    let mut js = String::from("{\"runs\":[");
    for (i, s) in summaries.iter().enumerate() {
        if i > 0 {
            js.push(',');
        }
        let mut verdicts_js = String::from("{");
        for (vi, (k, v)) in s.verdicts.iter().enumerate() {
            if vi > 0 {
                verdicts_js.push(',');
            }
            let _ = write!(verdicts_js, "{}:{}", escape_json_str(k), v);
        }
        verdicts_js.push('}');
        let _ = write!(
            js,
            "{{\"label\":{},\"tasks\":{},\"graded_tasks\":{},\"avg_score\":{:.2},\
\"avg_wall_s\":{:.2},\"avg_model_turns\":{:.2},\"verdicts\":{},\
\"avg_ms_per_turn\":{{\"model\":{},\"ttfb\":{},\"first_out\":{},\"tool\":{},\"settle\":{},\"read\":{}}}}}",
            escape_json_str(&s.label),
            s.tasks,
            s.graded_tasks,
            s.avg_score,
            s.avg_wall_s,
            s.avg_model_turns,
            verdicts_js,
            s.avg_ms_per_turn.model,
            s.avg_ms_per_turn.ttfb,
            s.avg_ms_per_turn.first_out,
            s.avg_ms_per_turn.tool,
            s.avg_ms_per_turn.settle,
            s.avg_ms_per_turn.read,
        );
    }
    js.push_str("]}");

    Ok(ScoreOutput {
        summaries,
        markdown: md,
        json: js,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn task_score_matches_python_score_py() {
        let rubric = vec![
            RubricItem {
                id: "auto_1".to_string(),
                kind: "reply".to_string(),
                points: 2.0,
                score: Some(1.0),
            },
            RubricItem {
                id: "judge_1".to_string(),
                kind: "judge".to_string(),
                points: 3.0,
                score: None,
            },
        ];
        // Without judge override -> 2/5 = 40.0%, 1 pending
        let empty = BTreeMap::new();
        let (sc, pending) = task_score(&rubric, &empty);
        assert!((sc - 40.0).abs() < 1e-6);
        assert_eq!(pending, 1);

        // With judge override of 0.5 -> (2*1.0 + 3*0.5)/5 = 70.0%, 0 pending
        let mut judged = BTreeMap::new();
        judged.insert("judge_1".to_string(), JsonValue::Number(0.5));
        let (sc2, pending2) = task_score(&rubric, &judged);
        assert!((sc2 - 70.0).abs() < 1e-6);
        assert_eq!(pending2, 0);
    }

    #[test]
    fn scores_temp_results_json_and_computes_turn_timings() {
        let tmp = std::env::temp_dir().join("nosih_bench_scorer_unit_test");
        let _ = fs::remove_dir_all(&tmp);
        fs::create_dir_all(&tmp).unwrap();
        let results = r#"{
            "results": [
                {
                    "id": "fact-everest-k2",
                    "category": "research",
                    "difficulty": "easy",
                    "verdict": "graded",
                    "wall_s": 12.4,
                    "model_turns": 2,
                    "confirms": 0,
                    "rubric": [
                        {"id": "r1", "kind": "reply", "points": 2, "score": 1.0},
                        {"id": "r2", "kind": "trace", "points": 2, "score": 0.5}
                    ],
                    "timings": [
                        {"step": 1, "model_ms": 1200, "ttfb_ms": 200, "out_ms": 150, "tool_ms": 50, "settle_ms": 300, "read_ms": 100},
                        {"step": 2, "model_ms": 800, "ttfb_ms": 100, "out_ms": 90, "tool_ms": 0, "settle_ms": 0, "read_ms": 0}
                    ]
                }
            ]
        }"#;
        fs::write(tmp.join("results.json"), results).unwrap();
        fs::write(tmp.join("run.json"), r#"{"model":"lfm2.5-8b-a1b-iqoo16"}"#).unwrap();

        let out = score_runs(&[tmp.clone()], None).expect("score succeeds");
        assert_eq!(out.summaries.len(), 1);
        let s = &out.summaries[0];
        assert_eq!(s.label, "lfm2.5-8b-a1b-iqoo16");
        assert!((s.avg_score - 75.0).abs() < 1e-6);
        assert_eq!(s.avg_ms_per_turn.model, 1000);
        assert_eq!(s.avg_ms_per_turn.ttfb, 150);
        assert_eq!(s.avg_ms_per_turn.first_out, 120);
        assert_eq!(s.avg_ms_per_turn.tool, 25);
        assert!(out.markdown.contains("fact-everest-k2"));
        let _ = crate::json::parse(&out.json).expect("valid JSON output");

        let _ = fs::remove_dir_all(&tmp);
    }
}
