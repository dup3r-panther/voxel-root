#!/bin/bash
cd /home/void01x/otawork
curl -s --max-time 60 'https://ci.android.com/builds/submitted/17090713/aosp_kernel-android13-5.15-linux-5.15/latest/raw' -o gki-list.html
head -c 800 gki-list.html; echo; echo ---
curl -s --max-time 60 'https://ci.android.com/builds/submitted/17090713/aosp_kernel-android13-5.15-linux-5.15/latest' | head -c 500; echo
