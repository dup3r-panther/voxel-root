#!/bin/bash
cd /root/k515
grep -E 'CONFIG_DEBUG_INFO_BTF|CONFIG_PAHOLE' build/.config | head -3
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq dwarves 2>&1 | tail -1
which pahole && pahole --version
