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

# Store screenshots: English, offline (no ads), with a tidy demo status bar.
export EMU_MAX_TAP_Y=2320
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
adb shell settings put global sysui_demo_allowed 1
demo enter; demo clock -e hhmm 1000; demo notifications -e visible false; demo battery -e level 100 -e plugged false
page() { setlocale en; fresh; }
page; shot home
page; ui scroll-tap-exact "Edge lights"; sleep 3; shot edge-light-designs
ui scroll-tap "Comet"; sleep 3; shot comet-editor
page; ui scroll-tap-exact "Always-on clock"; sleep 3; shot always-on-clocks
ui scroll-tap "Horizon"; sleep 3; shot horizon-clock
page; ui scroll-tap-exact "Always-on clock"; sleep 3; ui scroll-tap "Gauge"; sleep 3; shot gauge-clock
page; ui scroll-tap-exact "Colors"; sleep 3; shot colors
demo exit
finish
