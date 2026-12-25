# Phone Ustad for Android

An Android app that teaches a parent or grandparent to use the phone, one thing at a time, with voice and pictures.
**Developed by M. Husnan**

Install it, choose what you want to learn and press start. The real app opens, a green box says and shows which button to
press, and "Done, next" goes on to the next step. The learner presses everything themselves; the app never presses anything.
Someone in the family can also speak lessons in their own voice and send them.

<p align="center"><img src="docs/screenshots/demo.gif" alt="A green box shows the alarm sign and says what to press, step by step, until the app says well done" width="300"></p>

## Download

Get **[`Phone-Ustad.apk`](https://github.com/Husnexa/Phone-Ustad-Android/releases/latest/download/Phone-Ustad.apk)**, open it on
the phone and allow installing from that source (Android asks once). Free, no account, no ads. Made for Android 8 and newer.

### Download by QR code

Point the phone's camera at this code. It always gives the newest version.

<p align="center"><a href="https://github.com/Husnexa/Phone-Ustad-Android/releases/latest/download/Phone-Ustad.apk"><img src="docs/qr.png" width="220" alt="QR code that downloads the newest Phone Ustad app"></a></p>

### Updates

The app looks for a new version once a day, shows a notice, and installs it from inside the app
(**Language, colour, update**). Android asks before installing.

**Coming from 0.9?** That version used Android's accessibility permission, and some bank apps refuse to run beside such
apps. The new version does not have it at all. Android can keep the old entry in its list after the update; the app then
shows a note on its first page: open the app settings, press "Force stop" once, and open Phone Ustad again.

## How it works

**I want to learn:** choose a part of the phone, then a lesson, then **Start**. The voice speaks each step and the box shows
the words and a picture of the button. The box can be moved up or down, and "Listen again" repeats the step.

**I want to teach:** choose a lesson, press **Speak**, say what to do, press **Stop**, and press the real button yourself.
Repeat for each step, then send the lesson, for example by WhatsApp. On the other phone it appears next to the app's own lesson
as **With your family's voice**.

The app needs one permission, to show its box on top of other apps. The microphone is asked for only by someone who wants to teach.

## Screenshots

| First page | What to learn | Lessons |
|---|---|---|
| <img src="docs/screenshots/home.png" width="240" alt="First page"> | <img src="docs/screenshots/parts.png" width="240" alt="List of phone parts with pictures"> | <img src="docs/screenshots/lessons.png" width="240" alt="List of WhatsApp lessons with pictures"> |

| A step of a lesson | Speaking a lesson | Finished |
|---|---|---|
| <img src="docs/screenshots/step.png" width="240" alt="Green box with the picture and words of a step"> | <img src="docs/screenshots/record.png" width="240" alt="Red box with speak and finish buttons"> | <img src="docs/screenshots/done.png" width="240" alt="Well done message"> |

| Urdu, dark | Roman Urdu |
|---|---|
| <img src="docs/screenshots/home-urdu-dark.png" width="240" alt="First page in Urdu, dark colours"> | <img src="docs/screenshots/home-roman-urdu.png" width="240" alt="First page in Roman Urdu"> |

## What it teaches

12 parts of the everyday phone: calls, contacts, WhatsApp, SMS, camera, photos, YouTube, internet, maps, clock, calculator
and phone settings, with 30 ready lessons. The family can speak any of these in their own voice, and "something else" for
what is not in the list. Phone settings cannot be taught by the family, because Android hides the box there.

## Privacy

- The app cannot see the screen. It has no accessibility permission and does not read other apps, messages, contacts or photos.
- The microphone is on only between "Speak" and "Stop", while a lesson is made. It stops by itself when the real button is pressed or a call comes.
- Your spoken lessons stay on the phone until you share them yourself. Do not say private things in them.
- Internet is used only to look for and fetch updates from GitHub.
- Banking and shop apps are not in the list.

## Status

This is an early version. It was run on Android emulators (9, 13 and 15), not yet on many real phones or in a logged-in WhatsApp.
Phone, camera, gallery and settings apps differ between brands, so a button can look a little different from the picture.
If a step does not fit your phone, please [open an issue](https://github.com/Husnexa/Phone-Ustad-Android/issues) with the phone's model.

## Technical details

- **Lessons:** `core/Ready.kt` holds the steps, the text "steps" in `strings.xml` holds the words, `Pictures.kt` the pictures.
- **The box** (`PanelBox.kt`) is an ordinary overlay window. Android only tells it that the screen was touched somewhere beside it, not where.
  The box hides while the phone rings and closes after five minutes without use.
- **Where the box is hidden:** the phone's settings, and some other pages such as Google's "new contact", take all boxes off the screen.
  In apps that may do that (`Apps.hidesBoxes`) the voice goes on to the next step by itself.
- **Voice:** the phone's own text-to-speech. For Punjabi in Urdu script, Pashto, Sindhi and Saraiki the box shows that language but the voice speaks
  Urdu, because phones have no voice for them. When the phone has no voice for a language (often Persian), the words are only shown.
- **Lesson file:** a small strict format with nothing but voice (`core/GuideFile.kt`); anything unexpected rejects the file. Files from 0.9 still open;
  their voice is kept, their notes about buttons are passed over.

### Build

JDK 17 and Android SDK 35, then `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

### Languages

The app is in 18: English, Urdu, Roman Urdu, Punjabi (both scripts), Pashto, Sindhi, Saraiki, Hindi,
Bengali, Gujarati, Marathi, Tamil, Telugu, Kannada, Malayalam, Arabic, Persian. These were machine-written; native
speakers have not read them yet, and Saraiki, Pashto and Sindhi need that most. To add one, copy
`values/strings.xml` and add the language to `Lang.kt`.

### Releases

The app asks GitHub once a day for the latest release of
`Husnexa/Phone-Ustad-Android` and shows a notice. A release needs a tag such as `v0.11`, a higher `versionCode`, and one
`.apk` signed with the same key as before; anything else is refused. Name it exactly `Phone-Ustad.apk`: the QR code points to that name. To test against a local server, build with
`-PtestCode=12 -PtestName=1.0 -PtestServer=http://10.0.2.2:8123/`.

For a release, run `./gradlew :app:assembleRelease`. It is signed when `Awaz-Guide-Key/key.properties` (file, alias,
password) and the key are in the user's home folder. They never belong in this repository.

## Support

Questions, problems, ideas or a better translation: email **[support@husnexa.pk](mailto:support@husnexa.pk)** or [open an issue](https://github.com/Husnexa/Phone-Ustad-Android/issues).

Website: **[husnexa.pk/apps/phone-ustad-android](https://husnexa.pk/apps/phone-ustad-android/)**

## License

[MIT](LICENSE). The button pictures are based on Google's [Material icons](https://github.com/google/material-design-icons), Apache License 2.0.
