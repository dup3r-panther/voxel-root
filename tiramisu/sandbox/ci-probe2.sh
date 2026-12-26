#!/bin/bash
cd /home/void01x/otawork
B=17090713
for t in aosp_kernel-android13-5.15 aosp_kernel-android13-5.15-linux-5.15 kernel_android13-5.15 kernel_virt; do
  for a in boot-img-5.15.zip Image-5.15 Image boot-5.15.img boot-img-5.15-gz.zip; do
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 15 "https://ci.android.com/builds/submitted/$B/$t/latest/raw/$a")
    echo "$code  $t/$a"
  done
done
