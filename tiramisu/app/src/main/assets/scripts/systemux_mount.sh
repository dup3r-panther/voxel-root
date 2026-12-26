#!/system/bin/sh
SRC=/data/local/tmp/.tiramisu-ux/systemux.apk
if [ ! -f "$SRC" ]; then echo "MISSING_SRC"; exit 2; fi
mkdir -p /data/local/tmp/.tiramisu-ux 2>/dev/null
rm -f /data/local/tmp/.tiramisu-ux/ux_mnt_err 2>/dev/null
T=/system_ext/priv-app/SystemUX/SystemUX.apk
if [ ! -f "$T" ]; then T=/system/system_ext/priv-app/SystemUX/SystemUX.apk; fi
if [ ! -f "$T" ]; then echo "MISSING_TARGET"; exit 3; fi
chmod 644 "$SRC" 2>/dev/null
if command -v chcon >/dev/null 2>&1; then
  chcon u:object_r:system_file:s0 "$SRC" 2>/dev/null || chcon --reference="$T" "$SRC" 2>/dev/null
fi
umount "$T" 2>/dev/null
if mount -o bind "$SRC" "$T" 2>/data/local/tmp/.tiramisu-ux/ux_mnt_err; then
  if grep -qF " $T " /proc/mounts; then echo "MOUNTED $T"; exit 0; fi
  echo "NOT_MOUNTED"; exit 4
else
  echo "BIND_FAILED $(cat /data/local/tmp/.tiramisu-ux/ux_mnt_err 2>/dev/null)"
  rm -f /data/local/tmp/.tiramisu-ux/ux_mnt_err 2>/dev/null
  exit 5
fi
