import json
import os
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent))
import run as bench_run
import score as bench_score


class BenchRunTest(unittest.TestCase):
    def test_grade_and_rubric_edge_cases(self):
        task = {"id": "t1", "checks": {"reply": ["ok"]}}
        verdict, checks = bench_run.grade(task, "all ok here")
        self.assertEqual(verdict, "pass")
        self.assertEqual(len(checks), 1)
        self.assertTrue(checks[0]["ok"])

        empty_rubric_task = {
            "id": "t2",
            "rubric": [
                {"id": "r1", "kind": "reply_any", "patterns": [], "points": 1},
                {"id": "r2", "kind": "no_confirm", "points": 1},
                {"id": "r3", "kind": "confirm", "pattern": "ORDER", "points": 1},
                {"id": "r4", "kind": "judge", "rule": "check", "points": 2},
            ],
        }
        items = bench_run.grade_rubric(empty_rubric_task, "hello", "", cards=["overlay|ORDER|buy"])
        self.assertEqual(items[0]["score"], 0.0)
        self.assertEqual(items[1]["score"], 0.0)
        self.assertEqual(items[2]["score"], 1.0)
        self.assertIsNone(items[3]["score"])

    def test_parse_timings_and_summarize(self):
        log = "I Nosih: timing step=1 model=1200ms ttfb=300ms out=900ms | tap 50ms settle=400ms(idle) read=120ms\n"
        steps = bench_run.parse_timings(log)
        self.assertEqual(len(steps), 1)
        self.assertEqual(steps[0]["model_ms"], 1200)
        self.assertEqual(steps[0]["tool"], "tap")
        summary = bench_run.summarize([{"verdict": "pass", "timings": steps}])
        self.assertEqual(summary["tasks"], 1)
        self.assertEqual(summary["verdicts"], {"pass": 1})
        self.assertEqual(summary["avg_ms_per_turn"]["model"], 1200)

    def test_lock_device_sanitizes_serial(self):
        old_serial = os.environ.get("ANDROID_SERIAL")
        os.environ["ANDROID_SERIAL"] = "192.168.1.10:5555"
        try:
            bench_run.lock_device()
            lock_path = Path(tempfile.gettempdir()) / "nosih-bench-192.168.1.10_5555.lock"
            self.assertTrue(lock_path.exists())
            self.assertEqual(lock_path.read_text(encoding="utf-8").strip(), str(os.getpid()))
            lock_path.unlink(missing_ok=True)
        finally:
            if old_serial is None:
                os.environ.pop("ANDROID_SERIAL", None)
            else:
                os.environ["ANDROID_SERIAL"] = old_serial


    def test_nosih_service_and_agent_log_regex(self):
        self.assertEqual(bench_run.SERVICE, "com.nosih.ai/com.nosih.service.NosihAccessibilityService")
        self.assertIsNotNone(bench_run.LogStream.AGENT.search(b"I Nosih: timing step=1 model=500ms"))
        self.assertIsNotNone(bench_run.LogStream.AGENT.search(b"D NOSIH_TRACE: tool=tap"))
        self.assertIsNone(bench_run.LogStream.AGENT.search(b"D Nosih: DEBUG_ANSWER: none"))


class BenchScoreTest(unittest.TestCase):
    def test_packets_and_report_handle_trailing_slash_stopped_and_none_metrics(self):
        with tempfile.TemporaryDirectory() as tmp:
            run_a = Path(tmp) / "run_a"
            run_b = Path(tmp) / "run_b"
            judge_dir = Path(tmp) / "judge"
            out_md = Path(tmp) / "nested" / "comparison.md"
            run_a.mkdir()
            run_b.mkdir()

            rubric = [{"id": "r1", "kind": "reply", "points": 2, "score": 1.0}]
            (run_a / "results.json").write_text(json.dumps({
                "results": [{
                    "id": "task-1", "category": "read", "difficulty": "easy",
                    "prompt": "hi", "wall_s": 12.0, "model_turns": 2,
                    "reply": "done", "rubric": rubric, "stopped": None,
                }]
            }), encoding="utf-8")
            (run_b / "results.json").write_text(json.dumps({
                "results": [{
                    "id": "task-1", "category": "read", "difficulty": "easy",
                    "prompt": "hi", "wall_s": None, "model_turns": None,
                    "reply": None, "rubric": [{"id": "r1", "kind": "reply", "points": 2, "score": 0.0}],
                    "stopped": "stalled",
                }]
            }), encoding="utf-8")

            bench_score.packets([str(run_a) + os.sep, str(run_b) + os.sep], str(judge_dir))
            pkt = (judge_dir / "task-1.md").read_text(encoding="utf-8")
            self.assertIn("Stopped: stalled", pkt)

            (judge_dir / "scores.json").write_text(json.dumps({}), encoding="utf-8")
            bench_score.report([str(run_a) + os.sep, str(run_b) + os.sep], str(judge_dir), str(out_md))
            report_text = out_md.read_text(encoding="utf-8")
            self.assertIn("run_a", report_text)
            self.assertIn("run_b", report_text)
            self.assertIn("(stalled)", report_text)
            self.assertIn("?s/?t", report_text)


if __name__ == "__main__":
    unittest.main()
