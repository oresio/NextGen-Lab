#!/usr/bin/env python3
"""Keep NexTv's original backdrop and add a transparent inline trailer overlay."""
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

# Replace the original Coil composable node with a helper that emits a real
# Compose Box. The Box uses the exact original image Modifier; original Coil
# and transparent AndroidView are sibling matchParentSize children.
src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
# Remove a legacy sibling SurfaceView hook from earlier test APKs. The real Box
# below now owns the poster and video as matchParentSize siblings.
import re
method, removed_legacy = re.subn(
    r"(?m)^\\s*invoke-static(?:/range)? \\{[^}]+\\}, Lapp/nextv/trailer/TrailerCompose;->hero\\(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;\\)V\\s*$",
    "",
    method,
)
helper_call = "Lapp/nextv/trailer/TrailerCompose;->heroBox"
if helper_call not in method:
    if ".locals 39" not in method:
        raise SystemExit("Unexpected ScaffoldBackground local-register layout")
    method = method.replace(".locals 39", ".locals 49", 1)
    import re
    pattern = r"(?m)^    invoke-static/range \{v13 \.\. v20\}, Lx/k;->a\(Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II\)V"
    match = re.search(pattern, method)
    if not match:
        raise SystemExit("Could not locate the original Coil landscape image call")
    bridge = (
        "    move-object/from16 v39, p1\n"
        "    move-object/from16 v40, p2\n"
        "    move-object/from16 v41, v13\n"
        "    move-object/from16 v42, v14\n"
        "    move-object/from16 v43, v15\n"
        "    move-object/from16 v44, v16\n"
        "    move-object/from16 v45, v17\n"
        "    move-object/from16 v46, v18\n"
        "    move/from16 v47, v19\n"
        "    move/from16 v48, v20\n"
        "    invoke-static/range {v39 .. v48}, Lapp/nextv/trailer/TrailerCompose;->heroBox(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II)V"
    )
    method = method[:match.start()] + bridge + method[match.end():]
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
if patched_method.count(helper_call) != 1:
    raise SystemExit("Expected exactly one real Compose Box hero call")
if "Lx/k;->a(" in patched_method:
    raise SystemExit("Original Coil call must be owned by TrailerCompose inside the Box content lambda")
if "TrailerCompose;->hero(" in patched_method:
    raise SystemExit("Legacy sibling overlay call must not remain in ScaffoldBackground")
print("Replaced Coil node with a real Compose Box; original Coil and AndroidView are layered Box children.")
