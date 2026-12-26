#!/bin/bash
set -e
cd /root/initramfs
if [ "$1" = "shell" ]; then
  cat > init <<'EOF'
/bin/busybox --install -s /bin
mount -t proc proc /proc
mount -t sysfs sysfs /sys
mount -t devtmpfs devtmpfs /dev 2>/dev/null
ip link set lo up 2>/dev/null
hostname sandbox
echo "SANDBOX READY: kernel $(uname -r)"
exec /bin/sh
EOF
else
  cat > init <<'EOF'
/bin/busybox --install -s /bin
mount -t proc proc /proc
mount -t sysfs sysfs /sys
mount -t devtmpfs devtmpfs /dev 2>/dev/null
ip link set lo up 2>/dev/null
hostname sandbox
for p in $(cat /proc/cmdline); do
  case "$p" in
    tira_*) k=${p%%=*}; v=${p#*=}; k=${k#tira_}; k=$(echo "$k" | tr 'a-z' 'A-Z'); export TIRA_$k="$v" ;;
  esac
done
echo "SANDBOX READY: kernel $(uname -r)"
echo "TIRA_ENV: ${TIRA_PROBE:-none} DS=${TIRA_DOUBLE_STRIKE:-0} CHURN=${TIRA_VICTIM_CHURN:-0}"
TIRA_ALLOW_ROOT=1 TIRA_PROBE=${TIRA_PROBE:-recycle} /bin/tiramisu 2>&1
echo "PROBE_EXIT=$?"
poweroff -f
EOF
fi
chmod 755 init
find . | cpio -o -H newc 2>/dev/null | gzip -9 > /root/initramfs.cpio.gz
ls -la /root/initramfs.cpio.gz
