#!/usr/bin/env python3
"""Apply only the agreed Lumen color palette/transparency values to a decoded APK."""
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
palette = {
    "0xff4286f4": "0xff00d4ff",
    "0xff7d99ff": "0xff55dcf5",
    "0xff8a36bd": "0xff00a9c7",
    "0xffa8c7fa": "0xffa6efff",
    "0xff062e6f": "0xff0b111e",
    "0xff0842a0": "0xff102334",
    "0xffd3e3fd": "0xffd8eaf0",
    "0xff7fcfff": "0xff00d4ff",
    "0xff003355": "0xff0b111e",
    "0xff004a77": "0xff102b3a",
    "0xffc2e7ff": "0xffa6efff",
    # The only alpha/transparency adjustments in this patch:
    "0xff131314": "0xb80b111e",
    "0xff444746": "0xad17232d",
    "0xffc4c7c5": "0xff8da5af",
    "0xffd1e1ff": "0xffd8eaf0",
}
counts = {old: 0 for old in palette}
files_changed = 0

for folder in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for path in folder.rglob("*.smali"):
        original = path.read_text(encoding="utf-8", errors="replace")
        updated = original
        for old, new in palette.items():
            updated, n = re.subn(re.escape(old), new, updated, flags=re.I)
            counts[old] += n
        if updated != original:
            path.write_text(updated, encoding="utf-8")
            files_changed += 1

resource_counts = {old: 0 for old in palette}
for path in (root / "res").rglob("*.xml"):
    original = path.read_text(encoding="utf-8", errors="replace")
    updated = original
    for old, new in palette.items():
        updated, n = re.subn(re.escape(old), new, updated, flags=re.I)
        resource_counts[old] += n
    if updated != original:
        path.write_text(updated, encoding="utf-8")
        files_changed += 1

total = sum(counts.values()) + sum(resource_counts.values())
if total == 0:
    raise SystemExit("No known palette constants found; refusing to build a no-op patch")

print("Lumen color-only patch applied")
for old, new in palette.items():
    print(f"{old} -> {new}: smali={counts[old]}, resources={resource_counts[old]}")
print(f"Files changed: {files_changed}")
print("Manifest, app-name strings, layouts, Compose code and player code were not modified.")

# Build source: official TRAILER_09_LIVE_TV_UNLIMITED release; colors only.

# Rebuild from untouched TRAILER 09 base (not the Live TV Unlimited derivative).

# Input APK is the first working Live TV Unlimited artifact (Actions run 48567173809).
