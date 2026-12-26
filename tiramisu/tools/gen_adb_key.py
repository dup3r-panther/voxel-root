#!/usr/bin/env python3
import base64, struct, subprocess
KEY = "/tmp/adbk/adbkey"
n = int(subprocess.run(["openssl", "rsa", "-in", KEY, "-noout", "-modulus"],
                       capture_output=True, text=True).stdout.split("=")[1], 16)
e = 65537
t32 = 1 << 32
n0inv = (t32 - pow(n, -1, t32)) & 0xFFFFFFFF
rr = pow(2, 4096, n)
buf = struct.pack("<II", 2048, n0inv) + n.to_bytes(256, "big") + rr.to_bytes(256, "big") + struct.pack("<I", e)
open(KEY + ".pub", "w").write(base64.b64encode(buf).decode() + " tiramisu\n")
der = subprocess.run(["openssl", "pkcs8", "-topk8", "-nocrypt", "-in", KEY, "-outform", "DER"],
                     capture_output=True).stdout
open(KEY + ".b64", "w").write(base64.b64encode(der).decode())
print("OK modulus_bits", n.bit_length(), "pub_bytes", len(buf))
