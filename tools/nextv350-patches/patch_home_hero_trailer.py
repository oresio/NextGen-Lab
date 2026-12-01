#!/usr/bin/env python3
"""Patch the shared NexTv 3.5.0 scaffold backdrop used by Home, Movies and Series."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
if not tc.exists() or not wc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

# The selected VOD model and its identifier are available together here.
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

# Replace only the original backdrop Crossfade at the same layout position.
src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
marker = "Lapp/nextv/trailer/TrailerCompose;->hero"
if marker not in method:
    if ".locals 39" not in method:
        raise SystemExit("Unexpected ScaffoldBackground local-register layout")
    method = method.replace(".locals 39", ".locals 43", 1)
    anchor = "    invoke-static/range {v13 .. v20}, Lx/k;->a(Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II)V"
    if anchor not in method:
        raise SystemExit("Could not locate original backdrop Crossfade call")
    replacement = (
        anchor + "\n"
        "    move-object/from16 v39, p1\n"
        "    move-object/from16 v40, p2\n"
        "    move-object/from16 v41, v14\n"
        "    move-object/from16 v42, v5\n"
        "    invoke-static/range {v39 .. v42}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    method = method.replace(anchor, replacement, 1)
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

print("Patched focused VOD trailer registry and replaced the shared scaffold backdrop with a hero video layer.")
