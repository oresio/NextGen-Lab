#!/usr/bin/env python3
"""Narrow Lumen theme correction: Material color-scheme outlines only."""
from pathlib import Path
import sys

root = Path(sys.argv[1])
theme = root / "smali" / "gc" / "b.smali"
if not theme.is_file():
    raise SystemExit(f"Expected Compose theme source not found: {theme}")

text = theme.read_text(encoding="utf-8", errors="replace")
replacements = {
    # Material color-scheme outline: remove the white/neutral border.
    "0xffe3e3e3L": "0xff00a9c7L",
    # Material color-scheme outlineVariant: restrained translucent cyan glass edge.
    "0xad17232dL": "0xad123b4aL",
    # Secondary/on-surface variant text: cool cyan-grey instead of neutral grey.
    "0xff8da5afL": "0xffa6c8d2L",
}
for old, new in replacements.items():
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"Refusing patch: expected exactly one {old} in TvTheme, found {count}")
    text = text.replace(old, new, 1)
theme.write_text(text, encoding="utf-8")
print("Updated only TvTheme Material color scheme:")
for old, new in replacements.items():
    print(f"  {old} -> {new}")
print("No player, trailer, navigation, settings logic, network, payment, or data classes changed.")
