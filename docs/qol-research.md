# Quality-of-life features from other keyboards

Research, December 2026, against omakey 6.2.0. **Built since (released in 6.3.0):** 1.1–1.3 (trackpad: two axes, speed, select mode), 1.7 + 1.12 (Shift case cycle, Tools page while selecting), 2.6 + 2.7 (hold time, Backspace speed), 3.1 (long-press → Never suggest; "more suggestions" not done), 3.8 (Add word), 4.1 (clipboard auto-delete), 4.2 (recent-clip chip). 11.1 (backup) has a design draft in `docs/superpowers/specs/2026-12-10-backup-restore-design.md`. **QoL batch (2026-12-10):** 3.4 + 6.5 (per-app rules and language), 3.5 (↩ revert chip), 3.9 (expand on space, DB v9), 3.10 (smart punctuation: double quotes, dashes and arrows), 3.11 (emoji from the sentence, from the word table), 5.1 (per-emoji skin tone), 5.3 (app side; packs still need the files), 5.7 (hide undrawable emoji; data still 16.0), 6.2 (QWERTZ, AZERTY, Dvorak, Colemak, Colemak-DH), 9.1 (key text size), 11.7 (typing statistics). 6.6: German, Polish, Ukrainian models and packs built (not yet published); Turkish and Hindi blocked on core work. 3.12 is a spec, 5.5 a feasibility report (both in `docs/superpowers/specs/`). What other Android and iOS keyboards do that omakey
could add, finish, or do differently. Nothing here is decided; it is a menu. It supersedes the gap
list in `docs/keyboard-feature-comparison.md`, which predates 6.0 (one-handed, split, snippets,
languages and the spacebar trackpad have all shipped since).

