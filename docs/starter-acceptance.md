# Verify a STICK starter release

Test the ZIPs you intend to hand a modder, not the projects in this checkout.
The archives should build independently with a release runtime JAR on Java 25.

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
4. In **STICK-menu-starter**, run `./gradlew build runGameTestServer`.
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
