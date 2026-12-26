#!/system/bin/sh
KEY=$(cat /data/local/tmp/.android/adbkey.pub)
if ! grep -qF "$KEY" /data/misc/adb/adb_keys 2>/dev/null; then
  echo "$KEY tiramisu-test" >> /data/misc/adb/adb_keys
fi
chmod 640 /data/misc/adb/adb_keys
chown system:shell /data/misc/adb/adb_keys
stop adbd
start adbd
sleep 3
echo AUTHORIZED
