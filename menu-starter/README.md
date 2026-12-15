# Build a server-owned STICK inventory

The **Amethyst Tray** is a small example for Minecraft **26.1.2**, NeoForge
**26.1.2.130**, and **Java 25**. It has one real tray slot and the player's 36
native inventory slots. Only amethyst shards fit in the tray. Shift-click moves
actual items; closing returns the contents under vanilla inventory rules.
The tray is temporary: it isn't a block, backpack, or persistent storage.

## Try it

1. Unzip **STICK-menu-starter.zip** and open a terminal beside `gradlew`.
   The ZIP contains the project and Gradle wrapper, not the STICK runtime.
   Put exactly one runtime JAR from the same STICK release in `libs/`, or pass
   `-PstickJar=/path/to/runtime.jar`. Then run `./gradlew runClient`
   (PowerShell: `.\gradlew.bat runClient`). No existing Minecraft installation
   is needed for the development client.
2. Join a test world, get a few amethyst shards and some dirt, and run
   `/sticktray`. Shift-click shards in and out. Dirt stays where it is.
3. Close the screen while the tray contains shards. The items go back to
   the player, or follow vanilla drop rules when they cannot be returned.
4. To verify the server behavior without a client, run
   `./gradlew runGameTestServer`. The report is `build/tray-gametest.xml`.

For an existing NeoForge client/server, `./gradlew build` creates
`build/libs/stick-menu-starter-0.1.0.jar`. Install that JAR and STICK in
both places. In singleplayer, one copy of each JAR serves both logical sides.

## Check a template before opening Minecraft

Start with `./gradlew checkStickAuthoring` (PowerShell:
`.\gradlew.bat checkStickAuthoring`) for source lint and native slot bindings
in one run. It does not provision Minecraft; use the GameTest for real item movement.

Run `./gradlew lintStickSource` (PowerShell: `.\gradlew.bat lintStickSource`)
with the same runtime JAR installed in `libs/` or passed via `-PstickJar`.
The task reads the editable templates and CSS in this project and the stock
STICK components from the runtime JAR. A malformed template or missing
literal include fails with a file, line, and column. The task also runs
during `check` and `build`. No Minecraft classes are compiled or launched by
the lint task itself.

To try it, rename `sticktray:slot-row` to `sticktray:slot-rows` in
`tray.stick`, run lint, and then undo the change. Static lint doesn't know
whether Java created a matching native slot for each socket.

For that next layer, run `./gradlew checkStickMenuBindings`. It renders the tray
sample with the same Java slot table the client uses, without launching or
compiling Minecraft. It reports unknown, repeated, and omitted names; a typo
such as `bind="tary"` suggests `tray` and points to the template. It also
rejects a slot nested inside a `scroll-list`, even inside an included row,
or disabled by the template. Keep native slots fixed and put only labels or
other ordinary UI controls in the scrolling region. The report
lives at `build/stick-bindings/menu-report.json`. Both checks run with
`./gradlew check`. If you add conditional layouts, supply a sample for each
one in `CheckTrayBindings.java`. Still use `runClient` to verify placement and
`runGameTestServer` for ownership and item movement.

## Get feedback as you edit

[Twig's syntax-validation recipe](https://twig.symfony.com/doc/3.x/recipes.html#validating-the-template-syntax)
separates parsing from checks that need render context. Use the same split
here: lint the source first, then render the example against Java's slot table.

Open the unzipped project folder in VS Code. In **Tasks: Run Task**, select
**STICK: watch source and native menu bindings**. Saving changes to a template,
CSS, or the shared Java slot table reruns the checks. Click an error in
**Problems** to jump to the source. Fix a misspelled tray binding and save again
to clear it. Stop the task when done. No Minecraft restart or IDE extension is
needed. For the same checks in a terminal:

```sh
./gradlew lintStickSource checkStickMenuBindings --continue --continuous --console=plain
```

The binding check also generates HTML editor data from the slot table. In
a literal `<menu-slot bind="">`, use the editor's completion shortcut to
offer `tray` and `p-0` through `p-35`. If suggestions don't appear after
the first generation or a Java rename, run **Developer: Reload Window**.
This is HTML editor assistance, not validation of a Twig-style expression
inside the attribute. The checker validates rendered sample bindings.

## Copy these pieces

| File | Job |
|---|---|
| `src/main/java/example/sticktray/TrayMod.java` | Registers the menu type and opens a fresh server menu with a real player. For a block, replace the example command with server-side interaction and access checks. |
| `src/main/java/example/sticktray/TrayMenu.java` | Owns storage, fixed slot order, accepted items, shift-click, and cleanup. The client factory creates only the mirrored slots. |
| `src/main/java/example/sticktray/TraySlotContract.java` | Pure Java slot names and indices shared by the client and the checker. |
| `src/main/java/example/sticktray/TrayScreen.java` | Client-only screen registration. Connects the layout to the real menu by passing its stable binding table. |
| `src/main/resources/assets/sticktray/stick/tray.stick` | Positions slots and adds labels, without owning item contents. |
| `src/main/resources/assets/sticktray/stick/slot-row.stick` | Reusable native slot row with an explicit input. |
| `src/main/resources/assets/sticktray/stick/tray.css` | Sizes each socket to 18×18 logical pixels. |
| `src/main/java/example/sticktray/TrayGameTests.java` and `src/main/resources/data/sticktray/test_instance/inventory.json` | The regression and its discoverable test definition. Update both if your namespace or test function ID changes. |

The row partial is similar to a [Twig micro-layout](https://twig.symfony.com/doc/3.x/tags/embed.html),
but it supplies a row of native sockets, not stored items. The caller passes
only a list of binding names:

```twig
{% include 'sticktray:slot-row' with {slots: slots} only %}
```

## Keep Java and the template in sync

- Both sides create the same slot indices in the same order. Keep **every**
  native slot bound exactly once. A binding name is distinct from a Minecraft
  inventory index. The map binds `tray` to native menu slot 0 and `p-0`
  to the first native player slot, which wraps player inventory index 9.
- The server handles item acceptance, movement and returning items. Changing
  an icon, heading or layout does not change item permissions. A persistent
  machine needs durable storage and a server-side `stillValid` check for
  access, world position and distance; this temporary command has no block.
- Leave slots visible, unscrolled and nonoverlapping. The copyable shape
  uses the same server slots whether you move the tray label or change its CSS.
- Use `runClient` to edit the template or compiled CSS live. First try
  changing a label. Then try removing a socket while the screen is open;
  STICK keeps the last valid slot placement rather than moving real stacks.
  Restore the socket. Java changes still need recompilation and a relaunch.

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
