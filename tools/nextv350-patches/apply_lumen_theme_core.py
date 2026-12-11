#!/usr/bin/env python3
"""Inspect and patch the actual NexTV stable-base Compose theme."""
from pathlib import Path
import re, sys

root = Path(sys.argv[1])
theme = root / "smali" / "gc" / "b.smali"
if not theme.is_file():
    raise SystemExit(f"Expected Compose theme source not found: {theme}")

text = theme.read_text(encoding="utf-8", errors="replace")
# Emit the actual constants from the exact APK being built; do not infer them
# from the obsolete COLORS_ONLY package or another build.
print("ACTUAL BASE TvTheme constants:")
for line_no, line in enumerate(text.splitlines(), 1):
    if "const-wide" in line or "const/4" in line:
        if re.search(r"0x[0-9a-fA-F]{6,16}", line):
            print(f"{line_no}: {line.strip()}")

# Fail closed until the mapping below matches this exact build's theme.
replacements = {
    # Actual Material palette constants from the verified TRAILER_09 base.
    # Blue and green accent roles are remapped; neutral and error roles stay intact.
    "0xffa8c7faL": "0xff00f0ffL",
    "0xff062e6fL": "0xff060d18L",
    "0xff0842a0L": "0xff0077b6L",
    "0xffd3e3fdL": "0xfff0f5f7L",
    "0xff7fcfffL": "0xff00b4d8L",
    "0xff003355L": "0xff060d18L",
    "0xff004a77L": "0xff0077b6L",
    "0xffc2e7ffL": "0xfff0f5f7L",
    "0xff6dd58cL": "0xff00f0ffL",
    "0xff0a3818L": "0xff060d18L",
    "0xff0f5223L": "0xff0077b6L",
    "0xffc4eed0L": "0xfff0f5f7L",
}
for old, new in replacements.items():
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"Refusing patch: expected exactly one {old} in actual TvTheme, found {count}")
    text = text.replace(old, new)

theme.write_text(text, encoding="utf-8")
print("Applied Lumen Compose palette.")
