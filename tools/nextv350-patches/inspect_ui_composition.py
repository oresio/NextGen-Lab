from pathlib import Path
import sys

root = Path(sys.argv[1])
out = []
targets = ["wc/g.smali", "tc/j.smali"]
for suffix in targets:
    matches = sorted(root.glob("smali*/**/" + suffix))
    if not matches:
        out.append(f"===== {suffix} MISSING =====")
        continue
    for path in matches:
        rel = path.relative_to(root)
        data = path.read_text(encoding="utf-8", errors="replace")
        out.append(f"===== {rel} =====\n{data}")
report = "\n\n".join(out)
Path(sys.argv[2]).write_text(report, encoding="utf-8")
print("Captured exact component sources:")
for suffix in targets:
    matches = sorted(root.glob("smali*/**/" + suffix))
    print(f"{suffix}: {[str(p.relative_to(root)) for p in matches] or 'MISSING'}")
