# Premium Sound & Haptics Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace omakey's single click and buzz with a shelf of finished sound packs. Every pack
has per-key variation, sounds for every interaction, and haptics matched to the phone's motor.

**Architecture:**
- An offline Python builder (`scripts/build_sounds.py`) turns licensed recordings and synthesis
  recipes into loudness-matched `.ogg` takes plus a JSON manifest under `app/src/main/assets/sounds/`.
- Pure Kotlin in `core/feedback/` decides which event a touch is, which take plays, how loud, and
  which haptic recipe each motor tier gets (all unit-tested).
- `app/keyboard/KeyboardFeedback.kt` only renders those decisions through SoundPool and
  `Vibrator`.

**Tech Stack:**
- App: Kotlin, Jetpack Compose, SoundPool, `VibrationEffect` (compositions API 30+; Android 16 envelope effects are left out of v1 because
  compositions already give rise/fall), kotlinx.serialization.
- Builder: Python 3 with numpy (via `uv run`), ffmpeg (Vorbis encode, `loudnorm`/`volumedetect`),
  pytest.

**Spec:** `docs/superpowers/specs/2026-12-02-premium-sound-haptics-design.md`

## Global Constraints

- Work on branch `feature/premium-sound`. Agents never push, release, sign, or `adb install`
  without the developer saying so in this session.
- minSdk 26. Guard each haptic API by version:
  - `LOW_TICK`: API 31.
  - Compositions/primitives: API 30.
  - Envelope effects: API 36.
  - Lint NewApi must pass. Use `@SuppressLint` with a reason only where lint can't see the guard.
- No new manifest permissions in either flavor (Play stays `VIBRATE` + `INTERNET`).
- Every `Json` reading the manifest uses `ignoreUnknownKeys = true` (Invariant 6).
- Assets:
  - Add `"ogg"` to `androidResources.noCompress` so SoundPool can open asset file descriptors.
  - `.bin` stays uncompressed.
- Every committed source sample is CC0 or CC-BY, listed in `sounds/SOURCES.md` with URL, author
  and licence. No YouTube-derived audio.
- Shipped sound assets total ≤ 2.5 MB.
- Sound follows ringer mode: silent or vibrate means no sound (unchanged).
- With sound off, typing haptics are exactly today's `PRIMITIVE_CLICK` mapping from
  `FeedbackTuning`.
- Persisted id mapping:
  - `click_crisp` → `clack`
  - `click_deep` → `thock`
  - `click_soft` → `creamy`
  - `click_classic` → `clack`
  - Default is `thock`. If Thock is dropped at the listening checkpoint, the default and
    `click_deep` move to `creamy`.
- User-facing copy, exactly:
  - Under the strength slider when sound is on: "Vibration matches your key sound."
  - When sound is off: "Turn on key sounds to feel each sound's own vibration."
- Prove changes with the commands in `AGENTS.md` ("Prove a change works", JDK 17). Feel,
  latency and haptics are reported as **not device-tested** until the developer has typed on the
  phone.

## Review Focus

1. **Fast typing with overlapping fingers.** A second key goes down before the first lifts. Both
   keys must sound and buzz on their own touch-down, and neither may be cut off.
   → Task 9 test `two pointers down produce two key-down events`.
2. **A touch that becomes a swipe.** The key-down click has already played. The swipe adds its own
   sound but must not add a second keypress, and a cancelled touch must not play a release.
   → Task 9 test `swipe after down plays swipe but no release`.
3. **Held backspace.** It repeats every 60 ms. Level must fall, never rise, and never become a
   continuous buzz. → Task 6 tests `backspace repeats get quieter` and `repeat haptics never
   exceed a keypress`.
4. **Switching packs mid-typing.** The new pack loads asynchronously. Until it's ready the old pack
   keeps playing. Typing must never go silent. → Task 7 test
   `active pack falls back to previous until loaded`.
5. **Vibration-only users.** With sound off, every typing event's haptic recipe equals today's
   click. → Task 6 test `sound off keeps today's typing haptic for every pack`.

---

## Phase A: Sources and builder

### Task 1: Recording shortlist (developer checkpoint)

**Files:**
- Create: `sounds/SOURCES.md`

