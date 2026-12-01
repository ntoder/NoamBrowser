#!/bin/bash
# Installs and opens the app, then prints crashes and screenshots (base64) so they can be read from the log.
APK=android/app/build/outputs/apk/release/app-release.apk
adb install -r "$APK" || exit 1
adb logcat -c
shot() { echo "SHOT-$1-BEGIN"; adb exec-out screencap -p | base64 -w0; echo; echo "SHOT-$1-END"; }
adb shell am start -W -n com.noamtoder.browser/.MainActivity
sleep 12
echo "=== running? ==="; adb shell pidof com.noamtoder.browser || echo "NOT RUNNING"
echo "=== crash log ==="; adb logcat -d -b crash; adb logcat -d | grep -E "AndroidRuntime|FATAL|noamtoder|chromium.*Error" | tail -80
shot start
adb shell input tap 400 140; sleep 1; adb shell input text "example.com"; adb shell input keyevent 66; sleep 8
echo "=== after loading a page ==="; adb shell pidof com.noamtoder.browser || echo "NOT RUNNING"; adb logcat -d -b crash | tail -40
shot page
adb shell am start -a android.intent.action.VIEW -d "https://www.wikipedia.org" com.noamtoder.browser; sleep 8
adb shell pidof com.noamtoder.browser || echo "NOT RUNNING after link"
shot link
adb logcat -d -b crash | tail -40
exit 0
