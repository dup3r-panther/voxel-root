#!/bin/bash
cd /home/void01x/otawork
B=17090713
for t in kernel_virt aosp_kernel-android13-5.15-linux-5.15; do
  for a in Image boot-5.15.img boot-img-5.15.zip kernel; do
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 "https://ci.android.com/builds/submitted/$B/$t/latest/raw/$a")
    echo "$code  $t/$a"
  done
done
