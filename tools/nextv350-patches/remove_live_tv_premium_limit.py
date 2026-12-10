#!/usr/bin/env python3
"""Disable only the daily Live TV premium viewing quota in TRAILER 09.

No billing, account, companion-site, manifest, player, trailer, IPTV, TMDB,
EPG, DNS, Xtream or Cloudflare code is changed.
"""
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

def patch_method(text: str, signature: str, replacement: str, locals_count: int, parameter_registers: int) -> str:
    pattern = re.compile(
        r"(?m)^(\.method [^\\n]*" + re.escape(signature) +
        r"\\n)(.*?)(^\.end method\\s*$)",
        re.S | re.M,
    )
    matches = list(pattern.finditer(text))
    if len(matches) != 1:
        raise SystemExit(f"Expected exactly one {signature} in {path}; found {len(matches)}")
    match = matches[0]
    body = match.group(2)
    reg = re.search(r"(?m)^\\s*\.(locals|registers) (\\d+)\\s*$", body)
    if not reg:
        raise SystemExit(f"Register declaration missing in {signature}")
    # Normalize to .locals; the instance parameters remain in p-registers.
    new_body = body[:reg.start()] + f".locals {locals_count}\\n    {replacement}\\n"
    return text[:match.start(2)] + new_body + text[match.end(2):]

# u()J supplies the accumulated viewing time to the premium threshold checks.
# Return zero, leaving all caller/player code intact.
source = patch_method(source, "u()J", "const-wide/16 v0, 0x0\\n    return-wide v0", 2, 1)
# v(J)V persists watch-time increments. Ignore only this quota write.
source = patch_method(source, "v(J)V", "return-void", 0, 3)

path.write_text(source, encoding="utf-8")

# Guard that the only modified file is the quota preference implementation.
print(f"Patched only daily Live TV quota methods in {path.relative_to(root)}")
print("u()J now returns 0; v(J)V no longer persists quota increments.")
print("No manifest, billing, account, companion, player or playback files changed.")
