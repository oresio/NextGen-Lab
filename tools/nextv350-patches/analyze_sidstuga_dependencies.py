#!/usr/bin/env python3
"""Audit executable Smali references for the Sidstuga trailer code.

Only classes in the trailer package are selected as roots. References are
followed through executable instructions; annotations and metadata are not
used as dependency edges. No APK is modified.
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
EXEC_RE = re.compile(
    r"^\s*(?:invoke-[^\s]+|new-instance|new-array|check-cast|instance-of|"
    r"const-class|sget(?:-[^\s]+)?|sput(?:-[^\s]+)?|iget(?:-[^\s]+)?|"
    r"iput(?:-[^\s]+)?|throw|return-object)\b.*$",
    re.M,
)

def index_classes(root):
    found = {}
    for path in root.glob("smali*/**/*.smali"):
        source = path.read_text(encoding="utf-8", errors="replace")
        match = CLASS_RE.search(source)
        if match:
            found[match.group(1)] = (path, source)
    return found

sid = index_classes(sid_root)
nex = index_classes(next_root)
prefix = "Lsidstuga/app/vod/trailer/"
targets = sorted(name for name in sid if name.startswith(prefix))
if not targets:
    sample = "\n".join(sorted(sid)[:20])
    raise SystemExit(
        f"No trailer package classes found. Indexed {len(sid)} classes. "
        f"First descriptors:\n{sample}"
    )

queue = list(targets)
seen, missing = set(), set()
while queue:
    name = queue.pop()
    if name in seen:
        continue
    seen.add(name)
    if name not in sid:
        continue
    _, source = sid[name]
    executable = "\n".join(EXEC_RE.findall(source))
    for ref in REF_RE.findall(executable):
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
summary = (
    "Sidstuga trailer executable-reference audit\n"
    f"Indexed Sidstuga classes: {len(sid)}\n"
    f"Trailer package classes: {len(targets)}\n"
    f"Sidstuga classes examined in executable closure: {len(seen)}\n"
    f"Classes absent from NexTv and staged for review: {len(copied)}\n"
    f"Classes already supplied by NexTv: {len(seen.intersection(nex))}\n"
    "This scan follows executable instructions, not annotations or generic metadata.\n"
    "No APK files were modified; staged classes still require API and license review.\n"
)
(out_root / "dependency-summary.txt").write_text(summary)
print(summary)
