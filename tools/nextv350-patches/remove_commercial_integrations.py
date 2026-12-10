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

# The remaining companion domain belongs only to the obsolete TV activation
# code flow (page=initTv). Keep its URI structure local so it cannot contact
# the former companion website.
helper_candidates = list(root.glob("smali*/vd/b.smali"))
if len(helper_candidates) != 1:
    raise SystemExit("Expected one companion TV activation helper; found " + str(len(helper_candidates)))
helper = helper_candidates[0]
helper_text = helper.read_text(encoding="utf-8")
if helper_text.count("companion.nextv.fr") != 2:
    raise SystemExit("Unexpected companion activation host references")
helper_text = helper_text.replace("https://companion.nextv.fr", "https://127.0.0.1")
helper_text = helper_text.replace("companion.nextv.fr", "127.0.0.1")
helper.write_text(helper_text, encoding="utf-8")

# Disable the external TermsHub privacy/EULA browser actions without disturbing
# the surrounding settings/about screen. Each URL is replaced and its branch
# is made unconditional to the existing post-link continuation label.
policy_count = 0
for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for smali in smali_root.rglob("*.smali"):
        lines = smali.read_text(encoding="utf-8", errors="replace").splitlines(keepends=True)
        changed = False
        for i, line in enumerate(lines):
            if "https://portal.termshub.io/" not in line:
                continue
            import re
            m = re.search(r'const-string(?:/jumbo)?\s+(v\d+|p\d+),\s*"https://portal\.termshub\.io/[^"]+"', line)
            if not m:
                raise SystemExit("Unexpected TermsHub URL instruction in " + str(smali))
            target = None
            for j in range(i + 1, min(len(lines), i + 12)):
                branch = re.search(r'if-eqz\s+\w+,\s*(:cond_[0-9a-f]+)', lines[j])
                if branch:
                    target = branch.group(1)
                    lines[j] = re.sub(r'if-eqz\s+\w+,\s*(:cond_[0-9a-f]+)', "goto " + target, lines[j], count=1)
                    break
            if target is None:
                raise SystemExit("Could not identify TermsHub click branch in " + str(smali))
            reg = m.group(1)
            lines[i] = re.sub(r'const-string(?:/jumbo)?\s+' + re.escape(reg) + r',\s*"[^"]+"',
                              "    const-string " + reg + ', ""', line, count=1)
            policy_count += 1
            changed = True
        if changed:
            smali.write_text("".join(lines), encoding="utf-8")
if policy_count != 4:
    raise SystemExit("Expected four TermsHub policy/EULA actions; patched " + str(policy_count))

# Disable only the daily Live TV viewing quota.
# In Preferences (p079de/c), u() reads the current day's accumulated watch time
# and v(long) persists increments. Return zero and ignore increments so callers
# cannot reach the warning/block thresholds; leave playback and player classes intact.
import re
quota_candidates = []
for smali_root in sorted(p for p in root.glob("smali*") if p.is_dir()):
    for candidate in smali_root.rglob("*.smali"):
        candidate_text = candidate.read_text(encoding="utf-8", errors="replace")
        if ("implements LKd/n;" in candidate_text
                and ".method public final u()J" in candidate_text
                and ".method public final v(J)V" in candidate_text):
            quota_candidates.append(candidate)
if len(quota_candidates) != 1:
    raise SystemExit("Expected exactly one Kd.n preferences implementation with quota methods; found "
                     + str(len(quota_candidates)))
quota_file = quota_candidates[0]
quota_text = quota_file.read_text(encoding="utf-8", errors="replace")

def replace_method_body(text, signature, body, locals_count):
    pattern = re.compile(r"(?m)^(\.method [^\n]*" + re.escape(signature) + r"\n)(.*?)(^\.end method\s*$)", re.S | re.M)
    found = list(pattern.finditer(text))
    if len(found) != 1:
        raise SystemExit("Expected exactly one method " + signature + "; found " + str(len(found)))
    match = found[0]
    old = match.group(2)
    if ".locals " in old:
        old = re.sub(r"(?m)^\s*\.locals \d+\s*$", ".locals " + str(locals_count), old, count=1)
    elif ".registers " in old:
        params = 1 if signature == "u()J" else 3
        old = re.sub(r"(?m)^\s*\.registers \d+\s*$", ".registers " + str(locals_count + params), old, count=1)
    else:
        raise SystemExit("No register declaration in " + signature)
    regline = re.search(r"(?m)^\s*\.(?:locals|registers) \d+\s*$", old)
    if not regline:
        raise SystemExit("Could not normalize registers for " + signature)
    newbody = old[:regline.start()] + ".locals " + str(locals_count) + "\n    " + body + "\n"
    return text[:match.start(2)] + newbody + text[match.end(2):]

quota_text = replace_method_body(quota_text, "u()J", "const-wide/16 v0, 0x0\n    return-wide v0", 2)
quota_text = replace_method_body(quota_text, "v(J)V", "return-void", 0)
quota_file.write_text(quota_text, encoding="utf-8")
print("Disabled Live TV daily watch-time accounting and quota writes; playback code unchanged.")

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
        remaining = smali.read_text(encoding="utf-8", errors="replace")
        if "companion.nextv.fr" in remaining:
            raise SystemExit("Companion host remains in " + str(smali))
        if "https://portal.termshub.io/" in remaining:
            raise SystemExit("TermsHub policy URL remains in " + str(smali))
manifest_text = manifest.read_text(encoding="utf-8")
for token in commercial_components | {
    "com.android.vending.BILLING",
    "com.android.vendor.BILLING",
    "com.google.android.play.billingclient.version",
}:
    if token in manifest_text:
        raise SystemExit("Commercial manifest residue: " + token)

print("Removed the companion.nextv.fr/auth browser hand-off.")
print("Redirected the obsolete TV activation host to localhost; no companion network target remains.")
print("Disabled all four TermsHub privacy/EULA browser actions.")
print("Removed RevenueCat, Google Play Billing and Amazon IAP manifest declarations.")
print("Preserved Firebase and all operational IPTV/Xtream, TMDB, EPG, Cloudflare, DNS and playback code.")
