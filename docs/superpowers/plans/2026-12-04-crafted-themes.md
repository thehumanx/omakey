# Crafted Themes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship 18 designed themes (6 omanote paintings, 8 gradients, 4 fun), each with finished light and dark palettes, picked from a shelf on the Theme page.

**Architecture:** A Python builder pre-cuts the paintings and derives a palette per theme and mode. A tuning file holds hand overrides. Both feed a generated Kotlin registry in core and an HTML mock for review. The app stores only the theme id. `resolveTheme` swaps in the shipped palette, plus a transient backdrop/look, at runtime. Floating surfaces get their own opaque palette colour, and the backdrop draws behind the key area without measuring.

**Tech Stack:** Kotlin, Jetpack Compose, kotlinx.serialization, JUnit4 (JVM), Python 3 + Pillow for the builder, plain HTML/JS for the mock.

**Spec:** `docs/superpowers/specs/2026-12-04-crafted-themes-design.md`

## Global Constraints

- minSdk 26. `:app:lintSideloadRelease :app:lintPlayRelease :core:lintDebug :extensions-builtin:lintDebug` pass with zero errors, and no baseline.
- Every `Json` reading stored data keeps `ignoreUnknownKeys = true` (AGENTS.md invariant 6).
- The phone stores only `OmakeyTheme` JSON whose `id` is the crafted id. New `OmakeyTheme` fields are nullable or defaulted, and the backdrop/look fields are `@Transient`.
- Light, Dark, Follow system, Accent ("Wallpaper"), custom themes and the editor behave exactly as before: `WcagContrastTest`, `ThemeResolutionTest`, `ThemeProvisionGuardTest` stay green unchanged.
- Floating surfaces (key popup, long-press popup, selected/"on" states, keyboard dialogs, autofill chips) are opaque (alpha 0xFF) on every crafted theme.
- Text ≥ 4.5:1 (`ThemeDerivation.MIN_TEXT_CONTRAST`), icons/decoration ≥ 3:1 (`MIN_UI_CONTRAST`).
- All scene assets together ≤ 1.2 MB. They live in `app/src/main/assets/themes/`. WebP is already compressed, so `noCompress` is not needed.
- Play manifest unchanged.
- Themes never change the sound setting.
- Copy: the group headings are exactly "omanote themes", "Gradients", "Fun". The omanote line is the developer's wording, collected at the mock review (Task 5). Until then the mock shows "Paintings from omanote · omanote.com". Don't describe what omanote is beyond that without the developer's words.
- Work happens on branch `feature/crafted-themes` from `main`, in worktree `.claude/worktrees/crafted-themes`. Never push, release, sign or install without the developer saying so.

## Review Focus

- **Theme picked, then the app is updated or downgraded.** An older build reads `{"id":"omanote_aurora",…}` and must draw the stored fallback colours, and an unknown crafted id must resolve to Dark rather than crash. Pinned in Task 4.
- **Light/dark flips while the keyboard is open.** Palette and backdrop asset must switch together, with no frame using the dark palette on the light painting. Pinned in Task 4 (resolution is pure) and in the Task 9 device list.
- **Bitmap not yet loaded or failed to decode** (low memory, a corrupt asset). The keyboard draws the palette's `base` colour with the same key colours, and nothing crashes. Pinned in Task 6.
- **Grid mode or "Key backgrounds" off on a painted theme.** Labels sit directly on the painting, so contrast must be checked against the backdrop samples with no key fill. Pinned in Task 3.
- **Floating keyboard, split, and landscape.** The backdrop must use the `wide` crop in landscape and fill the floating card's shape, without changing measured size. Pinned in Task 6 (guard test), and checked on the device.

---

## File map

