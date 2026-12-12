# Fleksy quick wins: double-tap timing, letters-only Dvorak/Colemak

**Why.** Feedback from Fleksy users (Reddit, 2026-12): the double-tap-space window is too short
(Fleksy's feels "forever"), and the apostrophe on Colemak's top row / `' , .` on Dvorak's isn't
what they're used to (Fleksy's rows are letters only). Make switchers feel at home without
changing anything for current users.

**Goals.** A user-set double-tap window; letters-only versions of Dvorak, Colemak, Colemak-DH.
**Non-goals.** A key rearrangement editor; changing the default window; touching the existing
layouts. **Anti-goals.** Anyone's typing changes on update.

## Approaches
- Letters-only as **separate layout entries** (picked): no new setting, both versions stay, fits
  the existing per-layout on/off list.
- One switch changing all three layouts: shorter list, but a setting only these users need, and
  the layout would depend on a preference.

## Design
**Double-tap window.** `AutocorrectSettings.doubleTapSpaceWindowMs` (default 500, clamped
300–2000), stored in the same prefs. Settings: a slider under "Double tap space for period",
100 ms steps, value shown in seconds, disabled while the switch is off.
`KeyboardViewModel.shouldConvertDoubleSpaceToPeriod` reads the setting instead of the constant.

**Letters-only layouts.** `EnglishLayouts.DvorakLetters` (`p y f g c r l`), `ColemakLetters`
(`q w f p g j l u y`), `ColemakDhLetters` (`q w f p b j l u y`); the home and bottom rows are the
originals'. Top-row keys widen to fill the row (rows of weight-1 keys spread across the width,
as QWERTY's 9-key home row does). `'` is added to the
long-press of the key it sat next to (Colemak: `y`, Dvorak: `p`). Digit long-presses keep their
grid position (key index). Added to `choices` right after their originals and to `offByDefault`.
Names: "Dvorak (letters only)" etc. Settings search keeps finding them via "dvorak"/"colemak";
add "letters only".

**Left to the builder.** Slider component reuse, test shape.
