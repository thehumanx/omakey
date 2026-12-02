# Premium sound & haptics — design

Date: 2026-12-02 · Status: draft for developer approval

## Intent

omakey can't out-feature Gboard or SwiftKey, so it has to win on feel. Someone tries it, and the
typing itself makes them stay. The goal is to "bring the joy back to typing on Android" on a
flagship and on a budget phone alike. Sound and haptics are where most of that feel comes from.

Personalisation is **picking a finished sound from a shelf**. The developer was explicit: users
should not spend time on setup. They tap through a few sounds, hear them, pick the one that feels
right, and they're done.

## What exists today (2026-12-02)

- `KeyboardFeedback` has three events: `onKeyPress`, `onSwipe`, `onSwipeDelete`.
  `VibratorKeyboardFeedback` plays one SoundPool sample and one haptic per event.
- Five bundled samples in `app/src/main/res/raw`:
  - `click_crisp`, `click_deep` (the default) and `click_soft`: single keystrokes cut from
    recordings.
  - `key_click`: the synthesized "Classic".
  - `swipe_swoosh`.
- **Every key plays the identical clip.** Letters, space, Enter, backspace, every quick-settings
  tile, panel open and close button, toolbar action and extension button all call
  `onKeyPress()`. That's about 60 call sites across `KeyGrid`, `KeyboardTopStrip`, `KeyboardRoot`,
  `KeyboardPlacementUi`, `EmojiSearchBar`, `SnippetsStrip` and Settings.
- Haptics use `PRIMITIVE_CLICK` at a scale on capable motors (see `FeedbackTuning` for the
  measured reasons), then fall back to one-shot buzzes, then to the preset click. A swipe is a
  stronger click. Nothing else varies.
- Settings has haptic on/strength, sound on/volume, and a 4-item sound list with tap-to-preview.
- **The three recordings were cut from YouTube videos** (developer, 2026-12-02; links not kept).
  Their licence was never checked, and the repo is public. They are replaced by sources with a
  known licence (see Constraints) and deleted from the tree. Scrubbing them from git history and
  old releases is **not** planned; that would mean rewriting public `main`, and stays the
  developer's call if they want it later.

## Goals

1. **A shelf of finished sound packs**, in two groups:
   - **Keyboards:** premium mechanical and typewriter character.
   - **Just for fun:** novelty.

   Each pack is complete. It covers every event below, with haptics paired to it.
2. **Never machine-gun.** Every pack has several takes per letter key, and consecutive presses
   never repeat the same take. Each press also gets a small random pitch and level change. Space,
   Enter, backspace and modifiers have their own sounds, because big keys sound bigger.
3. **Non-letter interactions get their own voice**: panels, quick settings, the extension bar
   swipe, toggles and popups. Each is distinct from typing, quieter than typing, and recognisable
   without looking.
4. **Audio and haptics are designed as one event.** A pack's sound character picks its haptic
   character. A deep "thock" pairs with a soft, low tick. A bright "clack" pairs with a sharp
   click.
5. **Every phone gets the best its hardware can do.** Flagships get richer haptics than budget
   phones (developer: a worse result on a budget phone is no reason to deny it to a high-end
   one). Budget phones get a tier tuned for their motor, not a weaker copy.

## Non-goals

- A sound builder or mixer (switch × keycap × case). The shelf is the customisation.
- Downloadable or user-imported sound packs. The packs are bundled. Downloadable packs can reuse
  the language-pack pipeline later.
- Per-app sound profiles.

## Anti-goals

- **Added touch-to-sound lag.** A late click feels broken on every phone.
- Fun packs that are annoying after a minute. A novelty pack must still be pleasant at the
  2,000th keystroke.
- Loudness jumps when switching packs, or a UI sound louder than typing.
- Shipping any sample whose licence we can't name.

## Constraints

- Public repo, so every sample must be **CC0** (preferred) or CC-BY.
  - CC-BY sources get credited in a `SOURCES.md` next to the source audio, and on the About
    screen.
  - Every shipped file traces to a source URL, author and licence in that file.
- Invariants that apply: `.bin` stays uncompressed (no impact). Play flavor manifest stays
  `VIBRATE` + `INTERNET` (no new permission). Lint NewApi with minSdk 26: every newer haptic API
  is version-guarded.
- Incident from `decisions.md` §11: an audio pipeline produced digital silence that still
  "played". The build script must check every output for silence and peak/loudness and fail
  loudly.
- Persisted `soundChoice` ids (`click_crisp`, `click_deep`, `click_soft`, `click_classic`) are on
  phones. They must keep mapping to a sensible pack.
