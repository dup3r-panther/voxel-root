#!/bin/bash
cd /home/void01x/otawork
B=17090713
T=aosp_kernel-android13-5.15-linux-5.15
curl -s --max-time 60 "https://androidbuildinternal.googleapis.com/android/internal/build/v3/builds/$B/$T/attempts/latest/artifacts/fetch?maxResults=50&fields=artifacts%2Fname" -o arts.json
head -c 1200 arts.json; echo
