#!/usr/bin/env python3
"""Apply the isolated Lumen glass/cyan theme and launcher name to a decoded APK."""
from pathlib import Path
import base64
import re
import sys
import xml.etree.ElementTree as ET

root = Path(sys.argv[1])
palette = {
    "0xff4286f4": "0xff00d4ff",
    "0xff7d99ff": "0xff55dcf5",
    "0xff8a36bd": "0xff00a9c7",
    "0xffa8c7fa": "0xffa6efff",
    "0xff062e6f": "0xff0b111e",
    "0xff0842a0": "0xff102334",
    "0xffd3e3fd": "0xffd8eaf0",
    "0xff7fcfff": "0xff00d4ff",
    "0xff003355": "0xff0b111e",
    "0xff004a77": "0xff102b3a",
    "0xffc2e7ff": "0xffa6efff",
    "0xff131314": "0xb80b111e",
    "0xff444746": "0xad17232d",
    "0xffc4c7c5": "0xff8da5af",
    "0xffd1e1ff": "0xffd8eaf0",
}
counts = {k: 0 for k in palette}

for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for path in smali_root.rglob("*.smali"):
        text = path.read_text(encoding="utf-8", errors="replace")
        for old, new in palette.items():
            n = len(re.findall(re.escape(old), text, flags=re.I))
            if n:
                text = re.sub(re.escape(old), new, text, flags=re.I)
                counts[old] += n
        path.write_text(text, encoding="utf-8")

resource_counts = 0
for path in (root / "res").rglob("*.xml"):
    text = path.read_text(encoding="utf-8", errors="replace")
    for old, new in palette.items():
        text, n = re.subn(re.escape(old), new, text, flags=re.I)
        resource_counts += n
    path.write_text(text, encoding="utf-8")

label_updates = 0
for path in (root / "res").rglob("strings.xml"):
    tree = ET.parse(path)
    changed = False
    for node in tree.getroot().findall("string"):
        if node.attrib.get("name") in {"app_name", "application_name"}:
            node.text = "Lumen"
            changed = True
            label_updates += 1
    if changed:
        tree.write(path, encoding="utf-8", xml_declaration=True)

manifest = root / "AndroidManifest.xml"
tree = ET.parse(manifest)
android_ns = "{http://schemas.android.com/apk/res/android}"
app = tree.getroot().find("application")
if app is None:
    raise SystemExit("AndroidManifest.xml has no application element")
label = app.attrib.get(android_ns + "label")
if label and not label.startswith("@"):
    app.set(android_ns + "label", "Lumen")
    label_updates += 1
tree.write(manifest, encoding="utf-8", xml_declaration=True)

compose_updates = 0
compose_root = root / "assets" / "composeResources"
for path in compose_root.rglob("strings.commonMain.cvr") if compose_root.exists() else []:
    out = []
    touched = False
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("|", 2)
        if len(parts) == 3 and parts[0] == "string" and parts[1] in {
            "app_name", "application_name", "app_title"
        }:
            encoded = base64.b64encode(b"Lumen").decode("ascii")
            out.append("|".join((parts[0], parts[1], encoded)))
            compose_updates += 1
            touched = True
        else:
            out.append(line)
    if touched:
        path.write_text("\n".join(out) + "\n", encoding="utf-8")

if not any(counts.values()) and not resource_counts:
    raise SystemExit("No known theme palette constants were found; refusing an empty patch")
print("Lumen theme patch applied")
for old, count in counts.items():
    print(f"{old} -> {palette[old]}: {count} smali occurrences")
print(f"Resource XML color replacements: {resource_counts}")
print(f"App name resource/manifest updates: {label_updates + compose_updates}")
print(f"Manifest label before patch: {label}")
