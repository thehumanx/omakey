<div align="center">

![omakey](docs/omakey.jpg)

# omakey

**Your keyboard, set up your way.**

Fast. Gesture-driven. Nothing you type ever leaves your phone.

[![Get it on Google Play](https://img.shields.io/badge/Google%20Play-get%20it-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=dev.omakey.app)
[![Latest release](https://img.shields.io/github/v/release/thehumanx/omakey?label=latest%20release)](https://github.com/thehumanx/omakey/releases/latest)
[![Download APK](https://img.shields.io/badge/download-latest%20APK-blue)](https://github.com/thehumanx/omakey/releases/latest)
[![Total downloads](https://img.shields.io/github/downloads/thehumanx/omakey/total?label=downloads)](https://github.com/thehumanx/omakey/releases)

[![GitHub stars](https://img.shields.io/github/stars/thehumanx/omakey?style=flat&label=stars)](https://github.com/thehumanx/omakey/stargazers)
[![Last commit](https://img.shields.io/github/last-commit/thehumanx/omakey?label=last%20commit)](https://github.com/thehumanx/omakey/commits/main)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#getting-started)
[![Languages: EN, ES, FR, PT-BR, IT, RU, NE, DE, PL, UA, TR](https://img.shields.io/badge/languages-EN%20%C2%B7%20ES%20%C2%B7%20FR%20%C2%B7%20PT--BR%20%C2%B7%20IT%20%C2%B7%20RU%20%C2%B7%20NE%20%C2%B7%20DE%20%C2%B7%20PL%20%C2%B7%20UA%20%C2%B7%20TR-informational)](#more-than-one-language)
[![APK size: 15 MB](https://img.shields.io/badge/APK%20size-15%20MB-lightgrey)](https://github.com/thehumanx/omakey/releases/latest)
[![License: GPL-3.0](https://img.shields.io/github/license/thehumanx/omakey?label=license)](LICENSE)

</div>

---

## Why this exists

I used to love Fleksy. I still do — the gestures, the speed, the all-caps layout I've always
liked, the themes. It's unique and it's cool and it's fast. I went keyboard-hunting for years before that, and nothing else ever settled for me the way Fleksy did. I've been using it for more than a decade now.

Recently I found out it's not on the Play Store anymore, so I went looking on Reddit for news or
alternatives. Found none. The keyboard I loved wasn't getting the updates I actually wanted —
latest emojis, image clipboard, things other keyboards already had.

So I built the keyboard I actually wanted to use.

omakey is the result of a habit around my own typing. Every feature in here exists because I
wanted it on my own phone — like undo/redo (I used to root my phone and install Xposed modules
just for this, back in the day). I use it as my default keyboard, with a bunch of my Android friends
testing fast typing, autocorrect, and everything else. I'm improving it on a regular basis. It's
now on the [Google Play Store](https://play.google.com/store/apps/details?id=dev.omakey.app), and
the APK stays here on GitHub too.

It's offline by default. The only things that ever touch the network are checking for app updates
and downloading a language pack when you ask for one — nothing you type, copy, or type into any app
ever leaves your phone.

## App Updates / Plans and PSA
- I've publicly shared this keyboard only on Reddit threads (besides my website) and few kind volunteers have tried and provided feedback on fixes/improvements and features. 
- **7.2.0** makes the Backspace slide wait for a hold, so fast typing no longer deletes words by accident, and lets it go letter by letter if you prefer. Clipboard search moved into the bar so your clips get the whole panel, the emoji button no longer comes back once you remove its key, the Gestures page is in groups, and the keyboard knows about 115 newer words like onboarding and livestream. Earlier releases are in the [changelog](CHANGELOG.md).
- omakey is now live on the **[Google Play Store](https://play.google.com/store/apps/details?id=dev.omakey.app)**. Thanks to everyone who tested it before launch.
- I am prioritizing more on optimizing the UX and autocorrection/prediction engine as its being written from the scratch.
- The keyboard is optimized for battery usage as well. Fleksy used to take around 5-10%, while this takes just around 1%.
- Note: Not tested for old hardwares, if you do, please test and lmk feedback.
- send feedback or feature requests to omakey@iambishistha.com if you have any. thanks for trying.

---
- Upcoming: more work on the suggestion engine
- Planned features: more languages
- Not planned: glide-typing


## What omakey offers

- A floating keyboard you can put anywhere on screen.
- One-handed mode and drag-to-resize.
- Inline calculator — type `12+7=` and `12+7=19` shows up in the suggestion strip; tap it and the answer, `19`, replaces the sum (took inspo from iOS keyboard).
- Undo/redo — two buttons that step back and forward through your last several typed or deleted
  words.
- Clipboard history — text and images.
- Snippets, like Fleksy's Hotkeys — your email, phone, address or logins a tap away above the
  keys. Passwords can be saved as secret snippets: encrypted on your phone, shown as ••••, and
  hidden while it's locked. Give one a short code like `@@` and it's offered as you type;
  `{date}`, `{time}` and `{clipboard}` fill in when it's typed; export them to a file for your
  next phone (secrets stay behind).
- Grid layout mode — a bordered, edge-to-edge key style theme
- Gestures like on Fleksy — swipe left deletes a whole word (Swipe left and hold keeps deleting the words), swipe up puts back what you typed and a second swipe up saves it to your dictionary, swipe up/down to switch between the suggestions/corrections, hold and drag the spacebar to move the cursor or select text, swipe right for space.
- An editable "Learned words" list — view, search, edit, or delete anything individually, not
  just wipe the whole dictionary (Note: the app is set to suggest your autolearned word after 3 enters).
- A theme editor that builds a whole matching, readable theme from one background colour, with a live, tappable preview and a proper HSV/hex color picker.
- Adjustable height and position for your keyboard (the position caps to center of the screen).


## Who this is for

- Anyone who used to love Fleksy (but the app has evolved a lot from there).
- Anyone who needs configurable and themable keyboard


## What this isn't

- **Not a glide/swipe-to-type keyboard.** The gestures here are shortcuts for actions — delete a
  word, insert a space, cycle a suggestion — not tracing letters across the layout. You still tap
  out each word. Every gesture omakey has is documented below.
- **Not every language.** English is built in; Spanish, French, Brazilian Portuguese, Italian, Russian and Nepali are optional downloads.
  More will follow, one at a time, each tested before it ships.
- **No cloud backup, no sync.** Your learned words, your clipboard, your settings stay on your
  phone. There's no server to sync any of it to.
- **No GIF search.** It'd need real, ongoing network access (not the once-in-a-while manual update
  check), and that's a bigger privacy tradeoff than I want to make just for GIFs.

## Everything it actually does

### Typing that keeps up with you

- Full QWERTY with shift, caps lock, two pages of symbols, and long-press accents (à, é, ñ, and
  more — hold a key like `e` or `a` to see its variants).
- The symbols page is laid out like Fleksy's, with sentence punctuation right where your thumb
  already is. Hold a letter and the keys turn into that page while you hold: slide to any symbol
  and lift to type it, or lift without moving for the symbol in that letter's spot. Prefer
  omakey's original symbols page? Settings → Keys → Symbols.
- Voice typing: the microphone on the symbols page, where Fleksy has it, hands over to your
  phone's own voice typing (like Google voice typing) and comes back when you're done. omakey
  doesn't listen itself. Want it closer? Put the microphone left or right of the spacebar, or in
  the top-right corner of the suggestion bar (Settings → Keys → Beside the spacebar). No voice typing on the phone,
  no microphone.
- Optional secondary symbols on the keys — the digit or symbol each key types when held, shown
  small above its letter, so you can type `1` or `@` without leaving the letters. Off by default.
- Your own long-press symbols: list up to 10 you use most (`@ # $ _ &`, say) and holding any letter
  shows exactly those, in your order, on the row you're holding. Settings → Keys → Symbols.
- Pick the keys on both sides of the spacebar. On the right: your language's own (a full stop, or
  "।" in Nepali), a comma, or any single character you like; what it replaces moves to its
  long-press. On the left: emoji, the language switch, or any single character. Without the
  emoji key, hold Enter for emoji. Keep hitting them by accident? Choose None for either side and the
  spacebar grows into the space. Settings → Keys → Beside the spacebar.
- Type a symbol, then hit space — it drops you straight back into letters, no manual switch back
  needed. Send a message from the symbols page and the next one starts on letters too.
- A number pad opens by itself in boxes that only take numbers: prices, codes from a text
  message, phone numbers, dates and times. Delete and Enter stay right where they are on the
  letters. You can switch it off, or switch it off for just one kind of box, in Settings → Keys
  → Number pad.
- The Enter key adapts to what you're typing into — "Go," "Search," "Send," "Next," "Done" —
  instead of always being a plain return key.
- Every keypress shows you what landed: a preview bubble above your finger, a slimmer, lighter
  bubble, or the key itself lifting up. Pick the one you like in Settings, or turn it off.
- Built to keep up with fast, sloppy typing — fingers overlapping mid-word won't throw it off.
- Double-tap (or double-swipe-right) space for a period. On for new installs; switch it off in
  Settings → Corrections & suggestions.
- Optional space after punctuation, off by default: `. , ! ? ; :` add the space for you. Type a
  space anyway and you still get one; "?!", "..." and numbers like 3.14 come out right.
- Logins from Google's autofill or your password manager (Bitwarden and others) right in the
  suggestion bar when you tap a login box, on Android 11 and newer. Swipe or tap › when there are
  more than fit. The keyboard only shows them; it never sees what they contain.
- Choose what the bar above the keys shows — suggestions, your snippets, a row of numbers, text tools, or any mix — and the order you swipe through them.
  Hide suggestions and tools and you have a fixed number row. Settings → Extension bar pages.
- Or a real number row above the letters: Settings → Keys → Number row. Hold a digit for its
  symbol (1 → !, 2 → @).
- Bigger or smaller letters on the keys: Settings → Keys → Key text size.
- English comes in QWERTY, QWERTZ, AZERTY, Dvorak, Colemak and Colemak-DH. Turn on the ones you
  want under English in Settings → Languages.
- Optional smart punctuation: “curly quotes”, two hyphens make a dash (—), and -> makes an arrow (→). Off by default, and
  never in web, email or password boxes.
- Keyboard height and position, adjustable in one screen: drag to resize, drag to lift it off the
  bottom edge for easier one-handed reach. Capped so it can never cover what you're typing into.
- Optional padding down the left and right edges, so the outer keys aren't flush against a curved
  or bezel-less screen edge.

### Gestures — the whole point

This is the section to actually read. Every gesture works directly on the keyboard surface, no
menus involved:

| Gesture | What it does |
|---|---|
| **Swipe left** on any key | Deletes the entire last word, not just a character — its own "swoosh" sound, a thud you can feel, and a shimmer across the home row so it's unmistakably not a normal tap. A space after the word goes with it and the space before it stays: "hello my name is" becomes "hello my name ", ready for the next word. An emoji or punctuation mark glued to a word with no space (`hahaha😂`) is its own swipe, and a run of emoji goes whole, ❤️ and 👩🏽‍💻 included. Prefer the space to take a swipe of its own? Settings → Gestures. |
| **Swipe right** on any key | Inserts a space. On for new installs; switch it off in Settings → Gestures. Swipe right twice quickly for a period instead, if "Double-tap space for period" is on. |
| **Swipe up** | If autocorrect or a swipe down changed your word, puts back exactly what you typed. Undoing autocorrect this way teaches the keyboard the word once you carry on typing. On the word as you typed it, saves it to your personal dictionary so it's never flagged again. Swipe up on an already-learned word to un-learn it, and on a word that came with the keyboard to remove it (swipe up again to put it back). |
| **Swipe down** on the suggestion strip | Cycles backward through alternatives — the mirror of swipe up. |
| **Swipe up/down repeatedly** | Genuinely cycles through every alternative, as many times as you want, whether the word's still being typed or you've tapped back into something you wrote a minute ago. The one about to be typed stands out; the rest fade. |
| **Swipe up/down right after a `. , ! ? ; : ' "`** | Cycles through that whole set of punctuation instead of word suggestions — turn "." into "," into "!" and so on with repeated swipes, without retyping. Works whether the cursor sits right against the mark or one space past it, so it chains naturally off double-tap-space-for-period. |
| **Tap and hold Shift** | Locks in caps lock (so does a quick double tap). A quick tap just capitalizes the next letter, then releases. With text selected, Shift changes it to Title Case, then CAPITALS, then lowercase. |
| **Long-press and drag the spacebar** | The keys clear away into a trackpad. Slide sideways to move the cursor and up or down to change line, without needing to tap precisely inside your text — fixes a typo three words back without losing your place. A quick slide goes further. Put a second finger down and moving selects text instead (the trackpad says so while you hold); lift and it stays selected, with Copy, Cut and Paste in the bar. Slide onto "Select all" at the top and everything is selected the moment you reach it. |
| **Swipe left/right on the spacebar** | With two or more languages, switches to the next or previous one. Off by default; turn it on in Settings → Gestures. Holding and dragging the spacebar still moves the cursor. |
| **Long-press a letter key** | The keys turn into the symbols page while you hold — slide onto any symbol and lift to type it. A letter with accent variants (à, á, â, ä...) shows those instead, in a row where your finger is; slide past the end for a few extra everyday symbols. Set your own long-press symbols and every letter offers exactly those instead. |
| **Swipe left/right in the emoji panel** | Slides between emoji categories. |
| **Two thumbs swiping up** from the bottom corner keys (?123 and Enter) | Opens Quick access, or emoji, symbols, the clipboard, voice typing or Settings: your pick in Settings → Gestures. Or pick Undo and redo: two thumbs up undo, and two thumbs down from Q and P redo. Two thumbs swiping down go back to the letters. Hiding the keyboard with a two-thumb swipe down from Q and P is there too, off by default. |
| Adjustable swipe sensitivity | A Settings slider tunes how far a swipe has to travel before it registers. |
| Relaxed swipe angle | Settings → Gestures, off by default: swipes left and right still count at a slant, up to about 45°, for a thumb that swipes at an angle. Up and down swipes keep their own angle. |
| **Hold Backspace, then slide left** | Highlights one more word with each step; slide back right to give them back, lift to delete what's highlighted. A quick swipe left from Backspace deletes one word. Prefer letters? Settings → Gestures → Hold Backspace and slide. |
| Adjustable hold time and Backspace speed | Settings → Gestures: how long a hold takes (accents, caps lock, the trackpad, Backspace, emoji on Enter) and how fast a held Backspace deletes. |

### Put the keyboard where you want it

A button at the left of the suggestion bar opens Quick access — the things you decide in the
moment, while looking at whatever you're typing into:

- **Incognito** — stop the keyboard learning from what you type, for as long as it's on.

- **Floating** — detach the keyboard and drag it anywhere by the grab bar along its top. The app
  behind it stays visible *and* usable: tapping outside the keyboard reaches the app, and the app
  isn't shoved upward the way a docked keyboard shoves it.
- **One-handed** — shrink it to the left or right so your thumb reaches everything, with buttons
  alongside to switch sides, go back to full width, or resize. Only the width changes: height,
  the space above the navigation bar and a raised position stay as on the normal keyboard.
- **Size & position** — drag the corners to resize, in whichever mode you're in, and drag the grip
  in the middle to raise a normal or one-handed keyboard off the bottom edge for easier thumb
  reach. Floating, one-handed and normal each remember their own size, so changing one doesn't
  disturb the others.
- **Grid layout** — flip between the normal and bordered-grid key styles.
- **Compact** — hide the spacebar row for a keyboard one row shorter, like Fleksy's compact mode.
- **Split** — split the keys into two halves for thumb typing, like Gboard. It comes on by
  itself on wide screens (an unfolded foldable, a tablet, a phone in landscape); this tile turns
  it off or on, remembered separately for wide and narrow screens.
- **Theme** — cycle Light, Dark, Auto (follows your phone) and Wallpaper without leaving the
  keyboard.
- **Language** — pick a language and, where it has more than one, its layout.
- **Settings** — one tap away.
- **Autocorrect, Clipboard, Emoji, Voice typing, Word choices, Number row** — extra tiles you can
  turn on.

Choose which tiles show and their order in Settings → Quick access (hold a tile and drag it).

### More than one language

English is built in. Other languages are separate downloads, so the keyboard stays small and you
only carry the ones you use. Settings → Languages → "Get more languages" lists what's available.

- **Spanish** — ñ on the keyboard, ¿ and ¡, and accents put back for you: type "cancion" and
  "canción" is what you get.
- **Portuguese (Brazil)** — ç on the keyboard next to L, and accents and tildes put back for you:
  "nao" becomes "não", "voce" becomes "você".
- **French** — AZERTY or QWERTY, your choice. Accents are restored the same way, and words like
  "l'homme" or "j'ai" are understood as two words, so the correction lands on the right one.
- **Nepali** — type it the way you'd text it, in English letters ("namaste", "mero"), and the
  Devanagari appears as you go; tap a different choice in the strip if the first isn't right, or
  keep the English spelling for English words. What you typed comes first, h's and long vowels
  included, with the dictionary's guess next to it. There's also a proper Devanagari keyboard if you'd
  rather type the script directly. Numbers come out in Nepali digits (१२३), with 123 a long-press
  away.
- **Italian** — accents put back for you ("perche" becomes "perché", and the wrong-way "perchè"
  too), and "l'", "c'è" and "un'altra" understood as two words. The apostrophe is a long-press on
  the full stop, as on other keyboards.
- **Russian** — three keyboards: the standard ЙЦУКЕН, a phonetic one with each letter where the
  English letter that sounds like it sits (я on Q, в on W), and a translit one: type "privet" in
  English letters and get "привет", whichever way you spell it ("horosho" or "khorosho").
- **German** — QWERTZ with ü, ö and ä on the keyboard, and ß a long-press on s.
- **Polish** — QWERTY, with each Polish letter a long-press on its base letter: ą on a, ł on l,
  ż and ź on z, and so on.
- **English (UK)** — the same English with British spellings (colour, organise, travelled):
  American spellings are put right as you type.
- **Ukrainian** — the standard ЙЦУКЕН keyboard with ї and є, ґ a long-press on г, and the
  apostrophe in words like "м'ясо" kept as part of the word.
- **Turkish** — the Turkish Q keyboard, or plain QWERTY with ç, ğ, ı, ö, ş and ü a long-press on
  their base letter. Shift gives İ on the i key and I on the ı key, and words typed without the
  Turkish letters are put right: "gunaydin" becomes "günaydın". Rude words never come up as a
  suggestion or a correction.

German, Polish and Ukrainian need omakey 6.3.0 or newer.
Turkish and English (UK) need omakey 7.1.0 or newer.

Each language puts its own currency sign where the dollar is: £ for English (UK), € for German,
French, Spanish, Italian and Polish, ₺, ₽, ₴ and ₨ for Turkish, Russian, Ukrainian and Nepali. The
dollar is still there, on the symbols pages.

**Installing a language from a file.** Settings → Languages → "Install from file" installs a
language pack you already have as a `.zip`, without going through the list. It's there for packs
you've downloaded yourself or been given, for example to try one before it's in the list, or on a
phone that's offline. The official packs are the `.zip` files on the
[packs release](https://github.com/thehumanx/omakey/releases/tag/packs) (`de_DE-1.0.0.zip` is
German). Download one to your phone, tap "Install from file" and pick it. Packs installed from the
list are checked against omakey's signed list first; a file can't be, so only install one from
somewhere you trust. A pack only ever holds a keyboard layout and word data, never code. For
everyday use, "Get more languages" is simpler, and it shows when a newer version of a pack is out.

With more than one language turned on, a globe button appears at the right of the suggestion bar:
tap it to step through every language and layout, hold it to pick one. Only use some of a
language's layouts? Switch the others off under that language in Settings → Languages, and the
globe skips them. The spacebar quietly shows
where you are ("PT BR - QWERTY"). Prefer the globe down by the spacebar? Put it in the emoji key's
place under Settings → Keys → Beside the spacebar. The keyboard tells Android which language you're typing, so the system
spell checker doesn't underline Russian or Spanish as misspelt English. Each language learns its own words, so switching never mixes one
language's vocabulary into another. Removing a language keeps what it
learned, in case you add it back.

### Suggestions and autocorrect

- Real autocorrect (off on a new install: turn it on in Settings → Corrections & suggestions) —
  typos get fixed the moment you finish the word, not just quietly offered for
  you to notice and tap. But only when it's sure: a name, slang or a word it doesn't know is left as
  you typed it, and when two fixes are equally likely both wait in the suggestion bar instead of
  the keyboard guessing. Got it wrong? One backspace undoes it, it won't re-correct back, and the
  keyboard learns that word.
  Or swipe, Fleksy-style: down goes through other readings of what you typed, up puts back exactly
  what you typed (swipe up again to save it).
- Never changes a word as you send it: pressing Search, Go or Send sends exactly what you typed.
  And it leaves web addresses, email addresses and passwords alone.
- Catches typos that need two fixes at once — a swapped letter pair *and* a wrong character — not
  just single-letter slips.
- Fixes the *first* letter too — "qccount" becomes "account", "hte" becomes "the" — as long as the
  slip is a plausible one: a neighbouring key, a stray leading character, two letters swapped, or a
  first letter missed entirely.
- Catches "real-word" mistakes too — "thus" when you meant "this" — based on the words around it,
  without ever auto-applying something that risky on its own.
- Offers alternatives even when what you typed is already a valid word, because only you know
  which one you actually meant — but only close ones. A name or a word the keyboard doesn't know
  stays in the strip next to its closest matches, instead of three unrelated guesses.
- Shows you the fix *before* you finish typing — "corrcet" shows "correct" mid-word.
- Missing a space between two words ("thisis") gets split back apart automatically.
- A digit hit by mistake inside a word is fixed too — "h3llo" becomes "hello", "c0ffee"
  "coffee" — while words meant to have digits ("mp3", "covid19", "2nd") and units after a number
  ("24hrs") are left alone.
- Full contraction support (im → I'm, weve → we've, shoudve → should've) with fuzzy matching for
  typos of contractions too. "dont" or "youre" fixes itself when you press space; a real word like
  "well" or "its" stays as typed, with the contraction offered in the bar. Chat shorthand ("pls",
  "idk", "u") and short abbreviations in capitals ("IM", "ID") are left alone.
- Knows what usually comes next — suggestions are ranked by the words on either side, not just by
  which word is commonest overall.
- Learns the words *you* use. Names, slang, jargon, project names: type one three times, or undo
  a correction of it once, and it stops being flagged as a typo and starts turning up as a
  suggestion. Nothing counts as learned
  before that, so an occasional slip doesn't stick — and a word you delete or correct straight
  after typing is never learned at all. Words you stop using fade out on their own.
- **Incognito** — an eye button in the tools row pauses learning whenever you want it, and password
  fields are never learned from at all, automatically. None of it ever leaves your phone.
- Next-word prediction: after a space, the bar offers the words most likely to come next. On for
  new installs; switch it off in Settings → Corrections & suggestions.
- Word choices above the letters, off for new installs: the choices for the word you're typing sit
  just over the top row and the bar suggests the next word instead. Settings → Corrections &
  suggestions → Word choices above letters.
- Auto-capitalize, on for new installs: new sentences, new lines, and "i" as "I". Never in
  email, web address or password fields.
- Save a name with a swipe up and it keeps its capital, even at the start of a sentence.
- A "Learned words" screen — view, search, add, edit, or remove anything your typing has taught the
  keyboard, individually or all at once, grouped into words you added, words you saved while typing,
  and words it picked up from your typing (including ones it's still learning). And a Settings
  switch to turn learning off entirely.
- Right after an autocorrect, the word you actually typed sits in the bar with a ↩. Tap it to get
  it back.
- App rules (Settings → Privacy → App rules): add an app to turn autocorrect off in a terminal,
  keep a banking app always incognito, or give an app its own language. Each app also opens in the
  language you last used in it.
- Typing statistics (Settings → Privacy): words typed, autocorrections, suggestions used and the
  letters they saved you. Counts only, never words, and nothing while incognito.
- Hold a suggestion to never see it again ("Never suggest"). Autocorrect won't change anything
  into it either. Changed your mind? It's listed under Learned words, one tap to bring back.
- The inline calculator mentioned above — `12+7=` shows `12+7=19` right in the strip, and tapping
  it leaves just the answer, `19`.
- A few matching emoji show up as extra chips next to word suggestions for words like "fire" or
  "happy" — tap one while typing the word and it takes the word's place ("fire" becomes 🔥); tap
  one after the space and it's added after the word ("love ❤️"). After a space the bar can also
  offer emoji for the whole sentence so far ("happy birthday to you" → 🎂).
- Snippet shortcuts can expand on space, like iOS text replacement: type "omw" and a space, get
  "On my way!". Turned on per snippet.

### Undo, redo, and text tools — one tab away

Swipe to the Tools tab for:

- **Undo / Redo** for your last several typed or deleted words. A paste, a cut or a deleted
  selection counts as one step, however much text it moved.
- **Select all / Copy / Cut / Paste**, without leaving the keyboard. Every tool fits across the
  bar, nothing to scroll for.
- **Bold, italic and strikethrough**, while text is selected, where Undo, Redo and Select all
  were, so Copy, Cut, Paste and Clipboard never move. In WhatsApp, Telegram, Discord and
  Slack it writes the app's own formatting (`*bold*` in WhatsApp); everywhere else it uses styled
  letters that show in any app, like 𝗯𝗼𝗹𝗱 and 𝘪𝘵𝘢𝘭𝘪𝘤. Tap again to take the style off.
- **Clipboard history** — every recent copy, text and images, one tap away — including something
  you copied with the keyboard closed, like "Select all" and Copy on a web page. Tap an image to
  paste it into apps that accept pictures, like most chat apps. Long-press an entry to
  pin or remove it; pinned entries stay at the top and are never cleared out to make room for newer
  ones. Search is in the bar above them, so the clips get the whole panel.
- Copied something a moment ago? It's offered in the suggestion bar for a minute and a half, so
  pasting it into the next app is one tap. Only what clipboard history would keep is offered, and
  never in a password field.
- Settings → Clipboard has the full list: see everything that's saved, unpin or remove single
  entries, clear all of it, or turn clipboard history off entirely. Turning it off stops new
  entries without deleting what's already there. "Keep copied items for" deletes older copies by
  themselves after an hour, a day or a week (pinned ones stay).
- **Back up and restore** in Settings → Privacy: save your settings, themes, learned words,
  snippets, clipboard history and languages to one `.omakey` file, and bring them back after
  reinstalling or on a new phone. You choose which parts go in and which come back, and before a
  restore you're told exactly what it will replace. Secret snippets are never written to the file:
  you type those again.
- Passwords are never saved. Clips an app marks as sensitive are skipped, and nothing is recorded
  while incognito is on or a password field is focused.

### A full, modern emoji picker

- **Search** — tap the magnifier, type "lol", "cat" or "india", and pick from the matches above the
  keys. Works offline, from Unicode's own emoji names and keywords: in English, and in a language
  pack's own language when the pack includes them.
- A "Recent" category up front, so you're not hunting for the same one over and over. It holds
  still while you're picking, and catches up next time you open the panel.
- Thousands of emoji across every standard category.
- A dedicated kaomoji category — `(^_^)`, `ヽ(´▽\`)/`, sized properly instead of squeezed into the
  same grid as single-character emoji.
- A special-characters picker for °, ™, §, arrows, math symbols.
- Six skin tones, set once in Settings and applied to hands, faces and people everywhere emoji
  turn up — including the suggestion chips. Hold an emoji in the panel to give just that one its
  own tone.
- Emoji your phone's font can't draw yet are left out instead of showing as empty boxes.
- Smooth directional slides switching categories or leaving the panel.
- One backspace removes one emoji, even ones built from several pieces like 👍🏽 or a flag. Hold
  the panel's backspace to keep deleting.

### Make it feel like yours

- Built-in themes — Plain, and Wallpaper, which builds the whole keyboard from your wallpaper's
  colours (Android 12 and newer). New installs start on Wallpaper where the phone has it. Plus an
  option to pull just the accent from your wallpaper on any theme.
- Light and dark as their own choice: follow your phone, or always light, or always dark, for
  whichever theme is on — in Settings, or from the Light / dark quick-settings tile.
- 18 designed themes in three groups: six omanote paintings, eight gradients, and four just for
  fun (Paper, Typewriter, Terminal, Graphite). Each one sets every colour on the keyboard for you,
  in light and dark.
- Settings with one calm look throughout: grouped pages, search, sheets that ask before anything
  is deleted, and drag to reorder wherever order matters.
- One colour rule everywhere: whatever you're pressing fills with the theme's tap colour, and
  whatever is switched on — caps lock, Shift, an open panel — takes its accent. The open emoji
  category gets a soft tint.
- Text and icons are checked for contrast against whatever they sit on, on every theme including
  your own, so nothing turns unreadable.
- A live keyboard preview in Settings that reflects your theme, layout style, font, key
  backgrounds, home-row highlight and capitalization as you change them. It works like the real
  keyboard: tap keys to see the key-press popup you picked, try Shift and caps lock, swipe left for
  the delete sweep, and feel your vibration and sound settings. It stays at the top of the page as
  you scroll, so every change below shows up right away.
- **Grid layout mode**, independent of whichever color theme you're on — bordered, edge-to-edge
  cells with no gaps, a pressed key filling solid instead of just dimming. Border color and
  thickness (Small/Medium/Large) are both yours to set. Left on automatic, the border is a soft
  line that doesn't shout.
- A full custom theme builder. Pick a background and the rest — keys, tap, accent, spacebar,
  home-row and grid border — is chosen to match it, light or dark, and kept readable. Change any of
  them on top, or reset one back to automatic. An HSV picker, a hex field you can type into or copy
  from, and a live, full-size keyboard preview the whole time you're editing; leaving with unsaved
  changes asks first. Custom themes remember which layout they were built for, so you're only ever
  shown ones that actually fit.
- Adjustable key font — System, Figtree, Inter, Manrope, Montserrat, Fira Sans or Solway.
- A home-row highlight, so you can find your place by feel without looking down.
- A consistent icon set for Shift, Backspace, and every Enter state.
- Capital letters always shown, or lowercase-until-Shift — your call.

### Feedback that feels right

- Adjustable haptic feedback with a strength slider that actually changes the feel — omakey uses
  your phone's own crisp click effects where it has them, instead of a buzz many phones flatten
  into one fixed strength. A swipe feels firmer than a tap; deleting a word feels like a thud.
- Key sounds to pick from: Deep, Crisp, Soft and Classic clicks, plus Kalimba (typing turns into a
  tune), Bubble and Pencil for fun. Every key, panel and toggle has its own sound, no two presses
  sound the same, and the click lands the moment you press. Sounds have their own volume and stay
  quiet when your phone is on silent or vibrate.

### Accessible by default

- Automatic fallback for TalkBack users — screen-reader touch exploration switches omakey to
  standard tap-to-type so nothing gets in the way of accessibility tools.

### Finding your way around Settings

- Search every setting from the magnifier at the top of Settings. Type a word like "vibrate" or
  "dark", and a result takes you straight to the setting and lights it up. Works with TalkBack.

### Staying up to date

- The Google Play version updates through Play, and has no update check of its own. If you
  installed omakey from GitHub instead, Settings' About section checks GitHub for the
  latest release instead — a manual "Check for updates" button, plus an "Automatic update checks"
  toggle (on by default) that quietly checks every 12 hours and sends a notification if there's a
  newer version, without ever downloading or installing anything itself.

## Privacy

omakey is offline by default. Nothing you type, copy, or teach it can leave your device, and
there's no analytics or ad SDK anywhere in the app. Your dictionary, your clipboard, your settings
all stay local.

Clipboard history is the one thing omakey stores that you didn't type at it, so it gets explicit
limits: clips an app marks as sensitive (passwords, mostly) are never saved, nothing is saved while
incognito is on or a password field is focused, and Settings → Privacy & data lets you review it,
clear it, or switch it off entirely.

Two things use the network, and nothing else does:

- **Update checks.** Settings' About section has a manual "Check for updates" button, and (on by
  default, toggleable off) a periodic check every 12 hours that notifies you if a newer version is
  out. It's a lookup against GitHub's public Releases API — never an auto-download or auto-install.
- **Language packs.** Languages other than English are separate downloads. Nothing is fetched until
  you tap "Get more languages" in Settings → Languages and pick one. Packs contain only data
  (a keyboard layout, word lists, a language model) — never code — and are checked against a
  signed list before they're installed.

Neither sends anything you type, or any other data about you.

## Status

omakey is on release 7.2.0: hold Backspace and slide to delete by the word or the letter, more room
for your clips, a tidier Gestures page and newer English words.

Typing, gestures, autocorrect, prediction, both layout styles, the clipboard manager, and the emoji
panel are all working today and getting updated regularly — see [CHANGELOG.md](CHANGELOG.md) for the
full history.

## Getting started

1. Install omakey from **[Google Play](https://play.google.com/store/apps/details?id=dev.omakey.app)**.
   Prefer to sideload? Grab the APK from the
   **[latest release](https://github.com/thehumanx/omakey/releases/latest)** instead, or build it
   yourself from source with Gradle.
2. Open omakey. It walks you through the two steps Android needs: turning omakey on in your
   phone's keyboard list, then choosing it in the keyboard switcher. Each step ticks itself off
   as you finish it, and there's a box to try it out at the end.

Already using the GitHub APK? The Play version is signed differently, so it can't install over it.
To switch, uninstall the GitHub version first. Before you do, save a backup in **Settings →
Privacy → Back up to a file**, then open it with **Restore from a file** once the Play version is
set up. The same works for moving to a new phone.

## Support

Enjoying omakey? [Support the work here](https://ko-fi.com/thehumanx). Thank you.

## License

[GPL-3.0](LICENSE). Fork it, modify it, ship your own version — just keep it open, the same way
this one is.

Emoji search uses emoji names and keywords from [Unicode CLDR](https://cldr.unicode.org/),
© Unicode, Inc., under the [Unicode License v3](https://www.unicode.org/license.txt).


