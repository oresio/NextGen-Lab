from pathlib import Path
import sys
root=Path(sys.argv[1]); out=[]
for rel in ["smali/wc/g.smali","smali/tc/j.smali"]:
 p=root/rel
 if p.exists():
  data=p.read_text(errors="replace")
  out.append("===== "+rel+" =====\\n"+data)
Path(sys.argv[2]).write_text("\\n".join(out))
print("Captured exact smali sources:", [(x, (root/x).stat().st_size) for x in ["smali/wc/g.smali","smali/tc/j.smali"] if (root/x).exists()])
