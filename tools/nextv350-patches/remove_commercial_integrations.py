#!/usr/bin/env python3
"""Remove NexTv's external commercial entitlement and companion-auth integrations.

This is a source-level patch for the decoded TRAILER 03 APK used to assemble
TRAILER 09. It does not touch IPTV/Xtream, TMDB, EPG, Cloudflare or playback.
"""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

root = Path(sys.argv[1])
android = "{http://schemas.android.com/apk/res/android}"
manifest = root / "AndroidManifest.xml"
if not manifest.is_file():
    raise SystemExit("Decoded AndroidManifest.xml not found")

# Replace the old RevenueCat-backed service with a local, no-purchase service.
roots = sorted(p for p in root.glob("smali*") if p.is_dir())
candidates = [p / "p119fe/a.smali" for p in roots if (p / "p119fe/a.smali").is_file()]
if len(candidates) != 1:
    raise SystemExit("Expected exactly one p119fe/a.smali")
service = candidates[0]
src = service.read_text(encoding="utf-8")

def replace_method(source: str, pattern: str, replacement: str, label: str) -> str:
    matches = list(re.finditer(pattern, source, re.MULTILINE | re.DOTALL))
    if len(matches) != 1:
        raise SystemExit(f"Expected one {label}; found {len(matches)}")
    m = matches[0]
    return source[:m.start()] + replacement + source[m.end():]

# Keep the DI contract, but do not construct/configure RevenueCat.
src = replace_method(
    src,
    r"^\.method public constructor <init>\(Lp318pe/c;LBd/a;Lp437vd/b;\)V\n.*?^\.end method\s*$",
    """.method public constructor <init>(Lp318pe/c;LBd/a;Lp437vd/b;)V
    .locals 1
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    const/4 v0, 0x0
    iput-object v0, p0, Lp119fe/a;->f39537a:Lp318pe/c;
    iput-object v0, p0, Lp119fe/a;->f39538b:LBd/a;
    iput-object v0, p0, Lp119fe/a;->f39539c:Lp437vd/b;
    iput-object v0, p0, Lp119fe/a;->f39540d:LI8/PurchasesConfiguration;
    iput-object v0, p0, Lp119fe/a;->f39541e:LI8/h;
    return-void
.end method""",
    "RevenueCat service constructor",
)

