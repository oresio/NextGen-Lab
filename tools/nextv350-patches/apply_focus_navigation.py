#!/usr/bin/env python3
"""Patch NexTv 3.5.0 so focusing a top navigation item runs its existing navigation action."""
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
target = root / "smali/Fb/y$a.smali"
if not target.is_file():
    raise SystemExit(f"Missing target Smali file: {target}")

src = target.read_text(encoding="utf-8")
# The clickable modifier is the focus target. Compose's onFocusChanged must be
# placed BEFORE it in the modifier chain, not after it.
pattern = re.compile(
    r'(?m)^    invoke-static \{v1, v6, v3, v7, v5\}, '
    r'Landroidx/compose/foundation/d;->c\(Landroidx/compose/ui/e;ZLD/l;ILjava/lang/Object;\)Landroidx/compose/ui/e;'
)
matches = list(pattern.finditer(src))
if len(matches) != 1:
    raise SystemExit(f"Expected exactly one top-nav clickable modifier, found {len(matches)}")
if "LFb/NexTvFocusNavigate;" in src:
    raise SystemExit("Focus callback already present; refusing to apply twice")

injection = """    iget-object v24, v0, LFb/y$a;->g:Lkotlin/jvm/functions/Function0;

    new-instance v25, LFb/NexTvFocusNavigate;

    invoke-direct {v25, v24}, LFb/NexTvFocusNavigate;-><init>(Lkotlin/jvm/functions/Function0;)V

    invoke-static {v1, v25}, Landroidx/compose/ui/focus/b;->a(Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/e;

    move-result-object v1

"""
m = matches[0]
src = src[:m.start()] + injection + src[m.start():]
target.write_text(src, encoding="utf-8")

callback = root / "smali/Fb/NexTvFocusNavigate.smali"
if callback.exists():
    raise SystemExit(f"Refusing to overwrite existing callback: {callback}")
callback.write_text(""".class public final synthetic LFb/NexTvFocusNavigate;
.super Ljava/lang/Object;
.source "SourceFile"

# interfaces
.implements Lkotlin/jvm/functions/Function1;

# instance fields
.field private final synthetic a:Lkotlin/jvm/functions/Function0;

# direct methods
.method public synthetic constructor <init>(Lkotlin/jvm/functions/Function0;)V
    .locals 0
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    iput-object p1, p0, LFb/NexTvFocusNavigate;->a:Lkotlin/jvm/functions/Function0;
    return-void
.end method

# virtual methods
.method public final invoke(Ljava/lang/Object;)Ljava/lang/Object;
    .locals 2
    check-cast p1, Lz0/r;
    invoke-interface {p1}, Lz0/r;->isFocused()Z
    move-result v0
    if-eqz v0, :cond_0
    iget-object v0, p0, LFb/NexTvFocusNavigate;->a:Lkotlin/jvm/functions/Function0;
    invoke-interface {v0}, Lkotlin/jvm/functions/Function0;->invoke()Ljava/lang/Object;
    :cond_0
    sget-object v1, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v1
.end method
""", encoding="utf-8")
print("Inserted onFocusChanged before the top navigation clickable focus target.")
