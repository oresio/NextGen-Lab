#!/usr/bin/env python3
from pathlib import Path
import sys

# r11 horizontal movie cards: enable language-aware poster selection only.
root = Path(sys.argv[1])
matches = list(root.glob("smali*/ge/t.smali"))
if len(matches) != 1:
    raise SystemExit(f"Expected one ge/t.smali, found {len(matches)}")
path = matches[0]
lines = path.read_text(encoding="utf-8").splitlines()

poster_token = "invoke-static {v6, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;"
backdrop_token = "invoke-static {v13, v7}, Lge/L;->c(Ljava/util/List;Z)Ljava/lang/String;"
poster_calls = [i for i, line in enumerate(lines) if poster_token in line]
backdrop_calls = [i for i, line in enumerate(lines) if backdrop_token in line]
if len(poster_calls) != 1 or len(backdrop_calls) != 1:
    raise SystemExit(f"Unexpected selector call counts: poster={len(poster_calls)}, backdrop={len(backdrop_calls)}")

def nearest_const(call_index):
    for i in range(call_index - 1, max(-1, call_index - 8), -1):
        if lines[i].strip().startswith("const/4 v7,"):
            return i
    raise SystemExit(f"Could not find v7 boolean setup before line {call_index + 1}")

poster_const = nearest_const(poster_calls[0])
if lines[poster_const].strip() != "const/4 v7, 0x0":
    raise SystemExit(f"Poster selector was not false as expected: {lines[poster_const].strip()}")

# Only the poster gets true. Restore false immediately before the backdrop selector,
# because the original code reuses the same v7 register for both calls.
lines[poster_const] = lines[poster_const].replace("0x0", "0x1")
backdrop_index = next(i for i, line in enumerate(lines) if backdrop_token in line)
lines.insert(backdrop_index, "    const/4 v7, 0x0")

path.write_text("\n".join(lines) + "\n", encoding="utf-8")

check = path.read_text(encoding="utf-8").splitlines()
def effective_bool(token):
    calls = [i for i, line in enumerate(check) if token in line]
    if len(calls) != 1:
        raise SystemExit(f"Verification failed for {token}: {len(calls)} calls")
    for i in range(calls[0] - 1, max(-1, calls[0] - 8), -1):
        if check[i].strip().startswith("const/4 v7,"):
            return check[i].strip()
    raise SystemExit(f"No v7 setup found for {token}")

assert effective_bool(poster_token) == "const/4 v7, 0x1"
assert effective_bool(backdrop_token) == "const/4 v7, 0x0"
print("Verified: movie poster selector false -> true; backdrop remains false; series selectors unchanged.")