| File | Responsibility |
|---|---|
| `themes/src/scenes/scene_<id>_<light\|dark>_tall.webp` | Source paintings, moved from the spike. Not shipped. |
| `themes/tuning.json` | Hand overrides per theme/mode/slot. The builder never writes it. |
| `scripts/build_themes.py`, `scripts/themes/recipes.py` | Builder: crops, thumbs, textures, sampling, palette derivation, emitters. |
| `scripts/test_build_themes.py` | Builder tests. |
| `app/src/main/assets/themes/` | Generated: `<id>_<mode>_<tall\|wide\|thumb>.webp`, `tex_paper.webp`, `tex_grain.webp`. |
| `docs/superpowers/mocks/crafted-themes.html` + `crafted-themes.json` | Generated review mock. |
| `core/.../theme/crafted/CraftedTheme.kt` | Types: `CraftedTheme`, `CraftedPalette`, `Backdrop`, `KeyLook`, `ThemeGroup`, `GradientSpec`. |
| `core/.../theme/crafted/CraftedThemeData.kt` | Generated registry values. Do not hand-edit. |
| `core/.../theme/crafted/CraftedThemes.kt` | `all`, `byId`, `toOmakeyTheme`. |
| `core/.../theme/OmakeyTheme.kt` | Adds `floatingSurface`, `@Transient crafted`, and the `floatSurface` getter. |
| `app/.../keyboard/ThemeResolution.kt` | Adds the crafted id case. |
| `app/.../keyboard/ui/ThemeBackdrop.kt` | `Modifier.craftedBackdrop`, `BackdropImages`. |
| `app/.../keyboard/ui/KeyGrid.kt`, `TapPreview.kt`, `KeyboardPlacementUi.kt`, `KeyboardRoot.kt`, `../InlineAutofillStyle.kt` | Route floating surfaces, key looks and backdrop. |
| `app/src/main/res/font/courier_prime.ttf`, `jetbrains_mono.ttf` | Typewriter / Terminal fonts (OFL, Latin subset). |
| `app/.../settings/CraftedThemeShelf.kt` | The shelf. |
| `app/.../settings/SettingsIndex.kt` | Search keywords. |

`core/...` = `core/src/main/kotlin/dev/omakey/core`; `app/...` = `app/src/main/kotlin/dev/omakey/app`.

---

### Task 1: Branch, worktree, and source assets

**Files:**
- Create: `themes/src/scenes/*.webp` (12 files: 6 scenes × light/dark, `tall` sources only)
- Create: `themes/tuning.json` (`{}`)
- Copy in: `docs/superpowers/specs/2026-12-04-crafted-themes-design.md`, this plan

- [ ] **Step 1:** `git worktree add .claude/worktrees/crafted-themes -b feature/crafted-themes main` from `/home/bbk/Codes/omakey`.
- [ ] **Step 2:** Copy the 12 `scene_*_tall.webp` files from `.claude/worktrees/theme-lab/app/src/main/assets/scenes/` to `themes/src/scenes/`. These are 1290×2796 masters; the builder crops `wide` itself. Copy the spec and the plan from the main checkout.
- [ ] **Step 3:** Confirm that `git status` shows only these files, and that `.gitignore` doesn't ignore `themes/`.
- [ ] **Step 4: Commit** `themes: source paintings and crafted-themes spec/plan`.

### Task 2: Builder — assets

**Files:**
- Create: `scripts/build_themes.py`, `scripts/themes/__init__.py`, `scripts/themes/recipes.py`
- Test: `scripts/test_build_themes.py`

**Interfaces:**
- Produces: `recipes.THEMES: list[ThemeRecipe]`, where `ThemeRecipe(id, name, group, backdrop, look, font)`, `backdrop` ∈ `Scene(scene_id, frame)`, `Gradient(light_spec, dark_spec)`, `Solid(light, dark, texture)`. The gradient specs are ported from the spike's `LabGradients.all` (`core/.../theme/ThemeStyle.kt` in the theme-lab worktree). Fun themes take their base colours from the spike's `LabPresets` (`paper`, `typewriter`, `terminal`, `graphite`).
- Produces: `build_assets(src: Path, out: Path) -> dict[str, list[tuple[int,int,int]]]`, which returns the under-key samples per `<id>_<mode>_<tall|wide>`.

Theme ids: `omanote_morning`, `omanote_afternoon`, `omanote_aurora`, `omanote_meadow`, `omanote_evening`, `omanote_night`, `gradient_dawn`, `gradient_ocean`, `gradient_lilac`, `gradient_mint`, `gradient_sunset`, `gradient_ember`, `gradient_opal`, `gradient_forest`, `fun_paper`, `fun_typewriter`, `fun_terminal`, `fun_graphite`.

- [ ] **Step 1: Write failing tests**

