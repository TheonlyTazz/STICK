# Java helpers for STICK templates

Register a small, screen-specific API for formatting and testing view data.
Templates cannot discover Java classes, call methods on model values, or select helpers by strings.

```java
var helpers = TemplateExtensions.builder()
    .function("my_mod::heading", 1, args -> "Studio / " + args.getFirst())
    .filter("my_mod::with_unit", 1, args -> args.getFirst() + " " + args.get(1))
    .test("my_mod::ready", 0, args -> Boolean.TRUE.equals(args.getFirst()))
    .build();
var controller = new StickUi.Controller(view, inputs, actions, customWidgets, helpers);
```

```twig
<panel>
  <text>{{ my_mod::heading(name) }}</text>
  <text>{{ distance | my_mod::with_unit('m') }}</text>
  {% if ready is my_mod::ready %}<text>Ready</text>{% endif %}
</panel>
```

Import `dev.stick.template.TemplateExtensions`. The no-helper controller constructors still work.
For an offline render test, call `TemplateEngine.render(id, model, helpers)`.
Names are lower snake-case with a namespace; namespaces disambiguate, not grant permissions.
Arity counts explicit template arguments; a pipe or test passes its own value first. Tests return a
Boolean. Functions always take parentheses; a zero-argument filter or test may omit them. Helpers
cannot replace built-ins. Duplicate kind/name registrations fail instead of silently overriding.

Registrations are a trust boundary: only installed Java code can register them. Resource-pack templates
can invoke *any* helper supplied to their screen. Keep helpers pure, synchronous and inexpensive, with
no access to secrets; do not capture a live world for mutation, open files, make network calls, or
perform commands. Java callbacks are not themselves sandboxed. Pass ordinary scalars, immutable lists,
or string-keyed maps; missing top-level arguments become null and numeric inputs are BigDecimal.
Results are copied into bounded template data and interpolated normally, never treated as markup.
Each render has a 1,024-helper-call cap and shared bounds on returned values/text. Failures are reported
at the template call site without the helper exception message. The offline linter checks syntax and
dependencies without loading mod code; use a render test to check registrations, arity, argument and
return contracts on every relevant branch.

## Built-in data filters

- `rows has some row => row.ready` and `rows has every row => row.ready`: boolean tests for
  lists and maps. They stop at the first deciding row and don't create a filtered list. An empty
  collection gives false for `some` and true for `every`. Use `(rows ?? [])` for optional data.
  STICK also accepts `(row, key) => ...` when you need the map key or zero-based list index.
  The arrow body is a full expression; group the entire predicate before combining it with
  another test: `(rows has some row => row.ready) and canEdit`.

- `min(values)` and `max(values)` read a list or the values of a map in one pass. They also
  accept up to 64 separate scalar arguments. Each call accepts either numbers or text in
  case-sensitive lexical order, with no mixing or null values. Empty collections return Missing:
  `max(samples) ?? 0`. Use `max(0, min(100, percent))` to constrain a display value; enforce
  gameplay bounds separately in the controller or server.

- `rows | find(row => row.ready)`: first matching value in iteration order, or Missing when none
  match. The optional key/index parameter is `find((row, key) => ...)`; list indices are zero-based.
  A matching null is different from Missing when tested with `is defined`.
- `rows | reduce((carry, row) => carry ~ row.label, '')`: fold values in iteration order. Supply an
  explicit seed (returned unchanged for an empty collection); optionally accept the map key/list
  index as a third parameter. A registered function can implement domain-specific arithmetic.
- `amount | format_number(2, 'de-DE')`: group and round using the specified locale. The digits are
  a whole number from 0 to 12, default zero. Rounding is half-up; the default locale is Java's root
  locale, not the machine's current locale.
- `'2026-12-14' | format_date('long', 'en-US')`: format an ISO calendar date with `iso` (default),
  `short`, `medium`, or `long`. This never reads the current time, parses arbitrary patterns,
  changes timezone, or consults the game language implicitly. Pass a locale as view data if needed.
