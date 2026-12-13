# Authoring STICK themes

SCSS is a development input. Players receive the generated CSS in the mod JAR; neither Node.js nor Dart Sass runs inside Minecraft.

## Build and watch

With Node.js 20 or newer, from the project root:

```sh
npm ci
npm run styles
npm run styles:check
npm run styles:watch
```

- `styles` regenerates CSS only when the rendered output changes.
- `styles:check` reports missing or stale CSS without writing files. Commit the generated CSS with the SCSS so regular Java builds can run without Sass installed.
- `styles:watch` watches this project's SCSS folder. A Sass compile error leaves the previous CSS intact. This tool compiles files; applying the result to an open Minecraft screen is a separate STICK runtime concern.

## Where files go

A non-partial input at `src/main/scss/<namespace>/<path>.scss` produces `src/main/resources/assets/<namespace>/stick/<path>.css`. A basename starting with `_` is an imported Sass partial, not an output. For example, the alias demo's SCSS is `src/main/scss/stick/demo/alias.scss`; the CSS resource ID is `stick:demo/alias`.

Dart Sass accepts ordinary SCSS syntax and features such as `@use`, variables, mixins, nesting, and compile-time calculations. The browser CSS feature set does not automatically transfer to Minecraft: make sure the output uses the selectors, values, and properties documented for STICK.
