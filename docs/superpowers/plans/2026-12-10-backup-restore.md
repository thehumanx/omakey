# Backup and Restore Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Back the keyboard up to one `.omakey` file and restore it exactly, part by part, with a heads-up before anything changes.

**Architecture:** Pure, unit-tested core in `core/backup/` (parts, file format, zip reading and writing, the restore plan that drives the heads-up), and a thin Android layer in `app/backup/` that gathers data from SharedPreferences, Room, the clipboard image folder and installed language packs, and writes it back. Settings → Privacy gets a "Backup" section with two sheets.

**Tech Stack:** Kotlin, kotlinx.serialization, `java.util.zip`, Room (`withTransaction`), Jetpack Compose, Storage Access Framework (`CreateDocument` / `OpenDocument`).

**Spec:** `docs/superpowers/specs/2026-12-10-backup-restore-design.md`

## Global Constraints
- File: zip with `manifest.json`, `data.json`, `clipboard/<name>`, `packs/<id>.zip`. Suggested name `omakey-backup-YYYY-MM-DD.omakey`, saved as `application/octet-stream`, opened with `OpenDocument(arrayOf("*/*"))`, recognised by its manifest, never its name.
- Manifest: `format = "omakey-backup"`, `version = 1`, `appVersion`, `createdAt`, `parts` (ids present).
- Every `Json` reading the file has `ignoreUnknownKeys = true` (AGENTS.md invariant 6).
- No password. Secret snippets never carry their text; only their names, listed after restore.
- Restore is exact per ticked part, untouched per unticked part, and nothing changes before the user confirms or if reading fails.
- Never in any part: `omakey_install`, `omakey_learned_words_signal`, `omakey_update_prefs`.
- No Room schema change. No new permissions (Play manifest stays `VIBRATE` + `INTERNET`).
- Reading a file applies the same zip-slip and size caps as `PackInstaller` (entries resolved inside the temp folder; bytes counted while written). Caps: 2 000 entries, 200 MB total.
- Built-in English (`en_US`, in the APK) is never copied or removed.

