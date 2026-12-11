#!/usr/bin/env python3
from pathlib import Path
import re, sys
root=Path(sys.argv[1]); out=[]
ui_re=re.compile(r'fr\\.nextv\\.atv\\.[^"\\n]{0,180}?\\.kt:\\d+')
compose_re=re.compile(r'androidx/compose/(?:material3|foundation|ui)/[^, )]+')
color_re=re.compile(r'const-wide(?:/high16)?\\s+[^,]+,\\s+(0x[0-9a-fA-F]+L|-?0x[0-9a-fA-F]+L)')
for p in sorted(root.glob("smali*/**/*.smali")):
    try: data=p.read_text(encoding="utf-8",errors="ignore")
    except Exception: continue
    sources=sorted(set(ui_re.findall(data)))
    calls=sorted(set(compose_re.findall(data)))
    colors=color_re.findall(data)
    if sources or (calls and colors):
        out.append("===== "+str(p.relative_to(root))+" =====")
        if sources: out.append("SOURCE: "+" | ".join(sources))
        if calls: out.append("COMPOSE: "+", ".join(calls[:100]))
        if colors: out.append("COLOR_CONSTANTS: "+", ".join(colors[:100]))
        lines=data.splitlines()
        for i,line in enumerate(lines):
            if ui_re.search(line):
                out.extend(f"{j+1}: {lines[j]}" for j in range(max(0,i-2),min(len(lines),i+3)))
                out.append("---")
report="\n".join(out)
Path(sys.argv[2]).write_text(report,encoding="utf-8")
print("Candidate smali classes:",sum(1 for x in out if x.startswith("===== ")))
print(report[:50000])
