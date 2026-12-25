# Phone Ustad

Android app that helps a parent or grandparent learn the phone in a family member's own voice.
**Developed by M. Husnan**

You do a phone task once and speak each step. Phone Ustad turns it into a small guide file that you send, for
example by WhatsApp. On the other phone the real app opens, a ring shows the button to press and your voice explains it.
The learner presses everything themselves; the app never presses anything.

<p align="center"><img src="docs/screenshots/demo.gif" alt="A ring shows the Alarm button, then the plus button, then the app says well done" width="300"></p>

## Download

Get **[`Phone-Ustad.apk`](https://github.com/Husnexa/Phone-Ustad/releases/latest/download/Phone-Ustad.apk)**, open it on
the phone and allow installing from that source (Android asks once). Free, no account, no ads. Made for Android 8 and newer.

### Download by QR code

Point the phone's camera at this code. It always gives the newest version.

<p align="center"><a href="https://github.com/Husnexa/Phone-Ustad/releases/latest/download/Phone-Ustad.apk"><img src="docs/qr.png" width="220" alt="QR code that downloads the newest Phone Ustad app"></a></p>

### Updates

The app looks for a new version once a day, shows a notice, and installs it from inside the app
(**Language, colour, update**). Android asks before installing.

## How it works

1. **Teach:** choose a lesson, speak, press the button, and repeat for each step.
2. **Send:** listen to the steps, then share the guide file.
3. **Learn:** open the file on the other phone and follow the ring and the voice.

Both phones need the app, and Android's accessibility permission for it. The app explains how to turn it on.

## Screenshots

| First page | What to teach | Recording a step |
|---|---|---|
| <img src="docs/screenshots/home.png" width="240" alt="First page"> | <img src="docs/screenshots/parts.png" width="240" alt="List of phone parts"> | <img src="docs/screenshots/record.png" width="240" alt="Red bar while recording"> |

| Check and send | The ring shows the button | Finished |
|---|---|---|
| <img src="docs/screenshots/review.png" width="240" alt="Steps with listen and remove buttons"> | <img src="docs/screenshots/ring.png" width="240" alt="Ring and arrow on the Alarm button"> | <img src="docs/screenshots/done.png" width="240" alt="Well done message"> |

| Urdu, dark | Roman Urdu |
|---|---|
| <img src="docs/screenshots/home-urdu-dark.png" width="240" alt="First page in Urdu, dark colours"> | <img src="docs/screenshots/home-roman-urdu.png" width="240" alt="First page in Roman Urdu"> |

## What it teaches

12 parts of the everyday phone: calls, contacts, WhatsApp, SMS, camera, photos, YouTube, internet, maps, clock, calculator
and phone settings. There are 42 lessons, with "something else" for anything not in the list. The app
brings no ready-made guides: the family records them, and can send one or all of them in a single file.

## Privacy

- Guides and voices stay on the phone until you share them yourself. Internet is used only to look for and fetch updates from GitHub.
- Typed text, messages, contact names and screenshots are never stored. Your own recorded voice is, so do not say private things in it.
- Banking and shop apps are not in the list. Recording and playing stop on password and payment screens.

## Status

This is an early version. It was run on Android emulators (9, 11, 13 and 15), not yet on real phones or in a logged-in WhatsApp.
If a button is not found on your phone, please [open an issue](https://github.com/Husnexa/Phone-Ustad/issues) with the phone's model.

## Technical details

- **Finding the button:** resource id and known button names in four languages (English, Urdu, Hindi, Arabic) must agree or not contradict
  (`core/Matcher.kt`). Class, tree place and screen position never decide alone: if two buttons fit equally, the app says it is not sure.
- **Privacy:** labels on screen become a name from a fixed list (`core/Concept.kt`) or are dropped. Chats and
  photos are stored only as "choose it yourself". Internet is used only to look for and fetch a new version from GitHub. The accessibility service
  receives events only while a guide is recorded or played, only from the app of that lesson (`Apps.kt`), and never presses anything.
  Banking and shop apps are not in the list. Numbers on a dial pad are never kept, nor which one was pressed. Recording and playing stop
  on screens with a password field and on payment screens, and recording also stops during a call. Web pages are not read. Payment screens are recognised by their internal name, which was not checked on the real ones.
- **Guide file:** a small strict format (`core/GuideFile.kt`); anything unexpected rejects the file.
- **`standin/`** is a fake chat app for emulator tests. Its modes imitate other languages, layouts, a PIN page, a
  permission question and faults. Only debug builds know it.

### What was checked

Checked against WhatsApp 2.27.1.71 without logging in: its real ids match the ones used here, and a guide
recorded in English pointed at the right button on the Urdu welcome screen. Sending a photo in a logged-in
WhatsApp has not been tested.

Recorded and played in the real Android apps on emulators: alarm, timer, Wi-Fi, Bluetooth, text size, SMS, missed calls, new contact,
calculator, taking a photo, sharing a photo, YouTube search, map search and web search in Chrome. Chrome and Google Photos do not report
every tap, so there the app asks which button was pressed.

Known limits: phone, camera, gallery and settings apps differ between brands, so a guide made on one brand can fail to find a button on
another; then the app says so and plays the voice. Android 15 hides its Wi-Fi list from apps like this one, so the last step there is the learner's own. Translated button names were not compared with WhatsApp's own; some buttons never
report a tap, then the app asks; `isAccessibilityTool` is not claimed, so Android 17 Advanced Protection
blocks the service.

Run on emulators with Android 9, 11, 13 and 15. Android 8 and real phones have not been tried.

### Build

JDK 17 and Android SDK 35, then `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

### Languages checked

A guide recorded in English found the same button on the welcome screen of WhatsApp in all 62 of its languages
(not logged in). The voice is the person's own recording, so it can be in any language. As a check, computer voices in 57
languages were played through guides. No computer voice was available for Pashto, Sindhi, Saraiki or Balochi.

The app's own text is in 18: English, Urdu, Roman Urdu, Punjabi (both scripts), Pashto, Sindhi, Saraiki, Hindi,
Bengali, Gujarati, Marathi, Tamil, Telugu, Kannada, Malayalam, Arabic, Persian. These were machine-written; native
speakers have not read them yet, and Saraiki, Pashto and Sindhi need that most. To add one, copy
`values/strings.xml` and add the language to `Lang.kt`.

### Releases

The app asks GitHub once a day for the latest release of
`Husnexa/Phone-Ustad` and shows a notice. A release needs a tag such as `v0.9`, a higher `versionCode`, and one
`.apk` signed with the same key as before; anything else is refused. Name it exactly `Phone-Ustad.apk`: the QR code points to that name. To test against a local server, build with
`-PtestCode=10 -PtestName=1.0 -PtestServer=http://10.0.2.2:8123/`.

For a release, run `./gradlew :app:assembleRelease`. It is signed when `Awaz-Guide-Key/key.properties` (file, alias,
password) and the key are in the user's home folder. They never belong in this repository.

## Support

Questions, problems, ideas or a better translation: email **[support@husnexa.pk](mailto:support@husnexa.pk)** or [open an issue](https://github.com/Husnexa/Phone-Ustad/issues).

## License

[MIT](LICENSE)
