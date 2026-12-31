#!/bin/bash
# 006 T022 (quickstart §3): counted launch/return runs on the connected phone, inside the
# data guard. 30 launches and 30 returns over grid corners and the dock of home page 1,
# 5 of them with a rotation while the app is in front. Each run is screen-recorded; the
# first transition frames go to build/006/launch_<n>_{open,return}.png, and one tally line
# per run goes to build/006/launch_tally.txt. Progress markers: "[rec] ...".
# Expected ≈ 8 min; hard cap 20 min (set by the caller's timeout).
# 008 T039: OUT is overridable; SKIP_GUARD=1 skips the backup, installDebug and restore (emulator).
# Returns are 5 s clips sampled over 1.0–4.0 s (the home shows ~1.5 s after Home, research R4),
# and the tally counts Bounce/None.
set -u
cd "$(dirname "$0")/.."
OUT=${OUT:-build/006}
SKIP_GUARD=${SKIP_GUARD:-0}
REC=$OUT/rec
mkdir -p "$REC"
TALLY=$OUT/launch_tally.txt
RUNS=${RUNS:-30}
ROTATED=${ROTATED:-5}
export JAVA_HOME=${JAVA_HOME:-$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home}

log() { echo "[rec] $*"; }
cleanup() {
  adb shell settings put system user_rotation 0 >/dev/null 2>&1
  [ "$SKIP_GUARD" = 1 ] && return
  log "restore"
  timeout 900 scripts/device-data-guard.sh restore || log "RESTORE FAILED"
}

if [ "$SKIP_GUARD" != 1 ]; then
  log "backup"
  timeout 120 scripts/device-data-guard.sh backup || { log "BACKUP FAILED"; exit 2; }
fi
trap cleanup EXIT
if [ "$SKIP_GUARD" != 1 ]; then
  log "install"
  timeout 600 ./gradlew :app:installDebug --console=plain -q || { log "INSTALL FAILED"; exit 3; }
fi

home_page0() {
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell input keyevent KEYCODE_BACK; sleep 1
}

# Icon centres of page 1 from uiautomator: "label|x|y", grid corners then dock.
home_page0
adb shell uiautomator dump /sdcard/rec.xml >/dev/null 2>&1
TARGETS=$(adb exec-out cat /sdcard/rec.xml | python3 -c '
import re, sys
nodes = [(m.group(1), *map(int, re.findall(r"\d+", m.group(2))))
         for m in re.finditer(r"content-desc=\"([^\"]+)\"[^>]*bounds=\"([^\"]+)\"", sys.stdin.read())]
icons = [(l, (a + c) // 2, (b + d) // 2) for l, a, b, c, d in nodes if 150 < c - a < 260]
grid = [i for i in icons if i[2] < 1900]
dock = [i for i in icons if i[2] >= 1900]
rows = sorted({y for _, _, y in grid})
corners = []
for y in (rows[0], rows[-1]):
    row = sorted([i for i in grid if i[2] == y], key=lambda i: i[1])
    corners += [row[0], row[-1]]
for label, x, y in corners:
    print(f"grid|{label}|{x}|{y}")
for label, x, y in dock:
    print(f"dock|{label}|{x}|{y}")
')
[ -n "$TARGETS" ] || { log "no icons found"; exit 4; }
LIST=()
while IFS= read -r line; do LIST+=("$line"); done <<< "$TARGETS"
log "targets: ${#LIST[@]} (${LIST[*]})"

: > "$TALLY"
sheet() { # mp4 png: 8 frames from 0.95 s at 30 fps
  ffmpeg -loglevel error -y -ss 0.95 -t 0.3 -i "$1" -vf "fps=30,scale=216:-1,tile=8x1" -frames:v 1 "$2"
}
return_sheet() { # 008: 18 frames over 1.0–4.0 s at 6 fps
  ffmpeg -loglevel error -y -ss 1.0 -t 3.0 -i "$1" -vf "fps=6,scale=216:-1,tile=18x1" -frames:v 1 "$2"
}
for ((n = 0; n < RUNS; n++)); do
  IFS='|' read -r origin label x y <<< "${LIST[$((n % ${#LIST[@]}))]}"
  rotate=$([ $n -ge $((RUNS - ROTATED)) ] && echo yes || echo no)
  home_page0
  adb logcat -c
  adb shell screenrecord --time-limit 3 "/sdcard/open.mp4" & rec=$!
  sleep 1; adb shell input tap "$x" "$y"; wait $rec
  adb pull /sdcard/open.mp4 "$REC/open_$n.mp4" >/dev/null 2>&1
  sheet "$REC/open_$n.mp4" "$OUT/launch_${n}_open.png"
  top=$(adb shell dumpsys activity activities | grep -m1 "topResumedActivity" | grep -o "u0 [^ ]*" | cut -d' ' -f2)
  if [ "$rotate" = yes ]; then
    adb shell settings put system accelerometer_rotation 0
    adb shell settings put system user_rotation 1; sleep 1.5
    adb shell settings put system user_rotation 0; sleep 1.5
  fi
  adb shell screenrecord --time-limit 5 "/sdcard/ret.mp4" & rec=$!
  sleep 1; adb shell input keyevent KEYCODE_HOME; wait $rec
  adb pull /sdcard/ret.mp4 "$REC/return_$n.mp4" >/dev/null 2>&1
  return_sheet "$REC/return_$n.mp4" "$OUT/launch_${n}_return.png"
  decision=$(adb logcat -d -s Klarheit:D | grep -o "return: [A-Za-z]*" | tail -1 | cut -d' ' -f2)
  order=$(adb logcat -d -s Klarheit:D | grep -oE "return: (window focus|configuration changed)" | cut -d' ' -f2 | tr '\n' '>' )
  # Launch fields: S4 (research §R1 spike) keeps the system slide, so "centred" is no by design.
  echo "launch, $origin $label, centred=no, slide=system | return, rotate=$rotate, ${decision:-None}, order=${order}, top=$top" >> "$TALLY"
  log "run $n: $origin $label rotate=$rotate return=${decision:-None}"
done
log "done: $(grep -c 'Bounce' "$TALLY") bounce, $(grep -c ', None' "$TALLY") none"
