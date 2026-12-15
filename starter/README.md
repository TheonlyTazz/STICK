# Your first STICK screen

Build a client-side mod that gives a lantern a custom label. The screen uses a
native item icon, an editable field, and a Java action. It changes no world or
server state.

**Before starting:** Install Java 25 and make sure `java -version` reports 25.
The included Gradle wrapper provisions the Minecraft 26.1.2 / NeoForge
26.1.2.130 development client, so an existing Minecraft installation is only
needed if you want to test the built JAR there. Download the STICK runtime JAR
from the same release as this ZIP. The first build downloads dependencies
and can take longer than the walkthrough.

## 1. Launch the live preview

1. Unzip **STICK-starter.zip** and open a terminal in the folder containing
   `gradlew`. Create `libs/` there and copy exactly one STICK runtime JAR into
   it. The ZIP does not bundle the runtime. Alternatively, pass
   `-PstickJar=/absolute/path/to/stick.jar`.
2. Run `./gradlew checkStickAuthoring` (Windows PowerShell:
   `.\gradlew.bat checkStickAuthoring`) to lint templates and CSS, verify Java
   bindings and sample behavior, and generate editor completions. It needs
   Java 25, Gradle and the STICK JAR, but does not prepare or launch Minecraft.
   Then run `./gradlew runClient` (PowerShell: `.\gradlew.bat runClient`). It uses its own `run-preview/`
   game directory and loads the runtime as a separate mod. Only this
   development launch enables the preview command.
3. Join or create a local test world and run **`/stickstarter preview`**.
   Select **Empty**, **Edited**, or **Invalid** to exercise the exact same
   samples as the Gradle wiring check. Invalid shows an inline error and
   disables Apply. Try correcting the field and pressing Enter. Switching
   samples intentionally resets the demo's temporary draft and applied label.
   No inventory, world, server, or configuration state is changed.

## 2. Make one change without restarting

Keep the preview open. Edit
`src/main/resources/assets/stickstarter/stick/main.stick`, changing the
**Choose light** caption to **Swap light**. Save the file. The button text
updates in Minecraft without changing the action name or the field's draft. A malformed edit shows an error above the last valid screen. Fix the
source and save again. The watcher reads `.stick` and compiled `.css`, not
Java or SCSS: Java changes still need recompilation and a relaunch.

To build a normal installable mod, run `./gradlew build` (or
`.\gradlew.bat build`). Install `build/libs/stick-starter-0.1.4.jar` and
the STICK runtime JAR in your Minecraft instance’s `mods/` directory and
use `/stickstarter`. Preview controls do not appear in the normal screen.

| To change… | Start here |
|---|---|
| Layout, icon, labels | `src/main/resources/assets/stickstarter/stick/main.stick` |
| Spacing and colors | Built-in Stone theme, or switch the definition stylesheet to `stickstarter:main` to use your own CSS |
| Data and what Apply does | `src/main/java/example/stickstarter/LanternState.java` |

The field’s `model="name"` selects the registered input handler. The Stone
button’s `handler="apply"` produces a native button bound to the Java action. The field’s `submit="save"` names the
button’s **key**, so Enter uses the same action as the button.

## Troubleshooting

- **Gradle cannot find Java 25:** point `JAVA_HOME` at the Java 25 JDK,
  not its `bin` folder, and run `./gradlew --version` again.
- **Missing STICK:** the runtime in `libs/` is not bundled into the starter JAR.
  The Minecraft instance also needs the separate runtime JAR under `mods/`.
- **A widget looks wrong in the live preview:** press **F8** with the screen
  open, then hover a widget to see its template origin and bounds. Press
  **F7** and use Tab to inspect real keyboard focus in template order. **F9**
  pins the current widget; **F10** switches detail pages. The exported
  development client enables this inspector already. It does not dump your
  controller state. For an unknown action or model, start with the source
  line from `checkStickAuthoring` and check its matching Java registration.
- **Command not found:** run it after joining a world, from the client
  where the starter JAR is installed. It does not require server permissions.

## 3. Add a second screen

Choose **Choose light** from the lantern form to open the
[searchable light picker](PICKER.md). It stages the selection until
**Use light**, and Cancel or Escape leaves the form's draft intact.
You can also open it independently with `/stickstarter picker`.

## Next steps

The sample uses STICK's `stick:themes/stone`, so you can ship a readable first
screen without writing CSS. Sass is optional. To try your own theme, change
the stylesheet (third definition argument) to `stickstarter:main`, edit `scss/main.scss` and use
`npx --yes sass@1.109.0 --no-source-map scss/main.scss src/main/resources/assets/stickstarter/stick/main.css`.
Minecraft reads only the resulting CSS.

In the full STICK source, see `docs/native-menus.md` for real inventories and
server-authoritative actions; this starter intentionally does neither.

## Check your Java wiring without running Minecraft

