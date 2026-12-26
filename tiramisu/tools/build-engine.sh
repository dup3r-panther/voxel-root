#!/bin/bash
set -uo pipefail
cd "$(dirname "$0")/.."

COMMON="-O2 -pthread -Wall -Wextra -static -D_GNU_SOURCE"
SHIM="-I engine/shim"
OUT=engine/tiramisu

if [ "${1:-}" = "omvll" ]; then
  CLANG="$HOME/ndk-r29/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android24-clang"
  PLUGIN="$HOME/omvll-1.3.0/omvll_ndk_r26d.so"
  CFG="$(pwd)/tools/omvll_config.py"
  export PYTHONHOME="$HOME/omvll-1.3.0/Python-3.10.7"
  export PYTHONPATH="$HOME/omvll-1.3.0/Python-3.10.7/Lib"
  OMVLL_CONFIG="$CFG" "$CLANG" $COMMON -fno-vectorize -fno-slp-vectorize \
    -fpass-plugin="$PLUGIN" \
    -o "$OUT" engine/tiramisu.c 2> engine/cc.log
else
  aarch64-linux-gnu-gcc $COMMON $SHIM -o "$OUT" engine/tiramisu.c 2> engine/cc.log
fi
c=$?
echo "BUILD_EXIT=$c"
if [ -s engine/cc.log ]; then head -60 engine/cc.log; fi
echo "WARN_BYTES=$(wc -c < engine/cc.log)"
ls -l "$OUT"
