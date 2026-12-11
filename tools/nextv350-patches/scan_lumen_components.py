#!/usr/bin/env python3
from pathlib import Path
import re,sys
root=Path(sys.argv[1]); out=[]
wanted=("RootNavBar.kt","TextNabBarItem.kt","SettingsScreen.kt","ScaffoldBackground.kt","HomeScreen.kt","Card.kt","CarouselComponentView.kt","VodDetailsHeader.kt","VodDetailsAction.kt","VodDetailsFooter.kt","RegularCard.kt","AnyCard.kt")
source_re=re.compile(r'[^\\s#]+\\.kt:\\d+')
compose_re=re.compile(r'Landroidx/compose/(?:material3|foundation|ui)/[^, )]+;->[^ (]+')
color_re=re.compile(r'const-wide(?:/high16)?\\s+[^,]+,\\s*(0x[0-9a-fA-F]+L|-0x[0-9a-fA-F]+L)')
count=0
for p in sorted(root.glob("smali*/**/*.smali")):
    try: data=p.read_text(encoding="utf-8",errors="ignore")
    except Exception: continue
    sources=sorted(set(source_re.findall(data)))
    if not sources: continue
    count+=1
    selected=[s for s in sources if any(name in s for name in wanted)]
    if not selected: continue
    calls=sorted(set(compose_re.findall(data)))
    colors=color_re.findall(data)
    out.append("===== "+str(p.relative_to(root))+" =====")
    out.append("KOTLIN_SOURCE: "+" | ".join(selected))
    if calls: out.append("COMPOSE_CALLS: "+" | ".join(calls))
    if colors: out.append("COLOR_CONSTANTS: "+", ".join(colors))
    out.append(data)
report="\\n".join(out)
Path(sys.argv[2]).write_text(report,encoding="utf-8")
print("Smali classes scanned:",count)
print("Exact UI component classes captured:",sum(1 for x in out if x.startswith("===== ")))
print("Captured sources:",", ".join(wanted))
