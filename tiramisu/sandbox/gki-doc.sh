#!/bin/bash
cd /home/void01x/otawork
curl -s --max-time 60 'https://source.android.com/docs/core/architecture/kernel/gki-android13-5_15-release-builds' -o gki-doc.html
grep -oE 'ci\.android\.com/builds/submitted/[0-9]+' gki-doc.html | head -3
grep -oE 'aosp_kernel-android13-5\.15[^"<]*' gki-doc.html | head -5