Keyboards surveyed: Gboard, Microsoft SwiftKey, Samsung Keyboard, FlorisBoard,
HeliBoard (OpenBoard's successor), FUTO Keyboard, Fleksy, AnySoftKeyboard, Unexpected Keyboard,
Thumb-Key/Messagease, and on iOS the stock keyboard plus Gboard and SwiftKey for iOS. Sources are
at the end. Where a feature is only seen in a beta teardown it says so.

**Status** says where omakey is today, read from the code, not the settings names:

- **Lacks**: not there at all.
- **Partial**: there, with a named gap.
- **Better elsewhere**: there, but another keyboard does it in a way worth copying.
- **Declined**: omakey has already said no (README "What this isn't"); listed so the choice is
  visible, not re-opened.

**Effort**: S = a day or two, one or two files. M = several days, several files, new settings.
L = weeks, new subsystem or model.

**Constraints** used below: *offline* (no network beyond update check and packs), *flavors*
(Play forbids self-update and outside APK links; WorkManager and notifications live in
`app/src/sideload/`), *minSdk 26*, *TextEditor* (all `InputConnection` access goes through
`core/input/TextEditor`), *clip gate* (clipboard capture stays behind `shouldCaptureClip`),
*Room* (schema change = version bump + migration + exported schema), *golden* (English behaviour
pinned by `golden/en_us.txt`), *not device-testable by tests* (touch, layout, IME window).

---

## 1. Text editing and cursor control

What omakey has today: holding space turns the keys into a blank trackpad (`SpacebarTrackpad`,
`KeyGrid`). Sliding sideways sends one `KEYCODE_DPAD_LEFT/RIGHT` per 10 dp
(`KeyboardViewModel.moveCursor`); sliding up onto a pill selects all. There is no vertical
movement, no selection, and no speed curve. A Tools tab has undo, redo, select all, copy, cut,
paste and clipboard. Shift has no effect on a selection.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 1.1 | **Trackpad selection** (the developer's example) | Lacks | iOS (second finger on the trackpad, or hold-then-move after a firm press), Gboard (slide on Backspace selects words), SwiftKey (cursor arrows + select), HeliBoard (toolbar select keys) | While in trackpad mode, a second finger down (iOS) or a "Select" mode starts a selection anchored at the cursor; moving extends it, lifting keeps it. | M | Use the absolute `selStart/selEnd` the service already gets in `onUpdateSelection` and call `setSelection(anchor, head)` through a new `TextEditor.setSelection`; fall back to DPAD with `META_SHIFT_ON` for apps where `setSelection` is ignored (some WebViews, terminals). *TextEditor*. Multi-touch on top of the existing gesture loop: *not device-testable*. Design detail below. |
| 1.2 | **Two-axis trackpad** (move up/down a line) | Lacks | iOS (free 2-D), Gboard (vertical drag in cursor mode), HeliBoard (up/down toolbar keys) | Vertical slide moves the cursor between lines, so a multi-line note can be navigated without lifting. | S | `KEYCODE_DPAD_UP/DOWN` through `TextEditor.sendKeyEvent`. Single-line fields ignore it harmlessly. The "Select all" pill sits at the top of the grid and would need to move (a corner, or a long hold on it) so a vertical slide doesn't hit it by accident. |
| 1.3 | **Speed-sensitive cursor** | Better elsewhere | iOS, Gboard, SwiftKey | Slow slide = one character per step, fast flick = several, so one swipe crosses a long line. | S | Today every 10 dp is one step whatever the speed. A velocity curve in `KeyGrid`'s trackpad branch; make the step size a setting. *Not device-testable*. |
| 1.4 | **Word-at-a-time jumps** | Lacks | HeliBoard (word left/right keys), Gboard (selection by word on Backspace slide), desktop Ctrl+arrow | A mode or a flick that jumps whole words rather than characters. | S | DPAD with `META_CTRL_ON` works in `EditText`; elsewhere compute word bounds from `textBeforeCursor/textAfterCursor` and `setSelection`. *TextEditor*. |
| 1.5 | **Arrow / editing keys page** | Partial | Gboard (Text editing panel: arrows, select, select all, copy, paste, Home/End), SwiftKey (cursor control arrows), Samsung (Text editing panel), HeliBoard (configurable toolbar) | A panel with ← ↑ → ↓, Select toggle, Home/End, word jump. | M | Tools tab has the clipboard actions but no arrows or Home/End. Could be a new top-strip page (cheap, fits the existing tab system) or a full-height extension like clipboard. |
| 1.6 | **Swipe from Backspace to select what to delete** | Lacks | Gboard, SwiftKey, Samsung, HeliBoard | Touch Backspace and slide left: words highlight progressively; lift to delete, slide back to cancel. | M | omakey already deletes words with a swipe anywhere, so this would be a backspace-only variant giving a preview and cancel. Has to coexist with the surface-wide swipe-left; scope it to a touch that *starts* on Backspace. Use `setSelection` + `deleteSelection` via *TextEditor*. |
| 1.7 | **Shift cycles the case of a selection** | Lacks | Gboard, Samsung, HeliBoard, SwiftKey | With text selected, Shift turns it lower → Title → UPPER. | S | Read `selectedText()`, replace via `commitText`, reselect. Undo should treat it as one step (`UndoHistory`). *TextEditor*. |
| 1.8 | **Double-tap Shift for caps lock** | Has it (correction: `toggleShift` already latches on a double tap) | Gboard, iOS, SwiftKey, Samsung | Two quick taps on Shift lock caps. omakey locks on *hold*. | S | Many switchers expect double-tap; offer it alongside hold. |
| 1.9 | **Shake / three-finger undo** | Lacks | iOS (shake, three-finger swipe left/right, three-finger double tap) | System-level undo gestures. | S–M | omakey has undo/redo buttons; a three-finger left/right swipe on the keys would map cleanly onto `UndoHistory`. Shake needs the accelerometer: skip. *Not device-testable*. |
| 1.10 | **Long-press toolbar keys for a second action** | Lacks | HeliBoard | Hold Copy for Cut, hold Clipboard to paste the last clip, hold an arrow to jump to line start. | S | Cheap way to add power without crowding the Tools tab. |
| 1.11 | **Paste as plain text** | Lacks | Gboard (in clipboard), Samsung | Strip formatting from a rich clip when pasting. | S | `ClipData.coerceToText`; keyboard pastes from history are already plain text, so this is only for the Paste tool (`performContextMenuAction(paste)`, which pastes rich) — swap to `pasteAsPlainText` (API 23+) as an option. |
| 1.12 | **Selection toolbar on selection** | Lacks | Gboard, Samsung (suggestion bar turns into Copy/Cut/Select all when text is selected) | When the host has a selection, the strip offers Cut, Copy, Case, Delete at once. | S | `onSelectionChanged` already fires; switch the top strip to the Tools page (or a slim selection row) while `selStart != selEnd`. |

### Design sketch for 1.1–1.3 (the iOS-style trackpad)

What iOS does: hold space (or press firmly anywhere) → keys blank out → one finger moves a
"floating cursor" in 2-D, snapping to text lines. While still holding, put a second finger
anywhere on the keys → a selection starts at the cursor; moving the first finger extends it; lift
both and the selection stays, with the edit menu available. Gboard ships horizontal-only
cursor drag on space and a separate trackpad mode was seen in a 2026 beta teardown.

A version that fits omakey:

1. **Movement**: keep DPAD events for horizontal moves (works everywhere, as the code comment in
   `moveCursor` explains), add DPAD up/down for vertical, and a velocity multiplier.
2. **Selection**: on second-finger down, record `anchor = current selStart` (from
   `onUpdateSelection`). Each later move computes the new head and calls
   `TextEditor.setSelection(anchor, head)`. Where the host ignores `setSelection`, fall back to
   DPAD with Shift held (`KeyEvent` with `META_SHIFT_ON`), which `EditText` treats as
   extend-selection. Haptic tick per step, as today.
3. **Discoverability**: the trackpad overlay gains a second hint ("2nd finger: select") next to
   the "Select all" pill. Also offer a single-finger path for one-handed users: a "Select" pill
   (beside "Select all") that toggles selection mode while the hold continues.
4. **After lift with a selection**: show the selection row from 1.12 so Copy/Cut is one tap.
5. **Tests**: the anchor/head maths and the lift rules belong in `core/gesture` as pure Kotlin
   next to `SpacebarTrackpad`, unit-tested; the touch handling is *not device-testable*.

---

## 2. Gestures

omakey's gesture set (swipe left delete word, swipe right space, swipe up/down cycle, held space
trackpad, swipe space for language, hold letter for symbols) is already richer than most. Gaps
are around configurability and a few common shortcuts.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 2.1 | **Remappable gestures** | Lacks | FlorisBoard (swipe up/down/left/right and space swipes each pick an action), AnySoftKeyboard, Unexpected Keyboard | A Settings page where each gesture picks its action from a list (delete word, space, cursor, shift, hide keyboard, switch language, undo, nothing). | M | `GesturePreferences` holds booleans for a few; a gesture→action map generalises them. Keep the Fleksy defaults. Settings search index (`SettingsIndex`) needs the new rows. |
| 2.2 | **Swipe down on the keys to hide the keyboard** | Lacks | FlorisBoard, AnySoftKeyboard, Fleksy (legacy) | A two-finger or long downward swipe closes the keyboard. | S | Swipe down is already "cycle back" in omakey; use two fingers, or make it an option in 2.1. `requestHideSelf(0)`. |
| 2.3 | **Two-finger gestures** | Lacks | AnySoftKeyboard (pinch to resize, two-finger swipe), iOS (three-finger undo) | Use multi-touch for less common actions so single-finger gestures stay safe. | M | omakey's touch loop already copes with overlapping fingers for fast typing; two-finger gestures must not misfire during that. *Not device-testable*. |
| 2.4 | **Swipe up from a key for its secondary symbol** | Lacks | Unexpected Keyboard (corner swipes), Thumb-Key, SwiftKey's "flick" options, Samsung (swipe on a key for its upper symbol, keypad mode) | Flick a key up to get the digit or symbol shown on it, faster than a long-press. | M | omakey's swipe-up is surface-wide (restore/save). Only workable as an opt-in mode, and only for a short flick that starts and ends on the same key. Conflicts with 2.1 defaults; flag as optional. |
| 2.5 | **Backspace swipe** | Lacks | see 1.6 | | | |
| 2.6 | **Adjustable long-press delay** | Lacks | Gboard, SwiftKey, HeliBoard, AnySoftKeyboard, FlorisBoard | Slider for how long a hold takes (omakey hard-codes 400 ms in `KeyGrid`). | S | Also affects the trackpad engage time. Pure setting plumbed to two `delay(400)` calls. Accessibility win (see 9). |
| 2.7 | **Key-repeat speed** for Backspace | Lacks | HeliBoard, AnySoftKeyboard, FlorisBoard | How fast a held Backspace repeats, and whether it speeds up to whole words after a while (Gboard, iOS do word-at-a-time after ~ a second). | S | omakey's swipe-left-and-hold already deletes words, so the accelerating held Backspace mostly helps people who never learn the swipe. |
| 2.8 | **Swipe typing (glide)** | Declined | Gboard, SwiftKey, Samsung, iOS (QuickPath), FUTO (FUTO Swipe, now offered for other open-source keyboards), HeliBoard (via a loadable library) | Trace words. | L | README: "Not planned". Recorded only so it is a visible choice. If ever revisited, FUTO says its swipe engine is now available to other open-source projects; check its licence against GPL-3.0 first. |

---

## 3. Suggestions and autocorrect

omakey's engine is its own (n-gram, spatial channel model, contractions, real-word errors,
learning thresholds, one-score ranking since 6.2.0). Most items here are about control and
transparency rather than the model.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 3.1 | **Long-press a suggestion to remove or block it** | Partial | Gboard (drag to bin), SwiftKey (long-press → remove), HeliBoard 2.0 (long-press shows more suggestions and delete), iOS (none) | Hold a chip: "Remove from dictionary" / "Never suggest". | S | omakey has swipe-up to un-learn the word in focus and a Learned words screen. A long-press on any chip is the discoverable path most people expect. Blocking a *built-in* word needs a block list (Room table or prefs); removal of a learned word needs nothing new. *Room* if a table. |
| 3.2 | **Long-press the strip for more suggestions** | Lacks | HeliBoard, AOSP, FUTO | Expands to a grid of 10–15 candidates. | S | omakey cycles with swipe up/down; a grid helps when the right word is fifth. |
| 3.3 | **Autocorrect strength levels** | Partial | SwiftKey (autocorrect + "quick insert"), Samsung, HeliBoard (Modest / Aggressive / Very aggressive), AnySoftKeyboard | Off / Light / Normal / Aggressive instead of on/off. | M | `AutocorrectPolicy` thresholds become a setting. Each level needs an eval run; the golden file pins *Normal* only. *golden*. |
| 3.4 | **Per-app autocorrect / learning rules** | Lacks | SwiftKey (per-app stats), Gboard (none), Samsung (none), FlorisBoard (per-app incognito) | Remember "no autocorrect in Termux", "incognito in this banking app". | M | `EditorInfo.packageName` is available. A small per-package prefs map. Also makes 8.3 easy. |
| 3.5 | **Show why a word was corrected / revert indicator** | Better elsewhere | iOS (corrected word underlined blue; tap to see original), Gboard (backspace reverts) | After a correction, the original is marked so a tap brings back what you typed. | S | omakey has one-backspace revert and swipe-up restore, which are better than Gboard's. What iOS adds is the *visible* hint: briefly show the typed word as the first chip after a correction (some of this exists via the cycle snapshot). |
| 3.6 | **Next-word prediction on by default** | Has it for new installs (correction: on since the 6.0 defaults pass; updated installs kept "off"; the README was stale and is fixed) | Gboard, SwiftKey, Samsung, iOS all on by default | omakey ships it off. | S | A defaults decision, not code. Worth an eval of keystroke savings with it on. |
| 3.7 | **Personal dictionary import/export** | Lacks | Gboard (export), SwiftKey (account sync), HeliBoard (backup/restore all settings + dictionary), FlorisBoard | Learned words to a file for a new phone. | S | Snippets already export via SAF; same pattern for `words`. *offline* fine. Together with 11.1. |
| 3.8 | **Add-word shortcut in Settings** | Lacks | Gboard, SwiftKey, iOS (text replacement) | Type a word into Settings to teach it without typing it three times. | S | The Learned words screen can search, edit and delete, but has no Add (no add path found in `SettingsOverlays.kt`). |
| 3.9 | **Text replacement / shortcuts** | Has it (snippets with codes) | iOS (Text Replacement, syncs), Gboard (personal dictionary shortcuts), Samsung | `omw` → "On my way!". | — | omakey's snippet codes cover it and are richer (placeholders, secret). iOS expands on space; omakey deliberately only offers a chip. Consider an opt-in "expand on space" per snippet. S. |
| 3.10 | **Smart punctuation** | Lacks | iOS (Smart Punctuation: curly quotes, `--` → em dash), Samsung | Straight quotes become “curly”, double hyphen becomes —. | S | Off by default; never in URL/email/password/code fields (reuse `SensitiveField` and input-type checks). |
| 3.11 | **Emoji predictions without a word** | Partial | Gboard, SwiftKey | Emoji suggested from the sentence, not only from the last word. | M | omakey maps word → emoji. Sentence-level needs a small offline table keyed by n-grams; keep it optional. |
| 3.12 | **Bilingual typing without switching** | Lacks | Gboard (multilingual typing), SwiftKey (up to 5 languages at once), iOS 26 (Hindi transliteration with bilingual suggestions), Samsung | Corrections and predictions from two languages at once. | L | Each language has its own model and learned words today, and the layouts differ. A combined scorer over two mapped models is a real project, and the golden file would need a bilingual companion. |
| 3.13 | **Autocorrect a word after the fact by tapping it** | Has it | iOS (tap a red-underlined word for options) | Tap into a word, get alternatives. | — | omakey's CURSOR correction mode already does this. |
| 3.14 | **Contact names in the dictionary** | Lacks | Gboard, SwiftKey, Samsung, Gboard Rambler beta (contacts) | Never "correct" a friend's name. | M | Needs `READ_CONTACTS`, a new runtime permission and a Play data-safety declaration. omakey already leaves unknown capitalised words alone and learns names on swipe-up, so the value is lower. Probably skip. |

