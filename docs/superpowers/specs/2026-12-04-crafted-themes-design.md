# Crafted themes: design

Date: 2026-12-04 · Status: draft for developer approval

## Intent

omakey gets a small set of finished, designed themes, each built around a painting or a gradient.
The developer's bar is **"premium, never cheap or low quality"**: a theme should look designed,
not computed. The user picks a theme, and that is the only choice they make. Every colour (background, keys,
letters, icons, borders, accent, popups, panels) comes from the theme and goes together.

This replaces the theme-lab spike (`spike/theme-lab`, uncommitted in
`.claude/worktrees/theme-lab`). On the phone the developer found it raw and buggy, with too many
controls for a normal user. We keep the spike's ideas, its omanote paintings and its gradient
definitions. We drop its code.

## Goals

- 18 themes in three groups on the Theme page, shown as a shelf like the sound packs:
  - **omanote themes** (6): Calm morning, Blue afternoon, Aurora, Evergreen meadow, Iridescent
    evening, Silent night. Under the heading, one line says what omanote is, with a link to
    omanote.com.
  - **Gradients** (8): Dawn, Ocean, Lilac mist, Mint, Sunset, Ember, Opal, Forest.
  - **Fun** (4): Paper, Typewriter, Terminal, Graphite.
- Every theme has a light and a dark version and follows the phone's light/dark setting.
- Every surface of the keyboard is legible and intentional on every theme. That covers keys, the
  key popup, long-press popups, the tools/quick-access panel, the suggestion bar, emoji, clipboard,
  emoji search, snippets, number pad, one-handed/floating/split/compact, Grid mode, and inline
  autofill chips.
- Settings opens as fast as it does today, and so does the keyboard.

## Non-goals

- No per-theme controls: no background, key style, fill, blur, texture, font weight or accent
  pickers. The lab's controls are gone.
- No Experiments page.
- No photo backgrounds ("Your photo" needs controls).
- Themes don't change the key sound. The spike's ♪ presets did, and that coupling goes.
- Existing themes and the custom theme editor are not redesigned (see Constraints).

## Anti-goals (a failure even if it "works")

- A white blank popup, an invisible label, a washed-out tile: anything that looks like a bug.
- Colours that visibly jump after the keyboard opens (computed against grey, then recomputed).
- A painting that changes the keyboard's height or layout.
- A theme that looks like a formula: muddy key fills, grey-on-grey, an accent that doesn't belong
  to the painting.

## Constraints

- Light, Dark, Follow system and Wallpaper (the `preset_accent` id) stay exactly as they are, and
  so do custom themes and the theme editor.
- AGENTS.md invariant 6: stored JSON keeps `ignoreUnknownKeys`. Older builds must survive a newer
  build's saved theme. Storing only an id (below) makes this trivial.
- minSdk 26. Lint NewApi must pass. Any blur or effect API that needs Android 12+ needs a fallback
  or is not used.
- APK size: the paintings ship pre-cut and compressed. The budget is about 1.2 MB for all scene
  assets together.
- Play flavor: nothing new in the manifest.
- Anything visual gets mocked first (AGENTS.md "How new work starts", step 3).

## Approaches considered

- **A. Colours worked out ahead of time and polished by hand (chosen).** A build script samples
  each painting and gradient and writes the full palette for light and dark. A human pass then
  adjusts anything that looks off. The app ships finished palettes and does no colour maths at
  runtime. A test pins readability.
- **B. Fix the spike's runtime derivation and cache it.** Rejected: colours stay formula-made,
  which is the source of the white popups and the "computed" look.
- **C. Hand-pick every colour from scratch.** Rejected: 18 themes × 2 modes × about 15 colours,
  with no anchor to the painting. A gets the same control faster.

The developer picked A.

## Design

### What a theme is

`CraftedTheme` (core, new) has:

- `id` (stable, e.g. `omanote_aurora`), `name`, `group`.
- `backdrop`: a `Scene(assetId)`, a `Gradient(spec)`, or a `Solid(color + texture)`.
- `light` and `dark`: each a complete, **opaque** palette for everything that floats (popups,
  panels, tiles, the suggestion bar surface), plus the key colours.
- A fixed `look`: key style (`FROSTED`, `SOLID`, `KEYCAP`, `OUTLINE`), corner shape, an optional
  font (Typewriter and Terminal only), and an optional texture (Paper grain, Terminal scanline
  grain).

Palettes are generated once by `scripts/build_themes.py` into a checked-in Kotlin file
(`CraftedThemes.kt`). They are then hand-edited where the eye disagrees, and the script never
overwrites a hand-edited value. Each value records whether it is `derived` or `tuned`, so a
re-run keeps the tuned ones.

### The rule that fixes the spike's bugs

The palette has two kinds of colour, and every surface uses exactly one:

- **In-place surfaces:** things that sit in the key area, over the painting. These are key faces,
  tools tiles, emoji cells, clipboard cards and suggestion chips. They may be frosted
  (see-through), so the painting stays visible while a panel is open. Their colours are checked
  against the worst point of the painting under them, not against a single assumed colour.
