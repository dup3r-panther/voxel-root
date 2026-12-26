#!/bin/bash
cd /root
curl -sL --max-time 120 -o bb.apk https://dl-cdn.alpinelinux.org/alpine/v3.20/main/aarch64/busybox-static-1.36.1-r31.apk
ls -la bb.apk
rm -rf bb && mkdir -p bb && cd bb
tar xzf ../bb.apk
find . -type f | head -10
