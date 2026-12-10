#!/usr/bin/env python3
from pathlib import Path
import re, sys

root = Path(sys.argv[1])
roots = sorted(p for p in root.glob("smali*") if p.is_dir())
if not roots:
    raise SystemExit("No Smali directories found")

# p119fe.a.c() is the app-level CustomerStatus -> Premium/NotPremium gate.
candidates = [p / "p119fe/a.smali" for p in roots if (p / "p119fe/a.smali").is_file()]
if len(candidates) != 1:
    raise SystemExit("Expected exactly one p119fe/a.smali")
f = candidates[0]
src = f.read_text(encoding="utf-8")
rx = re.compile(r"(?ms)^\.method public final c\([^\n]*\)Ljava/lang/Object;\n.*?^\.end method\s*$")
matches = list(rx.finditer(src))
if len(matches) != 1:
    raise SystemExit("Expected exactly one p119fe.a.c method")
old = matches[0].group(0)
if "Ld/c$b;->f13088a" not in old:
    raise SystemExit("Premium singleton reference missing; refusing to patch")
new = """.method public final c(Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Lp417ud/a$c;
    sget-object v1, Ld/c$b;->f13088a:Ld/c$b;
    invoke-direct {v0, v1}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v0
.end method"""
src = src[:matches[0].start()] + new + src[matches[0].end():]
f.write_text(src, encoding="utf-8")

# Remove the explicit old companion auth browser hand-off only.
url = "https://companion.nextv.fr/auth"
removed = 0
for smali_root in roots:
    for file in smali_root.rglob("*.smali"):
        data = file.read_text(encoding="utf-8", errors="replace")
        if url not in data:
            continue
        lines = data.splitlines(keepends=True)
        out, i = [], 0
        while i < len(lines):
            m = re.search(r'const-string(?:/jumbo)?\s+(v\d+),\s*"https://companion\.nextv\.fr/auth"', lines[i])
            if not m:
                out.append(lines[i]); i += 1; continue
            reg = m.group(1)
            j, call = i + 1, None
            while j < len(lines) and not lines[j].lstrip().startswith(".end method"):
                if "invoke-" in lines[j] and re.search(r"\b" + re.escape(reg) + r"\b", lines[j]) and "(Ljava/lang/String;)V" in lines[j]:
                    call = j
                    break
                j += 1
            if call is None:
                raise SystemExit("Could not identify companion URL launcher in " + str(file))
            removed += 1
            i = call + 1
        file.write_text("".join(out), encoding="utf-8")
if removed != 1:
    raise SystemExit("Expected one companion auth hand-off; removed " + str(removed))
all_smali = "\n".join(p.read_text(encoding="utf-8", errors="replace") for r in roots for p in r.rglob("*.smali"))
if url in all_smali:
    raise SystemExit("Companion auth URL remains after patch")
if "Ld/c$b;->f13088a:Ld/c$b;" not in f.read_text(encoding="utf-8"):
    raise SystemExit("Premium result verification failed")
print("Disabled companion auth browser hand-off.")
print("Premium authorization now returns the app's existing Premium result.")
