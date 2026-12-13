# STICK refinement log

## Reusable template fragments

STICK's first refinement adopts the useful part of [Twig's include-only contract](https://twig.symfony.com/doc/3.x/tags/include.html): pass explicit named inputs and do not inherit everything the caller happened to have in scope. Inline map literals can also pass nested data. The alias demo now reuses an isolated item-row component and isolates the edit fields.

[Simple assignments](https://twig.symfony.com/doc/3.x/tags/set.html) name derived values. In STICK they stay inside the current render sequence; assignments in a child sequence do not write back through the parent. Render sequences that do not assign values do not allocate a new local variable frame. Templates still cannot call arbitrary Java methods, add attributes by interpolating data, or invoke new actions without controller registration.

## Next candidates

1. **Expression semantics:** distinguish undefined from an explicitly null binding for `is defined`, add short-circuit null coalescing, and test that false, zero and empty strings survive optional fallbacks.
2. **Template authoring feedback:** retain originating template and line through inheritance/include XML errors. Test errors in included files, and show a useful last-good screen when edits are malformed.
3. **Runtime focus and layout:** reproduce keyboard focus loss and clipping at small GUI sizes before changing shipped behavior; test tab/enter, visible rows, and retained selection across reload.
4. **Work avoided:** instrument template parse/build and style resolution on repeat updates. Verify bounded caches and count what is actually avoided before reporting performance improvements.
5. **UI composition example:** use the stable custom-widget adapter for a native map/workbench sample when focus/tooltip and selector contracts settle.
