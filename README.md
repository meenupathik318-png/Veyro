# Veyro

A voice assistant for your Android phone that helps you study. Small, private and native: no trackers, no ads.

Say "Veyro", tap the orb or use the assistant gesture, and talk. In English, Hindi or both at once. It hears you while you speak, answers right away with a voice, and you can interrupt it. While you talk it does things: opens and plays, sets alarms and reminders, writes your messages, looks at your screen when you ask, compares prices on websites with its own pointer, blocks distracting apps while you focus. With the version with hands it also taps and types in your apps, reads your unread chats and answers them one by one, each after your yes.

![Veyro on a phone: the home page, the floating timer, the focus page, the study page, a quiz, and a reply waiting for a yes](docs/veyro.webp)

## Things to say

| You say | What happens |
|---|---|
| "I want to study", then "Instagram and games" | A round starts, and those stay closed |
| "Block Instagram and all the games for one hour" | An hour of focus with those closed |
| "Block reels after 20 minutes a day", "Block Instagram after 10 pm" | A limit for the day, and quiet nights |
| "Kal subah 8 baje yaad dilana maths ka test hai" | A reminder for tomorrow, 8:00 |
| "My maths exam is on 10 January", then "algebra, circles and statistics" | A plan for every day, for your calendar or WhatsApp |
| "Photo se questions banao", then "quiz me" | Your notes become questions |
| "Open WhatsApp and answer all unread chats one by one" | Each reply is shown and waits for your yes |
| "Reels ki limit 20 minutes karo" | After 20 minutes they close for the day |
| "Raat 11 baje se subah 6 baje tak sab band karo" | The distracting apps sleep, too |

Sentences like these work in English, Hinglish and Hindi, and most of them also without the AI.

## Studying

- **Focus.** "I want to study" starts a round at once and asks what to close: "Instagram and games". The orb turns into the timer; tap it to pause, add five minutes, or talk. In the app, the sun crosses the sky while you work. Also Pomodoro, and rounds that can't be stopped early.
- **Study YouTube.** Only search: no home page, no Shorts. Each video is checked by its title and channel before it plays, and the AI decides the unclear ones. "This is a study channel" always lets a channel through. In the version with hands, the same rules can hold inside the YouTube app during focus.
- **Revision.** A photo, a text or just a topic becomes questions. They're asked aloud, the ones you miss come back in the same round and again the next day, and the ones you know wait longer each time. Five a day keep it going.
- **Teach it back, homework help, doubts, languages.** You explain and it finds the gaps; hints before answers; a box for doubts you clear later; a relaxed chat to practise a language.
- **Exams and homework.** A plan for every day until the exam, which moves along when you miss a day, goes into your calendar with reminders, or into WhatsApp. Mock tests with marks and weak topics. Notes from a lecture on YouTube.
- **Reels.** Earn them (25 minutes of focus give 5), limit them per day, or close them at night.
- **Class mode.** Quiet phone, closed apps, and afterwards it asks for the homework.
- **With a friend.** The same timer on both phones, and a streak you share.

## Install

Android 8 or newer, about 1.5 MB.

[**Download Veyro.apk**](https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro.apk), open it on the phone, and allow your browser to install apps if Android asks. Then open Veyro: it takes you through the first steps, one at a time, and finds the key you copied by itself. *Check that everything works*, on the You page, tries the microphone and the live connection for real and tells you what's missing. New versions install over the old one and keep your data; Veyro tells you when there is one.

