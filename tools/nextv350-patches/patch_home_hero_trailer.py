#!/usr/bin/env python3
"""Patch the real NexTv 3.5.0 main-screen hero background, not VOD details."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
if not tc.exists() or not wc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

src = tc.read_text(encoding="utf-8")
sig = ".method public final d(Lmd/f;Lxf/e;)Ljava/lang/Object;"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate focused VOD background builder tc.j.d")
method = src[start:end]
marker = "Lapp/nextv/trailer/TrailerSelectionRegistry;->register"
if marker not in method:
    anchor = "    :goto_1\n    move-object v9, p2"
    if anchor not in method:
        raise SystemExit("Could not locate VOD model/identifier join point in tc.j.d")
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

src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
if ".locals 39" not in method:
    raise SystemExit("Unexpected ScaffoldBackground local-register layout")
method = method.replace(".locals 39", ".locals 43", 1)
marker = "Lapp/nextv/trailer/TrailerCompose;->hero"
if marker not in method:
    anchor = (
        "    invoke-static {v12, v3, v5}, Lh0/I1;->c(Lh0/l;Ljava/lang/Object;Lkotlin/jvm/functions/Function2;)V\n"
        "\n"
        "    .line 44\n"
        "    sget-object v3, Landroidx/compose/foundation/layout/b;->a:Landroidx/compose/foundation/layout/b;"
    )
    if anchor not in method:
        raise SystemExit("Could not locate first-child insertion point in ScaffoldBackground")
    replacement = (
        "    invoke-static {v12, v3, v5}, Lh0/I1;->c(Lh0/l;Ljava/lang/Object;Lkotlin/jvm/functions/Function2;)V\n"
        "    move-object/from16 v39, p1\n"
        "    move-object/from16 v40, p2\n"
        "    move-object v41, v3\n"
        "    move-object v42, v5\n"
        "    invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V\n"
        "\n"
        "    .line 44\n"
        "    sget-object v3, Landroidx/compose/foundation/layout/b;->a:Landroidx/compose/foundation/layout/b;"
    )
    method = method.replace(anchor, replacement, 1)
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

print("Patched focused VOD selection registry and ScaffoldBackground hero overlay.")
