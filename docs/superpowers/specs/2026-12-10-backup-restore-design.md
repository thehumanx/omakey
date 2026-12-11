# Backup and restore — design (draft for approval)

Status: **approved by the developer 2026-12-10.** From the QoL shortlist (`docs/qol-research.md` §11.1).

## Why
The README tells anyone switching from the GitHub APK to the Play build (different signatures, so
an uninstall is required) that their learned words and settings are lost, and to export snippets
first. The same happens on a new phone: `android:allowBackup="false"`, so nothing moves. A user
who has spent months teaching omakey names and slang loses all of it. Snippets already have their
own export (`SnippetTransfer`); nothing else does.

## Goals (developer's decisions, 2026-12-10)
- **One `.omakey` file** the user saves and later opens. Not a bare `.json` or `.txt`: its own
  extension, so it's recognisable as an omakey backup and can't be mistaken for something to edit.
- **Restore is an exact copy.** After restoring, the keyboard is what it was on the phone the file
  came from: same settings, themes, learned words, blocked words, snippets, clipboard history,
  emoji recents, languages and layouts. Nothing is merged with what the new install had.
- **No password** on the file.
- **The user chooses what goes in and what comes back.** Backing up, they tick which parts to
  save; restoring, they tick which of the file's parts to bring in. Each part chosen is restored
  exactly; each part left out stays as it is on this keyboard.
- Works offline, across the two flavors, across phones, and from an older omakey version's file.
- Restoring never crashes on a file from a newer or older build, and never half-applies.

## Non-goals
- Cloud sync or automatic scheduled backups (offline by design; WorkManager is sideload-only).

## Anti-goals
- A restore that leaves the keyboard half old, half new if something goes wrong midway.
- A format coupled to the Room schema, so an old file breaks on the next migration.
- Readable passwords in a file that ends up in Downloads, a chat or a cloud drive.

## Approaches considered
1. **A `.omakey` file through the system file picker (chosen).** Settings → Privacy → "Back up to a
   file" / "Restore from a file", using the system's save and open screens as snippet export
   does. No permission, works for the GitHub→Play switch, the user can see and keep the file.
2. **Android device-to-device transfer** (`dataExtractionRules`, device transfer only). Zero UI, but
   only during new-phone setup, can't help the GitHub→Play switch, and the user never sees what
   moved. Could be added later on top of 1.
