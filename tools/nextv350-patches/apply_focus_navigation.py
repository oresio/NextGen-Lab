#!/usr/bin/env python3
"""Apply NexTv 3.5.0 focus-navigation patch to apktool-decoded Smali."""
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
target = root / "smali/Fb/y$a.smali"
if not target.is_file():
    raise SystemExit(f"Missing target Smali file: {target}")

src = target.read_text(encoding="utf-8")
pattern = re.compile(
    r'(    invoke-static \{v1, v6, v3, v7, v5\}, '
    r'Landroidx/compose/foundation/d;->c\(Landroidx/compose/ui/e;ZLD/l;ILjava/lang/Object;\)Landroidx/compose/ui/e;\s*'
    r'(?:\.line \d+\s*)*'
    r'    move-result-object v1\s*'
    r'(?:\.line \d+\s*)*)',
    re.MULTILINE,
)
matches = list(pattern.finditer(src))
if len(matches) != 1:
    raise SystemExit(f"Expected one focusable() result block, found {len(matches)}")

injection = """    iget-object v3, v0, LFb/y$a;->g:Lkotlin/jvm/functions/Function0;

    new-instance v5, LFb/NexTvFocusNavigate;

    invoke-direct {v5, v3}, LFb/NexTvFocusNavigate;-><init>(Lkotlin/jvm/functions/Function0;)V

    invoke-static {v1, v5}, Landroidx/compose/ui/focus/b;->a(Landroidx/compose/ui/e;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/e;

    move-result-object v1

"""
m = matches[0]
src = src[:m.end()] + injection + src[m.end():]
target.write_text(src, encoding="utf-8")

lambda_file = root / "smali/Fb/NexTvFocusNavigate.smali"
if lambda_file.exists():
    raise SystemExit(f"Refusing to overwrite existing file: {lambda_file}")
lambda_file.write_text(""".class public final synthetic LFb/NexTvFocusNavigate;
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
print("Applied focus navigation callback after the existing focusable modifier.")
