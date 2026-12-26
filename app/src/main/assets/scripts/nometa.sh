#!/system/bin/sh
MODDIR=${0%/*}

if [ "$1" != "--loop" ]; then
  [ -f /dev/.nometa_running ] && exit 0
  touch /dev/.nometa_running
  setsid sh "$0" --loop < /dev/null > /dev/null 2>&1 &
  exit 0
fi

[ -f /dev/.nometa_running ] || touch /dev/.nometa_running

PKGS="
com.oculus.updater
com.oculus.nux.ota
com.oculus.ovrmonitormetricsservice
com.oculus.devicecheckinservice
com.oculus.bugreportuploader
com.oculus.bugreportservice
com.meta.federatedcomputing.oculus
com.oculus.q4b.mdm
com.oculus.q4bservice
com.oculus.companion.server
com.oculus.panelapp.devicepairing
"

PROTECTED_APKS="
/system_ext/priv-app/OSUpdater/OSUpdater.apk
/product/priv-app/Q4BService/Q4BService.apk
/system_ext/priv-app/CompanionServer/CompanionServer.apk
"

disable_all() {
  BB=/data/adb/magisk/busybox
  [ -x "$BB" ] || BB=busybox

  for apk in $PROTECTED_APKS; do
    if [ -f "$apk" ] && ! grep -q " $apk " /proc/mounts 2>/dev/null; then
      "$BB" mount -o bind /system/bin/true "$apk" 2>/dev/null \
        || mount -o bind /system/bin/true "$apk" 2>/dev/null
    fi
  done

  : > /dev/.nometa_empty.rc 2>/dev/null
  for b in telemetry crashtelemetry wifitelemetry; do
    if [ -f "/system_ext/bin/$b" ] && ! grep -q "/system_ext/bin/$b " /proc/mounts 2>/dev/null; then
      "$BB" mount -o bind /system/bin/true "/system_ext/bin/$b" 2>/dev/null
    fi
  done
  for r in telemetry crashtelemetry wifitelemetry vendor.oculus.hardware.telemetry@1.0-service; do
    if [ -f "/system_ext/etc/init/$r.rc" ] && ! grep -q "/system_ext/etc/init/$r.rc " /proc/mounts 2>/dev/null; then
      "$BB" mount -o bind /dev/.nometa_empty.rc "/system_ext/etc/init/$r.rc" 2>/dev/null
    fi
  done

  for pkg in $PKGS; do
    pkill -f "$pkg" 2>/dev/null
    am force-stop "$pkg" 2>/dev/null
  done
  for b in telemetry crashtelemetry wifitelemetry; do
    pkill -f "/system_ext/bin/$b" 2>/dev/null
  done
  pkill -f "vendor.oculus.hardware.telemetry" 2>/dev/null
  setprop ctl.stop telemetry 2>/dev/null
  setprop ctl.stop crashtelemetry 2>/dev/null
  setprop ctl.stop wifitelemetry 2>/dev/null
  setprop ctl.stop oculus-hardware-telemetry-1-0 2>/dev/null

  for pkg in $PKGS; do
    if pm path "$pkg" > /dev/null 2>&1; then
      pm disable-user --user 0 "$pkg" 2>/dev/null
    fi
  done

  settings put global adb_wifi_enabled 0 2>/dev/null

  settings put global ota_update_server_url http://127.0.0.1/ 2>/dev/null
  settings put global ota_download_url http://127.0.0.1/ 2>/dev/null
  oculuspreferences --setc auto_up_defer_time_ms 999999999999 2>/dev/null
  oculuspreferences --setc app_auto_updates_enabled 0 2>/dev/null
  oculuspreferences --setc update_before_shutdown_enabled 0 2>/dev/null
  update_engine_client --cancel 2>/dev/null
  update_engine_client --reset_status 2>/dev/null

}

i=0
while [ "$i" -lt 12 ]; do
  disable_all
  if ! pm path com.oculus.updater > /dev/null 2>&1 \
     || [ "$(pm list packages -d | grep -c com.oculus.updater)" -ge 1 ] \
     || grep -q " /system_ext/priv-app/OSUpdater/OSUpdater.apk " /proc/mounts 2>/dev/null; then
    break
  fi
  i=$(( i + 1 ))
  sleep 10
done

while true; do
  sleep 300
  disable_all
done

# Made by dup3r
