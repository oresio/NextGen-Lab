#!/usr/bin/env python3
"""Apply the Lumen dark/cyan Compose Material palette to the NexTV 3.5.0 APK.

Only verified app-owned theme constants in smali/gc/b.smali are replaced.
The script fails closed if any expected source color is absent or duplicated.
"""
from pathlib import Path
import sys

root = Path(sys.argv[1])
theme = root / "smali" / "gc" / "b.smali"
if not theme.is_file():
    raise SystemExit(f"Expected Compose theme source not found: {theme}")

text = theme.read_text(encoding="utf-8", errors="replace")

# Values verified in the decoded LIVE_TV_LIMIT_REMOVED_TEST base.
# These are the app's Compose Material scheme constants, not global colors.
replacements = {
    "0xff102334L": "0xff060d18L",  # base background
    "0xff102b3aL": "0xcc0d1b2aL",  # glass surface
    "0xff6dd58cL": "0xff00f0ffL",  # primary / focus cyan
    "0xff0a3818L": "0xff060d18L",  # dark content on active surface
    "0xff0f5223L": "0xff0077b6L",  # active container / gradient start
    "0xffc4eed0L": "0xfff0f5f7L",  # readable text on active container
    "0xffe3e3e3L": "0x4d00f0ffL",  # subtle cyan outline
}
for old, new in replacements.items():
    count = text.count(old)
    if count != 1:
        raise SystemExit(
            f"Refusing patch: expected exactly one {old} in TvTheme, found {count}"
        )
    text = text.replace(old, new)

theme.write_text(text, encoding="utf-8")
print("Applied Lumen Compose palette:")
for old, new in replacements.items():
    print(f"  {old} -> {new}")
print("Unchanged: secondary/status colors, text outside theme, player, trailers, IPTV, auth and payments.")
