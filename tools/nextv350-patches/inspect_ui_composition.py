from pathlib import Path
import re,sys
root=Path(sys.argv[1]); out=[]
for rel in ["smali/wc/g.smali","smali/tc/j.smali"]:
 p=root/rel
 if not p.exists(): out.append("MISSING "+rel); continue
 s=p.read_text(errors="replace")
 out.append("\\n===== "+rel+" =====")
 for m in re.finditer(r"(?m)^\\.method .*?$",s):
  e=s.find(".end method",m.start())
  body=s[m.start():e+11]
  out.append(body[:30000])
Path(sys.argv[2]).write_text("\\n".join(out))
print("report chars",sum(map(len,out)))
