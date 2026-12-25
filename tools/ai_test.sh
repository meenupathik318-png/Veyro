#!/bin/bash
# The long spoken request, planned and carried out by a small open language model instead of the pretend one.
R=results; P=in.veyro.app; mkdir -p $R
timeout 60 adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 15; adb logcat -c
timeout 120 adb install -r -g out/debug.apk; timeout 60 adb install -r -g out/standin.apk
adb shell am set-debug-app --persistent com.android.chrome; adb shell "echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
timeout 1500 adb shell am instrument -w -e only real -e token none -e model local -e base http://10.0.2.2:8080/v1 $P/.SelfTest | tee $R/selftest.txt
timeout 20 adb logcat -d -s StandIn:I | tail -20 > $R/standin.txt; timeout 20 adb logcat -d -s Veyro:V AndroidRuntime:E System.err:W | tail -200 > $R/log.txt
for f in $(timeout 20 adb shell ls /sdcard/Android/data/$P/files/ | tr -d '\r'); do timeout 30 adb pull /sdcard/Android/data/$P/files/$f $R/; done
exit 0
