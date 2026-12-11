# Keyboard feature comparison

A survey of what mainstream and open-source Android keyboards offer, done to spot gaps in
omakey. Non-technical, user-facing feature comparison — implementation notes for anything
picked up from here belong in `AGENTS.md`, not this file.

Last checked against omakey **6.2.0** (December 2026). The omakey column was checked against the
code and README. The HeliBoard, FUTO, Gboard and SwiftKey cells marked † were checked against the
pages under Sources; the rest come from general product knowledge and may lag their latest
releases. "?" means not known.

## Comparison table

| Feature | Gboard | SwiftKey | AnySoftKeyboard | OpenBoard | HeliBoard | FlorisBoard | FUTO | Fleksy (legacy) | **omakey** |
|---|---|---|---|---|---|---|---|---|---|
| Glide/swipe-to-type | Yes | Yes | Yes | No | Via a separately loaded library† | Beta | Yes (FUTO Swipe)† | No (gesture shortcuts instead) | No (by design, not planned) |
| Fleksy-style surface-wide gesture shortcuts (delete word, space, cycle suggestions) | No | No | No | No | No | No | No | Yes | **Yes** |
| Offline dictionary/prediction | Yes (+cloud) | Yes (+cloud) | Yes | Yes | Yes | Yes | Yes | Yes | **Yes (trigram model, memory-mapped)** |
| Cloud-assisted prediction or AI writing | Yes (Gemini writing tools, Rambler dictation)† | Yes | No | No | No | No | No | No | No (deliberate) |
| Clipboard history | Yes | Yes (pinning; 1 h cloud sync to Windows)† | Yes | No | Yes (pin, swipe to remove, images)† | Yes | Yes | Yes | **Yes (text and images, pinning, save as snippet)** |
| Number row / dedicated numbers access | Yes (row) | Yes (row) | Yes (row) | Yes (row) | Yes (row) | Yes (row) | Yes (row) | Yes | **Yes (swipeable Numbers tab; a fixed row if the other tabs are hidden)** |
| One-handed mode | Yes | Yes | ? | Yes | Yes† | Yes | Yes | ? | **Yes (left/right, resizable)** |
| Floating keyboard | Yes | Yes | No | No | No | No | No | No | **Yes** |
| Split keyboard | Yes | Yes | No | No | Yes (large screens)† | ? | ? | No | **Yes (automatic on wide screens, optional on narrow)** |
| Resizable keyboard height | Yes | Yes | Yes | Limited | Yes | Yes | Yes | Yes | **Yes** |
| Multilingual / multi-layout switching | Yes | Yes | Yes (layout packs) | Yes | Yes† | Yes | Yes | Yes | **Yes (English + 6 downloadable languages, several layouts)** |
| Voice input | Yes | Yes | Yes | Hands off to a voice keyboard | Hands off to a voice keyboard | Hands off to the system | Yes, offline (Whisper)† | Yes | No (planned) |
| GIF / sticker search | Yes | Yes | No | No | No | No | No | Yes | No (by design: needs ongoing network) |
| Custom themes / theme editor | Yes (limited) | Yes | Yes (rich) | Basic | Yes | Yes (rich) | Yes | Yes | **Yes (theme editor, 18 designed themes, wallpaper)** |
| Spacebar shows the current language | Yes | Yes | ? | Yes | Yes | ? | ? | ? | **Yes** (not remembered per app) |
| Cursor control on the spacebar | Yes (drag; trackpad mode in 2026 beta)† | Yes | ? | Yes (drag) | Yes (touchpad mode)† | Yes | Yes | Yes | **Yes (hold for a trackpad: sideways moves, slide up to select all)** |
| Text expansion / snippets | Yes (dictionary shortcuts) | Yes (clipboard snippets)† | No | No | No | No | No | Yes (Hotkeys) | **Yes (short codes, placeholders, secret snippets, export)** |
| Incognito / no-learning mode | Yes (automatic in private tabs) | Yes | ? | Yes | Yes | Yes | ? | ? | **Yes (toggle + automatic in password fields)** |
| Extension/plugin system for panels | No | No | Yes (add-on packs) | No | No | Yes (extensions) | No | Yes (extensions) | **Yes (in-process; clipboard + emoji built in)** |
| Accessibility / TalkBack mode | Yes | Yes | Partial | Partial | Partial | Partial | ? | ? | **Yes (auto-detected + manual override)** |
| Custom keypress sounds | System | System | Yes | Limited | Limited | Limited | ? | Yes | **Yes (bundled sound sets, own volume)** |
| No `INTERNET` permission at all | No | No | Depends on build | Yes | Yes† | Yes | Yes† (no network use) | No | **No** — used for language packs and, in the GitHub build, update checks; nothing typed is sent |

## Gaps

The prioritised gap list that used to be here was written before 6.0 and is out of date (one-handed,
split, languages, snippets and the spacebar trackpad have all shipped). The current list of what
omakey could add or improve, with effort and constraints, is in
[qol-research.md](qol-research.md).

## Sources

- HeliBoard — [README](https://raw.githubusercontent.com/Helium314/HeliBoard/main/README.md), [F-Droid](https://f-droid.org/en/packages/helium314.keyboard)
- FUTO Keyboard — [keyboard.futo.org](https://keyboard.futo.org/), [AlternativeTo, June 2026](https://alternativeto.net/news/2026/6/futo-keyboard-introduces-more-accurate-swipe-typing-unicode-17-emoji-support-and-more/)
- Gboard — [Android Authority, 2026 cursor-mode teardown](https://www.androidauthority.com/gboard-tweaked-cursor-mode-emoji-size-apk-teardown-3682140/), [TechCrunch, Rambler](https://techcrunch.com/2026/05/12/google-adds-gemini-powered-dictation-to-gboard-which-could-be-bad-news-for-dictation-startups/)
- SwiftKey — [Android Central, clipboard sync](https://www.androidcentral.com/swiftkey-now-lets-you-sync-your-clipboard-across-android-and-windows)
- Earlier survey: [MakeUseOf](https://www.makeuseof.com/best-open-source-gboard-alternatives-tested/), [How-To Geek](https://www.howtogeek.com/open-source-android-keyboards-that-rival-gboard/), [FlorisBoard discussions](https://github.com/florisboard/florisboard/discussions/1190), [SourceForge](https://sourceforge.net/software/compare/AnySoftKeyboard-vs-OpenBoard-Keyboard/)
