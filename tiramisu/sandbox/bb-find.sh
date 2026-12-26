#!/bin/bash
cd /root
curl -s --max-time 60 https://dl-cdn.alpinelinux.org/alpine/v3.20/main/aarch64/ | grep -o 'busybox-static[^"]*\.apk' | head -3
