# Stone starter kit

Stone is an opt-in, compact Minecraft-like theme. It uses Minecraft's native
font and controls. It does not change existing STICK screens or add textures,
dependencies or client-side Sass compilation.

1. Choose `stick:themes/stone` as the stylesheet in your `StickUi.Definition`.
2. Put `class="stone"` on the root panel. Add `stone-inset` for context,
   `stone-actions` for the action row, and `stone-muted` for secondary text.
3. Import the optional components or use ordinary `button` and `text-field`
   elements. The components do not own any Java state or permission checks.

```twig
{% component 'stick:widgets/stone-button' as action %}
{% component 'stick:widgets/stone-field' as field %}
<panel class="stone">
  <stick:field key="title" model="title" label="Title" :value="title"
               :error="error" submit="save" />
  <row class="stone-actions">
    <stick:action key="save" handler="save" caption="Apply"
                  :primary="true" :disabled="not canSave" />
  </row>
</panel>
```

Register a `title` writer and a `save` action in Java. Pass booleans as
typed inputs, for example `:primary="true"`. The field has a native narration
label, reserves two lines for error text, and only binds Enter when an explicit
submit key is supplied. The button supports optional disabled and checked
states. Choose a stable, unique key for every control. The bundled
`stick:demo/stone` layout also expects `caption`, `draft`, `error` and
`canSave` model values, a `name` writer, and `reset` and `apply` actions.

Use the default at GUI Scale 2, then check your translated captions at your
smallest supported window. Native menu slots still require a
`StickContainerScreen` and its normal binding validation.

Empty fields use a readable muted placeholder. For your own stylesheet,
set `placeholder-color` to an opaque color (or an opaque color token)
independently of `color`, which controls entered text. The normal cascade
also applies to hint color. Minecraft decides when the hint is visible:
it disappears when the box gains focus or contains a value, and long hints
are clipped to the usable text width. Use a real visible label for essential
instructions rather than relying on a placeholder.