---

## 4. Clipboard

omakey: history of 50 unpinned text/image clips + unlimited pinned, long-press to pin, remove or
save as snippet, management in Settings, capture gated by `shouldCaptureClip` (history switch,
incognito, `EXTRA_IS_SENSITIVE`), images up to 8 MB.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 4.1 | **Auto-delete old clips** | Lacks | Gboard (unpinned clips deleted after 1 hour), SwiftKey (cloud history kept 1 hour), Samsung (configurable), HeliBoard (retention time setting) | Unpinned clips older than N (1 h / 1 day / 1 week / never) vanish. | S | Privacy win: today a non-sensitive clip lives until 50 newer ones push it out. Trim on panel open and on capture (no WorkManager needed, so no *flavors* issue). Timestamps already exist. *clip gate* unaffected. |
| 4.2 | **Suggest the latest clip in the strip** | Lacks | Gboard (recent copy chip, also splits out a phone number or link), Samsung, iOS (paste suggestion via the system) | Just after you copy, the strip offers it as a chip for a minute. | S | Must obey the same gate as capture and never offer a sensitive or password-field clip. Gboard also offers *parts* of the clip (an email, a number); keep that for later. |
| 4.3 | **Search clipboard history** | Lacks | Samsung, SwiftKey, Clipboard managers | Filter clips by text. | S | A search field at the top of the panel; Room `LIKE` query. |
| 4.4 | **Swipe a clip away** | Lacks | HeliBoard, Gboard | Swipe left on an entry to delete it (pinned ones resist). | S | Today it's long-press → remove. Panel is a Compose list; `SwipeToDismissBox`. **Coordinate**: another session is editing `ClipboardHistoryExtension.kt`. |
| 4.5 | **Reorder pinned clips** | Lacks | SwiftKey | Drag to order pinned items. | S | `DragReorderList` already exists in `app/design`. Needs an order column: *Room* migration. |
| 4.6 | **Paste the system clipboard on long-press of the clipboard tool** | Lacks | HeliBoard | One hold pastes without opening the panel. | S | Overlaps 1.10. |
| 4.7 | **Clip actions** (open link, call number, merge clips) | Lacks | Samsung (select several clips, paste together), Gboard (split a clip into its email/number/URL) | Multi-select clips and paste them joined; detect a URL or number. | M | Only local parsing; *offline* fine. Lower value. |
| 4.8 | **Cross-device clipboard sync** | Declined in effect | SwiftKey (to Windows), Gboard (Google account), iOS (Universal Clipboard, system) | | L | Needs a server and an account: against *offline*. Skip. |
| 4.9 | **Clear clipboard on lock / after a password paste** | Lacks | Bitwarden-style managers, KeePassDX's keyboard, Samsung (auto-delete) | After pasting a secret snippet, clear the system clipboard after N seconds. | S | Only for clips omakey itself put there (secret snippets go through commitText, not the clipboard, so check whether there's anything to clear). |
| 4.10 | **Respect sensitive flag on Android < 13** | Partial | Gboard (heuristics), Samsung | Pre-33 apps can't set `EXTRA_IS_SENSITIVE`; managers like KeePassDX use the older `android.content.extra.IS_SENSITIVE` string or a label convention. | S | Add the legacy extra key to `shouldCaptureClip`'s check; also skip clips that look like OTPs (6–8 digits) if they came from an SMS app. *clip gate*, *minSdk 26*. |

