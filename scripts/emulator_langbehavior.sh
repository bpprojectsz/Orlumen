#!/usr/bin/env bash
# Language behaviour (manual choice, restart, system default, system change while installed) and large font sizes.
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

SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
log "android sdk $SDK"
label() {   # $1 = resource folder suffix ('' for English): the Home "Settings" card text
  python3 - "$1" <<'PY'
import sys, xml.dom.minidom
folder = "values" + ("-" + sys.argv[1] if sys.argv[1] else "")
doc = xml.dom.minidom.parse(f"app/src/main/res/{folder}/strings.xml")
print(next(n.firstChild.data for n in doc.getElementsByTagName("string") if n.getAttribute("name") == "home_settings"))
PY
}
expect() {   # $1 = check name, $2 = resource folder suffix
  sleep 2; swipe_top
  local verdict=FAIL
  python3 scripts/emu_ui.py has "$(label "$2")" > /dev/null && verdict=PASS
  log "RESULT $verdict $1: expected Home in '${2:-en}'"
  shot "$1"
}
set_system_locale() {
  adb root > /dev/null 2>&1; sleep 3
  adb shell setprop persist.sys.locale "$1"
  adb shell setprop ctl.restart zygote
  sleep 20; adb wait-for-device
  for _ in $(seq 1 60); do adb shell pm path android > /dev/null 2>&1 && break; sleep 3; done
  sleep 30
  adb shell settings put global hide_error_dialogs 1
  log "system locale: $(adb shell getprop persist.sys.locale | tr -d '\r')"
  clear_anr
}

fresh; expect start_english ""
if [ "$SDK" -ge 33 ]; then
  setlocale de; fresh; expect manual_de_after_restart de
  adb shell cmd locale set-app-locales "$PKG" | tee -a "$OUT/flow.log"; sleep 3; fresh; expect back_to_system_default ""
fi
set_system_locale ja-JP; fresh; expect system_ja_while_installed ja
if [ "$SDK" -ge 33 ]; then
  setlocale de; fresh; expect manual_de_beats_system_ja de
  adb shell cmd locale set-app-locales "$PKG" | tee -a "$OUT/flow.log"; sleep 3; fresh; expect default_follows_ja_again ja
fi
set_system_locale en-US; fresh; expect system_back_to_english ""

ui scroll-tap-exact "Settings"; sleep 3; ui scroll-tap "Language"; sleep 4; shot language_row_target
adb shell input keyevent KEYCODE_BACK; sleep 2

# Large fonts. Below Android 13 the language comes from the system, so only English is checked there.
if [ "$SDK" -ge 33 ]; then FONT_LANGS="en de ja ar"; else FONT_LANGS="en"; fi
for scale in 1.3 2.0; do
  adb shell settings put system font_scale "$scale"
  for L in $FONT_LANGS; do
    [ "$SDK" -ge 33 ] && setlocale en
    fresh; [ "$SDK" -ge 33 ] && setlocale "$L"
    swipe_top; shot "font${scale}_${L}_home1"; swipe_up; shot "font${scale}_${L}_home2"
    swipe_top
    [ "$SDK" -ge 33 ] && setlocale en
    ui scroll-tap-exact "Settings"; sleep 3
    [ "$SDK" -ge 33 ] && setlocale "$L"
    swipe_top; shot "font${scale}_${L}_settings1"; swipe_up; shot "font${scale}_${L}_settings2"
  done
done
adb shell settings put system font_scale 1.0
finish
