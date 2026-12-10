from pathlib import Path
import re,sys
root=Path(sys.argv[1])
targets=["wc/g.smali","tc/j.smali"]
out=[]
for rel in targets:
 p=root/"smali"/rel
 if not p.exists():
  out.append("MISSING "+str(p)); continue
 s=p.read_text(errors="replace")
 out.append("===== "+rel+" =====")
 for m in re.finditer(r"(?m)^\.method .*?$",s):
  end=s.find(".end method",m.start())
  body=s[m.start():end+11]
  if rel=="wc/g.smali" and (".method public static final f(" in body or "Lx/k;->a(" in body):
   out.append(body)
  elif rel=="tc/j.smali" and ("ScaffoldBackground" in body or "Lx/k;->a(" in body):
   out.append(body[:50000])
Path(sys.argv[2]).write_text("\n\n".join(out))
print("Wrote report",len("\n".join(out)),"characters")
