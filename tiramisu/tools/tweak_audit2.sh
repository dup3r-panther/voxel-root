#!/system/bin/sh
echo "== service names (vr/meta)"
getprop | grep -iE 'init.svc.*(vrpower|vrcontroller|telemetry|update)' | head -8
echo "== meta packages"
pm list packages | grep -iE 'oculus|meta' | head -24
echo "== led max"
for c in red green blue; do echo "$c max=$(cat /sys/class/leds/$c/max_brightness) breath=$(cat /sys/class/leds/$c/breath 2>/dev/null)"; done
echo "== adb keys"
ls -l /data/misc/adb/adb_keys 2>&1
echo "== adb tcp"
getprop persist.adb.tcp.port
getprop service.adb.tcp.port
