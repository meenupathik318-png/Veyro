#!/bin/bash
# Runs on a virtual phone: the self test, pictures of every page, then the small release app: does it start, how fast, how much memory.
R=results/; mkdir -p $R; P=in.veyro.app
adb wait-for-device; adb shell settings put global window_animation_scale 1
adb shell settings put global hide_error_dialogs 1; sleep 20
[ -n "$MODELS_TOKEN" ] && curl -sS -m 40 -w '\nHTTP %{http_code} %{redirect_url}\n' https://models.github.ai/inference/chat/completions -H "Authorization: Bearer $MODELS_TOKEN" -H 'Content-Type: application/json' -d '{"model":"openai/gpt-4.1-mini","messages":[{"role":"user","content":"Say hi"}],"max_tokens":10}' > $R/ai-check.txt 2>&1
adb logcat -c
adb install -r -g out/debug.apk; adb install -r -g out/standin.apk
adb shell am set-debug-app --persistent com.android.chrome; adb shell "echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"
adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell appops set $P GET_USAGE_STATS allow; adb shell appops set $P android:get_usage_stats allow
adb shell appops set $P ACTIVATE_VPN allow; adb shell appops set $P PROJECT_MEDIA allow
timeout 900 adb shell am instrument -w ${MODELS_TOKEN:+-e token $MODELS_TOKEN -e model openai/gpt-4.1-mini} $P/.SelfTest | tee $R/selftest.txt; adb logcat -d -s StandIn:I | tail -20 > $R/standin.txt
for f in $(adb shell ls /sdcard/Android/data/$P/files/ | tr -d '\r'); do adb pull /sdcard/Android/data/$P/files/$f $R/; done
adb logcat -d -s AndroidRuntime:E ActivityManager:W Veyro:V | tail -250 > $R/log.txt
adb uninstall $P
A=out/release-test.apk; [ -f download/Veyro.apk ] && [ "$(cat download/version.txt 2>/dev/null)" = "$(grep -oE "versionName .*" app/build.gradle | cut -d"'" -f2)" ] && A=download/Veyro.apk; echo "testing $A" | tee $R/startup.txt
[ $A = download/Veyro.apk ] && [ -f download/previous.apk ] && adb install -g download/previous.apk && echo "updating over the previous version" >> $R/startup.txt
adb install -r -g $A || echo "INSTALL FAILED" >> $R/startup.txt
for i in 1 2 3 4 5; do adb shell am force-stop $P; sleep 1; adb shell am start -W -n $P/.MainActivity | grep -E "TotalTime|Status"; done | tee -a $R/startup.txt
sleep 3; adb shell dumpsys meminfo $P | grep -E "TOTAL|Java Heap|Native Heap|Graphics" | head -8 | tee $R/memory.txt
adb shell dumpsys package $P | grep -E "codePath|dataDir" >> $R/memory.txt
echo "idle on the home page, 10 s:" >> $R/memory.txt; PID=$(adb shell pidof $P | tr -d '\r'); A=$(adb shell cat /proc/$PID/stat | awk '{print $14+$15}'); sleep 10; B=$(adb shell cat /proc/$PID/stat | awk '{print $14+$15}'); echo "cpu of one core: $(( (B-A) / 10 ))%" >> $R/memory.txt
adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/release.png
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 3; adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/landscape.png
adb shell settings put system user_rotation 0; adb shell settings put system font_scale 1.3; sleep 3; adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/bigtext.png
adb logcat -d -s AndroidRuntime:E | tail -60 >> $R/log.txt
# the key for the free test AI must never end up in the published results
[ -n "$MODELS_TOKEN" ] && grep -rlF -- "$MODELS_TOKEN" $R | xargs -r sed -i "s/$MODELS_TOKEN/***/g"
exit 0
