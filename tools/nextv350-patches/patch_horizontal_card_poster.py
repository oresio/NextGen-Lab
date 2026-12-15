#!/usr/bin/env python3
from pathlib import Path
import sys

root = Path(sys.argv[1])
matches = list(root.glob("smali*/ge/t.smali"))
if len(matches) != 1:
    raise SystemExit(f"Expected one ge/t.smali, found {len(matches)}")
path = matches[0]
lines = path.read_text(encoding="utf-8").splitlines()

def find_calls(token):
    return [i for i, line in enumerate(lines) if token in line]

poster_calls = find_calls("invoke-static {v6, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;")
backdrop_calls = find_calls("invoke-static {v13, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;")
if len(poster_calls) != 1 or len(backdrop_calls) != 1:
    raise SystemExit(f"Unexpected selector call counts: poster={len(poster_calls)}, backdrop={len(backdrop_calls)}")

def nearest_const(call_index):
    for i in range(call_index - 1, max(-1, call_index - 8), -1):
        if lines[i].strip().startswith("const/4 v7,"):
            return i
    raise SystemExit(f"Could not find v7 boolean setup before line {call_index + 1}")

poster_const = nearest_const(poster_calls[0])
backdrop_const = nearest_const(backdrop_calls[0])
if lines[poster_const].strip() != "const/4 v7, 0x0":
    raise SystemExit(f"Poster selector was not false as expected: {lines[poster_const].strip()}")
if lines[backdrop_const].strip() != "const/4 v7, 0x0":
    raise SystemExit(f"Backdrop selector did not start false as expected: {lines[backdrop_const].strip()}")

# Change the poster selector to true, then explicitly restore false before backdrop.
lines[poster_const] = lines[poster_const].replace("0x0", "0x1")
backdrop_calls = [i for i, line in enumerate(lines) if "invoke-static {v13, v7}, Lge/L;->c(" in line]
backdrop_const = nearest_const(backdrop_calls[0])
if lines[backdrop_const].strip() != "const/4 v7, 0x0":
    lines.insert(backdrop_calls[0], "    const/4 v7, 0x0")

updated = "\n".join(lines) + "\n"
path.write_text(updated, encoding="utf-8")

# Re-read and verify each call's effective boolean independently.
check = path.read_text(encoding="utf-8").splitlines()
def check_const(token):
    calls = [i for i, line in enumerate(check) if token in line]
    if len(calls) != 1:
        raise SystemExit(f"Verification failed for {token}: {len(calls)} calls")
    for i in range(calls[0] - 1, max(-1, calls[0] - 8), -1):
        if check[i].strip().startswith("const/4 v7,"):
            return check[i].strip()
    raise SystemExit(f"No v7 setup found for {token}")

assert check_const("invoke-static {v6, v7}, Lge/L;->c(") == "const/4 v7, 0x1"
assert check_const("invoke-static {v13, v7}, Lge/L;->c(") == "const/4 v7, 0x0"
print("Verified: movie poster selector false -> true; backdrop remains false; no other selector changed.")
