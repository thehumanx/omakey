# Stickers from your own images: feasibility (research 5.5)

**Verdict: feasible, size M, no new permissions, no network.** Most of the plumbing already ships
with clipboard images. Recommended as its own piece of work after the QoL batch, not part of it.

## What exists today

- **Sending images.** `TextEditor.commitContent` hands a `content://` URI to the field through
  `InputConnectionCompat.commitContent`, with a one-time read grant. Clipboard images already use
  it (`OmakeyInputMethodService.insertImage`).
- **Serving files.** A non-exported `FileProvider` (`${applicationId}.clipimages`) serves files
  under `filesDir/clipboard_images` only, and `clipImageUri` refuses any path outside it.
- **Field support check.** `TextEditor.acceptsContent` reads the field's MIME types
  (`EditorInfoCompat.getContentMimeTypes`), so a sticker can be greyed out where the app won't
  take one.
- **Panel shell.** Extensions get `insertImage(path)` through `ExtensionHost`. A "Stickers" panel
  is an extension like the clipboard one.

## What a sticker pack needs

| Piece | Work | Notes |
|---|---|---|
| Storage | `filesDir/stickers/` plus a second `<files-path>` in `clip_image_paths.xml` | The existing provider can serve two folders. Keep `clipImageUri`'s check per folder. |
| Adding images | Settings → Stickers → "Add from photos" through the **Photo Picker** (`PickVisualMedia`) | Needs no storage permission on any supported Android (the AndroidX picker falls back below API 33). This keeps the Play manifest at `VIBRATE` + `INTERNET` (invariant 10). |
| Pin from clipboard | "Save as sticker" on a clipboard image | Copy the file; the clipboard's expiry must not delete a sticker. |
| Resize | Scale down to 512 px on the longest side, keep PNG/WebP with alpha | Messaging apps (WhatsApp, Telegram) expect about 512 px. Smaller files send faster. |
| Index | A small table or a JSON list: id, file, order, added | A Room table means v9→v10 with a migration and schema (invariant 3). A JSON prefs list avoids that, and stickers are files anyway. **Recommend the JSON list.** |
| Panel | A grid of thumbnails, tap to send, hold to delete or reorder | Show "This app doesn't take images" when `acceptsContent` is false, the way clipboard images do. |
| Backup | Add a `STICKERS` `BackupPart` and copy the files into the archive | Backup already carries clipboard image files the same way. |

## Risks and limits

- **Apps that don't accept images.** Many fields (SMS, plain text) don't list image MIME types.
  Falling back to "copy to clipboard" is all an IME can do.
- **Animated stickers.** GIF and animated WebP send fine as files. Making them is out of scope.
- **Subject cut-out (iOS Live Stickers).** Needs ML Kit subject segmentation, a Google Play
  services dependency the sideload build can't count on. Out of scope.
- **Privacy.** Images stay in app-private storage. They leave the phone only when the user sends
  one or exports a backup. "What leaves your phone" needs one line.

## Suggested order

1. Storage, provider path, and a JSON index, with a unit test for the path guard and the index.
2. Settings: add through the Photo Picker, resize, delete. Mock first (AGENTS.md: visual work).
3. The Stickers panel extension.
4. Backup part and the "What leaves your phone" line.