Like [Symfony’s Twig linter](https://symfony.com/doc/current/templates.html#linting-twig-templates),
STICK separates syntax checks from launching the application. The starter can
also run view-state samples against your Java registrations.

Start with `./gradlew lintStickSource` (PowerShell:
`.\gradlew.bat lintStickSource`) or the **STICK: lint templates and CSS**
VS Code task. It jumps to errors in the template or compiled CSS, even inside
an included partial. It also checks inactive branches without running Java
controller actions. Use the runtime JAR from the same release as this ZIP.

Run `./gradlew checkStickBindings` (or `.\gradlew.bat checkStickBindings`).
It renders the empty, edited, and invalid samples in normal and preview modes against the same action and input
names used by the live Java screen. Change `handler="apply"` to
`handler="aplpy"` in `main.stick` to see the check fail. The error gives the
component call site, the known registration and the underlying widget
definition. Restore `apply` to pass again.

The task writes `build/stick-bindings/report.json` for the form,
`build/stick-bindings/picker-report.json` for the picker, and
`build/stick-bindings/stick.html-data.json` for VS Code completions. Editor
suggestions cover both screens; the checks use each screen's own Java names.
Inside a component tag, Ctrl+Space suggests declared attribute names such as
`caption` and `primary`, with required/optional labels. The Gradle task reads
these names from the component templates; it does not export their defaults.
Controller-backed values, such as `handler`, still come from Java. If two
screens give an alias to different components, that alias is omitted from the
shared completion file rather than suggesting the wrong props. Open the
**extracted starter folder** as your workspace in VS Code and run the task
once. The included workspace settings map `.stick` to HTML and load the
generated custom data. Try Ctrl+Space inside the value of `handler=""` on
`<stick:action>`. Reload the VS Code window if it already had the workspace
open before the data existed. Run **STICK: check bindings** from VS Code's
task picker to show failures from your project in the Problems panel and
mark their lines. The one-shot task runs when you ask for it.

For feedback on saved edits, run **STICK: watch source and bindings** instead
of the one-shot tasks. It stays open, refreshes the Problems panel on each
build, and can clear a diagnostic when you fix the file and save. Stop it
with **Tasks: Terminate Task**, or press Ctrl+C in a terminal:

```sh
./gradlew lintStickSource checkStickBindings --continue --continuous --console=plain
```

On Windows use `.\gradlew.bat` in place of `./gradlew`. The two checks run
without Minecraft. Watch mode requires Gradle’s daemon and file watching.
Give Gradle a moment to pick up saved files. The source
check reads compiled CSS, so compile a Sass edit before expecting a CSS
diagnostic. After changing Gradle build files or the runtime JAR selection,
restart the watcher. Existing IntelliJ/Twig integrations can consume the
editor-neutral report; no native IntelliJ plugin is included.

Add samples for UI states you want checked. An unexercised branch is not
proof of valid bindings; this is not static Java analysis or a full STICK
language server. Java callbacks are not run by the checker. The starter
shares a plain Java state class between the check and its live controller.

### A larger example: Explorer settings

Open **Mods → STICK Starter → Config**, or run `/stickstarter settings` in a
world. Both open the same movable, resizable STICK screen with two
sliders, dependent toggles, an isolated preview and a fixed action footer. Drag
the resize handle or use Alt+Shift+arrows. Double-click the title or press
Alt+Home to restore the initial frame without discarding the draft.
**Preview** reads a draft snapshot; it
doesn't save it. **Apply** keeps the draft for the rest of the client session.
**Cancel**, Escape, and the window close button discard that screen's draft.
This is a fictional overlay preview, not a change to Minecraft's HUD or options.

The two templates live in `stick/settings/`. `ExplorerSettings.java` owns the
draft and session values stay with the Java client. `checkStickAuthoring` tests
the templates against the clean, edited and preview states without a game launch.


### Use your own screen in NeoForge's Mods menu

In a **client-only** mod entrypoint, register your screen factory with the
mod's container. The factory should return the new screen; NeoForge opens it.

```java
container.registerExtensionPoint(IConfigScreenFactory.class,
    (owner, parent) -> StarterClient.settingsScreen(parent));
```

See `StarterMod.java` and `StarterClient.java` for the working imports and
wiring. Inside the factory, make a fresh draft from saved values and return
`StickUi.settingsWindow(definition, controller, parent, options)`. Pass
through the supplied parent so closing returns to the Mods menu and the
window respects the parent's singleplayer pause request. Only the Apply
action should update your saved values. This starter stores them for the
session; a real mod can write them to its own client config on Apply.

### Find where a template comes from

Run the VS Code task **STICK: export template contracts**, or run `./gradlew exportStickContracts` (Windows: `.\gradlew.bat exportStickContracts`)
to write `build/stick-lint/contracts.json` before launching Minecraft. The report
links an inherited screen to its base template and lists the source line for
each named block. In `partialReferences`, find the calling screen and line,
then follow its include candidates in order or match a composed fragment’s
filled slots to its declaration. If a reference is mistyped, run
`lintStickSource` for the file-linked error and export again after the fix.

### Check translation coverage

Run `./gradlew auditStickTranslations -PstickLocale=de_de` (Windows:
`.\gradlew.bat auditStickTranslations -PstickLocale=de_de`). Omit the
property to audit English (`en_us`). Read `build/stick-lint/translations.json`
for the template locations and whether each key is present, falls back to
English, is missing from the supplied catalogs, or is dynamic. The task
checks your assets and the packaged STICK catalogs without setting up
Minecraft. Missing translations don't fail the task; an invalid catalog
does. This isn't a check of resource packs or Minecraft's built-in catalog.
