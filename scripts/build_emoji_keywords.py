#!/usr/bin/env python3
"""Writes core/src/main/assets/emoji_keywords.tsv, the data behind emoji search (EmojiSearch.kt).

Inputs are Unicode's own files, downloaded by hand so a build never reaches the network:

    curl -sSfL -o annotations_en.xml https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/en.xml
    curl -sSfL -o derived_en.xml https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotationsDerived/en.xml
    curl -sSfL -o emoji-test.txt https://unicode.org/Public/emoji/latest/emoji-test.txt
    python3 -I scripts/build_emoji_keywords.py annotations_en.xml derived_en.xml emoji-test.txt

For a language pack (research 5.3), the same with that language's CLDR files and --out, then list
the file as `emojiKeywords` in the pack's manifest.json (the app searches it alongside English):

    python3 -I scripts/build_emoji_keywords.py annotations_de.xml derived_de.xml emoji-test.txt --out languages/de_DE/emoji_keywords.tsv

One line per emoji, in emoji-test.txt order (the order Unicode lists them, which is also the
order the panel's categories follow): `emoji<TAB>name<TAB>keyword|keyword|...`.

- Only fully-qualified emoji, in the form the panel inserts. CLDR keys drop U+FE0F, so lookups
  ignore it and the emoji-test.txt form is what is written.
- Skin-tone variants are left out: the panel applies the user's tone setting to whatever is
  inserted (EmojiSkinTone), so listing all five would only repeat each result.
- Capped at MAX_EMOJI_VERSION, the newest emoji the panel itself lists. Newer ones draw as
  empty boxes on most phones still in use.

The data is © Unicode, Inc., under the Unicode License v3 (https://www.unicode.org/license.txt),
which the header line of the output repeats.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MAX_EMOJI_VERSION = (16, 0)
SKIN_TONES = {chr(c) for c in range(0x1F3FB, 0x1F400)}
VS16 = "️"
OUT = Path(__file__).resolve().parent.parent / "core/src/main/assets/emoji_keywords.tsv"


def load_annotations(*paths):
    """cp (without FE0F) -> (name, [keywords]). The base file wins over the derived one."""
    names, keywords = {}, {}
    for path in reversed(paths):  # derived first, so the base file overwrites it
        for node in ET.parse(path).getroot().iter("annotation"):
            cp = node.get("cp", "").replace(VS16, "")
            text = (node.text or "").strip()
            if not cp or not text:
                continue
            if node.get("type") == "tts":
                names[cp] = text
            else:
                keywords[cp] = [k.strip() for k in text.split("|") if k.strip()]
    return {cp: (names[cp], keywords.get(cp, [])) for cp in names}


LINE = re.compile(r"^([0-9A-F ]+?)\s*;\s*fully-qualified\s*#\s*\S+\s+E(\d+)\.(\d+)\s")


def emoji_in_order(path):
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        m = LINE.match(line)
        if not m:
            continue
        if (int(m.group(2)), int(m.group(3))) > MAX_EMOJI_VERSION:
            continue
        emoji = "".join(chr(int(h, 16)) for h in m.group(1).split())
        if any(c in SKIN_TONES for c in emoji):
            continue
        yield emoji


def main(annotations, derived, emoji_test, out=OUT, min_rows=1800):
    table = load_annotations(annotations, derived)
    rows, missing = [], []
    for emoji in emoji_in_order(emoji_test):
        entry = table.get(emoji.replace(VS16, ""))
        if entry is None:
            missing.append(emoji)
            continue
        name, words = entry
        # Tabs and pipes are the format's separators; CLDR text never contains them, but a
        # silent corruption here would be invisible on the phone, so refuse instead.
        for field in [name, *words]:
            if "\t" in field or "|" in field or "\n" in field:
                sys.exit(f"separator inside CLDR text for {emoji!r}: {field!r}")
        keywords = [w for w in dict.fromkeys(words) if w != name]
        rows.append(f"{emoji}\t{name}\t{'|'.join(keywords)}")
    # Refuse a thin table: a wrong input file would otherwise ship an emoji search that finds
    # almost nothing, and nothing else would notice.
    if len(rows) < min_rows:
        sys.exit(f"only {len(rows)} emoji annotated; check the input files")
    if missing:
        print(f"no CLDR annotation, left out: {' '.join(missing)}", file=sys.stderr)
    header = "# Emoji names and keywords from Unicode CLDR. © Unicode, Inc. Unicode License v3: https://www.unicode.org/license.txt\n"
    out.write_text(header + "\n".join(rows) + "\n", encoding="utf-8")
    print(f"wrote {len(rows)} emoji to {out}")


if __name__ == "__main__":
    args = sys.argv[1:]
    out = OUT
    if "--out" in args:
        i = args.index("--out")
        if i + 1 >= len(args):
            sys.exit(__doc__)
        out = Path(args[i + 1])
        del args[i:i + 2]
    if len(args) != 3:
        sys.exit(__doc__)
    # Another language's CLDR covers fewer emoji than English's; still refuse a near-empty file.
    main(*args, out=out, min_rows=1800 if out == OUT else 1000)
