#!/usr/bin/env python3
"""Patch the bundled adb client: rebrand its version string so the binary is
not byte-identical to any upstream build. Same-length in-place replacement."""
import struct

P = "/mnt/c/Users/void01x/tiramisu/app/src/main/jniLibs/arm64-v8a/libadb.so"
OLD = b"Android Debug Bridge version %d.%d.%d"
NEW = b"tiramisu  adb bridge version %d.%d.%d"
assert len(OLD) == len(NEW)

data = open(P, "rb").read()
n = data.count(OLD)
print("occurrences:", n)
if n:
    open(P, "wb").write(data.replace(OLD, NEW))
    print("patched ->", NEW.decode())
else:
    print("pattern not found; checking any version marker")
