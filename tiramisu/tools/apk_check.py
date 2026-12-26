import zipfile, hashlib
z = zipfile.ZipFile("app/build/outputs/apk/release/app-release.apk")
names = [n for n in z.namelist() if "tiramisu" in n or n.endswith(".ko") or "ksud" in n]
for n in names:
    print(n, z.getinfo(n).file_size)
if "lib/arm64-v8a/libtiramisu.so" in z.namelist():
    h = hashlib.sha256(z.read("lib/arm64-v8a/libtiramisu.so")).hexdigest()
    print("embedded_sha256", h)
else:
    print("ENGINE_NOT_EMBEDDED")
