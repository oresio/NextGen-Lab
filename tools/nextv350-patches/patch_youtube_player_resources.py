#!/usr/bin/env python3
"""Add the android-youtube-player resources to the decoded NexTv APK."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_youtube_player_resources.py DECODED_APK_DIR EXTRACTED_AAR_DIR")

root = Path(sys.argv[1])
aar = Path(sys.argv[2])
res = root / "res"
values = res / "values"
values.mkdir(parents=True, exist_ok=True)
public_path = values / "public.xml"
if not public_path.exists():
    public_path.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources/>\n', encoding="utf-8")

tree = ET.parse(str(public_path))
resources = tree.getroot()
existing = {(node.get("type"), node.get("name")): node for node in resources.findall("public")}
used_ids = {int(node.get("id"), 16) for node in resources.findall("public") if node.get("id")}
package_ids = {(value >> 24) & 0xff for value in used_ids}
package_id = next(iter(package_ids)) if len(package_ids) == 1 else 0x7f

def next_id(kind):
    type_ids = [(value >> 16) & 0xff for value in used_ids]
    type_id = None
    for (typ, _name), node in existing.items():
        if typ == kind and node.get("id"):
            type_id = (int(node.get("id"), 16) >> 16) & 0xff
            break
    if type_id is None:
        occupied = set(type_ids)
        type_id = next((candidate for candidate in range(1, 256) if candidate not in occupied), None)
        if type_id is None:
            raise SystemExit("No resource type ID available for " + kind)
    entries = [value & 0xffff for value in used_ids
               if ((value >> 24) & 0xff) == package_id and ((value >> 16) & 0xff) == type_id]
    entry_id = max(entries, default=-1) + 1
    if entry_id > 0xffff:
        raise SystemExit("No resource entry ID available for " + kind)
    value = (package_id << 24) | (type_id << 16) | entry_id
    used_ids.add(value)
    return value

def ensure_public(kind, name):
    key = (kind, name)
    node = existing.get(key)
    if node is not None and node.get("id"):
        return int(node.get("id"), 16)
    value = next_id(kind)
    node = ET.SubElement(resources, "public", {"type": kind, "name": name, "id": "0x%08x" % value})
    existing[key] = node
    return value

attr_names = [
    "nextvAypEnableAutomaticInitialization",
    "nextvAypVideoId",
    "nextvAypAutoPlay",
    "nextvAypHandleNetworkEvents",
]
attr_ids = [ensure_public("attr", name) for name in attr_names]
raw_id = ensure_public("raw", "ayp_youtube_player")
layout_id = ensure_public("layout", "nextv_youtube_player")
tree.write(str(public_path), encoding="utf-8", xml_declaration=True)

attrs_path = values / "attrs_nextv_ayp.xml"
attrs_path.write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
    '  <declare-styleable name="YouTubePlayerView">\n'
    '    <attr name="nextvAypEnableAutomaticInitialization" format="boolean" />\n'
    '    <attr name="nextvAypVideoId" format="string" />\n'
    '    <attr name="nextvAypAutoPlay" format="boolean" />\n'
    '    <attr name="nextvAypHandleNetworkEvents" format="boolean" />\n'
    '  </declare-styleable>\n</resources>\n', encoding="utf-8")

raw_source = aar / "res" / "raw" / "ayp_youtube_player.html"
if not raw_source.exists():
    raise SystemExit("android-youtube-player AAR is missing res/raw/ayp_youtube_player.html")
raw_dir = res / "raw"
raw_dir.mkdir(parents=True, exist_ok=True)
html = raw_source.read_text(encoding="utf-8")
html = html.replace("background-color: transparent;", "background-color: #000000;")
html = html.replace("background-color: #000000;", "background-color: #000000;")
html = html.replace(
    "  <body>\n    <div id=\"youTubePlayerDOM\"></div>",
    "  <style>\n"
    "    #youTubePlayerDOM { position:absolute; left:0; top:0; width:100%; height:100%; overflow:hidden; }\n"
    "    #youTubePlayerDOM iframe { position:absolute!important; left:0!important; top:0!important; "
    "width:100%!important; height:100%!important; max-width:none!important; "
    "transform:none!important; transform-origin:top left!important; }\n"
    "  </style>\n"
    "  <body>\n    <div id=\"youTubePlayerDOM\"></div>"
)
# Best-effort IFrame chrome workaround used by android-youtube-player users.
# The inner YouTube frame is cross-origin on some WebView builds; failures are
# intentionally swallowed and native playback is never interrupted.
hide_chrome = r"""
<script>
(function () {
  function hideEmbeddedChrome() {
    try {
      var frame = document.querySelector("#youTubePlayerDOM iframe");
      if (!frame) return;
      var doc = frame.contentDocument;
      if (!doc) return;
      var selectors = [
        ".ytp-chrome-top",
        ".ytp-chrome-bottom",
        ".ytp-pause-overlay-container",
        ".ytp-pause-overlay",
        ".ytp-endscreen-content",
        ".ytp-cards-teaser",
        ".ytp-ce-element",
        ".ytp-gradient-top",
        ".ytp-gradient-bottom"
      ];
      selectors.forEach(function (selector) {
        var nodes = doc.querySelectorAll(selector);
        for (var i = 0; i < nodes.length; i++) {
          nodes[i].style.setProperty("display", "none", "important");
          nodes[i].style.setProperty("visibility", "hidden", "important");
          nodes[i].style.setProperty("opacity", "0", "important");
        }
      });
    } catch (ignored) {}
  }
  window.addEventListener("load", hideEmbeddedChrome);
  setInterval(hideEmbeddedChrome, 250);
})();
</script>
"""
if "</body>" in html and "hideEmbeddedChrome" not in html:
    html = html.replace("</body>", hide_chrome + "\n</body>")
(raw_dir / "ayp_youtube_player.html").write_text(html, encoding="utf-8")

layout_dir = res / "layout"
layout_dir.mkdir(parents=True, exist_ok=True)
(layout_dir / "nextv_youtube_player.xml").write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView '
    'xmlns:android="http://schemas.android.com/apk/res/android" '
    'xmlns:app="http://schemas.android.com/apk/res-auto" '
    'android:layout_width="match_parent" android:layout_height="match_parent" '
    'app:nextvAypEnableAutomaticInitialization="false" '
    'app:nextvAypAutoPlay="false" app:nextvAypHandleNetworkEvents="false" />\n',
    encoding="utf-8")


# Generate the resource holder classes expected by the compiled AAR.
out = Path(sys.argv[1]).parent / "ayp-r-classes" / "com" / "pierfrancescosoffritti" / "androidyoutubeplayer"
out.mkdir(parents=True, exist_ok=True)
(out / "R$raw.java").write_text(
    "package com.pierfrancescosoffritti.androidyoutubeplayer;\n"
    "public final class R$raw { public static final int ayp_youtube_player = 0x%08x; }\n" % raw_id,
    encoding="utf-8")
(out / "R$layout.java").write_text(
    "package com.pierfrancescosoffritti.androidyoutubeplayer;\n"
    "public final class R$layout { public static final int nextv_youtube_player = 0x%08x; }\n" % layout_id,
    encoding="utf-8")
(out / "R$styleable.java").write_text(
    "package com.pierfrancescosoffritti.androidyoutubeplayer;\n"
    "public final class R$styleable {\n"
    " public static final int[] YouTubePlayerView = new int[] { %s };\n"
    " public static final int YouTubePlayerView_enableAutomaticInitialization = 0;\n"
    " public static final int YouTubePlayerView_videoId = 1;\n"
    " public static final int YouTubePlayerView_autoPlay = 2;\n"
    " public static final int YouTubePlayerView_handleNetworkEvents = 3;\n"
    "}\n" % ", ".join("0x%08x" % value for value in attr_ids),
    encoding="utf-8")

print("Added android-youtube-player resources: raw=0x%08x attrs=%s" %
      (raw_id, ",".join("0x%08x" % value for value in attr_ids)))
