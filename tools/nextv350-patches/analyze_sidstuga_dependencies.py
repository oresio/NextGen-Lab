#!/usr/bin/env python3
"""Build a minimal Smali dependency closure for Sidstuga's in-app YouTube extractor.

The script does not modify either APK. It copies only Sidstuga classes needed by
its trailer package that are not already present in the NexTv decode, and emits
an audit report before any transplant is attempted.
"""
from pathlib import Path
import re
import shutil
import sys

if len(sys.argv) != 4:
    raise SystemExit("usage: analyze_sidstuga_dependencies.py SIDSTUGA_DECODED NEXTV_DECODED OUTPUT")

sid_root, next_root, out_root = map(Path, sys.argv[1:])
out_root.mkdir(parents=True, exist_ok=True)
CLASS_RE = re.compile(r"^\.class\s+.*?\s+(L[^;]+;)", re.M)
REF_RE = re.compile(r"L[0-9A-Za-z_$/-]+;")

def index_classes(root):
    found = {}
    for path in root.glob("smali*/**/*.smali"):
        text = path.read_text(encoding="utf-8", errors="replace")
        match = CLASS_RE.search(text)
        if match:
            found[match.group(1)] = (path, text)
    return found

sid = index_classes(sid_root)
nex = index_classes(next_root)
prefix = "Lsidstuga/app/vod/trailer/"
targets = sorted(name for name in sid if name.startswith(prefix))
if not targets:
    raise SystemExit("No sidstuga.app.vod.trailer classes found in decoded APK")

queue = list(targets)
seen = set()
missing = set()
while queue:
    name = queue.pop()
    if name in seen:
        continue
    seen.add(name)
    if name not in sid:
        continue
    _, source = sid[name]
    for ref in REF_RE.findall(source):
        if ref in sid and ref not in nex and ref not in seen:
            missing.add(ref)
            queue.append(ref)

copied = []
for descriptor in sorted(missing):
    src, _ = sid[descriptor]
    rel = Path(*descriptor[1:-1].split("/")).with_suffix(".smali")
    dest = out_root / "smali-import" / rel
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src, dest)
    copied.append((descriptor, str(src.relative_to(sid_root)), str(dest.relative_to(out_root))))

(out_root / "trailer-target-classes.txt").write_text("\n".join(targets) + "\n")
(out_root / "missing-dependency-classes.txt").write_text("\n".join(sorted(missing)) + "\n")
(out_root / "copy-manifest.tsv").write_text(
    "descriptor\tsidstuga_source\toutput\n" +
    "".join("\t".join(row) + "\n" for row in copied)
)
(out_root / "dependency-summary.txt").write_text(
    "Sidstuga trailer dependency scan\n"
    f"Trailer package classes: {len(targets)}\n"
    f"Sidstuga classes examined in closure: {len(seen)}\n"
    f"Classes absent from NexTv and staged for review: {len(copied)}\n"
    f"Classes already supplied by NexTv: {len(seen.intersection(nex))}\n"
    "No APK files were modified. Staged Smali must be reviewed for API/library "
    "version compatibility before being copied into a build.\n"
)
print((out_root / "dependency-summary.txt").read_text())
