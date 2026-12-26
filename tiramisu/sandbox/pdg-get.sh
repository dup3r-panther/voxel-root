#!/bin/bash
cd /root
curl -sL --max-time 180 -o pdg.tar.gz https://github.com/ssut/payload-dumper-go/releases/download/2.1.0/payload-dumper-go_2.1.0_linux_amd64.tar.gz
tar xzf pdg.tar.gz
ls -la payload-dumper-go
./payload-dumper-go --help 2>&1 | head -5
