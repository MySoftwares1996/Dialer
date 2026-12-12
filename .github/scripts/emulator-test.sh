#!/usr/bin/env bash
# Runs inside the emulator (reactivecircus/android-emulator-runner).
# Installs the debug APK, opens every screen by its accessibility label, screenshots each one,
# and fails if the app crashed or React Native logged a JS error.
set -u
PKG=com.mysoftwares.dialer.debug
APK=$(ls android/app/build/outputs/apk/debug/*.apk | head -1)
mkdir -p shots
FAIL=0

adb install -r -g "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.mysoftwares.dialer.MainActivity"
sleep 12

shot() { adb exec-out screencap -p > "shots/$1.png"; echo "screenshot $1"; }

# Tap the centre of the first view whose content-desc equals $1.
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  XY=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
for n in ET.parse('ui.xml').iter('node'):
    if n.get('content-desc') == want:
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  if [ -z "$XY" ]; then echo "::error::No view labelled '$1'"; FAIL=1; return 1; fi
  adb shell input tap $XY
  sleep 3
}

shot 01-recents
tap "Favourites" && shot 02-favourites
tap "Contacts" && shot 03-contacts
tap "Keypad" && shot 04-keypad
for d in 5 5 5 1 2 3 4; do adb shell input text "$d"; done
tap "Settings" && shot 05-settings
tap "Back"
tap "Recents" && shot 06-recents-again

adb logcat -d > shots/logcat.txt
if ! adb shell pidof "$PKG" >/dev/null; then echo "::error::App process is not running"; FAIL=1; fi
if grep -E "FATAL EXCEPTION|ReactNativeJS.*(Error|Exception)|Invariant Violation" shots/logcat.txt | grep -v "^--"; then
  echo "::error::Crash or JS error in logcat (see shots/logcat.txt)"; FAIL=1
fi
exit $FAIL