- Silent/vibrate ringer mode keeps muting sound, as today.

## Approaches considered

- **A. Generate everything with code.** No licence risk and fully regenerable. But synthesized
  mechanical boards tend to sound plasticky, and the "Keyboards" group is where realism matters
  most.
- **B. Process real recordings only.** Most realistic, but it depends entirely on finding clean,
  licensed, per-key recordings of premium boards. A search on 2026-12-02 found CC0 keystroke
  material on Freesound and OpenGameArt, but thin on premium "thock". Novelty packs would still
  need sources.
- **C. Hybrid (chosen by the developer).**
  - Real CC0/CC-BY recordings drive the Keyboards group.
  - Synthesis drives the fun packs and the interface sounds.
  - One build script produces every pack, so all packs share the same structure, loudness
    target and haptic pairing.
  - The developer has no recordings of their own, so sourcing from open libraries is part of
    this work.
  - Where no good recording exists for a board character, the builder may layer a recorded
    transient (the "tick" of contact) over a synthesized body (the resonance of case and plate).
    That's still approach C.

## The design

### 1. Events (what makes a sound)

`KeyboardFeedback` grows from three intent methods to one per event class below. Call sites pass
intent, never a sample.

| Event | Fires on | Character |
|---|---|---|
| Letter | character key down | the pack's main voice, 4–6 takes |
| Space | space down | bigger, lower, stabiliser-ish |
| Enter | Enter down | the heaviest key; typewriter packs ding here |
| Backspace | backspace down and each auto-repeat | slightly duller; repeats get lighter, never louder |
| Modifier | shift, symbols, language, emoji key | short, lighter than a letter |
| Swipe | suggestion cycling, swipe-insert-space | as today, but its own sound |
| Delete word | swipe-left delete | the swoosh, voiced per pack |
| Cursor step | spacebar trackpad / cursor drag, per step | tiny tick, haptic-led, very quiet sound |
| Variant pick | long-press popup appears / slide to a new variant | soft tick |
| Panel open / close | emoji, clipboard, quick settings, language picker, extension panels | a rising / falling pair |
| Page swipe | top strip / extension bar settles on a new page | a soft detent |
| Toggle on / off | quick-settings toggles (incognito, one-handed, autocorrect…) | two distinct pitches, so state is audible |
| Action | toolbar buttons (undo, copy, paste…), snippets, suggestion accept | a neutral tap |

**Key release.** Rich packs may also define a quieter release sound. Real boards make one, and it
is a big part of a premium feel. The release sound plays only if the key-up path can trigger it
without delaying the key-down sound. Whether that's feasible is left to the builder (see
"Left to the builder").

**Extensions.** The existing `keyFeedback()` extension hook maps to "Action".

### 2. Packs (the shelf)

**Pack structure.** A pack is a named set of samples per event plus a haptic character.

**Interface sounds.** Panel, page, toggle and cursor events default to one shared, quiet,
synthesized interface family. That way, switching typing sounds never makes the interface feel
like a different product. A fun pack may override them in its own style (e.g. 8-bit panel
blips).

**Proposed shelf** (names are working titles; the developer approves final names):

| Group | Pack | Character | Source | Haptic character |
|---|---|---|---|---|
| Keyboards | **Thock** | deep, foam-dampened heavy linear | recordings (+ synthesized body if needed) | soft, low tick |
| Keyboards | **Creamy** | smooth lubed linear, muted top end | recordings | soft tick |
| Keyboards | **Clack** | bright, crisp, high-pitched | recordings | sharp click |
| Keyboards | **Clicky** | tactile blue-switch click-jacket | recordings | double tick (press + click) |
| Keyboards | **Typewriter** | vintage typebar strike; Enter = carriage return + bell | recordings | heavy click; thud on Enter |
| Just for fun | **Kalimba** | each letter a note in a pentatonic scale, so typing is never out of tune | synthesized | soft tick |
| Just for fun | **Raindrop** | droplets on glass; space a heavier drop | synthesized | very light tick |
| Just for fun | **Bubble** | soft pops | synthesized | quick tick |
| Just for fun | **Retro** | 8-bit blips; a chirp on Enter | synthesized | sharp tick |
| Just for fun | **Pencil** | pen/pencil on paper, nearly silent | synthesized or recording | lightest tick |

"Classic" (the old synthesized click) is retired. Ids already on phones map as follows:

- `click_crisp` → Clack
- `click_deep` → Thock
- `click_soft` → Creamy
- `click_classic` → Clack