---

## 5. Emoji and media

omakey: full picker with categories, recent, offline search (CLDR, English), kaomoji, special
characters, global skin tone, word → emoji chips, emoji-aware delete.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 5.1 | **Per-emoji skin tone** (long-press an emoji) | Partial | Gboard, iOS, Samsung, SwiftKey, HeliBoard, FlorisBoard | Hold 👍 to pick its tone; remembered per emoji. | S–M | omakey sets one tone globally. Per-emoji memory is a small prefs map. Multi-person emoji (🧑‍🤝‍🧑 with two tones) are a further step. |
| 5.2 | **Emoji size slider** | Lacks | Gboard (beta then rolled out 2026: up to 5 per row) | Bigger emoji in the panel. | S | Grid cell size from a setting. Accessibility win. |
| 5.3 | **Emoji search in other languages** | Partial | Gboard, iOS, Samsung | Search "gato" for 🐱. | M | Noted in open issues: needs CLDR annotations per language in the packs. Pack format change: see `core/AGENTS.md`. |
| 5.4 | **Emoji kitchen / mashups** | Lacks | Gboard | Combine two emoji into a sticker. | L | Google's sticker images are fetched from Google servers and not open-licensed: *offline* and licensing both say no. Skip. |
| 5.5 | **Stickers from your own images / personal sticker pack** | Lacks | Gboard (custom stickers from photos), Samsung, iOS (Live Stickers from photos) | Save images as stickers and send them with `commitContent`. | M | omakey already sends clipboard images via `commitContent`. A "Stickers" tab that pins images (reuse clipboard image storage) is offline-safe. Subject segmentation (iOS) is out of scope. |
| 5.6 | **GIF search** | Declined | Gboard, SwiftKey, Samsung (Tenor/Giphy) | | L | README: needs ongoing network; declined. A *local* GIF folder (user's own files) would be the offline-compatible alternative, through 5.5. |
| 5.7 | **Emoji newest Unicode version** | Check | FUTO (Unicode 17 in 2026), Gboard | Keep the emoji table current. | S per release | Rendering depends on the phone's font; omakey can show only what the system draws. Worth a check of which Unicode version `emoji` data is at. |
| 5.8 | **Emoji on long-press of Enter / a dedicated emoji row** | Partial | SwiftKey (emoji on Enter long-press), Samsung | Quick emoji without opening the panel. | S | omakey has emoji chips and a configurable side key. A "recent emoji" top-strip page would be cheap. |
| 5.9 | **Handwriting / draw an emoji** | Lacks | Gboard (draw to find emoji, handwriting input) | | L | Needs a recogniser model. Skip. |

---

## 6. Layouts and languages

omakey: QWERTY (+ AZERTY for French), Devanagari and translit for Nepali, three Russian layouts,
symbols pages (Fleksy-style or original), number pads by field type, user long-press symbols,
secondary symbols on keys, compact mode, split mode, side-key choices, language switching.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 6.1 | **Permanent number row** | Partial | Gboard, SwiftKey, Samsung, HeliBoard, iOS (no) | A fifth row of 1–0 above the letters, with long-press symbols. | S–M | omakey has a Numbers page in the top strip, which can be pinned by hiding the other pages — but then suggestions are gone. A real extra row lets both live together. |
| 6.2 | **Alternative layouts for English** (QWERTZ, Dvorak, Colemak, Workman) | Lacks | Gboard, HeliBoard, FlorisBoard, AnySoftKeyboard | | S each | Layouts are data (`Layouts.kt`); the spatial model needs key geometry, which `KeyboardGeometry` takes from the layout. Check the channel model doesn't assume QWERTY neighbours anywhere. |
| 6.3 | **Custom layout editor / import** | Lacks | HeliBoard (custom layouts from text/JSON), FlorisBoard (extensions), AnySoftKeyboard (add-on packs) | Users define their own keys. | L | Layouts already go through `LayoutRepository` and JSON; a file import path is the cheap half (M). *ignoreUnknownKeys* rule applies. |
| 6.4 | **Arrow keys / Ctrl/Tab/Esc row** | Lacks | Unexpected Keyboard, Hacker's Keyboard, HeliBoard (optional) | For terminals and code editors. | M | Likely a niche, but Termux users ask for it. Could be a top-strip page (see 1.5). |
| 6.5 | **Language per app / per field** | Lacks | SwiftKey, Gboard (remembers per app in some versions), iOS (per conversation in Messages) | Return to the last language you used in this app. | S | `EditorInfo.packageName` + a small map. Respect `EditorInfo.hintLocales` too (API 24+) — the app can say which language the field expects. |
| 6.6 | **More languages** | Partial | — | German, Hindi (Devanagari + translit), Turkish, Polish, Ukrainian… | M each | Pipeline exists (`scripts/`). Each one is model + layout + eval. |
| 6.7 | **Full-sized keys option** | Lacks | Gboard (seen in 2026 teardown) | Keys fill their cells with no gaps, making targets bigger. | — | omakey's Grid mode already does this. |
| 6.8 | **Landscape / tablet layout tweaks** | Partial | Gboard, Samsung | Separate height in landscape. | S | Split exists for wide screens; height is one value for both orientations. Store height per orientation. |
| 6.9 | **Hide the keyboard key / switch keyboard key** | Lacks | AOSP, HeliBoard, Gboard (on some navbars) | A key or long-press to switch to another installed IME (e.g. a voice keyboard), or to hide. | S | omakey never calls `shouldOfferSwitchingToNextInputMethod` / `switchToNextInputMethod`. Android draws an IME switcher in the nav bar on gesture nav, but 3-button users and older phones depend on the keyboard. Fits a long-press on the globe or the Quick access panel. |

---

## 7. One-handed use and ergonomics

omakey: floating, one-handed (left/right with side buttons), drag-to-resize, raised position,
edge padding, split on wide screens, compact mode.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 7.1 | **Thumb-arc / curved layout** | Lacks | (none mainstream; Thumb-Key and experimental keyboards) | Keys bent toward the thumb. | L | Skip unless a user asks. |
| 7.2 | **Floating keyboard transparency** | Lacks | Samsung (size and transparency), Gboard (floating, fixed opacity) | Make the floating keyboard see-through to read what's under it. | S | A floating-only alpha setting. Contrast checks don't apply to translucent keys, so cap it. |
| 7.3 | **Swipe a one-handed keyboard to the other side** | Partial | Samsung, SwiftKey (thumb mode handle) | Fling the one-handed keyboard to switch sides instead of tapping a button. | S | Buttons exist; a fling on the side strip is a nice extra. *Not device-testable*. |
| 7.4 | **Auto one-handed in landscape or on big phones** | Lacks | (none) | | — | Skip. |
| 7.5 | **Keyboard bottom gap from gesture bar** | Has it | | | | Bottom offset exists. |
| 7.6 | **Split keyboard on narrow screens, with a gap you size** | Partial | Gboard, SwiftKey (thumb layout), Samsung | Adjustable gap width. | S | `splitOnNarrow` exists; the gap is fixed. |

---

## 8. Haptics and sound

omakey already beats most keyboards here (per-event sounds, crisp effects with strength, sound
packs, works with system touch feedback off).

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 8.1 | **Separate vibration for special keys** | Partial | Samsung, Gboard | Different feel for Backspace/Enter/space vs letters. | — | `TouchFeedbackPlan` already varies by event. Check whether a user can turn feedback off for *just* some events (e.g. no vibration on long-press repeat). |
| 8.2 | **Vibration on key release / both** | Lacks | AnySoftKeyboard, HeliBoard | Choose press vs release timing. | S | Sound moved to press in 6.2.0; haptics may want the same choice. |
| 8.3 | **Silence feedback per app** | Lacks | (none mainstream) | No sound in a meeting app. | S | Falls out of 3.4's per-app map. Low value. |
| 8.4 | **Sound follows system volume stream choice** | Check | Gboard (system), iOS | Which stream the clicks use (media vs notification vs system). | S | Worth confirming so "silent mode" behaves as people expect (the README says it stays quiet on silent). |

---

## 9. Accessibility

omakey: auto-fallback to tap-to-type with TalkBack touch exploration, a manual override,
contrast-checked themes, settings search works with TalkBack. Little else.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 9.1 | **Key text size** | Lacks | Gboard (font size setting, 2025), Samsung, iOS (Bold Text, Larger Text in app) | A slider for letter size on keys. | S | Fonts are chosen already; size is not. Must keep legibility checks. |
| 9.2 | **High-contrast theme / bold letters** | Partial | iOS (Increase Contrast, Bold Text), Samsung (high-contrast keyboard) | A theme tuned for low vision. | S | omakey has contrast-checked themes; add a dedicated high-contrast pair and a bold-letters switch. |
| 9.3 | **Long-press delay and key-repeat settings** | Lacks | see 2.6, 2.7 | Motor accessibility: users with tremor need longer holds. | S | Same item, listed here because this is where users look. |
| 9.4 | **Lift-to-type / touch-typing for TalkBack** | Partial | Gboard, iOS (Direct Touch, Touch typing / Standard typing choice) | Choice between "double-tap to type" and "lift to type" in screen-reader mode. | M | Check what the fallback does today; offer both. Needs a real TalkBack user to test. *Not device-testable*. |
| 9.5 | **Speak key labels, spoken suggestions** | Check | Gboard, iOS | Each key and each suggestion chip announced with a useful label ("suggestion 1 of 3, teacher"). | S | `KeyGrid.kt` has six semantics/contentDescription references: audit coverage of the top strip, clipboard, emoji panel. |
| 9.6 | **Reduce motion** | Lacks | iOS (Reduce Motion), Samsung | Turn off the delete shimmer, panel slides, key-lift animation. | S | Read `Settings.Global.ANIMATOR_DURATION_SCALE` (system "Remove animations") and honour it by default. |
| 9.7 | **Bigger touch targets in Grid** | Has it | | | | |
| 9.8 | **Voice input** | Lacks (planned) | Gboard, SwiftKey, Samsung, iOS, FUTO (offline Whisper), FlorisBoard (hands off to system voice) | | S → L | README plans it. Cheapest: a mic key that switches to the system voice IME (`InputMethodManager` with the voice subtype, or `switchToNextInputMethod`), S. Offline on-device dictation like FUTO (Whisper, GPL-compatible models) is L and adds tens of MB, so it would belong in a downloadable pack. `RecognizerIntent` from an IME needs an activity and on Play the system recogniser may use the network: that breaks the "nothing you type leaves your phone" claim, so it must be labelled. |

---

## 10. Privacy

omakey is already the strictest of the mainstream set: offline, no analytics, incognito,
automatic incognito in password and no-learning fields, sensitive-clip skipping.

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 10.1 | **Clipboard auto-expiry** | Lacks | see 4.1 | | S | Highest privacy value per effort in this report. |
| 10.2 | **Incognito per app** | Lacks | FlorisBoard, see 3.4 | Always incognito in chosen apps. | S | |
| 10.3 | **Auto-incognito in browser private tabs** | Partial | Gboard, SwiftKey | Browsers set `IME_FLAG_NO_PERSONALIZED_LEARNING` in private tabs. | — | omakey already honours that flag (`resetForNewField`); just document it. |
| 10.4 | **Show incognito state clearly** | Check | Gboard (incognito hat on the keys) | A visible marker on the keys, not only in the tools row. | S | Users forget it's on and wonder why nothing is learned. |
| 10.5 | **Lock-screen behaviour** | Partial | iOS, Gboard | Hide clipboard and snippets, and disable learning, while the phone is locked. | S | Secret snippets already hide when locked; do the same for clipboard history (`KeyguardManager.isKeyguardLocked`). |
| 10.6 | **No network at all build** | Partial | HeliBoard (no INTERNET permission), FUTO | | — | Play needs INTERNET for packs. A "no network" option that disables update checks and pack downloads (sideload) already effectively exists via the auto-check toggle. A README line is enough. |

---

## 11. Settings and customisation

| # | Item | Status | Who has it | What it is | Effort | Constraints / notes |
|---|---|---|---|---|---|---|
| 11.1 | **Backup and restore everything** | Partial | HeliBoard (one file: settings, dictionary, layouts), FlorisBoard, AnySoftKeyboard, SwiftKey/Gboard (cloud) | One export with settings, themes, learned words, snippets (not secrets), pinned clips. | M | The README tells Play→sideload switchers they lose learned words: this fixes that. SAF file, offline. Room data + several SharedPreferences. Secrets stay out, as with snippets. Every reader keeps *ignoreUnknownKeys*. |
| 11.2 | **Theme import/export and sharing** | Check | AnySoftKeyboard, FlorisBoard, HeliBoard, SwiftKey (store) | Share a custom theme as a file. | S | Custom themes are JSON already. |
| 11.3 | **Custom key background images** | Lacks | Gboard (photo background), SwiftKey (photo theme), Samsung | A photo as the keyboard background. | M | Crafted themes already draw paintings (`ThemeBackdrop`); user images follow the same path, with the contrast checker picking key colours. Memory on low-end phones: see `onTrimMemory`. |
| 11.4 | **Configurable toolbar / top strip contents** | Partial | SwiftKey (toolbar customiser), HeliBoard (pick and order toolbar keys), Samsung | Pick which tools appear and in what order. | S | Top-strip *pages* can be chosen and ordered; the tools *inside* the Tools page are fixed. |
| 11.5 | **Quick-settings tile for incognito / one-handed** | Partial | — | | S | Quick access exists in the keyboard; a 6.2.0 QS tile exists for light/dark. More tiles are cheap but low value. |
| 11.6 | **First-run setup wizard** | Check | Gboard, SwiftKey, HeliBoard | Enable keyboard → choose it → pick languages → try it. | S–M | Worth checking how a new Play user gets from install to typing. |
| 11.7 | **Typing statistics** | Lacks | SwiftKey (stats: words typed, keystrokes saved, distance), Gboard (none) | Local-only counters. | S | Fun, offline, but anything counting what you type needs care: only counts, never words. Low value. |
| 11.8 | **"What's new" tips about gestures** | Partial | Gboard (tips in the strip), SwiftKey | Teach gestures in context once ("Hold space to move the cursor"). | S | 6.2.0 has What's new in About. One-time chips in the strip would help people find gestures, which is omakey's whole point. |

---

## Shortlist: about ten, ranked by value for effort

1. **Trackpad: two axes, speed curve, and selection** (1.1–1.3, plus 1.12 after lift). The
   developer's own ask and what every iOS switcher expects. M overall but can ship in slices:
   vertical + speed (S) first, then second-finger and "Select" pill selection (M).
2. **Clipboard auto-expiry** (4.1). S, pure privacy gain, no new permission, no *flavors* issue.
3. **Long-press delay and key-repeat settings** (2.6, 2.7, 9.3). S, accessibility, removes a
   hard-coded 400 ms.
4. **Long-press a suggestion: remove / block / more** (3.1, 3.2). S, the most-expected control
   people try first.
5. **Shift cycles the case of a selection, and a selection row in the strip** (1.7, 1.12). S
   each, and they pair naturally with item 1.
6. **Switch to another keyboard / voice hand-off key** (6.9, cheap half of 9.8). S. Gives voice
   input today without building it, and fixes IME switching for 3-button-nav users.
7. **Recent-clip chip in the strip** (4.2). S, behind the same gate as capture.
8. **Backup and restore everything** (11.1). M, and removes the "you lose your learned words"
   warning in the README.
9. **Per-emoji skin tone and emoji size** (5.1, 5.2). S–M, visible polish.
10. **Arrows and Home/End page in the top strip** (1.5, 1.10). M, the editing half that the
    trackpad doesn't cover (precise single steps, terminals).

Close behind: smart punctuation (3.10), key text size (9.1), reduce motion (9.6), language per
app (6.5), Backspace slide-to-select (1.6).

Deliberately not on the list: glide typing, GIF search, cloud sync (declined), emoji kitchen
(network + licensing), contacts dictionary (new permission for little gain), bilingual typing
(L; revisit after more languages).

## Sources

- Gboard 2026 teardown: long-press spacebar trackpad toggle, emoji size, full-sized keys — [Android Authority](https://www.androidauthority.com/gboard-tweaked-cursor-mode-emoji-size-apk-teardown-3682140/); emoji size rollout — [9to5Google](https://9to5google.com/2026/08/19/gboard-emoji-size-setting/); font size setting — [9to5Google](https://9to5google.com/2025/10/15/gboard-font-size-setting/); Rambler dictation — [TechCrunch](https://techcrunch.com/2026/05/12/google-adds-gemini-powered-dictation-to-gboard-which-could-be-bad-news-for-dictation-startups/); Gboard help — [support.google.com](https://support.google.com/gboard/answer/2842292)
- iOS trackpad and selection — [Apple iPhone User Guide](https://support.apple.com/en-jo/guide/iphone/type-with-the-onscreen-keyboard-iph3c50f96e/16.0/ios), [MacRumors how-to](https://www.macrumors.com/how-to/speed-up-text-navigation-iphone-hidden-trackpad/), [How-To Geek](https://www.howtogeek.com/396577/how-to-use-trackpad-mode-on-iphone-and-ipad-to-select-text/); iOS 26 keyboard changes — [MacRumors top changes](https://www.macrumors.com/2025/09/16/ios-26-top-100-changes/), [MacRumors 26.4 accuracy fix](https://www.macrumors.com/2026/03/18/ios-26-4-iphone-keyboard-bug-fix/)
- HeliBoard toolbar long-press actions, clipboard swipe/pin, touchpad on space, more-suggestions — [HeliBoard README](https://raw.githubusercontent.com/Helium314/HeliBoard/main/README.md), [F-Droid](https://f-droid.org/en/packages/helium314.keyboard)
- FUTO Keyboard offline Whisper voice, FUTO Swipe, Unicode 17 — [keyboard.futo.org](https://keyboard.futo.org/), [AlternativeTo news, June 2026](https://alternativeto.net/news/2026/6/futo-keyboard-introduces-more-accurate-swipe-typing-unicode-17-emoji-support-and-more/), [FUTO voice-input](https://github.com/futo-org/voice-input)
- SwiftKey clipboard pinning, 1-hour cloud history, toolbar customiser — [Android Central](https://www.androidcentral.com/swiftkey-now-lets-you-sync-your-clipboard-across-android-and-windows), [Microsoft support: toolbar](https://support.microsoft.com/en-us/topic/how-do-i-access-toolbar-in-microsoft-swiftkey-keyboard-62c63625-ff2a-4e97-bb9b-0004d8a5b6b5), [Microsoft support: clipboard sync](https://support.microsoft.com/en-us/swiftkey-keyboard/how-to-use-microsoft-swiftkey-keyboard-to-copy-and-paste-text-between-swiftkey-and-windows)
- Samsung Keyboard One UI 8.5 toolbar, size and transparency — [SamMobile](https://www.sammobile.com/news/you-can-still-resize-samsung-keyboard-one-ui-8-5-just-not-as-quickly/), [SamMobile hidden features](https://sammobile.com/news/one-ui-feature-focus-samsung-keyboard-tips-tricks-hidden-features), [Samsung support](https://www.samsung.com/us/support/answer/ANS10001592)
- FlorisBoard, AnySoftKeyboard, Unexpected Keyboard, Fleksy and Gboard items not linked above are
  from general product knowledge and were not re-checked against a page in this pass; treat
  those "Who has it" cells as likely, not certain.
