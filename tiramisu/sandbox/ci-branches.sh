#!/bin/bash
cd /home/void01x/otawork
curl -s --max-time 60 'https://ci.android.com/builds/branches.json?filter=5.15' -o branches.json
head -c 2000 branches.json; echo
