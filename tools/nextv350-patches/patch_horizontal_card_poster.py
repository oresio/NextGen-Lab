#!/usr/bin/env python3
from pathlib import Path
import re, sys

root = Path(sys.argv[1])
matches = list(root.glob("smali*/ge/t.smali"))
if len(matches) != 1:
    raise SystemExit(f"Expected one ge/t.smali, found {len(matches)}")
path = matches[0]
text = path.read_text(encoding="utf-8")

# Target only the second selection from ge/n.d(): the non-localized poster
# passed as the second LXc/u constructor argument. Leave backdrop selection alone.
pattern = re.compile(
    r"(invoke-virtual \{v1\}, Lge/n;->d\(\)Ljava/util/List;\n"
    r"\s*\.line \d+\n\s*\.line \d+\n\s*\.line \d+\n"
    r"\s*move-result-object v6\n"
    r"\s*\.line \d+\n\s*\.line \d+\n\s*\.line \d+\n"
    r"\s*)const/4 v7, 0x0(\n\s*\.line \d+\n\s*invoke-static \{v6, v7\}, Lge/L;->c\(Ljava/util/List;Z\)Ljava/lang/String;)"
)
updated, count = pattern.subn(r"\1const/4 v7, 0x1\2", text)
if count != 1:
    raise SystemExit(f"Expected exactly one horizontal/movie poster selector to change; found {count}")
path.write_text(updated, encoding="utf-8")

# Verify the targeted call is now true and the separate backdrop call remains false.
assert "const/4 v7, 0x1\n\n    .line 325\n    invoke-static {v6, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;" in updated
assert "const/4 v7, 0x1\n\n    .line 341\n    invoke-static {v13, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;" in updated
print("Patched only the movie poster selector: false -> true. Backdrop and series selectors unchanged.")
