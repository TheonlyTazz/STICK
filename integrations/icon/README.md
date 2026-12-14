# ICON alias editor on STICK

An optional first-consumer integration for **ICON 1.0.1-alpha.3 / Minecraft 26.1.2**.
It reuses the actual client alias table, parser, glyph resolver and save path. It
does not edit the existing ICON checkout, publish a release or create a second
alias config. The original editor remains available for advanced clipboard
import/export and chat display settings. Without STICK, ICON still uses the
original editor and does not register the STICK command.

## Build and try

Use the `source/` directory in `ICON-alpha3-release-kit.zip`, the packaged
STICK runtime JAR (0.1.0-alpha.70 or later), and JDK 25:

```sh
python3 integrations/icon/prepare.py /path/to/ICON-alpha3-release-kit/source /path/to/stick.jar /path/to/new-icon-build
cd /path/to/new-icon-build
./gradlew build
```

Install the resulting `icon-26.1.2-1.0.1-alpha.3+stick.jar` **instead of** the
original ICON JAR, alongside STICK. Open **Mods → ICON → Config** or run
`/iconaliases` in a world. Type an alias (e.g. `@d`), search for **Diamond**,
choose the item, then Apply. The saved token `:@d:` is immediately available
in normal ICON chat/sign/book rendering. **Cancel** or Escape discards the
unsaved draft. An already dirty draft prevents switching into Classic.

The bridge is source-level so no reflection, mixin against ICON internals from a
separate mod, or manual config writes are needed. The input source manifest must
verify before overlaying the editor into a new workspace. Scripts and templates
are packaged with the preview build; the STICK JAR is not embedded in ICON.

## Checks

`build` runs the existing ICON contracts and `verifyStickAliasEditor`. The latter
covers rename at capacity, duplicate and case handling, immutable opening
snapshot, unavailable imported targets, removal and page clamping. The local
picker reads the real item registry, renders at most four results per page,
and validates the glyph again when staging. Saving delegates to ICON, retaining
preferred-item pins, and refuses to overwrite a table changed since opening.
