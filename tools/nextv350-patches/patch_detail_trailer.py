#!/usr/bin/env python3
"""Keep the original details poster and layer the inline trailer above it."""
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
        "expected the two existing Coil image calls in LoadedContent; "
        f"found {method.count(coil_call)}"
    )
bridge_call = "TrailerCompose;->backdrop(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;)V"
if bridge_call in method:
    raise SystemExit("details trailer bridge already present; refusing duplicate patch")

locals_line = "    .locals 27"
if method.count(locals_line) != 1:
    raise SystemExit("unexpected LoadedContent local-register layout")

# Keep the original Coil poster call unchanged. Add the same transparent
# AndroidView sibling used by the Home hero immediately after that call,
# reusing the exact image Modifier (v7) and Composer (v16). All later detail
# composables remain later in draw order and therefore stay above the trailer.
method = method.replace(locals_line, "    .locals 31", 1)
bridge = """    move-object/from16 v27, p1
    move-object/from16 v28, v5
    move-object/from16 v29, v7
    move-object/from16 v30, v16
    invoke-static/range {v27 .. v30}, Lapp/nextv/trailer/TrailerCompose;->backdrop(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;)V"""
method = method.replace(coil_call, coil_call + "\\n" + bridge, 1)

if method.count(coil_call) != 2:
    raise SystemExit("original Coil calls were not preserved")
if method.count(bridge_call) != 1:
    raise SystemExit("expected exactly one details trailer bridge")
if method.index(bridge_call) < method.index(coil_call):
    raise SystemExit("trailer bridge must follow the original poster draw")
text = text[:method_start] + method + text[method_end:]
target.write_text(text, encoding="utf-8")
print("PASS: original Coil poster retained; trailer overlay shares its Modifier; later detail UI remains above.")