# a(): no-op initialization; b(): no store offerings; c(): local unrestricted
# entitlement state; d(): no-op restore; e(): canceled purchase (no store call).
patches = [
    (
        r"^\.method public final a\(Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final a(Lp479xf/e;)Ljava/lang/Object;
    .locals 1
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method""",
        "purchase initialization",
    ),
    (
        r"^\.method public final b\(Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final b(Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Ljava/util/ArrayList;
    invoke-direct {v0}, Ljava/util/ArrayList;-><init>()V
    new-instance v1, Lp417ud/a$c;
    invoke-direct {v1, v0}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v1
.end method""",
        "store offerings",
    ),
    (
        r"^\.method public final c\(Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final c(Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Lp417ud/a$c;
    sget-object v1, Ld/c$b;->f13088a:Ld/c$b;
    invoke-direct {v0, v1}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v0
.end method""",
        "external entitlement lookup",
    ),
    (
        r"^\.method public final d\(Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final d(Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Lp417ud/a$c;
    sget-object v1, Ld/d$b;->f13090a:Ld/d$b;
    invoke-direct {v0, v1}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v0
.end method""",
        "purchase restore",
    ),
    (
        r"^\.method public final e\(Lp277nd/u;Lp196jd/a;Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final e(Lp277nd/u;Lp196jd/a;Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Lp417ud/a$c;
    sget-object v1, Ld/d$a;->f13089a:Ld/d$a;
    invoke-direct {v0, v1}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v0
.end method""",
        "store purchase",
    ),
    (
        r"^\.method public final i\(Lp479xf/e;\)Ljava/lang/Object;\n.*?^\.end method\s*$",
        """.method public final i(Lp479xf/e;)Ljava/lang/Object;
    .locals 2
    new-instance v0, Lp417ud/a$c;
    sget-object v1, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
    invoke-direct {v0, v1}, Lp417ud/a$c;-><init>(Ljava/lang/Object;)V
    return-object v0
.end method""",
        "remote purchase validation",
    ),
    (
        r"^\.method public final l\(\)LI8/h;\n.*?^\.end method\s*$",
        """.method public final l()LI8/h;
    .locals 1
    const/4 v0, 0x0
    return-object v0
.end method""",
        "RevenueCat SDK accessor",
    ),
]
for pattern, replacement, label in patches:
    src = replace_method(src, pattern, replacement, label)
service.write_text(src, encoding="utf-8")

# Remove the explicit companion website browser hand-off.
auth_url = "https://companion.nextv.fr/auth"
removed = 0
for smali_root in roots:
    for file in smali_root.rglob("*.smali"):
        data = file.read_text(encoding="utf-8", errors="replace")
        if auth_url not in data:
            continue
        lines = data.splitlines(keepends=True)
        out, i = [], 0
        while i < len(lines):
            m = re.search(r'const-string(?:/jumbo)?\s+(v\d+),\s*"https://companion\.nextv\.fr/auth"', lines[i])
            if not m:
                out.append(lines[i])
                i += 1
                continue
            reg = m.group(1)
            j, call = i + 1, None
            while j < len(lines) and not lines[j].lstrip().startswith(".end method"):
                if "invoke-" in lines[j] and re.search(r"\b" + re.escape(reg) + r"\b", lines[j]) and "(Ljava/lang/String;)V" in lines[j]:
                    call = j
                    break
                j += 1
            if call is None:
                raise SystemExit("Could not identify companion auth launcher in " + str(file))
            removed += 1
            i = call + 1
        file.write_text("".join(out), encoding="utf-8")
if removed != 1:
    raise SystemExit("Expected one companion auth hand-off; removed " + str(removed))

# Remove billing, store and RevenueCat components/permissions from the manifest.
ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
tree = ET.parse(manifest)
doc = tree.getroot()
for node in list(doc):
    if node.tag.endswith("uses-permission"):
        name = node.attrib.get(android + "name", "")
        if name in {"com.android.vendor.BILLING", "com.android.vending.BILLING"}:
            doc.remove(node)
    if node.tag.endswith("queries"):
        for intent in list(node):
            actions = [x.attrib.get(android + "name", "") for x in intent.iter() if x.tag.endswith("action")]
            if any("billing" in a.lower() for a in actions):
                node.remove(intent)

application = next((x for x in list(doc) if x.tag.endswith("application")), None)
if application is None:
    raise SystemExit("Manifest application node not found")
removed_components = []
blocked_names = {
    "com.revenuecat.purchases.kmp.di.PurchasesInitializer",
    "com.revenuecat.purchases.ui.revenuecatui.activity.PaywallActivity",
    "com.revenuecat.purchases.amazon.purchasing.ProxyAmazonBillingActivity",
    "com.android.billingclient.api.ProxyBillingActivity",
    "com.android.billingclient.api.ProxyBillingActivityV2",
    "com.amazon.device.iap.ResponseReceiver",
}
for node in list(application):
    name = node.attrib.get(android + "name", "")
    if name in blocked_names:
        application.remove(node)
        removed_components.append(name)
    if node.tag.endswith("meta-data") and name == "com.google.android.play.billingclient.version":
        application.remove(node)
        removed_components.append(name)
if not blocked_names.issubset(set(removed_components)):
    missing = sorted(blocked_names - set(removed_components))
    raise SystemExit("Expected commercial manifest entries not found: " + repr(missing))
tree.write(manifest, encoding="utf-8", xml_declaration=True)

# Guard against accidental removal of functional services.
for file in roots:
    pass
manifest_text = manifest.read_text(encoding="utf-8")
for forbidden in ("com.revenuecat.purchases.kmp.di.PurchasesInitializer",
                  "com.android.billingclient.api.ProxyBillingActivity",
                  "com.amazon.device.iap.ResponseReceiver",
                  "com.android.vending.BILLING"):
    if forbidden in manifest_text:
        raise SystemExit("Commercial manifest residue: " + forbidden)

print("Removed RevenueCat initialization and store billing components.")
print("Replaced external purchase/entitlement calls with a local no-store service.")
print("Removed companion auth browser hand-off.")
print("Kept IPTV/Xtream, TMDB, EPG, Cloudflare and player integrations unchanged.")
