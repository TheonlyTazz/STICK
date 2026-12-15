import importlib.util
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

SPEC = importlib.util.spec_from_file_location("idle_compat", Path(__file__).with_name("check-idle-compat.py"))
idle = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(idle)


class IdleCompatibilityChecks(unittest.TestCase):
    def test_requires_expected_preview_hook(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            runtime = root / "candidate.jar"
            runtime.write_bytes(b"fixture")
            build = root / "build.gradle"
            build.write_text("plugins {}", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "compile-time hook"):
                idle.stage_runtime(root, runtime)
            build.write_text("def stickJar = file('libs/stick-0.1.0-alpha.80.jar')", encoding="utf-8")
            idle.stage_runtime(root, runtime)
            self.assertEqual((root / "libs/stick-0.1.0-alpha.80.jar").read_bytes(), runtime.read_bytes())

    def test_checks_integration_tests_and_does_not_allow_shading(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            libs = root / "build/libs"
            libs.mkdir(parents=True)
            test_reports = root / "build/test-results/test"
            test_reports.mkdir(parents=True)
            path = libs / "idlecinematics-neoforge-26.1.2-1.4.0-stick.3.jar"
            with ZipFile(path, "w") as archive:
                archive.writestr("dev/idle/Mod.class", b"fixture")
            self.assertEqual(idle.check_outputs(root, False), path)
            with self.assertRaisesRegex(ValueError, "STICK-specific tests"):
                idle.check_outputs(root, True)
            report = test_reports / "TEST-example.StickOptionsTest.xml"
            report.write_text('<testsuite tests="4" skipped="4" />', encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "successful test run"):
                idle.check_outputs(root, True)
            report.write_text('<testsuite tests="4" skipped="0" failures="0" errors="0" />', encoding="utf-8")
            self.assertEqual(idle.check_outputs(root, True), path)
            with ZipFile(path, "a") as archive:
                archive.writestr("dev/stick/client/StickUi.class", b"unexpected")
            with self.assertRaisesRegex(ValueError, "must not ship"):
                idle.check_outputs(root, True)


if __name__ == "__main__":
    unittest.main()