- [ ] **Step 1:** Search Freesound (licence filter CC0, then CC-BY), OpenGameArt and
  Pixabay-equivalent CC0 libraries for each recorded pack. For each pack, collect at least two
  candidates.
  - Thock: deep, dampened linear.
  - Creamy: lubed linear.
  - Clack: bright, high-pitched.
  - Clicky: blue switch.
  - Typewriter: typebar strike, carriage return, bell.
  - Pencil: pen or pencil on paper, optional.
  - Each candidate needs a separate space bar or big-key sound where the source has one.
- [ ] **Step 2:** Write `sounds/SOURCES.md` with a table per pack:

  | candidate | URL | author | licence | what's in it | per-key takes available |
  |---|---|---|---|---|---|

  Add a "Chosen" column, left empty.
- [ ] **Step 3: Stop.** Send the developer the shortlist with listen links. Downloading files needs
  their explicit OK, per file. Freesound downloads need their account, so they may download the
  files themselves into `sounds/src/<pack>/`. Resume Phase A Task 4 only once the files are
  present. Tasks 2–3 and Phase B don't wait.

### Task 2: Builder core (`scripts/build_sounds.py`)

**Files:**
- Create: `scripts/build_sounds.py` (PEP 723 header declaring `numpy`; run as
  `uv run scripts/build_sounds.py`)
- Create: `scripts/sounds/recipes.py` (pack recipes, Task 3 fills in)
- Create: `scripts/test_build_sounds.py`

**Interfaces:**
- Produces the output layout `app/src/main/assets/sounds/<packId>/<event>_<n>.ogg`, mono, 44.1 kHz.
- Produces `app/src/main/assets/sounds/manifest.json`:
  ```json
  {"version":1,"packs":[{"id":"thock","takes":{"letter":["thock/letter_0.ogg", "..."],"space":["..."]}}],
   "interface":{"panel_open":["interface/panel_open_0.ogg"], "...": []}}
  ```
  - Event keys are the snake_case names of Task 3's `FeedbackEvent`.
  - A pack's missing interface events fall back to `interface`.
- Functions:
  - `synth_*(params) -> np.ndarray` (float32, −1..1);
  - `cut_takes(path: Path, max_ms: int) -> list[np.ndarray]` (onset detection on recordings);
  - `normalise(x, target_lufs: float) -> np.ndarray`;
  - `verify(x, *, min_rms_db=-60.0, max_peak_db=-1.0, max_ms=400) -> None` (raises `ValueError`
    with the reason);
  - `encode_ogg(x, path)` (writes WAV to a temp file, then a **separate** ffmpeg pass to Vorbis,
    per decisions.md §11);
  - `build(out_dir: Path) -> dict` (returns the manifest).

- [ ] **Step 1: Write failing tests**

  ```python
  def test_verify_rejects_digital_silence():
      with pytest.raises(ValueError, match="silent"):
          verify(np.zeros(4410, dtype=np.float32))

  def test_verify_rejects_clipping():
      with pytest.raises(ValueError, match="peak"):
          verify(np.ones(4410, dtype=np.float32))

  def test_normalise_hits_target_within_1db():
      x = 0.01 * np.sin(np.linspace(0, 2000, 4410)).astype(np.float32)
      assert abs(measured_lufs(normalise(x, -20.0)) - -20.0) < 1.0

  def test_encoded_file_is_not_silent(tmp_path):
      p = tmp_path / "t.ogg"; encode_ogg(synth_click(), p)
      assert ffmpeg_mean_volume_db(p) > -60.0   # the §11 incident check

  def test_manifest_lists_every_written_file(tmp_path):
      m = build(tmp_path)
      for pack in m["packs"]:
          for files in pack["takes"].values():
              for f in files: assert (tmp_path / f).exists()
  ```

- [ ] **Step 2:** Run `uv run --with numpy --with pytest pytest scripts/test_build_sounds.py -v`.
  Expected: FAIL (module missing).
- [ ] **Step 3:** Implement the functions above. Loudness can be a short-window RMS-based estimate
  (these are sub-400 ms one-shots). Document the choice in the script header. `build()` takes
  its recipes from `recipes.py`, which for now holds only one test pack.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit: `scripts: sound pack builder with silence/peak/loudness checks`.

### Task 3: Synthesized packs and interface family

**Files:**
- Modify: `scripts/sounds/recipes.py`
- Modify: `scripts/test_build_sounds.py`
- Generated: `app/src/main/assets/sounds/{kalimba,raindrop,bubble,retro,interface}/…`

