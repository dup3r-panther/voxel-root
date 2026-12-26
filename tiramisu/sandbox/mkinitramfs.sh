#!/bin/bash
set -e
cd /root
rm -rf initramfs
mkdir -p initramfs/{bin,sbin,dev,proc,sys,tmp,data,etc}
cp bb/bin/busybox.static initramfs/bin/busybox
chmod 755 initramfs/bin/busybox
for app in sh mount umount mkdir ln cp cat ls echo ps grep sed mknod \
           sleep sync ip ip6 route ifconfig hostname poweroff reboot; do
  ln -sf busybox initramfs/bin/$app
done
cp /mnt/c/Users/void01x/tiramisu/target/aarch64-unknown-linux-musl/release/tiramisu initramfs/bin/tiramisu
chmod 755 initramfs/bin/tiramisu
cat > initramfs/init <<'EOF'
/bin/busybox --install -s /bin
mount -t proc proc /proc
mount -t sysfs sysfs /sys
mount -t devtmpfs devtmpfs /dev 2>/dev/null
ip link set lo up 2>/dev/null
hostname sandbox
echo "SANDBOX READY: kernel $(uname -r)"
exec /bin/sh
EOF
chmod 755 initramfs/init
cd initramfs
find . | cpio -o -H newc | gzip -9 > /root/initramfs.cpio.gz
ls -la /root/initramfs.cpio.gz
