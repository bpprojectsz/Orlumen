#!/usr/bin/env bash
# Every screen not yet checked in translation: open it once in English, then cycle the ten languages on it.
set -u
PKG=com.zdmgold.orlumen
OUT="${1:-emu-out}"
export EMU_OUT="$OUT"
APK=app/build/outputs/apk/debug/app-debug.apk
mkdir -p "$OUT/shots" "$OUT/ui"
count=0
log() { echo "[$(date +%T)] $*" | tee -a "$OUT/flow.log"; }
ui() { python3 scripts/emu_ui.py "$@" 2>&1 | tee -a "$OUT/flow.log"; }
shot() {
  count=$((count + 1))
  local name; name="$(printf '%03d_%s' "$count" "$1")"
  adb exec-out screencap -p > "$OUT/shots/$name.png"
  python3 scripts/emu_ui.py texts > "$OUT/ui/$name.txt" 2>&1
  log "shot $name"
}
clear_anr() {
  for _ in 1 2 3; do
    python3 scripts/emu_ui.py has "responding" > /dev/null || return 0
    python3 scripts/emu_ui.py tap "Wait" > /dev/null; sleep 2
  done
}
fresh() { adb shell am start -S -n "$PKG/.MainActivity" > /dev/null; sleep 5; clear_anr; }
setlocale() { adb shell cmd locale set-app-locales "$PKG" --locales "$1" | tee -a "$OUT/flow.log"; sleep 3; }
swipe_up() { adb shell input swipe 540 1800 540 600 500; sleep 1; }
swipe_top() { for _ in 1 2 3 4 5; do adb shell input swipe 540 600 540 2000 150; done; sleep 1; }

adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
sleep 45
adb install -r "$APK" | tee -a "$OUT/flow.log"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null
# Offline, so that no full-screen ad can cover a screen while it is being photographed.
adb shell svc wifi disable; adb shell svc data disable
fresh
ui tap "Skip"; sleep 3
finish() {
  adb logcat -d -v threadtime | grep -a -E 'AndroidRuntime|FATAL EXCEPTION' | tail -n 200 > "$OUT/logcat_app.txt"
  log "done: $count screenshots"
  exit 0
}

LANGS="ar iw de ja es fr pt hi ko zh"
cycle() {   # $1 = screen name, $2 = number of extra scrolled shots
  for L in $LANGS; do
    setlocale "$L"; swipe_top; shot "$1_${L}_1"
    for i in $(seq 1 "$2"); do swipe_up; shot "$1_${L}_$((i + 1))"; done
  done
  setlocale en
}
open() { setlocale en; fresh; for target in "$@"; do ui scroll-tap "$target"; sleep 3; clear_anr; done; }
open_exact() { setlocale en; fresh; ui scroll-tap-exact "$1"; sleep 3; clear_anr; }

# Brand marks: splash, Home header, status bar, notification and Quick Settings tile.
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/.MainActivity" > /dev/null
for i in 1 2 3; do adb exec-out screencap -p > "$OUT/shots/splash_$i.png"; done
sleep 6; clear_anr; shot home
ui tap "Start edge lights"; sleep 6; shot running
adb shell cmd statusbar add-tile "$PKG/$PKG.platform.overlay.OrlumenTileService" | tee -a "$OUT/flow.log"
adb shell input swipe 540 5 540 1500 300; sleep 3; shot shade
adb shell input swipe 540 5 540 1800 300; sleep 3; shot quick_settings
finish
