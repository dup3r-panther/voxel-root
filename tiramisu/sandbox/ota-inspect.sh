#!/bin/bash
cd /home/void01x/otawork
echo "=== payload.bin present? ==="
ls -la payload.bin 2>/dev/null || python3 - <<'EOF'
import zipfile
z = zipfile.ZipFile('ota.zip')
for n in z.namelist()[:20]:
    print(n, z.getinfo(n).file_size)
EOF
