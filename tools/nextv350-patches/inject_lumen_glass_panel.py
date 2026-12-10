#!/usr/bin/env python3
"""Inject the Lumen glass panel into TrailerBannerView's constructor only.

No trailer playback methods, extractor classes, Media3 classes, or other
app.nextv.trailer classes are modified.
"""
from pathlib import Path
import re, sys, hashlib

root = Path(sys.argv[1])
candidates = []
for folder in sorted(root.glob("smali*")):
    p = folder / "app/nextv/trailer/TrailerBannerView.smali"
    if p.exists():
        candidates.append(p)
if len(candidates) != 1:
    raise SystemExit(f"Expected exactly one TrailerBannerView.smali, found {len(candidates)}")
path = candidates[0]
text = path.read_text(encoding="utf-8")
if "Lapp/nextv/ui/LumenGlassPanel;" in text:
    raise SystemExit("Glass panel already injected; refusing duplicate patch")

# Isolate the constructor that accepts Context, String, Object, String.
sig = ".method public constructor <init>(Landroid/content/Context;Ljava/lang/String;Ljava/lang/Object;Ljava/lang/String;)V"
start = text.find(sig)
if start < 0:
    raise SystemExit("Expected TrailerBannerView constructor signature not found")
end = text.find(".end method", start)
if end < 0:
    raise SystemExit("Constructor end marker missing")
method = text[start:end]
locals_match = re.search(r"(?m)^\s*\.locals\s+(\d+)\s*$", method)
if not locals_match:
    raise SystemExit("Constructor does not use .locals; refusing unsafe register allocation")
old_locals = int(locals_match.group(1))
new_locals = old_locals + 4
method = method[:locals_match.start(1)] + str(new_locals) + method[locals_match.end(1):]
v0, v1, v2, v3 = [f"v{old_locals+i}" for i in range(4)]

# Inject immediately before the existing setBackdrop call, after the viewport,
# poster and gradient have been initialized. p1 is the constructor Context.
anchor = re.search(r"(?m)^\s*invoke-virtual \{p0, [^}]+\}, Lapp/nextv/trailer/TrailerBannerView;->setBackdrop\(Ljava/lang/String;\)V\s*$", method)
if not anchor:
    raise SystemExit("Could not locate constructor setBackdrop call; refusing to guess insertion point")
block = f"""
    # Lumen glass banner overlay only; playback code remains untouched.
    new-instance {v0}, Lapp/nextv/ui/LumenGlassPanel;
    invoke-direct {{{v0}, p1}}, Lapp/nextv/ui/LumenGlassPanel;-><init>(Landroid/content/Context;)V
    iget-object {v1}, p0, Lapp/nextv/trailer/TrailerBannerView;->viewport:Landroid/widget/FrameLayout;
    new-instance {v2}, Landroid/widget/FrameLayout$LayoutParams;
    const/4 {v3}, -0x1
    invoke-direct {{{v2}, {v3}, {v3}}}, Landroid/widget/FrameLayout$LayoutParams;-><init>(II)V
    invoke-virtual {{{v1}, {v0}, {v2}}}, Landroid/view/ViewGroup;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V
"""
method = method[:anchor.start()] + block + method[anchor.start():]
updated = text[:start] + method + text[end:]
path.write_text(updated, encoding="utf-8")
print("Patched constructor only:", path)
print("Local registers:", old_locals, "->", new_locals)
print("Playback methods were not edited by this patch.")
