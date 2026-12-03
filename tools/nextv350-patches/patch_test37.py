#!/usr/bin/env python3
"""Patch only the embedded YouTube document positioning and replace resolver smali."""
from pathlib import Path
import re, shutil, sys

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_test37.py DECODED_APK_DIR NEW_RESOLVER_SMALI_DIR")

root=Path(sys.argv[1])
new_smali=Path(sys.argv[2])
html_path=root/"res/raw/ayp_youtube_player.html"
if not html_path.is_file():
    raise SystemExit("Missing embedded YouTube HTML from test34")

html=html_path.read_text(encoding="utf-8")
style = """
  <style id="nextv-test37-viewport-origin">
    html, body {
      position: relative !important;
      top: 0 !important;
      right: 0 !important;
      left: auto !important;
      margin: 0 !important;
      padding: 0 !important;
      width: 100% !important;
      height: 100% !important;
      overflow: hidden !important;
    }
    #youTubePlayerDOM {
      position: absolute !important;
      top: 0 !important;
      right: 0 !important;
      left: auto !important;
      margin: 0 !important;
    }
    #youTubePlayerDOM iframe {
      position: absolute !important;
      top: 0 !important;
      right: 0 !important;
      left: auto !important;
      margin: 0 !important;
    }
  </style>
"""
html=re.sub(r'\s*<style id="nextv-top-right-position">.*?</style>\s*', '\n', html, flags=re.I|re.S)
if "</head>" not in html.lower():
    raise SystemExit("YouTube HTML has no </head>; refusing to patch")
html=re.sub(r"</head>", style+"\n</head>", html, count=1, flags=re.I)
html_path.write_text(html,encoding="utf-8")
assert "nextv-test37-viewport-origin" in html
assert "right: 0 !important" in html and "top: 0 !important" in html
# Width/height declarations are deliberately not changed on the iframe or player DOM.

target=root/"smali_classes6/app/nextv/trailer"
source=new_smali/"app/nextv/trailer"
if not source.is_dir():
    raise SystemExit("Compiled resolver smali package is missing")
target.mkdir(parents=True,exist_ok=True)
# Replace only the resolver and diagnostics classes, including compiler-generated inner classes.
for base in ("TmdbTrailerResolver", "TrailerDiagnostics"):
    for old in target.glob(base+"*.smali"):
        old.unlink()
    for fresh in source.glob(base+"*.smali"):
        shutil.copy2(fresh,target/fresh.name)
    if not list(target.glob(base+".smali")):
        raise SystemExit("Replacement class not copied: "+base)
print("Test37: iframe document reset to top-right with no margins; resolver and diagnostics smali replaced.")

# Build trigger: test37 workflow consumes this exact patch against the test34 APK.
