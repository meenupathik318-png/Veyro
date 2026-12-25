# Veyro

A voice assistant and focus companion for Android. Small, private and native: no WebView, no trackers, no ads, and no internet permission.

Talk in English, Hindi or Hinglish. Open apps, search, set alarms and reminders, start focus sessions that keep distracting apps closed, and have it remember things.

- `core/` understands sentences, runs the focus rules and keeps the memory. Plain Java, no Android in it.
- `app/` is the Android app. It uses only what Android itself provides.
- `tools/` checks that the phone and PC versions behave the same, and tests on virtual phones.

Every push is built and tested by GitHub Actions; the results land on the `builds` branch.
