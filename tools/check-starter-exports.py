#!/usr/bin/env python3
"""Verify the shipped Gradle projects, outside the STICK source checkout."""
import argparse
import hashlib
import json
import os
from queue import Empty, Queue
import re
from pathlib import Path, PurePosixPath
import shutil
import stat
import subprocess
import tempfile
from threading import Thread
from time import monotonic
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
WRAPPER_FILES = {
    "README.md", "build.gradle", "settings.gradle", "stick-lint.gradle", "gradlew", "gradlew.bat",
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


def check_pinned_kit(archive, directory, runtime, flags):
    top = "STICK-starter-kit"
    projects = {"STICK-starter": "checkStickBindings", "STICK-menu-starter": "checkStickMenuBindings"}
    library_files = {"libs/stick-runtime.jar", "libs/stick-runtime.sha256"}
    runtime_hash = hashlib.sha256(runtime.read_bytes()).hexdigest()
    with ZipFile(archive) as kit:
        files = set()
        for entry in kit.infolist():
            parts = PurePosixPath(entry.filename).parts
            mode = entry.external_attr >> 16
            require(parts and parts[0] == top and ".." not in parts
                    and "\\" not in entry.filename and ":" not in entry.filename
                    and not stat.S_ISLNK(mode), f"Unexpected kit path: {entry.filename}")
            if entry.is_dir():
                continue
            require(entry.filename not in files, f"Duplicate kit path: {entry.filename}")
            files.add(entry.filename)
            if parts[1:] == ("START-HERE.md",):
                continue
            require(len(parts) >= 3 and parts[1] in projects, f"Unexpected kit project: {entry.filename}")
            relative = "/".join(parts[2:])
            require(relative in WRAPPER_FILES | library_files | {"TEST-DRIVE.md", "PICKER.md"}
                    or (parts[2] in {"src", "scss", ".vscode"} and not relative.endswith(".jar")),
                    f"Unexpected kit entry: {entry.filename}")
            if relative == "gradlew":
                require(mode & stat.S_IXUSR, "Kit gradlew lost its executable bit")
        for project in projects:
            prefix = f"{top}/{project}/"
            require(all(prefix + name in files for name in WRAPPER_FILES | library_files),
                    f"Incomplete kit project: {project}")
            require(kit.read(prefix + "libs/stick-runtime.sha256").decode("ascii").strip() == runtime_hash
                    and hashlib.sha256(kit.read(prefix + "libs/stick-runtime.jar")).hexdigest() == runtime_hash,
                    f"Packed runtime or pin does not match the built artifact: {project}")
        require(f"{top}/START-HERE.md" in files, "Missing kit quick start")
        kit.extractall(directory)

    for name, binding in projects.items():
        project = directory / top / name
        if os.name != "nt":
            (project / "gradlew").chmod(0o755)
        jar = project / "libs/stick-runtime.jar"
        original = jar.read_bytes()
        # A ZIP that still has StickUi.class, but is no longer the pinned artifact.
        jar.write_bytes(original + b"mismatch")
        result = gradle(project, flags, "checkStickAuthoring", capture=True)
        require(result.returncode != 0 and "STICK runtime does not match this starter kit" in result.stdout
                and "> Task :lintStickSource" not in result.stdout,
                "A modified runtime must fail before source checking:\n" + result.stdout)
        jar.write_bytes(original)
        check_authoring(project, flags, binding, ["menu-report.json"] if name == "STICK-menu-starter" else ["report.json"])
        print(f"Verified the pinned runtime and mismatch recovery in {project.name}.", flush=True)


def form_report(project):
    return json.loads((project / "build/stick-bindings/report.json").read_text(encoding="utf-8"))


def check_authoring(project, flags, bindings, reports):
    result = gradle(project, flags, "checkStickAuthoring", capture=True)
    require(result.returncode == 0
            and "> Task :lintStickSource" in result.stdout
            and f"> Task :{bindings}" in result.stdout
            and all((project / "build/stick-bindings" / name).is_file() for name in reports),
            f"Authoring preflight must lint source and produce binding reports:\n{result.stdout}")
    require(not (project / "build/classes/java/main").exists()
            and not (project / "build/moddev/artifacts").exists()
            and not re.search(r"^> Task :(?:compileJava|createMinecraftArtifacts|runClient)\b", result.stdout, re.M),
            f"Authoring preflight must not compile or provision Minecraft:\n{result.stdout}")
    print(f"Verified {project.name} authoring preflight before game setup.", flush=True)


def check_translation_audit(project, flags):
    assets = project / "src/main/resources/assets/stickauditfixture"
    source = assets / "stick/main.stick"
    source.parent.mkdir(parents=True)
    source.write_text(
        '<panel>\n<text text-key="fixture.present">Present</text>\n'
        '<text text-key="fixture.english">English</text>\n'
        '<text text-key="fixture.missing">Missing</text>\n'
        '<text text-key="{{ chosen }}">Dynamic</text></panel>\n',
        encoding="utf-8",
    )
    lang = assets / "lang"
    lang.mkdir()
    german = lang / "de_de.json"
    german.write_text('{"fixture.present":"Testübersetzung"}', encoding="utf-8")
    (lang / "en_us.json").write_text('{"fixture.english":"English"}', encoding="utf-8")
    report_file = project / "build/stick-lint/translations.json"

    def run(*extra):
        result = gradle(project, flags, "auditStickTranslations", *extra, capture=True)
        require(not (project / "build/moddev/artifacts").exists()
                and not (project / "build/classes/java/main").exists()
                and not re.search(r"^> Task :(?:compileJava|createMinecraftArtifacts|runClient)\b", result.stdout, re.M),
                "Translation audit unexpectedly set up Minecraft:\n" + result.stdout)
        return result

    try:
        result = run("-PstickLocale=de_de")
        require(result.returncode == 0 and report_file.is_file(),
                "Expected German translation coverage report:\n" + result.stdout)
        raw = report_file.read_text(encoding="utf-8")
        report = json.loads(raw)
        statuses = {ref["key"]: (ref["status"], ref["line"])
                    for ref in report["references"] if ref["resourceId"] == "stickauditfixture:main"}
        require(report["locale"] == "de_de" and statuses == {
            "fixture.present": ("present", 2), "fixture.english": ("english_fallback", 3),
            "fixture.missing": ("not_found", 4), None: ("dynamic", 5),
        } and any(ref["key"] == "stick.demo.alias.title" and ref["status"] == "present"
                  for ref in report["references"]) and "Testübersetzung" not in raw,
            "Expected source lines and both local and packaged catalogs, without exposing text")

        german.write_text('{"fixture.present":1}', encoding="utf-8")
        broken = run("-PstickLocale=de_de")
        require(broken.returncode != 0 and "de_de.json" in broken.stdout
                and not report_file.exists(), "A malformed catalog must fail without a stale report")
        default = run()
        require(default.returncode == 0 and json.loads(report_file.read_text(encoding="utf-8"))["locale"] == "en_us",
                "Default audit must ignore an unrelated locale and select English")

        german.write_text('{"fixture.missing":"Neu"}', encoding="utf-8")
        repaired = run("-PstickLocale=de_de")
        require(repaired.returncode == 0 and any(ref["key"] == "fixture.missing" and ref["status"] == "present"
                       for ref in json.loads(report_file.read_text(encoding="utf-8"))["references"]),
                "A corrected locale should refresh the report after a failed invocation")
    finally:
        shutil.rmtree(assets)
    print(f"Verified translation coverage, failure, and repair in {project.name} without game setup.", flush=True)


def check_layout_catalog(project, flags):
    assets = project / "src/main/resources/assets/sticklayoutfixture"
    source = assets / "stick/custom.stick"
    source.parent.mkdir(parents=True)
    report = project / "build/stick-lint/contracts.json"
    valid = ("{# shared shell #}\n"
             "{% extends 'stick:demo/workbench' %}\n"
             "{% block contents %}<text>local content</text>{% endblock %}\n")

    def run():
        result = gradle(project, flags, "exportStickContracts", capture=True)
        require(not (project / "build/moddev/artifacts").exists()
                and not (project / "build/classes/java/main").exists()
                and not re.search(r"^> Task :(?:compileJava|createMinecraftArtifacts|runClient)\b", result.stdout, re.M),
                "Contract export unexpectedly set up Minecraft:\n" + result.stdout)
        return result

    try:
        source.write_text(valid, encoding="utf-8")
        first = run()
        require(first.returncode == 0 and report.is_file(), first.stdout)
        raw = report.read_text(encoding="utf-8")
        data = json.loads(raw)
        layouts = {layout["resourceId"]: layout for layout in data["layouts"]}
        custom = layouts["sticklayoutfixture:custom"]
        require(data["formatVersion"] == 1 and not data["problems"]
                and custom["parent"] == {"target": "stick:demo/workbench", "line": 2, "column": 1}
                and custom["blocks"] == [{"name": "contents", "line": 3, "column": 1}]
                and "contents" in {block["name"] for block in layouts[custom["parent"]["target"]]["blocks"]}
                and "local content" not in raw, "Catalog did not link local and packaged layout declarations")
        source.write_text(valid.replace("demo/workbench", "demo/missing"), encoding="utf-8")
        broken = run()
        require(broken.returncode != 0 and "Missing STICK template stick:demo/missing" in broken.stdout
                and not report.exists(), "A broken parent must fail without leaving a stale report:\n" + broken.stdout)
        source.write_text(valid, encoding="utf-8")
        repaired = run()
        require(repaired.returncode == 0 and report.read_text(encoding="utf-8") == raw,
                "Fixing the parent should regenerate the same report:\n" + repaired.stdout)
    finally:
        shutil.rmtree(assets)
    print(f"Verified layout navigation, broken parent, and repair in {project.name} without game setup.", flush=True)


def check_submit_target(project, flags):
    template = project / "src/main/resources/assets/stickstarter/stick/main.stick"
    original = template.read_bytes()
    marker = b'submit="save"'
    require(original.count(marker) == 1, "Expected one keyboard shortcut in the client starter")
    # The field component spans two lines; the editor points to the opening tag.
    field_start = original.rfind(b"<stick:field", 0, original.index(marker))
    require(field_start >= 0, "Expected the shortcut on a field component")
    field_line = original[:field_start].count(b"\n") + 1
    report_file = project / "build/stick-bindings/report.json"
    try:
        # Apply is the Java action name, not the target's widget key.
        template.write_bytes(original.replace(marker, b'submit="apply"'))
        report_file.unlink(missing_ok=True)
        failure = gradle(project, flags, "checkStickAuthoring", capture=True)
        require(failure.returncode != 0 and report_file.is_file(),
                "Expected a fresh shortcut error report:\n" + failure.stdout)
        issues = form_report(project)["problems"]
        require(len(issues) == 6 and all(item["attribute"] == "submit"
                    and item["source"]["resourceId"] == "stickstarter:main"
                    and item["source"]["line"] == field_line
                    and item["definition"]["resourceId"] == "stick:widgets/stone-field"
                    and item["widgetKey"] is None
                    and "not its Java action name" in item["message"] for item in issues)
                and f"STICK {template.absolute()}:{field_line}:" in failure.stdout,
                "Expected six sample-specific, source-linked shortcut diagnostics:\n" + failure.stdout)
    finally:
        template.write_bytes(original)
    gradle(project, flags, "checkStickAuthoring")
    require(not form_report(project)["problems"], "Shortcut errors remain after restoring the widget key")
    require(not (project / "build/classes/java/main").exists()
            and not (project / "build/moddev/artifacts").exists(),
            "Shortcut check unexpectedly provisioned Minecraft")
    print("Verified exported client shortcut failure and repair before game setup.", flush=True)


def check_client(project, flags):
    gradle(project, flags, "build")
    reports = project / "build/stick-bindings"
    for filename in ("report.json", "picker-report.json", "stick.html-data.json"):
        report = json.loads((reports / filename).read_text(encoding="utf-8"))
        if filename.endswith("report.json"):
            require(report["samples"] and not report["problems"] and not report["truncated"],
                    f"Clean starter report did not verify samples: {filename}")
    editor = json.loads((reports / "stick.html-data.json").read_text(encoding="utf-8"))
    tags = {tag["name"]: {attr["name"]: attr for attr in tag["attributes"]} for tag in editor["tags"]}
    action = tags["stick:action"]
    field = tags["stick:field"]
    require(action["caption"]["description"] == "Required component input."
            and action["primary"]["description"] == "Optional component input."
            and "values" not in action["primary"]
            and "apply" in {value["name"] for value in action["handler"]["values"]}
            and field["placeholder"]["description"] == "Optional component input.",
            "Editor hints must reflect declared props and keep Java-backed values")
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
    # A branch with a different signature must fail source lint before Minecraft launches.
    chooser = b'<stick:action key="open-picker"'
    require(original.count(chooser) == 1, "The client starter must have one Choose light action")
    source_line = original[:original.index(chooser)].count(b"\n") + 1
    try:
        edited = b"""<stick:component :is="preview ? 'action' : 'field'" key="open-picker" """
        template.write_bytes(original.replace(chooser, edited))
        failure = gradle(project, flags, "lintStickSource", capture=True)
        require(failure.returncode != 0 and
                f"STICK {template.absolute()}:{source_line}:" in failure.stdout and
                "Fragment stick:widgets/stone-field is missing input 'model'" in failure.stdout,
                f"Expected a source-linked conditional prop failure. Gradle output:\n{failure.stdout}")
    finally:
        template.write_bytes(original)
    gradle(project, flags, "lintStickSource")
    picker = template.parent / "picker/main.stick"
    picker_original = picker.read_bytes()
    literal_map = b"with {item: item, selected: selected.id} only"
    require(picker_original.count(literal_map) == 1, "The picker must have one choice include")
    picker_line = picker_original[:picker_original.index(literal_map)].count(b"\n") + 1
    try:
        picker.write_bytes(picker_original.replace(literal_map,
            b"with modal ? {item: item, selected: selected.id} : {item: item} only"))
        failure = gradle(project, flags, "lintStickSource", capture=True)
        require(failure.returncode != 0 and
                f"STICK {picker.absolute()}:{picker_line}:" in failure.stdout and
                "Fragment stickstarter:picker/choice is missing input 'selected'" in failure.stdout,
                f"Expected a source-linked conditional include failure. Gradle output:\n{failure.stdout}")
    finally:
        picker.write_bytes(picker_original)
    gradle(project, flags, "lintStickSource")
    print("Verified client starter, editor reports, action typo and conditional component/partial recovery.", flush=True)


def watch_flags(flags):
    # The exported task supplies its own console mode and Gradle watch needs a daemon.
    source = iter(flags)
    result = []
    for arg in source:
        if arg == "--console":
            next(source, None)
        elif arg not in {"--no-daemon", "--no-continue"} and not arg.startswith("--console="):
            result.append(arg)
    return result


def check_client_watch(project, flags):
    assets = project / "src/main/resources/assets/stickstarter/stick"
    template, css = assets / "main.stick", assets / "main.css"
    controller = project / "src/main/java/example/stickstarter/LanternState.java"
    check_watch(project, flags, "STICK: watch source and bindings", [
        (template, b'handler="apply"', b'handler="aplpy"', template, b'handler="apply"',
         ("aplpy", "Did you mean 'apply'?"), None),
        (css, None, b"#lantern {\n", css, None, (), "STICK controller bindings passed"),
        (controller, b'bound.put("apply",', b'bound.put("applyNow",',
         template, b'handler="apply"', ("Unknown action 'apply'",), None),
    ], no_game_compile=True)


def check_menu_watch(project, flags):
    assets = project / "src/main/resources/assets/sticktray/stick"
    template, css = assets / "tray.stick", assets / "tray.css"
    contract = project / "src/main/java/example/sticktray/TraySlotContract.java"
    def check_completions(edited):
        expected = "trays" if edited == contract else "tray"
        require(menu_editor_values(project) == {expected, *(f"p-{i}" for i in range(36))},
                "Editor suggestions must follow the currently compiled menu slot names")

    check_watch(project, flags, "STICK: watch source and native menu bindings", [
        (template, b'bind="tray"', b'bind="tary"', template, b'bind="tray"',
         ("tary", "Did you mean 'tray'?"), None),
        (template, b'bind="tray"', b'bind="tray" disabled="true"', template, b'bind="tray"',
         ("cannot be disabled by the template", "server menu"), None),
        (css, None, b"slot {\n", css, None, (), "STICK native menu bindings passed"),
        (contract, b'names.put("tray",', b'names.put("trays",', template, b'bind="tray"',
         ("'tray'", "Did you mean 'trays'?"), None),
    ], verify_editor=check_completions, no_game_compile=True)


def check_watch(project, flags, label, edits, *, verify_editor=None, no_game_compile=False):
    settings = json.loads((project / ".vscode/tasks.json").read_text(encoding="utf-8"))
    task = next(task for task in settings["tasks"] if task["label"] == label)
    matcher = task["problemMatcher"]
    background = matcher["background"]
    require(task["isBackground"] and background["activeOnStart"], "Watcher must match its first build")
    starts = re.compile(background["beginsPattern"])
    ends = re.compile(background["endsPattern"])
    problem = re.compile(matcher["pattern"]["regexp"])
    wrapper = project / ("gradlew.bat" if os.name == "nt" else "gradlew")
    original = {path: path.read_bytes() for path, *_ in edits}
    with subprocess.Popen([str(wrapper), *watch_flags(flags), *task["args"]], cwd=project, text=True,
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT) as watcher:
        lines = Queue()

        def read_output():
            try:
                for line in watcher.stdout:
                    lines.put(line.rstrip())
            finally:
                lines.put(None)

        reader = Thread(target=read_output, daemon=True)
        reader.start()

        def next_build(first=False):
            transcript = []
            diagnostics = []
            started = first
            deadline = monotonic() + (240 if first else 120)
            try:
                while monotonic() < deadline:
                    line = lines.get(timeout=max(0, deadline - monotonic()))
                    if line is None:
                        break
                    transcript.append(line)
                    started |= starts.search(line) is not None
                    if match := problem.fullmatch(line):
                        diagnostics.append((Path(match[1]), int(match[2]), match[5]))
                    if ends.search(line):
                        require(started, "VS Code matcher never saw the Gradle restart")
                        return diagnostics, "\n".join(transcript)
            except Empty:
                pass
            raise ValueError("Gradle watcher did not return to the waiting state:\n" + "\n".join(transcript))

        def expect_clean(first=False):
            issues, transcript = next_build(first)
            require(not issues and "BUILD SUCCESSFUL" in transcript,
                    "Expected a clean watch iteration:\n" + transcript)

        try:
            expect_clean(first=True)
            if verify_editor:
                verify_editor(None)
            for path, find, replacement, location, anchor, fragments, other_check in edits:
                if find is not None:
                    require(original[path].count(find) == 1, f"Expected a single marker in {path.name}")
                changed = replacement + original[path] if find is None else original[path].replace(find, replacement)
                line = None if anchor is None else original[location][:original[location].index(anchor)].count(b"\n") + 1
                path.write_bytes(changed)
                issues, transcript = next_build()
                require("BUILD FAILED" in transcript and
                        any(found == location and (line is None or line == at)
                            and all(fragment in message for fragment in fragments)
                            for found, at, message in issues) and
                        (other_check is None or other_check in transcript),
                        f"Expected a linked watch failure after editing {path.name}:\n" + transcript)
                if verify_editor:
                    verify_editor(path)
                path.write_bytes(original[path])
                expect_clean()
                if verify_editor:
                    verify_editor(None)
            if no_game_compile:
                require(not (project / "build/classes/java/main").exists(),
                        "The authoring watcher unexpectedly compiled the mod entrypoint")
        finally:
            watcher.stdin.close()
            try:
                watcher.wait(timeout=15)
            except subprocess.TimeoutExpired:
                watcher.kill()
                watcher.wait(timeout=10)
            reader.join(timeout=5)
            for path, contents in original.items():
                if path.read_bytes() != contents:
                    path.write_bytes(contents)
    print(f"Verified {label}: saved template, CSS, and Java errors clear in one session.", flush=True)


def check_menu_source(project, flags):
    template = project / "src/main/resources/assets/sticktray/stick/tray.stick"
    original = template.read_bytes()
    marker = b"'sticktray:slot-row'"
    require(original.count(marker) == 1, "The menu starter must have one row include")
    line = original[:original.index(marker)].count(b"\n") + 1
    try:
        # Break only the include reference, not the Java or menu layout.
        template.write_bytes(original.replace(marker, b"'sticktray:slot-rows'"))
        failure = gradle(project, flags, "lintStickSource", capture=True)
        diagnostic = re.compile(
            rf"^STICK {re.escape(str(template))}:{line}:[1-9][0-9]*: error: .*sticktray:slot-rows",
            re.MULTILINE,
        )
        require(failure.returncode != 0 and diagnostic.search(failure.stdout),
                "Expected a linked missing-include diagnostic:\n" + failure.stdout)
        require(not (project / "build/classes/java/main").exists(),
                "Static menu lint unexpectedly compiled Minecraft Java")
    finally:
        template.write_bytes(original)
    gradle(project, flags, "lintStickSource")


def check_menu_bindings(project, flags):
    template = project / "src/main/resources/assets/sticktray/stick/tray.stick"
    report_file = project / "build/stick-bindings/menu-report.json"
    original = template.read_bytes()
    marker = b'bind="tray"'
    require(original.count(marker) == 1, "The menu starter must have one tray socket")
    line = original[:original.index(marker)].count(b"\n") + 1
    try:
        template.write_bytes(original.replace(marker, b'bind="tary"'))
        failure = gradle(project, flags, "checkStickMenuBindings", capture=True)
        require(failure.returncode != 0 and report_file.is_file(),
                "Expected a new menu binding error report:\n" + failure.stdout)
        issues = json.loads(report_file.read_text(encoding="utf-8"))["problems"]
        require(any(issue["widgetKey"] == "tray-slot" and issue["suggestion"] == "tray"
                    and issue["source"]["line"] == line for issue in issues)
                and any(issue["message"].endswith("missing from the rendered menu: tray") for issue in issues)
                and re.search(rf"^STICK {re.escape(str(template))}:{line}:[1-9][0-9]*: error: .+tary",
                              failure.stdout, re.MULTILINE),
                "Expected a source-linked tray correction and missing-slot report:\n" + failure.stdout)
        require(not (project / "build/classes/java/main").exists(),
                "The menu binding Gradle task unexpectedly compiled Minecraft Java")
        # The 36 included player slots still bind correctly; only their nesting is wrong.
        start, close = b'<column class="inventory">', b"</column>"
        require(original.count(start) == original.count(close) == 1, "Expected a distinct inventory region")
        template.write_bytes(original.replace(start, b'<scroll-list class="inventory">')
                             .replace(close, b"</scroll-list>"))
        failure = gradle(project, flags, "checkStickMenuBindings", capture=True)
        issues = json.loads(report_file.read_text(encoding="utf-8"))["problems"]
        region_line = original[:original.index(start)].count(b"\n") + 1
        require(failure.returncode != 0 and len(issues) == 1
                and "inside a scroll-list" in issues[0]["message"]
                and issues[0]["source"]["line"] == region_line
                and issues[0]["definition"]["resourceId"] == "sticktray:slot-row"
                and any(line.startswith(f"STICK {template}:{region_line}:") and "scroll-list" in line
                        for line in failure.stdout.splitlines()),
                "Expected one linked issue at the invalid region with its included row recorded:\n" + failure.stdout)
    finally:
        template.write_bytes(original)
    gradle(project, flags, "checkStickMenuBindings")
    report = json.loads(report_file.read_text(encoding="utf-8"))
    require(not report["problems"] and len(report["completions"]["bind"]) == 37,
            "Expected all 37 slot registrations to pass after repair")
    require(menu_editor_values(project) == {"tray", *(f"p-{i}" for i in range(36))},
            "Expected the editor to suggest precisely the Java menu slot names")
    print("Verified native menu typo, scroll ancestry, source links, recovery, and 37 editor suggestions.", flush=True)


def menu_editor_values(project):
    data = json.loads((project / "build/stick-bindings/menu.html-data.json").read_text(encoding="utf-8"))
    menu_slot = next(tag for tag in data["tags"] if tag["name"] == "menu-slot")
    bind = next(attribute for attribute in menu_slot["attributes"] if attribute["name"] == "bind")
    return {value["name"] for value in bind["values"]}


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
    tooling = parser.add_mutually_exclusive_group()
    tooling.add_argument("--kit-only", action="store_true",
                         help="Verify the pinned starter kit and check both projects before game setup")
    tooling.add_argument("--catalog-only", action="store_true",
                         help="Check layout catalog workflow in both starter ZIPs; skip game setup")
    tooling.add_argument("--audit-only", action="store_true",
                        help="Check localization audit workflow in both starter ZIPs; skip game setup")
    parser.add_argument("--watch-client", action="store_true",
                        help="Also test saving edits in a live Gradle session (requires file watching)")
    parser.add_argument("--watch-menu", action="store_true",
                        help="Also test the native menu starter's live Gradle session")
    parser.add_argument("runtime", type=Path, help="Built STICK runtime JAR to install in each starter")
    parser.add_argument("gradle_args", nargs=argparse.REMAINDER, help="Extra flags for every Gradle invocation")
    options = parser.parse_args()
    flags = options.gradle_args
    runtime = options.runtime.resolve()
    require(runtime.is_file() and runtime.suffix == ".jar", "Select an existing STICK runtime JAR")
    with ZipFile(runtime) as jar:
        require("dev/stick/client/StickUi.class" in jar.namelist(), "Not a STICK runtime JAR")

    if options.kit_only:
        gradle(ROOT, flags, "starterKitZip")
        version = next(line.split("=", 1)[1] for line in (ROOT / "gradle.properties").read_text().splitlines()
                       if line.startswith("mod_version="))
        archive = ROOT / "build/distributions" / f"STICK-starter-kit-{version}.zip"
        with tempfile.TemporaryDirectory(prefix="stick-kit-check-") as directory:
            check_pinned_kit(archive, Path(directory), runtime, flags)
        return
    gradle(ROOT, flags, "starterZip", "menuStarterZip")
    with tempfile.TemporaryDirectory(prefix="stick-starter-check-") as directory:
        for name, check in (("STICK-starter", check_client), ("STICK-menu-starter", check_menu)):
            project = unpack(ROOT / "build/distributions" / f"{name}.zip", Path(directory))
            (project / "libs").mkdir()
            shutil.copyfile(runtime, project / "libs/stick-runtime.jar")
            if options.catalog_only:
                check_layout_catalog(project, flags)
                continue
            if options.audit_only:
                check_translation_audit(project, flags)
                continue
            if name == "STICK-menu-starter":
                check_authoring(project, flags, "checkStickMenuBindings", ["menu-report.json", "menu.html-data.json"])
                check_menu_source(project, flags)
                check_menu_bindings(project, flags)
            else:
                check_authoring(project, flags, "checkStickBindings", ["report.json", "picker-report.json", "stick.html-data.json"])
                check_submit_target(project, flags)
            if name == "STICK-menu-starter" and options.watch_menu:
                check_menu_watch(project, flags)
            if name == "STICK-starter" and options.watch_client:
                check_client_watch(project, flags)
            check(project, flags)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, ET.ParseError, subprocess.SubprocessError) as error:
        raise SystemExit(f"Starter verification failed: {error}") from None
