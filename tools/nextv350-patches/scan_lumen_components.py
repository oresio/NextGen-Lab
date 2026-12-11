#!/usr/bin/env python3
from pathlib import Path
import re,sys
root=Path(sys.argv[1]); out=[]
source_re=re.compile(r'[^\s#]+\.kt:\d+')
compose_re=re.compile(r'Landroidx/compose/(?:material3|foundation|ui)/[^, )]+;->[^ (]+')
color_re=re.compile(r'const-wide(?:/high16)?\s+[^,]+,\s*(0x[0-9a-fA-F]+L|-0x[0-9a-fA-F]+L)')
for p in sorted(root.glob("smali*/**/*.smali")):
    try: data=p.read_text(encoding="utf-8",errors="ignore")
    except Exception: continue
    sources=sorted(set(source_re.findall(data)))
    calls=sorted(set(compose_re.findall(data)))
    colors=color_re.findall(data)
    if sources or calls:
        out.append("===== "+str(p.relative_to(root))+" =====")
        if sources: out.append("KOTLIN_SOURCE: "+" | ".join(sources))
        if calls: out.append("COMPOSE_CALLS: "+" | ".join(calls[:120]))
        if colors: out.append("COLOR_CONSTANTS: "+", ".join(colors[:80]))
report="\n".join(out)
Path(sys.argv[2]).write_text(report,encoding="utf-8")
print("Candidate smali classes:",sum(1 for x in out if x.startswith("===== ")))
print(report[:50000])
