#!/usr/bin/env python3
"""Increase the existing NexTv scaffold clearlogo bounds without changing its layout slot."""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_clearlogo.py DECODED_APK_DIR")

root = Path(sys.argv[1])
target = root / "smali" / "wc" / "g.smali"
if not target.exists():
    raise SystemExit("ScaffoldBackground Smali file wc/g.smali was not found")

src = target.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")

method = src[start:end]
logo_call = "Lp110f5/u;->a("
call_at = method.find(logo_call)
if call_at < 0:
    raise SystemExit("Could not locate the existing clearlogo AsyncImage call")

# In ScaffoldBackground.kt, the clearlogo is constrained to 60% height and
# 40% width. Increase only those two bounds; Coil's Fit/content ratio remains
# unchanged, so the logo grows without stretching or changing its position.
bounds = [
    ("0x3f19999a", "0x3f59999a", "0.6f -> 0.85f"),
    ("0x3ecccccd", "0x3f266666", "0.4f -> 0.65f"),
]
prefix = method[:call_at]
for old, new, label in bounds:
    pattern = re.compile(r"(?m)^(\s*const(?:/high16)?\s+v\d+,\s*)" + re.escape(old) + r"(\s*(?:#.*)?)$")
    matches = list(pattern.finditer(prefix))
    if not matches:
        raise SystemExit("Could not find clearlogo sizing constant " + old)
    match = matches[-1]
    prefix = prefix[:match.start()] + match.group(1) + new + match.group(2) + prefix[match.end():]
    print("Expanded clearlogo bound: " + label)

method = prefix + method[call_at:]
src = src[:start] + method + src[end:]
target.write_text(src, encoding="utf-8")

verify = target.read_text(encoding="utf-8")
verify_method = verify[verify.find(sig):verify.find(".end method", verify.find(sig))]
verify_call = verify_method.find(logo_call)
for old, new, _ in bounds:
    if new not in verify_method[:verify_call]:
        raise SystemExit("Clearlogo bound verification failed for " + new)

print("Clearlogo size bounds updated; original Compose slot and aspect ratio preserved.")
