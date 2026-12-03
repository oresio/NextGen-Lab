#!/usr/bin/env python3
"""Inject a library-backed YouTubePlayerView beside the original Coil hero image."""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer_test31.py DECODED_APK_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
if not tc.exists() or not wc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

# Keep the selected VOD model associated with the same identifier as the
# original ScaffoldBackground, using the proven post-suspension join point.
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
    method = method.replace(
        anchor,
        "    :goto_1\n"
        "    invoke-static {v6, p1}, Lapp/nextv/trailer/TrailerSelectionRegistry;->register(Ljava/lang/Object;Ljava/lang/Object;)V\n"
        "    move-object v9, p2",
        1,
    )
    src = src[:start] + method + src[end:]
    tc.write_text(src, encoding="utf-8")

# Preserve the original Coil composable exactly. Add the player as a sibling
# AndroidView immediately after it, using the same poster-slot Modifier.
src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
coil_call = "invoke-static/range {v13 .. v20}, Lx/k;->a(Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II)V"
hero_call = "TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
if hero_call not in method:
    if coil_call not in method:
        raise SystemExit("Could not locate original Coil landscape image call")
    if ".locals 39" not in method:
        raise SystemExit("Unexpected ScaffoldBackground local-register layout")
    # Grow the local frame by four registers. Convert any explicit v39-v44
    # references to parameter aliases first, preserving their meaning after
    # the parameter window moves from v39-v44 to v43-v48.
    for index in range(6):
        method = re.sub(r"\\bv" + str(39 + index) + r"\\b", "p" + str(index), method)
    method = method.replace(".locals 39", ".locals 43", 1)
    bridge = (
        "    move-object/from16 v39, p1\n"
        "    move-object/from16 v40, p2\n"
        "    move-object/from16 v41, v14\n"
        "    move-object/from16 v42, v18\n"
        "    invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    method = method.replace(coil_call, coil_call + "\n" + bridge, 1)
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
if patched_method.count(hero_call) != 1:
    raise SystemExit("Expected exactly one library-backed hero AndroidView call")
if coil_call not in patched_method:
    raise SystemExit("Original Coil poster call must remain unchanged")
if "TrailerCompose;->heroBox(" in patched_method:
    raise SystemExit("The experimental Compose Box path must not be used in test31")
if "TrailerCompose;->backdrop(" in patched_method:
    raise SystemExit("Trailer playback must not be injected into VOD details")
print("Kept original Coil poster; added YouTubePlayerView AndroidView sibling using the same image-slot modifier.")
