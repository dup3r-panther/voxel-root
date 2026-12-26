#!/system/bin/sh
PKG=tir.am.isu
FILES=/data/data/$PKG/files
PREFS=/data/data/$PKG/shared_prefs
UID_NUM=$(stat -c %u /data/data/$PKG)
mkdir -p $FILES $PREFS
cp /data/local/tmp/seed_adbkey.b64 $FILES/adbkey
cp /data/local/tmp/seed_adbkey.pub $FILES/adbkey.pub
chown $UID_NUM:$UID_NUM $FILES/adbkey $FILES/adbkey.pub
chmod 600 $FILES/adbkey
chmod 644 $FILES/adbkey.pub
cp /data/local/tmp/seed_settings.xml $PREFS/tiramisu_settings.xml
chown $UID_NUM:$UID_NUM $PREFS/tiramisu_settings.xml
chmod 660 $PREFS/tiramisu_settings.xml
restorecon -R /data/data/$PKG
KEYLINE=$(cat /data/local/tmp/seed_adbkey.pub)
mkdir -p /data/misc/adb
touch /data/misc/adb/adb_keys
grep -qF "$KEYLINE" /data/misc/adb/adb_keys || echo "$KEYLINE" >> /data/misc/adb/adb_keys
chmod 640 /data/misc/adb/adb_keys
chown system:shell /data/misc/adb/adb_keys
restorecon /data/misc/adb/adb_keys
am force-stop $PKG
echo SEEDED_OK
stop adbd; start adbd
