#!/usr/bin/env python3
"""Inject the invisible trailer AndroidView into NexTv 3.5.0 VodDetailsScreen."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_detail_trailer.py DECODED_APK_DIR")
root = Path(sys.argv[1])
target = root / "smali" / "Kb" / "k.smali"
if not target.exists():
    raise SystemExit(f"detail composable not found: {target}")
text = target.read_text(encoding="utf-8")
marker = "    invoke-static/range {v5 .. v19}, Lf5/t;->a("
if text.count(marker) != 2:
    raise SystemExit(f"expected exactly 2 Coil image calls in Kb/k, found {text.count(marker)}")
if "Lapp/nextv/trailer/TrailerCompose;->videoId" in text:
    raise SystemExit("trailer patch already present; refusing duplicate injection")
end = "    invoke-static/range {v5 .. v19}, Lf5/t;->a(Ljava/lang/Object;Ljava/lang/String;Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function1;Lu0/e;LR0/h;FLB0/u0;IZLh0/l;III)V"
if text.count(end) != 2:
    raise SystemExit("unexpected Coil call signature; refusing patch")
inject = end + """
    
    # Inline trailer AndroidView: v7 is the same full-backdrop modifier and v15 is this composition.
    invoke-static {v0}, Lapp/nextv/trailer/TrailerCompose;->videoId(Ljava/lang/Object;)Ljava/lang/String;
    move-result-object v10

    invoke-static {v10}, Lapp/nextv/trailer/TrailerCompose;->factory(Ljava/lang/String;)Ljava/lang/Object;
    move-result-object v8
    check-cast v8, Lkotlin/jvm/functions/Function1;

    invoke-static {v10}, Lapp/nextv/trailer/TrailerCompose;->updater(Ljava/lang/String;)Ljava/lang/Object;
    move-result-object v9
    check-cast v9, Lkotlin/jvm/functions/Function1;

    move-object v10, v8
    move-object v8, v7
    move-object v7, v10
    move-object v10, v15
    const/16 v11, 0x1b6
    const/4 v12, 0x0
    invoke-static/range {v7 .. v12}, Lu1/e;->a(Lkotlin/jvm/functions/Function1;Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;Lh0/l;II)V
"""
text = text.replace(end, inject, 1)
target.write_text(text, encoding="utf-8")
print("Injected inline trailer AndroidView after detail backdrop image.")