**Interfaces:**
- Consumes Task 2's builder.
- Produces packs `kalimba`, `raindrop`, `bubble`, `retro` and the shared `interface` family. The
  `interface` family covers: `panel_open`, `panel_close`, `page_swipe`, `toggle_on`, `toggle_off`,
  `action`, `cursor_step`, `variant_pick`.
- Kalimba produces `letter_0` … `letter_9` as **ten pitches** of one pentatonic scale (C major
  pentatonic across two octaves). Task 7 maps a key's column to a pitch index. All other packs'
  letter takes are variations of one sound.

- [ ] **Step 1: Write failing tests**

  ```python
  REQUIRED = ["letter","space","enter","backspace","modifier","swipe","swipe_delete"]

  def test_every_pack_covers_typing_events(built):
      for pack in built["packs"]:
          for e in REQUIRED: assert pack["takes"].get(e), f"{pack['id']} lacks {e}"

  def test_letters_have_four_to_six_takes_except_kalimba(built):
      for pack in built["packs"]:
          n = len(pack["takes"]["letter"])
          assert n == 10 if pack["id"] == "kalimba" else 4 <= n <= 6

  def test_interface_quieter_than_typing(built_audio):
      assert built_audio.lufs("interface", "panel_open") <= built_audio.lufs(built["packs"][0]["id"], "letter") - 6

  def test_kalimba_pitches_are_pentatonic(built_audio):
      # fundamental of each take within 15 cents of C-major-pentatonic notes
      ...

  def test_total_asset_size_under_budget(tmp_path):
      build(tmp_path); assert dir_size(tmp_path) <= 2_500_000
  ```

  Fill in the Kalimba test body with a peak-of-FFT pitch estimate.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Write the recipes. Targets:
  - **Kalimba:** plucked tine, about 350 ms decay, soft attack. Space is a low root note, Enter a
    two-note chord.
  - **Raindrop:** a short resonant blip with a falling pitch. Space is a heavier drop.
  - **Bubble:** a rising-pitch pop, under 80 ms.
  - **Retro:** square-wave blips. Enter is a rising 3-note chirp.
  - **Interface:**
    - `panel_open` rises and `panel_close` falls; they're mirror images of each other.
    - `toggle_on` is higher than `toggle_off`.
    - Everything is 6 dB or more below letters.

  Every take gets a small random detune and envelope variation (seeded, so builds reproduce).
- [ ] **Step 4:** Run `uv run scripts/build_sounds.py`, then the tests. Expected: PASS.
- [ ] **Step 5:** Commit the recipes, tests and generated assets:
  `sounds: synthesized fun packs and interface family`.

### Task 4: Recorded packs (after Task 1 files arrive)

**Files:**
- Modify: `scripts/sounds/recipes.py`
- Modify: `sounds/SOURCES.md` (fill the "Chosen" column)
- Add: `sounds/src/<pack>/*` (developer-approved files only)
- Generated: `app/src/main/assets/sounds/{thock,creamy,clack,clicky,typewriter,pencil}/…`

**Interfaces:**
- Consumes `cut_takes()` and the Task 3 tests (they now cover these packs too).
- Recorded packs also produce `release` takes (quieter key-up), and Typewriter's `enter` includes
  the bell.

- [ ] **Step 1:** Add the test `test_recorded_packs_have_release_takes` (thock, creamy, clack,
  clicky, typewriter each have ≥ 2 `release` takes, each ≥ 8 dB below their letter takes) and
  `test_every_source_file_is_listed_in_SOURCES_md`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Write the recipes. Use `cut_takes`, a high-pass at 60 Hz, gentle noise
  reduction, and tone shaping toward the pack character. Where a recording lacks body (likely
  Thock), layer a synthesized low resonance of about 150–250 Hz under the recorded transient.
- [ ] **Step 4:** Run the build and tests. Expected: PASS.
- [ ] **Step 5: Stop for a listening check.** The developer listens on the phone (Task 10 build).
  Any pack they reject is removed from `recipes.py` and from Task 5's registry. If Thock is
  removed, apply the Creamy fallback from Global Constraints.
- [ ] **Step 6:** Commit: `sounds: recorded keyboard packs (CC0/CC-BY, see sounds/SOURCES.md)`.

## Phase B: Pure decisions in core

### Task 5: Events, packs, ids

