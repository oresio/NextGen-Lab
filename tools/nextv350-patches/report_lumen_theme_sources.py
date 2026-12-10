#!/usr/bin/env python3
from pathlib import Path
import re,sys
root=Path(sys.argv[1]); out=Path(sys.argv[2])
targets=["smali/gc/b.smali","smali/Ua/a.smali","smali/T/K.smali","smali/B0/t0.smali","smali/wc/g.smali","smali/tc/j.smali"]
parts=["LUMEN TARGETED UI SOURCE REPORT"]
for rel in targets:
 p=root/rel
 if p.exists():
  parts += ["\n===== "+rel+" =====",p.read_text(encoding="utf-8",errors="ignore")]
# Find application-owned smali files (exclude third-party namespaces) with literal ARGB color constants.
pat=re.compile(r'const-wide(?:/high16)?\s+[^,]+,\s*(?:-?0x[0-9a-fA-F]{7,16})')
skip=("androidx/","com/google/","com/amazon/","kotlin/","kotlinx/","org/","okhttp3/","retrofit2/","android/","java/")
hits=[]
for base in root.glob("smali*"):
 for p in base.rglob("*.smali"):
  rel=p.relative_to(root).as_posix()
  if any(x in rel for x in skip): continue
  try: lines=p.read_text(encoding="utf-8",errors="ignore").splitlines()
  except: continue
  matches=[(i,l) for i,l in enumerate(lines) if pat.search(l)]
  if matches:
   hits.append((rel,lines,matches))
parts.append("\n===== APP-OWNED COLOR CONSTANT LOCATIONS =====")
for rel,lines,matches in hits:
 parts.append("\n--- "+rel+" ("+str(len(matches))+" constants) ---")
 for i,l in matches:
  lo=max(0,i-5); hi=min(len(lines),i+6)
  parts.extend(f"{n+1}: {lines[n]}" for n in range(lo,hi))
out.write_text("\n".join(parts),encoding="utf-8")
print("Wrote",out,"with",len(hits),"app-owned files containing color-like constants")
