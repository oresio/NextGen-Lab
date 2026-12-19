#!/usr/bin/env python3
"""Replace the details backdrop with one image+video AndroidView; keep the foreground poster."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_detail_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
candidates = list(root.glob("smali*/Kb/k.smali"))
if len(candidates) != 1:
    raise SystemExit(
        "expected exactly one Kb/k.smali details composable across smali roots; "
        f"found {len(candidates)}: {candidates}"
    )
target = candidates[0]
text = target.read_text(encoding="utf-8")
method_start = text.find(".method public static final k(")
if method_start < 0:
    raise SystemExit("LoadedContent composable method Kb.k not found")
method_end = text.find(".end method", method_start)
if method_end < 0:
    raise SystemExit("LoadedContent composable method end not found")
method = text[method_start:method_end]

coil_call = "    invoke-static/range {v5 .. v19}, Lf5/t;->a(Ljava/lang/Object;Ljava/lang/String;Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function1;Lu0/e;LR0/h;FLB0/u0;IZLh0/l;III)V"
if method.count(coil_call) != 2:
    raise SystemExit(
        "expected the backdrop and poster Coil calls in LoadedContent; "
        f"found {method.count(coil_call)}"
    )
bridge_call = "TrailerCompose;->backdrop(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;)V"
if bridge_call in method:
    raise SystemExit("details backdrop patch already present; refusing duplicate patch")

# Kb.k is a vertical details composition. A sibling overlay after Coil would
# become a separate layout item, not a true backdrop layer. Replace only the
# first (landscape backdrop) Coil node with one AndroidView that paints the
# same image and the trailer SurfaceView internally. Preserve the second Coil
# call (the foreground poster) and all later detail UI unchanged.
locals_line = "    .locals 27"
if method.count(locals_line) != 1:
    raise SystemExit("unexpected LoadedContent local-register layout")
method = method.replace(locals_line, "    .locals 31", 1)
replacement = """    move-object/from16 v27, p1
    move-object/from16 v28, v5
    move-object/from16 v29, v7
    move-object/from16 v30, v16
    invoke-static/range {v27 .. v30}, Lapp/nextv/trailer/TrailerCompose;->backdrop(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;)V"""
method = method.replace(coil_call, replacement, 1)

if method.count(coil_call) != 1:
    raise SystemExit("the original foreground poster Coil call must remain exactly once")
if method.count(bridge_call) != 1:
    raise SystemExit("expected exactly one details backdrop bridge")
if method.index(bridge_call) > method.index(coil_call):
    raise SystemExit("details backdrop bridge must occupy the first image slot")
text = text[:method_start] + method + text[method_end:]
target.write_text(text, encoding="utf-8")
print("PASS: backdrop node replaced by a single image+video view; foreground poster Coil call preserved.")