**Files:**
- Create: `core/src/main/kotlin/dev/omakey/core/feedback/FeedbackEvent.kt`
- Create: `core/src/main/kotlin/dev/omakey/core/feedback/SoundPacks.kt`
- Modify: `core/src/main/kotlin/dev/omakey/core/feedback/HapticSoundPreferences.kt`
  (`SoundChoices` → delegate to `SoundPacks`; load maps legacy ids)
- Test: `core/src/test/kotlin/dev/omakey/core/feedback/SoundPacksTest.kt`

**Interfaces — produces:**

```kotlin
enum class FeedbackEvent(val manifestKey: String) {
    LETTER("letter"), SPACE("space"), ENTER("enter"), BACKSPACE("backspace"), MODIFIER("modifier"),
    RELEASE("release"), SWIPE("swipe"), SWIPE_DELETE("swipe_delete"), CURSOR_STEP("cursor_step"),
    VARIANT_PICK("variant_pick"), PANEL_OPEN("panel_open"), PANEL_CLOSE("panel_close"),
    PAGE_SWIPE("page_swipe"), TOGGLE_ON("toggle_on"), TOGGLE_OFF("toggle_off"), ACTION("action");
    val isTyping: Boolean // LETTER..RELEASE, SWIPE, SWIPE_DELETE
}
object FeedbackEvents { fun forKeyDown(code: Int, isCharacter: Boolean): FeedbackEvent }
enum class HapticCharacter { DEFAULT_CLICK, SOFT_LOW, SOFT, SHARP, DOUBLE, HEAVY, QUICK, LIGHTEST }
enum class PackGroup { KEYBOARDS, FUN }
data class SoundPack(val id: String, val displayName: String, val group: PackGroup, val haptic: HapticCharacter, val hasRelease: Boolean)
object SoundPacks {
    val all: List<SoundPack>            // order = shelf order
    const val DEFAULT = "thock"
    fun byId(id: String): SoundPack     // legacy ids mapped, unknown -> DEFAULT
}
```

`forKeyDown`:
- `SPACE` → SPACE
- `ENTER` → ENTER
- `BACKSPACE` → BACKSPACE
- any other `SpecialKeyCode` → MODIFIER
- character keys → LETTER

Haptic per pack, from the spec table:
- thock: SOFT_LOW
- creamy: SOFT
- clack: SHARP
- clicky: DOUBLE
- typewriter: HEAVY
- kalimba: SOFT
- raindrop: LIGHTEST
- bubble: QUICK
- retro: SHARP
- pencil: LIGHTEST

- [ ] **Step 1: Write failing tests:**
  - `legacy ids map to packs`: the four mappings from Global Constraints, plus `"nonsense"` →
    thock;
  - `key codes map to events` (each `SpecialKeyCode` constant; `'a'.code` with `isCharacter`);
  - `pack ids are unique and shelf has both groups`;
  - `every pack id has a manifest folder` (reads `../app/src/main/assets/sounds/manifest.json`
    relative to the core module dir; skip with `Assume` if absent).
- [ ] **Step 2:** Run `./gradlew :core:testDebugUnitTest --tests '*SoundPacksTest'`.
  Expected: FAIL.
- [ ] **Step 3:** Implement. `HapticSoundPreferences.load` keeps the raw stored string.
  `SoundPacks.byId` does the mapping at read time, so nothing is rewritten on disk and a
  downgrade still finds its old id.
- [ ] **Step 4:** Run. Expected: PASS. `InstallDefaultsTest` still passes: the `CRISP` pin keeps
  its legacy id.
- [ ] **Step 5:** Commit.

### Task 6: Haptic recipes and levels (extends `FeedbackTuning`)

**Files:**
- Modify: `core/src/main/kotlin/dev/omakey/core/feedback/FeedbackTuning.kt`
- Modify: `core/src/test/kotlin/dev/omakey/core/feedback/FeedbackTuningTest.kt` (existing tests
  are re-expressed over `FeedbackEvent`, keeping their assertions)

**Interfaces — produces:**