## Review Focus
1. **A file made by a newer omakey** (version 2, or a part id this build doesn't know): refused before anything changes if the version is newer; an unknown part is ignored and not shown. Test in Task 2.
2. **A truncated or non-omakey file picked by mistake** (a photo, a half-downloaded backup): "This isn't an omakey backup", nothing changed. Test in Task 2.
3. **A malicious archive** (`../` entry names, a zip bomb): rejected while reading. Test in Task 2.
4. **A preference file added later and forgotten** in the parts table: a unit test fails. Test in Task 1.
5. **Restore while the keyboard is open**: words reload (`LearnedWordsSignal.bump()`), languages re-register, preferences flow through existing listeners. Not unit-testable; on the device checklist in Task 6.

---

### Task 1: Backup parts and preference ownership

**Files:**
- Create: `core/src/main/kotlin/dev/omakey/core/backup/BackupPart.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/backup/BackupPartTest.kt`

**Interfaces:**
- Produces: `enum class BackupPart(val id: String, val title: String) { SETTINGS("settings","Settings"), THEMES("themes","Themes"), WORDS("words","Learned words"), SNIPPETS("snippets","Snippets"), CLIPBOARD("clipboard","Clipboard history"), LANGUAGES("languages","Languages") }` with `companion fun fromId(id: String): BackupPart?`, and `object BackupPrefs { val OWNER: Map<String, BackupPart>; val NEVER: Set<String> }`.

OWNER, exactly:
- SETTINGS: `omakey_accessibility_prefs`, `omakey_autocorrect_prefs`, `omakey_clipboard_prefs`, `omakey_emoji_prefs`, `omakey_emoji_recents_prefs`, `omakey_gesture_prefs`, `omakey_haptic_sound_prefs`, `omakey_layout_prefs`, `omakey_learning_prefs`, `omakey_prediction_prefs`, `omakey_quick_access_prefs`, `omakey_top_strip_tab_prefs`
- THEMES: `omakey_theme_prefs`, `omakey_custom_theme_prefs`, `omakey_font_prefs`
- WORDS: `omakey_blocked_words`
- LANGUAGES: `omakey_locale_prefs`

NEVER: `omakey_install`, `omakey_learned_words_signal`, `omakey_update_prefs`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `every preference file in the code belongs to a part or is excluded`() {
    val names = listOf(File("src/main"), File("../app/src/main"))
        .flatMap { it.walkTopDown().filter { f -> f.extension == "kt" }.toList() }
        .flatMap { Regex("""PREFS_NAME = "(omakey_[a-z_]+)"""").findAll(it.readText()).map { m -> m.groupValues[1] }.toList() }
        .toSet()
    assertTrue(names.size >= 20)
    assertEquals(emptySet<String>(), names - BackupPrefs.OWNER.keys - BackupPrefs.NEVER)
}
@Test fun `no file is both owned and excluded`() = assertEquals(emptySet<String>(), BackupPrefs.OWNER.keys intersect BackupPrefs.NEVER)
@Test fun `part ids round trip and unknown is null`() {
    BackupPart.entries.forEach { assertEquals(it, BackupPart.fromId(it.id)) }
    assertNull(BackupPart.fromId("stickers"))
}
```

- [ ] **Step 2: Run, expect FAIL** — `./gradlew :core:testDebugUnitTest --tests '*BackupPartTest'` (unresolved `BackupPrefs`).
- [ ] **Step 3: Implement `BackupPart.kt`** with the tables above.
- [ ] **Step 4: Run, expect PASS.**

---

### Task 2: The `.omakey` format, reading and writing

**Files:**
- Create: `core/src/main/kotlin/dev/omakey/core/backup/BackupFormat.kt`, `core/src/main/kotlin/dev/omakey/core/backup/BackupArchive.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/backup/BackupArchiveTest.kt`

**Interfaces:**
- Consumes: `BackupPart` (Task 1).
- Produces (all `@Serializable`, defaults on every field):
  - `BackupManifest(format: String = "", version: Int = 0, appVersion: String = "", createdAt: Long = 0, parts: List<String> = emptyList())`
  - `PrefValue(type: String, string: String? = null, number: Double? = null, bool: Boolean? = null, set: List<String>? = null)` with `type` in `"string" | "int" | "long" | "float" | "bool" | "set"`, plus `companion fun of(value: Any?): PrefValue?` and `fun applyTo(editor: SharedPreferences.Editor, key: String)`.
  - `BackupWord` (every `WordEntity` field), `BackupSnippet(name, text: String?, secret: Boolean, shortcut: String?, position: Int, createdAt: Long, updatedAt: Long)`, `BackupClip(content, timestamp, pinned, contentType, image: String?)` where `image` is a file name under `clipboard/`, `BackupPack(id: String, version: String)`.
  - `BackupData(preferences: Map<String, Map<String, Map<String, PrefValue>>> = emptyMap() /* part id → file → key */, words: List<BackupWord>? = null, snippets: List<BackupSnippet>? = null, clipboard: List<BackupClip>? = null, packs: List<BackupPack>? = null)`.
  - `class BackupContents(val manifest: BackupManifest, val data: BackupData, val folder: File)` where `folder` holds the extracted `clipboard/` and `packs/`, plus `val parts: Set<BackupPart>` (manifest parts this build knows).
  - `object BackupArchive { const val FORMAT = "omakey-backup"; const val VERSION = 1; fun write(out: OutputStream, manifest: BackupManifest, data: BackupData, files: Map<String, File>); fun read(input: InputStream, into: File): BackupReadResult }`, `files` keyed by archive path (`clipboard/x.png`, `packs/es_ES.zip`).
  - `sealed interface BackupReadResult { data class Ok(val contents: BackupContents); data object NotABackup; data class TooNew(val appVersion: String) }`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `a backup round trips with its files`()        // write with one clip image and one pack zip; read; data equal, files byte-equal in folder
@Test fun `a newer version is refused before extracting`() // manifest version = 2 → TooNew("9.0.0"), `into` is empty
@Test fun `unknown keys and unknown parts are ignored`()   // hand-written json with "stickers" part and extra fields → Ok, parts excludes it
@Test fun `a file that is not a backup is not read`()      // random bytes, a zip without manifest, a truncated backup → NotABackup
@Test fun `entries escaping the folder are rejected`()     // "../evil" entry → NotABackup, nothing written outside `into`
@Test fun `oversized archives are rejected`()              // entry count above 2000 → NotABackup
@Test fun `pref values round trip every type`()            // string, int, long, float, bool, set through PrefValue.of and back
```

- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement.** `write` puts `manifest.json` first. `read` reads entries one by one into `into`, applying the caps and the canonical-path check from `PackInstaller.extract`, then parses `manifest.json`: wrong `format` → `NotABackup`, `version > VERSION` → `TooNew`, missing `data.json` → `NotABackup`. Any exception → `NotABackup` and `into` is deleted.
- [ ] **Step 4: Run, expect PASS.**

---

### Task 3: Restore plan (what the heads-up says)

**Files:**
- Create: `core/src/main/kotlin/dev/omakey/core/backup/RestorePlan.kt`
- Test: `core/src/test/kotlin/dev/omakey/core/backup/RestorePlanTest.kt`

**Interfaces:**
- Consumes: `BackupContents`, `BackupPart`.
- Produces:
  - `data class PartSummary(val part: BackupPart, val detail: String)`: the line beside each tick box. Exact wording: words `"412 words, 9 blocked"`, snippets `"14 snippets"` or `"14 snippets, 2 secret to re-enter"`, clipboard `"38 items, 5 pinned"`, themes `"3 of your own"` (count of saved custom themes, else `"Your theme and font"`), settings `"All your settings"`, languages the display names joined with `", "` plus `" · 14 MB"`.
  - `data class RestorePlan(val chosen: Set<BackupPart>, val kept: Set<BackupPart>, val packsToInstall: List<String>, val packsToRemove: List<String>, val secretsToReenter: List<String>)`.
  - `object RestorePlanner { fun summaries(contents: BackupContents, displayName: (String) -> String): List<PartSummary>; fun plan(contents: BackupContents, chosen: Set<BackupPart>, installedPacks: Set<String>): RestorePlan }`.
- `kept` = parts in the file not chosen. `packsToRemove` = installed minus the file's packs, only when LANGUAGES is chosen, never `en_US`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `only parts present in the file are offered`()
@Test fun `unticked parts are reported as kept`()
@Test fun `languages chosen removes packs the file does not have, never built-in English`()  // installed {de_DE, en_US}, file {es_ES} → install [es_ES], remove [de_DE]
@Test fun `languages unticked installs and removes nothing`()
@Test fun `secret snippets are listed by name to re-enter`()
@Test fun `summary wording`()  // assertEquals("412 words, 9 blocked", …), ("14 snippets, 2 secret to re-enter", …), ("38 items, 5 pinned", …)
```

- [ ] **Step 2: Run, expect FAIL.** **Step 3: Implement.** **Step 4: Run, expect PASS.**

---

### Task 4: Android gather and apply

**Files:**
- Create: `app/src/main/kotlin/dev/omakey/app/backup/BackupManager.kt`
- Modify: `core/src/main/kotlin/dev/omakey/core/db/Daos.kt` (queries below)

**Interfaces:**
- Consumes: Tasks 1–3, `LanguagePacks` (`installFromFile`, `uninstall`, `installedVersions`), `LocalePreferences`, `OmakeyDatabase`, `LearnedWordsSignal`, `ClipboardHistoryStore.IMAGES_DIR`.
- New DAO queries: `WordDao.all(): List<WordEntity>` (`SELECT * FROM words`), `WordDao.deleteAll()`, `WordDao.insertAll(List<WordEntity>)`; `ClipboardDao.all(): List<ClipboardEntity>`, `ClipboardDao.insertAll(List<ClipboardEntity>)`; `SnippetDao.deleteAll()`.
- Produces: `class BackupManager(context: Context, db: OmakeyDatabase, packs: LanguagePacks, locales: LocalePreferences, signal: LearnedWordsSignal)` with
  - `suspend fun available(): Map<BackupPart, String?>`: the detail per part for the backup sheet; `null` means empty, shown greyed out.
  - `suspend fun backUp(out: OutputStream, parts: Set<BackupPart>)`
  - `suspend fun open(input: InputStream): BackupReadResult` (extracts into `cacheDir/backup-restore/`, cleared first)
  - `suspend fun restore(contents: BackupContents, plan: RestorePlan): RestoreOutcome`, where `data class RestoreOutcome(val packsSkipped: List<String>, val secretsToReenter: List<String>)`.

Order inside `restore`, matching the spec:
1. Room, in one `db.withTransaction`: for each chosen part with tables, `deleteAll` then `insertAll` (snippets: secret entries are skipped; plain ones keep `position`, `createdAt`, `updatedAt`, `shortcut`).
2. CLIPBOARD: replace the `IMAGES_DIR` folder with the backup's `clipboard/`, rewriting each `imagePath` to the new absolute path.
3. Preferences: for each file owned by a chosen part, one `edit { clear(); keys.forEach { v.applyTo(this, k) } }.commit()`.
4. LANGUAGES: `packsToRemove` → `packs.uninstall`; each `packs/<id>.zip` → `packs.installFromFile`. On `InvalidPackException` add to `packsSkipped` and continue. Do this before step 3's `omakey_locale_prefs` write, so the restored enabled list and order win over `installAndEnable`'s.
5. `signal.bump()`.
6. Delete the extract folder, also on failure.

Backing up: words via `WordDao.all`, snippets via `SnippetDao.all` (secret rows → `BackupSnippet(name, text = null, secret = true, …)`), clipboard rows plus image files, each installed pack folder (except `en_US`) zipped to a temp file with entry names relative to the pack folder, and preferences grouped through `BackupPrefs.OWNER` (only files with at least one key).

- [ ] **Step 1: Add the DAO queries**, then `./gradlew :core:compileDebugKotlin` must pass, and Room must generate them without errors.
- [ ] **Step 2: Implement `BackupManager`**, then `./gradlew :app:compileDebugKotlin` must pass.

---

### Task 5: Settings: Backup section and the two sheets

**Files:**
- Create: `app/src/main/kotlin/dev/omakey/app/settings/BackupSettings.kt`
- Modify: `SettingsIndex.kt` (section `BACKUP("Backup", SettingsPage.PRIVACY)` before `WHAT_LEAVES`; keys `BACK_UP("Back up to a file", BACKUP, listOf("backup","export","save","new phone","transfer"))` and `RESTORE("Restore from a file", BACKUP, listOf("restore","import","new phone","transfer"))`), `SettingsActivity.kt` (render the section on the Privacy page), and `SettingsIndexTest` if it pins the key count.

Copy, exactly:
- Backup sheet title "Back up to a file"; one tick row per part with its detail; footer "The file isn't password-protected: it holds your learned words, snippets and clipboard in readable form. Secret snippets aren't saved." Button "Save", disabled with nothing ticked.
- Heads-up sheet (spec §Restore step 2): title "Restore this backup?", subtitle "Made {d MMM yyyy} by omakey {appVersion}", one tick row per part in the file, then "These replace what this keyboard has now for the parts ticked." + "{Kept parts} stay as they are." when any are kept (left out when the keyboard has nothing of its own yet: every value of `BackupManager.available()` is null), + "{German} will be removed." when packs are removed, + "What's replaced can't be brought back." Buttons "Keep what's here" and "Restore", Restore disabled with nothing ticked.
- Errors: NotABackup → "This isn't an omakey backup." TooNew → "Made by a newer omakey ({appVersion}). Update omakey first."
- After restoring: "Restored." plus, if any, "Re-enter these secret snippets: {names}" with a button to Snippets, and "Couldn't restore {languages}" with a button to Languages.

- [ ] **Step 1: Add the index entries;** `./gradlew :app:testSideloadDebugUnitTest --tests '*SettingsIndexTest'` passes.
- [ ] **Step 2: Build the section and sheets**, launching `CreateDocument("application/octet-stream")` with the name `omakey-backup-${LocalDate.now()}.omakey` and `OpenDocument(arrayOf("*/*"))`; all I/O on `Dispatchers.IO`; a progress row while working.
- [ ] **Step 3:** `./gradlew :app:compileDebugKotlin` and lint pass.

---

### Task 6: Docs and full checks

- [ ] README: replace the warning about exporting snippets before switching from GitHub to Play with "Settings → Privacy → Back up to a file, then Restore from a file after installing". Add a line to the privacy list.
- [ ] CHANGELOG Unreleased → Added: "**Back up and restore** to a `.omakey` file: pick what to include (settings, themes, learned words, snippets, clipboard history, languages with their packs) and what to bring back. A heads-up shows exactly what restoring will replace first."
- [ ] `docs/internal/decisions.md`: the `.omakey` zip, exact per-part restore, packs bundled, secrets never written.
- [ ] Run every command under "Prove a change works" in AGENTS.md; all pass, lint has zero errors.
- [ ] Device checklist for the developer (not device-tested): back up everything; uninstall; reinstall; restore with everything ticked and the keyboard open in a notes app; check words, themes, clipboard images, snippets, languages; restore again with Clipboard unticked and check it's unchanged; pick a photo as a backup.
