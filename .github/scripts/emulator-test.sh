#!/usr/bin/env bash
# Runs inside the emulator (reactivecircus/android-emulator-runner).
# Installs the debug APK, opens every screen by its accessibility label, screenshots each one,
# and fails if a screen can't be reached, the app crashed, or React Native logged a JS error.
# When a view is missing, everything that IS on screen is printed, so failures are readable from the log.
set -u
PKG=com.mysoftwares.dialer.debug
APK=$(ls android/app/build/outputs/apk/debug/*.apk | head -1)
FIND=.github/scripts/find_view.py
mkdir -p shots
FAIL=0

# Read the view tree. Never reuse an old file: uiautomator fails ("could not get idle state") while a view
# keeps changing, e.g. a ticking call timer, and a stale dump would describe the previous screen.
dump() {
  adb shell rm -f /sdcard/ui.xml
  local out; out=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1)
  if ! adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; then : > ui.xml; DUMP_ERR="$out"; else DUMP_ERR=""; fi
}
# Wait up to $2 s for a line matching $1 in the app's log.
wait_log() { for _ in $(seq 1 "$2"); do adb logcat -d -s ReactNativeJS:* DialerCall:* | grep -q "$1" && return 0; sleep 1; done; return 1; }
shot() { adb exec-out screencap -p > "shots/$1.png"; echo "screenshot $1"; }
on_screen() { dump; python3 "$FIND" ui.xml --list; }

# Close "isn't responding" pop-ups a slow emulator can show. For another app (e.g. the launcher) close it;
# for Dialer itself wait, so a slow start isn't turned into a kill.
dismiss_popups() {
  dump
  local labels
  labels=$(python3 "$FIND" ui.xml --list)
  case "$labels" in
    *"Dialer isn't responding"*) set -- "Wait" ;;
    *"isn't responding"*|*"keeps stopping"*) set -- "Close app" "OK" ;;
    *) return 0 ;;
  esac
  for label in "$@"; do
    XY=$(python3 "$FIND" ui.xml "$label")
    if [ -n "$XY" ]; then echo "dismissing system pop-up: ${labels%% | *} -> $label"; adb shell input tap $XY; sleep 3; return 0; fi
  done
}

# Wait up to $2 seconds (default 20) for a view labelled $1; prints its centre.
wait_for() {
  local want=$1 secs=${2:-20} XY=""
  for _ in $(seq 1 $((secs / 2))); do
    dump
    XY=$(python3 "$FIND" ui.xml "$want")
    [ -n "$XY" ] && { echo "$XY"; return 0; }
    sleep 2
  done
  return 1
}

# Tap the view labelled $1 (content-desc, or text). Missing = test failure (plus what was on screen).
tap() {
  local XY
  if ! XY=$(wait_for "$1" "${2:-20}"); then
    dismiss_popups
    XY=$(wait_for "$1" 6) || { echo "::error::No view labelled '$1'. On screen: $(on_screen)"; FAIL=1; return 1; }
  fi
  adb shell input tap $XY
  sleep 2
}

# Like tap, but missing is only a warning (steps that depend on emulator telephony).
soft_tap() {
  local XY
  if XY=$(wait_for "$1" "${2:-12}"); then adb shell input tap $XY; sleep 2; return 0; fi
  echo "::warning::'$1' not found. On screen: $(on_screen)"
  return 1
}

# Test-machine settings: no crash/ANR pop-ups from other apps, and give the freshly booted system time to settle.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0
sleep 30

adb install -r -g "$APK" || exit 1

# Make Dialer the phone app (skips the welcome screen, lets it receive the test call). Slow emulators can time out: retry.
ROLE=0
for i in 1 2 3; do
  if adb shell cmd role add-role-holder android.app.role.DIALER "$PKG" >/dev/null 2>&1; then ROLE=1; break; fi
  echo "role attempt $i failed, retrying"; sleep 10
done
[ $ROLE -eq 1 ] || echo "::warning::could not make Dialer the default phone app; the welcome screen will be tested instead"

adb logcat -c
adb shell am start -W -n "$PKG/com.mysoftwares.dialer.MainActivity"
sleep 5
dismiss_popups

# Either the main screen (Recents tab) or the one-time welcome screen appears.
if [ $ROLE -eq 0 ] || ! wait_for "Recents" 30 >/dev/null; then
  shot 00-welcome
  tap "Not now" 30
fi
wait_for "Recents" 30 >/dev/null || { echo "::error::Main screen never appeared. On screen: $(on_screen)"; FAIL=1; }
shot 01-recents

tap "Favourites" && shot 02-favourites
tap "Contacts" && shot 03-contacts
tap "Keypad" && shot 04-keypad
for d in 5 5 5 1 2 3 4; do adb shell input text "$d"; done
shot 04b-keypad-typed
tap "Settings" && shot 05-settings
tap "Updates" && shot 06-settings-updates
tap "Back"
tap "Back"
tap "Recents" && shot 07-recents-again

# Ring the emulator and drive the React Native call screen (warnings only: emulator telephony can be flaky).
# While the phone is in use Android shows the incoming call as a heads-up notification with Answer/Decline.
if [ $ROLE -eq 1 ]; then
  adb logcat -c
  adb emu gsm call 5551234
  sleep 6
  shot 08-incoming
  # The heads-up notification is not in the app's view tree, so open our call screen from the in-app banner.
  soft_tap "Open call screen" 15
  if XY=$(wait_for "Answer" 20); then
    echo "Answer button at $XY"
    adb shell input tap $XY
    if wait_log "screen=active" 10; then echo "PASS: call answered, call screen switched to the in-call controls"
    else echo "::warning::call screen did not switch to the in-call controls"; fi
    sleep 3; shot 09-in-call
    dump; [ -n "$DUMP_ERR" ] && echo "(view tree unreadable during the call, as expected with a ticking timer: $DUMP_ERR)"
    echo "--- caller hangs up ---"
    adb emu gsm cancel 5551234
    if wait_log "screen=ended" 10; then echo "PASS: call-ended screen shown"; sleep 1; shot 10-call-ended
    else echo "::warning::call-ended screen not shown"; fi
    sleep 8
    echo "--- app log (native call state -> bridge -> JS -> screen) ---"
    adb logcat -d -s DialerCall:* ReactNativeJS:* AndroidRuntime:E | tail -40
  else
    echo "::warning::'Answer' not found. On screen: $(on_screen)"
  fi
  adb emu gsm cancel 5551234 >/dev/null 2>&1
  sleep 6
fi

adb logcat -d > shots/logcat.txt
if ! adb shell pidof "$PKG" >/dev/null; then echo "::error::App process is not running"; FAIL=1; fi
if grep -E "FATAL EXCEPTION|ReactNativeJS.*(Error|Exception)|Invariant Violation" shots/logcat.txt; then
  echo "::error::Crash or JS error in logcat (see shots/logcat.txt)"; FAIL=1
fi
grep -E "ReactNativeJS" shots/logcat.txt | tail -20 || true
exit $FAIL