3. **A zip of the raw database and preference files.** Exact, but the database file is tied to its
   schema version (a newer file can't open in an older build), and secret snippets would arrive
   unreadable anyway.

## Design
### The `.omakey` file
A zip archive with its own extension (so it can carry clipboard images, which a text file can't):
- `manifest.json`: `{"format":"omakey-backup","version":1,"appVersion":"6.3.0","createdAt":…}`.
  Read first; an unknown `format` or a `version` newer than this build understands is refused with
  a message ("Made by a newer omakey — update first"), before anything changes.
- `data.json`: the sections below, read with `ignoreUnknownKeys = true` (AGENTS.md invariant 6).
- `clipboard/…`: the clipboard images, named as the `clipboard` section refers to them.
- `packs/<id>.zip`: each downloaded language pack, when Languages was ticked.

Saved with `CreateDocument("application/octet-stream")` and a suggested name
`omakey-backup-YYYY-MM-DD.omakey`. Opened with `OpenDocument(arrayOf("*/*"))`, since Android has
no MIME type for `.omakey`, then checked by content (the manifest), not by name. Opening a
`.omakey` from a file manager straight into the restore screen is left for later: matching a
custom extension in an intent filter is unreliable across file managers.

### The parts the user chooses from
Every piece of data belongs to exactly one part, so a choice is never ambiguous. All parts are
ticked by default, on both screens.

| Part | What it holds |
|---|---|
| **Settings** | `omakey_` preference files for keys, gestures, corrections, sound and vibration, bar pages, quick access, clipboard settings, accessibility, emoji skin tone, recent emoji |
| **Themes** | the chosen theme, light/dark, layout style, font, and your own themes (`omakey_theme_prefs`, `omakey_custom_theme_prefs`, `omakey_font_prefs`) |
| **Learned words** | the `words` table, all languages, and blocked words (`omakey_blocked_words`) |
| **Snippets** | every snippet, in order (secret ones as names to re-enter) |
| **Clipboard history** | every clipboard row, pinned and not, with its images |
| **Languages** | which languages are on, their order and layouts (`omakey_locale_prefs`), and the downloaded language packs themselves |

Never in any part: `omakey_install`, `omakey_learned_words_signal`, the update checker's state.
Learned words without Languages is fine: words for a language that isn't on are kept and used if
it's added later, as removing a language already does.

**Backing up:** a sheet lists the parts with a count or size next to each ("412 words",
"38 items, 6 MB"), all ticked. Untick any, then Save. Unticked parts aren't in the file at all.
A part with nothing in it shows greyed out ("No snippets").

**Restoring:** after the file is read, the same list shows only the parts the file has, all
ticked. The heads-up below reflects exactly the parts left ticked.

### Sections in `data.json`
One section per part; a part not chosen at backup is absent, and the manifest lists which are
present.

- `preferences`: grouped by part (`{part: {file: {key: {type, value}}}}`), each file stored whole
  so ints, floats, booleans, strings and string sets round-trip. Which file belongs to which part
  is one table in code (the one above); a new `omakey_*` file not in it fails a unit test, so it
  can't silently go missing from backups.
- `words`: every row of `words` (all languages, counts, saved spellings, explicit flags, times).
- `snippets`: every snippet in order; see secret snippets below.
- `clipboard`: every clipboard history row, pinned and not, with its image file in `clipboard/`.
- `languages`: the installed packs (ids, versions); the pack files are in `packs/`. See Language packs.

### Restore: an exact copy
1. Read and check the whole file into memory and a temporary folder. Any error: stop, nothing
   changed.
2. **Heads-up before anything changes (developer's request).** A sheet says what the file holds
   and what restoring will do, and nothing happens until the user confirms:

   ```
   Restore this backup?
   Made 3 Dec 2026 by omakey 6.3.0

   Bringing in:  ☑ Settings
                 ☑ Themes (3 of your own)
                 ☑ Learned words (412, 9 blocked)
                 ☑ Snippets (14; 2 secret to re-enter)
                 ☐ Clipboard history (38 items)
                 ☑ Languages: English, Spanish, Nepali
                   (Spanish and Nepali packs included, 14 MB)

   These replace what this keyboard has now for the
   parts ticked. Clipboard history stays as it is.
   What's replaced can't be brought back.

              [ Keep what's here ]   [ Restore ]
   ```

   The counts come from the file just read, so they are exactly what will arrive. The last
   paragraph names the parts that stay as they are; if the keyboard has nothing of its own yet (a
   fresh install), it is left out. Restore is disabled with nothing ticked.
3. In one Room transaction, for each ticked part that has tables: empty them (`words`, `snippets`,
   `clipboard_history`), then insert the file's rows. Swap the clipboard image folder for the
   file's only if Clipboard history is ticked.
4. Replace the contents of each preference file that belongs to a ticked part (`clear()` then the
   saved keys, one `commit()` per file). Files of unticked parts aren't touched.
5. Tell the running keyboard to reload (`LearnedWordsSignal`; preference listeners already react),
   then show what came across and, if any, the secret snippets to re-enter.

### Secret snippets (my call, correct it if you disagree)
Secret snippets are the one thing that can't be copied exactly without a password. They are
encrypted with a key that lives only in this phone's Keystore, so the only way to carry them is
to write the password itself into the file in plain text, and with no password on the file that
puts the user's passwords wherever the backup goes. So: their **names** come across, marked
"needs re-entering", and the restore screen lists them so the user can type each one again. The
backup screen says this before saving.

### README
Replace the "export your snippets before you uninstall" warning with "back up to a file, then
restore it after installing".

## Language packs (developer's decision, final: bundle them)
The Languages part carries the downloaded packs themselves, so restoring needs no network and
puts every language back in one step. Each installed pack (`filesDir/languages/<id>/`) is zipped
into the backup as `packs/<id>.zip`, in the same layout a pack download has. Built-in English is
in the APK and isn't copied.

- Backing up, the Languages row shows the size ("English, Spanish, Nepali · 14 MB").
- Restoring, each pack is installed through the existing `LanguagePacks.installFromFile` path,
  which already checks the pack's manifest and format, exactly as "Install from file" does today.
  A pack the restoring build can't read (a newer pack format) is skipped and listed afterwards
  with a button to download it instead; the rest of the restore goes ahead.
- An installed pack newer than the backup's copy is replaced by the backup's, since the restore
  is exact; Settings → Languages offers the update as usual.
- Packs on this keyboard that the file doesn't have are uninstalled when Languages is ticked
  (exact copy), and the heads-up sheet names them ("German will be removed").

## Left to the builder
Final Settings wording, progress and error sheets, and tests: a round trip, an unknown-version file, a file with
unknown keys, a corrupt file leaving everything unchanged, and restore over a keyboard that
already has learned words.
