#!/usr/bin/env python3
"""Disable the daily Live TV quota and hide only its limit-related notices."""
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
candidates = []
for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for path in smali_root.rglob("*.smali"):
        source = path.read_text(encoding="utf-8", errors="replace")
        if '"l_i_e_d"' in source and '"c_l_t_w_t"' in source:
            candidates.append((path, source))

if len(candidates) != 1:
    raise SystemExit(
        "Expected exactly one class containing both Live TV quota storage keys; "
        f"found {len(candidates)}"
    )

path, source = candidates[0]

def patch_method(text: str, signature: str, replacement: str, locals_count: int) -> str:
    pattern = re.compile(
        r"(?m)^(\.method [^\n]*" + re.escape(signature) +
        r"\n)(.*?)(^\.end method\s*$)",
        re.S | re.M,
    )
    matches = list(pattern.finditer(text))
    if len(matches) != 1:
        raise SystemExit(f"Expected exactly one {signature} in {path}; found {len(matches)}")
    match = matches[0]
    body = match.group(2)
    reg = re.search(r"(?m)^\s*\.(locals|registers) \d+\s*$", body)
    if not reg:
        raise SystemExit(f"Register declaration missing in {signature}")
    new_body = body[:reg.start()] + f".locals {locals_count}\n    {replacement}\n"
    return text[:match.start(2)] + new_body + text[match.end(2):]

source = patch_method(source, "u()J", "const-wide/16 v0, 0x0\n    return-wide v0", 2)
source = patch_method(source, "v(J)V", "return-void", 0)
path.write_text(source, encoding="utf-8")
print(f"Patched daily quota methods in {path.relative_to(root)}")

# Compose Multiplatform string tables are UTF-8 text files with Base64 values.
# Keep each resource key/entry intact, but blank only the three quota notices.
notice_keys = {
    "live_tv_warning_premium",
    "snack_message_premium_livetv_exceed",
    "live_tv_full_screen_premium",
}
changed = {key: 0 for key in notice_keys}
resource_root = root / "assets" / "composeResources"
for cvr in resource_root.rglob("strings.commonMain.cvr"):
    lines = cvr.read_text(encoding="utf-8").splitlines()
    out = []
    touched = False
    for line in lines:
        parts = line.split("|", 2)
        if len(parts) == 3 and parts[0] == "string" and parts[1] in notice_keys:
            changed[parts[1]] += 1
            out.append(parts[0] + "|" + parts[1] + "|")
            touched = True
        else:
            out.append(line)
    if touched:
        cvr.write_text("\n".join(out) + "\n", encoding="utf-8")

missing = [key for key, count in changed.items() if count == 0]
if missing:
    raise SystemExit("Quota notice resources not found: " + ", ".join(missing))
print("Blanked only limit notices across locales: " + ", ".join(f"{k}={v}" for k, v in changed.items()))
