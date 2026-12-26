#!/usr/bin/env python3
"""Find version-ish strings in the bundled adb client to patch."""
P = "/mnt/c/Users/void01x/tiramisu/app/src/main/jniLibs/arm64-v8a/libadb.so"
data = open(P, "rb").read()
for pat in (b"Android Debug Bridge", b"Debug Bridge", b"1.0.41", b"adb version"):
    idx = 0
    hits = 0
    while True:
        i = data.find(pat, idx)
        if i < 0:
            break
        s = max(0, i - 8)
        print(pat, "@", i, ":", data[s:i + 48])
        idx = i + 1
        hits += 1
        if hits > 6:
            break
    if not hits:
        print(pat, ": none")
