# Veyro

A voice assistant and focus companion for Android. Small, private and native: no WebView, no trackers, no ads, and no internet permission.

Talk in English, Hindi or Hinglish. Open apps, search, set alarms and reminders, start focus sessions that keep distracting apps closed, and have it remember things.

## Install

[**Download Veyro.apk**](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro.apk) (Android 8 or newer, 0.2 MB). Open the file, and allow your browser to install apps if Android asks.

## What Android doesn't allow, or this version doesn't do

- No app may close other apps, switch Wi-Fi or turn the phone off. Veyro opens the right screen instead.
- Calls and messages are filled in for you; you press call or send.
- App blocking needs *usage access* and *display over other apps*. A determined person can switch those off in Settings, also in hard mode.
- Websites can't be blocked, and Veyro can't read or tap the screen: that needs accessibility access, which Play Protect may block for apps from outside the Play Store.
- No wake word: it would keep the microphone on and use battery. Use the floating orb, the quick setting or the assistant gesture.
- Some phones stop background apps to save battery. If the timer stops, set Veyro's battery use to unrestricted.

## The code

- `core/` understands sentences, runs the focus rules and keeps the memory. Plain Java, no Android in it.
- `app/` is the Android app. It uses only what Android itself provides.
- `tools/` checks that the phone and PC versions behave the same, and tests on virtual phones.

Every push is built and tested by GitHub Actions; the results land on the `builds` branch.
