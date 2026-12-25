#!/usr/bin/env bash
# Real-time check of the ad rule: first ad no sooner than 7 minutes after first launch, 7 minute gap, 3 second hold, count-only actions.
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
  local name; name="$(printf '%02d_%s' "$count" "$1")"
  adb exec-out screencap -p > "$OUT/shots/$name.png"
  python3 scripts/emu_ui.py texts > "$OUT/ui/$name.txt" 2>&1
  log "shot $name"
}
# The slow emulator sometimes shows a "not responding" dialog over everything; dismiss it with Wait.
clear_anr() {
  for _ in 1 2 3; do
    python3 scripts/emu_ui.py has "responding" > /dev/null || return 0
    python3 scripts/emu_ui.py tap "Wait" > /dev/null; sleep 2
  done
}
fresh() { adb shell am start -S -n "$PKG/.MainActivity" > /dev/null; sleep 4; clear_anr; }
setlocale() { adb shell cmd locale set-app-locales "$PKG" --locales "$1" | tee -a "$OUT/flow.log"; sleep 4; }
swipe_up() { adb shell input swipe 540 1800 540 600 500; sleep 1; }

adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
sleep 45
adb install -r "$APK" | tee -a "$OUT/flow.log"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS

adb shell settings put secure immersive_mode_confirmations confirmed
since() { echo $(( $(date +%s) - $1 )); }
wait_until() {   # $1 = start time (epoch seconds), $2 = seconds after it
  while [ $(( $(date +%s) - $1 )) -lt "$2" ]; do sleep 5; done
}
back() { adb shell input keyevent KEYCODE_BACK; sleep 2; clear_anr; }
open_settings() { ui scroll-tap-exact "Settings"; sleep 3; clear_anr; }
# A full-screen ad runs in the ads SDK's own activity, so look at which activity is on top.
ad_visible() {
  adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -q 'AdActivity'
}
check() {   # $1 = label, $2 = ad or none, $3 = reference time
  local got=none
  ad_visible && got=ad
  local verdict=FAIL
  [ "$got" = "$2" ] && verdict=PASS
  log "RESULT $verdict $1: expected $2, got $got, $(since "$3")s after the reference point"
}
snap() { check "$1" "$2" "$3"; shot "$1"; }
# Close button first (top right), then Back; log if the ad is still there.
dismiss_ad() {
  for _ in 1 2 3; do
    ad_visible || return 0
    sleep 6
    adb shell input tap 1014 150; sleep 2
    ad_visible || return 0
    adb shell input keyevent KEYCODE_BACK; sleep 2
  done
  log "RESULT FAIL dismiss: ad still on screen"
  fresh
}
# Opens and leaves two screens: four counted actions that are each allowed to show the ad.
browse() { ui scroll-tap-exact "Colors"; sleep 3; back; open_settings; sleep 2; back; }

log "PHASE A: fresh install, no ad in the first 7 minutes"
adb shell pm clear "$PKG" > /dev/null
T0=$(date +%s)
fresh
log "first launch at $T0"
shot first_launch
for page in 2 3 4; do clear_anr; adb shell input tap 540 2206; sleep 2; done
clear_anr; adb shell input tap 540 2206; sleep 8; clear_anr
shot home
browse
snap early_no_ad none "$T0"

log "PHASE B: first allowed action after 7 minutes shows the ad"
wait_until "$T0" 440
open_settings; sleep 5
T1=$(date +%s)
snap first_ad ad "$T0"
dismiss_ad
back

log "PHASE C: inside the gap, several allowed actions show nothing"
browse
browse
snap gap_no_ad none "$T1"

log "PHASE D: after the gap a mid-edit action shows the ad only after a 3 second hold"
wait_until "$T1" 440
ui scroll-tap "Show a clock when the screen turns off"
check hold_early none "$T1"
sleep 8
T2=$(date +%s)
snap hold_done ad "$T1"
dismiss_ad

log "PHASE E: a count-only action never shows the ad, the next allowed action does"
wait_until "$T2" 440
ui scroll-tap "Go ad-free"; sleep 5; clear_anr
snap premium_no_ad none "$T2"
back
snap premium_back_no_ad none "$T2"
open_settings; sleep 5
T3=$(date +%s)
snap allowed_shows_ad ad "$T2"
dismiss_ad

log "PHASE F: the gap survives a restart"
fresh
browse
snap restart_gap_no_ad none "$T3"

adb logcat -d -v threadtime | grep -a -E 'AndroidRuntime|FATAL EXCEPTION' | tail -n 200 > "$OUT/logcat_app.txt"
log "done: $count screenshots"
exit 0
