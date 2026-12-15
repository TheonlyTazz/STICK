# Start with STICK

Use **Java 25**. These independent projects target **Minecraft 26.1.2 /
NeoForge 26.1.2.130**. On the first run, Gradle and the game can download
dependencies. No GitHub sign-in is needed to use these files.

| Start here | Try this in a development world |
| --- | --- |
| `STICK-starter/` for a client screen | `/stickstarter preview` opens the editable form. `/stickstarter settings` opens the same STICK screen available through **Mods → STICK Starter → Config**. |
| `STICK-menu-starter/` for a server-owned inventory | `/sticktray` opens the Amethyst Tray with real inventory slots. |

Open a terminal in **one** project directory, not beside this file:

```sh
./gradlew checkStickAuthoring
./gradlew runClient
```

On Windows use `gradlew.bat checkStickAuthoring` and `gradlew.bat runClient`
(in PowerShell use the `.` prefix). The authoring check validates templates and
controller samples without launching Minecraft. Each project's README points to
the Java controller, STICK templates and styles to edit first.

Both projects already contain the matching STICK JAR in `libs/`. Leave that JAR
and its SHA-256 pin together. If you see a runtime mismatch, extract a fresh
copy of this kit. Use a source-only starter or your own project when upgrading
to a different STICK release. STICK remains a separate mod dependency; the
example mod JAR does not shade or include it.
