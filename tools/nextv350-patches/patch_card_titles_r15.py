#!/usr/bin/env python3
"""Preserve TMDB recommendation/similar titles when resolving local VOD records."""

from pathlib import Path
import sys

root = Path(sys.argv[1])

repository = root / "smali/Pd/f.smali"
continuation = root / "smali_classes4/Pd/f$g.smali"
helper = root / "smali_classes4/Qd/CardTitleFallback.smali"

for path in (repository, continuation):
    if not path.is_file():
        raise SystemExit(f"Required class missing: {path.relative_to(root)}")
if helper.exists():
    raise SystemExit("Qd/CardTitleFallback already exists; refusing to overwrite")

# The repository's suspend continuation must retain the original TMDB items,
# because the database lookup suspends before the results are returned.
text = continuation.read_text(encoding="utf-8")
field = ".field public c:I"
if text.count(field) != 1:
    raise SystemExit("Unexpected LPd/f$g continuation layout")
text = text.replace(field, field + "\n.field public d:Ljava/util/List;", 1)
continuation.write_text(text, encoding="utf-8")

text = repository.read_text(encoding="utf-8")
start = text.index(".method public c(Ljava/util/List;Lxf/e;)Ljava/lang/Object;")
end = text.index(".end method", start) + len(".end method")
method = text[start:end]

store = "    :cond_2\n    invoke-static {p2}, Lsf/w;->b(Ljava/lang/Object;)V"
store_replacement = (
    "    :cond_2\n"
    "    iput-object p1, v0, LPd/f$g;->d:Ljava/util/List;\n\n"
    "    invoke-static {p2}, Lsf/w;->b(Ljava/lang/Object;)V"
)
if method.count(store) != 1:
    raise SystemExit("Could not identify initial repository suspension point")
method = method.replace(store, store_replacement, 1)

map_point = "    :goto_1\n    check-cast p2, Ljava/util/List;"
map_replacement = (
    "    :goto_1\n"
    "    check-cast p2, Ljava/util/List;\n\n"
    "    iget-object v2, v0, LPd/f$g;->d:Ljava/util/List;\n"
    "    invoke-static {p2, v2}, LQd/CardTitleFallback;->b(Ljava/util/List;Ljava/util/List;)Ljava/util/List;\n"
    "    move-result-object p2"
)
if method.count(map_point) != 1:
    raise SystemExit("Could not identify repository result mapping point")
method = method.replace(map_point, map_replacement, 1)
text = text[:start] + method + text[end:]
repository.write_text(text, encoding="utf-8")

