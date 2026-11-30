#!/bin/bash
# Emulator smoke test (v1.2): installs the debug APK, walks through every main screen, saves screenshots
# and any crash to ui-shots/. Run by .github/workflows/ui-test.yml inside the Android emulator.
set -u
PKG=com.dhruvaxtechnologies.currentpulse
APK=android/app/build/outputs/apk/qa/app-qa.apk
OUT=ui-shots
T=android/ui-test
mkdir -p "$OUT"
log() { echo "== $*" | tee -a "$OUT/steps.txt"; }
shot() { sleep "${2:-2.5}"; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap() {  # tap "text" [nth]
  dump
  if P=$(python3 $T/find.py /tmp/ui.xml "$1" "${2:-0}"); then adb shell input tap $P; log "tap '$1' at $P"; sleep 1.5
  else log "NOT FOUND: '$1'"; cp /tmp/ui.xml "$OUT/notfound-$(echo "$1" | tr -c 'A-Za-z0-9' '_').xml"; fi
}
swipe_left() { adb shell input swipe 900 1100 150 1100 250; sleep 1.2; }
scroll_down() { adb shell input swipe 540 1500 540 500 350; sleep 1.2; }
seed() {  # copy test data into the app's private folder (debug build → run-as works)
  adb shell am force-stop $PKG
  adb shell "run-as $PKG mkdir -p files/feed/days shared_prefs"
  for f in $T/days/*.json; do
    n=$(basename "$f"); adb push "$f" /data/local/tmp/$n >/dev/null
    adb shell "cat /data/local/tmp/$n | run-as $PKG sh -c 'cat > files/feed/days/$n'"
  done
  adb push $T/cp.xml /data/local/tmp/cp.xml >/dev/null
  adb shell "cat /data/local/tmp/cp.xml | run-as $PKG sh -c 'cat > shared_prefs/cp.xml'"
}

adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb logcat -c

adb install -r "$APK" || { log "INSTALL FAILED"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null

log "1. first start in DARK theme: onboarding (then the app downloads the LIVE feed from GitHub Pages)"
adb shell "cmd uimode night yes"; sleep 1
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; shot 01-onboarding 5
tap "I understand and will check the official source"; tap "Next"; shot 02-onboarding-language
tap "Both — switch any time (EN / हि)"; tap "Next"; tap "Banking & Insurance"; tap "UPSC (Civil Services)"; shot 03-onboarding-exams
tap "Next"; tap "Next"; shot 04-onboarding-reminder
tap "Start learning"; sleep 12; shot 09-today-dark-first 3
adb shell "cmd uimode night no"; sleep 3; shot 10-today 3

log "2. daily session on live content"
tap "Start"; shot 12-reader-1
swipe_left; shot 13-reader-2
tap "हि"; shot 14-reader-hindi
tap "EN"
for i in 1 2 3 4 5 6; do tap "Next"; done
shot 15-session-end
tap "Start the quiz"; shot 16-quiz
tap "A"; shot 17-quiz-answered
for i in 1 2 3 4 5; do tap "Next question"; tap "B"; done
tap "See result"; shot 18-quiz-result
tap "Done"; shot 19-today-done 3
scroll_down; shot 11-today-scrolled
scroll_down; shot 11b-today-bottom

tap "Practice"; shot 20-practice
tap "Revision tables"; shot 20b-tables
adb shell input keyevent KEYCODE_BACK; sleep 1
tap "Weekly test"; shot 21-weekly-test
adb shell input keyevent KEYCODE_BACK; sleep 1
tap "Archive"; shot 22-archive
tap "Search all news"; adb shell input text "RBI"; sleep 1; adb shell input keyevent KEYCODE_BACK; shot 23-search
tap "Progress"; shot 24-progress
tap "Today"; sleep 1; adb shell input swipe 540 600 540 1700 300; sleep 1; tap "Settings"; shot 25-settings
scroll_down; scroll_down; shot 26-settings-2
scroll_down; scroll_down; scroll_down
dump; if P=$(python3 $T/find.py /tmp/ui.xml "Daily current affairs for exam students"); then
  Y=$(echo $P | cut -d' ' -f2); for i in 1 2 3 4 5 6 7 8; do adb shell input tap 115 $Y; sleep 0.3; done; shot 27-signature
  adb shell input keyevent KEYCODE_BACK; sleep 1
else log "NOT FOUND: About logo"; fi
adb shell input keyevent KEYCODE_BACK
tap "Today"; adb shell input keyevent KEYCODE_HOME; sleep 1

log "3. dark theme"
adb shell "cmd uimode night yes"; adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; shot 30-today-dark 4
tap "Practice"; shot 31-practice-dark
adb shell "cmd uimode night no"

log "4. process death while reading (reader spec lost) must not crash"
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 2; tap "Today"; tap "Read again"; sleep 1
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am kill $PKG; sleep 1
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; shot 40-after-process-death 4

log "5. widget + notification action paths"
adb shell am broadcast -n $PKG/.sync.ActionReceiver -a com.dhruvaxtechnologies.currentpulse.SNOOZE >/dev/null; sleep 1
adb shell am start -W -n $PKG/.ui.MainActivity --es open weekly >/dev/null; shot 41-open-weekly 4

cp "$APK" "$OUT/CurrentPulse-test.apk"   # the tested (minified, debug-signed) build, for installing by hand
adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt" "$OUT/crash.txt"; then log "CRASH FOUND"; else log "no crash"; fi
exit 0
