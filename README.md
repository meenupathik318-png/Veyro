# Veyro

A voice assistant that uses your Android phone for you. Small, private and native: no WebView, no trackers, no ads.

Talk in English, Hindi or Hinglish. Say "Veyro" or tap the orb, and it answers, or does the work: finds a chat on WhatsApp and writes the message, reads a chat and answers in your style, plays a video, scrolls Shorts, looks something up on a website and tells you what it found. It also looks at your screen when you ask, summarises YouTube videos, sets alarms and reminders, runs focus sessions that keep distracting apps closed, and remembers things. The thinking uses your own free Google Gemini key.

## Install

Android 8 or newer, under 1.5 MB. There are two versions:

- [**Veyro.apk**](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro.apk): everything, including hands and eyes inside other apps.
- [Veyro-lite.apk](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro-lite.apk): the same without hands and eyes.

Open the file on the phone, and allow your browser to install apps if Android asks.

**If Play Protect blocks Veyro.apk.** In India and some other countries, Google blocks every app from outside the Play Store that asks for accessibility access, because scam apps misuse it. Leave Play Protect on. Either use the lite version, or install over a cable: on a Windows PC, download and run [Install-Veyro-from-PC.bat](https://github.com/meenupathik318-png/Veyro/raw/main/download/Install-Veyro-from-PC.bat). It uses adb, Google's own tool for developers.

**If the switch for hands and eyes is greyed out** ("Restricted setting", Android 13 and newer): open App info for Veyro, tap the three dots at the top, then *Allow restricted settings*. That entry appears after you've tried the switch once.

## What it's allowed to do

- Hands and eyes use Android's accessibility access. Veyro reads the screen only while it's doing something you asked. For jobs that need thinking, what's on the screen goes to Google's Gemini under your key.
- It asks before it sends a message, and before buttons such as buy, delete, post or call. You can switch the question off for messages only.
- It never reads, fills in or photographs password boxes, stays out of banking and payment apps, and won't sign in or pay.
- The name "Veyro" is recognised on the phone, and the sound is forgotten at once. What you say right after the name goes to your AI as sound, so mixed Hindi and English come through. Switch that off in Settings, and the phone's own speech service is used instead.

## What Android doesn't allow, or this version doesn't do

- Waking up to the name works while the screen is on. It's off at first on Android 8 and 9, where it would keep other apps from recording sound. It keeps the microphone in use, so Android shows its green dot, and it uses some battery. You can switch it off.
- After a restart of the phone, open Veyro once: Android only gives the microphone to an app that you have opened.
- Apps change their layout. If WhatsApp or YouTube moves a button, Veyro may need an update.
- Apps that draw everything as one picture, such as most games, can only be looked at, not used item by item.
- App blocking needs *usage access* or hands and eyes. A determined person can switch those off in Settings, also in hard mode.
- Website blocking checks site names on the phone. Android shows it as a VPN, so it can't run together with another VPN, and a browser with its own fixed secure DNS can get around it.
- The PC link works on the same Wi-Fi, and syncs when Veyro is open, when something changes, and during focus.
- Some phones stop background apps to save battery. If the orb disappears, set Veyro's battery use to unrestricted, and on a Redmi or POCO also allow *Autostart*.

## The code

- `core/` understands sentences, runs the focus rules and keeps the memory. Plain Java, no Android in it.
- `app/` is the Android app. It uses only what Android itself provides.
- `tools/` checks that the phone and PC versions behave the same, and tests on virtual phones.

Every push is built and tested by GitHub Actions; the results land on the `builds` branch.

The wake word runs on Google's speech embedding network (Apache 2.0, as packaged by openWakeWord). The small classifier for "Veyro" was trained on made-up voices (Piper), with recordings from MS-SNSD, AudioMNIST and ESC-50 as examples of everything that isn't the name. The typeface is Anek by Ek Type (SIL Open Font License).
