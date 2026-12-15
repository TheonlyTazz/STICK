# STICK Alpha.68: reusable UI, not copied screens

STICK targets Minecraft 26.1.2, NeoForge 26.1.2.130 and Java 25. Install the main library and the optional interoperability fixture to try `/stickinterop hero` and `/stickinterop modern`.

## Component calls

Register a resource under a local alias before the screen markup. The resource uses an explicit input contract and produces exactly one root widget.

```twig
{# assets/my_mod/stick/action-button.stick #}
{% inputs key, handler, caption, disabled = false %}
<button class="action-button" key="{{ key }}" action="{{ handler }}"
        disabled="{{ disabled }}">{{ caption }}</button>
```

```twig
{% component 'my_mod:action-button' as action %}
<panel>
  <stick:action key="apply" handler="save" :caption="labels.apply"
                :disabled="not maySave" class="primary" help="Save this preset"/>
</panel>
```

A plain quoted prop is a string; a leading colon evaluates an expression. Omitted or missing inputs use their declared default or fail if required. The caller's model isn't inherited. Use `<stick:component :is="choice" .../>` when the screen selects between declared aliases. A model value cannot name an arbitrary resource. Components must be self-closing at the call site; for named slot fills use the existing `compose` and `fill` syntax.

For a selector like `:is="compact ? 'small' : 'large'"`, source lint
checks that both quoted aliases exist and that each accepts the props
provided by the call. It points to the selector even if a branch has not
been rendered yet. No model or Java helper is evaluated at lint time.
Computed choices still need render tests; lint checks quoted arms of
nested conditional expressions up to eight levels.

The forwarding bag is limited to `class`, `help`, `help-key`, `narration`, and `narration-key`. Classes merge in first-seen order without duplicates. Other forwarded attributes replace only their corresponding literal or translatable property. Identity, action routing, action data, and widget type never come from the forwarding bag; expose the inputs you deliberately want to accept. Java still owns action handlers and validation.

## Library imports and dynamic selection

```twig
{% from 'my_mod:parts' import reading as rangeLine %}
<panel>{{ rangeLine(reach, 'blocks', 'of reach') }}</panel>
```

```twig
{% macro reading(value, ...units) %}
  <text>{{ value|format_number(0, 'en-US') ~ ' ' ~ (units|join(' ')) }}</text>
{% endmacro %}
```

For dynamic macro selection, bind a library using `{% import 'my_mod:parts' as parts %}` and call `{% invoke parts using name with args %}` within a widget. The selector can only select an exported macro of that explicitly imported library; positional arguments are a list, at most 16. Static calls support positional and named arguments. See [registered helpers](template-extensions.md) for screen-local Java functions, filters and tests.

## Shared blocks and structured fragments

`{% use 'my_mod:shared-blocks' %}` imports reusable top-level block defaults. An empty local block is an insertion point. Child inheritance overrides take precedence; a child override's `parent()` can render the shared default. A nonempty local base block wins over its shared default. Two shared resources defining the same name are rejected rather than relying on order. The shared asset can declare imports and components, but cannot extend a layout or import other shared-block libraries.

```twig
{% from 'my_mod:parts' import reading %}
<panel>
  {% capture readout %}{{ reading(reach, 'blocks') }}{% endcapture %}
  <column class="preview">{% mount readout %}</column>
</panel>
```

Captured output is an immutable list of widget nodes, never an XML string. It can appear under a widget through `mount`; it cannot be interpolated into text, passed out through Java helpers, or forged with a model map. Use stable, distinct keys for interactive controls. The engine enforces output, depth, and node limits even when the same fragment mounts repeatedly.

Java callers can directly render named blocks, including inherited overrides, via `TemplateEngine.renderFragment(id, name, model[, extensions])`. This evaluates the selected block without evaluating surrounding screen markup. Make the inputs it needs available in its model rather than relying on assignments outside that block. It returns immutable widget siblings, not a second Minecraft screen.

For an input-bound `include` or `compose`, keep the data flow explicit.
For example, both branches of a conditional map must satisfy the partial:

```twig
{% include 'my_mod:readout' with compact ? {title: shortTitle} : {title: fullTitle, hint: help} only %}
```

Source lint checks declared input names in literal maps in either arm, including
nested choices up to eight levels, and points to the specific map. It doesn't
run the condition or inspect input values. A computed map still needs a
render or controller sample to check its keys and types.
