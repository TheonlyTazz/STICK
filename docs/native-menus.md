# Native container menus in STICK

Use `StickUi.open` for client-only UI. For a server-owned machine or inventory,
register the regular NeoForge `MenuType` and open it with a `MenuProvider`.
On the client, register a `StickContainerScreen<YourMenu>` subclass with the
NeoForge menu-screen event. Pass the fixed logical panel width and height and
a name-to-native-index map, such as `Map.of("input", 0, "output", 1, ...)`.

```xml
<row class="recipe">
  <menu-slot key="ore" bind="input" />
  <widget key="progress" type="example:progress" />
  <menu-slot key="result" bind="output" />
</row>
```

- **Server authority stays in your menu.** Minecraft manages pick-up,
  shift-click, drag splitting, carried stacks, slot highlights and tooltips,
  packet synchronization and closing. The template supplies logical
  coordinates, never item contents or permissions. Do not assign new
  server slot indices on resize or skin changes. Validate button targets,
  player identity, access to the block/entity, distance and current state
  in the server menu. The Resonator is a per-player temporary command demo;
  it has no world block or saved machine state.
- **Every existing slot must have one stable binding.** Bind up to 256 slots
  exactly once. Each socket needs a visible 18×18 GUI-pixel rectangle. A
  native slot cannot be placed inside a scrolling list or disabled by a
  template. The server menu decides whether an item can be inserted or taken.
  Overlap with
  another slot or with an input control is rejected. Decorative
  `item-icon` widgets and the recipe card are not real slots.
- **Live editing.** Styles and the parsed layout apply together once checked.
  Invalid or incomplete socket layouts keep the last mounted layout on an
  otherwise unchanged viewport. A viewport too small to contain the entire
  machine disables its layout rather than exposing clipping-dependent
  hitboxes. In a developer run, a geometry error points to the affected
  slot's template line and the conflicting slot/control, if any. An
  undersized socket also shows its measured GUI-pixel dimensions. Layout
  updates wait until a native drag ends. Templates cannot
  open nested STICK modal windows over container menus in this alpha.
- **State and render budgets.** Use server `DataSlot`s for bounded numbers and
  `StickUi.refresh(screen)` for meaningful controller transitions.
  High-frequency meter painting can read already synchronized data directly
  without rebuilding the template on every progress tick.
- **Inspector.** With `-Dstick.inspector=true` or the explicit dev asset folder
  enabled, F8 toggles the read-only inspector. Hover to find the native slot,
  its authored template line and bounds. Ctrl+left-click pins a snapshot
  without dispatching a click to the slot. F10 cycles resolved styles.
- **Scope.** Currently one fixed panel size per screen; this is not a custom
  inventory protocol, menu virtualization or general-purpose item transport.
  Re-test exact click coordinates and slot behavior if you change the panel's
  frame or GUI scale.

## Start with the small example

The [Amethyst Tray](../menu-starter/README.md) is a standalone starter
for a single server-owned slot, the player's inventory, and safe return
on close. Its pre-launch binding check catches native slots inside scroll
regions (including included rows) and disabled slots. Actual pixel clipping
and overlap are still checked in Minecraft. Build it with `./gradlew menuStarterZip`. It is independent of
the client-only starter and the more involved Resonator below.

## Reproduce the sample

Install both STICK and the optional interop fixture on the integrated or
dedicated server and client. In survival, get amethyst shards and run
`/stickresonator`. Transfer four shards into the input, then pick up or
shift-click the crafted block after the meter completes. Toggle Gentle/Pulse
and check the live profile. The note stays client-local and is not a server
setting. Close the screen to return any unspent input and unclaimed output.

To exercise geometry recovery, open the Resonator with a dev override for
`stickfixture:resonator.css`. While it is open, append
`#resonator menu-slot { height: 17px; }`. The banner should point to the
first undersized authored slot and show the measured height. Remove the
override to clear the banner. This edits only presentation: the last good
layout stays mounted during the invalid candidate, and the server still
owns the contents of every slot.

Run `./gradlew build runGameTestServer` for geometry, stylesheet/template,
and GameTest coverage. The fixture is never bundled in the main STICK JAR.
