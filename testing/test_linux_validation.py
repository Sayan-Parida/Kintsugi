"""Supervisor contract tests with explicitly synthetic subprocess reports, not lab evidence."""
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import types
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("qualification_driver", Path(__file__).with_name("linux_validation.py"))
driver = importlib.util.module_from_spec(spec)
spec.loader.exec_module(driver)

class SupervisorTests(unittest.TestCase):
    def test_unsupported_shield_precedes_identity_and_collection(self):
        with patch.object(driver, "identity") as identity, patch.object(driver, "run_hook") as hook:
            with self.assertRaisesRegex(RuntimeError, "Unsupported shield"):
                driver.assessment(None, None, "A", "consistent", None, "UNKNOWN", shield="unreviewed")
            identity.assert_not_called()
            hook.assert_not_called()

    def test_unsupported_case_precedes_identity_and_collection(self):
        with patch.object(driver, "identity") as identity, patch.object(driver, "run_hook") as hook:
            with self.assertRaisesRegex(RuntimeError, "Unsupported evidence case"):
                driver.assessment(None, None, "A", "arbitrary", None, "UNKNOWN")
            identity.assert_not_called()
            hook.assert_not_called()

    def execute(self, shield, label, case, report, exit_code):
        captured = []
        class Process:
            returncode = None
            def __init__(self, command, **kwargs):
                captured.append(command)
                kwargs["stderr"].write(b"assessment_finished=test\n")
                kwargs["stderr"].flush()
            def poll(self):
                return self.returncode
            def communicate(self, **kwargs):
                self.returncode = exit_code
                return json.dumps(report).encode(), None
            def kill(self):
                raise AssertionError("Completed test process must not be killed")
        fixture = types.SimpleNamespace(pid=123, stdin=types.SimpleNamespace(fileno=lambda: 91), stdout=io.BytesIO())
        args = types.SimpleNamespace(java="/reviewed/java", cli="/reviewed/cli.jar", digest="a" * 64, provider="/reviewed/provider")
        with tempfile.TemporaryDirectory() as tmp, \
             patch.object(driver, "identity", return_value=("synthetic",)), \
             patch.object(driver, "run_hook") as hooks, \
             patch.object(driver.subprocess, "Popen", side_effect=Process):
            driver.assessment(args, fixture, label, case, Path(tmp), report["coverage"], shield=shield)
            return captured[0], hooks.call_count

    @staticmethod
    def report(coverage, behaviour, startup, reasons=None):
        return dict(coverage=coverage, hostVerification="VERIFIED", closingHostVerification="VERIFIED",
                    behaviour=behaviour, startup=startup, reasons=reasons or [])

    def test_sql_positive_contract_preserved(self):
        cmd, hooks = self.execute("java-sql-inj", "A", "consistent",
            self.report("COVERAGE_GAP", "BASELINE_OBSERVED", "OPTION_ABSENT"), 1)
        self.assertIn("--shield=java-sql-inj", cmd)
        self.assertEqual(hooks, 2)

    def test_base64_positive_contract_preserved(self):
        cmd, hooks = self.execute("java-base64", "B", "consistent",
            self.report("BEHAVIOR_CORROBORATED", "GUARD_OBSERVED", "EXPECTED_OPTION"), 0)
        self.assertIn("--shield=java-base64", cmd)
        self.assertIn("--digest=" + "a" * 64, cmd)
        self.assertEqual(hooks, 2)

    def test_conflict_requires_explicit_reason_and_unknown_exit(self):
        cmd, hooks = self.execute("java-base64", "conflict", "conflicting-intent",
            self.report("UNKNOWN", "INCONCLUSIVE", "OPTION_ABSENT", ["host_shield_conflict"]), 3)
        self.assertIn("--fixture-pipes", cmd)
        self.assertEqual(hooks, 2)

    def test_conflict_rejects_missing_conflict_reason(self):
        with self.assertRaisesRegex(RuntimeError, "Expected independently"):
            self.execute("java-base64", "conflict", "conflicting-intent",
                self.report("UNKNOWN", "INCONCLUSIVE", "OPTION_ABSENT", ["behavior_evidence_missing"]), 3)

    def test_conflict_rejects_unverified_host(self):
        report = self.report("UNKNOWN", "INCONCLUSIVE", "OPTION_ABSENT", ["host_shield_conflict"])
        report["closingHostVerification"] = "UNKNOWN"
        with self.assertRaisesRegex(RuntimeError, "genuine verified"):
            self.execute("java-base64", "conflict", "conflicting-intent", report, 3)

    def test_conflict_rejects_success_exit(self):
        with self.assertRaisesRegex(RuntimeError, "must remain UNKNOWN"):
            self.execute("java-base64", "conflict", "conflicting-intent",
                self.report("UNKNOWN", "INCONCLUSIVE", "OPTION_ABSENT", ["host_shield_conflict"]), 0)

if __name__ == "__main__":
    unittest.main()
