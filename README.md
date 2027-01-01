<div align="center">

![omakey](docs/omakey.jpg)

# omakey

**Your keyboard, set up your way.**

A fast Android keyboard built on swipes: left deletes a word, right adds a space, down fixes a typo.
Nothing you type ever leaves your phone.

[![Get it on Google Play](https://img.shields.io/badge/Google%20Play-get%20it-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=dev.omakey.app)
[![Latest release](https://img.shields.io/github/v/release/thehumanx/omakey?label=latest%20release)](https://github.com/thehumanx/omakey/releases/latest)
[![Download APK](https://img.shields.io/badge/download-latest%20APK-blue)](https://github.com/thehumanx/omakey/releases/latest)
[![Total downloads](https://img.shields.io/github/downloads/thehumanx/omakey/total?label=downloads)](https://github.com/thehumanx/omakey/releases)

[![GitHub stars](https://img.shields.io/github/stars/thehumanx/omakey?style=flat&label=stars)](https://github.com/thehumanx/omakey/stargazers)
[![Last commit](https://img.shields.io/github/last-commit/thehumanx/omakey?label=last%20commit)](https://github.com/thehumanx/omakey/commits/main)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#getting-started)
[![Languages: EN, ES, FR, PT-BR, IT, RU, NE, DE, PL, UA, TR](https://img.shields.io/badge/languages-EN%20%C2%B7%20ES%20%C2%B7%20FR%20%C2%B7%20PT--BR%20%C2%B7%20IT%20%C2%B7%20RU%20%C2%B7%20NE%20%C2%B7%20DE%20%C2%B7%20PL%20%C2%B7%20UA%20%C2%B7%20TR-informational)](#more-than-one-language)
[![APK size: 12 MB](https://img.shields.io/badge/APK%20size-12%20MB-lightgrey)](https://github.com/thehumanx/omakey/releases/latest)
[![License: GPL-3.0](https://img.shields.io/github/license/thehumanx/omakey?label=license)](LICENSE)

</div>

---

<p align="center">
<img src="docs/screenshots/swipes.png" width="24%" alt="Swipe left to delete a word, up to undo a correction, right to add a space">
<img src="docs/screenshots/trackpad.png" width="24%" alt="Hold the spacebar to move the cursor, and add a second finger to select text">
<img src="docs/screenshots/snippets.png" width="24%" alt="Snippets in the bar above the keys: typing omw offers On my way!">
<img src="docs/screenshots/themes.png" width="24%" alt="Six of the 18 designed themes, and the key sounds">
</p>

## Getting started

1. Get omakey from **[Google Play](https://play.google.com/store/apps/details?id=dev.omakey.app)**,
   or grab the APK from the **[latest release](https://github.com/thehumanx/omakey/releases/latest)**.
2. Open it. It walks you through the setup and gives you a box to try it in.

Works on Android 8.0 and up. You can also build it yourself from source with Gradle.

**Switching from the GitHub APK to Google Play?** Android won't install one over the other, so save a
backup first: **Settings → Privacy → Back up to a file**. Uninstall, install from Play, then
**Restore from a file**. The same works when you get a new phone.

## Why this exists

I used Fleksy for more than ten years. I loved the gestures, the speed, the all-caps layout and the
themes. I tried plenty of other keyboards and always went back.

Then I found out it wasn't on the Play Store anymore. It also never got the things I kept wishing for,
like the latest emoji and a clipboard that keeps images. I looked for an alternative and found none.

So I built my own.

Everything in here exists because I wanted it on my own phone. Take undo and redo: I used to root my
phone and install Xposed modules just for that. omakey is my everyday keyboard now, my friends type on
it too, and kind people from Reddit, GitHub and email keep making it better.

## What's new

**7.3.0**
- Autocorrect fixes many more typos: missed letters ("peple"), the key next door ("noce") and a letter
  hit instead of the spacebar ("didbyou").
- Next words learn from you. Type two words together a couple of times and omakey starts to guess them.
- No more explicit suggestions. You can still type whatever you like.
- If the next word makes a slip clear, like "a food idea", the bar offers to fix just that word.
- Typing slips: a private list of the words omakey gets wrong for you, if you turn it on.
- Curly quotes, dashes and arrows, and moving punctuation to the word each have their own switch.

Older releases are in the [changelog](CHANGELOG.md).

**Up next:** more languages, and suggestions that keep getting better.

Found a bug or have an idea? Write to omakey@iambishistha.com or
[open an issue](https://github.com/thehumanx/omakey/issues). If you have an older phone, I'd love to
know how omakey runs on it. I can't test on many myself.

## What you get

- **Swipes for the things you do all day:** delete, space, fix, undo a fix, move the cursor.
- **Autocorrect that knows when to stop.** It leaves names and slang alone, and never changes a word
  as you hit Send.
- **Clipboard history** for text and images, with search and pins.
- **Snippets** for your email, address or that one reply you send all the time. Secret ones are
  encrypted and hidden while your phone is locked.
- **Undo and redo,** right on the keyboard. No rooting required.
- **18 designed themes,** or make your own from one colour.
- **Any shape you like:** one-handed, floating, split, compact or resized.
- **11 languages,** plus British spelling.
- **A calculator in the bar:** type `12+7=` and tap the answer.

## Who it's for

- Anyone who misses Fleksy. Same here.
- Anyone who likes a keyboard to look and work exactly their way.

## What this isn't

- **Not a glide-typing keyboard.** Swipes are shortcuts here. You still tap out your words.
- **Not every language yet.** English is built in. Spanish, French, Portuguese (Brazil), Italian,
  German, Polish, Russian, Ukrainian, Turkish, Nepali and British spelling are free downloads. More are
  coming, each tested before it ships.
- **No cloud sync.** Your words and clips stay on your phone. You can back them up to a file yourself.
- **No GIF search.** It would need the internet all the time, and your privacy is worth more than that.

## Everything it does

The full tour, for when you want the details:
[Gestures](#gestures-if-you-read-one-thing-read-this) ·
[Typing](#typing) ·
[Suggestions and autocorrect](#suggestions-and-autocorrect) ·
[Clipboard, snippets and text tools](#clipboard-snippets-and-text-tools) ·
[Emoji](#emoji) ·
[Size and position](#put-the-keyboard-where-you-want-it) ·
[Languages](#more-than-one-language) ·
[Look](#make-it-yours) ·
[Sound and vibration](#sound-and-vibration) ·
[Settings](#settings-updates-and-accessibility)

### Gestures: if you read one thing, read this

| Do this | And this happens |
|---|---|
| **Swipe left** | Deletes the last word. Keep holding to delete more. |
| **Swipe right** | Adds a space. Twice quickly for a full stop, if double-tap for period is on. |
| **Swipe down** | Not the word you meant? Goes to the next choice. Keep swiping for more. |
| **Swipe up** | Puts back what you typed. Swipe up again to save the word. |
| **Swipe up or down after punctuation** | Changes the mark: `.` `,` `?` `!` and more. |
| **Hold the spacebar and slide** | Moves the cursor. Add a second finger to select text. |
| **Hold Backspace, then slide left** | Highlights words or letters. Lift to delete them, or slide back if you change your mind. |
| **Hold a letter** | Shows accents, or the symbols page. Slide to the one you want and lift. |
| **Hold Enter** | Opens emoji. |
| **Hold or double-tap Shift** | Caps lock. With text selected, a tap changes its capitals. |
| **Two thumbs up from the bottom corners** | Opens Quick access, or whatever you pick. |

Too fast, too slow, too far? Tune it in **Settings → Gestures**.

A few finer points:

- **Swipe left** takes the space after the word too, so "hello my name is" becomes "hello my name ",
  ready for the next word. Emoji go whole, even ❤️ and 👩🏽‍💻. If you'd rather the space took a swipe of
  its own, that's a setting.
- **Swipe up and down** also work on a word you wrote a minute ago: tap into it and swipe. Swipe up on
  a saved word to forget it, or on a word that came with the keyboard to remove it.
- **Delete back to a word omakey changed** and it still knows what you typed: swipe up to get it back,
  or down for the other choices.
- **Holding the spacebar** clears the keys away into a trackpad. Slide up or down to change line, move
  quickly to go further, or slide onto "Select all" at the top.
- **Shift on selected text** goes through Title Case, CAPITALS and lowercase.
- **Two thumbs** go on the bottom corner keys, ?123 and Enter. They can open Quick access, emoji,
  symbols, the clipboard, voice typing or Settings, or undo and redo. Two thumbs down go back to the
  letters.
- **Off until you turn them on:** swiping the spacebar to change language, a relaxed swipe angle for
  thumbs that swipe at a slant, and two thumbs down from Q and P to hide the keyboard.

### Typing

- **Symbols where Fleksy has them.** Hold a letter and the keys turn into the symbols page: slide to
  one and lift. Type a space after a symbol and you're back on letters. omakey's original symbols page
  is in Settings → Keys → Symbols, and so are your own long-press symbols, up to 10 of them.
- **Your pick beside the spacebar.** On the right: a full stop, a comma or any character. On the left:
  emoji, the language switch, the microphone or any character. Keep hitting them by accident? Choose
  None and the spacebar grows. Hold the left key for whatever the symbols page has in its place, which
  is yours to pick too. Settings → Keys → Beside the spacebar.
- **Voice typing** hands over to your phone's own voice keyboard and comes back when you're done.
  omakey never listens itself.
- **A number pad** opens by itself for prices, codes, phone numbers, dates and times. You can turn it
  off for any of them in Settings → Keys → Number pad.
- **A number row** above the letters, if you want one. Hold a digit for its symbol.
- **Six English layouts:** QWERTY, QWERTZ, AZERTY, Dvorak, Colemak and Colemak-DH.
- **Logins from your password manager** show up in the bar when you tap a login box, on Android 11 and
  newer. omakey only shows them. It never sees what they contain.
- **An Enter key that says what it does:** Go, Search, Send, Next or Done.
- **A popup for each key you press,** in three styles, or none.
- **Fast, sloppy typing is fine.** Overlapping fingers won't mix up your letters.
- **Little helpers:** double-tap space for a full stop, space after punctuation, “curly quotes”,
  and dashes and arrows (— and →). The last three are off until you turn them on.
- **Punctuation finds its word:** a mark typed after a space moves back against the word. Prefer it where
  you typed it? That's a switch.

### Suggestions and autocorrect

Autocorrect is off when you install omakey. Turn it on in Settings → Corrections & suggestions.

- **It only acts when it's sure.** Names, slang and words it doesn't know stay as you typed them. If
  two fixes are equally likely, both wait in the bar.
- **It never changes a word as you send it,** and it leaves web addresses, email addresses and
  passwords alone.
- **It catches the messy ones:** a missed letter ("peple"), a wrong first letter ("qccount"), a missing
  space ("thisis"), a stray digit ("h3llo") or two mistakes in one word. It also looks at where in the
  key you tapped. "mp3" and "24hrs" are left alone.
- **It knows contractions:** "dont" becomes don't. A real word like "well" stays, with we'll offered in
  the bar.
- **It reads the words around it,** so it can offer "this" when you typed "thus".
- **It takes a second look.** Type "a food idea" and the bar offers "food → good". Nothing changes unless
  you tap it.
- **Got it wrong?** One Backspace puts your word back. So does the ↩ in the bar, or a swipe up.
- **It learns your words.** Use one three times, or undo its correction once, and it's yours. See, edit
  or delete them all under Learned words, or turn learning off.
- **Its next-word guesses become yours.** It remembers which words you type together, on your phone only,
  and never from password fields or incognito.
- **Hold a suggestion** to never see it again. Explicit words are never suggested on their own.
- **Next-word suggestions** are on when you install. You can also put the choices for the word you're
  typing above the letters: Settings → Corrections & suggestions → Word choices above letters.
- **App rules** (Settings → Privacy): no autocorrect in a terminal, always incognito in your banking
  app, or a different language per app.
- **Typing statistics** (Settings → Privacy) count your words and the letters you saved. Only counts,
  never what you typed.
- **Typing slips,** on the same page, is a private list of fixes you undid and words you retyped. It's off
  until you turn it on, and only leaves your phone if you share it.

### Clipboard, snippets and text tools

The bar above the keys has pages for suggestions, snippets, numbers and tools. Swipe between them, and
choose which ones show in Settings → Extension bar pages. The button at the end of the suggestions is
your pick there too: language, emoji, voice or clipboard.

- **Clipboard history** keeps text and images, even ones you copied with the keyboard closed. Hold a
  clip to pin or remove it. Pinned ones stay at the top. Clips can clear themselves after an hour, a
  day or a week.
- **Just copied something?** It waits in the bar for a minute and a half, one tap from pasting.
- **Snippets** type your email, address or logins with one tap. Give one a code like `@@` and it's
  offered as you type, or let "omw" turn into "On my way!" on space. `{date}`, `{time}` and
  `{clipboard}` fill themselves in.
- **Secret snippets** are encrypted on your phone, shown as •••• and hidden while it's locked.
- **Undo and redo** step through your last typed or deleted words. A paste or a cut is one step.
- **Select all, copy, cut and paste** without leaving the keyboard.
- **Bold, italic and strikethrough** for selected text. WhatsApp, Telegram, Discord and Slack get their
  own formatting. Everywhere else you get styled letters like 𝗯𝗼𝗹𝗱 and 𝘪𝘵𝘢𝘭𝘪𝘤.
- **Back up and restore** your settings, themes, words, snippets, clipboard and languages in
  Settings → Privacy. You choose what goes in. Secret snippets are never written to the file.

### Emoji

- **Search** offline: "lol", "cat" or "india" all find something.
- **Emoji by name:** type a colon and a few letters, like `:cat`, and pick 😺 from the bar.
- **Suggestions as you type:** "fire" offers 🔥, and "happy birthday to you" offers 🎂.
- **Skin tones** you set once, or per emoji by holding it.
- **Kaomoji** like `(^_^)`, and special characters like °, ™ and →.
- **Recents that hold still** while you're picking.
- **No empty boxes:** emoji your phone can't draw are left out.

### Put the keyboard where you want it

The button at the left of the suggestion bar opens Quick access:

- **Incognito:** the keyboard stops learning while it's on.
- **Floating:** drag the keyboard anywhere. The app behind it stays usable.
- **One-handed:** shrink it to the left or right so your thumb reaches everything.
- **Size & position:** drag to resize, or raise it off the bottom edge. Each mode remembers its size.
- **Compact:** hide the spacebar row for a shorter keyboard.
- **Split:** two halves for thumb typing. It turns on by itself on wide screens, like an unfolded
  foldable or a tablet.
- **Grid layout, theme, light or dark, language and Settings** are there too.
- **Extra tiles you can add:** Autocorrect, Clipboard, Emoji, Voice typing, Word choices and Number row.

Choose the tiles and their order in Settings → Quick access. For curved screens, you can also add
padding at the left and right edges.

### More than one language

English is built in. Get the others in Settings → Languages → "Get more languages".

| Language | Good to know |
|---|---|
| **English (UK)** | British spellings (colour, organise, travelled). American ones are put right as you type. |
| **French** | AZERTY or QWERTY. Accents are put back for you, and "l'homme" is understood as two words. |
| **German** | QWERTZ with ü, ö and ä. Hold s for ß. "tur" becomes "tür". |
| **Italian** | "perche" becomes "perché", and so does "perchè". "c'è" and "un'altra" work as they should. |
| **Nepali** | Type "namaste" in English letters and get Devanagari, or use the Devanagari keyboard. |
| **Polish** | QWERTY. Hold a letter for ą, ł, ż and the rest. "zolw" becomes "żółw". |
| **Portuguese (Brazil)** | ç next to L. "nao" becomes "não", "voce" becomes "você". |
| **Russian** | ЙЦУКЕН, a phonetic layout, or translit: type "privet" and get "привет". |
| **Spanish** | ñ, ¿ and ¡ on the keyboard. "cancion" becomes "canción". |
| **Turkish** | Turkish Q or QWERTY, with İ and ı handled properly. "gunaydin" becomes "günaydın". |
| **Ukrainian** | ЙЦУКЕН with ї and є. Hold г for ґ. The apostrophe in "м'ясо" stays part of the word. |

Accents and spellings are put back when autocorrect is on. German, Polish and Ukrainian need omakey
6.3.0 or newer. Turkish and English (UK) need 7.1.0 or newer.

- **Switching:** with two or more languages, a globe appears in the bar, unless you picked another
  button for that spot. Tap it for the next one, hold it to choose. You can also put it beside the
  spacebar, and Quick access has the whole list.
- **Your currency sign** takes the dollar's place. The dollar is still on the symbols pages.
- **Each language learns its own words,** and keeps them if you remove it and add it back.
- **No internet on that phone?** Download a pack's `.zip` from the
  [packs release](https://github.com/thehumanx/omakey/releases/tag/packs) and use Settings → Languages →
  "Install from file". Files aren't checked the way listed packs are, so only use ones you trust.

### Make it yours

- **18 designed themes:** six paintings, eight gradients and four for fun (Paper, Typewriter, Terminal,
  Graphite), each in light and dark.
- **Colours from your wallpaper** on Android 12 and newer, or a plain theme. Light and dark follow your
  phone, or stay the way you set them.
- **Your own theme:** pick a background and the rest is matched to it and kept readable. Change any
  colour you like.
- **Normal keys or a bordered grid.**
- **Seven fonts,** key text sizes, capitals always on or only with Shift, and a highlighted home row.
- **Small symbols on the keys** that show what holding each one types, if you want them.
- **A live keyboard at the top of Settings,** so you can try every change as you make it.

### Sound and vibration

- **Seven sounds:** Deep, Crisp, Soft and Classic clicks, plus Kalimba (your typing becomes a tune),
  Bubble and Pencil. They stay quiet when your phone is on silent.
- **Vibration you can tune.** A swipe feels firmer than a tap, and deleting a word lands with a thud.

### Settings, updates and accessibility

- **Search every setting** from the top of Settings. Type "vibrate" or "dark" and go straight there.
- **TalkBack:** when a screen reader is on, omakey switches to plain tap-to-type by itself.
- **Updates:** the Play version updates through Play, and shows a small "Update available" chip if
  you've been a version behind for a week. The GitHub version tells you when there's a new release. You
  choose when to install it.

## Privacy

What you type is your business, so omakey never sends it anywhere. No ads, no analytics, no account.

It uses the internet for two things:

- **Language packs,** only when you download one. They hold words and layouts, never code, and each
  one from the list is checked before it's installed.
- **Update checks.** The GitHub version asks GitHub every 12 hours if there's a newer version, and you
  can turn that off. The Play version asks the Play Store app on your phone about once a day. Neither
  downloads or installs anything by itself.

**Clipboard history** skips anything an app marks as sensitive, like most passwords. Nothing is saved
in password fields or while incognito is on. Clear it or turn it off in **Settings → Clipboard**.

More in the [privacy policy](docs/privacy.md).

## Support

Enjoying omakey? You can [support the work here](https://ko-fi.com/thehumanx). Thank you, it means a lot.

## License

[GPL-3.0](LICENSE). Fork it, change it, ship your own version. Just keep it open, the same way this one
is.

Emoji search uses emoji names and keywords from [Unicode CLDR](https://cldr.unicode.org/),
© Unicode, Inc., under the [Unicode License v3](https://www.unicode.org/license.txt).
