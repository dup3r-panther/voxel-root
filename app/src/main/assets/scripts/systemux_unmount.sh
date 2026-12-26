#!/system/bin/sh
for T in /system_ext/priv-app/SystemUX/SystemUX.apk /system/system_ext/priv-app/SystemUX/SystemUX.apk; do
  if grep -qF " $T " /proc/mounts; then
    umount "$T" 2>/dev/null || umount -l "$T" 2>/dev/null
  fi
done
if grep -qF " /system_ext/priv-app/SystemUX/SystemUX.apk " /proc/mounts || grep -qF " /system/system_ext/priv-app/SystemUX/SystemUX.apk " /proc/mounts; then
  echo STILL_MOUNTED; exit 4
fi
echo UNMOUNTED

# Made by dup3r
