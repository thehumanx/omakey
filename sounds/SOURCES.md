# Sound sources

## Recorded (`sounds/src/legacy/`)

The **Deep, Crisp and Soft** clicks and the swipe-delete **swoosh** are omakey's original key
sounds. They were restored on 2026-12-02 at the developer's request, after the synthesized
keyboards were rejected. `scripts/build_sounds.py` re-cuts them: the dead air before the click
is trimmed, the tail fades instead of running into hiss, loudness is matched, and the pitch is
nudged slightly for each key's variants and lowered for the wide keys.

| file | origin | licence |
|---|---|---|
| click_deep.ogg, click_crisp.ogg, click_soft.ogg | cut from YouTube videos by the developer (links not kept) | **unknown, not checked** |
| swipe_swoosh.ogg | as above | **unknown, not checked** |
| key_click.ogg ("Classic") | synthesized for omakey 1.0 | omakey's own |

**Open issue:** the repo is public and these clips ship in the APK. Their licence is the
developer's call. Replacing them with CC0 recordings removes the question.

## Generated

Kalimba, Bubble, Pencil and the interface sounds (panels, toggles, pages, cursor) are
synthesized by `scripts/sounds/recipes.py`. They have no source files.

## Adding a recording

List it here with its URL, author and licence.
- **Allowed:** CC0, or CC-BY 3.0 or 4.0, credited on the About screen too.
- **Never:** NonCommercial, Sampling+, or unknown-licence audio.
