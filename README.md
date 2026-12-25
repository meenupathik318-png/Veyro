# Veyro

A voice assistant for your Android phone. Small, private and native: no trackers, no ads.

Talk in English, Hindi or Hinglish. Say "Veyro", tap the orb or use the assistant gesture, and it answers or does the work. It looks things up on websites with its own pointer and tells you what it found, gets WhatsApp messages ready, reads the chat on your screen and suggests an answer, tells you about anything on your screen, scrolls Shorts, summarises YouTube videos, sets alarms and reminders, runs focus sessions that keep distracting apps closed, and remembers things. The thinking uses your own free Google Gemini key.

## Install

Android 8 or newer, about 1 MB.

[**Download Veyro.apk**](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro.apk), open it on the phone, and allow your browser to install apps if Android asks. Then open Veyro, go to Settings, and do the steps at the top. New versions install over the old one and keep your data; Veyro tells you when there is one.

### The version with hands

Veyro.apk can't tap inside other apps. A second version, [Veyro-full.apk](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro-full.apk), can: it presses send in WhatsApp, taps, types and scrolls in any app, using Android's accessibility access. In India and some other countries, Play Protect blocks every downloaded app that asks for that access, because scam apps misuse it. Leave Play Protect on. From a Windows PC you can install it over a cable: run [Install-Veyro-from-PC.bat](https://github.com/meenupathik318-png/Veyro/raw/main/download/Install-Veyro-from-PC.bat), which uses adb, Google's own tool for developers. It goes on top of the normal version and keeps everything.

If Android says "Restricted setting" when you switch something on: open App info for Veyro, tap the three dots at the top, then *Allow restricted settings*. That entry appears after you've tried the switch once.

## What it's allowed to do

- As your assistant app, Veyro gets the screen from Android only when you ask about it. For that, what's on the screen goes to Google's Gemini under your key. Android itself leaves out password boxes and protected screens.
- In its own browser it reads pages, points, types and scrolls. It asks before buttons such as buy, delete, post or call. Nobody is signed in there. When a page wants a password or a check that you're human, that step is yours, and Veyro looks away from passwords.
- It never sends a message without you: in the normal version you press send yourself, in the version with hands it asks first.
- It stays out of banking and payment apps, and won't sign in or pay.
- The name "Veyro" is recognised on the phone, and the sound is forgotten at once. What you say right after the name goes to your AI as sound, so mixed Hindi and English come through. Switch that off in Settings, and the phone's own speech service is used instead.
- Twice a day at most, Veyro looks on this page whether there's a newer version. Switch that off in Settings.

## What Android doesn't allow, or this version doesn't do

- Waking up to the name works while the screen is on. It's off at first on Android 8 and 9, where it would keep other apps from recording sound. It keeps the microphone in use, so Android shows its green dot, and it uses some battery. You can switch it off.
- After a restart of the phone, open Veyro once, unless it is your assistant app.
- Veyro's browser has its own cookies, so your accounts from Chrome aren't signed in there, and YouTube shows Shorts for everyone rather than your own. When YouTube won't play there, Veyro opens Shorts in the YouTube app, and the swiping is yours.
- Some apps don't let any assistant see their screen, for example banks and some video apps.
- Apps and websites change. If one moves a button, Veyro may need an update.
- App blocking needs *usage access* or hands. A determined person can switch those off in Settings, also in hard mode.
- Website blocking checks site names on the phone. Android shows it as a VPN, so it can't run together with another VPN, and a browser with its own fixed secure DNS can get around it.
- The PC link works on the same Wi-Fi, and syncs when Veyro is open, when something changes, and during focus.
- Some phones stop background apps to save battery. If the orb disappears, set Veyro's battery use to unrestricted, and on a Redmi or POCO also allow *Autostart*.

## The code

- `core/` understands sentences, runs the focus rules and keeps the memory. Plain Java, no Android in it.
- `app/` is the Android app. It uses only what Android itself provides, including Android's web view to draw websites in Veyro's browser. The rest of the interface is native.
- `tools/` checks that the phone and PC versions behave the same, and tests on virtual phones.

Every push is built and tested by GitHub Actions; the results land on the `builds` branch.

The wake word runs on Google's speech embedding network (Apache 2.0, as packaged by openWakeWord). The small classifier for "Veyro" was trained on made-up voices (Piper), with recordings from MS-SNSD, AudioMNIST and ESC-50 as examples of everything that isn't the name. The typeface is Anek by Ek Type (SIL Open Font License).
