#!/bin/bash
set -euo pipefail
mkdir -p /home/void01x/ddk_layers
cd /home/void01x/ddk_layers
TOK=$(curl -sS "https://ghcr.io/token?service=ghcr.io&scope=repository:ylarod/ddk-min:pull" | python3 -c 'import sys,json;print(json.load(sys.stdin)["token"])')
curl -sSL -H "Authorization: Bearer ${TOK}" -H "Accept: application/vnd.docker.distribution.manifest.v2+json" "https://ghcr.io/v2/ylarod/ddk-min/manifests/android12-5.10-20260828" -o manifest.json
python3 - <<'PY'
import json
m = json.load(open("manifest.json"))
for i, l in enumerate(m["layers"]):
    print(i, l["size"], l["digest"])
PY
D5=$(python3 -c 'import json;print(json.load(open("manifest.json"))["layers"][5]["digest"])')
D8=$(python3 -c 'import json;print(json.load(open("manifest.json"))["layers"][8]["digest"])')
for d in "$D5" "$D8"; do
  f="${d#sha256:}.tgz"
  if [ ! -s "$f" ]; then
    echo "downloading $d"
    curl -sSL -H "Authorization: Bearer ${TOK}" "https://ghcr.io/v2/ylarod/ddk-min/blobs/${d}" -o "$f"
  fi
  ls -lh "$f"
done
echo "extracting clang layer"
tar -xzf "${D5#sha256:}.tgz" -C /home/void01x/ddkroot 2>&1 | tail -2 || true
echo "extracting kernel layer"
tar -xzf "${D8#sha256:}.tgz" -C /home/void01x/ddkroot 2>&1 | tail -2 || true
find /home/void01x/ddkroot -maxdepth 3 -type d | head -14
du -sh /opt/ddk/clang /opt/ddk/kdir 2>/dev/null || true
echo DDK_READY
