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
# A full-screen ad shows a "Close" button; Android's one-time full-screen tip also means something took over the screen.
ad_visible() {
  python3 scripts/emu_ui.py has "Close" > /dev/null || python3 scripts/emu_ui.py has "Viewing full screen" > /dev/null
}
snap() {
  shot "$1"
  if ad_visible; then log "RESULT AD ON SCREEN at $1, $(since "$2")s after the reference point"
  else log "RESULT no ad at $1, $(since "$2")s after the reference point"; fi
}
dismiss_ad() {
  ui tap "Got it"; sleep 1
  ui tap "Close"; sleep 2
  if ad_visible; then adb shell input keyevent KEYCODE_BACK; sleep 2; fi
  if ad_visible; then fresh; fi
}

log "PHASE A: fresh install, first launch, many counted actions in the first minutes"
adb shell pm clear "$PKG" > /dev/null
fresh
T0=$(date +%s)
log "first launch at $T0"
clear_anr
shot first_launch
for page in 2 3 4; do clear_anr; adb shell input tap 540 2206; sleep 2; done
clear_anr; adb shell input tap 540 2206; sleep 8; clear_anr
shot home
ui tap-near "Always-on clock" -339 -120; sleep 3; back
open_settings; back
ui scroll-tap-exact "Colors"; sleep 3; back
open_settings; back
snap early_no_ad "$T0"

log "PHASE B: first ad needs 7 minutes after first launch"
wait_until "$T0" 430
open_settings
sleep 5
snap first_ad_expected "$T0"
T1=$(date +%s)
dismiss_ad
snap after_first_ad_dismissed "$T1"

log "PHASE C: right after an ad, no second ad even with many actions"
for _ in 1 2; do ui scroll-tap-exact "Colors"; sleep 3; back; open_settings; back; done
snap no_second_ad "$T1"

log "PHASE D: after 7 minutes a mid-edit action shows the ad only after a 3 second hold"
wait_until "$T1" 430
ui scroll-tap "Show a clock when the screen turns off"
sleep 1
snap hold_one_second_after_action "$T1"
sleep 6
snap hold_after_six_seconds "$T1"
T2=$(date +%s)
dismiss_ad

log "PHASE E: a count-only action never shows the ad, the next allowed action does"
wait_until "$T2" 430
ui scroll-tap "Go ad-free"; sleep 5; clear_anr
snap count_only_premium_open "$T2"
back
snap after_back_from_premium "$T2"
open_settings
sleep 5
snap allowed_action_shows_ad "$T2"
dismiss_ad

adb logcat -d -v threadtime | grep -a -E 'AndroidRuntime|FATAL EXCEPTION' | tail -n 200 > "$OUT/logcat_app.txt"
log "done: $count screenshots"
exit 0
