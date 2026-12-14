# The Resonance Archive

This original reference screen belongs to the standalone `stick-interop-fixture`
mod. Install that JAR next to STICK, join any world, then run
`/stickinterop dossier`. It doesn't add an item, contact a server, or write a save.

- **Overview:** render a real selected item (initially an Echo Shard). Each of the
  three featured specimens has its own overview and field notes.
- **Field notes:** a source and a practical use for the featured specimen.
  Echo Shard and Amethyst Shard also show a read-only vanilla recipe card.
- **Catalogue:** search localized item name and registry ID. Wheel over the result
  viewport to step one row; click its rail to jump, or use keyboard-accessible
  previous and next buttons to move six rows. Selection stays in the showcase
  when filtered out. A result is a native STICK button with item artwork,
  narration, and the full registry ID in its tooltip.

The fixture uses the reusable `dev.stick.client.WindowedCatalog<T>` model.
Supply a list in the desired order, a string extractor, and a visible row budget
from 1 through 40. Index text is normalized and cached once. A changed search
performs one bounded-query scan and resets the cursor; repeated equivalent
queries reuse matches. The template only receives `view().rows()`, an immutable
slice of at most the visible row budget. `move` and `seek` change the starting
offset without rescanning; selections are owned by the caller and identified
by stable row keys. This virtualizes template and widget work, not the registry
index itself. Rebuild the caller's index to pick up changed inputs, such as a
different language or registry snapshot. The standalone catalog is read-only;
its fancy item art should not be confused with real inventory slots.

A fixed viewport plus a separate scrollbar widget keeps the catalogue independent
of generic layout internals. If a custom screen supports small GUI sizes, verify
its viewport at those sizes and provide page controls like this example.


## Reusing the recipe card

Supply nine item IDs in row-major order, with an empty string for a blank
cell, and one result ID. The fragment exposes generated item tooltips
and CSS classes for the strip, slots, arrow, and result. This is a display
component: it does not read the world's recipe manager, enforce an ingredient
tag, craft, or substitute for native authoritative `Slot`s.

```twig
{% include 'stick:widgets/recipe-grid' with {ingredients: rows, result: outputId} only %}
```

## Native model widget adapters

`NativePreviews.item(() -> stack, 4)` and
`NativePreviews.entity(() -> livingPreview, 60)` produce read-only
`StickUi.CustomWidget`s. Register them under a namespaced ID. They never spawn or
tick an entity, set inventory data, or do server I/O. Only a client controller
may supply an entity; a template cannot create or resolve one by arbitrary ID.
The optional `/stickinterop attendant` fixture renders an allay that is held
only as a preview object; **Open the Archive** goes back to the item exhibit.