`SoundChoices.DEFAULT` becomes **Thock**, the closest character to today's default "Deep".

**Kalimba** maps notes by key position (row/column), not by letter. Then any layout or language
plays in tune, and the same word always plays the same little phrase.

### 3. The sound engine

- **Variation.** Round-robin across a key's takes. Never play the same take twice in a row.
  Add about ±3% random pitch (SoundPool rate) and about ±1.5 dB random level per press.
- **Repeat taming.** Auto-repeat backspace and fast cursor steps step down in level. Held keys
  never build up into a buzz.
- **Polyphony.** Raise from 4 streams so fast typing doesn't cut tails off.
  - Each event class has a priority. Letters and Enter outrank interface sounds.
- **Loudness.** The build script normalises every pack to one loudness target.
  - Events then sit at fixed offsets below the letter sound. Interface sounds sit clearly below
    typing.
  - The user's volume slider stays a single multiplier on top.
- **Latency.** Before deciding on the engine, measure touch-to-sound on the developer's phone and
  on one budget phone if one is available.
  - The measurement method is left to the builder. It must not use injected input (Invariant 9).
  - SoundPool stays unless the measurement shows it adds lag the user would hear. In that case
    move to a low-latency path (AAudio/Oboe) for typing sounds only.

### 4. Haptics by motor tier

The tiers below extend today's `FeedbackTuning`. The strength slider still scales every tier.

