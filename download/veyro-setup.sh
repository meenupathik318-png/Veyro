# Runs on the phone, started over adb by Install-Veyro-from-PC.bat after you said yes there. It switches on what Veyro needs and says what worked. "assistant" as an
# argument also makes Veyro the phone's assistant app. Everything can be switched off again in the phone's settings.
P=in.veyro.app; S=$(getprop ro.build.version.sdk); BAD=0
ok() { echo "  [x] $1"; }
no() { echo "  [ ] $1: $2"; BAD=$((BAD+1)); }
grant() { pm grant $P android.permission.$1 2>/dev/null; if dumpsys package $P | grep -q "android.permission.$1: granted=true"; then ok "$2"; else no "$2" "allow it in Veyro's settings"; fi; }
if ! pm path $P >/dev/null 2>&1; then echo "  Veyro isn't on this phone yet."; exit 1; fi
grant RECORD_AUDIO "Microphone"
grant READ_CONTACTS "Contacts"
[ "$S" -ge 33 ] && grant POST_NOTIFICATIONS "Notifications"
op() { appops set $P $1 allow 2>/dev/null; if appops get $P $1 2>/dev/null | grep -q allow; then ok "$2"; else no "$2" "allow it in Veyro's settings"; fi; }
op SYSTEM_ALERT_WINDOW "Orb over other apps"
op GET_USAGE_STATS "Seeing which app is open"
appops set $P ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null
H=$P/$P.VeyroAccess
if dumpsys package $P | grep -q VeyroAccess; then
  A=$(settings get secure enabled_accessibility_services)
  case "$A" in *$P/*) ;; null|"") settings put secure enabled_accessibility_services $H 2>/dev/null;; *) settings put secure enabled_accessibility_services "$A:$H" 2>/dev/null;; esac
  settings put secure accessibility_enabled 1 2>/dev/null
  case "$(settings get secure enabled_accessibility_services)" in *$P/*) ok "Hands: tapping and typing in apps";; *) no "Hands: tapping and typing in apps" "switch it on in Veyro's settings";; esac
  N=$(cmd notification allow_listener $P/$P.Inbox 2>&1)
  L=$(settings get secure enabled_notification_listeners)
  case "$L" in *$P/*) ;; null|"") settings put secure enabled_notification_listeners $P/$P.Inbox 2>/dev/null;; *) settings put secure enabled_notification_listeners "$L:$P/$P.Inbox" 2>/dev/null;; esac
  case "$(settings get secure enabled_notification_listeners)" in *$P/*) ok "Reading and answering messages";; *) no "Reading and answering messages" "switch it on in Veyro's settings $N";; esac
fi
dumpsys deviceidle whitelist +$P >/dev/null 2>&1
if dumpsys deviceidle whitelist 2>/dev/null | grep -q $P; then ok "Battery saver leaves it alone"; else no "Battery saver" "set Veyro's battery use to unrestricted"; fi
if [ "$1" = assistant ]; then
  if [ "$S" -ge 29 ]; then cmd role add-role-holder --user 0 android.app.role.ASSISTANT $P >/dev/null 2>&1; else settings put secure voice_interaction_service $P/.Assistant; settings put secure voice_recognition_service $P/.Assistant\$Ears; settings put secure assistant $P/.Assistant; fi
  sleep 1
  case "$(settings get secure assistant)$(settings get secure voice_interaction_service)" in *$P*) ok "Assistant app";; *) no "Assistant app" "choose Veyro under Default digital assistant app";; esac
fi
X=$(getprop ro.miui.ui.version.name)
if [ -n "$X" ]; then
  appops set $P 10021 allow 2>/dev/null; appops set $P 10008 allow 2>/dev/null
  [ $BAD -gt 0 ] && echo "" && echo "  This is a Redmi, POCO or Xiaomi: switch on 'USB debugging (Security settings)' in Developer options and start this again."
fi
[ $BAD -eq 0 ] && echo "  Everything is on."
exit 0
