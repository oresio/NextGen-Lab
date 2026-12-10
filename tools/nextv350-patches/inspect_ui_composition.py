from pathlib import Path
import sys

root = Path(sys.argv[1])
out = []
targets = ["smali/wc/g.smali", "smali/tc/j.smali"]
for rel in targets:
    path = root / rel
    if path.exists():
        data = path.read_text(encoding="utf-8", errors="replace")
        out.append(f"===== {rel} =====\n{data}")
    else:
        out.append(f"===== {rel} MISSING =====")
report = "\n\n".join(out)
Path(sys.argv[2]).write_text(report, encoding="utf-8")
print("Captured exact component sources:")
for rel in targets:
    path = root / rel
    print(f"{rel}: {path.stat().st_size if path.exists() else 'MISSING'} bytes")
