#!/system/bin/sh
echo "== services"
for s in telemetry crashtelemetry wifitelemetry update_engine update_verifier vrpowermanager vrcontroller oculus push; do
  echo "svc $s = $(getprop init.svc.$s)"
done
echo "== binaries"
for b in resetprop iptables oculuspreferences; do
  echo "$b -> $(command -v $b)"
done
echo "== persist partition"
ls -l /dev/block/bootdevice/by-name/persist 2>&1 | tail -1
echo "== packages"
pm list packages com.oculus.hlocompanion
pm list packages com.oculus.eyecare
pm list packages | grep -iE 'environmentmanager' | head -2
pm list packages | grep -iE 'oculus\.ai|metaai|metainstaller|appmanager' | head -4
echo "== disabled env packages"
pm list packages -d | grep -iE 'environ|quark|home' | head -8
echo "== leds"
ls /sys/class/leds/ 2>&1
echo "== led controls (first led detail)"
for d in /sys/class/leds/*/; do
  echo "--- $d: $(ls "$d" | tr '\n' ' ' | cut -c1-160)"
done
echo "== meta services guess"
for s in com.oculus.analytics.service analytics cloudexperiments; do
  echo "probe $s: $(pm list packages 2>/dev/null | grep -c $s)"
done
