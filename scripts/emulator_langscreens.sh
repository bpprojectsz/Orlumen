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

# No banner while offline, so the bottom of the screen is safe to tap.
export EMU_MAX_TAP_Y=2320
bottom() { for _ in 1 2 3 4 5; do swipe_up; done; }

setlocale en; fresh
for L in $LANGS; do setlocale "$L"; swipe_top; shot "home_${L}_1"; bottom; shot "home_${L}_2"; done
open_exact "Settings"; cycle settings 0
open "About and legal"; cycle about 0
open "About and legal" "Open-source licenses"; cycle licenses 0
open_exact "Diagnostics"; cycle diagnostics 0
open_exact "Edge lights"; ui scroll-tap "Filament"; sleep 3
for L in $LANGS; do setlocale "$L"; bottom; shot "presets_${L}"; done
open_exact "Settings"; ui scroll-tap "Replay intro"; sleep 3
for page in 1 2 3; do
  for L in $LANGS; do setlocale "$L"; shot "intro${page}_${L}"; done
  setlocale en; ui tap "Next"; sleep 3
done

adb shell settings put system font_scale 2.0
for L in en de; do
  setlocale en; fresh; setlocale "$L"; swipe_top
  shot "font2_${L}_a"; swipe_up; shot "font2_${L}_b"; bottom; shot "font2_${L}_c"
done
adb shell settings put system font_scale 1.0
finish
