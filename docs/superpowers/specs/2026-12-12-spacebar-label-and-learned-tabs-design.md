# Spacebar label setting; Learned words as tabs, learned only

## 1. Spacebar label
**Why.** Users want to hide the language name, or show "omakey" instead; and one language with
several layouts (e.g. Colemak + Colemak (letters)) showed nothing, so the globe key's switch was
invisible.

**Design.** Setting "Spacebar label" (Settings → Buttons, under "Key next to the spacebar"), three
tiles: **Language** (default) · **omakey** · **Blank**.
- Language: "EN - Colemak" whenever there is more than one switch target (`switchTargets() > 1`:
  two languages, or one language with 2+ layouts on). One language with one layout: blank, as
  today, so no single-language keyboard changes on update.
- omakey: "omakey", always. Blank: never a label.
Rule lives in `core` (`SpacebarLabel`) with a test; stored in `LayoutSettings`.

**Approaches.** One three-way choice (picked) vs. two switches (show label / use "omakey"): two
switches make a meaningless combination (omakey on, label off).

## 2. Learned words: tabs, learned only
**Why.** The screen listed provisional words ("Learning · 1 of 3"); the developer wants only
words that are actually learned. Section headers become tabs (the 2026-12-10 mock's chips).

**Design.**
- Tabs: All (default) · Added · Saved · Typed · Blocked, each with a count. Empty tabs hidden;
  no tab row when only one tab would show. Blocked (long-pressed away) moves from its bottom
  section into the last tab.
- Listed: saved/added words, and typed words used 3+ times (`LearnedWordGroups.usesSoFar == null`).
- Under All and Typed: "N more words are still being learned." (text, not a list) when N > 0, so a
  backup's larger count stays explained (the reason for the 2026-12-10 decision).
- Search filters within the tab; counts follow the search. Delete all still deletes everything.
Logic (tab membership, counts, still-learning count) in `core/db/LearnedWordGroups` with tests.
Mock first: `docs/internal/mocks/learned-words-sources-mock.html`.

**Approaches.** Tabs (picked, asked for) vs. the current sections or filter chips over sections.
