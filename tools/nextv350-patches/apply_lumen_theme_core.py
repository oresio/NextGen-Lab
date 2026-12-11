#!/usr/bin/env python3
"""Apply the Lumen dark/cyan Material palette to the original NexTV 3.5.0 APK.
Only the app-owned Compose Material color scheme is changed. Text, status colors,
navigation logic, IPTV, auth, payments, player and trailer code remain untouched.
"""
from pathlib import Path
import sys

root = Path(sys.argv[1])
theme = root / "smali" / "gc" / "b.smali"
if not theme.is_file():
    raise SystemExit(f"Expected Compose theme source not found: {theme}")

text = theme.read_text(encoding="utf-8", errors="replace")
# Exact constants in TvTheme's Material color scheme, not global substitutions.
replacements = {
    "0xffa6efffL": "0xff00f0ffL",  # primary / focused accent
    "0xff0b111eL": "0xff060d18L",  # main dark background
    "0xff102334L": "0xcc0d1b2aL",  # glass surface
    "0xffd8eaf0L": "0xfff0f5f7L",  # readable on-primary text
    "0xff00d4ffL": "0xff00f0ffL",  # active / focus cyan
    "0xff102b3aL": "0xe60d1b2aL",  # elevated glass surface
    "0xffe3e3e3L": "0x4d00f0ffL",  # subtle cyan outline
    "0xad17232dL": "0x4d00f0ffL",  # outline variant
}
for old, new in replacements.items():
    count = text.count(old)
    if count < 1:
        raise SystemExit(f"Refusing patch: expected {old} in TvTheme, found {count}")
    text = text.replace(old, new)
theme.write_text(text, encoding="utf-8")
print("Applied Lumen palette to TvTheme:")
for old, new in replacements.items():
    print(f"  {old} -> {new}")
print("Preserved white/cool-grey text roles, green/red status roles, and app logic.")

# Rebuild from the original NexTV 3.5.0 package; visual palette only.
