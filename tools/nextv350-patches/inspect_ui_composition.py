from pathlib import Path
import re,sys
root=Path(sys.argv[1]); out=[]
for pkg in ["wc","tc","x","y"]:
 base=root/"smali"/pkg
 if not base.exists(): continue
 for p in sorted(base.rglob("*.smali")):
  s=p.read_text(errors="replace")
  out.append("\\n===== "+str(p.relative_to(root))+" =====")
  for m in re.finditer(r"(?m)^\\.method .*?$",s):
   e=s.find(".end method",m.start())
   body=s[m.start():e+11]
   sig=m.group(0)
   if pkg in ("wc","tc") or any(k in body for k in ["Landroidx/compose/material","Landroidx/compose/ui/draw","Landroidx/compose/ui/graphics","Lx/k;->a(","Lh0/l;"]):
    out.append(sig)
    if any(k in body for k in ["Lx/k;->a(","Landroidx/compose/material","Landroidx/compose/ui/draw","Landroidx/compose/ui/graphics"]):
     out.append(body[:16000])
Path(sys.argv[2]).write_text("\\n".join(out))
print("report chars",sum(map(len,out)))
