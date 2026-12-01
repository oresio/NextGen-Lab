#!/usr/bin/env python3
"""Keep the original backdrop and add a non-visual trailer-model probe."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_detail_trailer_probe.py DECODED_APK_DIR")

root = Path(sys.argv[1])
target = root / "smali" / "Kb" / "k.smali"
if not target.exists():
    raise SystemExit(f"VOD details composable not found: {target}")

src = target.read_text(encoding="utf-8")
start = src.find(".method public static final k(")
if start < 0:
    raise SystemExit("LoadedContent composable method not found")
end = src.find(".end method", start)
if end < 0:
    raise SystemExit("LoadedContent method end not found")
method = src[start:end]

coil_call = "    invoke-static/range {v5 .. v19}, Lf5/t;->a(Ljava/lang/Object;Ljava/lang/String;Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function1;Lu0/e;LR0/h;FLB0/u0;IZLh0/l;III)V"
if method.count(coil_call) != 2:
    raise SystemExit(f"Expected two Coil calls, found {method.count(coil_call)}")
if "TrailerBridgeProbe;->probe" in method:
    raise SystemExit("Probe already applied")

locals_line = "    .locals 27"
if method.count(locals_line) != 1:
    raise SystemExit("Unexpected LoadedContent register layout")
method = method.replace(locals_line, "    .locals 31", 1)

probe_call = """    move-object/from16 v27, p1
    move-object/from16 v28, v5
    move-object/from16 v29, v7
    move-object/from16 v30, v16
    invoke-static/range {v27 .. v30}, Lapp/nextv/trailer/TrailerBridgeProbe;->probe(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"""
method = method.replace(coil_call, coil_call + "\n\n" + probe_call, 1)
src = src[:start] + method + src[end:]
target.write_text(src, encoding="utf-8")
print("Kept the original backdrop and inserted a non-visual model probe.")
