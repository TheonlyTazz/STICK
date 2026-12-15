#!/usr/bin/env python3
"""Build a read-only IDLE source checkout against a candidate STICK runtime."""
import argparse
import io
import os
import shutil
from pathlib import Path
import subprocess
import tarfile
import tempfile
from xml.etree import ElementTree
from zipfile import ZipFile


def run(command, project):
    subprocess.run(command, cwd=project, check=True)


def snapshot(repo, revision, project):
    # Archive only tracked files at the chosen commit, not local worlds or tokens.
    archive = subprocess.check_output(["git", "archive", "--format=tar", revision], cwd=repo)
    with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
        tar.extractall(project, filter="data")


def stage_runtime(root, runtime):
    expected = "libs/stick-0.1.0-alpha.80.jar"
    script = (root / "build.gradle").read_text(encoding="utf-8")
    if f"file('{expected}')" not in script:
        raise ValueError(f"Expected the IDLE preview with the {expected} compile-time hook.")
    copy = root / expected
    copy.parent.mkdir(parents=True, exist_ok=True)
    copy.write_bytes(runtime.read_bytes())


def check_outputs(project, with_stick):
    outputs = list((project / "build/libs").glob("idlecinematics-neoforge-26.1.2-*.jar"))
    jars = [jar for jar in outputs if not jar.name.endswith(("-sources.jar", "-javadoc.jar"))]
    if len(jars) != 1:
        raise ValueError(f"Expected exactly one IDLE 26.1.2 runtime; found {jars}.")
    with ZipFile(jars[0]) as jar:
        if any(name.startswith("dev/stick/") or name.endswith(".jar") for name in jar.namelist()):
            raise ValueError("IDLE must not ship the STICK runtime or another nested JAR.")
    reports = project / "build/test-results/test"
    integration = list(reports.glob("TEST-*StickOptionsTest.xml"))
    if bool(integration) != with_stick:
        raise ValueError("IDLE's STICK-specific tests did not match the requested build mode.")
    for report in integration:
        result = ElementTree.parse(report).getroot().attrib
        if int(result.get("tests", "0")) <= int(result.get("skipped", "0")) or any(
                int(result.get(field, "0")) for field in ("failures", "errors")):
            raise ValueError("IDLE's STICK-specific tests did not record a successful test run.")
    return jars[0]


def verify(repo, revision, runtime, gradle, offline, retain):
    with ZipFile(runtime) as jar:
        if "dev/stick/client/StickUi.class" not in jar.namelist():
            raise ValueError("Supply the packaged STICK runtime JAR, not the starter or source ZIP.")
    commit = subprocess.check_output(
        ["git", "rev-parse", "--verify", "--end-of-options", revision + "^{commit}"],
        cwd=repo, text=True,
    ).strip()
    print(f"Testing IDLE {commit} with {runtime.name}", flush=True)
    for mode in ("vanilla", "stick"):
        project = Path(tempfile.mkdtemp(prefix=f"idle-{mode}-", dir=retain))
        try:
            snapshot(repo, commit, project)
            if mode == "stick":
                stage_runtime(project, runtime)
            wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
            # IDLE's authored-asset test loads src/main/resources relative to the project,
            # while NeoForge can give game tests a separate working directory.
            init = project / "stick-idle-test-directory.init.gradle"
            init.write_text(
                "gradle.projectsEvaluated { allprojects { "
                "tasks.named('test', Test) { workingDir = project.projectDir } } }\n",
                encoding="utf-8",
            )
            cmd = [gradle or str(project / wrapper), "--no-daemon", "-I", str(init)]
            if offline:
                cmd.append("--offline")
            run([*cmd, "build"], project)
            jar = check_outputs(project, mode == "stick")
            print(f"[{mode}] {jar.name}: build and tests passed", flush=True)
            if retain is not None:
                print(f"[{mode}] disposable project: {project}", flush=True)
        finally:
            if retain is None:
                shutil.rmtree(project)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("idle_checkout", type=Path)
    parser.add_argument("stick_jar", type=Path)
    parser.add_argument("--revision", default="HEAD")
    parser.add_argument("--gradle", type=Path, help="Local Gradle executable; otherwise use the archived wrapper.")
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--retain", type=Path, help="Existing local directory for the two disposable source/build trees.")
    args = parser.parse_args()
    verify(args.idle_checkout.resolve(), args.revision, args.stick_jar.resolve(),
           str(args.gradle.resolve()) if args.gradle else None, args.offline,
           args.retain.resolve() if args.retain else None)


if __name__ == "__main__":
    main()
