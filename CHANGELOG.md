# Changelog

All notable changes to omakey are documented here. Format loosely follows
[Keep a Changelog](https://keepachangelog.com/).

## [Unreleased]

## [7.3.2] — 2027-01-02

omakey now tells you when one of your languages has an update, and you can teach it words with a hyphen.

If you type in Russian, French or Ukrainian, this is how you get the hyphenated words from 7.3.1: tap
"Language update" on the bar, then Update.

Thank you to Natalia, who wrote back to say «что-то» still wasn't right, and how to see it.

### Added
- **See when a language has an update.** The bar shows "Language update", and Settings → Languages has an
  Update button right under the language. It used to be tucked away in "Get more languages", so the new
  Russian, French and Ukrainian words were easy to miss. Nothing is downloaded until you tap Update.

### Fixed
- **An updated language works right away.** Some updates could wait until omakey was restarted, and
  updating a language you had switched off turned it back on.
- **Teach omakey a word with a hyphen, in any language.** Swipe up on «кафе-мурр» or "taco-thukpa" and it
  learns the whole word. It used to learn only the last part, or take that part out of the dictionary.
  Settings → Learned words → Add word takes them too.

## [7.3.1] — 2027-01-01

Words with a hyphen in Russian, French and Ukrainian, a stronger autocorrect for fast typing, and a way
back to what you typed for words corrected earlier.

Thank you to Natalia, who wrote in about «кто-то» and its friends, and asked for the stronger autocorrect
and the tidy smile, and to
[Galvarey](https://github.com/GalvareyPoco), who built the memory for corrected words
([#40](https://github.com/thehumanx/omakey/pull/40)).

### Added
- **Words with a hyphen, in Russian, French and Ukrainian.** «кто-то», «как-то», «по-моему»,
  «когда-нибудь», "peut-être", "là-bas", «будь-який»: omakey now knows them, suggests them and fixes
  typos in them. Leave the hyphen out and it puts it back: «ктото» becomes «кто-то». Typed it with a
  space? The bar offers «когда-нибудь» for «когда нибудь»; tap to take it. And a few that don't want a
  hyphen lose it: «по-этому» becomes «поэтому». Update the language pack in Settings → Languages to
  get them.
- **Stronger autocorrect**, for typing fast without looking: words with three or four slips get fixed too,
  in every language. In our tests it fixed about 77 of 100 mistyped words in very fast typing, up from
  60. It guesses wrong a little more often, mostly with names, so it's off until you turn it on in
  Settings → Corrections & suggestions. Backspace still puts your word back.

### Changed
- **")" goes against the word before it**, even after a space: "thanks )" becomes "thanks)", and a smile
  like «Спасибо! )» becomes «Спасибо!)». Turn off "Move punctuation to the word" to keep the space.

### Fixed
- **Words you corrected earlier are remembered.** Delete back to one and swipe up for what you typed,
  or swipe down for its other choices. It used to know only the last word, so "teh" was lost once you
  typed another, and swiping up could remove a word from your dictionary instead.
- **Deleting with a slide from Backspace** leaves you the choices for the word before, as a swipe left
  does. A swipe down there used to type a new word.

## [7.3.0] — 2026-12-30

Autocorrect catches many more typos, next words learn from you, and explicit words are never suggested
on their own.

### Added
- **Keep punctuation where you type it.** Turn off "Move punctuation to the word" in Settings →
  Corrections & suggestions → Capitals & punctuation, and "example !a" stays as it is. It's on
  unless you change it, so nothing else is different.
- **A second look at the last word.** Type "a food idea" and the bar offers "food → good" once the next
  word makes the slip clear. Tap it to fix just that word, or keep typing and it goes away. Nothing
  changes unless you tap.
- **Know when there's an update, in the Play version.** If one has been waiting for a week, a small
  "Update available" chip shows in the bar. Tap it to open Google Play, or just start typing. It's also
  in Settings → About until you update. No notifications.
- **Next words learn from you.** Type two words together a couple of times and omakey starts guessing the
  second after the first, and the more you type, the more its guesses are yours. It stays on your phone,
  never comes from password fields or incognito, and "Delete all" in Settings → Privacy → Learned words
  clears it.
- **Typing slips, if you want them.** A private list of the words omakey gets wrong for you: fixes you
  undid, and words you deleted and typed again. Off until you turn it on in Settings → Privacy → Typing
  statistics. It keeps the words, never the sentence, and never leaves your phone unless you share it.

### Changed
- **Autocorrect knows where in the key you tapped.** A tap on the edge of a key now counts as maybe the
  key next to it, so more of those slips get fixed.
- **Missed letters are fixed much more often**, in every language: "hve" becomes "have", "peple" becomes
  "people". It also mixes up fewer words while doing it.
- **Autocorrect catches more typos.** "noce" becomes "nice", and a slip that happens to be a rare word
  is fixed too: "gere" to "here", "thar" to "that". Backspace right after puts your word back, and
  omakey then leaves it alone. Words you've saved are never changed.
- **Smart punctuation is now two switches:** "Curly quotes" and "Dashes and arrows". If you had it on,
  both stay on. Some phones draw curly quotes extra wide, which looks like a space before the quote;
  now you can turn off just those.
- **No more explicit suggestions.** omakey learned next words from the web, and it showed. It no longer
  brings up explicit words, slurs or swearing by itself, in any language, and a real word like "duck" is
  never swapped for a swear. You can still type whatever you like, and it's left alone.

### Fixed
- **Next-word guesses follow the word you typed.** With "Word candidates on the keys" on, the bar often
  guessed from a different reading of your last word, so "enough" got what follows "rough" ("draft",
  "edges"). It now goes by what's in your text, and keeps up when you delete, undo, swipe back or pick
  an emoji. Tapping a guess no longer changes a real word you typed ("fan" to "can").
- **Words with an apostrophe count as one word.** After "don't" or "it's" the bar guessed from the
  letter after the apostrophe, and "you've" could turn into "you'be".
- **Hitting a letter instead of the space bar** is fixed far more often: "didbyou" becomes "did you".
  And "icalled" no longer loses its "I".
- **Undo and redo put back exactly what was there** after picking or swiping to a word, changing a
  mark with a swipe, or going back into a finished word. They could take away the wrong letters.
- **Closing quotes and brackets sit against the text.** `"Hello."` no longer turns into `"Hello. "` with
  "Space after punctuation" on, and a `"` or `)` typed after a picked word goes right against it. Curly
  closing quotes curl the right way there too. A space you typed yourself stays.
- **Typing "!!" or "..." after a space** keeps the space after all the marks, not just the first.

## [7.2.1] — 2026-12-28

Pick the button at the end of the suggestion bar and the left key on the symbols page, hold the left
key for it, and search emoji in your own language.

### Added
- **Pick the button at the end of the suggestion bar**: language, emoji, voice typing or clipboard.
  Settings → Extension bar pages. It replaces the "Voice button in the bar" switch; if you had
  that on, you keep the microphone.
- **Pick the left key on the symbols page**: voice typing, emoji, language or Settings. Settings →
  Keys → Beside the spacebar.
- **Find emoji in your own language.** "gato", "Katze" and "кошка" all find a cat, in ten languages,
  once you update the language pack in Settings → Languages.
- **English (UK) knows the newer words** the US one got in 7.2.0. Update its pack for them.

### Changed
- **The spacebar label setting** moved to Settings → Keys → Look of the keys.
- **Hold the key left of the spacebar for the one the symbols page has there**, the way holding a
  letter gives its symbol. Unless you change it, holding emoji now starts voice typing, or opens
  Settings if your phone has no voice keyboard. If that key is the globe, holding it no longer opens
  the language list, unless the symbols page has the globe there too; the list is also in Quick access.

### Fixed
- **With TalkBack on**, the Settings key on the symbols page works, and the key left of the spacebar
  can be held like everyone else's.
- **Nepali emoji search** matches whole words.
- The update check only counts app releases.

## [7.2.0] — 2026-12-27

Backspace waits for a hold before it slides, and can go letter by letter. More room for your clips,
no emoji button you can't remove, a tidier Gestures page, and typos that used to come up empty now
get their fixes.

### Added
- **Slide from Backspace by the letter.** Highlight letters instead of whole words, for deleting an
  exact amount; lifting still deletes what's highlighted. Settings → Gestures → Hold Backspace and
  slide. Whole words stays the default.
- **Newer English words**, about 115 of them: onboarding, dropdown, livestream, backend, roadmap,
  wishlist, autocorrect and more, so "omboarding" becomes "onboarding". Another 50 or so the
  keyboard knew but never offered as a fix, like selfie, startups and hashtag, now are.

### Changed
- **Hold Backspace, then slide left** to highlight and delete. It used to start without the hold, so
  a quick swipe left that began on Backspace could take several words; that now deletes one word,
  as it does from any other key. The hold is as long as the spacebar's (Settings → Gestures → Hold
  time). Keep holding still and it deletes repeatedly as before, starting a moment later.
- **"Word choices on the keys" is now "Word choices above letters"**, and off on a new install. If
  you already use omakey, it stays as you have it.
- **A removed emoji key stays removed.** Taking the emoji key off the left of the spacebar used to
  put an emoji button in the bar above the keys. It no longer does: hold Enter for emoji, set the
  two-thumb swipe to open it, or add the Emoji tile to quick access.
- **The Gestures page is in four groups**: Swiping, Holding, Deleting and Two thumbs, instead of one
  long list. Every setting is still there, set as you had it.
- **More room for your clips.** Clipboard search moved into the bar above the panel, in place of the
  greyed-out tools.

### Fixed
- **"No other spellings" for a word that has some.** Once the cursor had been on a finished word,
  the keyboard lost track of it, and swiping down on "myslef" said there was nothing to change it
  to. It now looks again, and the word's choices stay on the bar.
- **Short slips like "yo" for "to" keep their fixes** when you delete the word after them, or have
  made the same slip often. The bar guessed a next word instead.

## [7.1.2] — 2026-12-25

Hide the keys beside the spacebar, a Copy button that stays put, and a navigation bar that matches
the keyboard.

Thank you to Maria, who asked for the keys beside the spacebar to go, and Grant, who reported the
shaded navigation bar, both by email. And to u/Mega__Maniac on Reddit, who kept hitting
strikethrough instead of Copy.

### Added
- **No keys beside the spacebar**, if you keep hitting them by accident: choose None for the left
  key, the right key or both, and the spacebar grows into the space. When the emoji key goes, emoji
  moves to the bar above the keys; the full stop stays on the symbols page. Settings → Keys →
  Beside the spacebar.

### Changed
- Selecting text no longer moves Copy, Cut and Paste on the Tools page: bold, italic and
  strikethrough take the places of Undo, Redo and Select all, and Clipboard stays. Undo is back
  as soon as nothing is selected.

### Fixed
- The strip under the keyboard with Android's back, home and recents buttons now matches the
  keyboard instead of being shaded grey, with buttons that stay visible on light and dark themes.
- The keyboard no longer fails to open when the last thing copied is a picture it isn't allowed to
  read any more.

## [7.1.1] — 2026-12-22

Three fixes: emoji by name shows its emoji again from any page of the bar, a split word swiped down
finishes properly, and nothing waiting from the last text box carries over to the next.

### Fixed
- Moving to another text box no longer carries over a space waiting to be moved or taken back:
  the first space or mark typed there behaves normally, and a quick space there no longer turns
  into a full stop. Word choices still loading for the box you left no longer land in the new one.
- Swiping down on a word being typed that the keyboard splits in two ("plotholws" → "plot holes",
  "thisbis" → "this is") now finishes it with its space like any other swiped word, and the next
  swipe goes back to what you typed. It used to type the other choice over the second word
  ("plot Plotholws").
- Typing an emoji search like ":smil" on the Snippets, Numbers or Tools page of the bar turns the
  bar to Suggestions again so its emoji show, and back to your page once the search ends. Picking a
  page yourself during the search keeps it there.

## [7.1.0] — 2026-12-21

Turkish and English (UK), your own currency sign, sliding from Backspace to delete several words,
and a long list of fixes to word choices and swipe down.

Thank you to @mikolajpietka, who reported four of these for Polish (#33), and on Reddit to
u/Mega__Maniac, who asked for removing dictionary words, UK English, the Backspace slide and a
more forgiving swipe angle.

### Added
- **Turkish**, a language to download in Settings, with the Turkish Q keyboard or a plain QWERTY
  with ç ğ ı ö ş ü on long-press. Shift gives İ on the i key and I on the ı key, and words typed
  without the Turkish letters are put right ("gunaydin" → "günaydın").
- **English (UK)**, a language to download in Settings: the same English with British spellings
  (colour, organise, travelled). American spellings are put right as you type, and words that are
  British too in another sense (a gas meter, a computer program) are left alone.
- **More for the two-thumb swipe up:** voice typing, Settings, or Undo and redo. With Undo and
  redo, two thumbs up from ?123 and Enter undo, and two thumbs down from Q and P redo.
- **Three more Quick access tiles,** off until you add them in Settings → Quick access: Voice
  typing, Word choices (on the keys, on or off) and Number row (on or off).
- **Relaxed swipe angle** (Settings → Gestures, off by default). Swipes left and right still
  count at a slant, up to about 45°, for a thumb that swipes at an angle. Up and down swipes keep
  their own angle, so a slanted delete can't save a word by mistake.
- **Slide from Backspace to delete several words.** Press Backspace and slide left: each step
  highlights one more word, sliding back right gives them back, and lifting deletes what's
  highlighted. A quick flick from Backspace still deletes one word.

### Changed
- **Your language's currency sign where the dollar was.** £ for English (UK), € for German,
  French, Spanish, Italian and Polish, ₺ for Turkish, ₽ for Russian, ₴ for Ukrainian and ₨ for
  Nepali: on the symbols page, the long-press on D and Shift+4 on the number row. The dollar is
  still there, where that sign used to be. Comes with each language's new pack version.
- **Tidier Settings for long lists of choices.** The two-thumb swipe and each language's
  keyboards are one row now, showing what's picked; tap it for the full list in a drawer.
- **The word choices on the keys show on every page of the bar.** Type while the bar shows
  Snippets, Numbers or Tools and the page stays put, with the choices for your word on the keys.
- **Holding a letter opens its accents next to it,** not in the middle of the keyboard. The plain
  letter has a place in the row too, over the key, so a letter held by mistake can slide back to
  it. Keys on the right open toward the left.

### Fixed
- **Accents put back on less common words.** "oczekujacych" now becomes "oczekujących", and such
  words are offered above the keys and by swiping down. Only the most common words were reached
  before, which left out most forms of Polish words. Spanish, French, German, Portuguese and
  Italian gain too.
- **Saving a word after fixing a letter inside it** saves the whole word, not just the letter
  typed.
- **Swipe down finishes the word with its space,** as tapping a choice does: swipe to "your"
  and keep typing the next word. More swipes still change it, swipe up still goes back, and a
  space you type out of habit right after a picked word doesn't make two.
- **One swipe down goes to the next word.** Type "you" and the choices began with "you" itself,
  so the first swipe down changed nothing and "your" took two. Swipe down now always moves to a
  word different from the one in the text.
- **No repeat of the word you typed.** With word choices on the keys, the middle stays empty while
  space would keep your word as typed, so the next choice sits beside it. No quote marks on the
  keys any more, and in the bar only a real fix is quoted, not the word as you typed it.
- **Two words with the space missing and a slip, like "plotholws".** Its choices now offer
  "plot holes". Only when no other word fits, so ordinary typos don't get odd pairs in their list.
- **Swipe down never glues a word into another one.** With the cursor inside or right after a
  word, the bar used to show next-word guesses, and a swipe down typed one into the word
  ("plo|tholws" became "plothetholws"). The bar now stays empty there. And after a word the
  dictionary doesn't know, swipe down says there are no other spellings instead of typing "the"
  after it.
- **Adding letters to a finished word.** Type "pack", a space, backspace the space and type "age":
  that's now "package", with suggestions for it. The new letters used to start a word of their
  own ("age"). The same when you put the cursor right after a word and keep typing.
- **Swipe up removes a dictionary word.** On a word that came with the keyboard, swipe up used to
  only say "already in the dictionary". Now it takes the word out, so typing it is corrected like
  a typo: remove "amd" and it becomes "and". Swipe up again, or Settings → Learned words → Blocked,
  puts it back. The most common words (like "the") are kept, since a swipe there is usually a slip.

## [7.0.0] — 2026-12-17

The biggest change to typing yet: the choices for the word you're typing sit right above the
keys, and the bar guesses the word after it. Also voice typing, bold and italic, emoji by name,
two-thumb swipes, clipboard search, and a German layout without umlaut keys.

Thank you to everyone who asked for these. @deafloo explained how Fleksy's German layout worked,
which became QWERTZ (letters) (#25), and reported the bottom row not working while holding a
letter in Compact mode (#30). @mikolajpietka asked for holding Enter to open emoji, and found the
Polish fixes: "ze" offering "że", "zolw" becoming "żółw", and punctuation going against the word
(#29). Océane M MJ asked for bold, italic and strikethrough in a Play Store review. And on
Reddit, u/Mega__Maniac reported swipe down sometimes adding a word instead of changing it, short
typos like "o" for "I" and "js" for "is" going uncorrected, and asked for voice typing.

### Added
- **First-run setup.** A new install opens on two steps, turn omakey on and choose it, each
  ticking itself off as you come back from your phone's settings, then a box to try it in.
  Skippable; already set-up phones never see it.
- **Voice typing.** On the symbols page the Settings key becomes a microphone, as in Fleksy,
  when the phone has a voice typing keyboard: it hands over to it, and that keyboard comes back
  here. Settings stays a long-press on the emoji key away. It can also go left or right of the
  spacebar (the two key pickers offer it), or in the top-right corner of the suggestion bar.
- **Bold, italic and strikethrough** for selected text, on the Tools page while something is
  selected (in Redo's place). WhatsApp, Telegram, Discord, Slack and Element get their own markup;
  every other app gets Unicode styled letters. A second tap takes the style off. Select all and
  Clipboard step aside while they show, so the bar isn't crowded.
- **Two-thumb swipe.** Put a thumb on each bottom corner key (?123 and Enter) and swipe up
  together to open Quick access, or emoji, symbols or the clipboard if you'd rather. Two thumbs
  swiping down take you back to the letters. Both thumbs travel half the keyboard's height by
  default, and you can make that longer. Swiping down from Q and P to hide the keyboard is
  there too, off by default. Typing is never slowed down: only those corner keys start it.
- **omakey learns in Instagram too,** now that it reads Instagram's message box as an ordinary
  chat field.
- **Four new key fonts: Inter, Manrope, Montserrat and Fira Sans.** Each covers Latin
  (Polish, German and more) and Cyrillic, so Ukrainian keys stay in one font.
- **Emoji by name, Slack-style.** Type a colon and two letters, like `:smil`, and the bar shows
  matching emoji. Tap one to put it in place of what you typed. It matches the start of any
  word in an emoji's name, so `:cat` finds 😺 and 🐈. A colon after a word ("Note:") or in a time
  ("10:30") is left alone. It can be turned off in Settings → Corrections.
- **German "QWERTZ (letters)", Fleksy-style.** No ü, ö and ä keys, so every key is bigger. Hold
  u, o or a for the umlaut, or type without it: autocorrect turns "tur" into "tür" and "fur" into
  "für". Words that are words both ways ("schon" and "schön") are left as you typed them. Turn it
  on in Languages → German (German language pack 1.1.0).
- **Hold Enter for emoji.** Holding Enter opens the emoji panel, handy when the emoji key is
  hidden or swapped. In number fields and the emoji search box, Enter stays Enter. Turn it off
  in Settings → Gestures → Hold Enter for emoji; how long to hold is the Hold time slider there.

- **Word choices on the keys.** While you type a word, its choices show in small text above the
  top row of letters: the one space will type in the middle, the others either side. Swipe up or
  down and the next one slides into the middle. The bar above then suggests the word that comes
  after, and tapping one types both. The bar shows whole words only, as many as fit, so on a
  phone with large text the suggestions are no longer cut to look-alikes ("Oka…", "Oka…"). On by
  default; turn it off in Settings → Corrections → Word choices on the keys to keep the choices in
  the bar.

- **Search your clipboard from the keyboard.** Tap "Search clipboard" at the top of the clipboard
  panel and type: the clips that match show in a row under the search, pinned first, with the
  match in bold. Tap one to paste it.
- **Search and pin in Settings → Clipboard history.** Find a clip by any part of it, and pin or
  unpin any item, not only unpin.

- **Emoji for the word you meant.** While a typo is being fixed ("happt" → "happy"), the bar
  already offers the emoji for "happy", and they follow the choice you swipe to. With word choices
  on the keys, up to two emoji keep their place in the bar beside the next-word guesses.

### Changed
- **Resizing from quick settings works like Settings → Size & position.** Drag the bar across
  the top for height and the grip in the middle for lift. Done stays in the middle.
- **Poppins and Aleo are gone from the key fonts.** If you used one, you now get Figtree (for
  Poppins) or Solway (for Aleo).
- **The spacebar says "omakey" when there's only one language and layout,** instead of nothing.
  With more than one, it still names the one you're on.

### Fixed
- **Swipe down right after a word changes that word.** A quick swipe after the space could land
  before the word's choices were ready and type a new word instead; it now waits for them. If
  the app reset its text, the word is found again rather than a guess typed after it.
- **"o" or "j" alone becomes "I", and two-letter typos get fixed.** "js" → "is", "jt" → "it", when
  one fix clearly wins. Measured on noisy typing in nine languages: 2–10 % more typos fixed for
  0.1–1.4 % more turned into the wrong word. "u" and "k" are left alone (they're words in chat),
  and still offer "I".
- **Search boxes follow Grid mode.** Clipboard and emoji search, in their panels and while
  typing a search, are square bordered cells in Grid mode instead of rounded pills.
- **Swipe up steps back through next-word guesses.** After a space, swiping down cycles the
  guesses; swiping up now goes back one at a time and finally takes the guess away, instead of
  saying the word is "already in the dictionary".
- **No "I" in the middle of a word.** Deleting the last letter of "asti" and typing "i" again
  could end as "astI". A word with letters right before it is never corrected or capitalised.
- **No more cut-off words in the suggestion bar.** With word choices on the keys, the bar shows
  only the words that fit whole; a measuring slip let a few in that then ended in "…".
- **No ".." or "..." as next-word guesses.** Guesses without a letter or digit are skipped.
- **The preview in Settings shows your real keys.** It now shows the key next to the spacebar,
  the key left of it, your own long-press symbols and the spacebar label, as the keyboard does.
- **Autocorrect and smart punctuation work in Instagram again.** Its message box asks both for
  autocorrect and for "no suggestions"; omakey now does what the box explicitly asks for.
- **Short typos can be fixed after the fact.** Delete back to a two-letter slip like "wt" and
  swipe down: you now get "we" or "it", not a next-word guess like "the". A fix is only offered
  when it's likelier than what you typed, so "to" isn't second-guessed, and it's never applied
  on its own.
- **Word choices no longer push the first row down.** They sit on the line between the bar and
  the keys, over both. In Grid mode they get a band in the border colour.
- **No more two number rows while holding a letter.** With the bar on its Numbers page, the
  symbols you see while holding a letter already start with the digits, so the bar shows extra
  symbols instead, as it does on the ?123 page.
- **The bar no longer looks frozen with password suggestions.** Swiping sideways across a password
  manager's suggestions moves to the bar's next page once there are no more suggestions that way.
  The suggestions now have rounded corners, shaped like the theme's keys (square in Grid mode).
- **The suggestion bar no longer flickers with Grammarly** (and other assistants that read what
  you type). They select text for an instant as they read it, and the bar flipped to the editing
  tools each time. It now waits until a selection holds, and only a page you swipe to is
  remembered as your choice.
- **Words missing several accents are fixed.** Typing "zolw" in Polish gave "dole"; it now gives
  "żółw", and "zrodlo" gives "źródło". Words with three or more missing accents used to be out of
  reach. Accents come back a little more often in every language that has them.
- **Short words offer their accented form.** "ze" shows "że" in the suggestions (and in the
  swipe that cycles them), "el" shows "él". They're offered, never changed for you, since the
  plain word is usually a word too.
- **Punctuation goes against the word.** Typing a comma, period, ! or ? right after the space
  that ended a word moves the space after it: "test ," becomes "test, ". French keeps its space
  before ! ? : and ;.
- **The whole symbols page works while you hold a letter.** Sliding to the spacebar, Enter,
  Settings, the `=\<` page key or backspace and lifting now does what tapping it does, not only
  the symbols. In Compact mode this is the way to type a new line.

## [6.3.1] — 2026-12-12

Fleksy-style touches from your feedback: letters-only Dvorak and Colemak, a slower double-tap for
a period if you want it, a choice of what the spacebar says, and Learned words in tabs.

### Added
- **Choose how fast you need to double-tap space for a period.** A "Double-tap speed" slider under
  "Double tap space for period" lets the second tap come anywhere from 0.3 to 2 seconds after the
  first. It starts at half a second, as before.
- **Dvorak, Colemak and Colemak-DH with letters only.** New "(letters)" versions take the
  punctuation off the top row, so its keys are wider, the way Fleksy lays them out. Hold `p`
  (Dvorak) or `y` (Colemak) for the apostrophe; comma and period stay beside space. Turn them on
  in Languages → English. The full layouts are unchanged.
- **Choose what the spacebar says**: the language (as before), "omakey", or nothing
  (Settings → Buttons → Spacebar label).

### Changed
- **The spacebar names the layout when one language has two or more layouts on**, not only
  with two languages, so you can see what the globe key switched to.
- **Learned words has tabs** (All, Added, Saved, Typed, Blocked) instead of one long grouped
  list, and **lists only words that are learned**: saved or added ones, and typed words you've
  used 3 times. Words still on their way there are counted in one line under the list.
  Delete all still forgets every word.

## [6.3.0] — 2026-12-11

Hold space for a trackpad that moves up and down and selects, back up and restore, a number row,
more English keyboards, App rules for single apps, typing statistics, emoji for the whole sentence,
and long-press any Quick access tile to open its setting.

### Added
- **The spacebar trackpad moves up and down and selects text.** Hold space as before: sliding up
  or down changes line, a quick slide goes further, and a second finger down turns moving into
  selecting. Lift and the selection stays. A line in the middle of the trackpad says all this
  while you hold. "Select all" stays centred at the top; sliding up below it moves up a line.
  Everything stays selected only while your finger is on it: slide off and the cursor goes back.
- **Shift changes the case of selected text**: Title Case, then CAPITALS, then lowercase. One
  undo puts it back.
- **Copy, Cut and Paste show up in the bar while text is selected**, and the bar goes back to
  suggestions afterwards.
- **What you just copied is offered in the suggestion bar** for a minute and a half, so pasting
  it into the next app is one tap. Same rules as clipboard history: nothing sensitive, nothing
  while incognito, never in a password field.
- **Clipboard history can clean itself up.** Settings → Clipboard → "Keep copied items for": an
  hour, a day, a week, or always (as before). Pinned items always stay.
- **Hold a suggestion to never see it again.** Autocorrect won't change a word into it either.
  Blocked words are listed under Settings → Learned words, one tap to bring each back.
- **Add a word yourself** in Settings → Learned words, without typing it three times first.
- **Learned words shows every word, grouped by where it came from**: added by you, saved while
  typing (swipe up), and learned from typing. Words the keyboard is still learning show
  "Learning · 1 of 3", and can be removed before they stick. It used to list only words already
  learned, so it could say none while a backup counted dozens.
- **Hold time and Backspace speed** in Settings → Gestures.
- **Back up and restore** to a `.omakey` file (Settings → Privacy): pick what to include
  (settings, themes, learned words, snippets, clipboard history, languages with their packs) and
  what to bring back. A heads-up shows exactly what restoring will replace before anything
  changes. Secret snippets travel by name only.
- **A number row**, off unless you turn it on (Settings → Keys → Number row): 1 to 0 above the
  letters, the keyboard one row taller. Hold a digit for its symbol (1 → !, 2 → @ …). On the
  symbols page the row holds the extra symbols (~ % = { } and more) the bar's Numbers page used
  to show there, so letters and symbols stay the same height. While it's on, the bar's Numbers
  page steps aside, and comes back as it was when the row is turned off.
- **More English keyboards**: QWERTZ, AZERTY, Dvorak, Colemak and Colemak-DH, off until you turn
  them on under English in Settings → Languages. Then the globe key steps through them like any
  other layout.
- **Long-press a Quick access tile to open its setting**: Language → Languages, Theme → Theme,
  Autocorrect, Clipboard, Split and the rest, each to its own place in Settings. Languages and
  layouts in the language picker do the same.
- **Key text size**: Small, Default, Large or Larger (Settings → Keys).
- **Typing statistics** (Settings → Privacy → Typing statistics), on a page of its own: words
  typed, autocorrections, suggestions used and the letters they saved you. Counts only, never what you typed; nothing counted while incognito;
  reset any time, or switch off.
- **App rules** (Settings → Privacy → App rules): add an app, from the ones you recently typed in
  or any installed app, and turn autocorrect off there (a terminal), keep it always incognito (a
  banking app) or give it a fixed language. Nothing is listed until you add it. Add app shows
  which language each recent app remembered, and "Forget remembered languages" clears them all.
  Each app also opens in the language you last used there. That's on by default and can be switched off, and a text box
  that asks for a language still wins.
- **Smart punctuation**, off unless you turn it on (Settings → Corrections & suggestions →
  Punctuation): straight double quotes become “curly”, two hyphens make a dash (—), and arrows join
  up: -> and --> make →, <- makes ←, => makes ⇒. Never in
  web, email or password boxes. Apostrophes stay straight so "don't" still matches the dictionary.
- **After an autocorrect, the word you typed shows with ↩** in the suggestion bar: one tap
  puts it back.
- **Snippets can expand on space.** Give a snippet a shortcut, turn on "Expand on space", and
  typing the shortcut and a space swaps in the text, the way iOS text replacement does. One undo
  brings the shortcut back. Off for every existing snippet.
- **Emoji from the sentence**: after a space, the bar offers emoji for what you've written so far,
  not only the last word ("happy birthday to you" → 🎂). Settings → Corrections & suggestions.
- **Hold an emoji to pick its skin tone**, and that emoji keeps it from then on. Choosing a tone
  in Settings still sets every emoji at once.
- **Emoji your phone can't draw are hidden** from the panel, search and suggestions, instead of
  showing as empty boxes.
- **Emoji search in your language**, for language packs that include emoji names (packs can now
  carry them; English search works as before).
- Language pack sources for **German**, **Polish** and **Ukrainian**. Their downloads come with
  the next pack release.

### Fixed
- Sending with a chat app's own Send button from the ?123 page now goes back to the letters in
  apps that clear the box by restarting it (it already did in apps that just move the cursor).
- Holding space to move the cursor could jump out of the text box at the start or end of the
  text, scrolling the page or selecting the page's text instead. The cursor now just stops there.
- With one language that has more than one keyboard (English with Dvorak, say), there was no way
  to switch keyboards: no globe key and no spacebar swipe. Both now show whenever there is
  something to switch to.
- The README said next-word prediction, auto-capitalize, double-tap for a period and swipe right
  for space were off by default; they've been on for new installs since 6.0.0 (and autocorrect
  off). The README now says so.

## [6.2.0] — 2026-12-04

18 designed themes, a new sound for every part of the keyboard, light and dark as their own
choice, suggestions that finish your word, and a new About page.

### Added
- **18 new themes, each built around a painting or a gradient.** Six omanote paintings (Calm
  morning, Blue afternoon, Aurora, Evergreen meadow, Iridescent evening, Silent night), eight
  gradients (Dawn, Ocean, Lilac mist, Mint, Sunset, Ember, Opal, Forest) and four for fun
  (Paper, Typewriter, Terminal, Graphite). Pick one and that's it: the keys, letters, accent,
  popups and panels all come from the theme, and every theme has a light and a dark version that
  follows your phone. Settings → Theme, below your own themes.
- Each theme's colours were chosen ahead of time and checked so every letter, icon and popup stays
  readable on its painting, in Grid mode and with key backgrounds off too.
- **Light and dark is its own choice.** Settings → Theme has Plain or Wallpaper, plus Light and
  dark: follow your phone, or always light, or always dark, for whichever theme is on. A new
  Light / dark quick-settings tile switches it from the keyboard.
- **About, rebuilt.** What's new (this list, inside the app), a way to send feedback, and a nudge
  to rate omakey or star it on GitHub.

### Changed
- **The Theme quick-settings tile goes Plain → Wallpaper → your theme**, the one you last picked
  (a painting, a gradient, a fun theme or your own), and back. It used to drop a picked theme with
  no way back to it. Each tile shows what's on under its name.
- **Key sounds land on the touch.** The click now plays the moment your finger touches a key, not
  when you lift it. The clicks themselves were trimmed too: Deep and Crisp had a sliver of silence
  before the click that you could feel as lag.
- **Cleaner, more natural clicks.** Deep, Crisp, Soft and Classic fade out cleanly instead of
  ending on a hiss, all play at the same loudness, and no two presses sound exactly alike. Space,
  Enter and Backspace sound like the bigger keys they are.
- **Every part of the keyboard has its own sound.** Opening and closing panels, quick settings
  toggles (on and off sound different), page swipes and cursor moves get their own quieter sounds,
  so you can tell them from typing without looking. They're made from the sound you picked: with
  Deep, opening a panel is a quick double Deep click; with Kalimba, two notes. A held backspace gets gentler as it goes
  instead of buzzing.
- **Three new sounds just for fun:** Kalimba (every key a note, always in tune), Bubble and Pencil.

### Fixed
- **Suggestions while you type finish your word instead of guessing a different one.** Typing
  "teach" offered reach, each, tech, tracy — not teach or teacher. Corrections used to fill the
  strip before any completion, and a word typed correctly wasn't offered at all. Now the word you
  typed, its completions and its corrections compete on one score, so "teach" offers teach,
  teacher, teaching, and a real typo ("thier") is still fixed first. Measured on 1,200 words:
  the word you're after shows in the first three slots after fewer letters (47% of letters
  saved, up from 33%), and a correctly typed word is always offered back (up from 17%).
- **With caps lock on, suggestions are in capitals too**, and a word started with Shift gets
  capitalised completions ("Teach" → "Teacher").
- **Vibration works when your phone's touch feedback is off.** Android was silently dropping the
  keyboard's vibration whenever the phone's own touch feedback setting was off. omakey's own
  Vibration switch now decides.

## [6.1.0] — 2026-12-01

Emoji search, a peek at the symbols page while you hold a letter, autocorrect that sees past a
stray digit, and a round of fixes.

### Added
- **Search emoji.** Tap the magnifier in the emoji panel's bottom bar, type a word ("lol", "cat",
  "india") and pick from the matches in the bar above the keys. The search runs on your phone,
  from Unicode's own emoji names and keywords. Your skin tone applies, and what you pick goes into
  Recent. ✕ closes it and returns to the letters.
- **Hold a letter to peek at the symbols page.** The keys turn into the ?123 page while you hold:
  slide to any symbol and lift to type it, and the letters come back. Hold and lift without moving
  to type that letter's own symbol. Letters with accents (é, ñ…) keep their row of variants, and
  so does every letter when you've set your own long-press symbols.

### Fixed
- **A digit typed inside a word is corrected**: "h3llo" becomes hello, "c0ffee" coffee,
  "p30ple" people. Words that are meant to have digits ("mp3", "covid19", "2nd", "user123") are
  left alone, and so are letters right after a number ("24hrs" no longer becomes "24his").
- **Swipe left deletes emoji like ❤️, ✌️, 1️⃣ and 👩🏽‍💻 in one go.** It used to remove only an
  invisible part, leaving the emoji on screen.
- **Recent emoji stay put while the panel is open.** Tapping one no longer jumps it to the front
  and shifts the rest; the new order shows next time you open the panel.
- **A name saved at the start of a sentence keeps its capital** ("Bibek", not "bibek").
- **After sending a message, the keyboard is back on letters**, whether you sent with the
  keyboard's Send key or the app's own send button.
- **One-handed mode matches the normal keyboard** apart from its width: the same space above the
  navigation bar, the same raised position if you've set one, and the side strip in the
  keyboard's colour.
- **All the text tools fit across the bar** without scrolling to reach the first or last one.

### Changed
- **An emoji suggestion after a finished word is added after it.** While you're still typing a
  word, its emoji replaces it, as before; once you've typed a space, "love" plus ❤️ gives
  "love ❤️".
- **Holding a letter with your own long-press symbols** shows them on the row you're holding, not
  in the middle of the keyboard.

## [6.0.1] — 2026-11-28

A fix for a crash when opening emoji, emoji that delete in one go, image paste from clipboard
history, and a keyboard preview in Settings you can actually type on.

### Fixed
- **Opening emoji no longer crashes the keyboard** when the bar above the keys shows the number
  row.
- **One backspace deletes one emoji**, however it's built: 👍🏽, ❤️, 1️⃣, 👨‍👩‍👧 and flags used to
  take several presses and show broken pieces on the way. Undo brings the whole emoji back.
- **The emoji panel's backspace works like the keyboard's**: it deletes a selection whole, undo
  works on it, and holding it keeps deleting.
- **The keyboard preview in Settings answers every key.** Before, only part of one row reacted.

### Added
- **Paste images from clipboard history.** Tap a copied image to put it into the message, in
  apps that accept images (most chat apps). Where a field can't take one, a short note says so.
- **Try your settings on the preview.** On the Theme, Keys and Font pages the preview keyboard
  now behaves like the real one: keys light up or lift, the key-press popup shows in the style
  you picked, Shift and caps lock work, a swipe left plays the delete sweep, and every touch
  vibrates and clicks as you set it.
- **The preview stays at the top** of those pages as you scroll, so you can change a setting far
  down the page and see it at once.

### Changed
- **Emoji and clipboard panels feel like the keys**: taps vibrate and click, and the panels use
  the keyboard font you picked.
- **One-handed side buttons** (switch side, full width, size & position) are easier to hit.
- **Small Settings polish**: rounder search bar, steadier corners and colours on a few buttons and
  chips.

## [6.0.0] — 2026-11-24

The biggest update yet: a new look, snippets, split and compact keyboards, and autocorrect that
leaves your words alone. Many of these came from Лохов Ацамаз, who asked for the punctuation
order, reported the spacebar bug, and suggested holding the spacebar to select all, snippets and
the split keyboard. Thank you.

### Added
- **Compact mode**, a new tile in Quick access. It hides the spacebar row so the keyboard is one row
  shorter, the way Fleksy's compact mode did. Swipe right types a space while it's on. Enter,
  symbols and emoji stay hidden until you turn it off; number pads keep all their keys.
- **Snippets**, like Fleksy's Hotkeys but with no limit. A new Snippets page in the bar above the
  keys holds your saved email, phone number, address or logins: tap one to type it, long-press
  to edit it, and tap + to add one. Mark a snippet **secret** for passwords: it's encrypted on
  your phone, shown as ••••, and hidden while the phone is locked. Snippets are never learned
  as words or saved to clipboard history. Manage them in Settings → Snippets.
  - **Short codes**: give a snippet a code like `@@`, type it, and the suggestion bar offers the
    snippet. Tap it to swap the code for the text. Space never expands a code, and autocorrect
    leaves it alone.
  - **Placeholders**: `{date}`, `{time}` and `{clipboard}` fill themselves in when a snippet is typed.
  - **Save as snippet** from clipboard history (long-press an item).
  - **Export and import** your snippets as a file, to move them to a new phone. Secret snippets are
    never exported.
- **Split keyboard.** On wide screens (an unfolded foldable, a tablet, or a phone in landscape)
  the keys split into two halves with one long spacebar between them, the way Gboard does it.
  The middle keys (G and V on QWERTY) appear on both sides; Settings can turn that off. This
  means a phone turned sideways now splits too: tap the new **Split** tile in Quick access while
  in landscape to turn it off there, and omakey remembers that separately for wide and narrow
  screens.
- **Hold the spacebar for Select All.** Holding the spacebar now clears the keys into a trackpad,
  as on Fleksy: slide sideways to move the cursor, or slide up onto "Select all" and lift to
  select everything.

### Changed
- **A new look, everywhere.** Settings and the keyboard's own panels were redesigned as one
  system: the Figtree typeface, calm neutral colours with one accent, rounded cards, and one set
  of line icons (no more emoji or text characters standing in for icons).
  - **Settings is reorganised** into four groups (Look, Typing, Above the keys, More), with a card
    at the top that tells you whether omakey is ready and offers the one next step. Clipboard has
    its own page; key look, the key-press popup, symbols and the number pad all live under Keys.
  - **Questions come up from the bottom** as sheets with clear choices ("Delete", "Keep it")
    instead of pop-up boxes.
  - **Drag to reorder** the pages above the keys and your snippets: hold one and move it.
  - **Your themes** show as little keyboards; hold one to edit or delete it.
  - **Languages** are marked by their code (EN, NE) rather than a flag.
  - **On the keyboard:** Quick access tiles are larger with clear labels and a close button; the
    word space will type is underlined; a typed snippet shortcut shows as a dark chip; short
    notes (like "word learned") appear as a small pill; the floating keyboard has rounded corners
    and a shadow; emoji categories use simple icons.
- **New defaults for new installs**: the theme takes your wallpaper's colours (or follows the
  phone's light/dark mode where Android can't), the Figtree font, a soft "deep" key sound at half
  volume, next-word suggestions, capitals at the start of sentences, double-space for a full stop,
  swipe right for a space and a lighter vibration. Autocorrect starts off. If you're updating,
  nothing changes: your keyboard keeps the settings it had.
- **Smoother Settings**: pages slide in from the right and back out, search rises from below, and
  a "Try it" button sits on every page. The status card notices straight away when you pick
  omakey as your keyboard. A splash screen shows while the app opens, and the app icon is new.
- **Extension bar pages** is the new name for Bar pages; Emoji settings moved to Keys. Languages
  show their flag.
- **Hold space, slide to Select all**: it now selects the moment your finger reaches it.
- **Key popups float above the keyboard**: the number row above the keys shows them too, and the
  top row's popup is no longer squashed inside the keys. The Classic popup is slightly see-through
  so it doesn't blend into the pressed key; the Lift style lost its shadow.
- **More space between keys on a tall keyboard.** The gap between rows now grows with the
  keyboard's height, so keys (and the spacebar most of all) don't turn into thick slabs.
- **The snippet form says what each field does.** "What gets typed" comes first, with one-tap
  buttons for today's date, the time and what you copied, and a preview of what will be typed.
  "This is a password" hides it. The button label and shortcut explain themselves.
- **Reorder the pages above the keys.** In Settings → Suggestion bar, Suggestions stays first
  and the arrows order the rest. The password-manager switch now sits under Suggestions, where
  those logins appear, and "Manage snippets" sits on the Snippets row.
- **The "Accent" theme only shows on Android 12 and newer**, the phones that have wallpaper
  colours to take it from.
- **Swiping down on punctuation now goes `. , ? !`**, matching the order shown on the keyboard
  (it used to put `!` before `?`). Language packs already installed keep the old order until
  their next update.

### Fixed
- **Snippet shortcuts work in more places.** Typing a shortcut like `@@` didn't offer its snippet
  in fields that ask not to be learned from (incognito tabs, many messengers) or on omakey's own
  Try screen. Now only password fields hold it back. It never needed the Snippets bar page on.
- **Autocorrect no longer rewrites words it doesn't know.** Names, slang, brands and other words
  missing from the dictionary used to be swapped for the nearest common word ("Rohan" became
  "than", "lmao" became "lamp"). Now autocorrect only steps in when it is confident: a clear typo
  like "teh" or "recieve" is still fixed, and when two fixes are about equally likely ("gome" could
  be "home" or "gone") it leaves your word and puts both in the suggestion bar. Wrong corrections
  dropped from about one word in eight to one in forty in our tests, in every language.
- **Undoing a correction teaches the keyboard the word.** Put back what you typed (backspace right
  after the correction, or swipe up) and carry on, and that word is learned straight away instead
  of after three uses. If you never use it again it's forgotten after a few weeks; swipe up on it
  to forget it now.

## [5.8.2] — 2026-11-20

An urgent fix: on Android 13 and older, omakey 5.7.0 to 5.8.1 crashed as soon as it was chosen as
the keyboard. Thanks to the testers who reported it.

### Fixed
- **omakey no longer crashes when you choose it as your keyboard on Android 13 and older.** It
  used something only Android 14 and newer have, and on older phones it closed the moment it
  started. If you went back to an older version because of this, 5.8.2 is safe to install over it:
  your learned words and settings are kept.

## [5.8.1] — 2026-11-20

Two fixes from beta testers: learned words now keep your spelling, and Russian (and other
languages) no longer get red underlines while you type. Thanks to Jablon for reporting that learned
words couldn't be edited, and to Konstantin for reporting the red underlines again and helping track
them down.

### Fixed
- **Learned words keep your spelling.** Edit a learned word to "Bibek" or "iPhone" in Settings →
  Learned words and it stays that way: the keyboard writes it with your capitals whenever it
  suggests, completes or corrects to it, in every language. Swiping up to save a word keeps the
  capitals you typed too, including a word the dictionary only knows in lowercase. Typing it in
  all caps still gives all caps. Editing a word's capitals used to do nothing.
  Thanks to Jablon for reporting it.
- **No more red underlines on Russian (and other languages) while omakey is your keyboard.**
  Android's spell checker kept checking Russian against English even though omakey tells it which
  language you're typing. omakey now switches the system spell checker off while it's your keyboard
  (Android 12 and newer), the way some other keyboards do. omakey's own autocorrect still fixes
  typos as you type. Thanks to Konstantin for reporting it again.
  On Android 11 and older the system spell checker still runs; turn it off in Settings → Spell
  checker if it underlines words you didn't misspell.

## [5.8.0] — 2026-11-18

Fixes and choices from new beta testers: an easier spacebar, gentler and calmer vibration, faster
typing on slower phones, a key popup that's instant and comes in four styles, a key of your choice
in place of the emoji key, and no more stray apostrophe key in Italian. Thanks to Maria for
reporting the apostrophe key and for suggesting a choice of key in place of the emoji key, and to
Prajesh for reporting the vibration and tapping bugs.

### Added
- **Choose the key left of the spacebar** (Settings → Keyboard → Buttons → Key left of the
  spacebar): emoji, the language switch, a comma, or any single character you like. When it isn't
  emoji, the emoji button moves to the bar above the keys, so it's always one tap away. This
  replaces "Swap emoji and language buttons"; if you had that on, you keep the language key.
- **Choose how the key press popup looks** (Settings → Keyboard → Buttons → Key press popup):
  Classic (the bubble you know), Slim (smaller and lighter, just above the key), Key lift (the key
  itself rises and grows, no bubble), or Off. If you had the popup turned off, it stays off.

### Changed
- **Italian and French (QWERTY) keyboards drop the extra apostrophe key**, so the A–L row has its
  usual nine full-size keys, like other keyboards. The apostrophe is still a long-press on the full
  stop key, or put it next to the spacebar in Settings → Keyboard → Buttons. French AZERTY keeps
  its apostrophe key. This comes with the Italian and French 1.0.1 language packs, which are
  already available: the app offers the update.

### Fixed
- **Typing is faster on slower phones.** Each keypress used to redraw the whole keyboard several
  times, to show and hide the key popup and to light up the pressed key. Now only the popup and
  the key you pressed change.
- **The key popup is instant.** It appears the moment your finger touches a letter, instead of
  when you lift it, and disappears right after you let go, or as soon as you start a swipe.
- **The spacebar is as easy to hit as any other key.** A thumb that slides along the spacebar as
  it taps now types a space instead of nothing, and so does a slow press that you let go of
  without moving the cursor.
- **Deleting a word buzzes no harder than typing a key.** It used to feel much heavier, especially
  when held down.
- **Holding Backspace or swipe-to-delete stops vibrating once there's nothing left to delete.**
- **The phone's own keyboard buttons no longer sit on top of the bottom row.** On phones that show
  a hide-keyboard or switch-keyboard button at the bottom of the screen (such as Samsung Galaxy
  phones), the keyboard now leaves room for them.

## [5.7.0] — 2026-11-18

Fixes from the closed beta: smarter contractions and Russian spelling, the missing % sign, no more
red underlines on languages other than English, editable learned words, and calmer, roomier
Settings. Thanks to John for reporting the missing % sign, to Konstantin for reporting the red
underlines on Russian, and to Jablon for reporting the learned-word editing bug and for suggesting
a choice of key next to the spacebar.

### Added
- **Choose the key next to the spacebar** (Settings → Keyboard → Buttons). Keep your language's own
  key (a full stop, or "।" in Nepali), or pick a comma, ?, !, ', - or any single character,
  emoji included. The key it replaces moves to that key's long-press, so nothing goes missing.
- **% is on the keyboard.** It's on the second symbols page, along with every other standard
  symbol. A check now makes sure no symbol can go missing again.
- **The theme tile in Quick Settings includes your own themes.** It steps through the built-in
  themes, then your custom ones, then starts again.

### Changed
- **Contractions fix themselves when you press space.** "dont", "im", "youre" and "thats" become
  "don't", "I'm", "you're" and "that's", and so do "cant", "wont", "hes" and "yall". Words that
  are real on their own, like "well", "its", "were" and "id", stay as you typed them, with the
  contraction waiting in the suggestion bar. Chat shorthand like "pls", "thx", "idk" and "u" is
  left alone, and so are short abbreviations in capitals, like "IM" and "ID".
- **Better Russian spelling fixes.** Common spelling slips are now fixed far more often and changed
  to the wrong word half as often: и for й, а for о, и for е, and a missing ь or ъ.
- **No more red underlines in Russian and other languages.** Each language you turn on now tells
  Android which language you're typing, so the system spell checker checks Russian as Russian
  instead of flagging every word as misspelt English.
- **Softer borders on custom grid themes.** When the border colour is left on automatic, it's now
  a gentle line instead of a hard outline. Keys stay clearly separate from the background.
- **Settings are easier to read.** Each section is a card with more room around every row, a gap
  between the text and its switch, and a thin line between rows. Every description is rewritten
  in plain words, and tapping anywhere on a row flips its switch. Three settings have new names:
  "Password manager logins", "Fleksy symbol layout" and "Delete the space separately". Search
  still finds them by their old names.

### Fixed
- **Editing a learned word.** Changing a word to one that's already in the list crashed the
  screen. Now the two are merged. Changes and removals reach the keyboard straight away instead
  of after a restart, and a word with spaces, digits or symbols is refused with a short note.
- **Built the way Google Play asks.** Release builds are now shrunk and obfuscated, which clears a
  Play Console warning. Nothing changes in how the keyboard works.

## [5.6.0] — 2026-11-12

Search for any setting, switch language with a swipe on the spacebar, colours that stay readable
on every theme, and romanized Nepali that puts what you typed first. Thanks to Denis for reporting
the emoji panel bug in dark mode and for suggesting the spacebar swipe.

The next build will also be released on the Google Play Store. If you'd like to help test it,
reach out to omakey@iambishistha.com.

### Added
- **Search in Settings.** Tap the magnifier next to the Settings title and type what you're after,
  like "vibrate", "dark" or "autocap", to find a setting on any page. Each result shows the page
  and section it's in; tap one to go straight there, with the setting briefly lit up. Back takes
  you to your results, then out of search. Works with TalkBack.
- **Swipe the spacebar to change language** (Settings → Gestures, off by default): with two or
  more languages, swipe right on the spacebar for the next language and left for the one before.
  The language button in the suggestion bar is hidden while this is on. Holding the spacebar and
  dragging still moves the cursor.

### Changed
- **Readable colours on every theme.** Text and icons on the keys, the suggestion bar and the emoji
  and clipboard panels are now checked against whatever they're drawn on, so custom themes and the
  Auto and Accent themes stay easy to read. The emoji and clipboard panels now follow the Auto and
  Accent themes instead of staying dark.
- **Romanized Nepali puts what you typed first.** The word that matches your spelling, h's and
  long vowels included, now comes first, with the dictionary's guess next to it. Stray marks like
  ः no longer win over real words, and "k" gives के.
- **Softer emoji category highlight.** The open category in the emoji panel is now a rounded,
  lightly tinted pill instead of a solid black or white box.
- **Lighter icons in Settings.** Back, search, and the rest are now thin line icons.

### Fixed
- **Swipe-and-hold delete that wouldn't stop.** Swipe-deleting in the Long-press symbols box could
  leave the keyboard deleting and vibrating on its own, even after it closed. It now stops the
  moment you lift your finger. Holding Backspace there had the same problem, and is fixed too.

## [5.5.0] — 2026-10-26

A number pad for number, phone and date boxes, password-manager logins in the suggestion bar, and a fix for the keyboard leaving the symbols page. Thanks to Konstantin for reporting the numpad issue, with a screen recording that showed exactly where it went wrong  + autofill suggestion.

### Added
- **Number pad** (Settings → Keyboard → Number pad, on by default): boxes that only take numbers
  open on a number pad instead of letters. Prices, PINs and text-message codes get digits with
  `- + * / % , .`, phone numbers get `* #` and `+ ( )`, and dates and times get `. : / -`. Delete
  and Enter sit at the ends of the rows where they are on your letter keyboard. With "Show secondary symbols" on, the phone pad shows the letters on each digit. Each kind
  of box can be turned off on its own.
- **Password manager logins in the suggestion bar** (Android 11 and newer): with Google's autofill
  or a password manager like Bitwarden set up for autofill (and its inline option on, where it has
  one), your saved logins show on the Suggestions page when you tap a login box, ready to fill
  with one tap. More than fit at once? Swipe the row or tap › for the next ones. omakey only shows
  them: what they contain stays with the password manager. Settings → Keyboard → Suggestion bar →
  "Autofill suggestions" (on by default). (Note: it currenly shows one account at a time, you'd need to press > to move to next. This is due to omakey's implementation limitation, will fix in another release.)

### Fixed
- **Staying on the symbols page while an app reformats what you type.** Price boxes that add a
  thousands space ("5 823" in Russian lang) and code boxes that rewrite themselves used to throw you back to the
  letters every few digits. The keyboard now stays on the page you are on.


## [5.4.0] — 2026-10-23

Your own long-press symbols, a space after punctuation, a choice of what the bar above the keys
shows, and a new icon. Thanks to @sebsebseb9b for feature request on GitHub issue #10.

### Added
- **Your own long-press symbols** (Settings → Keyboard → Symbols → "Long-press symbols"): type up
  to 10 symbols you use most, like `@ # $ _ &`, and holding any letter shows exactly those, in your
  order. Leave it empty to keep each key's own accents and symbols.
- **Space after punctuation** (Settings → Typing, off by default): `. , ! ? ; :` add a space after
  them so you can carry straight on. Typing a space yourself doesn't add a second one, more
  punctuation joins up ("?!", "..."), and numbers like 3.14, 1,000 and 10:30 stay together. Never
  in web address, email or password fields.
- **Choose the bar's pages** (Settings → Keyboard → "Suggestion bar"): switch Suggestions, Numbers
  or Text tools off. Hide Suggestions and Text tools and you have a fixed number row above the keys.
  Autocorrect and swiping up or down through suggestions keep working with Suggestions hidden.
  (GitHub issue #10)

### Changed
- **New app icon.**

## [5.3.1] — 2026-10-22

A fix release for autocorrect in search boxes, from a user's report. Thanks to @sebsebseb9b for
reporting it.

### Fixed
- **Pressing Search (or Go, Send, Done) sends exactly what you typed.** Autocorrect used to change
  the last word at the moment you submitted it, with no chance to see or undo it. Corrections are
  still offered in the suggestion strip. Autocorrect also no longer changes words in web address,
  email, password and "no suggestions" fields. (GitHub issue #9)
- In some apps (the Google search box, for one) a correction could leave stray letters behind:
  "worfs" was autocorrected to "wwords", and tapping "words" in the suggestions then made
  "wwowords". Corrections, suggestions, the punctuation swipe, double-space for a period, emoji
  chips and the calculator now replace the word in one step, and leave the text alone if an app
  has already changed it, instead of deleting the wrong letters.

## [5.3.0] — 2026-10-22

Fleksy's symbols page and swipe habits, closer suggestions, and a round of fixes from user
feedback. Thanks to Konstantin and John for feedback and suggestions.

### Added
- **Fleksy's symbols page** (Settings → Keyboard → Symbols, on by default): the ?123 page is laid
  out like Fleksy's, and holding a letter gives the symbol in the same spot on it. Turn it off for
  the previous page. "_" moved to the second page.
- **Choose which layouts of a language you use** (Settings → Languages): each layout of Russian,
  Nepali or French can be switched on or off (a check marks the ones that are on); the globe key
  only goes through the ones that are on.
- **Flags next to languages** in Settings → Languages, for installed and downloadable ones.
- **"Count space as its own swipe-left delete"** (Settings → Gestures, off by default) — see below.

### Changed
- **Swipe left takes a trailing space with the word.** "hello my name is " and "hello my name is"
  both become "hello my name " in one swipe; the space before the word stays.
- **Swipe up: put back first, save second.** After autocorrect or a swipe down changed your word,
  swipe up brings back what you typed without saving it; swipe up again to save it. Swipe up on
  a word nothing changed saves it straight away, as before.
- **Fewer far-fetched suggestions.** Words that need three changes to match are only offered for
  long words, and suggestions much weaker than the best one are dropped ("bibek" no longer offers
  "video" and "nine"). A word the keyboard doesn't know stays in the suggestions so you can keep it.
- **An emoji suggestion replaces its word**: tapping 🔥 for "fire" turns "fire" into 🔥.
- **The calculator inserts only the answer**: tapping "1+1=2" leaves "2".
- Settings returns to where you were scrolled when you come back from a page.

### Fixed
- Swipe left in Nepali (Romanized) and Russian (Translit) sometimes did nothing, or the word came
  back on the next letter, while a word was still being typed.
- Auto-capitalise: "i" now becomes "I" (with auto-capitalise or autocorrect on); a new line, a
  blank line and a field opened after ". " now start with a capital; Russian Translit capitalises
  after a full stop; email, web address and password fields are never capitalised; name fields
  capitalise every word.
- Copied text missing from clipboard history: a copy made while the keyboard was hidden (for
  example "Select all" and Copy on a web page) is now picked up the next time the keyboard opens,
  and copying with the keyboard's own Copy button could make the next copy go missing.
- Copying text that is already in the clipboard history moves it to the top instead of adding it
  twice.
- The home-row highlight now shows on the symbols pages too.
- **Haptic strength now works on phones that override vibrations.** Many phones replace a
  keyboard's buzz with their own fixed "strong" click, so the strength slider did nothing. omakey
  now uses the phone's precise click effects where it has them, at the strength you set; a swipe
  feels firmer than a tap, and deleting a word feels like a thud.
- **Key sounds:** the first click after the keyboard starts (and the first delete swoosh) was
  silent; the swoosh played 70 ms late; sounds now start right on the touch and are evened out in
  level. Key sounds stay quiet when the phone is on silent or vibrate.

## [5.2.0] — 2026-10-06

A round of fixes from a Russian user's report, secondary symbols on keys, and Nepali digits.

### Added
- **Secondary symbols on keys** (Settings → Appearance → Keys, off by default): each key shows the
  digit or symbol it types when held, small above its letter. With it on, holding a key and letting
  go types that symbol.
- **Nepali digits.** The number row and the ?123 page type १२३ in Nepali, with 123 on long-press.
  The Devanagari keyboard's top row has both on long-press too (needs the updated Nepali language).
  The calculator answers in the digits you typed: "१२+७=" offers "१९".

### Fixed
- After a comma, the next word was sometimes capitalised. Changing "." to "," with a swipe, or
  deleting the ".", now takes back the capital the "." turned on.
- After autocorrect changed a word, there was no way to swipe back to what you typed. Swiping down
  now goes through other readings of what you typed, swiping up restores it (and saves it), and the
  word you typed is shown in the suggestions.
- Swiping up on a word now always does something you can see: it saves the word, removes a word you
  taught the keyboard (including one it learned because you typed it often), or says the word is
  already in the dictionary.
- Long-press options (like ё on е) are picked by sliding onto the one you see, and show as capitals
  when Shift is on.

## [5.1.0] — 2026-10-02

Italian and Russian, and a theme builder that does the hard part for you.

### Added
- **Italian.** Accents restored as you type ("perche" → "perché", and "perchè" → "perché"), an
  apostrophe key, and "l'", "c'", "un'", "dell'" and friends handled as their own words.
- **Russian**, with three keyboards to choose from in Settings → Languages or with the globe button:
  - ЙЦУКЕН, the standard Russian layout (ё on е, ъ on ь and х).
  - Phonetic (ЯВЕРТЫ): each Cyrillic letter on the English key that sounds like it.
  - Translit: type Russian in English letters and get Cyrillic as you go ("privet" → "привет"),
    whichever common spelling you use — "h", "kh" or "x" for х, "ya" or "ja" for я. The English
    spelling stays one tap away, and Shift capitalises ("Privet" → "Привет").
  Russian needs this version of the app; earlier versions list it but won't install it.

### Changed
- **Custom themes start from one colour.** Pick a background and every other colour (keys, key
  tap, home-row stripe, spacebar, accent, grid border) is chosen for you to match it, light or dark,
  and readable. Change any of them on top; "Reset to automatic" puts one back. New themes start
  light or dark to match your phone.
- Theme editor pages are now in the order background, border, home row, spacebar, key tap, accent,
  and border thickness sits on the grid border page.
- Leaving the theme editor with unsaved changes asks before discarding them.
- The keyboard previews in Settings respond to touch: hold a key to see the tap colour, tap Shift
  for shift and again for caps lock to see the accent.
- Sound & haptics moved to the Typing group in Settings.

## [5.0.0] — 2026-09-26

The languages release. Spanish, French, Brazilian Portuguese and Nepali arrive as small optional
downloads, and a lot of the keyboard around them was reworked while testing them: the strip above
the keys, Settings, the theme colours, and floating mode.

### Added
- **Languages.** Spanish, French, Brazilian Portuguese and Nepali, as optional downloads from Settings → Languages.
  English stays built in; nothing is downloaded unless you ask. Packs contain only data, never
  code, and are checked against a signed list before they're installed.
  - Spanish: ñ, ¿ ¡, and missing accents restored as you type ("cancion" → "canción").
  - Portuguese (Brazil): ç next to L, and accents and tildes restored as you type ("nao" → "não").
  - French: AZERTY or QWERTY, restored accents, and "l'", "j'", "qu'" and friends handled as
    their own words so corrections land on the right part.
  - Nepali: type in English letters and get Devanagari, with other spellings in the strip and the
    English spelling always one tap away; or use the Devanagari keyboard directly.
- **Switching languages.** A globe button at the right of the suggestion bar (tap to switch, hold
  to pick), a Language tile in Quick access, and the language and layout, faded, on the spacebar ("FR - AZERTY", "PT BR - QWERTY"). Apps
  that say which language a field expects get that language automatically. Settings → Keyboard can
  swap the globe and emoji buttons.
- **Double-tap Shift for caps lock**, alongside the long-press that already worked.
- **Words you teach the keyboard are kept per language**, and Settings → Learned words shows which
  language each one belongs to.

### Changed
- **The strip above the keys is reorganised.** The first page is the suggestion bar — Quick access on
  the left, suggestions and emoji in the middle, the language button on the right. The second is
  numbers, the third undo/redo and text tools. Incognito moved into Quick access.
- **Three suggestions instead of six**, spread evenly across the bar, since six never fit.
- **Settings is split into pages** — Appearance, Keyboard, Languages, Typing, Gestures, Privacy &
  data, Sound & haptics, Accessibility, About — instead of one very long scroll.
- **Themes have an accent colour.** Caps lock, active Shift, open buttons and selected Quick access
  tiles use it, so they follow your theme instead of always being grey. Custom themes get an Accent
  field in the editor.
- **One colour rule across the keyboard.** Any key or button fills with the theme's *key tap
  color* while held — in both layout styles, the suggestion bar, the emoji panel and Quick access —
  and anything selected or switched on uses the accent. The delete shimmer and the emoji panel's
  selected category follow the accent too, and the emoji panel lost its fixed black and white tints.
  The theme editor has a new "Key tap color".
- **The globe cycles layouts as well as languages** — English, Spanish, French AZERTY, French QWERTY,
  Portuguese, Nepali Romanized, Nepali Devanagari. The language panel lists the current language's layouts.
- **Quick access** gains a Grid layout toggle. The back arrow in Quick access and the language panel
  is gone; the system back button steps back instead (language → Quick access → keys).
- The emoji key and emoji button are an icon in the key colour, not a colour emoji.
- Settings is fully neutral grey; some controls were still falling back to purple.
- Long-pressing the emoji key no longer opens Settings (Quick access has a Settings tile).
- The privacy notice now covers language pack downloads, the only other thing besides update checks
  that uses the network.

### Fixed
- **Caps lock was hard to see.** On the Light theme its icon was drawn in the same grey as its own
  background; active Shift was a pale grey arrow on a white key.
- **Undo after typing over a selection.** Select text, start typing, and undo now brings the
  selected text back instead of only removing what you typed.
- Undo while a word was still being typed could undo an older step at the wrong place.
- **Only the first drag of the floating keyboard followed your finger**; after that it stayed put and
  jumped on release. Resizing and raising had the same problem.
- **Dragging the floating keyboard stutters no more.** Every frame of the drag was redrawing the whole
  key grid. Taps right after a drag also reach the keyboard at its new position now, instead of the
  app underneath.
- **A floating keyboard moved in landscape is visible in portrait.** Its position was kept from the
  wider screen and left it off the edge.
- The globe button's border went missing in Grid mode when there were no suggestions.
- In Grid mode the line under the suggestion bar disappeared while Quick access or the language
  panel was open.

## [4.1.0] — 2026-09-12

A maintenance release. Floating mode was broken in a way that wasn't obvious, clipboard history was
keeping things it shouldn't, and clipboard pinning turned out to be nearly finished but unreachable.

### Fixed
- **Floating mode actually works.** The app underneath was still being pushed up as though the
  keyboard were docked, and the whole screen swallowed taps even where the keyboard wasn't — so
  everywhere outside the floating keyboard was a dead zone. Both were the same disconnected wire.
- **The floating keyboard can be moved directly**, by a grab bar along its top. Dragging worked
  before, but only after opening Quick access and entering Resize, so repositioning was hidden
  behind a mode.
- **Dragging it is smooth.** Three separate problems: the position was rounded to whole pixels
  every frame, so a slow drag moved the keyboard nowhere at all and a faster one moved it in
  visible steps; the whole keyboard was redrawn each frame instead of just repositioned; and the
  keyboard's window was being resized sixty times a second while dragging vertically.
- **Passwords no longer land in clipboard history.** Copying from a password manager while omakey
  was open saved the value to the device. Clips an app marks as sensitive are now never saved, and
  nothing is saved while incognito is on or a password field is focused. Typed passwords were
  already protected; copied ones weren't.
- **Copied images no longer pile up.** Images that aged out of clipboard history left their files
  behind for good, invisible and never cleaned up. They're removed properly now, including ones
  left behind by earlier versions, and a single copied image is capped in size.
- **"Check for updates" understands pre-release versions.** A release candidate was treated as
  identical to the final release, so anyone running one was never told the real version had
  shipped.
- **The suggestion strip says when it's still loading**, instead of looking empty for the first
  moment after the keyboard opens.

### Added
- **Pin clipboard items.** Long-press an entry in the clipboard panel for Pin / Remove. Pinned
  items stay at the top and are never cleared out to make room for newer ones.
- **Clipboard controls in Settings.** See everything omakey has saved, unpin or remove single
  entries, clear the lot, or turn clipboard history off entirely. Turning it off stops new entries
  without deleting what's already there.
- **The build number is shown** next to the version in Settings → About.

### Changed
- **Quick access "Resize" is now "Size & position".** It repositions as well: drag the grip in the
  middle to raise a normal or one-handed keyboard off the bottom edge for easier thumb reach. That
  was previously only possible in Settings, so the on-keyboard version had half the capability.

### Removed
- The unfinished GIF search placeholder. Searching would have meant sending what you type to a
  third-party service, which isn't a trade this keyboard should make quietly.

### Internal
- Large parts of the codebase were reorganised and given tests — roughly 100 new ones, including
  the database upgrade path, which had never been tested despite holding the one thing you can't
  get back: the words you've taught it. No behaviour change intended from any of that.

## [4.0.0] — 2026-09-11

The keyboard can now be moved, floated and resized from the keyboard itself, autocorrect can fix
the first letter of a word, and undo finally treats a paste as one thing.

### Added
- **Quick access** — a new button at the left of the suggestion strip opens a panel with
  One-handed, Floating, Resize, Theme and Settings. These are decisions you make while looking at
  whatever you're typing into, so they no longer live buried in Settings.
- **Floating keyboard.** Detach it and put it anywhere on screen. The app underneath stays visible
  *and* tappable — tapping outside the keyboard reaches the app, and the app isn't pushed up the
  way a normal keyboard pushes it.
- **One-handed mode.** Shrinks the keyboard to the left or right so a thumb can reach every key,
  with buttons alongside it to switch sides, go back to full width, or resize.
- **Resize from the keyboard**, by dragging its corners, in whatever mode you're currently in.
  Each mode remembers its own size — resizing while floating doesn't change your normal keyboard.
- **Emoji skin tone** (Settings → Appearance) — six tones, shown as real emoji rather than colour
  chips, applied to hands, faces and people everywhere emoji appear.
- **"Add padding"** (Settings → Appearance) — leaves a gap down the left and right edges so the
  outer keys aren't flush against a curved or bezel-less screen edge.
- **A live keyboard preview in Settings**, right under the Normal/Grid picker. It reflects your
  theme, font, key backgrounds, home-row highlight, capitalization and padding as you change them.
- **Two new fonts** — Solway and Aleo.

### Fixed
- **Autocorrect couldn't fix the first letter of a word.** "qccount" never suggested "account",
  "hte" never became "the", "gome" never became "home" — the intended word was simply never
  looked at if its first letter differed. It is now, where the slip is plausible: a neighbouring
  key, a stray leading character, two letters swapped, or a first letter missed entirely. On
  realistic phone typing this fixes **substantially more** typos while making **fewer** wrong
  corrections.
- **Undoing a paste removed it a word at a time.** Pasting a paragraph and undoing chewed
  backwards through it in fragments, because paste was never recorded as an edit at all. A paste,
  a cut, deleting a selection, an emoji, or anything inserted from the clipboard panel is now one
  undo step, however much text it moved — matching how Windows and macOS have always done it.
- **The keyboard remembered words you'd just rejected.** Typing "shoukd", noticing, and fixing it
  still left "shoukd" learned. A word now has to survive — anything suggesting it wasn't what you
  meant (a backspace, a correction, an undo) discards it instead.
- **Words were half-learned after a single use.** A word typed once nudged your suggestions and
  showed up under "Learned words" even though autocorrect didn't trust it yet. Nothing counts as
  learned until its third clean use now — one threshold instead of two. (Trade-off: a name typed
  once won't complete until you've used it a few times.)
- **The "Accent" theme had nothing to do with your device's accent colour.** It was a fixed indigo
  palette that happened to share a name with the "pick accent colour from system" switch — turning
  that switch on gave you one wallpaper-coloured key on an indigo keyboard. Accent now genuinely
  is your device's Material You palette, surfaces included, and follows your system light/dark
  setting too.
- **The system accent colour was read at a single fixed shade**, so it never actually matched the
  accent you see elsewhere in Android, and had poor contrast in one theme or the other. It now
  uses the shade Android itself uses, picked for whether your keyboard is light or dark, with a
  matching label colour so keys stay readable.
- **The delete-word shimmer disappeared when the home-row highlight was off.** They're unrelated
  features that happened to share a switch.
- **The Settings keyboard preview was missing its outline** in Grid mode.

### Changed
- **Settings reorganised.** "Show key press popup" moved to Typing (it's feedback while typing, not
  a static look); "Keyboard size & position" and "Always show capital letters" moved to Appearance,
  next to the preview that shows them.
- Undo now applies in one step rather than character by character, so undoing a long paste no
  longer visibly unwinds.
- Settings is reachable from the keyboard itself, via Quick access — previously only by
  long-pressing the extensions key.

## [3.0.0] — 2026-09-03

### Fixed
- **Next-word prediction was suggesting words in alphabetical order.** The bundled word-pair data
  had lost its frequency information somewhere in how it was originally generated, so after "the"
  the keyboard suggested "a, ability, above, absence, absolute" — alphabetical position was being
  read as "how likely is this word". The word "i" had no next-word data at all, and only about a
  fifth of the dictionary had any. Prediction accuracy has roughly **tripled** as a result.
- **The dictionary contained the misspellings.** Words like "teh", "recieve", "definately" and
  "seperate" were in it, and autocorrect never touches a word it thinks is real — so those typos
  were uncorrectable. The word list is now built against a proper spellchecking dictionary.
- **Saved words couldn't outrank the dictionary.** A word you deliberately taught the keyboard was
  stored alongside the built-in vocabulary in a way that left it weaker than words you'd never
  typed, so saving barely changed anything. Personal words are now kept separately and genuinely
  compete.
- **"seperate" was being corrected to "see rate"**, and "wierd" to "ie rd" — splitting a word into
  two was being judged unfairly against fixing it as one.

### Added
- **Learns the words you use.** Names, slang, jargon and project names you type get picked up
  automatically and start appearing as suggestions instead of being flagged as typos. A word has to
  be typed a few times before it counts as real, so an occasional slip doesn't stick, and words you
  stop using fade out over time. Everything stays on your device.
- **Incognito mode** — an eye button in the tools row pauses learning whenever you want. Password
  fields (and any field that asks not to be remembered) switch it on automatically, before you type
  a single character.
- A **"Learn from my typing"** switch in Settings → Typing, to turn learning off altogether.

### Changed
- **Suggestions are ranked by the words around them**, not just by which word is most common in
  general — the same trigram model now drives correction, completion and next-word prediction.
- **Corrections account for where the keys actually are.** A slip onto a neighbouring key is now
  treated as far more likely than one across the keyboard, instead of every wrong letter costing
  the same.
- **The suggestion strip casts a wider net than autocorrect does.** It'll offer a word further from
  what you typed, because you can see it and choose; the silent auto-fix stays conservative.
- **Suggestions no longer touch the database while you type.** The dictionary is now a single file
  read directly from storage rather than something imported into a database on first launch, so
  there's no first-run import, less memory used, and no database work between keystrokes.

## [2.3.0] — 2026-08-29

### Added
- **Update checking** — Settings' About section now has a "Check for updates" button, plus an
  "Automatic update checks" toggle (on by default) that checks GitHub every 12 hours in the
  background and sends a notification if a new version is out. Never auto-downloads or
  auto-installs anything, and this is the *only* thing that ever touches the network — everything
  else in omakey still works entirely offline.
- **Emoji suggestions matched to the word you're typing** now show up to 2 emoji alongside word
  suggestions, and the word-to-emoji list grew substantially (hundreds of everyday words across
  animals, food, sports, travel, objects, and more).
- **Swipe-left-and-hold now repeats word deletion**, the same way holding backspace already did.

### Changed
- **Theme editor**: the "Show key backgrounds" toggle now also applies to the suggestion bar,
  number keys, and text-editing tool icons — not just the main letter keys — so custom themes stay
  readable there too instead of falling back to invisible/transparent text. The live preview while
  editing a theme now includes a sample of the suggestion bar, and is a bit shorter overall.
- **Theme name is now entered when you tap "Save theme"**, via a small prompt, instead of an
  always-visible field at the top of the editor.

### Fixed
- **Suggestion strip could get "stuck" on an old word** when typing numbers or symbols right after
  deleting a word — it now correctly clears/updates instead of showing a stale suggestion from
  earlier in your typing session.
- **Long-press accent/punctuation popup no longer shows the key you're already holding** as one of
  its own options — just the actual accents/symbols.
- **Custom theme "Key color" now actually applies** in the normal (non-Grid) keyboard layout — a
  new "Show key backgrounds" toggle right in the theme editor makes the color visible, and the
  live preview while editing now reflects it correctly.

## [2.2.2] — 2026-08-27

### Added
- **Swipe up/down now cycles through punctuation** (`. , ! ? ; : ' "`) when the cursor sits right
  after one of them, instead of cycling word suggestions — pairs naturally with double-tap-space
  for period, so you can swipe straight from "." to "," or "!" without retyping. Works with one
  trailing space too — e.g. right after double-tap-space-for-period commits ". ", swiping down
  still cycles the period even though the cursor sits one space past it, not just when directly
  touching it.
- **Space now returns to the letters layout automatically** after typing a symbol on the symbols
  keyboard, matching how most keyboards behave.

### Removed
- **"Double space + swipe down for comma"** — removed. It could insert a comma after an ordinary
  space with no punctuation involved, and cycling further after that could corrupt the word
  itself. Swiping down on a period (including right after double-tap-space-for-period) already
  cycles to a comma via the punctuation-cycling gesture above, which doesn't have either problem.

### Fixed
- **Swipe-left to delete a word no longer eats the trailing space with it** — typing a word then a
  space (typed or via swipe-right) and swiping left now deletes just that space first; the word
  itself is a separate, following swipe. Multiple trailing spaces are removed one swipe at a time.
- **Autocorrect suggestions now respect the word's original capitalization** — typing "Hwllo" now
  suggests "Hello", not "hello".
- **Repeated swipe-down cycling after a period could corrupt the word** (e.g. "hello" turning into
  "hhell", then "hhelp", then "hheld") — a bookkeeping bug that miscounted how many characters sit
  between the word and the cursor after double-tap-space-for-period, causing one stray character
  to survive each cycle.
- Minor performance improvements to keyboard layout/resize handling.

## [2.2.1] — 2026-08-21

### Added
- **"Double space + swipe down for comma"** — off by default — swipe down right after a space to
  insert a comma instead, the same idea as "Double-tap space for period" but for commas. The comma
  sits glued directly to the word before it, never separated from it by whitespace.
- **Emoji suggestions in the suggestion strip** — typing a word like "sad" or "happy" now offers a
  few matching emoji as extra chips alongside the word suggestions; tapping one inserts it right
  next to the word without touching the word itself.

### Changed
- **The inline calculator now shows the full expression, not just the answer** — typing "1+4="
  offers "1+4=5" in the suggestion strip instead of a bare "5". Tapping it fills in the missing
  "5" so the field ends up reading "1+4=5".

### Fixed
- **Backspacing into an already-evaluated calculator expression lost the suggestion entirely**,
  forcing the whole thing to be retyped from scratch to see a result again — e.g. removing the
  applied "5" from "1+4=5" left "1+4=" with no suggestion showing. It's now re-derived on every
  backspace, not just fresh "=" keystrokes.
- **Select all + Copy could save two copies of the same text to clipboard history** — the explicit
  "record this copy" step and the system clipboard-change listener's own fallback capture could
  disagree about what text was actually copied (one trimmed, one not), so if the listener ever
  fired for the same copy the fallback path's duplicate-detection silently failed. Both paths now
  trim consistently.

## [2.2.0] — 2026-08-16

A new keyboard layout style, plus a large batch of autocorrect, gesture, and emoji-panel fixes.

### Added
- **Clipboard history now has its own Grid-mode layout** — a bordered 2-column grid matching the
  rest of Grid mode, instead of the same floating card list Normal mode uses.
- **Grid layout mode** — a new "Layout style" toggle in Settings → Appearance, independent of
  which color theme is picked. Every key becomes a bordered, edge-to-edge cell, and a pressed key
  fills its whole cell solid instead of just dimming, for a plain spreadsheet-like look. Works
  with Light, Dark, Follow-system, Accent, and your own custom themes.
- **Grid mode's border is fully customizable** — a dedicated color (defaults to a legible
  dark/light grey depending on the theme) and a thickness preset (Small/Medium/Large), both
  editable from the theme editor.
- **Custom themes now remember which layout mode they were designed for** and the Settings theme
  list only shows the ones relevant to whichever mode is currently active — a theme tuned while
  looking at Normal mode often has Grid-specific fields nobody ever actually chose, and vice
  versa. Themes made before this existed still show up in both, untagged.
- **A "Recent" emoji category**, always shown first, tracking your most-recently-used emoji so you
  don't have to hunt for the same one repeatedly.
- **A "Show key press popup" setting** — turn off the brief enlarged-letter bubble that appears
  above your finger on every tap, independent of the separate long-press accent/punctuation
  popup.
- **"Double-tap space for period"** — off by default — tap (or swipe right, if that gesture is
  enabled) space twice quickly to insert a period instead of two spaces, same convention as most
  mainstream keyboards. Works identically whether you're tapping the spacebar or using the
  swipe-right-for-space gesture.

### Changed
- **The suggestion strip now clearly shows which candidate is about to be typed** while you cycle
  through alternatives with swipe up/down — the active one renders at full brightness, the rest
  fade, instead of every candidate looking equally "selected."
- **Autocorrect no longer suggests broken word-splits for obvious typos** — "helko" now correctly
  suggests "hello" (not "he lo"), "thid" now suggests "this" (not "th id"). Splitting a run-together
  phrase like "thisis" into "this is" still works correctly when that's genuinely the best fix.
- **Swipe-left delete treats a trailing emoji or punctuation mark as its own unit** — e.g.
  "hahaha😂" now deletes the emoji on one swipe and the word on the next, instead of both at once.
- **Swipe-up save now learns the right word even with the cursor sitting after a trailing space**
  (e.g. "bibek |") — it used to silently do nothing in that specific case.
- **The learn/unlearn confirmation ("word learned") now shows up regardless of which extension bar
  tab or panel is open**, not just the suggestion strip.
- Settings reorganized: **Theme is now split into Presets** (a simple Light/Dark/Follow
  system/Accent toggle) **and Custom themes** (filtered by layout mode, see above). **Layout style
  moved to the top of Appearance**, since it decides how the rest of that section applies. **"Key
  backgrounds" and "Home row highlight" moved from Typing to Appearance.** "Key preview popup"
  renamed to **"Long press for special characters"** for clarity against the new tap-popup
  setting. Checkmarks replaced with clearer selected-state styling (segmented toggles, highlighted
  borders) throughout, and spacing between related settings rows increased for readability.

### Fixed
- **Fast typing could still occasionally transpose two letters** when a second finger landed on
  the next key before the first one lifted — commit order now always matches press order.
- **The suggestion/tools/numbers bar could go completely invisible** in some states — a real
  regression, now fixed.
- **Emoji panel**: the Recent category's transition no longer looks like a glitchy "expand" instead
  of a clean slide; the category tab row now scrolls to keep the active category visible when you
  swipe past off-screen ones; deleting all your text via the emoji panel's own backspace button no
  longer leaves stale suggestions sitting in the strip; emoji now sit centered in their grid cells.
- A long tail of Grid-mode visual consistency fixes — border thickness, missing borders, background
  fills, and padding across the suggestion strip, tools row, number row, emoji panel, and extension
  tabs, so every screen of the keyboard renders consistently in Grid mode.
- **Long-pressing a clipboard item to delete it no longer closes/crashes the keyboard** — the
  delete confirmation used a system dialog that didn't fit how the keyboard hosts its own window;
  replaced with a confirmation that renders in-place like every other popup in the app.
- **Copied images now actually show up in clipboard history.** They used to be missed entirely
  whenever the image was copied from an app with no keyboard on screen (the common case — gallery,
  files, browser), since the clipboard listener only runs while the keyboard is visible and can't
  catch up on anything retroactively. Opening the clipboard panel now does a one-time check for
  whatever's currently on the clipboard first, so nothing gets missed.
- **Swipe-left now deletes the whole word even when the cursor is sitting in the middle of it**,
  not just the half behind the cursor — e.g. tapping into the middle of "hello" and swiping left
  used to leave half the word behind.
- **Special-character and kaomoji cells in the emoji panel no longer render at uneven heights** —
  different glyphs were falling back to different system fonts with different line heights, which
  threw off the Grid-mode borders.

## [2.1.2] — 2026-08-13

### Fixed
- **Fast typing dropping or scrambling letters** (e.g. "this" registering as "thsi", or a space
  landing before the last letter of a word) — a per-keystroke spelling-correction scan was
  running on the main thread, competing with the touch input pipeline under fast typing. It now
  runs in the background, off the typing hot path.
- **Autocorrect missing obvious fixes** like "autocorrecr" → "autocorrect" — a handful of common
  words (autocorrect, emoji, selfie, hashtag, youtube, whatsapp, instagram) weren't in the
  dictionary at all. Added, and existing installs now actually pick up dictionary updates like
  this one instead of staying frozen at whatever shipped on first install.
- **Caps lock's highlight color looked like plain grey on custom themes** — now uses the same
  accent color already used for other "active" key states, so it reads clearly regardless of
  theme.
- **The delete-word shimmer animation could replay itself when switching between the letter and
  symbol keyboards**, even with no delete in between.
- **Typing an emoji then hitting backspace showed a "?" instead of deleting it** — most emoji are
  encoded as a pair of characters internally; backspace was only removing half of the pair.
- **Long-pressing a key near the right edge of the keyboard (P, L, M) couldn't reach every accent/
  symbol option** — there was no physical screen room to drag further right. Dragging now works
  in either direction from any key.
- Theme editor: the color picker wasn't actually centered (a real layout bug, not just a style
  miss), and its hex code field could render with invisible text and a squeezed-looking box.

### Changed
- **The delete-word shimmer animation is faster** and now noticeably brighter on dark themes,
  where it used to be nearly invisible.
- **Long-press special-character picker redesigned**: instead of a small popup above the held
  key, the whole keyboard now fades into a full-width symbol-picking mode — drag anywhere to
  browse, release to select, and it fades back to the letter keyboard automatically.
- **Theme editor overhauled**: the live keyboard preview now shows the full keyboard (not just
  one row) and stays on screen the whole time you're editing, instead of scrolling away. The 4
  color pickers moved from a stacked list into a swipeable, one-at-a-time carousel with a page-dot
  indicator. The color picker also gained a hex code field (type a color code directly, or copy
  the current one) alongside the visual picker.

## [2.1.0] — 2026-08-13

### Fixed
- **The Enter key's contextual action (Go/Search/Send/etc.) actually fires now** — e.g. tapping
  the arrow in a browser's URL bar, or the search icon after typing a query, previously did
  nothing at all even though the key's icon correctly showed what it should do.
- **Suggestions for the word before your cursor now show up right after a delete** — e.g. typing
  "okay i wont do", deleting "do", and swiping down to fix "wont" now works immediately, instead
  of the suggestion strip staying empty until you typed something else.
- **Undo/redo is more reliable** — fixed cases where undoing could drop punctuation or insert an
  extra space, and single backspaces (not just whole-word swipe-deletes) are now undoable too.
- **Long-press popups now work on every letter, not just vowels** — holding a consonant like "z"
  previously did nothing at all.
- **The swipe-left delete sound now follows your tap-volume setting** — it used to sit at its own
  fixed volume, out of step with the slider.

### Added
- **A distinct "swoosh" sound** for swipe-left word deletion, instead of reusing the ordinary key
  tap sound.
- **A shimmer animation** along the home row's top and bottom edges when you swipe left to delete
  a word.
- **A "Always show capital letters" setting** (on by default, matching omakey's existing look) —
  turn it off for the more familiar keyboard behavior where keys show lowercase letters until you
  press Shift.
- **Long-press a key to drag-select accents and punctuation** — holding a key now pops up its
  accent/punctuation variants right above it; without lifting your finger, drag over to the one
  you want and let go to type it. Every letter key now has something to pop up, not just the
  vowels — mirrored from the symbols keyboard's own layout (e.g. holding "z" shows "*", the same
  position it sits at on the symbols page). Dragging past a key's own popup reveals a few extra
  everyday symbols, fading in as a subtle cue that you've moved into a different tier.
- **A new app icon.**

### Changed
- **Brand name is now styled all-lowercase ("omakey")** everywhere it's shown — app name, Settings
  screens, and this changelog/README included.

## [2.0.0] — 2026-08-13

A full rethink of the suggestion strip and correction engine, plus gestures, theming, the
extension bar, the emoji panel, and the settings screens — enough ground covered since 1.1.1 to
call this the 2.0 release.

### Added
- **The suggestion strip now offers alternatives for a word even when it's already valid** — e.g.
  typing "well" (correctly) still offers "we'll" and other close real words to swipe/tap to,
  since only you can tell which one was actually meant.
- **Swipe up/down now genuinely cycles** through alternatives in either direction, however many
  times, whether the word is still being typed, just finished, or the cursor is sitting inside an
  already-committed one after a tap — not a one-shot "accept the fix" anymore.
- **Real edit-distance-2 correction** — typos needing two fixes (like a swapped pair *and* a
  wrong letter, e.g. "keynaord" → "keyboard") are now caught, not just single-character typos.
- **Contraction suggestions** ("well" → "we'll", plus the existing "im"/"weve"/etc. set) work
  correctly now regardless of whether the plain form happens to already be a "known" word.
- **Contraction coverage significantly expanded** (he'd/he'll, she'd/she'll, it'd/it'll,
  there's/there'd, here's, who'll/who'd, that'd/that'll, should've/could've/would've/might've/
  must've, mightn't/oughtn't, ain't, y'all, o'clock, and more) plus **fuzzy matching** for typos
  of a contraction itself (e.g. "shoudve" → "should've"), and a fix for short contraction forms
  like "im"/"id" that were being silently dropped before contraction lookup ever ran.
- **A "Keyboard position" setting** — drag the keyboard up or down to raise it off the bottom edge
  for easier one-handed thumb reach, capped so it can never be dragged past the middle of the
  screen.
- **A consistent Phosphor-style filled icon set** for Shift, Backspace, and every Enter state
  (not just "Done" — Go, Search, Send, Next, Previous, and the plain return key all get their own
  icon now) — styled after Fleksy: dimmed by default, lighting up to full brightness the moment
  you actually press it.
- **Caps lock** — long-press (hold) shift to lock in all-caps typing, distinct from a plain tap's
  one-shot "capitalize just the next letter." The shift icon and key background both change while
  it's engaged so it's obvious it's on; tapping shift again turns it fully off.
- **Swipe right for space** — off by default — a Settings toggle under Typing → Gestures.
- **Icons for the Tools tab** (select all / copy / cut / paste / clipboard history) replacing
  plain text labels, same Phosphor icon family as the rest of the keyboard.
- **Version number** now shown at the bottom of the About section in Settings.

### Changed
- **Numbers page now comes before Tools** in the suggestion strip's swipeable pages (Suggestions →
  Numbers → Tools).
- **Number keys now match the size/font/padding of every other key** — previously noticeably
  smaller and differently spaced.
- **Swiping between suggestion-strip pages (Suggestions/Numbers/Tools) needs a much shorter swipe**
  to commit — previously required a near-full-width flick.
- **Removed the page-position dots** from the suggestion strip.
- **Light and Dark themes now use the same spacebar accent color** — they used to differ, which
  read as inconsistent rather than intentional.

### Added (theming)
- **"Follow system" theme option** — a new entry in the theme picker, alongside Light/Dark/Accent,
  that switches the keyboard between Light and Dark automatically to match your device's system
  setting, live.
- **"Pick accent color from system"** toggle (Android 12+ only) — pulls the spacebar's accent
  color from your device's actual Material You palette instead of the theme's own fixed color.
- **Build your own theme** — a new "Create your own theme" entry in the theme picker opens a
  full HSV color picker for the 4 colors that matter most (background, key color, home-row
  stripe, spacebar), with a live preview. Save as many as you like, switch between them like any
  other theme, and edit or delete them later.
- **Long-press-and-drag the spacebar to move the cursor** — hold the spacebar, then drag left or
  right to move the cursor one character at a time, without needing to tap precisely in the text.
- **A simple inline calculator** — type an expression like "12+7=" and the result ("19") shows up
  in the suggestion strip, ready to swipe or tap in. Handles +, -, *, / with standard order of
  operations; never applies itself automatically.
- **Undo/redo** — two new buttons in the Tools tab undo or redo your last few typed or deleted
  words.
- **A tidier Settings page** — divider lines now separate individual settings within each
  section, and rows like "Learned words" and "Keyboard position" are fully tappable instead of
  needing to hit a small button on the right.
- **A sound volume slider** in Settings, independent of which click sound is selected.

### Removed
- **The redundant dismiss ("⌄") strip** beneath the key grid — the system's own back button/
  gesture already hides the keyboard, so this was duplicate and just ate vertical space.

### Fixed
- **A real bug where "thisis" corrected to "thesis" instead of splitting into "this is"** —
  "thisis" is also one edit away from the real word "thesis," and the old engine tried single-word
  fixes before ever attempting a split. Splits are now tried first.
- **Swipe-up-to-save now saves what you actually typed**, not whatever alternative happened to be
  displayed after cycling through a few options.
- **Swipe up was silently replacing the typed word with the first suggestion instead of saving
  it** — a real bug in the swipe-up handler where "not cycling yet" was wrongly treated the same
  as "advance to the first suggestion" instead of "keep what I typed."
- **The alternatives search no longer suggests obscure/rare words** it happened to find nearby.
- Swipe-up-to-save skips words that are already in the dictionary instead of redundantly re-saving them.
- **Swipe-left-to-delete-word could fire instead of the spacebar cursor-drag gesture** on a fast
  left-drag starting on the spacebar — the two gestures raced, and delete-word sometimes won.
  Swipe-left is now never recognized when it starts on the spacebar.
- **Swipe-up to save/learn a word only worked while the word was still being typed** — the far more
  common case (a word you'd already finished, or navigated back into) silently did nothing. Swipe
  up now works uniformly, and swiping up a second time on a word you saved un-learns it again —
  either way, a brief "`word` learnt"/"`word` unlearnt" confirmation flashes in the suggestion
  strip.
- **Selecting all text and then swiping left or backspacing now deletes the whole selection**,
  instead of only removing one word/character next to the cursor and leaving the rest selected.
- **The clipboard-history listener no longer runs for the keyboard's entire lifetime** — it's now
  only active while the keyboard is actually visible, so it doesn't read (and trigger Android's
  "app read your clipboard" notification for) clipboard changes made in other apps while omakey
  isn't on screen.
- **The suggestion strip now remembers which page (Suggestions/Numbers/Tools) you last had open**,
  across app restarts, instead of always resetting to Suggestions.
- **The Tools tab is now visually grouped** — Undo/Redo, then Select all/Copy/Cut/Paste, then
  Clipboard, separated by dividers instead of one flat row of icons.
- **A redesigned clipboard-manager mode** — opening it keeps the familiar top strip in place
  (rather than swapping in a separate header), dims every icon except Clipboard, and disables
  swiping between pages while it's open. Tapping Clipboard again closes it.
- **Copied images now show up in the clipboard manager**, not just text.
- **Long-press a clipboard item to remove it.**
- **Fixed invisible emoji/special-character keys** — the emoji grid had no explicit text color at
  all, so every glyph rendered in the platform default (black), invisible on dark themes.
- **The emoji panel's backspace key now matches the alphabet keyboard's exactly** — same icon,
  same dimmed-by-default/lit-on-press treatment, instead of a plain "⌫" glyph.
- **Smooth transitions** — switching emoji categories, and switching between the normal keyboard
  and the emoji/clipboard panels, now cross-fades instead of swapping instantly.
- **A dedicated emoticons/kaomoji category** — "(^_^)" style text faces, separate from unicode
  emoji.
- **Fixed the keyboard visibly shifting width when switching between letters and symbols** — the
  symbols pages were missing the extra key slot letters mode has for the emoji shortcut. That
  slot now holds a Settings shortcut on the symbols pages instead of being left empty.
- **The Numbers page in the suggestion strip shows extra special characters while you're on a
  symbols page**, instead of repeating the same digits already on the main grid.
- **Keyboard height is now the same full-screen drag-to-resize experience as Keyboard position**,
  instead of an always-visible inline editor taking up space in the Typing section.
- **"Pick accent color from system" no longer overrides your own custom themes** — it only ever
  applies to Light, Dark, Follow system, and Accent.
- **The Setup section now shows a checkmark or exclamation mark** next to each step, so you can
  tell at a glance whether omakey is enabled and set as your active keyboard.
- **Learned words can now be edited**, not just removed.
- **The Keyboard height drag handle now sits above the preview and is clearly visible**, instead
  of a barely-visible bar pushed down near the bottom of the screen — and dragging it up now
  correctly grows the keyboard (was backwards).
- **"Keyboard height" and "Keyboard position" are now one combined "Keyboard size & position"
  screen** — drag the handle to resize, drag the grip inside the preview to reposition, both on
  the same live preview instead of two separate screens.
- **Back button/gesture on the Keyboard position/height, theme editor, learned words, and test-
  typing screens now returns to Settings**, instead of exiting the app entirely.
- **Emoticons/kaomoji now fit their own width** instead of being squeezed into the same fixed
  8-column grid as single-character emoji — adaptive columns and a smaller font stop long kaomoji
  strings from wrapping awkwardly.
- **A new "Auto-capitalize" setting** (off by default) — capitalizes the first letter of a new
  field and after sentence-ending punctuation (`.`/`!`/`?`).
- **Fixed the backspace key shifting position when switching between letters and symbols mode** —
  the symbols pages' bottom row had one more key than the letters layout's equivalent row, so its
  total width didn't match, visibly nudging every key after the first special key.
- **Switching between the keyboard and the emoji/clipboard panel now slides up/down**, and
  swiping between emoji categories now slides left/right, instead of a directionless cross-fade.
- **Copying/cutting text no longer shows a second "read your clipboard" toast** on top of the
  system's own "Copied to clipboard" one — omakey already knows what it just copied, so it no
  longer needs to read the clipboard back to record it in history. (Fixed for real this time — the
  first attempt suppressed the read but missed that the underlying listener could end up
  registered twice, which independently re-triggered the same toast.)
- **Light, Dark, and Follow-system themes now use a neutral spacebar** — it blends in with the
  rest of the keys unless you turn on "Pick accent color from system," instead of always showing
  a blue accent whether you asked for it or not.

## [1.1.1] — 2026-08-12

A round of fixes from real daily-driver feedback on 1.1.0.

### Fixed
- **The keyboard no longer silently learns every word you type.** Previously, finishing any word
  (even a typo that wasn't caught) permanently marked it "known" and immune to correction — the
  only way to teach the dictionary a new word is now the explicit swipe-up "save word" gesture.
- **Correction suggestions no longer disappear when the Autocorrect toggle is off.** That toggle
  now only controls the silent, automatic fix-as-you-type behavior — the suggestion-strip
  corrections you swipe or tap to accept (live mid-word, after a space/punctuation/Enter, and
  cursor-following) are available regardless of the toggle, as they always should have been.
- **A word that would've been auto-corrected but wasn't (toggle off) now still gets offered as a
  fix after the fact** — e.g. typing "hwllo " with autocorrect off now shows "hello" in the strip
  instead of nothing.
- **"Deep" and "Soft" keypress sounds were completely silent.** A bug in how the audio clips were
  trimmed caused the fade-out to zero out the entire clip before it ever played. Re-trimmed and
  verified both actually produce sound.

## [1.1.0] — 2026-08-12

A settings overhaul plus a much smarter autocorrect/prediction system, driven by real on-device
typing feedback.

### Added
- **Settings reorganized into clear sections** (Setup, Appearance, Typing, Sound & Haptics,
  Accessibility, About) instead of one long undifferentiated list.
- **A floating "test your keyboard" button** in Settings opens a full-screen area to try typing
  without leaving the app — warns and offers a one-tap switch if omakey isn't your active
  keyboard yet.
- **Autocorrect toggle** in Settings.
- **Live correction suggestions** — a typo like "corrcet" now shows "correct" right in the
  suggestion strip while you're still mid-word, not just after you finish it.
- **"Did you mean" corrections for real-word mistakes** — typing "thus" when you meant "this"
  (both real words, just the wrong one) gets offered as a fix based on surrounding context,
  shown after you finish the word (space, punctuation, or Enter) and never auto-applied.
- **Correction now follows your cursor** — tap or navigate back into a word you already typed
  and the suggestion strip still offers a fix for it.
- **Missing-space correction** — "thisis" or "thisbis" gets split back into "this is"
  automatically.
- **Next-word prediction is now optional** (off by default) — a Settings toggle for the
  bigram/history-based "what word comes next" guesses, independent of autocorrect.
- **Suggestion strip shows up to 6 candidates**, not 3.
- **A "Learned words" screen** in Settings — view, search, and remove words your own typing has
  taught the keyboard, individually or all at once.
- **The Enter key is now contextual** — becomes "Go," "Search," "Send," "Next," or "Done" when
  the field asks for one of those instead of always inserting a line break.
- **A second symbols page** (reachable via the `=\<` key) with additional special characters,
  and a directly-tappable comma on the main symbols page.
- **Choice of keypress click sounds**, with a tap-to-preview picker in Settings.
- **Swipe left/right in the emoji panel** to move between categories.

### Fixed
- **A real bug where the bundled dictionary could get silently stuck** at a tiny fraction of its
  full 60,000-word size if the keyboard process was killed mid-seed on first run (which the OS
  does routinely to background IME services) — seeding now correctly resumes instead of
  believing it already finished.
- **Backspacing away an autocorrect fix no longer immediately re-triggers it** on the very next
  word boundary — reverting a correction now actually sticks.
- **Purple/violet accents in Settings replaced** with a neutral grey palette.
- **The Settings title no longer sits under the status bar.**
- **Emoji category tab icons that were invisible** (black-on-dark, every tab except the emoji
  glyph itself) now render in the correct theme color.

## [1.0.0] — 2026-08-12

The first proper release. omakey went from a from-scratch prototype to a genuinely daily-driver-
ready keyboard: fast gesture typing, real offline autocorrect and next-word prediction, a full
modern emoji picker, and a keyboard that feels tuned rather than just functional.

### Added
- **Real autocorrect.** Typos are now corrected automatically as you type — not just suggested.
  If it gets one wrong, one tap of backspace undoes the correction and restores exactly what you
  typed.
- **Next-word prediction that actually works out of the box.** Previously, word prediction only
  improved the more you personally typed — a fresh install had essentially nothing to offer.
  Now it's pre-loaded with real language data, so predictions are useful from the very first
  sentence you type.
- **A full, modern emoji picker.** Thousands of emoji across every standard category —
  smileys, people, animals, food, travel, activities, objects, symbols, and flags — plus a
  dedicated special-characters picker (°, ™, §, arrows, math symbols, and more).
- **A redesigned suggestions strip.** The bar above your keyboard is now a single swipeable
  space with three pages: word suggestions, quick text tools (select all / copy / cut / paste /
  clipboard history), and a numbers row — swipe between them instead of hunting through menus.
- **A per-key tap preview.** Every key press now briefly shows an enlarged preview of what you
  typed, so you always know you hit the right key.
- **Adjustable haptic and sound feedback**, with a strength slider so it feels right for your
  device and preference.
- **Multi-finger typing support.** Typing fast with overlapping finger taps no longer drops
  keystrokes.

### Changed
- **Tighter key spacing** for faster, more comfortable typing — less wasted space between rows.
- **Rebalanced fonts.** Poppins and Figtree were both adjusted after feedback that one looked
  too heavy and the other too thin — they're properly weighted now, and just labeled "Poppins" /
  "Figtree" instead of exposing internal weight names.
- **Gesture sensitivity is now tunable** in Settings, and swipe-to-delete-word is significantly
  more reliable, especially during fast typing.
- **The numbers row moved** out of the main keyboard into the swipeable suggestions strip, so it
  no longer costs permanent vertical space.

### Fixed
- Haptic feedback that felt like it wasn't working — vibrations were actually firing but too
  short and subtle to notice on most hardware; now properly felt at every strength setting.
- Keypress sound not playing on some devices due to a system-level "touch sounds" setting outside
  the app's control — sound now plays reliably regardless of that setting.
- Dropped keystrokes during fast typing.
- Inconsistent key sizing between letter and symbol keyboard modes.
- Various emoji panel visibility and layout issues.

## [0.2.0] and earlier

Initial from-scratch build: core QWERTY typing, Fleksy-style edge-to-edge gestures (swipe to
delete/space/cycle suggestions), a basic offline dictionary and suggestion engine, an
extension system with clipboard history and emoji panels, theming, and accessibility fallback
for screen readers.