```python
def test_every_scene_gets_tall_wide_thumb_for_both_modes(tmp_path): ...
    # 6 scenes × 2 modes × 3 crops = 36 files; tall is 1080 px wide, aspect 1080:900;
    # wide is 1080 px wide, aspect 1080:420; thumb is 320 px wide, same aspect as tall
def test_scene_assets_fit_budget(tmp_path):
    assert sum(f.stat().st_size for f in (tmp_path).glob("*.webp")) <= 1_200_000
def test_samples_are_a_10x8_grid_of_the_key_area(tmp_path):
    # each samples[key] has 80 entries; the key area = bottom 82% of the crop (below the strip)
def test_textures_tile_seamlessly(tmp_path):
    # tex_paper.webp and tex_grain.webp: 256×256, left column == right column wrapped (max channel diff ≤ 2)
def test_recipes_cover_the_18_ids_in_spec_order(): ...
```

- [ ] **Step 2:** `python3 -m pytest scripts/test_build_themes.py -q`. Expected: FAIL (module missing).
- [ ] **Step 3:** Implement `recipes.py` and `build_assets`. Use Pillow and WebP quality 82. The `tall` crop is the bottom of the master, like the spike's `SceneFrame.CONTINUE` (aligned at y = 1.0). The `wide` crop is centred at y = 0.92, like `HORIZON`. Textures are procedural, with a fixed seed so builds reproduce.
- [ ] **Step 4:** Run the tests. Expected: PASS. Note the total asset size in the commit message.
- [ ] **Step 5: Commit** `scripts: crafted theme asset builder` (with the generated `app/src/main/assets/themes/`).

### Task 3: Builder — palettes, tuning, emitters

**Files:**
- Modify: `scripts/build_themes.py`, `scripts/themes/recipes.py`
- Create (generated): `core/src/main/kotlin/dev/omakey/core/theme/crafted/CraftedThemeData.kt`, `docs/superpowers/mocks/crafted-themes.json`
- Test: `scripts/test_build_themes.py`

**Interfaces:**
- Produces palette slots per theme × mode, all ARGB ints. These names are used verbatim in Kotlin (Task 4):
  - `base`: opaque, the backdrop's average under the keys. It is the keyboard background while loading and for Solid themes.
  - `key`, `keySpecial`: may be translucent only when `look == FROSTED`.
  - `keyPressed`, `label`, `accent`, `onAccent`: opaque.
  - `floating`: opaque, used by popups/dialogs/chips.
  - `stripe`: home-row band.
  - `border`: grid and outline.
  - `strip`: suggestion-bar surface, may be translucent.
- Produces `derive_palette(recipe, mode, samples) -> dict[str,int]` and `apply_tuning(palettes, tuning) -> dict`. In `tuning.json` the shape is `{ "<id>": { "<light|dark>": { "<slot>": "#AARRGGBB" } } }`.

- [ ] **Step 1: Write failing tests**

```python
def test_label_reaches_4_5_against_every_sample_through_the_key_fill(): ...   # every theme × mode
def test_label_reaches_4_5_on_bare_backdrop_for_grid_and_no_key_backgrounds(): ...  # fill = 0
def test_floating_and_accent_slots_are_opaque(): ...                           # alpha == 0xFF
def test_label_reaches_4_5_on_floating_and_onAccent_on_accent(): ...
def test_tuning_overrides_win_and_unknown_slots_fail_loudly(): ...
def test_kotlin_emitter_is_deterministic(): ...                                # two runs → identical bytes
```

- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement derivation. Start from the spike's `LabTheme.build` logic (key choice, contrast guard by raising fill, `accentFrom` most-saturated mid-tone). Then add `floating` = `base` moved 18% toward black (dark) or white (light), with saturation ×1.1, and stepped until `label` reaches 4.5:1. The builder **refuses to write** when any check fails. It prints the theme/mode/slot and the measured ratio, following scripts/AGENTS.md's "builders refuse to write a bad model" rule. The emitter writes a `CraftedThemeData.kt` header saying `// GENERATED by scripts/build_themes.py — edit themes/tuning.json, not this file`, plus `crafted-themes.json` for the mock.
- [ ] **Step 4:** Run. Expected: PASS. Run `python3 scripts/build_themes.py` and confirm that it writes both outputs.
- [ ] **Step 5: Commit** `scripts: crafted theme palettes with readability gate`.

### Task 4: Core model, registry, resolution

