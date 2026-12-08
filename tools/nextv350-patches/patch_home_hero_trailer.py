#!/usr/bin/env python3
"""Replace NexTv's Coil hero image with one native poster/video AndroidView."""
from pathlib import Path
import re
import shutil
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_home_hero_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
tc = root / "smali" / "tc" / "j.smali"
wc = root / "smali" / "wc" / "g.smali"
hc = root / "smali" / "hc" / "c.smali"
if not tc.exists() or not wc.exists() or not hc.exists():
    raise SystemExit("Required NexTv 3.5.0 Smali files were not found")

# Package the compact official TMDB mark as a vector drawable. The runtime
# inserts it only beside the numeric rating caption, at a fixed 14dp height.
logo_source = Path(__file__).with_name("nextv_tmdb_logo.xml")
logo_target = root / "res" / "drawable" / "nextv_tmdb_logo.xml"
if not logo_source.exists():
    raise SystemExit("TMDB logo vector source is missing")
logo_target.parent.mkdir(parents=True, exist_ok=True)
shutil.copyfile(logo_source, logo_target)

# Add the TMDB mark immediately before the numeric rating caption. The caption
# composable is used for both rating and genres; the runtime filters 0..10 values.
caption_src = hc.read_text(encoding="utf-8")
caption_sig = ".method public static final c(Landroidx/compose/ui/e;Ljava/lang/String;Lh0/l;II)V"
caption_start = caption_src.find(caption_sig)
caption_end = caption_src.find(".end method", caption_start)
if caption_start < 0 or caption_end < 0:
    raise SystemExit("Could not locate CaptionView composable hc.c.c")
caption_method = caption_src[caption_start:caption_end]
logo_call = "Lapp/nextv/trailer/TrailerMetadataCompose;->maybeRenderRatingLogo"
if logo_call not in caption_method:
    locals_line = re.search(r"(?m)^    \.locals \d+$", caption_method)
    registers_line = re.search(r"(?m)^    \.registers \d+$", caption_method)
    directive = locals_line or registers_line
    if not directive:
        raise SystemExit("Could not locate CaptionView register declaration")
    injection = (
        "\n    invoke-static/range {p1 .. p2}, Lapp/nextv/trailer/TrailerMetadataCompose;"
        "->maybeRenderRatingLogo(Ljava/lang/String;Ljava/lang/Object;)V"
    )
    caption_method = caption_method[:directive.end()] + injection + caption_method[directive.end():]
    caption_src = caption_src[:caption_start] + caption_method + caption_src[caption_end:]
    hc.write_text(caption_src, encoding="utf-8")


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
# Invalidate the previous Loaded hero snapshot as soon as a new VOD
# background build starts. The async builder may emit None before the
# newly selected model is registered at :goto_1 below.
begin_call = "Lapp/nextv/trailer/TrailerSelectionRegistry;->beginVODSelection"
if begin_call not in method:
    locals_match = re.search(r"(?m)^    \.locals \\d+$", method)
    if not locals_match:
        raise SystemExit("Could not locate tc.j.d local-register declaration")
    method = method[:locals_match.end()] + (
        "\\n    invoke-static {}, Lapp/nextv/trailer/TrailerSelectionRegistry;->beginVODSelection()V"
    ) + method[locals_match.end():]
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

# Replace the original Coil hero call itself. The replacement AndroidView owns
# both the native ImageView poster and the ExoPlayer SurfaceView in one FrameLayout.
src = wc.read_text(encoding="utf-8")
sig = ".method public static final f(Landroidx/compose/ui/e;Ltc/j;Ltc/j$c;Lh0/l;II)V"
start = src.find(sig)
end = src.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate ScaffoldBackground composable wc.g.f")
method = src[start:end]
existing_hero_calls = [line for line in method.splitlines() if "TrailerCompose;" in line and "->hero(" in line]
if len(existing_hero_calls) > 1:
    raise SystemExit("Multiple native hero calls found: " + repr(existing_hero_calls))

coil = r"(?m)^\s*invoke-static(?:/range)?\s+\{[^}]+\},\s*Lx/k;->a\(Ljava/lang/Object;Landroidx/compose/ui/e;Ly/F;Ljava/lang/String;Lkotlin/jvm/functions/Function3;Lh0/l;II\)V\s*$"
match = re.search(coil, method)
if existing_hero_calls:
    # The base APK already contains the native hero call from the earlier
    # overlay. Remove only the competing Coil poster call; do not insert a
    # second AndroidView or change the register layout again.
    if match:
        method = method[:match.start()] + "    # Coil hero removed; native TrailerCompose hero owns poster and video.\n" + method[match.end():]
else:
    if not match:
        candidates = [
            line.strip() for line in method.splitlines()
            if "invoke-static" in line and ("Function3;" in line or "Lx/k;" in line)
        ]
        raise SystemExit(
            "Could not locate the original Coil landscape image call. "
            "Candidate static calls: " + repr(candidates[:80])
        )
    locals_match = re.search(r"(?m)^    \.locals (\d+)$", method)
    if not locals_match:
        raise SystemExit("Could not read ScaffoldBackground local-register count")
    first = int(locals_match.group(1))
    new_count = first + 4
    if new_count > 255:
        raise SystemExit("ScaffoldBackground register count exceeds DEX range")
    method = method[:locals_match.start()] + "    .locals " + str(new_count) + method[locals_match.end():]
    regs = [f"v{i}" for i in range(first, first + 4)]
    bridge = (
        f"    # Replace Coil hero with one native poster/video AndroidView.\n"
        f"    move-object/from16 {regs[0]}, p1\n"
        f"    move-object/from16 {regs[1]}, p2\n"
        f"    move-object/from16 {regs[2]}, v14\n"
        f"    move-object/from16 {regs[3]}, v18\n"
        f"    invoke-static/range {{{regs[0]} .. {regs[3]}}}, Lapp/nextv/trailer/TrailerCompose;->hero(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
    )
    method = method[:match.start()] + bridge + method[match.end():]

src = src[:start] + method + src[end:]
wc.write_text(src, encoding="utf-8")

patched = wc.read_text(encoding="utf-8")
method_start = patched.find(sig)
patched_method = patched[method_start:patched.find(".end method", method_start)]
hero_calls = [line.strip() for line in patched_method.splitlines() if "TrailerCompose;" in line and "->hero(" in line]
if len(hero_calls) != 1:
    raise SystemExit("Expected exactly one native hero replacement; found " + repr(hero_calls))
if re.search(coil, patched_method):
    raise SystemExit("Original Coil hero call remains; replacement was not applied")
# Verify the rating-logo bridge was inserted exactly once.
caption_verify = hc.read_text(encoding="utf-8")
caption_verify_method = caption_verify[caption_verify.find(caption_sig):caption_verify.find(".end method", caption_verify.find(caption_sig))]
if caption_verify_method.count(logo_call) != 1:
    raise SystemExit("Expected exactly one TMDB rating-logo bridge in CaptionView")
print("Replaced original Coil hero with one native poster/video AndroidView.")
print("Added the compact TMDB vector mark beside numeric rating captions.")
