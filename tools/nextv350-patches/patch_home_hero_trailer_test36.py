#!/usr/bin/env python3
"""Upgrade the existing test34 hero integration in-place; do not reinstall YouTube library.\n\nThe base APK is test34 and already carries android-youtube-player 12.1.2."""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer_test36.py DECODED_TEST34_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
if not tc.exists() or not wc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

# Test34 already registers the VOD model. Keep that existing integration.
if "TrailerSelectionRegistry;->register" not in tc.read_text(encoding="utf-8"):
    raise SystemExit("Base test34 is missing its VOD trailer registry integration")

src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
old_call = "invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
if old_call not in method:
    raise SystemExit("Expected the existing test34 YouTube overlay call; refusing to patch another base")
if ".locals 43" not in method:
    raise SystemExit("Unexpected test34 register layout")

# Preserve the original poster arguments and put Coil + YouTube AndroidView
# into the same Compose Box. Existing v39-v42 scratch locals remain untouched.
method = method.replace(".locals 43", ".locals 53", 1)
bridge = (
    "    move-object/from16 v43, p1\n"
    "    move-object/from16 v44, p2\n"
    "    move-object/from16 v45, v13\n"
    "    move-object/from16 v46, v14\n"
    "    move-object/from16 v47, v15\n"
    "    move-object/from16 v48, v16\n"
    "    move-object/from16 v49, v17\n"
    "    move-object/from16 v50, v18\n"
    "    move/from16 v51, v19\n"
    "    move/from16 v52, v20\n"
    "    invoke-static/range {v43 .. v52}, Lapp/nextv/trailer/TrailerCompose;->heroBox(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II)V"
)
method = method.replace(old_call, bridge, 1)
src = src[:start] + method + src[end:]
wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
if patched_method.count("TrailerCompose;->heroBox(") != 1:
    raise SystemExit("Expected exactly one Box overlay call")
if "TrailerCompose;->hero(" in patched_method:
    raise SystemExit("Legacy sibling overlay call must be removed")
if "Lx/k;->a(" in patched_method:
    raise SystemExit("Original Coil call must now be owned by the Box helper")
print("Upgraded test34 overlay call to heroBox; retained test34 library integration and original Coil poster.")
