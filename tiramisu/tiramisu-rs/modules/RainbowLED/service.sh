#!/system/bin/sh
MODDIR=${0%/*}

if [ "$1" != "--loop" ]; then
  [ -f /dev/.rainbowled_running ] && exit 0
  touch /dev/.rainbowled_running
  setsid sh "$0" --loop < /dev/null > /dev/null 2>&1 &
  exit 0
fi

STEP=6       # degrees of hue per tick
TICK=0.05   # seconds per tick

hue_to_rgb() {
  h=$1
  i=$(( (h / 60) % 6 ))
  f=$(( h * 1000 / 60 - i * 1000 ))
  q=$(( 1000 - f ))
  case $i in
    0) R=1000; G=$f;   B=0 ;;
    1) R=$q;   G=1000; B=0 ;;
    2) R=0;    G=1000; B=$f ;;
    3) R=0;    G=$q;   B=1000 ;;
    4) R=$f;   G=0;    B=1000 ;;
    5) R=1000; G=0;    B=$q  ;;
  esac
}

for ch in red green blue; do
  echo none > "/sys/class/leds/$ch/trigger" 2>/dev/null
done

HUE=0
while true; do
  hue_to_rgb $HUE
  for ch in red green blue; do
    d="/sys/class/leds/$ch"
    MAX=$(cat "$d/max_brightness" 2>/dev/null) || MAX=255
    case $ch in
      red)   V=$R ;;
      green) V=$G ;;
      blue)  V=$B ;;
    esac
    echo $(( V * MAX / 1000 )) > "$d/brightness" 2>/dev/null
  done
  HUE=$(( (HUE + STEP) % 360 ))
  sleep "$TICK"
done
