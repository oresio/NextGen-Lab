#!/usr/bin/env python3
"""Method-level Smali call-graph audit for the Sidstuga YouTube extractor.

Starts at the public extractPlaybackSource entry point, follows only invoked
methods in Sidstuga, and records type/field references found in reachable
instructions. It never modifies an APK.
"""
from pathlib import Path
from collections import deque
import re, sys

if len(sys.argv) != 4:
    raise SystemExit("usage: analyze_sidstuga_method_closure.py SIDSTUGA_DECODED NEXTV_DECODED OUTPUT")
sid_root, next_root, out = map(Path, sys.argv[1:])
out.mkdir(parents=True, exist_ok=True)

CLASS_RE = re.compile(r"^\.class\s+.*?\s+(L[^;]+;)", re.M)
METHOD_RE = re.compile(r"^\.method\s+.*?\s+([^ (]+)(\([^)]*\).+)$", re.M)
INVOKE_RE = re.compile(r"^\s*invoke-[^\s]+\s+\{[^}]*\},\s*(L[^;]+;)->([^ (]+)(\([^)]*\).+)$", re.M)
TYPE_RE = re.compile(r"^\s*(?:new-instance|new-array|check-cast|instance-of|const-class)\s+.*?(L[^;]+;)", re.M)
FIELD_RE = re.compile(r"^\s*(?:sget|sput|iget|iput)[^\s]*\s+.*?,\s*(L[^;]+;)->", re.M)
INSTRUCTION_RE = re.compile(r"^\s*(?:invoke-[^\s]+|new-instance|new-array|check-cast|instance-of|const-class|sget[^\s]*|sput[^\s]*|iget[^\s]*|iput[^\s]*|throw|return-object)\b.*$", re.M)

def index(root):
    classes = {}
    for p in root.glob("smali*/**/*.smali"):
        src = p.read_text(encoding="utf-8", errors="replace")
        cm = CLASS_RE.search(src)
        if not cm: continue
        desc = cm.group(1)
        methods = {}
        for m in re.finditer(r"(?ms)^\.method\s+.*?\s+([^ (]+)(\([^)]*\).+?)\n(.*?)^\.end method", src):
            name, proto, body = m.group(1), m.group(2), m.group(3)
            methods[(name, proto)] = body
        classes[desc] = (p, methods)
    return classes

sid, nex = index(sid_root), index(next_root)
root_class = "Lsidstuga/app/vod/trailer/InAppYouTubeExtractor;"
root_method = ("extractPlaybackSource", "(Ljava/lang/String;IZLjava/lang/String;ZLgm1;)Ljava/lang/Object;")
if root_class not in sid or root_method not in sid[root_class][1]:
    raise SystemExit("Public extractor entry point not found in decoded Sidstuga Smali")

queue = deque([(root_class, *root_method)])
visited_methods, reachable_classes, invoked_edges = set(), {root_class}, set()
while queue:
    owner, name, proto = queue.popleft()
    key = (owner, name, proto)
    if key in visited_methods: continue
    visited_methods.add(key)
    item = sid.get(owner)
    if not item: continue
    body = item[1].get((name, proto))
    if body is None: continue
    lines = "\n".join(INSTRUCTION_RE.findall(body))
    # Kotlin suspend lambdas are entered by the coroutine runtime, not by a
    # statically visible invoke edge. When a reachable method allocates one,
    # enqueue its generated invoke/invokeSuspend/create entry points.
    for ref in TYPE_RE.findall(lines):
        if ref in sid:
            newly_seen = ref not in reachable_classes
            reachable_classes.add(ref)
            if newly_seen:
                for (lambda_name, lambda_proto) in sid[ref][1]:
                    if lambda_name in ("invokeSuspend", "invoke", "create"):
                        queue.append((ref, lambda_name, lambda_proto))
    for ref in FIELD_RE.findall(lines):
        if ref in sid: reachable_classes.add(ref)
    for inv in INVOKE_RE.finditer(lines):
        target, target_name, target_proto = inv.groups()
        if target in sid:
            reachable_classes.add(target)
            target_key = (target, target_name, target_proto)
            invoked_edges.add((owner, name, target, target_name, target_proto))
            if (target_name, target_proto) in sid[target][1]:
                queue.append(target_key)

missing = sorted(c for c in reachable_classes if c not in nex)
(out / "reachable-methods.txt").write_text("\n".join(f"{c}->{n}{p}" for c,n,p in sorted(visited_methods))+"\n")
(out / "reachable-classes.txt").write_text("\n".join(sorted(reachable_classes))+"\n")
(out / "missing-method-closure-classes.txt").write_text("\n".join(missing)+"\n")
(out / "method-call-edges.tsv").write_text("from_class\tfrom_method\tto_class\tto_method\tto_proto\n"+"".join("\t".join(e)+"\n" for e in sorted(invoked_edges)))
for desc in missing:
    p, _ = sid[desc]
    rel = Path(*desc[1:-1].split("/")).with_suffix(".smali")
    dest = out / "method-closure-smali" / rel
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(p.read_bytes())
summary = (
    "Sidstuga extractor method-level audit\n"
    f"Indexed Sidstuga classes: {len(sid)}\n"
    f"Indexed NexTv classes: {len(nex)}\n"
    f"Reachable methods: {len(visited_methods)}\n"
    f"Reachable Sidstuga classes: {len(reachable_classes)}\n"
    f"Missing classes in NexTv: {len(missing)}\n"
    f"Invoke edges followed: {len(invoked_edges)}\n"
    "Root: InAppYouTubeExtractor.extractPlaybackSource(String,int,boolean,String,boolean,Continuation)\n"
    "Only exact invoked methods are traversed; APKs remain unchanged.\n"
)
(out / "method-closure-summary.txt").write_text(summary)
print(summary)
