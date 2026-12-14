#!/usr/bin/env python3
"""Add the STICK editor to a verified new ICON Alpha 3 / Minecraft 26.1.2 build."""
import argparse
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
p = argparse.ArgumentParser(description=__doc__)
p.add_argument("icon_source", type=Path, help="release kit source folder containing assemble.py")
p.add_argument("stick_jar", type=Path, help="existing packaged STICK Alpha.70+ runtime jar")
p.add_argument("out", type=Path, help="fresh directory for assembled ICON project")
a = p.parse_args()
hook = a.icon_source.resolve() / "assemble.py"
jar = a.stick_jar.resolve()
out = a.out.resolve()
if not hook.is_file() or not jar.is_file() or out.exists():
    p.error("ICON assembler, packaged STICK jar and fresh output directory are required")
with zipfile.ZipFile(jar) as z:
    if "dev/stick/client/StickUi.class" not in z.namelist():
        p.error("Provided JAR does not contain the STICK public UI API")
subprocess.run([sys.executable, str(hook), "26.1.2", "--verify", "--out", str(out)], check=True)
for path in sorted((HERE / "src").rglob("*")):
    if path.is_file():
        dest = out / "src" / path.relative_to(HERE / "src")
        if dest.exists():
            raise SystemExit(f"Would replace an ICON source file: {dest}")
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(path, dest)

def edit(path, old, new):
    target = out / path
    before = target.read_text(encoding="utf-8")
    if before.count(old) != 1:
        raise SystemExit(f"Unknown ICON source seam: {path}")
    target.write_text(before.replace(old, new), encoding="utf-8")

edit("src/main/java/com/breakinblocks/icon/Icon.java",
     '        container.registerExtensionPoint(IConfigScreenFactory.class, (ignored, parent) -> new AliasScreen(parent));',
     '''        if (net.neoforged.fml.ModList.get().isLoaded("stick")) {
            container.registerExtensionPoint(IConfigScreenFactory.class, (ignored, parent) -> IconStickEditor.create(parent));
            IconStickEditor.register();
        } else {
            container.registerExtensionPoint(IConfigScreenFactory.class, (ignored, parent) -> new AliasScreen(parent));
        }''')
edit("gradle.properties", "mod_version=1.0.1-alpha.3", "mod_version=1.0.1-alpha.3+stick")
(out / "libs").mkdir(exist_ok=True)
shutil.copyfile(jar, out / "libs/stick-runtime.jar")
with (out / "build.gradle").open("a", encoding="utf-8") as f:
    f.write("""
dependencies { compileOnly files('libs/stick-runtime.jar') }
tasks.register('verifyStickAliasEditor', JavaExec) {
    group = 'verification'
    classpath = sourceSets.contracts.runtimeClasspath
    mainClass = 'com.breakinblocks.icon.StickAliasChecks'
    dependsOn tasks.named('contractsClasses')
}
tasks.register('lintStickAliasEditor', JavaExec) {
    group = 'verification'
    classpath = files('libs/stick-runtime.jar')
    mainClass = 'dev.stick.tool.UiLint'
    args file('src/main/resources/assets').absolutePath
}
tasks.named('check') {
    dependsOn tasks.named('verifyStickAliasEditor'), tasks.named('lintStickAliasEditor')
}
""")
with (out / "src/main/resources/META-INF/neoforge.mods.toml").open("a", encoding="utf-8") as f:
    f.write("""
[[dependencies.icon]]
modId = "stick"
type = "optional"
versionRange = "[0.1.0-alpha.70,)"
ordering = "AFTER"
side = "CLIENT"
""")
print(f"Prepared separate ICON+STICK build at {out}; run its Gradle build with JDK 25.")
