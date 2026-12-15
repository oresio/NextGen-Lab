#!/usr/bin/env python3
"""Use the existing providerName/cleanName fallback for NexTV card titles."""

from pathlib import Path
import sys

root = Path(sys.argv[1])
patches = [
    (
        "smali/Ma/g.smali",
        "invoke-virtual {v6}, LXc/w;->e()Ljava/lang/String;",
        "invoke-static {v6}, LQd/w;->a(LXc/w;)Ljava/lang/String;",
        2,
    ),
    (
        "smali_classes4/Da/f.smali",
        "invoke-virtual {p0}, LXc/w;->e()Ljava/lang/String;",
        "invoke-static {p0}, LQd/w;->a(LXc/w;)Ljava/lang/String;",
        1,
    ),
    (
        "smali_classes4/Ob/g$g.smali",
        "invoke-virtual {v1}, LXc/w;->e()Ljava/lang/String;",
        "invoke-static {v1}, LQd/w;->a(LXc/w;)Ljava/lang/String;",
        1,
    ),
]

helper = root / "smali_classes4/Qd/w.smali"
if not helper.is_file() or "a(LXc/w;)Ljava/lang/String;" not in helper.read_text(errors="ignore"):
    raise SystemExit("Required existing fallback helper Qd/w.a(LXc/w;) is missing")

total = 0
for rel, old, new, expected in patches:
    path = root / rel
    if not path.is_file():
        raise SystemExit(f"Target class not found: {rel}")
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count != expected:
        raise SystemExit(f"{rel}: expected {expected} exact title getter(s), found {count}; refusing patch")
    text = text.replace(old, new)
    if old in text:
        raise SystemExit(f"{rel}: original title getter remains after patch")
    path.write_text(text, encoding="utf-8")
    total += count
    print(f"{rel}: changed {count} title getter(s) to cleanName-first fallback")

if total != 4:
    raise SystemExit(f"Unexpected total patch count: {total}")
print(f"OK: {total} display title callsites now use the shared fallback")
