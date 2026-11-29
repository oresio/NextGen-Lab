#!/usr/bin/env python3
"""Insert the trailer as a LazyColumn item after the complete VOD details header."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_detail_trailer.py DECODED_APK_DIR")

root = Path(sys.argv[1])
target = root / "smali" / "Kb" / "k$b.smali"
if not target.exists():
    raise SystemExit(f"VOD details LazyColumn content not found: {target}")

text = target.read_text(encoding="utf-8")
header_call = (
    "    invoke-interface {p1, v1, v1, v0}, "
    "LH/w;->a(Ljava/lang/Object;Ljava/lang/Object;Lkotlin/jvm/functions/Function3;)V"
)
if text.count(header_call) != 1:
    raise SystemExit(
        "expected exactly one VodDetailsHeader LazyColumn item; "
        f"found {text.count(header_call)}"
    )
if "TrailerInline" in text or "TrailerCompose;->lazyItem" in text:
    raise SystemExit("trailer LazyColumn item already present; refusing duplicate patch")

inject = header_call + """
    
    # Trailer is a separate LazyColumn item, after VodDetailsHeader has rendered
    # the clearlogo, backdrop/banner, synopsis and metadata.
    invoke-static {p0}, Lapp/nextv/trailer/TrailerCompose;->lazyItem(Ljava/lang/Object;)Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Lkotlin/jvm/functions/Function3;

    const v1, 0x2a5c1f
    const/4 v2, 0x1
    invoke-static {v1, v2, v0}, Lp0/d;->c(IZLjava/lang/Object;)Lp0/b;
    move-result-object v0
    const-string v1, "TrailerInline"
    invoke-interface {p1, v1, v1, v0}, LH/w;->a(Ljava/lang/Object;Ljava/lang/Object;Lkotlin/jvm/functions/Function3;)V
"""
text = text.replace(header_call, inject, 1)
target.write_text(text, encoding="utf-8")
print("Inserted TrailerInline after the complete VodDetailsHeader LazyColumn item.")
