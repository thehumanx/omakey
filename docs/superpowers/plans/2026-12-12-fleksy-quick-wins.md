# Fleksy quick wins Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A user-set double-tap-space window, and letters-only Dvorak / Colemak / Colemak-DH.

**Architecture:** A new `Int` field on `AutocorrectSettings` read by `KeyboardViewModel`, with a
`SliderSetting` in Settings. Three new `EnglishLayouts` built by the existing `build()`, with an
extra-popup hook for the apostrophe.

**Tech Stack:** Kotlin, Jetpack Compose, SharedPreferences (`PreferenceStore`), JUnit.

**Spec:** `docs/superpowers/specs/2026-12-12-fleksy-quick-wins-design.md`

## Global Constraints
- Window default 500 ms, clamped 300–2000 ms, 100 ms steps. Nothing changes on update.
- Existing layouts (`Dvorak`, `Colemak`, `ColemakDh`) unchanged, ids included.
- New layouts off by default; learned words shared (they're choices of English, not languages).
- JDK 17: `export JAVA_HOME=/usr/lib/jvm/java-17-openjdk`.

## Review Focus
- A stored window outside 300–2000 (hand-edited prefs, future build) → clamped on load.
- Slider shown while double-tap is off → disabled, value kept.
- Letters-only top row keys spread across the full width (renderer spreads rows of weight-1 keys, as QWERTY's 9-key home row) — not device-tested; check on the phone.
- Layout name on the language key / spacebar fits (`shortName` uses `displayName`).
- Apostrophe popup doesn't displace the digit as the last (default) long-press option.

---

### Task 1: Double-tap window setting

**Files:**
- Modify: `core/src/main/kotlin/dev/omakey/core/predict/AutocorrectPreferences.kt`
- Modify: `app/src/main/kotlin/dev/omakey/app/keyboard/KeyboardViewModel.kt` (`shouldConvertDoubleSpaceToPeriod`, drop `DOUBLE_TAP_SPACE_WINDOW_MS`)
- Modify: `app/src/main/kotlin/dev/omakey/app/settings/SettingsComponents.kt` (`DoubleTapSpaceForPeriodToggle`)
- Test: `core/src/test/kotlin/dev/omakey/core/predict/DoubleTapWindowTest.kt`

**Interfaces — Produces:**
- `AutocorrectSettings.doubleTapSpaceWindowMs: Int = 500`
- `AutocorrectPreferences.setDoubleTapSpaceWindowMs(ms: Int)` (stores the clamped value)
- `AutocorrectSettings.Companion.clampDoubleTapWindow(ms: Int): Int` + consts `DOUBLE_TAP_WINDOW_MIN_MS = 300`, `DOUBLE_TAP_WINDOW_MAX_MS = 2000`, `DOUBLE_TAP_WINDOW_DEFAULT_MS = 500`
- Pref key `"double_tap_space_window_ms"`

- [ ] **Step 1: Failing test** `clampDoubleTapWindow`: 100→300, 500→500, 5000→2000; default field is 500.
- [ ] **Step 2: Run** `./gradlew :core:testDebugUnitTest --tests '*DoubleTapWindowTest'` → FAIL (unresolved).
- [ ] **Step 3: Implement** field, consts, clamp, setter, `load()` reads `getInt(KEY, 500)` through the clamp.
- [ ] **Step 4: Run** the test → PASS.
- [ ] **Step 5:** ViewModel compares against `settings.value.doubleTapSpaceWindowMs`.
- [ ] **Step 6:** Under the toggle, a `SliderSetting` (title "Double-tap speed", description = current value as "0.5 s", low "Quick", high "Relaxed", range 300f..2000f, rounded to 100 ms on change, disabled + muted when the switch is off; add an `enabled` param to `SliderSetting` if it lacks one). Add `"double tap speed", "timing"` to `DOUBLE_TAP_PERIOD` search words.
- [ ] **Step 7:** `./gradlew :core:compileDebugKotlin :app:compileDebugKotlin` → BUILD SUCCESSFUL.

### Task 2: Letters-only layouts

**Files:**
- Modify: `core/src/main/kotlin/dev/omakey/core/layout/EnglishLayouts.kt`
- Modify: `app/src/main/kotlin/dev/omakey/app/settings/SettingsIndex.kt` (add "letters only")
- Test: `core/src/test/kotlin/dev/omakey/core/layout/EnglishLayoutsTest.kt`

**Interfaces — Produces:** `EnglishLayouts.DvorakLetters` (id `dvorak_letters_en`), `ColemakLetters` (`colemak_letters_en`), `ColemakDhLetters` (`colemak_dh_letters_en`); `build(..., extraPopups: Map<String, List<String>> = emptyMap())`.

- [ ] **Step 1: Failing tests:**
  - `letters-only rows`: top-row labels are `p y f g c r l` / `q w f p g j l u y` / `q w f p b j l u y`; home and bottom rows equal the originals'.
  - `apostrophe moves to long-press`: `DvorakLetters` `p` popups = `["'", "1"]`; `ColemakLetters` `y` popups = `["'", "9"]`; no key in the three has label `'`.
  - `layouts are named by their own name` updated to `QWERTY, QWERTZ, AZERTY, Dvorak, Dvorak (letters only), Colemak, Colemak (letters only), Colemak-DH, Colemak-DH (letters only)`.
  - Existing tests (26 letters, row weights, digits in order, off by default) cover the new layouts through `choices`.
- [ ] **Step 2: Run** `./gradlew :core:testDebugUnitTest --tests '*EnglishLayoutsTest'` → FAIL.
- [ ] **Step 3: Implement:** `key()` takes extra popups placed after accents, before the position digit (digit stays last). Add the three layouts after their originals in `choices`, and to `offByDefault`.
- [ ] **Step 4: Run** → PASS. Check `shortName` callers; if the name shows on a key, confirm it's elided or short enough.

### Task 3: Prove and record
- [ ] Full commands from AGENTS.md "Prove a change works" (compile, unit tests, lint) → zero failures/errors. Golden file must not move.
- [ ] `CHANGELOG.md` Unreleased entry; `docs/internal/decisions.md` note (letters-only as separate layouts; window default kept at 500).
- [ ] Report "not device-tested" for the slider and the new rows, with what to try on the phone.
