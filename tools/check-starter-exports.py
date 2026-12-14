#!/usr/bin/env python3
"""Verify the shipped Gradle projects, outside the STICK source checkout."""
import argparse
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import stat
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
WRAPPER_FILES = {
    "README.md", "build.gradle", "settings.gradle", "gradlew", "gradlew.bat",
    "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def gradle(project, flags, *tasks, capture=False):
    wrapper = project / ("gradlew.bat" if os.name == "nt" else "gradlew")
    return subprocess.run(
        [str(wrapper), *flags, *tasks], cwd=project, check=not capture,
        text=True, stdout=subprocess.PIPE if capture else None,
        stderr=subprocess.STDOUT if capture else None,
    )


def unpack(archive, directory):
    name = archive.stem
    with ZipFile(archive) as zip_file:
        files = set()
        for entry in zip_file.infolist():
            parts = PurePosixPath(entry.filename).parts
            mode = entry.external_attr >> 16
            require(parts and parts[0] == name and ".." not in parts
                    and "\\" not in entry.filename and ":" not in entry.filename
                    and not stat.S_ISLNK(mode),
                    f"Unexpected archive path: {entry.filename}")
            if entry.is_dir():
                continue
            relative = "/".join(parts[1:])
            require(relative and relative not in files, f"Duplicate archive entry: {entry.filename}")
            require(relative in WRAPPER_FILES or parts[1] in {"src", "scss", ".vscode"}
                    or relative in {"TEST-DRIVE.md", "PICKER.md"},
                    f"Unexpected starter file: {relative}")
            require(not relative.endswith(".jar") or relative == "gradle/wrapper/gradle-wrapper.jar",
                    f"The starter must not bundle a mod JAR: {relative}")
            if relative == "gradlew":
                require(mode & stat.S_IXUSR, "Exported gradlew is not executable")
            files.add(relative)
        require(WRAPPER_FILES <= files, f"Incomplete export: {sorted(WRAPPER_FILES - files)}")
        zip_file.extractall(directory)
    project = directory / name
    if os.name != "nt":
        (project / "gradlew").chmod(0o755)
    return project


def form_report(project):
    return json.loads((project / "build/stick-bindings/report.json").read_text(encoding="utf-8"))


def check_client(project, flags):
    gradle(project, flags, "build")
    reports = project / "build/stick-bindings"
    for filename in ("report.json", "picker-report.json", "stick.html-data.json"):
        report = json.loads((reports / filename).read_text(encoding="utf-8"))
        if filename.endswith("report.json"):
            require(report["samples"] and not report["problems"] and not report["truncated"],
                    f"Clean starter report did not verify samples: {filename}")
    template = project / "src/main/resources/assets/stickstarter/stick/main.stick"
    original = template.read_bytes()
    marker = b'handler="apply"'
    require(original.count(marker) == 1, "The client starter must have one Apply action")
    line = original[:original.index(marker)].count(b"\n") + 1
    try:
        template.write_bytes(original.replace(marker, b'handler="aplpy"'))
        (reports / "report.json").unlink()
        failure = gradle(project, flags, "checkStickBindings", capture=True)
        if failure.returncode == 0 or not (reports / "report.json").is_file():
            raise ValueError(f"Expected a fresh binding failure report. Gradle output:\n{failure.stdout}")
        require(any(problem["widgetKey"] == "save" and problem["suggestion"] == "apply"
                    and "aplpy" in problem["message"]
                    and (problem["source"] or {}).get("resourceId") == "stickstarter:main"
                    and problem["source"]["line"] == line
                    for problem in form_report(project)["problems"]),
                f"Expected an Apply binding diagnostic. Gradle output:\n{failure.stdout}")
    finally:
        template.write_bytes(original)
    gradle(project, flags, "checkStickBindings")
    require(not form_report(project)["problems"], "Restored starter still has binding errors")
    print("Verified client starter, editor reports, and typo recovery.", flush=True)


def check_menu(project, flags):
    gradle(project, flags, "build", "runGameTestServer")
    root = ET.parse(project / "build/tray-gametest.xml").getroot()
    cases = root.findall(".//testcase")
    require(any(case.get("name") == "sticktray:inventory" for case in cases)
            and all(len(case) == 0 for case in cases),
            "Expected a passing sticktray:inventory GameTest in the standalone report")
    print("Verified Amethyst Tray standalone build and inventory GameTest.", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("runtime", type=Path, help="Built STICK runtime JAR to install in each starter")
    parser.add_argument("gradle_args", nargs=argparse.REMAINDER, help="Extra flags for every Gradle invocation")
    options = parser.parse_args()
    flags = options.gradle_args
    runtime = options.runtime.resolve()
    require(runtime.is_file() and runtime.suffix == ".jar", "Select an existing STICK runtime JAR")
    with ZipFile(runtime) as jar:
        require("dev/stick/client/StickUi.class" in jar.namelist(), "Not a STICK runtime JAR")

    gradle(ROOT, flags, "starterZip", "menuStarterZip")
    with tempfile.TemporaryDirectory(prefix="stick-starter-check-") as directory:
        for name, check in (("STICK-starter", check_client), ("STICK-menu-starter", check_menu)):
            project = unpack(ROOT / "build/distributions" / f"{name}.zip", Path(directory))
            (project / "libs").mkdir()
            shutil.copyfile(runtime, project / "libs/stick-runtime.jar")
            check(project, flags)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, ET.ParseError, subprocess.SubprocessError) as error:
        raise SystemExit(f"Starter verification failed: {error}") from None
