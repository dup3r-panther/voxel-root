#!/bin/bash
cd /root
curl -s --max-time 30 https://api.github.com/repos/ssut/payload-dumper-go/releases/latest | grep browser_download_url | grep linux_amd64
