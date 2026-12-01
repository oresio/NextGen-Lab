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
        "    invoke-interface {p1}, Lmd/f;->Q()Lmd/k;\n"
        "    move-result-object v11\n"
        "    invoke-static {v6, v11}, Lapp/nextv/trailer/TrailerSelectionRegistry;->register(Ljava/lang/Object;Ljava/lang/Object;)V\n"
        "    move-object v9, p2"
    )
    method = method.replace(anchor, replacement, 1)
    src = src[:start] + method + src[end:]
    tc.write_text(src, encoding="utf-8")

# Replace the original Coil backdrop call itself. The call-site audit proved
# that v15 is the exact 75%-height backdrop Modifier and v5 is the active
# Composer at this point. The previous patch incorrectly appended AndroidView
# after the title/metadata and passed a gradient modifier instead.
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
    # The original Coil invoke is a single long Smali instruction. Replace the
    # whole instruction through its return descriptor; replacing only its first
    # line leaves the old method descriptor appended to our new call.
    import re
    pattern = r"(?m)^    invoke-static/range \\{v13 \.\\. v32\\}, Lf5/u;->a\\(.*?\\)V"
    match = re.search(pattern, method, re.DOTALL)
    if not match:
        raise SystemExit("Could not locate complete original Coil backdrop instruction")
    replacement = (
        "    move-object/from16 v39, p1\\n"
        "    move-object/from16 v40, p2\\n"
        "    move-object/from16 v41, v15\\n"
        "    move-object/from16 v42, v5\\n"
        "    invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    method = method[:match.start()] + replacement + method[match.end():]
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

# Fail closed if the old late overlay injection is accidentally reintroduced.
patched = wc.read_text(encoding="utf-8")
patched_method = patched[patched.find(sig):patched.find(".end method", patched.find(sig))]
if patched_method.count(hero_call) != 1:
    raise SystemExit("Expected exactly one hero call in ScaffoldBackground")
if "Lf5/u;->a(" in patched_method:
    raise SystemExit("Original Coil backdrop was not replaced")
if "Lx/k;->a(" in patched_method and patched_method.find(hero_call) > patched_method.find("Lx/k;->a("):
    raise SystemExit("Hero call appears after the final overlay instead of at the backdrop layer")

print("Replaced the original Coil backdrop with TrailerCompose.hero using the exact backdrop Modifier.")