**Files:**
- Create: `core/.../theme/crafted/CraftedTheme.kt`, `core/.../theme/crafted/CraftedThemes.kt`
- Modify: `core/.../theme/OmakeyTheme.kt`, `app/.../keyboard/ThemeResolution.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/theme/CraftedThemesTest.kt`, `app/src/test/kotlin/dev/omakey/app/keyboard/ThemeResolutionTest.kt`

**Interfaces:**
- Produces:
  - `enum class ThemeGroup { OMANOTE, GRADIENTS, FUN }`
  - `enum class KeyLook { FROSTED, SOLID, KEYCAP, OUTLINE }`
  - `sealed interface Backdrop { data class Scene(val assetId: String); data class Gradient(val spec: GradientSpec); data class Solid(val texture: Texture?) }`, with `enum class Texture { PAPER, GRAIN }`
  - `data class GradientSpec`, moved from the spike, with `colorAt` kept
  - `data class CraftedPalette(base, key, keySpecial, keyPressed, label, accent, onAccent, floating, stripe, border, strip: ColorSpec)`
  - `data class CraftedTheme(id, name, group, backdrop: (dark: Boolean) -> Backdrop, look: KeyLook, shape: KeyShape, fontId: String?, light: CraftedPalette, dark: CraftedPalette)`
  - `data class CraftedLook(val backdrop: Backdrop, val keyLook: KeyLook, val fontId: String?, val base: ColorSpec)`
  - `CraftedThemes.all: List<CraftedTheme>`, `CraftedThemes.byId(id): CraftedTheme?`, `CraftedThemes.isCrafted(id): Boolean` (prefix `omanote_`/`gradient_`/`fun_`), `CraftedTheme.toOmakeyTheme(dark: Boolean): OmakeyTheme`
  - On `OmakeyTheme`: `val floatingSurface: ColorSpec? = null` (stored), `@Transient val crafted: CraftedLook? = null`, `val floatSurface: ColorSpec get() = floatingSurface ?: keyBackgroundPressed`
- Consumes: `CraftedThemeData.kt` from Task 3.

- [ ] **Step 1: Write failing tests**

```kotlin
// CraftedThemesTest
@Test fun `there are 18 themes in spec order and three groups`()
@Test fun `every palette's floating, accent, label and pressed slots are opaque`()
@Test fun `labelOn returns label unchanged on key, special, floating, strip-over-base for every theme and mode`()
    // i.e. the palette already passes; labelOn must not have to rescue it
