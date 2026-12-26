#!/bin/bash
set -e
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq make gcc bc bison flex libssl-dev libelf-dev 2>&1 | tail -1
cd /root/k515
make O=build ARCH=arm64 gki_defconfig 2>&1 | tail -2
make O=build ARCH=arm64 -j12 Image 2>&1 | tail -4
ls -la build/arch/arm64/boot/Image
