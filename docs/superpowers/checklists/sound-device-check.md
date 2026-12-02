# Sound & haptics — device check

Tests can't prove feel, timing or loudness on a real speaker and motor. Run this on the phone
after installing a build of `feature/premium-sound`. **You** install and type; agents don't
inject input on this phone.

## Per pack (pick it in Settings → Sound & haptics, then open any text field)

For each of: Kalimba, Raindrop, Bubble, Retro, plus each Keyboards pack once its recordings land.

- [ ] Fast two-thumb typing for ~20 seconds: no two presses sound identical, nothing cuts off,
      no lag between the key lighting up and the sound.
- [ ] Space and Enter sound bigger than letters; shift/?123 lighter.
- [ ] Hold backspace on a long line: repeats get gentler, never a continuous buzz.
- [ ] Swipe left to delete a word, swipe up/down through suggestions.
- [ ] Hold space and slide (trackpad): small, quiet ticks.
- [ ] Hold a letter with accents and slide across them: a soft tick per option.
- [ ] Open and close: emoji panel, clipboard, quick settings, language picker. Open/close sound
      like a pair and are quieter than typing.
- [ ] Toggle quick settings (incognito, one-handed, grid, autocorrect): on and off sound different.
- [ ] Swipe the top strip between suggestions / tools / numbers: a soft detent per page.
- [ ] Kalimba only: the same word always plays the same little tune.
- [ ] Keyboards packs only: a quiet release when you lift a tapped key.
- [ ] Switching packs in Settings, then typing right away: never silent.

## Modes

- [ ] Phone on silent, then vibrate: no sounds at all, vibration still follows settings.
- [ ] Key sounds off: typing vibration feels exactly like 6.1.0, whatever pack is chosen, and
      Settings says "Turn on key sounds to feel each sound's own vibration."
- [ ] Haptics off, sounds on: sounds only.

## Latency (pass/fail)

1. Start a screen recording with internal audio at 60 fps (Android's recorder: "Device audio").
2. Tap single keys slowly, about 10 times.
3. On a computer, step through frames: count from the frame the key first shows pressed to the
   first frame the audio waveform rises.
4. **Fail if the typical gap is more than 2 frames (~33 ms).** If it fails, the next step is a
   low-latency `AudioTrack` engine (a new plan); note the phone and the gap.

## Budget phone (your friend's)

- [ ] Note the phone model and Android version.
- [ ] Run "Per pack" for Kalimba and one Keyboards pack, plus the latency check.
- [ ] Haptics: do they feel crisp, or buzzy? Which events feel wrong?
- [ ] In a debug build, Settings → "Force haptic tier" on your own phone (Amplitude, then Basic)
      approximates this between sessions.
