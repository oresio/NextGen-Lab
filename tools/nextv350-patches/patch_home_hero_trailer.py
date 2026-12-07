#!/usr/bin/env python3
"""Keep NexTv's original backdrop and add a transparent inline trailer overlay."""
from pathlib import Path
import re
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

# Preserve the original Coil composable call exactly. Add the trailer as a
# sibling AndroidView immediately after it, using the same hero image modifier.
# Do not replace Coil with a synthetic Compose Box: that path caused Home
# composition crashes in earlier trailer builds.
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
    locals_match = re.search(r"(?m)^\s*\.locals\s+(\d+)(?:\s+#.*)?\s*$", method)
    registers_match = re.search(r"(?m)^\s*\.registers\s+(\d+)(?:\s+#.*)?\s*$", method)
    if locals_match:
        local_count = int(locals_match.group(1))
        method = re.sub(r"(?m)^(\s*)\.locals\s+\d+(?:\s+#.*)?\s*$",
                        lambda m: m.group(1) + ".locals " + str(local_count + 4), method, count=1)
    elif registers_match:
        register_count = int(registers_match.group(1))
        local_count = register_count - 6
        if local_count < 0:
            raise SystemExit("Invalid ScaffoldBackground register count")
        method = re.sub(r"(?m)^(\s*)\.registers\s+\d+(?:\s+#.*)?\s*$",
                        lambda m: m.group(1) + ".registers " + str(register_count + 4), method, count=1)
    else:
        raise SystemExit("Could not read ScaffoldBackground local/register count")
    for index in range(6):
        method = re.sub(r"\bv" + str(local_count + index) + r"\b", "p" + str(index), method)
    scratch = local_count
    bridge = (
        f"    move-object/from16 v{scratch}, p1\n"
        f"    move-object/from16 v{scratch+1}, p2\n"
        f"    move-object/from16 v{scratch+2}, v14\n"
        f"    move-object/from16 v{scratch+3}, v18\n"
        f"    invoke-static/range {{v{scratch} .. v{scratch+3}}}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    method = method.replace(coil_call, coil_call + "\n" + bridge, 1)
    src = src[:start] + method + src[end:]
    wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
if patched_method.count(hero_call) != 1:
    raise SystemExit("Expected exactly one sibling hero AndroidView call")
if coil_call not in patched_method:
    raise SystemExit("Original Coil poster call must remain unchanged")
if "TrailerCompose;->heroBox(" in patched_method:
    raise SystemExit("The experimental Compose Box path must not be used")
print("Kept original Coil poster unchanged; added trailer AndroidView as a sibling in the same hero slot.")
