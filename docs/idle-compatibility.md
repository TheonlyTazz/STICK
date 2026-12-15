# Test a STICK build with IDLE's options menu

IDLE's Minecraft 26.1.2 options preview is a separate mod and a useful STICK
consumer. Its Java code owns drafts, validation, and saving. Its templates consume
explicit model data and named handlers, like the boundary between caller and
view in [Twig's scoped blocks](https://twig.symfony.com/doc/3.x/tags/with.html).
The game does not need STICK installed on the server for this client UI.

Use Java 25, Python 3.12 or later, and a trusted local IDLE checkout with the
`feature/stick-options-26.1.2` changes. From STICK:

```sh
./gradlew build
python3 tools/check-idle-compat.py /path/to/IDLE "build/libs/stick-<version>.jar"
```

The check snapshots the chosen commit into two disposable projects. It builds
IDLE once without STICK and once with the supplied runtime, checks that the
integration tests ran only in the second build, and checks that IDLE did not
bundle STICK. It does not update the IDLE checkout, publish, or launch a game.
The preview expects an older filename in `libs/`; the script copies the
candidate under that name for the build only. Its mod metadata keeps the actual
STICK version.

Use `--revision <commit>` for repeatable comparisons; use `--offline` only with
a warm dependency cache. With `--retain /path/to/test-directory`, the projects
stay available for a live smoke test. Run the STICK-enabled project's
`./gradlew runClient`, open a local world, and at GUI Scale 2:

1. Press F10. Check that the options window opens and can be moved and resized.
2. Open **General**, change the timeout by one second using Left/Right, then go
   back. Reopen General and check that the draft survived.
3. Go back, **Apply & close**, then reopen General and verify the saved value.
   For a separate change, do the same but Cancel; the saved value should remain.
4. Open and dismiss a reset confirmation. It should not reset the draft or
   leak input to the screen behind it.

Record the exact Minecraft, NeoForge, IDLE, and STICK versions that ran.
Compilation and unit tests aren't substitutes for the live keyboard/window test.
