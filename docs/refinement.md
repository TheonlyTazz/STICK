# STICK refinement log

## Reusable template fragments

STICK's first refinement adopts the useful part of [Twig's include-only contract](https://twig.symfony.com/doc/3.x/tags/include.html): pass explicit named inputs and do not inherit everything the caller happened to have in scope. Inline map literals can also pass nested data. The alias demo now reuses an isolated item-row component and isolates the edit fields.

[Simple assignments](https://twig.symfony.com/doc/3.x/tags/set.html) name derived values. In STICK they stay inside the current render sequence; assignments in a child sequence do not write back through the parent. Render sequences that do not assign values do not allocate a new local variable frame. Templates still cannot call arbitrary Java methods, add attributes by interpolating data, or invoke new actions without controller registration.

## Optional data and source diagnostics

- A [Twig-style defined test](https://twig.symfony.com/doc/3.x/tests/defined.html) now distinguishes an absent key from an explicit null, including across nested map fields and list indices. Use right-associative `??` for fallback only on missing/null; keep valid false, zero and empty values.
- Rendered markup errors now map the parser's position to the source fragment, including an override block or a repeated include. Mapping adds one bounded span per output chunk and only scans rendered text when there is an error. The client keeps the last-good interface and wraps diagnostic text rather than clipping it to one line.

## Match caching

A stylesheet now reuses immutable cascade results for repeated native widget paths, including selector-relevant state. The cache is revision-local, synchronized, capped at 512, and skips oversized paths. A local repeat-lookup fixture (102 rules, 48 repeating paths) produced identical values with and without caching. Run `dev.stick.style.StyleTiming` for an optional comparison; it is not an in-game FPS result.

## Native list navigation

The result list supports Up/Down and Home/End from a focused row, including rows off screen. Focus follows the destination, scrolls it into view, and skips disabled controls. Wheel scrolling falls through to the outer screen at either edge of a nested list. Navigation does not intercept editing keys while a text field is focused. Explicit visible focus rings distinguish keyboard focus from selection.

## Interactive mod-owned widgets

The new client contract lets a registered renderer provide hit testing in widget-local coordinates and return one bounded argument to a named Java action. STICK clips the paint pass; unregistered actions remain invalid. The shelf-map sample demonstrates a graphical surface and equivalent keyboard-reachable native controls, using simulated shelf data rather than altering the current world.

## Offline UI lint

Gradle `lintStickUi` checks source template syntax and static include/extends graphs, plus generated CSS. Dependencies in inactive branches are visited and cycles fail the check. The linter needs only the asset directory and no Minecraft instance, and does not replace render-time data/markup validation or in-game behavior tests.

## Extending existing blocks

An overriding block can insert its immediate inherited version with `{{ parent() }}`. Multi-level and nested block compositions retain the normal expansion limits and escaped data bindings. The shelf map extends a reusable workbench layout and appends its usage line without replacing the base header.

## Recover when a missing include is created

The development watcher records dependency reads that failed as well as assets in the last good revision. It compares bounded content signatures, including whether each file was readable; creating a missing include triggers a retry without editing the original screen again. Failed dependency keys are cleared on a successful revision.

## Whitespace control

Template writers can trim adjacent literal whitespace with `-` and preserve line boundaries with `~`. This remains explicit: ordinary delimiters retain literal spacing, and values supplied by the controller are not trimmed. Coverage includes conditional tags, comments, negative numbers, and source diagnostics after CRLF trimming.

## Independent mod API proof

The `interop` fixture compiles against the packaged STICK JAR and ships as a separate optional mod. It exercises cross-namespace inheritance and an external registered Java controller and widget. Multi-root build lint can validate this graph before running the client and rejects ambiguous duplicate resources rather than depending on directory order.

## Keyed loops and local scopes

Alpha.10 adds [Twig-style keyed loops](https://twig.symfony.com/doc/3.x/tags/for.html) over STICK's bounded data maps and lists. A map key can become a widget ID and an action argument directly; the Java model no longer needs to duplicate it inside every record. NeoForge's keyed-world test removes an earlier registry item and checks that the remaining widget keeps its ID.

Alpha.11 adds [local `with` scopes](https://twig.symfony.com/doc/3.x/tags/with.html), including `only` for explicitly passed bindings. The standalone signal-console fixture combines the two by generating its native buttons from its own map inside an isolated block. STICK remains a data-only UI DSL, not a way to run arbitrary Twig/PHP or Java methods.

Alpha.12 adds explicit [empty](https://twig.symfony.com/doc/3.x/tests/empty.html) and [iterable](https://twig.symfony.com/doc/3.x/tests/iterable.html) tests for the bounded STICK data types, with `is not` support. A model can render different messages for “loaded with no results” and “not available.” The runtime recognizes lists and maps only; it does not call arbitrary Java objects to test them. Numeric zero is not empty.

## Derived collections and native interaction

- Alpha.13 adds bounded `keys` and `merge` filters, with ordered keys, immutable results, and one shared collection budget across the whole screen. Labels can override presentation without changing the order or identity of world choices.
- Alpha.14 separates author-supplied widget keys from generated tree paths. The interop fixture deliberately uses the same text as two different identities to verify that the grid and Reset keep separate click and focus behavior.
- Alpha.15 tracks native input styles through ancestor paths. The cascade supports `:focus-within` and respects ancestor hover. Static stylesheets do not build a live selector path. Focus-to-box lookup uses existing installed controls rather than rescanning the view each frame.

## More data filters and faster cold cascades

Alpha.16 adds `first` and `last` without copying ordered maps. Alpha.17 adds a bounded `join` filter for readable screen labels, including an alternate final separator. Both preserve the data-only template model.

Alpha.18 reuses two lazy selector-work rows per uncached cascade, skips impossible selector prefixes, and avoids matching-token iterator allocations. The synthetic `dev.stick.style.StyleAllocation` fixture uses 180 nested rules and a 14-element path. On the same Java 25 runtime the median allocation per uncached resolve went from 105,576 to 768 bytes, and the 8,000-resolve batch from roughly 499 to 210 ms. Both runs produced the same styles; these are fixture results, not in-game FPS.

## Predictable row widths

Alpha.19 honors individual min/max widths in horizontal rows. Fixed widths are clamped, flexible widths start at their minimum, and extra space goes to other flexible controls when a child hits its cap. If the combined minimums do not fit, later content is clipped. Verification includes 512 comparisons against a pixel-by-pixel allocator and a native 800×480 window with three correctly capped buttons and keyboard activation.

## Optional composition and nested lists

Alpha.20 adds Twig-style `include … ignore missing`. The client watches absence as a stable asset state, so optional add-ons can appear and disappear without editing the screen template or losing selection. The live fixture verified both transitions.

Alpha.21 adds ordered literal include candidates. Missing variants fall through, broken existing variants fail, and offline lint still checks every present candidate. This supports a theme override without turning runtime model data into asset paths.

Alpha.22 lets a nested list refer to its enclosing loop's counters with `loop.parent.loop`. STICK exposes only engine-created iteration metadata, not arbitrary surrounding data, and isolated scopes hide that metadata unless explicitly passed.

Alpha.23 adds bounded list literals and Twig-style `cycle(list, position)`. Native registry-derived button rows use it to pick alternating CSS classes without changing their stable action keys.

## Next candidates

1. **Small windows and scaling:** expand in-game regression coverage across GUI scales, including long labels and dropdown-style controls.
2. **Template diagnostics:** move from best-effort SAX token mapping to structured diagnostics accessible to developer tooling.
3. **Template list ergonomics:** compare Twig’s endpoint filters and fallbacks while retaining STICK’s missing/null distinctions.
4. **Library adoption:** integrate the measured API with an external mod such as BEER, preserving the mod’s own authority and runtime data.

### Alpha.40: Focus follows the control, not the current viewport

[Twig partials](https://twig.symfony.com/doc/3.x/tags/include.html) compose markup; the host handles keyboard traversal. STICK follows authored control order after fragment and loop expansion. Tab and Shift+Tab reveal reachable controls in nested lists and short screens before moving focus. A control that cannot be fully exposed, or is disabled, is skipped. Existing list arrows and Home/End share the reveal logic. This changes neither which actions a template can request nor the requirement that a submit button be visible and enabled when activated.

### Alpha.41: Scoped design tokens

Twig composes markup and passes model data into its fragments; a STICK stylesheet can now share visual defaults without passing theme values through every fragment. In the [CSS custom property model](https://www.w3.org/TR/css-variables/), a local `--token` inherits down to its descendants, can be shadowed in a subtree, and is read as a whole value by `var(--token, fallback)`. STICK applies that model only to its existing native properties. No CSS runtime, new sizing units, script, or general value concatenation is introduced.

### Alpha.42: Filter collection rows before rendering

[Twig's collection filter](https://twig.symfony.com/doc/3.x/filters/filter.html) uses a local arrow predicate. STICK now accepts the same value or value/key shape inside `filter()` for lists and maps. It exposes no general function values or Java calls. Maps keep their keys and presentation order, while list results are compacted to a normal zero-based list. For stable list widgets, keep a controller-owned ID on each entry; do not key a row by the post-filter index.

### Alpha.43: Derive row labels without copying controller logic

[Twig's collection map](https://twig.symfony.com/doc/3.x/filters/map.html) transforms each input value and optionally reads the original key. STICK's `map()` preserves the input's order, keys and cardinality, shares the bounded arrow evaluator with `filter()`, and exposes no general callables. The shelf demo now adds a visible blocked label with a template transformation while keeping the original Java action argument.

### Alpha.44: Template-driven layout groups

Inspired by [Twig batch](https://twig.symfony.com/doc/3.x/filters/batch.html), STICK can group adjacent entries into native layout rows without a separate Java grouping model. Lists use group-local indices; maps preserve keys unless the template explicitly asks for value groups. Optional padding is bounded, and never invents keys for a preserved map. The native shelf chooser now renders two buttons per row while preserving their stable IDs.

### Alpha.45: Native text fields repaint with their CSS

A Twig-style template produces the structure, while the host applies input state. STICK's native edit widgets now draw their typed glyphs using the same state-aware cascade as the field's background, so a `text-field:focus` color or an inherited token updated by `:focus-within` reaches the text without changing its hit box or values.

### Alpha.46: Native localization for template controls

[Symfony's Twig translator](https://symfony.com/doc/current/translation.html) separates presentation keys from localized text. STICK takes that separation into Minecraft using its client resource lookup, with explicit text, narration and hint keys and a readable template fallback when no language asset supplies the key. Translation is local and display-only: model data, registered action names, control identity, and arguments do not change.

### Alpha.47: Localize dynamic labels without moving IDs into language files

Bounded positional string arguments let languages reorder values without changing the model or action data. Preexisting plain labels keep their percent signs unchanged. A malformed translated pattern falls back to the validated source pattern; inserted values are never parsed again. The alias demo now localizes page summaries, counts, and successful saves.

### Alpha.55: reusable widget layouts with slots

[Twig embed](https://twig.symfony.com/doc/3.x/tags/embed.html) lets callers override small pieces of a reusable layout. STICK's `compose` / `fill` gives UI authors that reuse without opening the whole caller scope. The component explicitly declares both its data inputs and replaceable regions. Normal includes retain defaults, and each compose call owns its own fills. The independent signal-console mod uses one card for the signal choices and the Reset control; both stay wired to their separate registered actions.

### Alpha.56: required regions and markup-only contracts

[Symfony UX Twig Components](https://symfony.com/bundles/ux-twig-component#anonymous-components) shows how reusable markup can live independently of a component class. STICK now permits a zero-input contract for that case. Authors can also mark slots required so an omitted control panel is a diagnostic rather than an incomplete screen. No controller code is invoked until actual registered widgets get player input.

### Alpha.57: inspect a fragment's public contract without running Minecraft

[Symfony UX's component debugger](https://symfony.com/bundles/ux-twig-component#debugging-components) helps developers discover third-party components. STICK's offline `UiLint --contracts` lists the names, input requirements and slot requirements of valid fragments across explicitly supplied asset roots. It includes author source positions and lint diagnostics, but does not evaluate input values, expose default contents, or load Minecraft.

### Alpha.58: independent settings form

[Symfony UX Live Components](https://symfony.com/bundles/ux-live-component#validating-liveprops) rerenders field errors while keeping a draft separate from committed data. The separate STICK fixture demonstrates the same UX with native Minecraft controls, isolated field fragments and a Java controller. There is no network, PHP, reflection or arbitrary action execution. Open `/stickinterop settings`; edit a signal name and range, Apply with click or Enter, use Discard to restore the saved values, or close to abandon the draft. Only valid explicit Apply writes the fixture's own local config.

### Alpha.59: compose text without becoming executable markup

[Twig's text concatenation operator](https://twig.symfony.com/doc/3.x/templates.html#other-operators) gives authors a short way to assemble captions and labels. STICK accepts it for scalar values, preserves normal escaping and caps derived text across the full render. The separate settings fixture can keep the field name in the native widget's accessibility label, followed by its current validation error, without handing Java code to the template.

### Alpha.60: semantic validation for native text fields

[Symfony's Twig form themes](https://symfony.com/doc/current/form/form_customization.html#twig-form-functions) connect an invalid field to its error, without running validation in its presentation layer. STICK's `field-error` binds controller-provided text to the field's native narration label and exposes `:invalid` for styling. Fallback colors keep an error outline separate from the focus ring. A localized error uses the same bounded translations and audit rules as other widget text. Template authors can still render an inline message for sighted users; the controller remains responsible for blocking invalid saves.

### Alpha.61: stop controls shifting under a player's cursor

Twig themes let authors control the space around error messages; Minecraft needs stable geometry too. A wrapped STICK text region may reserve lines even when empty, independently of how many lines are drawn. The independent settings form reserves two lines for each inline error, so typing an invalid value no longer moves the main panel, sibling fields, or Apply and Discard. No placeholder glyph or artificial hidden widget is necessary.

### Alpha.62: explicit focus after validation

[Symfony UX Live Components](https://symfony.com/bundles/ux-live-component#validating-liveprops) keeps draft values and visible errors through updates. In STICK the controller can also request one native focus move after the view refreshes. The settings demo opts in with an explicit Review errors action; it does not steal focus while typing or activate the target. Offscreen fields use the same bounded reveal planner as keyboard navigation.

### Alpha.63: reveal the label and error together with the field

When a controller knows the authored key of the field's containing row, it can request that region as context. Like a Symfony field row, the region can contain both a label and validation message. STICK still focuses only the field. The whole region is revealed when it fits; a screen with a missing, unrelated or oversized region falls back to revealing just the control.

### Alpha.64: modern skin, same native widgets

The optional independent fixture now offers `/stickinterop modern`. It selects a token-based stylesheet for the very same settings template, Java controller and local config as `/stickinterop settings`. Inspired by [shadcn/ui's semantic tokens](https://ui.shadcn.com/docs/theming), it uses charcoal surfaces, a light primary action, and a lavender keyboard focus accent. STICK's current native renderer still draws square corners. The example does not require shadcn/ui, React, Tailwind or an embedded browser.

### Alpha.65: Signal Studio, a different visual system

The second visual prototype is not a palette switch. It uses a vertical editor, a side preview of saved settings, a distinct action bar, two actual Noto Sans resource fonts, bounded rounded fills and focus outlines, and alpha-blended surfaces with a lighter world backdrop. Both colors and radii operate on native UI painting. Hit regions, scroll clips, and input glyph metrics remain rectangular/native. The fixture retains both earlier designs, and all three use the same local Java settings controller.

### Alpha.66: native landing hero and ambient CSS motion

The optional independent fixture's `/stickinterop hero` is a native landing view with a visual focus, one main action, and a distinct decorative illustration. The presentation takes cues from [Linear](https://linear.app/homepage) and [Apple](https://www.apple.com/macbook-pro/liquid-retina-xdr-display/), not their layouts, graphics or frontend stacks.

STICK accepts the bounded paint preset `background-motion: aurora`, with optional `motion-color` and `motion-period: 4000ms` to `20000ms`. It only moves decorative background paint; text, focus, layout, and click targets don't move. It does not interpret `@keyframes`, transforms, timelines or arbitrary browser CSS. The demo exposes an explicit Toggle motion control, and `-Dstick.reducedMotion=true` makes the runtime's effects static. It does not automatically read OS preferences.

Large wrapped headings with a resource font now reserve the authored line size and use a baseline offset, rather than clipping tall glyphs to the vanilla pixel font's line box.

### Alpha.67: reusable template APIs, not just another skin

[Twig's imported macros](https://twig.symfony.com/doc/3.x/tags/macro.html) let authors centralize a component and call it with arguments. STICK now supports a bounded version: authors declare widget macros in a dedicated library, import it under a local namespace, and call it with positional or named data arguments. Libraries can use their own imports. Macro calls produce sibling widgets, not a string or arbitrary Java. Defaults are scalar literals, and lint checks call signatures even in inactive branches. There are no dynamic names, arbitrary callable values, variadics, direct `from` imports, or using macros in attributes or as chained filters.

### Alpha.74: preview the same explicit contexts you check

[Twig's developer API](https://twig.symfony.com/doc/3.x/api.html#rendering-templates)
lets the caller render a template repeatedly with different explicit values.
In STICK the standalone starter now opens those named contexts in the real
Minecraft screen. Its offline check and preview use the same sample values,
and check separate ordinary/preview controller maps without invoking actions.
One command starts a development client; direct resource edits use the
screen's existing last-good reload and stable widget keys. This is a starter
pattern, not a simulator for server inventory operations or a Java hot-reloader.

### Alpha.75: a live error shows where you called the component

[Twig's debugging guidance](https://twig.symfony.com/doc/3.x/advanced.html)
preserves a node's original source and line when reporting an error. For STICK,
a reusable native component also has a use site, which can be where the mod
author selected an invalid Java handler. The opt-in runtime banner now shows
both locations for binding errors, matching the offline checker. Structural
errors remain definition-first. The banner wraps the locations separately and
limits displayed lines to the viewport.

### Alpha.76: a second screen you can copy

[Twig's include scopes](https://twig.symfony.com/doc/3.x/tags/include.html)
let a caller pass only the inputs a partial needs. The standalone picker
makes that pattern tangible: one explicitly scoped choice partial and a
native button key made from each choice's ID. A local Java controller keeps
the selected preview while filtering, rejects stale option arguments, and
provides an empty state without clearing the selected item. The form and
picker have separate offline checks and reports even though editor
autocomplete now lists both sets of names. The sample is deliberately
limited to four curated options, not a substitute for the windowed catalogue.

### Alpha.77: visible native text-field hints

Twig's [isolated partials](https://twig.symfony.com/doc/3.x/functions/include_only.html)
keep copyable field markup focused on input values and labels. STICK keeps
hint presentation in the theme, so all plain or partial-backed native fields
can opt in without changing bindings. Minecraft's dark gray default hint
was hard to read on Stone's charcoal field. Stone now styles it with
`placeholder-color`, validated against the
[4.5:1 normal-text contrast target](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html)
on its enabled and disabled fills. This is a palette check, not an
accessibility conformance claim for the full mod. Unstyled fields retain the
native hint color; width clipping prevents an overlong hint spilling out.

### Alpha.78: a native inventory developers can copy

The [Twig micro-layout pattern](https://twig.symfony.com/doc/3.x/tags/embed.html)
makes a small piece of UI reusable. In the Amethyst Tray example, the
reusable layout positions a row of named sockets while regular NeoForge
menu code owns item acceptance, transfer, synchronization and cleanup.
The new standalone example isolates the server/client split from the larger
Resonator. A dedicated GameTest exercises its real slot and its template
binding contract.

### Alpha.79: help stays beside the panel

[Twig's explicit include inputs](https://twig.symfony.com/doc/3.x/functions/include_only.html)
keep help text and other content declared by the component caller. STICK
keeps tooltip placement in the host, so that authors do not need to hard-code
different positions for mouse and keyboard on each screen. Inspired by the
[W3C guidance on content displayed by hover or focus](https://www.w3.org/WAI/WCAG22/Understanding/content-on-hover-or-focus),
authored control help appears outside its panel when a lane fits. When no
lane fits, it stays available to narration without covering the controls.
Native item and slot tooltips retain their normal placement. This does not
claim WCAG conformance for Minecraft or the mod.

### Collection predicates

Inspired by [Twig's iterable operators](https://twig.symfony.com/doc/3.x/templates.html#iterable-operators), `has some` and `has every` let templates ask about collection state without building intermediate filtered lists. The shelf map uses `has some` to decide whether its blocked-shelf badge should warn. Predicate variables are scoped to the arrow, and each visited row consumes the existing evaluation budget.


## Alpha.92: Lowest and highest display values

[Like Twig](https://twig.symfony.com/doc/3.x/functions/min.html), STICK can obtain the minimum
or maximum from arguments, a list, or map values. Unlike Twig, STICK does not coerce mixed types.
These are data-only display helpers; they do not sort the input or replace server-side validation.

## Alpha.93: Decimal rounding for UI values

Inspired by [Twig's round filter](https://twig.symfony.com/doc/3.x/filters/round.html),
`elapsed | round(1)` rounds a decimal and keeps it numeric for further expressions.
Precision defaults to zero and ranges from -12 (round to multiples of a trillion)
to 12. `common` rounds ties away from zero, `ceil` rounds toward positive infinity,
and `floor` toward negative infinity. Invalid input is reported at the filter.
Use `format_number` for locale-specific display and fixed trailing zeroes.

## Alpha.94: Selective label trimming

Compared with [Twig 3.x trim](https://twig.symfony.com/doc/3.x/filters/trim.html),
STICK now accepts a literal character set and a side. For example,
`label | trim('🧱- ', 'right')` removes trailing decoration without touching
the start or the interior. Plain `trim` retains Java whitespace behavior;
explicit null selects that same default when picking a side. No PHP byte
masks, ranges, or regex are interpreted. Mask length and total work are bounded.


### Alpha.98: check native slot structure across includes

[Twig includes](https://twig.symfony.com/doc/3.x/tags/include.html) let a caller
compose a parent layout with markup in a different template. STICK's menu
check therefore walks the rendered sample tree: moving an included inventory
row into a scrolling region reports that container once, even with 36 slots.
Disabling a native slot reports its own authored location before launch. The client uses the same rules.
This does not simulate viewport sizes or slot overlap; Minecraft still checks
geometry at runtime.

### Alpha.99: point to both sides of a native slot collision

[Twig's developer API](https://twig.symfony.com/doc/3.x/api.html#composing-blocks)
exposes where a composed block was defined. STICK now carries that same
authoring principle into live native menu layout errors: report the slot's
authored location even when it came from a partial, and identify the other
authored widget if it collided. Undersized sockets show their measured
logical GUI dimensions. The candidate must still pass geometry checks
before it replaces a mounted menu layout. This is a runtime check, not a
claim that pre-launch binding lint measures Minecraft pixels.

### Alpha.100: a second screen without losing the first

[Twig's embedded layouts](https://twig.symfony.com/doc/3.x/tags/embed.html)
show why a small shared visual shell can outlive any one screen. The
starter uses a simpler explicit-input include for its common item preview;
each screen supplies its own caption, item, and key. The lantern form's
**Choose light** action opens the real searchable picker as an input-blocking
modal. **Use light** returns only the staged item ID; **Cancel** and Escape
discard it. The original form keeps its label draft. Both picker modes
are checked separately against the Java actions they actually register.

### Alpha.101: validate alternate component contracts before launch

[Symfony UX Twig Components](https://symfony.com/bundles/ux-twig-component#passing-data-props-into-your-component)
uses declared props to make reusable components predictable. STICK's
source checker now also checks literal results of a conditional component
selector, so a valid compact layout can't mask a missing prop in its
alternate. Diagnostics link to the selector, not to the component's
unrelated markup. Computed result expressions and prop values still
belong to runtime validation; no syntax or rendering change.

### Alpha.132: do not activate an outdated focused action

[Twig's compilation cache](https://twig.symfony.com/doc/3.x/api.html) does not
replace the current context. Similarly, a native STICK button may still be
mounted while its controller has queued a new view. Before Enter, keypad
Enter or Space activates a focused action, STICK evaluates that update and
checks the same button remains eligible. If it disappears, becomes disabled,
loses focus, or the new view fails, releasing and pressing again is required.
A repeat cannot activate a nearby fallback button. Pure geometry and an
unchanged view do not re-evaluate the controller; text entry, including
ordinary spaces and Enter shortcuts in an edit field, remains separate.

Run `./gradlew runClient -PstickCheckFocusedAction` to exercise this race in
the separate interoperability fixture. It opens a synthetic STICK screen
after the title menu loads and exits after the checks. No world is needed.

### Alpha.133: do not retarget an action click after a pending refresh

[Twig's loop](https://twig.symfony.com/doc/3.x/tags/for.html) uses the current
sequence order. In a native interactive list, that order can change between
displaying a row and handling a click. When a pending view puts a different
button at the same pointer position, STICK consumes the press. A failed
refresh also cannot invoke the stale button. If the same eligible button
remains in place, the click uses its current binding. Click the replacement
again after it is visible to select it deliberately.

The opt-in focused-action smoke test also covers pointer presses against
a refreshed list and a failed render.

### Alpha.134: attribute layout failures to the `extends` edge

[Twig inheritance](https://twig.symfony.com/doc/3.x/tags/extends.html)
lets an entry template pull in a shared layout several files upstream.
When a STICK layout is missing, resolves to an input-bound fragment or a
macro library, or closes an inheritance cycle, both preflight and the
native runtime point at the `extends` that must be fixed. Diagnostics for
malformed syntax inside a parent still point into that parent's file.
Native and fragment rendering keep the existing block behavior.

### Alpha.135: keep text fields valid when a model lowers their limit

[Twig's length filter](https://twig.symfony.com/doc/3.x/filters/length.html)
counts characters in text. STICK's native field retains Minecraft's
existing UTF-16 `max-length` budget for compatibility, but a model-driven
truncation no longer slices a supplementary character in two or strands
the caret and selection beyond the shortened text. Rebuilding a field is
not an input event; the Java controller still receives only user edits.

### Alpha.136: end pointer capture when leaving a screen

[Twig's local scope](https://twig.symfony.com/doc/3.x/tags/with.html) is
bounded to its own block. The same separation matters for native pointer
input: a modal can receive the mouse release after an interaction began
on its parent. Leaving a screen or changing its viewport now cancels
native dragging, a focused slider's drag, and the inspector's temporary
pointer capture. An existing slider value and focus are retained. The next
deliberate click can start a new drag.

Alpha.138 keeps keyboard navigation on the latest list contents. Like a
[Twig loop](https://twig.symfony.com/doc/3.x/tags/for.html), a STICK loop can
present a different set of rows after its input changes. When an arrow,
Home/End or Page Up/Down reaches a STICK list, pending model changes are
applied before looking for the next row. If the current row disappears,
that key press stops at the recovered focus instead of skipping another
row. Failed renders do not navigate the last good list.
