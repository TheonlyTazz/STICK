"""Small regression fixtures for the release verifier (no Gradle required)."""
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

CHECKS = runpy.run_path(str(Path(__file__).with_name("check-starter-exports.py")))


class StarterChecks(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def test_watch_uses_exported_console_mode_and_daemon(self):
        self.assertEqual(["--offline", "-I", "test.gradle"], CHECKS["watch_flags"]([
            "--no-daemon", "--offline", "--console", "rich", "-I", "test.gradle",
            "--console=plain", "--no-continue",
        ]))

    def test_validate_archive_before_extracting(self):
        path = self.root / "STICK-starter.zip"
        unpack = CHECKS["unpack"]
        for unsafe in ("src/mock.jar", "../escaped.txt", "run-preview/options.txt", None):
            with self.subTest(path=unsafe):
                with ZipFile(path, "w") as archive:
                    for file in CHECKS["WRAPPER_FILES"]:
                        info = ZipInfo(f"STICK-starter/{file}")
                        info.create_system = 3
                        info.external_attr = (0o755 if file == "gradlew" else 0o644) << 16
                        archive.writestr(info, "fixture")
                    if unsafe:
                        archive.writestr(f"STICK-starter/{unsafe}", "unsafe")
                if unsafe:
                    with self.assertRaises(ValueError):
                        unpack(path, self.root)
                    self.assertFalse((self.root / "STICK-starter").exists())
                else:
                    self.assertTrue((unpack(path, self.root) / "gradlew").is_file())

    def test_menu_report_must_contain_a_passing_inventory_test(self):
        check_menu = CHECKS["check_menu"]
        (self.root / "build").mkdir()
        report = self.root / "build/tray-gametest.xml"
        for contents, success in (
            ("", False),
            ('<testcase name="sticktray:other"/>', False),
            ('<testcase name="sticktray:inventory"><failure/></testcase>', False),
            ('<testcase name="sticktray:inventory"><skipped/></testcase>', False),
            ('<testcase name="sticktray:inventory"/>', True),
        ):
            with self.subTest(report=contents), patch.dict(check_menu.__globals__, gradle=lambda *args: None):
                report.write_text(f"<testsuite><testsuite>{contents}</testsuite></testsuite>", encoding="utf-8")
                if success:
                    check_menu(self.root, [])
                else:
                    with self.assertRaises(ValueError):
                        check_menu(self.root, [])


if __name__ == "__main__":
    unittest.main()
