#!/usr/bin/env bash
# Runs on a booted emulator: installs the APK, makes it the phone app, opens every tab, and prints
# screenshots (base64 PNG) plus crashes/JS errors into the log. Exits non-zero if the app crashed.
set -u
APK="$1"
PKG=com.mysoftwares.dialer
adb wait-for-device
# Root lets the script open the (private) call screen directly.
adb root >/dev/null 2>&1 || true
adb wait-for-device
adb shell wm size 540x960
adb shell wm density 200
adb install -r "$APK" || { echo "::error::install failed"; exit 1; }
for p in READ_CONTACTS WRITE_CONTACTS READ_CALL_LOG WRITE_CALL_LOG CALL_PHONE READ_PHONE_STATE POST_NOTIFICATIONS; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null
done
adb shell cmd role add-role-holder --user 0 android.app.role.DIALER $PKG || echo "could not make it the default phone app"
# Sample data so the lists and the contact page have something to show.
adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n: >/dev/null
RAW=$(adb shell content query --uri content://com.android.contacts/raw_contacts --projection _id | head -1 | sed 's/.*_id=\([0-9]*\).*/\1/')
adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RAW --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Rami\\ Reddy --bind data2:s:Rami --bind data3:s:Reddy >/dev/null
adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RAW --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:"+918466086082" --bind data2:i:2 >/dev/null
# The same number saved a second time under another name, for the contact cleaner.
adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n: >/dev/null
RAW2=$((RAW + 1))
adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RAW2 --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Zed\\ Dupe --bind data2:s:Zed --bind data3:s:Dupe >/dev/null
adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RAW2 --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:"08466086082" --bind data2:i:2 >/dev/null
echo "raw contacts: first=$RAW second=$RAW2"
adb shell content query --uri content://com.android.contacts/contacts --projection _id:display_name | head -5
NOW=$(( $(date +%s) * 1000 ))
for k in 1 2 3; do
  adb shell content insert --uri content://call_log/calls --bind number:s:+918466086082 --bind type:i:$(( k % 3 + 1 )) --bind date:l:$(( NOW - k * 3600000 )) --bind duration:i:$(( k * 70 )) >/dev/null
done
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 25

shot() {
  adb exec-out screencap -p > "/tmp/$1.png"
  echo "::group::screenshot $1 ($(wc -c < /tmp/$1.png) bytes)"
  base64 -w0 "/tmp/$1.png"; echo
  echo "::endgroup::"
}
shot start
W=540
Y=866
# The bar is an expanding pill: the open tab is 158 px wide, the others 114 px, so the centres move as it changes.
for i in 0 1 2 3; do
  case $i in 0) X=77;; 1) X=235;; 2) X=349;; 3) X=463;; esac
  adb shell input tap $X $Y
  sleep 4
  shot "tab$i"
done

# Contact page: the first contact in the list.
adb shell input tap 330 $Y
sleep 3
adb shell input tap 270 265
sleep 4
shot contact
adb shell input swipe 270 700 270 250 400
sleep 2
shot contact2
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 4
adb shell input tap 330 $Y
sleep 3
# Settings: the gear at the top right, then scroll down the page.
adb shell input tap 497 68
sleep 4
shot settings
adb shell input tap 270 294
sleep 3
shot calls_top
adb shell input swipe 270 700 270 300 400
sleep 2
shot calls
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell input tap 270 574
sleep 3
shot cleaner
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell input tap 270 360
sleep 3
shot voice
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell input swipe 270 750 270 250 400
sleep 2
shot settings2
adb shell input swipe 270 750 270 250 400
sleep 2
shot settings3
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 3

# A simulated incoming call: ringing screen, then answered (active call), then hung up (call summary).
adb emu gsm call 5551234567 || echo "could not simulate a call"
sleep 6
# On an emulator Android shows a banner instead of opening the call screen: open it, as a real lock-screen call would.
show_call() { adb shell am start -n $PKG/.call.InCallActivity >/dev/null 2>&1; sleep 3; }
shot ringing
adb shell input keyevent KEYCODE_CALL
sleep 5
show_call
shot active
adb emu gsm cancel 5551234567
sleep 3
show_call
shot ended

# Another app in use (Android Settings), then a call: our call screen should open over it.
adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1
sleep 4
adb emu gsm call 5557654321
sleep 6
shot ringing_other_app
adb emu gsm cancel 5557654321
sleep 4
# With "Display over other apps" allowed: the incoming pop-up over another app, then the call pill after answering.
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
# (Android's own Settings app hides other apps' overlays, so use the home screen as the "other app".)
adb shell input keyevent KEYCODE_HOME
sleep 4
adb emu gsm call 5557654321
sleep 6
shot popup
adb shell input keyevent KEYCODE_CALL
sleep 5
shot pill
adb emu gsm cancel 5557654321
sleep 4
echo "::group::overlay"
adb logcat -d | grep -E "Dialer.overlay|Dialer.call" | tail -30
adb shell dumpsys window windows | grep -iE "Window #.*$PKG|TYPE_APPLICATION_OVERLAY|isVisible" | head -10
echo "::endgroup::"
adb shell appops set $PKG SYSTEM_ALERT_WINDOW deny
# A saved contact calling (name instead of a number).
adb emu gsm call +918466086082
sleep 6
shot ringing_known
# The notification shade while it rings (the same call as a notification card).
adb shell cmd statusbar expand-notifications
sleep 2
shot ringing_shade
adb shell cmd statusbar collapse
adb emu gsm cancel +918466086082
sleep 3
# A promotional (140-series) number.
adb emu gsm call 1400123456
sleep 6
shot ringing_spam
adb emu gsm cancel 1400123456
sleep 3
# A phone with a PIN, screen off: the lock-screen version (slide to answer).
adb shell locksettings set-pin 1234 >/dev/null 2>&1
adb shell input keyevent KEYCODE_SLEEP
sleep 3
adb emu gsm call 5557654321
sleep 7
shot ringing_locked
adb emu gsm cancel 5557654321
sleep 3
adb shell input keyevent KEYCODE_WAKEUP
adb shell locksettings clear --old 1234 >/dev/null 2>&1

echo "::group::errors"
adb logcat -d -s AndroidRuntime:E ReactNativeJS:E ReactNative:E 'Dialer.*:I' '*:F' | tail -150
echo "::endgroup::"
if adb logcat -d -s AndroidRuntime:E | grep -q "FATAL EXCEPTION"; then
  echo "::error::the app crashed on the emulator"; exit 1
fi
adb shell pidof $PKG >/dev/null || { echo "::error::the app is not running"; exit 1; }
