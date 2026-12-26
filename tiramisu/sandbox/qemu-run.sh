#!/bin/bash
cd /root
if [ -f /root/k515/build/arch/arm64/boot/Image ]; then
  cp /root/k515/build/arch/arm64/boot/Image /root/Image
fi
ls -la /root/Image /root/initramfs.cpio.gz
timeout 90 qemu-system-aarch64 \
  -M virt -cpu cortex-a76 -smp 4 -m 2048 \
  -nographic \
  -kernel /root/Image \
  -initrd /root/initramfs.cpio.gz \
  -append "console=ttyAMA0 init=/init panic=-1 $QEMU_TIRA_ARGS" 2>&1 | tail -80
echo QEMU_SESSION_END
