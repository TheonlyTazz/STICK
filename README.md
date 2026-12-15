# STICK

**Styles, Templates & In-game Component Kit** is a Java UI library mod for **Minecraft 26.1.2**, **NeoForge 26.1.2.130**, and **Java 25**. Write layouts like Twig or Blade, theme them with real SCSS, and connect them to explicit Java state and actions. Minecraft renders the widgets; there is no embedded browser or player-side Sass compiler.

## Try the packaged mod

Put `stick-<version>.jar` in the matching NeoForge instance's `mods` folder. Load a world and run **`/stick demo`**. The client command does not need server permissions. Select a registry item, type `@gap`, then choose **Save alias**. In the results, use up/down or Home/End to move focus and scroll, and Enter to choose the focused item. Tab and Shift+Tab move between controls and scroll them into view when possible. The preview uses a native Minecraft item stack. The demo writes a local `config/stick/demo-aliases.txt` file; it does not install ICON, intercept chat, or affect server state.

## Write a screen

1. Place `<path>.stick` and compiled `<path>.css` under `assets/<modid>/stick/`. Reference the assets as `modid:<path>` without file extensions.
2. In client code, call `StickUi.open(Definition, Controller)`. The definition selects a template and stylesheet. The controller supplies a snapshot of safe Java values, allowlisted writable model names, and named actions. Supply the fourth controller map to register custom renderers under namespaced IDs.
3. Put keys on interactive controls to preserve their native input instance across rerenders. Set a text field's `model` to a registered writer and bind its `value` to the corresponding snapshot property. Use `StickUi.refresh(screen)` on the client thread if external state changes.
4. For a real inventory or machine, mount the same template engine on a native menu with [`StickContainerScreen`](docs/native-menus.md). The server still owns slot rules and privileged actions. Hiding a button never enforces permissions.

For one clean download, build `./gradlew starterKitZip`. Unzip it and open
`START-HERE.md`: both independent starter projects already contain the exact
STICK runtime and reject an accidental JAR mismatch before game setup.

The [starter project](starter/README.md) compiles against the packaged STICK JAR.
Build its standalone download with `./gradlew starterZip`. Both starter ZIPs
land in `build/distributions/` and include the Gradle wrapper, not the runtime.
Use the STICK runtime JAR from the same release in each extracted project's
`libs/` folder. The client starter uses the
opt-in [Stone kit](docs/stone-kit.md), so you can ship the first screen without
writing CSS. From the extracted starter, `./gradlew runClient` opens a dev
client: join a world, run `/stickstarter preview`, and switch between empty,
edited, and invalid samples. Edit the source template while the screen is
open. See [authoring diagnostics](docs/authoring-diagnostics.md) for the
matching offline controller check, editor completions, and API catalogue.
Then select **Choose light** to try the
[second-screen recipe](starter/PICKER.md): filter items, confirm or cancel the
choice, and return to the same draft. The picker also runs on its own with
`/stickstarter picker`.

For a first server-owned inventory, use the separate
[Amethyst Tray starter](menu-starter/README.md). It has a real native slot,
shift-click handling and a test for returning stacks on close. Package it
with `./gradlew menuStarterZip`.
Before sharing either ZIP, run the [standalone release check](docs/starter-acceptance.md).

The standalone interop fixture also includes **`/stickresonator`** for native
slots and server synchronization, and **`/stickinterop dossier`** for a
[searchable item showcase](docs/ARTIFACT_DOSSIER.md).

```twig
{% extends "example:settings" %}
{% block content %}
  <text-field key="name" model="name" value="{{ name }}" label="Name" />
  {% if name %}
    <button class="primary" key="save" action="save">Save</button>
  {% endif %}
{% endblock %}
```

See the bundled [alias editor](src/main/resources/assets/stick/stick/demo/alias.stick) and [Java controller](src/main/java/dev/stick/client/StickClient.java) for complete working examples. The template syntax is a subset inspired by Twig and Blade; arbitrary PHP/Twig/Laravel templates are not compatible.

### Import a widget macro library

A dedicated library such as `example:controls` may export multiple explicit widget factories:

```twig
{% macro button(key, action, title = 'Apply', disabled = false) %}
  <button key="{{ key }}" action="{{ action }}" disabled="{{ disabled }}">{{ title }}</button>
{% endmacro %}
```

Open an independent template with a literal namespace import before markup (after `extends`, if used):

```twig
{% import 'example:controls' as ui %}
<panel>
  {{ ui.button('save', 'save', title: 'Apply settings', disabled: not canSave) }}
</panel>
```

The macro gets only its arguments, not the caller's model or imports. Named arguments follow positional arguments. A declared scalar default applies only to omitted inputs, not null. The rendered output must be complete sibling widgets inside a parent widget, not loose text, an attribute value, or a filterable HTML string. Original interpolation remains escaped. Macro names are literal, libraries may have up to 32 macros and 16 imports, and imports are cyclically checked. The independent settings screen and hero share one macro library for their native actions.

#### Selective imports and variadic macros

Import specific exports before markup; the local alias defaults to the export's name. Multiple exports can share one directive. Aliases cannot collide with other imports in the same file. Lint checks that selected exports exist even if no call uses them.

```twig
{% from 'example:controls' import button as control, badges %}
<panel>
  {{ control('save', 'save', title: 'Apply settings') }}
  {{ badges('Available', 'Copper', 'Iron', 'Gold') }}
</panel>
```

