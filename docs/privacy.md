# omakey privacy policy

_Last updated: 2027-01-02_

omakey is a keyboard, so it sees what you type. This page says what it does with that.

## What stays on your phone

Everything you type, the words omakey learns from you, your clipboard history and your settings
are stored only on your device. omakey does not send them to the developer, to any server, or to
any third party. There are no analytics, no advertising, no crash-reporting and no tracking
libraries in the app.

- **Learned words** are kept in a local database. You can review and delete them in
  Settings → Privacy → Learned words.
- **Word pairs.** To guess your next word, omakey remembers which word you type after which, two words at
  a time and never whole sentences. "Delete all" on the same screen removes them too. They are not part
  of backups.
- **Typing slips** is a list you can turn on in Settings → Privacy → Typing statistics. It is off by
  default. It keeps words autocorrect got wrong and what they were changed to, not the text around
  them. It is not part of backups, and leaves your phone only if you tap "Share list".
- **Clipboard history** is optional. Clips an app marks as sensitive (passwords, mostly) are never
  saved. Nothing is saved while incognito mode is on or a password field is focused. You can clear
  the history or switch it off in Settings → Clipboard.
- **Incognito mode** stops omakey learning from what you type. Password fields are always treated this way.

## What uses the network

**Language packs.** Languages other than English are separate downloads. Nothing is
fetched until you tap "Get more languages" in Settings → Languages and choose one, or tap "Update" on
one you have. omakey knows that a pack has an update from a list inside the app, not by asking. The download
comes from omakey's public GitHub releases over HTTPS. Packs contain only data (a keyboard layout,
word lists, a language model), never code, and are verified against a signed list before they are
installed. The request does not include anything you typed or any other data about you. As with any
web request, GitHub can see your IP address.

**Update checks.** The sideloaded build from GitHub Releases can check GitHub for a newer app version.
The Google Play build does not. Instead, about once a day while you use the keyboard and when you open
Settings → About, it asks the Play Store app on your phone whether an update is ready, using Google's
In-App Updates library. The Play Store handles that request under Google's own terms, and Google says
it uses device metadata, the app version and the list of installed app modules to answer it. It never
includes anything you type, and omakey's developer receives nothing.

## Permissions

- **Internet**: only for what is listed above.
- **Vibrate**: key-press haptic feedback.
- **Notifications** (sideloaded build only): the optional "update available" notice.

## Children

omakey is not directed at children and collects no personal information from anyone.

## Changes and contact

If this policy changes, the date above changes with it. Questions: omakey@iambishistha.com.
