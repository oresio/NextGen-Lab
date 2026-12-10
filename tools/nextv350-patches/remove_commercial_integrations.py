#!/usr/bin/env python3
"""Remove TRAILER 09's external companion hand-off and store billing declarations.

This patch deliberately leaves IPTV/Xtream, TMDB, EPG, Cloudflare, Firebase,
DNS, player and trailer code untouched.
"""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

root = Path(sys.argv[1])
android = "{http://schemas.android.com/apk/res/android}"
manifest = root / "AndroidManifest.xml"
if not manifest.is_file():
    raise SystemExit("Decoded AndroidManifest.xml not found")

# The actual TRAILER 09 app-owned hand-off is in Ga/c$c$a.smali.
auth_url = "https://companion.nextv.fr/auth"
matches = []
for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for file in smali_root.rglob("*.smali"):
        lines = file.read_text(encoding="utf-8", errors="replace").splitlines(keepends=True)
        i = 0
        while i < len(lines):
            line = lines[i]
            if auth_url not in line:
                i += 1
                continue
            import re
            m = re.search(r'const-string(?:/jumbo)?\s+(v\d+),\s*"https://companion\.nextv\.fr/auth"', line)
            if not m:
                raise SystemExit("Companion URL found in unexpected instruction: " + str(file))
            reg = m.group(1)
            call = None
            for j in range(i + 1, min(len(lines), i + 20)):
                if "invoke-interface" in lines[j] and re.search(r"\b" + re.escape(reg) + r"\b", lines[j]) and "LU0/E1;->a(Ljava/lang/String;)V" in lines[j]:
                    call = j
                    break
            if call is None:
                raise SystemExit("Could not identify exact companion browser hand-off in " + str(file))
            matches.append((file, i, call, lines))
            i = call + 1

if len(matches) != 1:
    raise SystemExit("Expected exactly one companion browser hand-off; found " + str(len(matches)))
file, start, end, lines = matches[0]
del lines[start:end + 1]
file.write_text("".join(lines), encoding="utf-8")

# Remove only store-billing declarations. Firebase Auth and operational services stay.
ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
tree = ET.parse(manifest)
doc = tree.getroot()
removed_permissions = []
for node in list(doc):
    if node.tag.endswith("uses-permission"):
        name = node.attrib.get(android + "name", "")
        if name in {"com.android.vendor.BILLING", "com.android.vending.BILLING"}:
            doc.remove(node)
            removed_permissions.append(name)
    elif node.tag.endswith("queries"):
        for child in list(node):
            actions = [x.attrib.get(android + "name", "") for x in child.iter() if x.tag.endswith("action")]
            if any("billing" in action.lower() for action in actions):
                node.remove(child)

application = next((x for x in list(doc) if x.tag.endswith("application")), None)
if application is None:
    raise SystemExit("Manifest application node not found")

commercial_components = {
    "com.revenuecat.purchases.kmp.di.PurchasesInitializer",
    "com.revenuecat.purchases.ui.revenuecatui.activity.PaywallActivity",
    "com.revenuecat.purchases.amazon.purchasing.ProxyAmazonBillingActivity",
    "com.android.billingclient.api.ProxyBillingActivity",
    "com.android.billingclient.api.ProxyBillingActivityV2",
    "com.amazon.device.iap.ResponseReceiver",
}
removed_components = set()
# RevenueCat's AndroidX Startup initializer is nested inside InitializationProvider.
for parent in doc.iter():
    for node in list(parent):
        name = node.attrib.get(android + "name", "")
        if name in commercial_components:
            parent.remove(node)
            removed_components.add(name)
        elif node.tag.endswith("meta-data") and name == "com.google.android.play.billingclient.version":
            parent.remove(node)
            removed_components.add(name)

missing = commercial_components - removed_components
if missing:
    raise SystemExit("Expected billing components not found: " + ", ".join(sorted(missing)))
if set(removed_permissions) != {"com.android.vendor.BILLING", "com.android.vending.BILLING"}:
    raise SystemExit("Expected both billing permissions; found " + repr(removed_permissions))

tree.write(manifest, encoding="utf-8", xml_declaration=True)

# Hard guards: no companion hand-off or billing declarations remain.
for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for smali in smali_root.rglob("*.smali"):
        if auth_url in smali.read_text(encoding="utf-8", errors="replace"):
            raise SystemExit("Companion auth URL remains in " + str(smali))
manifest_text = manifest.read_text(encoding="utf-8")
for token in commercial_components | {
    "com.android.vending.BILLING",
    "com.android.vendor.BILLING",
    "com.google.android.play.billingclient.version",
}:
    if token in manifest_text:
        raise SystemExit("Commercial manifest residue: " + token)

print("Removed the companion.nextv.fr/auth browser hand-off.")
print("Removed RevenueCat, Google Play Billing and Amazon IAP manifest declarations.")
print("Preserved Firebase and all operational IPTV/Xtream, TMDB, EPG, Cloudflare, DNS and playback code.")
