#!/bin/bash
set -e
cd /home/void01x/otawork
echo "=== extracting boot.img from payload ==="
/root/payload-dumper-go -p boot -o . ota.zip 2>&1 | tail -5
ls -la boot.img
