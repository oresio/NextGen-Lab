#!/usr/bin/env python3
"""Safely increment Android APK version metadata in binary AndroidManifest.xml."""
import struct
import sys
import zipfile
from pathlib import Path

def u16(b, o): return struct.unpack_from("<H", b, o)[0]
def u32(b, o): return struct.unpack_from("<I", b, o)[0]
def p16(b, o, v): struct.pack_into("<H", b, o, v)
def p32(b, o, v): struct.pack_into("<I", b, o, v)

def uleb(v):
    out = bytearray()
    while v >= 0x80:
        out.append((v & 0x7f) | 0x80)
        v >>= 7
    out.append(v)
    return bytes(out)

def utf8_entry(s):
    raw = s.encode("utf-8")
    chars = len(s)
    def enc_len(n):
        if n <= 0x7f: return bytes([n])
        return bytes([(n >> 8) | 0x80, n & 0xff])
    return enc_len(chars) + enc_len(len(raw)) + raw + b"\0"

def patch_manifest(data):
    b = bytearray(data)
    if u16(b, 0) != 0x0003:
        raise ValueError("AndroidManifest.xml is not binary XML")
    total = u32(b, 4)
    if total != len(b): raise ValueError("Invalid binary XML size")
    pos = 8
    pool_pos = None
    pool_size = None
    while pos < len(b):
        typ, hsize, size = u16(b,pos), u16(b,pos+2), u32(b,pos+4)
        if size < hsize or pos+size > len(b): raise ValueError("Invalid XML chunk")
        if typ == 0x0001:
            pool_pos, pool_size = pos, size
            break
        pos += size
    if pool_pos is None: raise ValueError("String pool not found")

    pool = b[pool_pos:pool_pos+pool_size]
    hsize = u16(pool,2)
    sc, stc, flags = u32(pool,8), u32(pool,12), u32(pool,16)
    strings_start, styles_start = u32(pool,20), u32(pool,24)
    if hsize != 28: raise ValueError("Unsupported string pool header")
    offsets_start = hsize
    strings_offsets = [u32(pool, offsets_start+i*4) for i in range(sc)]
    styles_offsets_start = offsets_start + sc*4
    style_offsets = [u32(pool, styles_offsets_start+i*4) for i in range(stc)]
    data_start = strings_start
    data_end = styles_start if styles_start else pool_size
    string_data = bytes(pool[data_start:data_end])
    style_data = bytes(pool[data_end:]) if styles_start else b""
    is_utf8 = bool(flags & 0x100)
    if not is_utf8: raise ValueError("Only UTF-8 Android string pools are supported")

    names = {}
    for i, off in enumerate(strings_offsets):
        q = data_start + off
        # UTF-8 string: char length, byte length, bytes, NUL.
        def read_len(buf, q):
            x = buf[q]; q += 1
            if x & 0x80: x = ((x & 0x7f) << 8) | buf[q]; q += 1
            return x, q
        _, q = read_len(pool, q)
        byte_len, q = read_len(pool, q)
        names[bytes(pool[q:q+byte_len]).decode("utf-8", "replace")] = i

    if "versionCode" not in names or "versionName" not in names:
        raise ValueError("versionCode/versionName attributes not found in string pool")
    old_name = "3.5.0 TRAILER 03"
    if old_name in names: raise ValueError("APK already carries TRAILER 03 versionName")
    new_index = sc
    new_entry = utf8_entry(old_name)
    new_offsets = strings_offsets + [len(string_data)]
    new_strings = string_data + new_entry
    new_strings_start = strings_start + 4
    new_styles_start = (styles_start + 4 + len(new_entry)) if styles_start else 0

    new_pool = bytearray(pool[:hsize])
    p32(new_pool,8,sc+1)
    p32(new_pool,20,new_strings_start)
    p32(new_pool,24,new_styles_start)
    for off in new_offsets: new_pool += struct.pack("<I",off)
    for off in style_offsets: new_pool += struct.pack("<I",off)
    new_pool += bytes(pool[hsize + 4*(sc+stc):strings_start])
    new_pool += new_strings
    new_pool += style_data
    p32(new_pool,4,len(new_pool))

    b = b[:pool_pos] + new_pool + b[pool_pos+pool_size:]
    delta = len(new_pool) - pool_size
    p32(b,4,len(b))

    # Find the manifest start-element and patch typed values by attribute name.
    pos = 8
    patched_code = False
    patched_name = False
    while pos < len(b):
        typ, hs, size = u16(b,pos), u16(b,pos+2), u32(b,pos+4)
        if typ == 0x0102:  # RES_XML_START_ELEMENT_TYPE
            attr_start = u16(b,pos+24)
            attr_size = u16(b,pos+26)
            attr_count = u16(b,pos+28)
            first = pos + hs + attr_start
            for i in range(attr_count):
                a = first + i*attr_size
                name_idx = u32(b,a+4)
                name = next((k for k,v in names.items() if v == name_idx), None)
                if name == "versionCode":
                    old = u32(b,a+16)
                    p32(b,a+8,0xffffffff)
                    p32(b,a+16,old+1)
                    patched_code = True
                    print(f"versionCode: {old} -> {old+1}")
                elif name == "versionName":
                    p32(b,a+8,new_index)
                    p16(b,a+12,8)
                    b[a+14] = 0
                    b[a+15] = 0x03
                    p32(b,a+16,new_index)
                    patched_name = True
            if patched_code and patched_name: break
        pos += size
    if not (patched_code and patched_name):
        raise ValueError(f"Could not patch manifest attributes (code={patched_code}, name={patched_name})")
    print("versionName: 3.5.0 TRAILER 03")
    return bytes(b)

def main():
    if len(sys.argv) != 2: raise SystemExit("usage: patch_apk_version.py APK")
    apk = Path(sys.argv[1])
    tmp = apk.with_suffix(".versioned.apk")
    with zipfile.ZipFile(apk, "r") as src, zipfile.ZipFile(tmp, "w") as dst:
        for item in src.infolist():
            content = src.read(item.filename)
            if item.filename == "AndroidManifest.xml":
                content = patch_manifest(content)
            dst.writestr(item, content)
    tmp.replace(apk)

if __name__ == "__main__":
    main()
