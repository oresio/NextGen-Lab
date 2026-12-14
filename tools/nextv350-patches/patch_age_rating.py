#!/usr/bin/env python3
"""Inject the asynchronous Portuguese age-rating caption into NexTv r11 metadata."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_age_rating.py DECODED_APK_DIR")

root = Path(sys.argv[1])
matches = list(root.glob("smali*/hc/c.smali"))
if len(matches) != 1:
    raise SystemExit("Expected exactly one hc/c.smali; found " + repr([str(p) for p in matches]))

target = matches[0]
source = target.read_text(encoding="utf-8")
signature = ".method public static final c(Landroidx/compose/ui/e;Ljava/lang/String;Lh0/l;II)V"
start = source.find(signature)
end = source.find(".end method", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate NexTv CaptionView hc.c.c")

method = source[start:end]
existing_logo = "Lapp/nextv/trailer/TrailerMetadataCompose;->maybeRenderRatingLogo"
if existing_logo not in method:
    raise SystemExit("r11 rating-logo bridge not found; refusing to patch a different base")

call = (
    "    invoke-static/range {p0 .. p4}, Lapp/nextv/trailer/TmdbAgeRatingCompose;"
    "->maybeRenderAgeRating(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;II)V"
)
if "TmdbAgeRatingCompose;->maybeRenderAgeRating" in method:
    print("Age-rating caption bridge already present.")
else:
    marker = "    invoke-static/range {p1 .. p2}, " + existing_logo
    pos = method.find(marker)
    if pos < 0:
        raise SystemExit("Could not locate the existing rating-logo call site")
    method = method[:pos] + call + "\n" + method[pos:]
    source = source[:start] + method + source[end:]
    target.write_text(source, encoding="utf-8")

verify = target.read_text(encoding="utf-8")
verify_method = verify[verify.find(signature):verify.find(".end method", verify.find(signature))]
if verify_method.count("TmdbAgeRatingCompose;->maybeRenderAgeRating") != 1:
    raise SystemExit("Expected exactly one age-rating bridge")
if verify_method.find("TmdbAgeRatingCompose;->maybeRenderAgeRating") > verify_method.find(existing_logo):
    raise SystemExit("Age rating must render before the existing TMDB rating mark")
print("Portuguese age-rating bridge inserted before the existing rating caption.")