```kotlin
enum class HapticTier { RICH, AMPLITUDE, BASIC }
enum class HapticPrimitive { CLICK, TICK, LOW_TICK, THUD, QUICK_RISE, QUICK_FALL }
sealed interface HapticRecipe {
    data class Composition(val steps: List<Step>) : HapticRecipe { data class Step(val primitive: HapticPrimitive, val scale: Float, val delayMs: Int) }
    data class OneShot(val durationMs: Long, val amplitude: Int) : HapticRecipe
    data class Preset(val heavy: Boolean, val tick: Boolean) : HapticRecipe
    data object None : HapticRecipe
}
object FeedbackTuning {
    fun haptic(event: FeedbackEvent, character: HapticCharacter, tier: HapticTier, strength: Float, soundOn: Boolean, repeat: Int = 0): HapticRecipe
    fun soundVolume(event: FeedbackEvent, volume: Float, repeat: Int = 0): Float
    fun fallbackFor(primitive: HapticPrimitive): HapticPrimitive? // LOW_TICK->TICK->CLICK, THUD->CLICK, QUICK_*->TICK, CLICK->null
}
```

Rules to pin:
- If `soundOn == false`, every typing event uses `DEFAULT_CLICK`, i.e. today's `primitiveScale`
  click / one-shot / preset.
- SWIPE stays boosted.
- Interface events are always ≤ 0.6× the LETTER scale (RICH) or amplitude (AMPLITUDE), and are
  `None` on BASIC except toggles, which get a tick preset.
- `repeat > 0` (held backspace, cursor steps) scales by `0.85^repeat`, floored at 0.5×, so it
  never rises.
- Sound levels relative to LETTER: SPACE and ENTER +1.5 dB, MODIFIER −3, RELEASE −8,
  interface −6 or lower, CURSOR_STEP −12.
- Backspace repeats step down 1 dB each, floored at −6.

- [ ] **Step 1: Write failing tests:**
  - `sound off keeps today's typing haptic for every pack`;
  - `interface haptics lighter than typing on every tier`;
  - `backspace repeats get quieter`;
  - `repeat haptics never exceed a keypress`;
  - `DOUBLE character is two clicks within 40 ms on RICH`;
  - `every primitive has a fallback chain ending in CLICK`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Commit.

### Task 7: Take choice, Kalimba pitch, pack loading order

**Files:**
- Create: `core/src/main/kotlin/dev/omakey/core/feedback/TakePicker.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/feedback/TakePickerTest.kt`

**Interfaces — produces:**

```kotlin
data class TakeChoice(val index: Int, val rate: Float, val gain: Float)
class TakePicker(private val random: kotlin.random.Random) {
    fun next(event: FeedbackEvent, takeCount: Int): TakeChoice   // never the same index twice in a row per event (takeCount>1); rate in 0.97..1.03; gain in 0.84..1.0 (≈ −1.5 dB)
    fun kalimba(column: Int, row: Int, takeCount: Int): TakeChoice // fixed index (column + 2*row) mod takeCount, rate 1, gain jittered
}
class ActivePack { fun request(id: String); fun markLoaded(id: String); val playing: String } // plays previous until requested is loaded
```

- [ ] **Step 1: Write failing tests:**
  - `never repeats a take` (10,000 draws, seeded);
  - `rate and gain stay in range`;
  - `kalimba same key same note`;
  - `active pack falls back to previous until loaded`;
  - `single take always index 0`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Commit.

## Phase C: App

### Task 8: Engine and new `KeyboardFeedback` surface

**Files:**
- Modify: `app/src/main/kotlin/dev/omakey/app/keyboard/KeyboardFeedback.kt`
- Delete: `app/src/main/kotlin/dev/omakey/app/keyboard/SoundCatalog.kt`
- Create: `app/src/main/kotlin/dev/omakey/app/keyboard/SoundManifest.kt`
- Modify: `app/build.gradle.kts` (`noCompress += "ogg"`)
- Modify: `extensions-api/src/main/kotlin/dev/omakey/extapi/OmakeyExtension.kt`
- Test: `app/src/test/kotlin/dev/omakey/app/keyboard/SoundManifestTest.kt`

**Interfaces:**
- Consumes Tasks 5, 6 and 7.
- Produces:

```kotlin
interface KeyboardFeedback {
    fun onKeyDown(code: Int, isCharacter: Boolean, column: Int = 0, row: Int = 0)
    fun onKeyUp()                                   // RELEASE if the active pack hasRelease
    fun play(event: FeedbackEvent, repeat: Int = 0)
}
data class SoundManifest(val packs: Map<String, Map<FeedbackEvent, List<String>>>, val interfaceFamily: Map<FeedbackEvent, List<String>>) {
    fun takes(packId: String, event: FeedbackEvent): List<String> // pack, else interface family, else pack LETTER for typing events
    companion object { fun parse(json: String): SoundManifest }   // ignoreUnknownKeys = true; unknown event keys skipped
}
// extensions-api, both with default bodies:
fun typingFeedback() {}    // emoji/text inserts -> LETTER
fun closeFeedback() {}     // -> PANEL_CLOSE ; keyFeedback() stays -> ACTION
```