helper_text = r""".class public final LQd/CardTitleFallback;
.super Ljava/lang/Object;
.source "SourceFile"

.method public static final a(Lmd/f;Ljava/util/List;)Lmd/f;
    .locals 29

    move-object/from16 v14, p0
    move-object/from16 v15, p1
    if-eqz v14, :return_item
    if-eqz v15, :return_item

    invoke-interface {v14}, Lmd/f;->getName()LXc/w;
    move-result-object v0
    if-eqz v0, :return_item

    invoke-static {v0}, LQd/w;->a(LXc/w;)Ljava/lang/String;
    move-result-object v1
    if-eqz v1, :find_item

    invoke-virtual {v1}, Ljava/lang/String;->trim()Ljava/lang/String;
    move-result-object v2
    invoke-virtual {v2}, Ljava/lang/String;->isEmpty()Z
    move-result v2
    if-eqz v2, :return_item

    :find_item
    invoke-interface {v14}, Lgd/a;->a()Lgd/b;
    move-result-object v3

    invoke-interface {v15}, Ljava/util/List;->iterator()Ljava/util/Iterator;
    move-result-object v4

    :item_loop
    invoke-interface {v4}, Ljava/util/Iterator;->hasNext()Z
    move-result v5
    if-eqz v5, :return_item

    invoke-interface {v4}, Ljava/util/Iterator;->next()Ljava/lang/Object;
    move-result-object v5
    check-cast v5, LXc/t;

    invoke-virtual {v5}, LXc/t;->d()LXc/r$b;
    move-result-object v6
    invoke-virtual {v6, v3}, Ljava/lang/Object;->equals(Ljava/lang/Object;)Z
    move-result v6
    if-eqz v6, :item_loop

    invoke-virtual {v5}, LXc/t;->e()Ljava/lang/String;
    move-result-object v7
    if-eqz v7, :item_loop

    invoke-virtual {v7}, Ljava/lang/String;->trim()Ljava/lang/String;
    move-result-object v8
    invoke-virtual {v8}, Ljava/lang/String;->isEmpty()Z
    move-result v8
    if-nez v8, :item_loop

    invoke-virtual {v0}, LXc/w;->d()Ljava/lang/String;
    move-result-object v8

    new-instance v9, LXc/w;
    invoke-direct {v9, v7, v8}, LXc/w;-><init>(Ljava/lang/String;Ljava/lang/String;)V

    instance-of v2, v14, Lmd/c;
    if-eqz v2, :try_series

    check-cast v14, Lmd/c;
    move-object v10, v14
    const/4 v11, 0x0
    const/4 v12, 0x0
    const/4 v13, 0x0
    const/4 v14, 0x0
    move-object v15, v9
    const/16 v16, 0x0
    const/16 v17, 0x0
    const/16 v18, 0x0
    const/16 v19, 0x0
    const/16 v20, 0x0
    const/16 v21, 0x0
    const/16 v22, 0x0
    const/16 v23, 0x0
    const/16 v24, 0x0
    const/16 v25, 0x0
    const/16 v26, 0x0
    const v27, 0xffef
    const/16 v28, 0x0
    invoke-static/range {v10 .. v28}, Lmd/c;->c(Lmd/c;Lgd/b;Lgd/b;LXc/r;Ldh/b;LXc/w;LXc/g;LXc/u;Lmd/h;Ljava/util/Set;ZLmd/k;Lxh/n;Lxh/m;LXc/l;Lmd/b;Ljava/util/Set;ILjava/lang/Object;)Lmd/c;
    move-result-object v2
    return-object v2

    :try_series
    instance-of v2, v14, Lmd/d;
    if-eqz v2, :return_item

    check-cast v14, Lmd/d;
    move-object v10, v14
    const/4 v11, 0x0
    const/4 v12, 0x0
    const/4 v13, 0x0
    const/4 v14, 0x0
    move-object v15, v9
    const/16 v16, 0x0
    const/16 v17, 0x0
    const/16 v18, 0x0
    const/16 v19, 0x0
    const/16 v20, 0x0
    const/16 v21, 0x0
    const/16 v22, 0x0
    const/16 v23, 0x0
    const/16 v24, 0x0
    const/16 v25, 0x0
    const/16 v26, 0x0
    const v27, 0xffef
    const/16 v28, 0x0
    invoke-static/range {v10 .. v28}, Lmd/d;->c(Lmd/d;Lgd/b;Lgd/b;LXc/r;Ldh/b;LXc/w;LXc/g;LXc/u;Lmd/h;Ljava/util/Set;ZLmd/k;Lxh/n;Lxh/m;Lmd/b;LXc/l;Ljava/util/List;ILjava/lang/Object;)Lmd/d;
    move-result-object v2
    return-object v2

    :return_item
    return-object v14
.end method

.method public static final b(Ljava/util/List;Ljava/util/List;)Ljava/util/List;
    .locals 4

    new-instance v0, Ljava/util/ArrayList;
    invoke-direct {v0}, Ljava/util/ArrayList;-><init>()V

    if-eqz p0, :return_list

    invoke-interface {p0}, Ljava/util/List;->iterator()Ljava/util/Iterator;
    move-result-object v1

    :result_loop
    invoke-interface {v1}, Ljava/util/Iterator;->hasNext()Z
    move-result v2
    if-eqz v2, :return_list

    invoke-interface {v1}, Ljava/util/Iterator;->next()Ljava/lang/Object;
    move-result-object v2
    if-eqz v2, :append_item

    check-cast v2, Lmd/f;
    invoke-static {v2, p1}, LQd/CardTitleFallback;->a(Lmd/f;Ljava/util/List;)Lmd/f;
    move-result-object v2

    :append_item
    invoke-interface {v0, v2}, Ljava/util/Collection;->add(Ljava/lang/Object;)Z
    goto :result_loop

    :return_list
    return-object v0
.end method
"""
helper.write_text(helper_text, encoding="utf-8")

# Static checks: both result types, original TMDB title getter, and central repository hook.
repo_text = repository.read_text(encoding="utf-8")
cont_text = continuation.read_text(encoding="utf-8")
checks = [
    "LQd/CardTitleFallback;->b(Ljava/util/List;Ljava/util/List;)Ljava/util/List;",
    "LPd/f$g;->d:Ljava/util/List;",
]
for token in checks:
    if token not in repo_text:
        raise SystemExit(f"Repository hook missing: {token}")
if "LXc/t;->e()Ljava/lang/String;" not in helper_text:
    raise SystemExit("TMDB title getter missing")
if "md/c;->c(" not in helper_text or "md/d;->c(" not in helper_text:
    raise SystemExit("Movie/series copy fallback missing")
if ".field public d:Ljava/util/List;" not in cont_text:
    raise SystemExit("Continuation storage field missing")
print("OK: central repository now preserves TMDB title as fallback for movie and series cards")
