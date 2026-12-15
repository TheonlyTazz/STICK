# STICK windows and modals

The original `StickUi.open(definition, controller)` still opens the layout exactly as before. Use the window API for optional native chrome:

```java
var bounds = new StickUi.WindowOptions(399, 300, 260, 108);
StickUi.openWindow(screenDefinition, controller, bounds);
```

Sizes are logical Minecraft GUI pixels. The first pair is the initial width and height, the second is the minimum. The frame stays inside the viewport, including after a game-window resize or GUI-scale change. The client can drag the title bar and resize with the bottom-right handle. Overflowing content scrolls inside the window. Layout reflows with the width; window size does not stretch glyphs or rerun a controller's template helpers on every pointer event. Window position and size last while the instance remains open, not across launches.

A game-window resize or GUI-scale change reflows the current STICK screen.
It preserves the active keyed field or control when it fits, along with its
draft text, caret and selection. If a smaller viewport clips the control,
STICK scrolls it into view when possible without activating it. A pointer
gesture begun before the viewport changed cannot resume afterward. Native
inventory menu screens keep their separate slot-placement behavior.

Keyboard: Alt+arrow keys move; Alt+Shift+arrow keys resize. **Alt+Home** or a
double-click on a movable title bar restores the initial dimensions and
centered position when those changes are allowed. A resize-only window keeps
its anchor; a move-only window keeps its size. Restore keeps the current draft
and the focused control if it fits. When a keyboard
resize would clip the active control, STICK scrolls just enough to keep it
focused if it still fits. Pointer dragging and manual scrolling don't follow
focus. Resizing never activates or edits the control. Escape closes the top frame, or cancels an active drag without also closing the frame. Use the longer `WindowOptions` constructor to independently disable movement or resizing.

## Keep actions visible in compact windows

Put a header, one direct `scroll-list`, and the action row inside an auto-height
root panel. Only the list shrinks when the window is resized; the header and
footer remain outside its scroll region.

```html
<panel class="settings-window">
  <text>Settings</text>
  <scroll-list class="settings-body" key="options" scrollbar="true">
    <!-- Controls or repeated rows -->
  </scroll-list>
  <row>
    <button key="cancel" action="cancel">Cancel</button>
    <button key="apply" action="apply">Apply</button>
  </row>
</panel>
```

```css
.settings-window { padding: 8px; gap: 6px; }
.settings-window > .settings-body { height: fill; min-height: 20px; }
```

`height: fill` is a STICK layout value, not browser CSS. It applies to a single
direct scroll list in the root panel of `openWindow` or `openModal`, when the
panel uses auto height and has no `max-height`. Padding, gaps and measured
siblings get their space first. The list honors its minimum (20 logical pixels
if omitted) and maximum; a capped list may leave unused space below the
footer. An oversized header or footer still makes the outer window scroll,
so actions remain reachable even if the screen is smaller than the design.
Other uses (including standalone screens, nested panels, or multiple fill
lists) fall back to natural height. The exported starter's light picker
shows the same template used standalone and as a compact modal.

Wheel and trackpad input preserve delta magnitude. A standard notch moves
25 logical pixels; smaller deltas accumulate in the current viewport.
An inner list uses only the available movement before passing the remainder
to a parent viewport. Wheel and scrollbar changes reuse the current rendered
view; they do not call the Java model supplier merely to update geometry.

## Open a modal from a named controller action

```java
boolean opened = StickUi.openModal(
    confirmDefinition,
    confirmController,
    new StickUi.WindowOptions(205, 121, 170, 103)
);
```

Modals stack over an active STICK screen (up to four overlays). Only the top window handles input, and outside clicks do not dismiss it or reach underlying buttons. When a dialog closes, the underlying view is refreshed and its previous eligible keyed focus is restored. Call `StickUi.close(screen)` to close the named topmost screen, or let players use the title bar close control or Escape. An Escape dismissal never invokes the modal's confirmation action. Build confirm/cancel controls in normal STICK templates; state and side effects stay in Java.

When confirming a choice advances a form, call
`StickUi.closeModalAndFocus(Minecraft.getInstance().screen, "next-field")`
from the Java action **after** committing the choice to the parent draft. STICK
refreshes the parent, reveals the named control if necessary, and focuses it
without activating it. If that field did not render, is disabled, or cannot fit
in its scroll viewport, STICK tries the original focused control instead.
Escape, the title-bar close button, and ordinary `StickUi.close(screen)` never
take the explicit success route. Held Enter, keypad Enter, Space and Escape
do not repeat into the next STICK window. Release the key before activating
or closing another window. Opening a picker with Space also keeps that
keystroke out of its search field. In the exported starter, **Use light** moves
to **Display name**, while **Cancel** returns to **Choose light** if it had focus.


This is an in-game modal stack, not a set of independent desktop windows or concurrent modeless panels. Install the separate interoperability fixture and run `/stickinterop windows` to try moving/resizing Signal Workbench, entering a draft, opening its inspector, and stacking a discard confirmation.

## Inventory chrome

```java
StickUi.openWindow(screenDefinition, controller,
    StickUi.WindowOptions.inventory(266, 132, 214, 105));
```

This opt-in preset uses a 15-pixel title bar, a shorter resize footer, and a light pixel bevel drawn in-game. It only changes window chrome; give the screen its own styling and layout. For clean pixel lettering on light panels, add `text-shadow: none` to text rules. The existing glass preset remains the default for existing callers. In the fixture, `/stickinterop windows` now opens the compact inventory workbench; `/stickinterop windows glass` opens the previous glass layout for comparison.