- **Floating surfaces:** things drawn above other content. These are the key popup, long-press
  popup, selected and "on" states (the selected tile, caps lock, the enter key), dialogs and
  autofill chips. They are **always opaque**, with a solid palette colour chosen to sit with the
  painting (typically the painting's average, deepened or lifted, then slightly saturated).

The spike's white popup and blank white tile were floating surfaces drawn from a see-through key
colour by code that assumed it was solid. The rule above fixes that whole class of bug rather than
one surface at a time, and the test sweeps every surface of every theme (see Verification).

The home-row stripe on a painted theme is a palette colour drawn only on the key row, not across
the full width.

### Storage and resolution

- Picking a theme stores an `OmakeyTheme` whose `id` is the crafted id. Its colour fields are a
  fallback copy of the dark palette.
- `resolveTheme` (app/keyboard/ThemeResolution.kt) already maps `preset_auto` and `preset_accent`
  by id. It gains one more case: a crafted id resolves to `CraftedThemes.byId(id)` for the
  current light/dark. So:
  - improving a theme in a later release reaches everyone who picked it;
  - an older build that doesn't know the id still draws the stored fallback colours;
  - an id a later build removes resolves to Dark.
- `OmakeyTheme` gains one nullable field, `backdrop`, which is null for every existing theme. It
  is only ever set in memory by resolution and never stored.

### Drawing the backdrop

- The backdrop draws **behind the key area only**: the box that holds the suggestion strip and key
  grid, measured by the layout. It is drawn with `drawBehind` / `Modifier.paint`. It never
  measures, so it cannot change height. A test checks that the keyboard's measured height is
  identical across Dark and every crafted theme (see Verification).
- Scenes are pre-cut by the script into `tall` (portrait) and `wide` (landscape) crops, about
  1080 px on the long edge, WebP q≈82, light and dark. A tiny `thumb` (≈320 px) is for the Settings
  shelf. They are decoded once at the keyboard's size (`inSampleSize`), off the main thread, and
  cached. Until the bitmap is ready, the backdrop draws the palette's base colour. The key
  colours do not depend on the bitmap, so nothing jumps when it arrives.
- Gradients are drawn in code from the spike's `LabGradients` specs, moved into core.
- Floating and split keyboards draw the same backdrop inside their own rounded shape.

### Settings: the theme shelf

- The Theme page keeps its current top section: Light, Dark, Follow system, Wallpaper, and custom
  themes.
- Below it are three groups with headings, in the sound shelf's style: **omanote themes** (with its
  one-line explainer and link), **Gradients**, and **Fun**.
- Each tile is a real miniature: the painting thumbnail with a few keys drawn in the theme's
  colours and look, and the name underneath. A tap applies the theme, and the live preview above
  updates. The selected tile is ringed.
- Tiles render from thumbnails and precomputed palettes only. No full-size decode and no
  derivation happen in Settings.
- Search: "Theme" keywords gain the group and theme names.

### Interaction with existing settings

These are my calls, and the developer can override them:

- **Grid layout:** works on every crafted theme. Borders use the palette's border colour.
- **Key backgrounds off:** respected. Keys become clear over the backdrop.
- **Key shape:** crafted themes set their own corners. Typewriter is round, Terminal is square,
  and the rest are rounded.
- **Font:** the Font setting applies to all themes except Typewriter and Terminal, whose font is
  part of the look.
- **Use system accent:** ignored on crafted themes. The accent belongs to the painting.

## Verification

- `CraftedThemesTest` (core) runs for every theme × light/dark × every surface `labelOn` is used
  on. It checks that text is ≥ 4.5:1 and icons/decoration ≥ 3:1. On see-through keys it uses the
  worst sampled backdrop point under the keys (the script exports those samples).
- A test checks that every floating-surface colour in every palette is opaque (alpha 0xFF).
- The existing `WcagContrastTest` and `ThemeProvisionGuardTest` stay green.
- Height: a Compose test or a measured-height assertion confirms that the keyboard root measures
  the same with Dark and with a crafted theme.
- The golden English test is untouched (no typing behaviour change).
- Device check list for the developer: open Settings cold (timing), apply each group, the key
  popup, long-press, the tools panel, emoji, clipboard, floating, one-handed, landscape, and
  light/dark switch while the keyboard is open. This is not provable by tests.

## Process

1. **HTML mock first.** Build all 18 themes × light/dark on a keyboard drawn from the real
   rendering code: keys, key popup, tools panel, suggestion bar, and the Settings shelf. The
   developer reviews it in the browser, and the palettes get tuned there. The script's output
   feeds the mock, so the tuned values are the shipped values.
2. Then build the Kotlin, in a new branch from `main` (`feature/crafted-themes`) in its own
   worktree. The sound work stays on `feature/premium-sound`.
3. The spike worktree is discarded once its assets and gradient specs are carried over. Nothing
   else is taken from it.

## Left to the builder

- Exact palette slots beyond today's `OmakeyTheme` fields, if a surface needs one, such as a
  separate `popupSurface`.
- How the script's "tuned" markers are stored.
- Texture rendering (shader vs. a tiled bitmap).
- Final asset sizes within the budget.
