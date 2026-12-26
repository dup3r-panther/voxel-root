#!/bin/bash
apt-get install -y -qq cpio 2>&1 | tail -1
cd /root/initramfs
find . | cpio -o -H newc | gzip -9 > /root/initramfs.cpio.gz
ls -la /root/initramfs.cpio.gz
