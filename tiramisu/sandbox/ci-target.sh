#!/bin/bash
cd /home/void01x/otawork
B=aosp_kernel-common-android13-5.15
curl -s --max-time 60 "https://ci.android.com/builds/latest/branches/$B/targets/aosp_kernel_linux-5.15/status" -o tgt.json
head -c 400 tgt.json; echo; echo ---
curl -s --max-time 60 "https://ci.android.com/builds/latest/branches/$B/targets.json" -o tgts.json
head -c 600 tgts.json; echo