Engine rules:
- SoundPool `maxStreams = 8`. SoundPool priority: typing 2, interface 1.
- Load the `interface` family plus the active pack at startup. Load another pack on `request()`
  (`ActivePack`). Settings previews load on demand and play once loaded.
- Tier detection extends today's `hapticForm` by checking each primitive with
  `areAllPrimitivesSupported`, and walks `fallbackFor` per step.
- Debug builds read `debugForceTier` (Task 10) when set.

- [ ] **Step 1: Write failing tests:**
  - `parses manifest and ignores unknown keys`;
  - `missing interface event falls back to family`;
  - `missing typing event falls back to pack letter`;
  - `real manifest parses and every pack resolves every event` (reads
    `src/main/assets/sounds/manifest.json`).
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*SoundManifestTest'`.
  Expected: FAIL.
- [ ] **Step 3:** Implement `SoundManifest`, then rewrite `VibratorKeyboardFeedback` and
  `NoOpKeyboardFeedback` against the new interface.
- [ ] **Step 4:** Run the tests plus
  `./gradlew :app:compileDebugKotlin :extensions-builtin:compileDebugKotlin`. Call sites will fail
  to compile: that's expected and fixed in Task 9. Commit together with Task 9.

### Task 9: Call sites, key-down timing, release

**Files:**
- Modify: `app/src/main/kotlin/dev/omakey/app/keyboard/ui/KeyGrid.kt` (pointer DOWN/UP handling,
  `handleGestureEvent` near line 1075, long-press branches near lines 315–380, cursor drag near
  line 545, accent/peek drag near line 578)
- Modify: `KeyboardRoot.kt`, `KeyboardTopStrip.kt`, `KeyboardPlacementUi.kt`,
  `EmojiSearchBar.kt`, `SnippetsStrip.kt`
- Modify: `extensions-builtin` callers of `keyFeedback()`
- Create: `core/src/main/kotlin/dev/omakey/core/feedback/TouchFeedbackPlan.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/feedback/TouchFeedbackPlanTest.kt`

**Interfaces:**
- Produces a pure per-pointer decision so KeyGrid stays thin:

```kotlin
class TouchFeedbackPlan {
    fun down(pointerId: Long, code: Int, isCharacter: Boolean): FeedbackEvent?   // null for SPACER/0
    fun swipeCommitted(pointerId: Long): Boolean   // true once per pointer; marks it so up() won't release
    fun up(pointerId: Long, cancelled: Boolean): FeedbackEvent?  // RELEASE or null
}
```

Today the click plays when `GestureEvent.KeyTap` resolves, which is on lift. It moves to
pointer-down:
- `KeyGrid` calls `feedback.onKeyDown` on each pointer's DOWN.
- Remove `feedback.onKeyPress()` from the `KeyTap` branch, the `SpacebarSwipe.typesSpace` branch,
  and the `KeyLongPress` type-the-base-character fallback. Their down already sounded.
- Swipes keep `play(SWIPE)` / `play(SWIPE_DELETE)`.
- On UP, play RELEASE only for a resolved tap.

Call-site map:

| Site | Event |
|---|---|
| backspace repeat loop | `play(BACKSPACE, repeat = n)` |
| caps-lock hold | `MODIFIER` |
| spacebar trackpad engage | `VARIANT_PICK` |
| each cursor step | `CURSOR_STEP` with a running repeat |
| accent/symbol popup open and each highlighted-option change | `VARIANT_PICK` |
| quick-settings toggles in `KeyboardPlacementUi` | `TOGGLE_ON`/`TOGGLE_OFF` by the new state |
| quick-access open/close, emoji/clipboard/extension select, language picker open | `PANEL_OPEN` |
| close buttons / `host.close()` | `PANEL_CLOSE` |
| top-strip pager settling on a new page | `PAGE_SWIPE` (fired from the pager's `settledPage` change, not from each drag frame) |
| toolbar tools, snippets, suggestion accept, emoji-search buttons | `ACTION` |
| emoji inserts in built-in extensions | `typingFeedback()` |

- [ ] **Step 1: Write failing tests:**
  - `two pointers down produce two key-down events`;
  - `swipe after down plays swipe but no release`;
  - `cancelled touch plays no release`;
  - `spacer key plays nothing`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement `TouchFeedbackPlan`, then migrate every call site in the table.
  `grep -rn "onKeyPress\|onSwipe" app/src extensions-builtin/src` must return nothing afterwards.
- [ ] **Step 4:** Run the full AGENTS.md compile, test and lint set. Expected: all pass.
- [ ] **Step 5:** Commit Tasks 8 and 9: `feedback: per-event sounds and haptics, click on
  touch-down`.

### Task 10: Settings shelf (mock first)

**Files:**
- Create: `docs/superpowers/mocks/sound-shelf.html` (throwaway, per AGENTS.md "anything visual")
- Modify: `app/src/main/kotlin/dev/omakey/app/settings/SettingsComponents.kt`
  (`FeedbackSettingsSection`, replace `SoundChoicePicker`)
- Modify: `core/src/main/kotlin/dev/omakey/core/feedback/HapticSoundPreferences.kt` (add
  `debugForceTier: HapticTier?`, key `debug_force_haptic_tier`)
- Modify: `app/src/main/kotlin/dev/omakey/app/settings/SettingsIndex.kt` (search entries for the
  new rows)
- Test: `app/src/test/kotlin/dev/omakey/app/settings/SettingsIndexTest.kt`

- [ ] **Step 1:** Build the HTML mock. It shows two groups ("Keyboards", "Just for fun"), the
  selected state, the copy lines from Global Constraints, and sound on vs off. **Stop** for the
  developer's approval and final pack names. Update `SoundPacks.displayName` with the names they
  choose.
- [ ] **Step 2:** Write the failing test: `settings search finds key sound shelf by pack name`
  (e.g. "thock").
- [ ] **Step 3:** Implement:
  - The shelf from the approved mock.
  - Tapping a pack selects it and plays the preview phrase. The phrase is a coroutine, cancelled
    if another pack is tapped:
    - letters at 0, 110, 230, 330, 450 ms;
    - SPACE at 600;
    - letters at 720, 830, 950;
    - BACKSPACE at 1100;
    - ENTER at 1300;
    - each letter followed by RELEASE 70 ms later if the pack has one.
  - The copy line under the strength slider switches on `soundEnabled`.
  - The shelf stays visible when sound is off. Tapping a pack there selects it and previews
    haptics only, with the off-copy shown.
  - A "Force haptic tier" row appears only when `BuildConfig.DEBUG` (Auto / Rich / Amplitude /
    Basic).
- [ ] **Step 4:** Run the tests, compile and lint. Expected: pass.
- [ ] **Step 5:** Commit.

### Task 11: Cleanup, measurement, docs

**Files:**
- Delete: `app/src/main/res/raw/{click_crisp,click_deep,click_soft,key_click,swipe_swoosh}.ogg`
- Modify: `docs/internal/decisions.md` (§11: new architecture, YouTube-source removal,
  key-down move, sound-off rule)
- Modify: `CHANGELOG.md`, `README.md` (non-technical; mention that vibration matches the sound
  while sounds are on)
- Create: `docs/superpowers/checklists/sound-device-check.md`

- [ ] **Step 1:** Delete the raw files. `grep -rn "R.raw.click\|R.raw.key_click\|R.raw.swipe"`
  must return nothing. Run `./gradlew :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 2:** Write the device checklist. It covers, per pack:
  - fast two-thumb typing;
  - held backspace;
  - each panel open and close;
  - quick-settings toggles;
  - top-strip page swipe;
  - silent mode;
  - sound off (haptics unchanged).

  It also has a latency method: screen recording with internal audio at 60 fps, counting frames
  from key highlight to the audio onset; more than about 30 ms fails. And a "friend's budget
  phone" section for the AMPLITUDE/BASIC tiers.
- [ ] **Step 3:** Update the docs.
- [ ] **Step 4:** Run the full AGENTS.md verification set. Expected: all pass.
- [ ] **Step 5:** Commit. Report "not device-tested" and hand the developer the checklist. If
  their latency check fails, the next step is the spec's Java low-latency `AudioTrack` path, as
  a new plan.
