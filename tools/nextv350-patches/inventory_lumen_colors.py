#!/usr/bin/env python3
from pathlib import Path
from collections import Counter, defaultdict
import re, sys
root=Path(sys.argv[1])
colors=Counter()
contexts=defaultdict(list)
pat=re.compile(r'(?i)(?:0x)?ff[0-9a-f]{6}')
for base in [*root.glob("smali*"), root/"res"]:
    if not base.exists(): continue
    for p in base.rglob("*"):
        if not p.is_file() or p.suffix not in (".smali",".xml"): continue
        try: lines=p.read_text(encoding="utf-8",errors="ignore").splitlines()
        except: continue
        for n,line in enumerate(lines,1):
            for m in pat.finditer(line):
                c=m.group(0).lower()
                if not c.startswith("0x"): c="0x"+c
                colors[c]+=1
                if len(contexts[c])<8: contexts[c].append(f"{p.relative_to(root)}:{n}: {line.strip()[:240]}")
out=["LUMEN UI COLOR INVENTORY","Total distinct ARGB colors: "+str(len(colors)),""]
for c,n in colors.most_common():
    out.append(f"{c} | {n}")
    out.extend("  "+x for x in contexts[c])
Path(sys.argv[2]).write_text("\n".join(out))
print("\n".join(out[:1600]))
