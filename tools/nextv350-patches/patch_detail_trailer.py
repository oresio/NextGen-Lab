#!/usr/bin/env python3
"""Replace the VOD backdrop image node with a single image+video overlay view."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_detail_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
target = root / "smali" / "Kb" / "k.smali"
if not target.exists():
    raise SystemExit(f"VOD details composable not found: {target}")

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
        "expected the two existing backdrop image calls in LoadedContent; "
        f"found {method.count(coil_call)}"
    )
if "TrailerCompose;->backdrop" in method or "TrailerInline" in method:
    raise SystemExit("trailer backdrop patch already present; refusing duplicate patch")

locals_line = "    .locals 27"
if method.count(locals_line) != 1:
    raise SystemExit("unexpected LoadedContent local-register layout")
method = method.replace(locals_line, "    .locals 31", 1)

# The first Coil image call is the actual backdrop image. Replace that exact
# layout node with AndroidView, keeping its original Compose modifier and thus
# its measured position/size. The Android view itself contains both layers.
overlay_call = """    move-object/from16 v27, p1
    move-object/from16 v28, v5
    move-object/from16 v29, v7
    move-object/from16 v30, v16
    invoke-static/range {v27 .. v30}, Lapp/nextv/trailer/TrailerCompose;->backdrop(Ljava/lang/Object;Ljava/lang/Object;Landroidx/compose/ui/e;Lh0/l;)V"""
method = method.replace(coil_call, overlay_call, 1)
text = text[:method_start] + method + text[method_end:]
target.write_text(text, encoding="utf-8")
print("Replaced the original backdrop image node with a layered image+trailer AndroidView.")