@Test fun `toOmakeyTheme carries floatingSurface and a crafted look, and keyBackgroundPressed is opaque`()
@Test fun `a stored crafted theme round-trips through ThemeSerializer without the transient look`()
@Test fun `older JSON without floatingSurface still decodes, floatSurface falls back to keyBackgroundPressed`()
// ThemeResolutionTest
@Test fun `a crafted id resolves to that theme's palette for the system's light or dark`()
@Test fun `an unknown crafted id resolves to Dark`()
@Test fun `use system accent leaves crafted themes alone`()
```

- [ ] **Step 2:** `./gradlew :core:testDebugUnitTest --tests '*CraftedThemesTest' :app:testDebugUnitTest --tests '*ThemeResolutionTest'` with JDK 17. Expected: FAIL.
- [ ] **Step 3:** Implement. In `resolveTheme` (the internal, Android-free overload), add a branch before `else` for `CraftedThemes.isCrafted(stored.id) -> CraftedThemes.byId(stored.id)?.toOmakeyTheme(systemDark) ?: Presets.Dark`, and add `&& !CraftedThemes.isCrafted(stored.id)` to the system-accent guard.
- [ ] **Step 4:** Run the full `:core:testDebugUnitTest :app:testDebugUnitTest`. Expected: PASS, including the unchanged `WcagContrastTest`.
- [ ] **Step 5: Commit** `core: crafted theme registry, stored by id`.

### Task 5: HTML mock and developer review (gate)

**Files:**
- Create: `docs/superpowers/mocks/crafted-themes.html` (reads `crafted-themes.json` and `../../../app/src/main/assets/themes/*`)

The mock draws, per theme × mode:

- the keyboard as KeyGrid renders it: QWERTY en-US with secondary hints top-centre at 10sp, the 44dp strip with suggestions, quick access left and emoji right, the spacebar row `?123 ☺ space . ⏎`, and Figtree;
- the G key pressed with its popup;
- the tools panel with one selected tile;
- the Settings shelf.

Toggles are light/dark and Grid mode. Next to each swatch it shows the measured contrast ratios. **Read KeyGrid.kt, KeyboardTopStrip.kt, TapPreview.kt and KeyboardPlacementUi.kt for every element before drawing it** (memory: mock from code, not from setting names).

- [ ] **Step 1:** Build the mock and open it in the built-in browser.
- [ ] **Step 2:** Screenshot each group in light and dark, and send them to the developer.
- [ ] **Step 3: Gate.** The developer reviews. Each fix goes into `themes/tuning.json` (or into the recipes for structural changes). Re-run `python3 scripts/build_themes.py`, reload, and repeat until the developer approves. **Tasks 6–9 do not start before approval.**
- [ ] **Step 4: Commit** `themes: tuned palettes after mock review`.

### Task 6: Backdrop rendering and key looks

**Files:**
- Create: `app/.../keyboard/ui/ThemeBackdrop.kt`, `app/src/main/res/font/courier_prime.ttf`, `app/src/main/res/font/jetbrains_mono.ttf` (+ OFL license text in `app/src/main/assets/licenses/`)
- Modify: `app/.../keyboard/ui/KeyboardRoot.kt`, `app/.../keyboard/ui/KeyGrid.kt`, `app/.../keyboard/ui/FontCatalog.kt`
- Test: `app/src/test/kotlin/dev/omakey/app/keyboard/BackdropGuardTest.kt`

**Interfaces:**
- Produces:
  - `fun Modifier.craftedBackdrop(theme: OmakeyTheme, shape: Shape = RectangleShape): Modifier`. It is a no-op returning `this.background(theme.keyboardBackground…)` when `theme.crafted == null`, so every existing theme draws exactly as today.
  - `object BackdropImages { fun bitmap(context, assetId: String, dark: Boolean, landscape: Boolean, targetWidthPx: Int): ImageBitmap? }`
  - `FontCatalog.resolve` accepts `"typewriter"` and `"mono"`, mapping them to the bundled fonts.

- [ ] **Step 1: Write the failing guard test.** It reads `ThemeBackdrop.kt`'s source, as `ThemeProvisionGuardTest` does, and asserts that it contains none of `.height(`, `.size(`, `fillMax`, `aspectRatio`, `.layout`, `.padding(` and that it draws only via `drawWithCache`/`drawBehind`. A second assertion checks that KeyboardRoot applies `craftedBackdrop` on the same modifier chain that today has `.background(theme.keyboardBackground…)`, and in no other place.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
  - **Bitmaps:** decode with `inSampleSize` to the nearest power of two at or above `targetWidthPx`, on one background executor. Cache with an LRU of 4 entries. Use `wide` when the configuration is landscape. While loading, or if decoding fails, draw `crafted.base`.
  - **Gradients:** draw them with `drawWithCache` brushes.
  - **Textures:** tile `tex_*.webp` with `ImageShader(TileMode.Repeated)`.
  - **Key looks in KeyGrid:**
    - `FROSTED` draws the translucent key colour.
    - `KEYCAP` adds a 2dp bottom shade (key colour mixed 22% toward black), and the press sinks it.
    - `OUTLINE` draws a 1dp `border` stroke with no fill.
    - `SOLID` is today's path.
  - **Home-row stripe:** for crafted themes, draw it only within the key row bounds.
  - **Font:** `crafted.fontId` overrides the Font setting only when non-null.
- [ ] **Step 4:** Run `:app:testDebugUnitTest` and `:app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5: Commit** `keyboard: crafted backdrops and key looks`.

### Task 7: Floating surfaces opaque everywhere

**Files:**
- Modify: `app/.../keyboard/ui/TapPreview.kt:109,139`, the long-press popup in `KeyGrid.kt`, the selected tile and dialogs in `KeyboardPlacementUi.kt`, `app/.../keyboard/InlineAutofillStyle.kt`
- Test: `app/src/test/kotlin/dev/omakey/app/keyboard/FloatingSurfaceGuardTest.kt`

**Interfaces:**
- Consumes: `OmakeyTheme.floatSurface` (Task 4).

- [ ] **Step 1: Write the failing test.** It is a source scan of the four files: every popup, dialog or chip fill uses `theme.floatSurface` or `theme.accent`, and none uses `keyBackground`, `keyboardBackground…copy(alpha`, or `keySpecialBackground`. List the exact call sites as the expected set, so a new popup added later fails until it is classified.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Route each site through `floatSurface`, with labels via `theme.labelOn(theme.floatSurface)`. For existing themes `floatSurface == keyBackgroundPressed`, so the tap preview is pixel-identical. Check the other sites against today's colour, and where they used something else, keep that colour for non-crafted themes via `floatingSurface ?: <old colour>` at that site.
- [ ] **Step 4:** Run all app and core tests. Expected: PASS.
- [ ] **Step 5: Commit** `keyboard: popups, tiles and chips use an opaque floating surface`.

### Task 8: Settings shelf and search

**Files:**
- Create: `app/.../settings/CraftedThemeShelf.kt`
- Modify: `app/.../settings/ThemeSettings.kt` (call the shelf under `ThemePicker`), `app/.../settings/SettingsIndex.kt` (THEME keywords)
- Test: `app/src/test/kotlin/dev/omakey/app/settings/SettingsIndexTest.kt`

**Interfaces:**
- Produces: `@Composable internal fun CraftedThemeShelf(themeRepository: ThemeRepository, currentThemeId: String)`.

- [ ] **Step 1: Write the failing test.** Searching "aurora", "gradient", "omanote" or "typewriter" finds the THEME entry.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement the shelf in the sound shelf's visual language (`SoundPackShelf` in `SettingsComponents.kt`): group headings, a 2-column grid of tiles. Each tile is the `thumb` asset with four keys in the theme's look and its name, and the selected tile has a 2dp ink ring. The omanote heading carries the one-line copy, with "omanote.com" opening `https://omanote.com` via `Intent.ACTION_VIEW`. A tap calls `themeRepository.setTheme(theme.toOmakeyTheme(systemDark))`. Thumbnails are decoded at tile size, off the main thread, and remembered, and the tile draws `base` until the thumbnail is ready. No palette work happens in Settings.
- [ ] **Step 4:** Run the tests and compile. Expected: PASS.
- [ ] **Step 5: Commit** `settings: crafted theme shelf`.

### Task 9: Docs, spike cleanup, full verification

**Files:**
- Modify: `CHANGELOG.md`, `README.md` ("Make it feel like yours" section, non-technical, no class names), `docs/internal/decisions.md`
- Create: `docs/superpowers/checklists/crafted-themes-device-check.md`
- Modify: `app/build.gradle.kts` (`versionCode` +1 for the device build)

- [ ] **Step 1:** Write the device checklist:
  - cold Settings open time vs Dark;
  - apply one theme per group;
  - the key popup and a long-press;
  - the tools panel with a selected tile;
  - emoji, clipboard and emoji search;
  - Grid mode and "Key backgrounds" off;
  - floating, one-handed, split and compact;
  - landscape;
  - a light/dark switch with the keyboard open;
  - keyboard height identical to Dark.
- [ ] **Step 2:** Record the decision in `docs/internal/decisions.md`: crafted themes are stored by id, colours are built ahead of time, and floating surfaces are opaque. Also record why the lab was dropped.
- [ ] **Step 3:** Run the full gate with JDK 17. Every command must pass with zero lint errors.
  ```
  ./gradlew :core:compileDebugKotlin :app:compileDebugKotlin :extensions-builtin:compileDebugKotlin
  ./gradlew :core:testDebugUnitTest :app:testDebugUnitTest
  ./gradlew :app:assembleDebug
  python3 -m pytest scripts/test_build_themes.py -q
  node --test .claude/hooks/test/*.test.mjs
  ./gradlew :app:lintSideloadRelease :app:lintPlayRelease :core:lintDebug :extensions-builtin:lintDebug
  ```
- [ ] **Step 4: Commit** `docs: crafted themes changelog, README, device checklist`.
- [ ] **Step 5:** Tell the developer the work is "not device-tested" and give them the checklist. Ask before installing. Once they confirm the spike is no longer needed, remove the `theme-lab` worktree (`git worktree remove --force .claude/worktrees/theme-lab`, then `git branch -D spike/theme-lab`). That discards uncommitted work, so it needs their yes.
