# STICK windows and modals

The original `StickUi.open(definition, controller)` still opens the layout exactly as before. Use the window API for optional native chrome:

```java
var bounds = new StickUi.WindowOptions(399, 300, 260, 108);
StickUi.openWindow(screenDefinition, controller, bounds);
```

Sizes are logical Minecraft GUI pixels. The first pair is the initial width and height, the second is the minimum. The frame stays inside the viewport, including after a game-window resize or GUI-scale change. The client can drag the title bar and resize with the bottom-right handle. Overflowing content scrolls inside the window. Layout reflows with the width; window size does not stretch glyphs or rerun a controller's template helpers on every pointer event. Window position and size last while the instance remains open, not across launches.

Keyboard: Alt+arrow keys move; Alt+Shift+arrow keys resize. Escape closes the top frame, or cancels an active drag. Use the longer `WindowOptions` constructor to independently disable movement or resizing.

## Open a modal from a named controller action

```java
boolean opened = StickUi.openModal(
    confirmDefinition,
    confirmController,
    new StickUi.WindowOptions(205, 121, 170, 103)
);
```

Modals stack over an active STICK screen (up to four overlays). Only the top window handles input, and outside clicks do not dismiss it or reach underlying buttons. When a dialog closes, the underlying view is refreshed and its previous eligible keyed focus is restored. Call `StickUi.close(screen)` to close the named topmost screen, or let players use the title bar close control or Escape. An Escape dismissal never invokes the modal's confirmation action. Build confirm/cancel controls in normal STICK templates; state and side effects stay in Java.

This is an in-game modal stack, not a set of independent desktop windows or concurrent modeless panels. Install the separate interoperability fixture and run `/stickinterop windows` to try moving/resizing Signal Workbench, entering a draft, opening its inspector, and stacking a discard confirmation.

## Inventory chrome

```java
StickUi.openWindow(screenDefinition, controller,
    StickUi.WindowOptions.inventory(266, 132, 214, 105));
```

This opt-in preset uses a 15-pixel title bar, a shorter resize footer, and a light pixel bevel drawn in-game. It only changes window chrome; give the screen its own styling and layout. For clean pixel lettering on light panels, add `text-shadow: none` to text rules. The existing glass preset remains the default for existing callers. In the fixture, `/stickinterop windows` now opens the compact inventory workbench; `/stickinterop windows glass` opens the previous glass layout for comparison.
