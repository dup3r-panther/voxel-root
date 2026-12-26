#!/bin/bash
set -e
echo "=== deps ==="
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq bc bison flex libssl-dev libelf-dev cpio 2>&1 | tail -1
cd /root
echo "=== clone android13-5.15 ==="
if [ ! -d k515 ]; then
  git clone --depth 1 --branch android13-5.15 https://android.googlesource.com/kernel/common k515 2>&1 | tail -2
fi
cd k515
echo "=== gki_defconfig ==="
make O=build ARCH=arm64 gki_defconfig 2>&1 | tail -2
echo "=== Image (12 jobs) ==="
make O=build ARCH=arm64 -j12 Image 2>&1 | tail -4
ls -la build/arch/arm64/boot/Image
