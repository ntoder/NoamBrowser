#!/bin/bash
set +e
# Installs and opens the app, taps through the main screens, then prints crashes and screenshots (base64, one line each).
APK=android/app/build/outputs/apk/release/app-release.apk
adb install -r "$APK" || exit 1
adb logcat -c
read W H < <(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | tr x ' ')
tap() { adb shell input tap $(( W * $1 / 1000 )) $(( H * $2 / 1000 )); sleep "${3:-2}"; }
shot() { timeout 30 adb shell screencap -p /sdcard/s.png && timeout 30 adb pull /sdcard/s.png /tmp/s.png >/dev/null 2>&1 && (convert /tmp/s.png -resize 35% -quality 70 /tmp/s.jpg 2>/dev/null || cp /tmp/s.png /tmp/s.jpg) && echo "SHOT $1 $(base64 -w0 /tmp/s.jpg)" || echo "SHOT-FAILED $1"; }
alive() { adb shell pidof com.noamtoder.browser >/dev/null && echo "ALIVE $1" || echo "NOT RUNNING after $1"; }
adb shell am start -W -n com.noamtoder.browser/.MainActivity; sleep 10; alive start; shot start
tap 500 80; adb shell input text "example.com"; adb shell input keyevent 66; sleep 8; alive page; shot page
tap 800 80 3; alive tabgrid; shot tabgrid; adb shell input keyevent 4; sleep 1
tap 930 80 2; alive menu; shot menu; adb shell input keyevent 4; sleep 1
# settings dialog: open the menu, go to the end, tap Settings
tap 930 80 2; adb shell input keyevent 123; sleep 1; shot menu-end; adb shell input keyevent 4; sleep 1
adb shell am start -a android.intent.action.VIEW -d "https://en.wikipedia.org/wiki/Web_browser" com.noamtoder.browser; sleep 9; alive link; shot link
echo "=== crash log ==="; adb logcat -d -b crash | tail -60
exit 0
