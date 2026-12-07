#!/bin/bash
set +e
# Installs and opens the app, taps through the main screens, then prints crashes and screenshots (base64, one line each).
APK=android/app/build/outputs/apk/release/app-release.apk
adb install -r "$APK" || exit 1
adb logcat -c
read W H < <(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | tr x ' ')
tap() { adb shell input tap $(( W * $1 / 1000 )) $(( H * $2 / 1000 )); sleep "${3:-2}"; }
shot() { rm -f /tmp/s.png; timeout 30 adb emu screenrecord screenshot /tmp/s.png >/dev/null 2>&1; [ -s /tmp/s.png ] && (convert /tmp/s.png -resize 35% -quality 70 /tmp/s.jpg 2>/dev/null || cp /tmp/s.png /tmp/s.jpg) && echo "SHOT $1 $(base64 -w0 /tmp/s.jpg)" || echo "SHOT-FAILED $1"; }
alive() { adb shell pidof com.noamtoder.browser >/dev/null && echo "ALIVE $1" || echo "NOT RUNNING after $1"; }
adb shell am start -W -n com.noamtoder.browser/.MainActivity; sleep 10; alive start
tap 900 955 3; alive sheet; adb shell input keyevent 4; sleep 1
tap 700 955 3; alive tabgrid; adb shell input keyevent 4; sleep 1
tap 500 80; adb shell input text "example.com"; adb shell input keyevent 66; sleep 8; alive page
tap 900 955 3; alive sheet2; adb shell input keyevent 4; sleep 1
tap 60 80 2; alive siteinfo; adb shell input keyevent 4; sleep 1
adb shell am start -a android.intent.action.VIEW -d "https://en.wikipedia.org/wiki/Web_browser" com.noamtoder.browser; sleep 9; alive link
tap 700 955 3; alive tabgrid2; adb shell input keyevent 4; sleep 1
tap 900 955 3; tap 875 700 3; alive tile-reading; adb shell input keyevent 4; sleep 1
adb shell input keyevent 82; sleep 2; alive menukey; adb shell input keyevent 4; sleep 1
tap 700 955 1; adb shell input swipe $((W*7/10)) $((H*955/1000)) $((W*7/10)) $((H*955/1000)) 900; sleep 2; alive longpress-tabs; adb shell input keyevent 4
adb shell am start -a android.intent.action.VIEW -d "https://m.youtube.com/" com.noamtoder.browser; sleep 12; alive youtube
adb shell appops set com.noamtoder.browser ACTIVATE_VPN allow
adb shell am start -n com.noamtoder.browser/.MainActivity -a com.noamtoder.browser.VPN_ON; sleep 25; alive vpn
echo "VPN-LOG: $(adb logcat -d -s NoamVPN | tail -4 | tr '\n' '|')"
adb shell am start -a android.intent.action.VIEW -d "https://www.cloudflare.com/cdn-cgi/trace" com.noamtoder.browser; sleep 6; alive vpn-page
echo "=== crash log ==="; adb logcat -d -b crash | tail -60
exit 0