| Tier | Detected by | What packs get |
|---|---|---|
| **Rich** | primitives supported (API 30+) | the full primitive palette: `CLICK`, `TICK`, `LOW_TICK` (API 31), `THUD`, `QUICK_RISE`/`QUICK_FALL`; composed sequences (Clicky's press+click, a rise/fall for panel open/close); Android 16+ envelope effects where available |
| **Amplitude** | amplitude control, no primitives | short one-shots shaped per event (length + amplitude), kept above the ~20 ms floor `FeedbackTuning` documents |
| **Basic** | neither | the phone's predefined click/tick/heavy-click per event; panel and interface events get none or the lightest preset, never a long buzz |

- Each pack declares its haptic character (column above). Each tier renders that character as
  well as the motor can.
- Interface events are haptically lighter than typing on every tier.
- **Sound off means today's haptics** (developer, 2026-12-02). A pack's haptic character only
  applies while key sounds are on. With sound off, every key keeps the current tuned
  `PRIMITIVE_CLICK` feel, so vibration-only users notice no change. Panel, toggle and cursor events
  may still get their own lighter haptics with sound off. That doesn't change how typing feels.
- Each composition must be checked for support at runtime, and fall back to the next tier per
  effect (not per phone) when a primitive is missing.

### 5. Settings: the shelf

- The sound picker becomes a two-group shelf ("Keyboards", "Just for fun").
- Tapping a pack selects it and plays a **short typed phrase in that pack**, not a single click:
  a few letters, a space, a backspace, Enter, with the paired haptics. Someone can tell "feels
  right" from that in a second, which a lone click can't do.
- Haptic and volume sliders stay as they are.
- **Say plainly that vibration follows the sound.**
  - Under the haptic strength slider, while sound is on: "Vibration matches your key sound."
  - While sound is off: "Turn on key sounds to feel each sound's own vibration."
  - The shelf preview plays the paired haptic too, so the link is felt as well as read.
  - The same point goes in the CHANGELOG/README entry.
- Per AGENTS.md "anything visual": mock the shelf (HTML or a Settings lab composable) for the
  developer before building it.

### 6. Build pipeline

A new `scripts/build_sounds.py`, reproducible and committed. It:

- reads source recordings plus a per-pack recipe;
- does the synthesis for synthesized packs and interface sounds;
- cuts takes;
- for the recordings in a pack, removes noise, balances their tone, and (where needed) layers a
  synthesized body;
- normalises loudness;
- encodes mono Vorbis into `app/src/main/res/raw` (or `assets/sounds/`, builder's call);
- writes a pack manifest the app reads;
- verifies every output: no digital silence, peak and loudness within target, length within
  bounds.

Source recordings and `SOURCES.md` live in-repo (e.g. `sounds/src/`). Two rules:

- Only licensed material is committed.
- Size budget: the shipped packs together stay under about 2.5 MB of APK.

## Verification

- **Unit tests:**
  - every pack covers every event (directly or via the interface family);
  - the manifest parses;
  - old ids map to packs;
  - the take-order never repeats;
  - tier selection;
  - `FeedbackTuning` mappings.
- **Script self-check:** silence, loudness and peak checks fail the build.
- **Not provable by tests: feel.** Results get reported as "not device-tested" until the
  developer has typed with each pack on the phone. The developer gets a short checklist per pack:
  - fast typing;
  - held backspace;
  - opening and closing each panel;
  - toggling quick settings;
  - silent mode.
- Lint must pass on both flavors (NewApi for the haptic APIs).

## Left to the builder

- Exact source recordings. Show the developer a shortlist with listen links and licences before
  committing any.
- Synthesis methods and parameters for each synthesized pack.
- Number of takes per event (within the 4–6 letter guideline) and exact level offsets.
- Resource layout (`res/raw` vs `assets`) and manifest format (keep `ignoreUnknownKeys` if JSON,
  per Invariant 6).
- How to measure latency without injected input.

## After the first device test (developer, 2026-12-02)

The synthesized keyboards were rejected outright ("nothing sounds like I am typing on a
keyboard"), along with Raindrop and Retro. What changed:

- **The original clicks are back under their own ids and names:** Deep (the default), Crisp,
  Soft and Classic. Each is re-cut from its recording: dead air trimmed, a clean fade, matched
  loudness, slight pitch variants, and lower variants for the wide keys. No release sounds.
- **Shelf:** Deep, Crisp, Soft, Classic, plus Kalimba, Bubble and Pencil. Thock, Creamy, Clack,
  Clicky, Typewriter, Raindrop and Retro are gone. Old test-build ids map back.
- **Tapping a sound no longer previews it.** You hear it by typing.
- **Vibration was dropped by Android.** It was being sent as TOUCH usage, which the system
  ignores when the phone's touch feedback is off. It is now sent as HARDWARE_FEEDBACK (API 33+).
- **Per-pack vibration character is off:** every pack uses the tuned click. Matching vibration
  can come back once it can be felt and judged on the phone.
- **A newly chosen pack loads the moment it's picked**, and nothing plays until it's ready.
  The old pack never plays in its place (reported bug).

## Decided while building

- **The keyboard packs are generated too (developer, 2026-12-02: "you generate").** This
  replaces approach C's recordings. Thock, Creamy, Clack, Clicky, Typewriter and Pencil are
  synthesized in `scripts/sounds/boards.py`, modelled on the parts of a real keystroke: the
  bottom-out impact, case and plate modes, stabilisers on wide keys, spring ping, the click
  jacket, the release, and room reflections. No recorded audio ships, so licensing is moot.
  Pencil sits 10 dB below the other packs, matching "Nearly silent" on the shelf.

## Decided while planning

- **Sound and haptics move to touch-down.** Today they fire when a tap resolves, which happens on
  finger lift. A real key sounds when pressed, so the keystroke now plays on pointer-down. A touch
  that turns into a swipe keeps its down click and adds the swipe sound. Release sounds play on
  lift for resolved taps in packs that have them.
- **Android 16 envelope effects are out of v1.** Primitive compositions already give the rise and
  fall needed for panel open and close.

## Calls made after the builder check (marked so the developer can overrule)

- **Latency threshold & engine.**
  - "Audible lag" means sound starts more than about 30 ms after the visual key press, measured
    by recording screen and audio together (a high-speed camera or a screen recording with
    internal audio), never with injected input.
  - If the threshold is exceeded, first try a Java-only low-latency `AudioTrack`
    (`PERFORMANCE_MODE_LOW_LATENCY`) with a small mixer.
  - Native code (NDK/Oboe) only with the developer's explicit OK, since it adds a build surface
    the repo doesn't have.
- **A Keyboards pack without good recordings.**
  - Ship it hybrid: a recorded transient over a synthesized body.
  - If it still doesn't sound right to the developer, drop it from v1 rather than block the
    release.
  - If Thock is dropped, `click_deep` maps to Creamy and Creamy becomes the default.
- **Extension feedback.**
  - `extensions-api` is in-process and built-in only (see `OmakeyExtension.kt`), not a
    third-party contract.
  - So it gains typed hooks. Emoji inserts play "Letter", and closing a panel plays only
    "Panel close", never Action plus close.
  - `keyFeedback()` stays as a default that maps to "Action".
- **Testing tiers.**
  - The developer has access to a friend's budget phone. That's the real test for the Amplitude
    and/or Basic tier and for latency on weak hardware. The developer installs and runs it; agents
    don't (Production rules).
  - A hidden debug-build-only "force haptic tier" switch still lets the lower tiers be felt on the
    developer's own phone between those sessions.

## Developer sign-off needed later

- Final pack names.
- The source shortlist.
- The shelf mock.
