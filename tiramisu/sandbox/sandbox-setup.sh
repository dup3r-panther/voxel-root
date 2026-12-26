#!/bin/bash
cd ~/otawork
echo "=== qemu install (root) ==="
apt-get update -qq 2>&1 | tail -1
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq qemu-system-arm 2>&1 | tail -3
which qemu-system-aarch64 && qemu-system-aarch64 --version | head -1
echo "=== payload dumper ==="
curl -sL --max-time 120 -o pdg.tar.gz https://github.com/ssut/payload-dumper-go/releases/download/v1.1.0/payload-dumper-go_1.1.0_linux_amd64.tar.gz
tar xzf pdg.tar.gz && ls -la payload-dumper-go