The example library can include:

```twig
{% macro badges(title, ...labels) %}
  <text>{{ title }}</text>
  {% for label in labels %}
    <text class="badge">{{ label }}</text>
  {% endfor %}
{% endmacro %}
```

A final `...name` captures extra positional arguments in order, as an empty list when none were supplied. It cannot have a default or be filled as a named argument. Calls still accept up to 16 total arguments; each selected name counts toward the 16-import limit. Direct calls follow the same child-content and scope rules as namespaced calls.

### Reusable components

Pass named data into a reusable widget fragment with `include … with … only`. The fragment cannot read the caller’s other bindings. This follows [Twig’s explicit include scope](https://twig.symfony.com/doc/3.x/tags/include.html) without adding arbitrary template callbacks.

```twig
{% include "example:item-row" with {item: row, selectedId: selection.id} only %}
```

Use `{% include 'example:optional/details' ignore missing with data only %}` for a deliberately optional fragment. Like [Twig](https://twig.symfony.com/doc/3.x/tags/include.html), this skips only an absent target. A present fragment still must parse and its required dependencies must exist. In development mode a newly created optional fragment is detected without editing its caller. A literal list such as `{% include ['theme:details', 'example:details'] %}` tries each entry in order. STICK does not fall back after finding a broken template, and lint still checks all present candidates.

A fragment can use `{% set picked = item.id == selectedId %}` to name a derived value. Simple assignments are local to the current STICK render sequence, so loop iterations, branches, includes, and block bodies cannot write back into the caller. Map literals can use named or quoted keys. All values remain escaped or bound as data.

You can unpack named fields of a controller map in one assignment:
`{% set {label: shelfTitle, blocked, 'registry-id': itemId} = selectedShelf %}`.
Like [Twig's map destructuring](https://twig.symfony.com/doc/3.x/templates.html#object-destructuring),
bare keys become local names and `key: name` renames a field. In STICK this
works only in a `set` tag and only with data maps, not objects or methods.
The map is evaluated once. Absent keys become defined nulls, matching ordinary
`set`. Use `selectedShelf ?? {}` for an optional map. Up to 16 distinct
names are allowed; nested patterns, defaults inside the pattern, and
assignment expressions are not supported.

An overriding block may use [`{{ parent() }}`](https://twig.symfony.com/doc/3.x/functions/parent.html) as a standalone insertion to preserve its inherited contents and add to them. It follows the nearest block in the inheritance chain, not necessarily the root layout. Normal model data still renders as text or typed attributes, never as new markup. The shelf map uses this to add its instructions without duplicating the base workbench heading.

For inline labels you can trim adjacent **literal** whitespace with Twig-style delimiters: `{{- value -}}` trims spaces and line breaks; `{{~ value ~}}` trims only spaces and tabs. Both modifiers also work on statement and comment delimiters. They never trim whitespace inside a value supplied by the view model.

### Local variable blocks

Use a [Twig-style `with` block](https://twig.symfony.com/doc/3.x/tags/with.html) to keep temporary bindings local without creating a separate file. `{% with %}` creates an inner scope. `{% with {label: row.name} only %}` evaluates the map in the caller, then exposes only those bindings to the body until `{% endwith %}`. Templates inside the block still go through dependency linting. All values remain escaped data.

### Reusable fragments with declared inputs

A shared fragment can start with `{% inputs label, selected %}` before any markup. Call it with `{% include 'my_mod:choice' with {label: row.name, selected: row.active} %}`. Declare up to 16 names. Names are required unless they have an explicit scalar default, as in `{% inputs label = 'Choose an item', selected = false %}`. This form is always isolated, even without `only`. Missing required keys and extra keys fail at the include site. Defaults apply only to omitted keys; passing null, false, zero or empty text never triggers a default. If every input has a default, the caller may omit `with` entirely. For an ordered fallback, the first available fragment must satisfy its input contract. The offline linter checks literal map keys against every installed fallback, even inside branches that do not run. For a map supplied by the controller, validation happens when the screen renders. A fragment declaring inputs cannot extend a layout or be extended. Existing includes without a declaration retain their existing scoping.

### Reusable layouts with named slots

A slot is a region of markup inside an input-bound fragment. Declare it once with a default, then supply a named fill at each call site when you need different widgets. This is STICK's bounded counterpart to [Twig's embedded layouts](https://twig.symfony.com/doc/3.x/tags/embed.html).

```twig
{# my_mod:card #}
{% inputs title, choice = 'west' %}
<column class="card">
  <text>{{ title }}</text>
  {% slot controls %}<text>No controls available.</text>{% endslot %}
</column>
```

```twig
{% compose 'my_mod:card' with {title: 'Choose a signal', choice: 'east'} %}
  {% fill controls %}
    <button key="pick-east" action="select" arg="{{ choice }}">East</button>
  {% endfill %}
{% endcompose %}
```

The fill sees the fragment's declared inputs and its local bindings at the slot, not the calling screen's variables. Only a literal resource ID is accepted. An omitted fill uses its default; an explicitly empty fill renders nothing. The normal `include` tag renders defaults. The linter checks input maps with literal keys, unknown or duplicate names, and dependencies in fills and defaults, even in inactive branches. A fragment supports up to 16 slots and cannot declare another slot inside a slot or fill. Use `{% inputs %}` for a layout that accepts no model data. Use `{% slot controls required %}{% endslot %}` when the caller must explicitly supply the region: ordinary includes and compositions missing that fill fail, even if the main template would not execute that call. A consciously empty fill is allowed. Each call is isolated. Use distinct widget keys for repeated interactive instances, and register their actions in the Java controller as usual.


The shelf map demo uses one `status-label.stick` for its header, live shelf status, and both totals. It is a runnable example of reusing appearance and logic without sharing controller state.

This gives native widget fragments the explicit-argument behavior of [Twig macros](https://twig.symfony.com/doc/3.x/tags/macro.html) without treating their output as executable template text.

### Keyed choice lists

Use [Twig-style keyed loops](https://twig.symfony.com/doc/3.x/tags/for.html) to turn a controller map into stable widgets without copying each key into its value:

```twig
{% for itemId, label in choices %}
  <button key="{{ itemId }}" action="select" arg="{{ itemId }}">{{ label }}</button>
{% else %}
  <text>No matching items</text>
{% endfor %}
```

Join scalar text inside expressions with `~`, for example `{{ 'Signal: ' ~ name ~ ' / ' ~ range }}`. Filters bind first, so use parentheses to filter the whole result. Numbers and booleans use ordinary display text, missing/null contribute nothing, and lists/maps must be selected or joined explicitly. The result remains escaped data and uses the render's bounded text budget. This is separate from the whitespace trim markers at tag delimiters.

STICK iterates map entries in the order supplied by Java (use `LinkedHashMap` when order matters). A one-name loop yields values; two names give the string map key or zero-based list index first. `loop.revindex` and `loop.revindex0` count down from the end. Use a domain key rather than a list index for widget identity when rows can move. Both loop bindings stay local to the loop. Use a list literal and [Twig-style cycle](https://twig.symfony.com/doc/3.x/functions/cycle.html) for presentation patterns such as `class="{{ cycle(['stripe-a', 'stripe-b'], loop.index0) }}"`. The list must be nonempty and the position a nonnegative whole number. `loop.parent.loop.index` reads the outer iteration number for grouped lists. Unlike Twig’s full parent context, STICK exposes only engine-created loop metadata, and isolated blocks need an explicit binding to carry it across.

Use [`slice`](https://twig.symfony.com/doc/3.x/filters/slice.html) for a bounded page or preview: `rows | slice(offset, 12)`. Starts are zero-based; negative starts count back from the end. Omit length (or pass null) to take the rest, or pass a negative length to omit entries at the end. STICK always preserves ordered map keys, and text slices count Unicode code points. A missing input produces an empty list. Collection slices are independent immutable results.

The alias demo pages the full registry search instead of truncating it. It reports the real matching range, keeps the selected item while you refine a search, and only sends one page of rows to the template. The live search and page navigation are controller actions, while STICK handles declarative button state and focus.

For explicit null checks use [`is same as`](https://twig.symfony.com/doc/3.x/tests/sameas.html) (or `===`): `selection is same as(null)` is true for a supplied null, not an absent binding. Use `is not same as` or `!==` for the inverse. STICK keeps the existing `==`/ `!=` behavior, where missing and null match. Strict comparisons do not coerce strings, booleans or numbers. Numbers share one decimal type and compare by value; collections match only when they are the same value instance within a render.

### Keyboard form submission

Opt a text field into Enter by adding `submit="save"`, where `save` is the explicit key of a native button on the same screen. Plain Enter and keypad Enter activate that button only while both controls are visible and enabled. A missing, hidden or disabled target does nothing. Repeats while Enter is held do not resubmit. The latest view is evaluated first, and Java still owns validation and the registered action. The alias demo wires Enter from the alias field to Save; the item search field does not submit. Unstyled disabled controls use a distinct, readable fallback palette. Authored CSS, including `:disabled` rules, still controls any colors you explicitly set.

For a controller-owned toggle, bind a button's `checked` value to a boolean such as `checked="{{ showIds }}"`. The button's registered action still owns the change. STICK exposes `:checked` for styles, provides a distinct default appearance, and adds the localized On/Off state to Minecraft's button narration when `checked` is present. The alias demo's ID display control is an example; switching it does not change item identity or the search.

### Containment tests

Use [`in` and `not in`](https://twig.symfony.com/doc/3.x/templates.html#containment-operators) for checks such as `itemId in allowedItems`. This checks list elements, map values, or a case-sensitive text substring. For map keys, use `itemId in (items | keys)`. STICK doesn't use PHP coercion: text, booleans and numbers don't match each other, and text containment requires a text needle. Numeric decimals of the same value compare equal. Missing collections have no members. The tests inform UI state, not server permissions.

Use literal [`starts with` and `ends with`](https://twig.symfony.com/doc/3.x/templates.html#containment-operators) for cases such as `itemId starts with 'minecraft:'` or `itemId ends with '_slab'`. Both are case-sensitive, require text on both sides, and return false for missing or non-text operands. They do not interpret regular expressions.

### Collection filters

`choices | keys` returns the ordered map keys or zero-based list indices. `defaults | merge(overrides)` makes a shallow copy: two maps preserve the first map's key order and use the second map's values for matching keys; two lists concatenate. The inputs are unchanged. Mixed types are rejected, and both filters share a per-render collection limit. See Twig's [keys](https://twig.symfony.com/doc/3.x/filters/keys.html) and [merge](https://twig.symfony.com/doc/3.x/filters/merge.html).

[`first`](https://twig.symfony.com/doc/3.x/filters/first.html) and [`last`](https://twig.symfony.com/doc/3.x/filters/last.html) pick an endpoint of a list, an ordered map's values, or text (one Unicode code point). An empty input has no endpoint, so `(choices | first) ?? 'No match'` can supply a label. A present null value is still defined.

Use [`reverse`](https://twig.symfony.com/doc/3.x/filters/reverse.html) to display
newest-first history without changing the Java model. STICK always retains ordered
map keys (including numeric-looking string IDs); list positions are reassigned.
Text is reversed by Unicode code point, and [`length`](https://twig.symfony.com/doc/3.x/filters/length.html)
counts code points rather than UTF-16 units. Neither counts user-perceived
graphemes or measures visual width. A missing or null value has no reversed
result. Reversal and text counting use the existing render limits.

```twig
{% for id, entry in history | reverse | slice(0, 8) %}
  <button key="{{ id }}" action="{{ entry.action }}">{{ entry.label }}</button>
{% endfor %}
```

Use [`join`](https://twig.symfony.com/doc/3.x/filters/join.html) for short summaries and tooltips: `materials | join(', ', ' and ')` uses a different last separator. Lists and maps join their values in order; an empty input or null produces no text. Nested collections are not implicitly converted to text. Derived text is bounded per screen render and escaped before it can enter markup.

Use [`round`](https://twig.symfony.com/doc/3.x/filters/round.html) for values that
should remain numeric: `elapsed | round(1)` rounds to the nearest tenth, and
`usage | round(0, 'ceil')` rounds up to a whole number. A precision from -12
through 12 is supported; available modes are `common` (ties away from zero),
`ceil`, and `floor`. Use `format_number` instead when you need localized text
with a fixed number of digits.

Use [`trim`](https://twig.symfony.com/doc/3.x/filters/trim.html) to clean up
display labels. `label | trim` removes Java whitespace from both ends;
`label | trim('🧱- ', 'right')` strips a literal set of characters from the
right edge only. Use `null` as the first argument to keep whitespace rules
with a custom side (`left`, `right`, or `both`). The mask is a set of Unicode
code points, not a regex or a range. It never removes characters in the middle.

Use [`split`](https://twig.symfony.com/doc/3.x/filters/split.html) to turn controller text
into display rows: `tags | split(',') | map(tag => tag | trim) | filter(tag => tag is not empty)`.
The separator is literal text, not a regular expression. Without a limit, empty
fields are preserved. A positive limit puts the remainder in the final field,
zero acts as one, and a negative limit drops that many fields from the end.
An empty separator makes Unicode code-point chunks with a positive width
(default one). Missing or null input produces an empty list. STICK does not
coerce numbers to text, limits separators to 64 UTF-16 units, and charges
text and intermediate fields to the render budget. The results are still data.

Use [`column`](https://twig.symfony.com/doc/3.x/filters/column.html) to pull one
field out of controller rows without an arrow expression. For example,
`recipeRows | column('itemId') | join(', ')` creates a short ingredient tooltip.
The result is a list in the original row order, including for keyed maps.
Rows without the exact key (including non-map rows) are skipped; explicit null,
false, zero, and empty values are retained. The field name is a literal map key,
not a path or Java property, and is limited to 256 UTF-16 units. Missing or null
input is an empty list. Keep the original keyed rows for interactive widgets
that depend on stable action IDs rather than relying on projected list positions.

Use [`replace`](https://twig.symfony.com/doc/3.x/filters/replace.html) to fill named placeholders in a display label: `caption | replace({'{item}': item.name, '{count}': count})`. Pass text and a map of literal placeholders to scalar values. Longer overlapping placeholders win regardless of map order. Replacements are not scanned again, and the result remains escaped text, not markup. STICK caps this at 32 placeholders of 1–64 characters each, 4096 input characters, and a shared per-render work and output budget.

For letter tiles or text effects, [Twig-style text loops](https://twig.symfony.com/doc/3.x/tags/for.html#iterating-over-a-string) also accept a string: `{% for i, letter in title %}<text key="{{ i }}">{{ letter }}</text>{% else %}<text>Untitled</text>{% endfor %}`. A text loop yields one Unicode code point per iteration (not one grapheme cluster), with zero-based keys and the same loop metadata as a list. A blank string of length zero takes the `else` branch. Text remains a scalar for `is iterable`, and whitespace is not dropped. Iteration is subject to the render budgets.

An optional model binding can use `{{ caption ?? 'Untitled' }}`. This replaces missing or null values without replacing `false`, zero, or empty text. `is defined` tests whether a binding exists, even when its value is null. Use `is empty` or `is iterable` to distinguish a supplied list or map from missing or scalar data. Zero and whitespace-only strings are not empty. Use parentheses around fallbacks mixed with boolean expressions if you share templates with older Twig versions; STICK follows the [lower precedence documented for Twig 4](https://twig.symfony.com/doc/3.x/operators_precedence.html).

For one inline label or attribute, use a [conditional expression](https://twig.symfony.com/doc/3.x/templates.html#other-operators): `selected ? 'active' : 'muted'`. STICK requires both branches, only evaluates the chosen one, and binds it below `??`. Parenthesize nested conditionals for clarity. Use an `if` block when the structure, not just a value, should change.

For CI or editor integrations, run `java -cp stick.jar dev.stick.tool.UiLint --json path/to/assets [dependency/assets ...]` with the packaged JAR. The versioned JSON report includes each problematic asset, the reason, and the originating resource ID and one-based location when known. A report containing problems exits with code 1. Style locations refer to the compiled CSS; the tool does not render data-dependent markup. Omit `--json` for the readable command-line output.

Expression errors point to the offending token, including multiline expressions and directives in included files. Malformed widget markup in an included fragment reports the originating template, line and column when it can be mapped to the reported token. A failed development reload keeps the last good UI and shows the diagnostic in-game.

On a text field, `field-error="{{ fieldError }}"` exposes `:invalid` while the message is nonblank and adds it to the native narration label without replacing the label. Use an optional `field-error-key` with a readable fallback and up to four `field-error-arg-*` values to localize it. An empty error clears the state; if generated by a template, omit the key when there is no error. It does not validate values or disable Apply automatically. The controller still owns those decisions, and the template should render a readable inline error alongside the field.

For live status or validation text, set `wrap="true" max-lines="2" reserve-lines="2"` on the text widget. It keeps two lines of space even when empty and draws only actual content. The reserve must fit within the line cap; the active font and UI scale determine the height. An explicit CSS height still takes precedence.

Java controllers may call `StickUi.requestFocus(screen, "authored-key")` from an explicit action. It queues a one-shot request on the current client screen, resolves after the view updates, and can reveal a reachable control within authored scroll lists. It is not a template attribute and never activates the widget. If the key is absent or the target is disabled or cannot be revealed, the request expires. The optional settings demo uses a **Review errors** button rather than moving focus as the player types. Use the three-argument version with an authored ancestor key to reveal a whole field row, including its label and error, when the region fits. It falls back to the control alone for oversized, unrelated or unavailable regions.

For a form with several possible errors, a controller can set its error messages,
then call `StickUi.requestFirstInvalidFieldFocus(screen)` after an explicit Apply
or Review action. As in [Twig conditionals](https://twig.symfony.com/doc/3.x/tags/if.html),
validation state controls what the template presents; native focus is a separate
one-shot request. It uses the freshly rendered text fields' nonblank
`field-error` values, skips disabled or unreachable inputs, and follows template
order. It does not evaluate form rules or save anything. The Lantern starter
shows the pattern without moving focus while typing.

Native visual styling supports `border-radius: 0px` through `12px` for fills, borders and focus outlines. The radius is capped by the available box. It does not change hit areas or clip child content. The root's `backdrop-color` and regular color alpha values can expose more or less of the world behind the screen. `font-family: namespace:font_id` selects a native resource font for text and button captions and measures wrapping with it. Live edit boxes still use Minecraft's input font so caret/selection metrics remain consistent.

Demo a native landing banner with **`/stickinterop hero`**. The optional paint preset `background-motion: aurora` uses `motion-color` and `motion-period` (4000–20000ms); set `background-motion: none` for no animation. It never moves layout or click targets. Toggle motion on the demo, or use **Mods → STICK → Config → Still → Apply** to keep STICK backgrounds still without restarting. The config menu uses STICK’s own Stone window. Choose **Preview** to check either draft mode without saving it. The sample is isolated from other screens and honors the launch override. Cancel, Escape, and the window close button discard the draft. This is a local client preference. The Java launch option `-Dstick.reducedMotion=true` still forces static effects even when the setting is off. Browser `@keyframes`, arbitrary transforms, and OS motion-preference detection are not implemented.

### Template and style contracts

- Templates support includes, inheritance/blocks, escaped interpolation, conditionals, loops with stable row keys, property/index lookup, and a small set of explicit filters. Values cannot create markup or invoke Java. The engine rejects external XML declarations and imposes size, depth, and evaluation limits.
- Built-in widgets: screen/panel, row/column, text, text field, range field, button, item icon, scroll list and spacer. `widget` embeds a registered Java renderer and can expose a named activation action. Buttons and text fields use Minecraft focus, editing and narration.
- The CSS parser supports tag, class and ID selectors, descendant/child selectors, and basic states, with specificity and source order. The native adapter uses colors, borders, padding, gaps, logical dimensions, row alignment and clipping. It is not a browser CSS engine, and stylesheet parsing or Sass compilation never runs per frame.

## Numeric range fields

```xml
<range-field key="idle-delay" model="timeout" label="Idle delay" value="{{ timeout }}"
             min="5" max="300" step="1" suffix="s" />
```

STICK uses Minecraft’s mouse drag capture and slider narration, with a value readout that stays clear of the moving handle. Focus a range
with Tab; Left/Right moves one exact step and Home/End selects an endpoint. Normal
layout and focus styling apply to the surrounding control; it is not an HTML slider.

Bind the field to a named Java input, just like a text field. The handler receives
a plain decimal string without suffix only when the user reaches a different
step. Keep drafts and Apply/Cancel in Java; rendering never writes model values.
A model value outside the range is visually clamped, and a value between grid
points is displayed at the nearest step. Plain decimal bounds and steps support
up to six fractional digits; the range must contain 1–10,000 whole steps.
`label-key`, `help`, `help-key` and `disabled` work as with other controls. Run the
controller's [binding checks](docs/authoring-diagnostics.md) with representative
values to catch invalid range declarations before launching Minecraft.

Use `/stick range` to try integer delay, fractional pan speed, and separate draft
and applied values. It changes only an in-memory demo value. As with other
[explicit template extensions](https://twig.symfony.com/doc/3.x/advanced.html),
the view stays declarative; the data binding owns side effects, not the markup.

## Interactive custom widgets

The optional `StickUi.InteractiveWidget` interface lets a registered Java renderer translate a bounded, local pointer position into one data argument for the screen's named action. Return null for clicks that have no target. Keyboard activation retains the template's default argument, and authors can provide accessible equivalent controls alongside the custom widget.

Run **`/stick map`** for the shelf-map demo. You can click any shelf or select it through native keyboard controls in the accompanying list. The Blocked only toggle filters the list without changing the map or the selected shelf. This demo uses sample data. It showcases the STICK API and does not read or modify BEER or world state.

## Build and test

```sh
./gradlew build               # compile, package, and run executable Java checks
./gradlew runGameTestServer   # run the three native STICK world tests
./gradlew runClient           # Minecraft development client
```

Run `./gradlew lintStickUi` to validate all STICK templates and generated styles, including missing or circular includes inside inactive branches. It runs automatically with `check`. To lint another assets directory, pass `-PstickAssets=<directory>`. Like [Symfony’s Twig linter](https://symfony.com/doc/current/templates.html#linting-twig-templates), this is a preflight: model values, rendered XML and widget behavior still need render tests.

GameTest writes `build/stick-gametest.xml`. The client smoke test is separate: open the demo, type an alias, change the filter, select a real item, save, and reopen to check the persisted count.

## Test a separate consuming mod

Run `./gradlew interopJar lintStickInterop`. Install the separate `stick-interop-fixture-0.1.16.jar` alongside STICK, then use **`/stickinterop`**. The fixture supplies its own stylesheet, template, controller and custom widget from an independent mod JAR. Its template extends STICK's workbench across namespaces. The standalone fixture is not bundled inside the STICK runtime. Try **`/stickinterop modern`** for the alternate translucent two-column Signal Studio. **`/stickinterop palette`** keeps the earlier palette-only prototype; **`/stickinterop settings`** keeps the original screen. Use **`/stickinterop settings`** for the separate Java controller example: live field errors, draft versus saved values, keyboard Apply, Discard, and local persistence.

To discover what fragments a dependency exports, run `java -cp stick.jar dev.stick.tool.UiLint --contracts your/assets dependency/assets`. It emits one deterministic JSON report containing normal lint diagnostics and the valid fragment contracts. Each contract lists its source position, input names and which are required, plus the names, requirements and positions of slots. It does not expose default contents or controller data. Duplicate or invalid components are not advertised. Existing `--json` output is unchanged.

Editor integrations can use `macroImports` to resolve template-local names, following
the distinction in [Twig’s macro imports](https://twig.symfony.com/doc/3.x/tags/macro.html).
With `{% import 'kit:buttons' as ui %}`, the entry records alias `ui`, target
`kit:buttons`, and `exported: null`: look up `ui.save(…)` under macro `save` in
that target. With `{% from 'kit:buttons' import save as commit %}`, the entry
records alias `commit` and `exported: "save"`. Match the target and exported name
against `macros` for the one-based definition position and argument names.
Import entries also have a one-based directive location. The catalog is
static metadata for tools, not an installed IDE extension, and does not
advertise imports with an invalid or ambiguous library destination.

Both standalone starters expose `./gradlew exportStickContracts`. It writes
`build/stick-lint/contracts.json` without launching Minecraft or compiling the controller.
Use the report's additive `layouts` array to navigate a shared screen shell:
follow `parent.target` to the next layout, then look for the matching named
block in that resource's `blocks`. A parent-only intermediate layout still has
an entry. The `traits` array records shared block imports in source order. All
positions are one-based and point to authored directives. Like
[Twig template inheritance](https://twig.symfony.com/doc/3.x/tags/extends.html),
a layout can provide overridable defaults; the catalog lists declarations, not
which branch rendered or which block a live screen used. Invalid or ambiguous
parent/trait chains are not advertised. `lintStickSource` reports a broken parent
at its `extends` directive, including when a comment precedes it.

For other mods, pass dependency asset roots with `-PstickDependencyAssets=<paths>`, joined by your platform's path separator. The lint task resolves cross-namespace references from those roots and rejects duplicate resource IDs.

### Filter a collection before drawing it

```twig
{% for id, shelf in shelves | filter((shelf, id) => shelf.active and id in visibleIds) %}
  <button key="{{ id }}" action="selectShelf" arg="{{ id }}">{{ shelf.label }}</button>
{% else %}
  <text>No active shelves</text>
{% endfor %}
```

A predicate can read the current view model but writes no state. The second parameter, when used, is the source map key or zero-based source list index. Map keys and order are retained; lists are compacted. Loop counters reflect the filtered results. Use `map()` with the same arrow syntax to derive a presentation value for every entry, without changing its map key or list position. For example, `shelves | filter(s => s.blocked) | map(s => s.label) | join(", ")` produces a blocked-shelf summary. An absent mapping result becomes an explicit null; it does not remove a row. These arrows exist only inside `filter()` and `map()`, and every evaluated entry is charged to the render budget.

### Sort display data

`values | sort` orders scalar values, and `shelves | sort_by(shelf => shelf.label)` orders records by a derived key. Unlike Twig's sort comparator, STICK evaluates the key once per row. An optional second arrow parameter receives the source map key or zero-based list index. Keys must all be text (case-sensitive lexicographic order) or all be numbers (numeric order). Null or missing keys sort last. Ties keep their original order, map keys stay attached to their values, and lists receive new positional indexes. Sorting accepts up to 512 entries and never changes the source model. For locale-aware ordering, sort in your Java controller instead.

### Group entries into layout rows

`items | batch(3)` yields consecutive groups of up to three items. Use a nested loop inside a `<row>` and give interactive controls their own stable model keys. Sizes are whole numbers from 1 to 64. Lists use local indexes; ordered maps preserve their keys by default. To pad a short final row, pass a fill value, including explicit `null`. For maps that need padding, use `batch(3, null, false)` to return groups of values without inventing map keys.

### Localize native labels

```xml
<text text-key="mymod.workbench.title">Workbench</text>
<button key="apply" action="apply" text-key="mymod.workbench.apply">Apply</button>
<text-field key="search" model="query" label="Find item" label-key="mymod.search.label"
            placeholder="Search..." placeholder-key="mymod.search.hint" />
```

Add the keys to Minecraft's `assets/mymod/lang/en_us.json` and optional language files. STICK uses the client's language and resource-pack fallbacks; if no translation is present, the authored literal is used. For dynamic text, bind consecutive `text-arg-1` through `text-arg-4` (or `label-arg-*` / `placeholder-arg-*` for those channels). The translation and fallback can use `%s`, numbered placeholders such as `%2$s`, and `%%` for a literal percent. Arguments are inserted once as plain text, so translators can reorder them without changing application data. Malformed translations use the authored fallback. The text body is the fallback for a leaf label or button. On a button with an explicit narration `label`, use `label-key` to translate that label separately. Input values, widget keys, Java actions, and action arguments are never translated. The alias demo includes English and German labels, result counts, and save messages.

### Audit translation coverage without launching Minecraft

```sh
java -cp stick.jar dev.stick.tool.TranslationAudit de_de path/to/assets [dependency/assets ...]
```

Both exported Gradle starters also offer `./gradlew auditStickTranslations -PstickLocale=de_de`. The report is written to `build/stick-lint/translations.json`; omit the property for English. No game setup is required.

The versioned JSON report gives a source location and status for each authored `text-key`, `label-key`, `placeholder-key`, and `help-key`. A key can be present in the requested locale, covered only by a supplied `en_us` catalog, or not found in the supplied roots. It scans unexecuted branches as well as active ones. A quoted constant or a conditional with only quoted keys is inventoried without evaluating the condition. Other interpolated keys are marked dynamic, not missing; entity-encoded or invalid literal keys are marked unsupported by the audit. The report never outputs translation text or renders the view model. It only audits the supplied catalogs, not game resources, resource-pack priority, or unused keys. Missing coverage does not change the exit code; malformed catalogs, invalid roots, and exceeded limits fail. No files are modified.

### Explain an action before it runs

```xml
<button action="submit" key="submit" help="Save on this client only."
        help-key="mymod.settings.save.help">Save</button>
```

`help` supplies native Minecraft tooltip text on a button, text field, or custom widget with an action. It appears after a short hover or keyboard-focus delay, uses Minecraft's widget narration when enabled, and never fires the action. A disabled control can still explain why it's unavailable on mouse hover. `help-key` and optional `help-arg-1` through `help-arg-4` use the same formatting and fallback rules as other localized text.

### Wrap long instructions and translations

```xml
<text wrap="true" max-lines="3" text-key="mymod.workbench.help">Choose an item before applying.</text>
```

STICK wraps the resolved text at the available GUI width using Minecraft's font, not a character count. Each visible line contributes to layout, so the controls below move down instead of overlapping. The default cap is four lines; set `max-lines` from 1 to 12. Extra lines are clipped by default. For wrapped text, opt into `text-overflow: ellipsis` on its CSS selector: the last visible line gets a marker when a line cap or fixed height hides more text, if the marker fits the current Minecraft font. It does not change the template value, line count or widget geometry; unwrapped text is unchanged. Wrapping examines up to 4,096 UTF-16 units without cutting a surrogate pair. Use short, unwrapped labels on buttons. In a row without an explicit width, a wrapping label shares spare width with other flexible children instead of reserving its full unwrapped width.

## SCSS and live edits

Parent-dependent input styles work during painting. For example, `.controls:focus-within button` can highlight a group when one child has native focus, while `.controls:hover button` applies as the cursor crosses the group. These styles affect painting, not widget measurement or hitboxes. Horizontal rows honor each child's minimum and maximum width and share spare space between flexible children. If declared minimums cannot fit, later content is clipped to the available space.

### Make scrollable lists discoverable

Add `scrollbar="true"` to a `<scroll-list>` to reserve a narrow gutter. The thumb appears only when there is overflow, tracks wheel and keyboard movement, and can be dragged or repositioned by clicking the track. The gutter stays reserved when a filter leaves fewer items, so the results do not shift sideways. It is not a Tab stop; keyboard focus still moves directly among controls. Page Up and Page Down move about one viewport while keeping the same column when possible. Navigation never activates an action. Narrow lists without room for the gutter keep their original layout.

For multi-column button lists, set `navigation="grid"` on the `<scroll-list>`.
Use [Twig-style `batch(...)`](https://twig.symfony.com/doc/3.x/filters/batch.html)
to build rows when the controller supplies a flat list. Row grouping stays
in the template; focus movement and activation remain native to Minecraft.
Plain Left/Right moves within the current row without wrapping. Up/Down
prefers the same column, then the closest available row when the column has
no reachable button. Disabled buttons are skipped and clipped rows scroll
into view when possible. Tab order, Home/End, and Page Up/Down keep their
existing behavior. Arrows move focus only; Enter activates. Text field,
slider, native inventory, and window shortcuts are unchanged. Try it in
`/stick map`. This native behavior is informed by the
[APG layout grid pattern](https://www.w3.org/WAI/ARIA/apg/patterns/grid/);
it does not implement web ARIA roles.

### Keep window actions visible

Use one `scroll-list` with `height: fill` between fixed header and footer
siblings in a native window. Only the list shrinks when there is enough room
for the surrounding controls. See the [compact window pattern](docs/windows.md#keep-actions-visible-in-compact-windows)
and try it in the exported starter's modal light picker.

### Test against a downstream screen

Use the [IDLE compatibility check](docs/idle-compatibility.md) to build the preview
against a candidate runtime without altering the IDLE checkout. It covers the
optional dependency in both build modes and documents a live keyboard/window test.

### Keep focus distinct from selection

```scss
.choice:selected { background-color: #514024; border-color: #ffd78f; }
.choice:focus { focus-ring-color: #8af3ec; }
```

`focus-ring-color` is a STICK-specific property: one opaque color (or a scoped
`var()`) for the inset ring on a focused native STICK control. It does not
replace the outer border, change layout, or style native Minecraft inventory
slots. Existing styles keep their default ring unless they opt in. In
`/stick map`, the brown fill marks the selected shelf and the cyan outline shows
what Enter would activate. Both can appear together. This follows the
[focus versus selection distinction](https://www.w3.org/WAI/ARIA/apg/practices/keyboard-interface/#kbd_focus_vs_selection)
without introducing web roles into Minecraft.

### Scoped theme tokens

Set a custom property on a parent and read it from any descendant with `var()`. Tokens use case-sensitive `--names`. They follow selector specificity on the element that declares them and inherit their computed value, so a child's override does not rewrite an alias computed on its parent.

```scss
$accent: #ffce75;
.workbench { --stick-accent: #{$accent}; }
.workbench.quiet { --stick-accent: #c5bfd3; }
.workbench:focus-within { --stick-accent: #fa9d61; }
.confirm { border-color: var(--stick-accent, #c5bfd3); }
```

Only whole-property substitution is supported. Use `border-color: var(--accent)` or reference a complete border token; `1px solid var(--accent)` is not supported. A missing or cyclic token uses the optional fallback, otherwise the widget default. A present token that is the wrong type for the property also leaves the widget default. Interaction states can repaint descendants without changing layout or hit targets. Sass variables remain build-time; use interpolation to assign them to CSS tokens.

Run `npm ci` once for tooling, then `npm run styles` to compile the checked-in demo SCSS and `npm run styles:check` to detect stale packaged CSS. No Node tooling is required to build from the checked-in generated assets or to run the mod. See [the style tooling guide](tools/STYLES.md).

For live template and CSS edits, run `./gradlew runClient -PstickDevResources=<directory>`. Use the layout `<directory>/stick/demo/alias.css` (and `alias.stick`, if overriding the template). STICK checks those files while the screen is open. Use the same keys to retain typed text and focus; invalid edits display a diagnostic and leave the last valid screen active. If an edit introduces a missing include, creating that file alone now retries the reload. Use **Reload theme** to request a refresh manually.

See [components and structured fragments](docs/components-and-fragments.md) for declarative component tags, shared blocks, and standalone native widget fragments.

Use the [native windows guide](docs/windows.md) to add movable screens, resizing, and nested modals.

Give each changing scroll list and its interactive rows stable, authored keys.
After a keyboard-driven view update, STICK keeps the same focused control in
reach if the same keyed list still contains it and it can fit. Replacing the list
key does not scroll the old focus into view; mouse scrolling and explicit focus requests still win.
If the focused action is removed or disabled, STICK tries the next previously
enabled keyed action in the same list, then the nearest preceding one. New
rows and other lists do not take focus. Focus recovery never runs the action,
and an Enter or Space held during the change must be released before it can
activate the replacement.


Help authored with `help` or `help-key` uses Minecraft's tooltip appearance
beside the panel. It is still narrated on keyboard focus. A very small viewport
can suppress the visual tooltip rather than covering controls; do not put
essential instructions only in help text. A text-only button that runs out of
room shows an ellipsis where it fits. If no help is authored, its full caption
uses the same delayed visual tooltip on hover or keyboard focus when space
allows. The native narration label is not shortened or repeated. Item icons and real inventory slots
keep vanilla tooltip behavior.

### In-game developer inspector

Start with `./gradlew runClient -PstickInspector`, add `-Dstick.inspector=true` to client JVM arguments, or use the existing development resource watcher. On a STICK screen **F8** toggles the read-only overlay. Point at a widget to see its template resource and authored opening tag, current resolved CSS (including active pseudo-states), GUI geometry, scroll clipping and input eligibility. **Ctrl+click** pins an exact widget without activating it. **F7** switches between the pointer and the native control receiving keyboard focus. In focus mode, Tab and Shift+Tab inspect each focused control without moving the mouse; the compact summary shows when nothing is focused. Use F10 for CSS details; the overlay tries to stay clear of the focused control. **F9** pins/unpins the current snapshot from the keyboard, and **F10** cycles property pages. The overlay leaves ordinary input alone and never reads controller values or sends a packet. Synthetic widgets without a source line show their template identifier. Tab position is one-based and reflects enabled controls in authored order; a clipped control may need scrolling before it can receive input.
