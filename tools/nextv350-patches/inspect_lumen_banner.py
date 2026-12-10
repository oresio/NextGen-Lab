#!/usr/bin/env python3
from pathlib import Path
import re, sys
root=Path(sys.argv[1])
needles=("Filmes em destaque hoje","Filmes assistidos recentemente","Filmes em destaque","Mais Vistos","Recentes","Trailer","Detalhes","Assistir")
hits=[]
for p in root.glob("smali*/**/*.smali"):
    try: data=p.read_text(encoding="utf-8",errors="ignore")
    except Exception: continue
    for needle in needles:
        # Match either literal UTF-8 strings or escaped/encoded resource references where present.
        if needle.lower() in data.lower():
            hits.append((needle,str(p),data))
out=[]
for needle,path,data in hits:
    out.append(f"### {needle} :: {path}")
    lines=data.splitlines()
    for i,line in enumerate(lines):
        if needle.lower() in line.lower():
            lo=max(0,i-18); hi=min(len(lines),i+28)
            out.extend(f"{j+1}: {lines[j]}" for j in range(lo,hi))
            out.append("---")
report="\n".join(out) if out else "No direct Portuguese UI literals found in smali.\n"
Path("/tmp/lumen-banner-smali-report.txt").write_text(report)
print(f"Direct literal hits: {len(hits)}")
print(report[:45000])
