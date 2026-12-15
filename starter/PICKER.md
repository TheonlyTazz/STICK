# Your second screen: a searchable item picker

Run `/stickstarter`, type an unsaved display name, and choose **Choose light**.
Filter for **soul** and select **Soul lantern**. **Cancel** or Escape returns
to the form without changing the displayed item or the name draft. Try again
and choose **Use light** to change the icon while keeping the name draft.
After **Use light**, type right away: focus goes to **Display name**.
After **Cancel** or Escape, keyboard focus goes back to **Choose light** if it
opened the picker. **Apply label** still saves only the label for this demo session.

Use `/stickstarter picker` to try the same picker standalone. Search **zzz**
to see the empty state, then use **Clear filter** to show all options and
type again immediately. Both modes start with focus in search. Tab into the
results, use the arrow keys to reach an item (the list scrolls if needed), and
press Enter to select it. The footer stays put as results appear or disappear.
Search words can be in either order (try **lantern soul**) and can match the
item name or ID. The preview row shows how many items match. Filtering
never silently changes your selection; a changed modal choice is marked
**Pending** until you choose **Use light**.

## Copy these pieces

| File inside the starter | What to keep or change |
|---|---|
| `src/main/resources/assets/stickstarter/stick/picker/main.stick` | Screen layout, search box, empty state, and selected item preview. |
| `src/main/resources/assets/stickstarter/stick/picker/choice.stick` | Reusable native row. It declares two inputs and does not rely on its caller's other values. |
| `src/main/java/example/stickstarter/PickerState.java` | The Java option list, filtering, and selection. Swap in your own options. |
| `src/main/resources/assets/stickstarter/stick/picker/light-preview.stick` | Shared preview row. Both screens provide their own caption, item ID, and stable icon key. |
| `src/main/java/example/stickstarter/StarterClient.java` | Opens the modal with `StickUi.openModal` on the client thread. Apply returns a validated item ID to the same parent draft, then calls `closeModalAndFocus`. |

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
  key after filtering. Changing sort order doesn't change what Enter selects. Each
  rendered key must be unique across the full screen. If you replace the item
  ID with a constant by mistake, `checkStickAuthoring` flags the repeated row
  in the sample that reaches it. The live preview reports the offending source
  and keeps the last working view.
- **Handlers decide what's valid.** The `choose` action accepts an item ID
  only if it is in the current option list. A template cannot grant an item.
- **Keep an explicit empty state.** Make the filter and Clear available
  when nothing matches. Keep the footer outside the results viewport so
  clearing or filtering never shifts the controls. Keeping the last selected
  preview is intentional.
- **Restore focus after Clear.** The Java action clears only the query, then
  requests focus on the search field's key; the selection and parent draft
  are unchanged. The request is applied after rendering the updated view.
- **Small lists only.** This example has four fixed items; it does not scan
  the registry and is not an inventory or a server action.

`./gradlew checkStickBindings` tests all-items, filtered, and no-matches
examples for both the standalone picker and the modal. Each mode is validated against its own Java action map. The picker
report is in `build/stick-bindings/picker-report.json`. In the full STICK
source, the Resonance Archive demonstrates a larger paged catalogue and
`docs/native-menus.md` covers real server-owned inventory slots.
