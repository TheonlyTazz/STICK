# Your second screen: a searchable item picker

Use `/stickstarter picker` in the same client and world you used for the
lantern-label screen. Type **soul** into the filter, Tab to **Soul lantern**,
and press Enter. The preview changes to the chosen item. Search **zzz**
to see the empty state, then use **Clear filter** to show all options.
Filtering never silently changes your selection.

## Copy these pieces

| File inside the starter | What to keep or change |
|---|---|
| `src/main/resources/assets/stickstarter/stick/picker/main.stick` | Screen layout, search box, empty state, and selected item preview. |
| `src/main/resources/assets/stickstarter/stick/picker/choice.stick` | Reusable native row. It declares two inputs and does not rely on its caller's other values. |
| `src/main/java/example/stickstarter/PickerState.java` | The Java option list, filtering, and selection. Swap in your own options. |
| `src/main/java/example/stickstarter/StarterClient.java` | The `StickUi.open` call. Keep it on the client thread; point the definition to your template's resource ID. |

The template calls the row with explicit data, the same idea as
[Twig's isolated includes](https://twig.symfony.com/doc/3.x/tags/include.html):

```twig
{% include 'stickstarter:picker/choice' with {item: item, selected: selected.id} only %}
```

Add or replace one option in `PickerState.ITEMS` to see how Java supplies the
list; Java changes need a new build/relaunch. Change a caption or row layout
in the template instead to see the development client reload it live.
If copying into your own mod, rename the assets namespace in the file
paths, the include, and the screen definition together.

## Keep these rules when adapting it

- **Keys follow IDs, not row numbers.** A surviving option retains the same
  key after filtering. Changing sort order doesn't change what Enter selects.
- **Handlers decide what's valid.** The `choose` action accepts an item ID
  only if it is in the current option list. A template cannot grant an item.
- **Keep an explicit empty state.** Make the filter and Clear available
  when nothing matches. Keeping the last selected preview is intentional.
- **Small lists only.** This example has four fixed items; it does not scan
  the registry and is not an inventory or a server action.

`./gradlew checkStickBindings` tests all-items, filtered, and no-matches
examples for this picker, separately from the lantern form. The picker
report is in `build/stick-bindings/picker-report.json`. In the full STICK
source, the Resonance Archive demonstrates a larger paged catalogue and
`docs/native-menus.md` covers real server-owned inventory slots.
