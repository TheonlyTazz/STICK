# Your first STICK screen

Build a client-side mod that gives a lantern a custom label. The screen uses a
native item icon, an editable field, and a Java action. It changes no world or
server state.

**Before starting:** Install Java 25 and make sure `java -version` reports 25.
Have a Minecraft 26.1.2 instance with NeoForge 26.1.2.130 and the STICK Alpha.72 runtime
JAR. Gradle downloads its dependencies on a first build; that step can take
longer than the rest of the walkthrough.

## 1. Build and open the sample

1. Unzip **STICK-starter.zip**. From the extracted project, create `libs/` and
   copy exactly one STICK runtime JAR into it. Alternatively, pass
   `-PstickJar=/absolute/path/to/stick.jar` at build time.
2. Run `./gradlew build` on macOS/Linux or `.\gradlew.bat build` in Windows
   PowerShell. On Unix, use `chmod +x gradlew` if extraction lost permissions.
3. Put `build/libs/stick-starter-0.1.1.jar` and the separate STICK runtime
   JAR in your Minecraft instance’s `mods/` directory, then launch it.
4. Join a world and run `/stickstarter`. Type **Violet lantern** and press
   **Enter**. The heading updates, but the item remains the vanilla lantern.

## 2. Make one change

Open `src/main/resources/assets/stickstarter/stick/main.stick`. Replace
`minecraft:lantern` with `minecraft:soul_lantern`. Rebuild, replace the starter
JAR in your instance, restart, and reopen the screen. The icon now uses the
soul lantern while the form still works.

| To change… | Start here |
|---|---|
| Layout, icon, labels | `src/main/resources/assets/stickstarter/stick/main.stick` |
| Spacing and colors | Built-in Stone theme, or switch the definition stylesheet to `stickstarter:main` to use your own CSS |
| Data and what Apply does | `src/main/java/example/stickstarter/StarterClient.java` |

The field’s `model="name"` selects the registered input handler. The Stone
button’s `handler="apply"` produces a native button bound to the Java action. The field’s `submit="save"` names the
button’s **key**, so Enter uses the same action as the button.

## Troubleshooting

- **Gradle cannot find Java 25:** point `JAVA_HOME` at the Java 25 JDK,
  not its `bin` folder, and run `./gradlew --version` again.
- **Missing STICK:** the development copy in `libs/` is compile-only.
  The Minecraft instance also needs the separate runtime JAR under `mods/`.
- **Unknown action or model:** start Minecraft with `-Dstick.inspector=true`
  to get the template resource and exact line in the in-game diagnostic.
  Check the matching Java map in `StarterClient.java`.
- **Command not found:** run it after joining a world, from the client
  where the starter JAR is installed. It does not require server permissions.

## Next steps

The sample uses STICK's `stick:themes/stone`, so you can ship a readable first
screen without writing CSS. Sass is optional. To try your own theme, change
the stylesheet (third definition argument) to `stickstarter:main`, edit `scss/main.scss` and use
`npx --yes sass@1.109.0 --no-source-map scss/main.scss src/main/resources/assets/stickstarter/stick/main.css`.
Minecraft reads only the resulting CSS.

In the full STICK source, see `docs/native-menus.md` for real inventories and
server-authoritative actions; this starter intentionally does neither.
