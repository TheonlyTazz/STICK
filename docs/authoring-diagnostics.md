# Find a wiring error before chasing layout

STICK's developer workflow separates syntax inspection from live Java binding.
[Symfony's Twig tools](https://symfony.com/doc/current/templates.html#linting-twig-templates)
make the same useful distinction between checking a file and inspecting the
available template APIs.

1. Run `./gradlew lintStickUi`. The offline checker validates template
   syntax, compiled CSS and static dependencies, including unused branches.
   Pass an explicit dependency asset root if you import a template from a
   different mod. It never loads Minecraft or executes a controller.
   To get file-linked errors, run `UiLint --editor <asset-root> [dependency-roots…]`
   with the packaged JAR. The editor format reports the originating physical file,
   even when the error comes from a fragment included in several screens. It
   emits one marker per origin rather than a marker on each includer. A diagnostic
   without a unique source file stays a plain error. JSON output is unchanged.
2. Run the packaged CLI with `--contracts` and your
   `src/main/resources/assets` root when you need to see what the project
   exports. The JSON reports fragment inputs and slots, macro argument names
   and arity, and the resource IDs behind macro and component aliases. The
   `partialReferences` array lets editors follow includes and composed fragments
   from the authored line and column, including calls inside branches, macros,
   and slot fills. It preserves include fallback order and records a candidate as
   `found`, `missing`, or `unavailable` (for example, duplicate sources). These
   statuses describe the scanned asset roots, not what a live screen rendered.
   `only` records explicit isolation on includes and is always true for
   compositions; fragments declaring their own inputs are isolated either way.
   The report contains neither argument values nor absolute filesystem paths.
   The additions to format version 1 don't change the existing `contracts` array.

   ```sh
   java -cp build/libs/stick-0.1.0-alpha.87.jar dev.stick.tool.UiLint --contracts \
     starter/src/main/resources/assets src/main/resources/assets
   ```
3. Set `-Dstick.devResources=/absolute/path/to/dev-assets` or
   `-Dstick.inspector=true` when testing a real screen. If a widget refers
   to an unregistered Java name, STICK points to the authored tag, including
   the original resource, line and column when developer tracing is on.

For example, if the button inside `mymod:footer` references `svae`, the
screen reports:

```text
mymod:footer:8:3 <button> [save]: Unknown action 'svae'. Use a name registered in Controller.actions.
```

Correct the template's `action="…"` or the explicit name in the controller's
`actions` map. For a text field, compare `model` with `Controller.inputs`;
for a custom widget, compare `type` with `Controller.customWidgets`; and for a
native slot, compare `bind` with the screen's slot name map. A rejected
development reload keeps the last valid view. Structural template lint is
not an assertion that the Java names exist, or that unrendered data-dependent
branches work. Exercise those branches with real controller snapshots.

## Controller-aware check

For checks that cross the Java/template boundary, use
`dev.stick.tool.BindingLint`. Build a `Bindings` from your actual controller
map keys and supply sample snapshots for the states you want to test.
A report identifies the expanded widget, and for component instances it
separates the consuming call site from the reusable widget definition.
Short, unambiguous typos get a suggested registered name. No callback is
run to perform the check.

### Repeated widgets need distinct keys

A `for` loop can render one template row repeatedly, as in
[Twig](https://twig.symfony.com/doc/3.x/tags/for.html). In STICK, a key
also identifies native focus and local widget state. Use a stable item ID
rather than the loop index when a list can be filtered or reordered:

```twig
{% for item in choices %}
  <button key="{{ 'choice:' ~ item.id }}" action="choose" arg="{{ item.id }}">
    {{ item.label }}
  </button>
{% endfor %}
```

The same key may appear in different screens or mutually exclusive views,
but must not appear twice in a single render. The binding check verifies
only the samples you supply. With tracing enabled, a rejected runtime
render identifies the repeated source, with the first site when they differ.
Neither diagnostic prints the interpolated key.

### Follow a text field's Enter shortcut

If a text field has `submit="save"`, each checked snapshot must render
a button with `key="save"`. The button's `action` is a separate Java
binding. A button can be disabled while the draft is invalid; disabled
buttons are valid targets but will not activate. If a
[Twig-style conditional](https://twig.symfony.com/doc/3.x/tags/if.html)
removes a button in one state, omit the corresponding shortcut in that
state too. Check both snapshots. Binding lint reports the originating
field and sample; clipping and actual keyboard behavior need a game test.


The [standalone starter](../starter/README.md) runs its check from Gradle
without opening Minecraft. It also exports
[VS Code HTML custom data](https://code.visualstudio.com/docs/languages/html#_html-custom-data)
as an optional completion source, plus an editor-neutral JSON diagnostics
report. This is completion data, not a syntax extension or an IDE plugin:
Gradle reports failures; VS Code suggests names in attribute values.

Use the starter's **STICK: lint templates and CSS** VS Code task
(`./gradlew lintStickSource`) for parse errors, unsupported CSS properties,
and static dependency problems. It opens the authored `.stick` or compiled
`.css` location in the Problems panel, and resolves bundled Stone components
from the installed STICK JAR. It doesn't compile the mod or launch Minecraft.
Use **STICK: check bindings** for the separate Java controller contract.
Both exported projects provide `./gradlew checkStickAuthoring` to run source
and binding checks together in a fresh checkout, before any game setup.
The Lantern starter compiles its existing data-only Java states separately
from its client entrypoint; the tray compiles just its shared native slot
contract and checker. Launch the client or GameTest for real widget and
inventory behavior, not to check source wiring.

For `range-field`, each sample also checks the rendered bounds, step, value
format, label, and unit using the same numeric rules as Minecraft. An invalid
sample names the failing attribute and points to the widget or component call
site. It reports the rule without echoing the rendered values. Out-of-bounds or
off-grid numbers still clamp or snap at runtime. Cover conditional ranges and
alternate units with separate named samples; an unrendered path is not checked.

## Preview the same cases inside Minecraft

The standalone starter's `./gradlew runClient` runs a separate NeoForge
development client. In a local world, `/stickstarter preview` opens the real
screen with **Empty**, **Edited** and **Invalid** sample buttons. The Java
sample definitions are shared with `checkStickBindings`, which checks the
normal and preview action maps separately. Switching cases resets only this
temporary demo form.

Mods with their own development run can set the JVM property
`stick.devAssets` to an explicit standard `assets` directory. STICK then
reads `<assets>/<namespace>/stick/<name>.stick` and `.css` before using
packaged resources. This does not require mirroring assets into another
folder. It takes precedence over the existing flat `stick.devResources`
option; neither property is configured by a template, resource pack, or
server. Both retain bounded reads and containment checks.

### Component binding errors in the live preview

When a component expands into a control with a missing or unknown Java binding,
the developer banner shows **Used at** (the component call in your screen or
partial) and **Defined** (the native widget inside the component). This uses
the same traced locations as the offline binding check. For starter practice,
change `handler="apply"` to `handler="aplpy"` while the preview is open.
Look at the call site in `stickstarter:main`, then correct the typo. The last
valid screen and its draft stay in place while you edit.

Errors about widget structure still point to the widget definition, where you
can fix its layout. A normal screen without developer tracing reports the
entry template as before. No new template syntax or toolchain is required.
