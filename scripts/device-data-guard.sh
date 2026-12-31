#!/usr/bin/env bash
# Protects the user's real launcher data on the connected device (005 contract T6a).
#
#   scripts/device-data-guard.sh backup   # before any device run
#   scripts/device-data-guard.sh restore  # after it
#
# The connected phone runs Klarheit as its everyday home app. Connected test runs,
# benchmarks and scripted gestures can change or wipe its DataStores, home role and
# a few system settings; this script snapshots and restores all of them.
set -euo pipefail

PKG="dev.klarheit.launcher"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
STATE_DIR="${KLARHEIT_GUARD_DIR:-$ROOT/build/device-guard}"
TAR="$STATE_DIR/klarheit-data.tar"
SETTINGS="$STATE_DIR/settings.env"
LAYOUT_ENTRY="files/datastore/layout.preferences_pb"
JAVA_HOME_21="${JAVA_HOME_21:-$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home}"

log() { echo "[guard] $*"; }
die() { echo "[guard] ERROR: $*" >&2; exit 1; }

adb get-state >/dev/null 2>&1 || die "no device connected"

home_holder() {
  adb shell cmd role get-role-holders android.app.role.HOME 2>/dev/null | tr -d '\r' | head -1
}

focus() { adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -m1 mCurrentFocus || true; }

wait_for_launcher_focus() {
  local tries=0
  while true; do
    adb shell input keyevent KEYCODE_HOME
    sleep 1
    local f; f="$(focus)"
    if [[ "$f" == *"$PKG"* ]]; then return 0; fi
    if [[ "$f" == *Keyguard* || "$f" == *NotificationShade* || "$f" == *Bouncer* ]]; then
      [ $((tries % 10)) -eq 0 ] && log "device is locked: please unlock the phone ($f)"
    else
      [ $((tries % 10)) -eq 0 ] && log "waiting for the launcher to take focus ($f)"
    fi
    tries=$((tries + 1))
    [ "$tries" -lt 300 ] || die "launcher never took focus (last: $f)"
    sleep 1
  done
}

backup() {
  mkdir -p "$STATE_DIR"
  [ -s "$TAR" ] && die "a backup already exists at $TAR; restore or delete it first"
  log "backing up $PKG files/"
  adb exec-out run-as "$PKG" tar c files > "$TAR.tmp"
  tar tf "$TAR.tmp" > "$STATE_DIR/listing.txt" 2>/dev/null || { rm -f "$TAR.tmp"; die "backup is not a valid tar"; }
  grep -qx "$LAYOUT_ENTRY" "$STATE_DIR/listing.txt" || { rm -f "$TAR.tmp"; die "backup lacks $LAYOUT_ENTRY"; }
  mv "$TAR.tmp" "$TAR"
  {
    echo "HOME_HOLDER='$(home_holder)'"
    echo "ANIMATOR='$(adb shell settings get global animator_duration_scale | tr -d '\r')'"
    echo "ACCEL_ROT='$(adb shell settings get system accelerometer_rotation | tr -d '\r')'"
    echo "USER_ROT='$(adb shell settings get system user_rotation | tr -d '\r')'"
  } > "$SETTINGS"
  log "saved $(wc -l < "$STATE_DIR/listing.txt" | xargs) entries; settings: $(tr '\n' ' ' < "$SETTINGS")"
}

put_setting() { # namespace key value
  if [ "$3" = "null" ] || [ -z "$3" ]; then
    adb shell settings delete "$1" "$2" >/dev/null 2>&1 || true
  else
    adb shell settings put "$1" "$2" "$3"
  fi
}

restore() {
  [ -s "$TAR" ] || die "no backup at $TAR"
  # shellcheck disable=SC1090
  source "$SETTINGS"
  wait_for_launcher_focus
  log "reinstalling debug build"
  (cd "$ROOT" && JAVA_HOME="$JAVA_HOME_21" timeout 600 ./gradlew :app:installDebug --console=plain -q)
  adb shell am force-stop "$PKG"
  adb shell run-as "$PKG" rm -rf files/datastore
  adb exec-in run-as "$PKG" tar x < "$TAR" 2>/dev/null \
    || adb shell "run-as $PKG tar x" < "$TAR"
  adb shell am force-stop "$PKG"
  adb shell run-as "$PKG" ls files/datastore | tr -d '\r' | grep -q '^layout.preferences_pb$' \
    || die "layout store missing after restore"
  if [ -n "${HOME_HOLDER:-}" ] && [ "$(home_holder)" != "$HOME_HOLDER" ]; then
    log "home role holder changed to '$(home_holder)', expected '$HOME_HOLDER'; set it again in Settings"
  fi
  put_setting global animator_duration_scale "$ANIMATOR"
  put_setting system accelerometer_rotation "$ACCEL_ROT"
  put_setting system user_rotation "$USER_ROT"
  wait_for_launcher_focus
  adb exec-out screencap -p > "$STATE_DIR/after-restore.png"
  log "restored; screenshot at $STATE_DIR/after-restore.png"
  mv "$TAR" "$TAR.restored-$(date +%Y%m%d-%H%M%S)"
}

case "${1:-}" in
  backup) backup ;;
  restore) restore ;;
  *) echo "usage: $0 backup|restore" >&2; exit 2 ;;
esac
