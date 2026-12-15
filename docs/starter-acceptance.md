# Verify a STICK starter release

Test the ZIPs you intend to hand a modder, not the projects in this checkout.
The archives should build independently with a release runtime JAR on Java 25.

For an automated release check, build the runtime JAR and run the following
from the STICK root with Python 3 (use `py -3` on Windows if needed):

```sh
python3 tools/check-starter-exports.py build/libs/stick-0.1.0-alpha.101.jar
```

Use the JAR for the release you are checking. The command regenerates both
ZIPs and builds fresh extracted copies in a temporary directory. It breaks
and repairs a controller binding and a conditional component's props in
the client starter, and a template include and native slot name in the menu
starter. It also verifies that the tray inventory GameTest ran.
It does not launch a graphical client. To test continuous lint as well, pass
`--watch-client`, `--watch-menu`, or both before the JAR path. On a local
filesystem with Gradle file watching, each selected starter is tested in one
session: a bad binding, invalid CSS, and a renamed Java registration each
produce a source-linked diagnostic that disappears after the repair.
Add Gradle flags such as
`--console=plain` after the JAR path if needed.
To test the verifier itself without running Gradle, use
`python3 -m unittest discover -s tools`.

To check the archives manually:

1. At the STICK root, run `./gradlew build starterZip menuStarterZip`.
2. Unzip both archives from `build/distributions/` into an empty directory
   outside the checkout. In each project, put only the matching runtime
   JAR from `build/libs/` in `libs/`. Use the `stick-<version>.jar` file, not
   a fixture, starter or sources JAR.
3. In **STICK-starter**, run `./gradlew build`. Look for successful form and
   picker checks and the generated reports under `build/stick-bindings/`.
   Temporarily replace the first `handler="apply"` in the main template
   with `handler="aplpy"`. Run `./gradlew checkStickBindings` and verify the
   task fails, names the missing action, and points to the template. Restore
   the file and rerun the task to verify it passes.
4. In **STICK-menu-starter**, change the include target in `tray.stick` to
   `sticktray:slot-rows`. Run `./gradlew lintStickSource` and check for a file
   and line at the include. Restore the original and rerun lint, then run
   `./gradlew build runGameTestServer`.
   Open `build/tray-gametest.xml` and check that the tray inventory test was
   discovered and passed. That test exercises the server-owned slot.
5. To check the player experience, follow each starter README using
   `./gradlew runClient`. On Windows PowerShell, use `.\gradlew.bat`
   for these commands. The client example should support an edited label and
   a live template change without losing the draft. The tray should move real
   amethyst shards, reject dirt and return contents on close.

First-run dependency downloads are separate from the onboarding test. For a
developer beta, give a modder one ZIP, its matching runtime JAR and no verbal
instructions. After dependencies are ready, see whether they can make and
test one UI change, fix one binding mistake, and explain where the Java action
lives. Record where they got stuck rather than walking them through it.
