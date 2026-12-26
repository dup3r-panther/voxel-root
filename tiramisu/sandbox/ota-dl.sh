#!/bin/bash
cd ~/otawork
rm -f ota.zip
echo "start $(date)"
curl -s -o ota.zip --max-time 7200 'https://files.cocaine.trade/firmware/meta/Quest%203/q3_50974260088600520.zip'
echo "exit=$? size=$(stat -c%s ota.zip 2>/dev/null)"