Talking live needs your own free Google key ([aistudio.google.com/apikey](https://aistudio.google.com/apikey), no card). Without it, or when the free allowance is used up, Veyro goes on with the phone's own speech service.

### The version with hands

Veyro.apk can't tap inside other apps. When you ask about unread messages, it opens WhatsApp, reads the list on the screen, writes the answers and puts each one into its chat, and you press send. (For that it has to be your assistant app: You, first steps.) The version with hands does it all by itself: it goes through your unread chats, reads them, and shows you each answer; it goes out after your yes, and the next one follows by itself. It also presses send, taps, types and scrolls in any app. It uses Android's accessibility and notification access for that. In India and some other countries, Play Protect blocks every *downloaded* app that asks for those, because scam apps misuse them. Leave Play Protect on. It doesn't stop what you put on your own phone from your own PC:

1. On a Windows PC, download [Install-Veyro-from-PC.zip](https://github.com/meenupathik318-png/Veyro/raw/main/download/Install-Veyro-from-PC.zip) and double-click the file in it. Windows may ask whether you trust it: it's a short text file, and you can read it here first.
2. It tells you what to switch on in the phone, and connects over a USB cable or Wi-Fi.
3. It installs Veyro over the version you have, keeps your data, and then asks whether to switch on what Veyro needs. Say yes, and there's nothing left to do on the phone.

With another computer: `adb install -r Veyro-full.apk`, then `adb push veyro-setup.sh /data/local/tmp/ && adb shell sh /data/local/tmp/veyro-setup.sh`. Both files are in [download](download).

If Android says "Restricted setting" when you switch something on by hand: open App info for Veyro, tap the three dots at the top, then *Allow restricted settings*. That entry appears after you've tried the switch once. Android 13 and 14 do this for accessibility and notifications, Android 15 and later also for *Display over other apps* and *Usage access*. Veyro notices when you come back without the switch and shows you these steps.

## What it's allowed to do

- In a live conversation, what you say goes to Google's live AI under your own key, from the moment you call Veyro or tap the orb until the conversation ends. Muting really switches the microphone off. Silence isn't sent, and Veyro's own voice from the speaker is kept out. With a free key, Google may use what is sent to improve its products, so think about whose messages you show it.
- With the eye switched on, a picture of the screen goes along whenever you speak, and only then. Without the eye it looks only when you ask about something. Screens with a password box, and banking and payment apps, are left out.
- As your assistant app, Veyro gets the screen from Android only when you ask about it. For that, what's on the screen goes to Google's Gemini under your key. Android itself leaves out password boxes and protected screens.
- In its own browser it reads pages, points, types and scrolls. It asks before buttons such as buy, delete, post or call. Nobody is signed in there. When a page wants a password or a check that you're human, that step is yours, and Veyro looks away from passwords.
- It never sends a message without you: in the normal version you press send yourself, in the version with hands it asks first. Only your own clear yes counts, spoken or tapped; the AI can't give it.
- Unread messages are read only when you ask, from message apps only, and codes are left out before anything goes to the AI.
- It stays out of banking and payment apps, and won't sign in or pay.
- To close apps it has to see which app is open (*usage access*). That stays on the phone.
- A photo of your notes goes to the AI once, to make the questions, and isn't kept. Questions, doubts, homework and plans stay on the phone.
- The calendar is touched only when you ask for your plan in it.
- When you study with a friend, the two phones leave each other short encrypted notes (your first name, "joined", "done") on [ntfy.sh](https://ntfy.sh), a free public message board. The key is in the code you send your friend.
- The name "Veyro" is recognised on the phone, and the sound is forgotten at once. When something only sounded like the name, Veyro listens along for up to five seconds to be sure, without showing itself; set *How easily the name wakes it* to Strict to avoid that. If you teach it your voice, what it keeps are numbers, not recordings, and they stay on the phone.
- Twice a day at most, Veyro looks on this page whether there's a newer version. Switch that off on the You page.

## What Android doesn't allow, or this version doesn't do

- Google's free live allowance has limits per minute and per day, and Google changes them. When it's used up, Veyro says so and goes on the simple way.
- Speaking over Veyro works when the phone keeps its own loudspeaker out of the microphone well enough, or with headphones. A tap on the orb always interrupts it.
- Waking up to the name works while the screen is on. It's off at first on Android 8 and 9, where it would keep other apps from recording sound. It keeps the microphone in use, so Android shows its green dot, and it uses some battery. You can switch it off.
- After a restart of the phone, open Veyro once, unless it is your assistant app.
- Veyro's browser has its own cookies, so your accounts from Chrome aren't signed in there, and YouTube shows Shorts for everyone rather than your own. When YouTube won't play there, Veyro opens Shorts in the YouTube app, and the swiping is yours.
- Some apps don't let any assistant see their screen, for example banks and some video apps.
- Android gives no list of what's inside other apps, so in the normal version a limit for reels counts the whole app, for example all of Instagram. With hands, only the reels count.
- The study check reads titles and channels. It can be wrong; you have the last word.
- Apps and websites change. If one moves a button, Veyro may need an update.
- App blocking needs *usage access* or hands. A determined person can switch those off in Settings, also in hard mode.
- Website blocking checks site names on the phone. Android shows it as a VPN, so it can't run together with another VPN, and a browser with its own fixed secure DNS can get around it.
- The PC link works on the same Wi-Fi, and syncs when Veyro is open, when something changes, and during focus.
- A few phone makers block apps from getting the microphone after a restart in the background. If the orb says so, tap *Talk* on Veyro's line in the notifications. That works everywhere.
- Some phones stop background apps to save battery. If the orb disappears, set Veyro's battery use to unrestricted, and on a Redmi or POCO also allow *Autostart*.

## The code

- `core/` understands sentences, holds the live conversation with Google, runs the focus rules and keeps the memory. Plain Java, no Android in it.
- `app/` is the Android app. It uses only what Android itself provides, including Android's web view to draw websites in Veyro's browser. The rest of the interface is native.
- `tools/` checks that the phone and PC versions behave the same, and tests on virtual phones.

Every push is built and tested by GitHub Actions; the results land on the `builds` branch.

The wake word runs on Google's speech embedding network (Apache 2.0, as packaged by openWakeWord). The small classifier for "Veyro" was trained on made-up voices (Piper), with recordings from MS-SNSD, AudioMNIST and ESC-50 as examples of everything that isn't the name. The typeface is Anek by Ek Type (SIL Open Font License), and some of the signs come from Lucide (ISC licence).
