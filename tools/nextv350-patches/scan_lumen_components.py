#!/usr/bin/env python3
from pathlib import Path
import re, sys
root=Path(sys.argv[1]); out=[]
needles=[
 "androidx/compose/material3/Button","androidx/compose/material3/Surface",
 "androidx/compose/material3/OutlinedButton","androidx/compose/material3/AssistChip",
 "androidx/compose/foundation/BorderStroke","androidx/compose/foundation/Background",
 "androidx/compose/ui/draw/Border","androidx/compose/ui/graphics/Color",
 "androidx/compose/ui/graphics/Brush","androidx/compose/foundation/layout/Row",
 "androidx/compose/foundation/layout/Column","androidx/compose/material3/Text",
 "androidx/compose/material3/Card","androidx/compose/foundation/shape/RoundedCornerShape"
]
string_needles=["Pesquisa","Início","Ao vivo","EPG","Filmes","Séries","Metadados","Género","Qualidade","Assistir","Detalhes","Recentemente","destaque"]
for p in sorted(root.glob("smali*/**/*.smali")):
 try: data=p.read_text(encoding="utf-8",errors="ignore")
 except Exception: continue
 hits=[n for n in needles if n.lower() in data.lower()]
 strings=[s for s in string_needles if s.lower() in data.lower()]
 if hits or strings:
  out.append("===== "+str(p.relative_to(root))+" =====")
  out.append("UI_CALLS: "+", ".join(hits))
  out.append("TEXT: "+", ".join(strings))
  lines=data.splitlines()
  for i,line in enumerate(lines):
   if any(n.lower() in line.lower() for n in needles+string_needles):
    out.extend(f"{j+1}: {lines[j]}" for j in range(max(0,i-2),min(len(lines),i+3)))
    out.append("---")
report="\n".join(out)
Path(sys.argv[2]).write_text(report)
print("Candidate smali classes:",sum(1 for x in out if x.startswith("===== ")))
print(report[:50000])
