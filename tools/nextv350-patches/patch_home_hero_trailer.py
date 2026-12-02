#!/usr/bin/env python3
"""Replace the real NexTv 3.5.0 scaffold backdrop with the inline trailer layer."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
if not tc.exists() or not wc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

# Register the focused VOD model's trailer under the same Identifier used by
# the ScaffoldBackground model. This join is performed after the async model
# builder resumes, where v6 is the Identifier and p1 is the focused md/f.
src = tc.read_text(encoding="utf-8")
sig = ".method public final d(Lmd/f;Lxf/e;)Ljava/lang/Object;"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate focused VOD background builder tc.j.d")
method = src[start:end]
register_call = "Lapp/nextv/trailer/TrailerSelectionRegistry;->register"
if register_call not in method:
    anchor = "    :goto_1\n    move-object v9, p2"
    if anchor not in method:
        raise SystemExit("Could not locate post-suspension VOD model/Identifier join point")
    replacement = (
        "    :goto_1\n"
        "    invoke-static {v6, p1}, Lapp/nextv/trailer/TrailerSelectionRegistry;->register(Ljava/lang/Object;Ljava/lang/Object;)V\n"
        "    move-object v9, p2"
    )
    method = method.replace(anchor, replacement, 1)
    src = src[:start] + method + src[end:]
    tc.write_text(src, encoding="utf-8")

# Replace the original Coil backdrop node in-place with one native view that
# paints the same backdrop image and the trailer in the exact same Compose slot.
# This keeps the original layout's measured height and leaves clearlogo siblings
# untouched; no second Compose child is appended.
src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
hero_call = "Lapp/nextv/trailer/TrailerCompose;->hero"
if hero_call not in method:
    if ".locals 39" not in method:
        raise SystemExit("Unexpected ScaffoldBackground local-register layout")
    method = method.replace(".locals 39", ".locals 43", 1)
    import re
    pattern = r"(?m)^    invoke-static/range \{v13 \.\. v32\}, Lf5/u;->a\(.*?\)V"
    match = re.search(pattern, method, re.DOTALL)
    if not match:
        raise SystemExit("Could not locate complete original Coil backdrop instruction")
    hero = (
        "    move-object/from16 v39, p1\n"
        "    move-object/from16 v40, p2\n"
        "    move-object/from16 v41, v15\n"
        "    move-object/from16 v42, v5\n"
        "    invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    # Keep Coil's original still-image backdrop. Insert the transparent
    # video layer immediately after it; NexTv's clearlogo and synopsis are
    # composed later and therefore remain above the right-side video layer.
    method = method[:match.end()] + "\n" + hero + method[match.end():]
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
if patched_method.count(hero_call) != 1:
    raise SystemExit("Expected exactly one in-place hero backdrop node")
if "Lf5/u;->a(" not in patched_method:
    raise SystemExit("Original Coil backdrop must remain in the Compose layer")
if patched_method.find(hero_call) < patched_method.find("Lf5/u;->a("):
    raise SystemExit("Transparent video layer must be inserted after the original backdrop")
if "Lx/k;->a(" in patched_method and patched_method.find(hero_call) > patched_method.find("Lx/k;->a("):
    raise SystemExit("Hero video layer must remain before clearlogo/metadata composition")

print("Kept original Coil backdrop; inserted transparent right-side trailer layer before clearlogo/metadata.")
