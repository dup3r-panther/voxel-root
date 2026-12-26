#!/bin/bash
cd /root/k515
pkill -f 'make O=build' 2>/dev/null
pkill -f 'conf --syncconfig' 2>/dev/null
make O=build ARCH=arm64 CROSS_COMPILE=aarch64-linux-gnu- olddefconfig < /dev/null 2>&1 | tail -2
make O=build ARCH=arm64 CROSS_COMPILE=aarch64-linux-gnu- -j12 Image < /dev/null 2>&1 | tail -10
ls -la build/arch/arm64/boot/Image
