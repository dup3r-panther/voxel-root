#!/bin/bash
cd /home/void01x/otawork
echo "=== latest GKI 5.15 virt build ==="
curl -s --max-time 60 'https://ci.android.com/builds/latest/branches/aosp-kernel-gki-android13-5.15/targets/kernel_virt/status' -o gki-status.json
head -c 600 gki-status.json; echo
