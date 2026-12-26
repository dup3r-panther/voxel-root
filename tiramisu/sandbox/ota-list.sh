#!/bin/bash
set -e
mkdir -p ~/otawork
cd ~/otawork
if [ ! -f listing.html ]; then
  curl -s --max-time 60 'https://cocaine.trade/Quest_3_firmware' -o listing.html
fi
wc -c listing.html
grep -o 'href="[^"]*"' listing.html | sed 's/href="//;s/"$//' | sort -u | head -60
