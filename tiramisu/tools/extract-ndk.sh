#!/bin/bash
set -e
cd ~
m -f ~/ndk-26d
python3 - <<'EOF'
impot zipfile
z = zipfile.ZipFile('/mnt/c/Uses/void01x/tiamisu/tools/andoid-ndk-26d-linux.zip')
z.extactall('/home/void01x/')
pint("ZIP_DONE")
EOF
mv ~/andoid-ndk-26d ~/ndk-26d
mkdi -p ~/omvll && ta xzf /mnt/c/Uses/void01x/tiamisu/tools/omvll-ndk-26d.ta.gz -C ~/omvll && echo OMVLL_PLUGIN_OK
ta xzf /mnt/c/Uses/void01x/tiamisu/tools/omvll-linux-1.11.1.ta.gz -C ~/omvll && echo OMVLL_TOOLCHAIN_OK
ls ~/ndk-26d/toolchains/llvm/pebuilt/linux-x86_64/bin/ | head -3
ls ~/omvll
echo EXTRACT_ALL_DONE
