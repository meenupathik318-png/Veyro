#!/bin/bash
# Runs on a virtual phone: the self test, pictures of every page, then the small release app: does it start, how fast, how much memory.
R=results/; mkdir -p $R; P=in.veyro.app
REAL=$(which adb); adb() { timeout ${T:-90} "$REAL" "$@"; }                               # a virtual phone that dies must not hang the test
adb wait-for-device; adb shell settings put global window_animation_scale 1
adb shell settings put global hide_error_dialogs 1; sleep 20
adb logcat -c; "$REAL" logcat -v time -s Veyro:V StandIn:I AndroidRuntime:E > $R/live.txt 2>/dev/null &
adb install -r -g out/debug.apk; adb install -r -g out/standin.apk
adb shell am set-debug-app --persistent com.android.chrome; adb shell "echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"
adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell appops set $P GET_USAGE_STATS allow; adb shell appops set $P android:get_usage_stats allow
adb shell appops set $P ACTIVATE_VPN allow; adb shell appops set $P PROJECT_MEDIA allow
# the main version first, then the one with hands on top of it
T=60 adb logcat -d -s StandIn:I | tail -3 >/dev/null
adb uninstall $P; adb install -r -g out/lite-debug.apk; adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell appops set $P PROJECT_MEDIA allow
T=1200 adb shell am instrument -w $P/.SelfTest | tee $R/standard.txt; adb logcat -d -s StandIn:I | tail -20 > $R/standin-standard.txt; adb shell cmd role remove-role-holder --user 0 android.app.role.ASSISTANT $P 2>/dev/null
for f in $(adb shell ls /sdcard/Android/data/$P/files/ | tr -d '\r'); do adb pull /sdcard/Android/data/$P/files/$f $R/; done
# Android closes and restarts Veyro in the background, as phones do when memory is short: the orb has to come back, get the microphone, and react to a finger
where() { adb shell dumpsys window windows | tr -d '\r' | awk '/Window #.*in.veyro.app/{f=1} f&&/(mFrame|[^a-zA-Z]frame)=\[/{print;f=0}' | grep -oE "[fF]rame=\[[-0-9]+,[-0-9]+\]\[[-0-9]+,[-0-9]+\]" | tr -c '0-9\n-' ' ' | awk '$4-$2<700 && $3>$1'; }
types() { adb shell dumpsys activity services $P | tr -d '\r' | grep -oE 'types=[0-9a-fxA-F]+|mAllowWhileInUse[A-Za-z]*=[a-zA-Z0-9_]+|isForeground=[a-z]+' | sort -u | tr '\n' ' '; }
again() {
  echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="ready" value="true" /><boolean name="wake" value="true" /></map>' > /tmp/settings.xml
  adb shell am force-stop $P; adb push /tmp/settings.xml /data/local/tmp/ >/dev/null; adb shell "run-as $P mkdir -p shared_prefs"; adb shell "run-as $P cp /data/local/tmp/settings.xml shared_prefs/settings.xml"; adb shell "run-as $P cat shared_prefs/settings.xml" | tail -1
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell cmd role remove-role-holder --user 0 android.app.role.ASSISTANT $P 2>/dev/null; adb shell settings delete secure voice_interaction_service >/dev/null; adb shell am start -n $P/.MainActivity; sleep 5; adb shell input keyevent KEYCODE_HOME; sleep 4
  echo "first start: $(types) orb at $(where | head -1)"
  O=$(adb shell pidof $P | tr -d '\r'); adb logcat -c 2>/dev/null; adb shell su 0 kill -9 $O || adb shell am crash $P
  for i in $(seq 1 45); do sleep 2; N=$(adb shell pidof $P | tr -d '\r'); [ -n "$N" ] && [ "$N" != "$O" ] && break; done; sleep 6
  echo "restarted after $((i*2)) s: process $O -> $N, $(types) (0x80 is the microphone)"
  adb shell dumpsys audio | grep -iE "in.veyro|silenced" | tail -3; adb logcat -d -s Veyro:V | tail -8; adb logcat -d | grep -iE "veyro" | grep -iE "restart|crash|died|FGS|foreground" | tail -6 | cut -c1-240
  set -- $(where | head -1); echo "orb at $*"; adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/again-1.png >/dev/null
  if [ -z "$4" ]; then echo "RESTART FAILED: no orb"; return; fi
  adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); sleep 3; adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/again-2.png >/dev/null
  echo "after the tap: $(types)"; where; [ "$(where | awk '{print $3-$1}' | sort -n | tail -1)" -gt 300 ] && echo "RESTART PASSED" || echo "RESTART FAILED: the tap did nothing"
}
again 2>&1 | tee $R/again.txt
# what the PC installer does after a yes, on a phone where nothing is allowed yet
adb uninstall $P; adb install -r out/debug.apk; adb push download/veyro-setup.sh /data/local/tmp/ >/dev/null; adb shell sh /data/local/tmp/veyro-setup.sh assistant 2>&1 | tee $R/setup.txt; adb shell sh /data/local/tmp/veyro-setup.sh 2>&1 | tail -1 | tee -a $R/setup.txt; adb shell cmd role remove-role-holder --user 0 android.app.role.ASSISTANT $P 2>/dev/null
adb uninstall $P; adb install -r -g out/debug.apk; adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell appops set $P GET_USAGE_STATS allow; adb shell appops set $P ACTIVATE_VPN allow; adb shell appops set $P PROJECT_MEDIA allow
[ -n "$ONLY_STANDARD" ] && echo "skipped PASSED" > $R/selftest.txt || T=1250 adb shell am instrument -w $P/.SelfTest | tee $R/selftest.txt; adb get-state >/dev/null 2>&1 || { echo "THE VIRTUAL PHONE DIED" | tee -a $R/selftest.txt; tail -5 $R/live.txt; exit 0; }
 adb logcat -d -s StandIn:I | tail -20 > $R/standin.txt
for f in $(adb shell ls /sdcard/Android/data/$P/files/ | tr -d '\r'); do adb pull /sdcard/Android/data/$P/files/$f $R/; done
adb logcat -d -s AndroidRuntime:E ActivityManager:W Veyro:V | tail -250 > $R/log.txt
adb shell am start -a android.intent.action.VIEW -d https://m.youtube.com/shorts/0uVtE_hjIl4 com.android.chrome; sleep 14; adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png $R/chrome-shorts.png; adb shell am force-stop com.android.chrome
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
pkill -f "logcat -v time"; exit 0
