#!/usr/bin/env python3
"""Align the existing YouTube iframe to the poster slot's top-right corner.

Only CSS positioning is overridden. Width and height are deliberately untouched.
"""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_youtube_player_position.py DECODED_APK_DIR")

html_path = Path(sys.argv[1]) / "res" / "raw" / "ayp_youtube_player.html"
if not html_path.is_file():
    raise SystemExit("test34 APK is missing res/raw/ayp_youtube_player.html")

html = html_path.read_text(encoding="utf-8")
if "nextv-top-right-position" in html:
    raise SystemExit("top-right position patch is already present")

override = """
  <style id="nextv-top-right-position">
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
# Insert the override after the existing player styles so it wins the cascade.
if re.search(r"</head>", html, flags=re.IGNORECASE):
    html = re.sub(r"</head>", override + "\\n</head>", html, count=1, flags=re.IGNORECASE)
else:
    raise SystemExit("YouTube player HTML has no </head>; refusing an unsafe edit")

# Guard the requested invariant: this patch must not alter dimensions or scaling.
for forbidden in ("width:", "height:", "transform:", "scale("):
    if forbidden in override:
        raise SystemExit("position patch unexpectedly changes player dimensions or scale")

html_path.write_text(html, encoding="utf-8")
check = html_path.read_text(encoding="utf-8")
assert "top: 0 !important" in check
assert "right: 0 !important" in check
assert "left: auto !important" in check
assert "nextv-top-right-position" in check
print("YouTube iframe aligned top-right with zero margins; width and height unchanged.")
