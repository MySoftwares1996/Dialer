#!/usr/bin/env bash
# Runs inside the emulator (reactivecircus/android-emulator-runner). Pull screenshots whether or not the test passed.
./gradlew connectedDebugAndroidTest --stacktrace
CODE=$?
mkdir -p shots
adb pull /sdcard/Android/data/com.mysoftwares.dialer.debug/files/shots/. shots/ || echo "no screenshots to pull"
exit $CODE
