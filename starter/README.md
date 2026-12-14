# STICK starter: Lantern label

A minimal independent NeoForge 26.1.2 / Java 25 mod. The screen has a live text
field and an explicit Java action. It changes a local preview only.

1. From the STICK repository root, build this project with
   `./gradlew -p starter build -PstickJar="$PWD/build/libs/stick-0.1.0-alpha.71.jar"`.
   Use `gradlew.bat` on Windows. Outside this repository use Gradle 9.2.1 or copy
   the repository's `gradlew`, `gradlew.bat`, and `gradle/wrapper` into the starter.
2. Install both the starter JAR and STICK in a Minecraft 26.1.2 instance
   running NeoForge 26.1.2.130, enter a world, and run `/stickstarter`.
3. Type a label. Press Enter or click **Apply label**. The item icon stays the
   vanilla lantern; only the heading changes.
4. Edit `scss/main.scss` and compile with Dart Sass (for example
   `npx --yes sass@1.109.0 --no-source-map scss/main.scss src/main/resources/assets/stickstarter/stick/main.css`).
   Minecraft only reads the resulting CSS. Use the STICK development assets
   flag documented in the main repository to watch local edits.

For a real inventory menu, use the [Resonator walkthrough](../docs/native-menus.md)
instead of copying the client-only example's controller.
