# STICK refinement log

## Reusable template fragments

STICK's first refinement adopts the useful part of [Twig's include-only contract](https://twig.symfony.com/doc/3.x/tags/include.html): pass explicit named inputs and do not inherit everything the caller happened to have in scope. Inline map literals can also pass nested data. The alias demo now reuses an isolated item-row component and isolates the edit fields.

[Simple assignments](https://twig.symfony.com/doc/3.x/tags/set.html) name derived values. In STICK they stay inside the current render sequence; assignments in a child sequence do not write back through the parent. Render sequences that do not assign values do not allocate a new local variable frame. Templates still cannot call arbitrary Java methods, add attributes by interpolating data, or invoke new actions without controller registration.

## Optional data and source diagnostics

- A [Twig-style defined test](https://twig.symfony.com/doc/3.x/tests/defined.html) now distinguishes an absent key from an explicit null, including across nested map fields and list indices. Use right-associative `??` for fallback only on missing/null; keep valid false, zero and empty values.
- Rendered markup errors now map the parser's position to the source fragment, including an override block or a repeated include. Mapping adds one bounded span per output chunk and only scans rendered text when there is an error. The client keeps the last-good interface and wraps diagnostic text rather than clipping it to one line.

## Match caching

A stylesheet now reuses immutable cascade results for repeated native widget paths, including selector-relevant state. The cache is revision-local, synchronized, capped at 512, and skips oversized paths. A local repeat-lookup fixture (102 rules, 48 repeating paths) produced identical values with and without caching. Run `dev.stick.style.StyleTiming` for an optional comparison; it is not an in-game FPS result.

## Next candidates

1. **Runtime focus and layout:** reproduce keyboard focus loss and clipping at small GUI sizes before changing shipped behavior; test tab/enter, visible rows, and retained selection across reload.
2. **Work avoided:** instrument template parse/build and style resolution on repeat updates. Verify bounded caches and count what is actually avoided before reporting performance improvements.
3. **UI composition example:** use the stable custom-widget adapter for a native map/workbench sample when focus/tooltip and selector contracts settle.
