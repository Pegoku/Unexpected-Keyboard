# Unexpected Keyboard [<img src="https://hosted.weblate.org/widget/unexpected-keyboard/svg-badge.svg" alt="État de la traduction" />](https://hosted.weblate.org/engage/unexpected-keyboard/)

## About this fork

This branch (`all-fixes`) is [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard) with these changes, most of them proposed upstream:

- **Context aware suggestions** ([#1504](https://github.com/Julow/Unexpected-Keyboard/pull/1504)): suggestions are ranked using the previous word, so `es` becomes *és* after *acció* in Catalan.
- **Next word prediction** ([#1526](https://github.com/Julow/Unexpected-Keyboard/pull/1526)): the suggestion bar uses up to three preceding words in Catalan, Spanish and US/UK English. For example, “I want to” suggests “see”, “talk” and “know”. [How the phrase models are built](doc/phrases.md).
- **Multilingual typing** ([#1525](https://github.com/Julow/Unexpected-Keyboard/pull/1525)): suggestions from several dictionaries at once. The last 12 completed words in the current sentence favor languages you are using. Other languages remain available. Use the globe in the suggestion bar, then "Multilingual".
- **Personal suggestions** favor words you type or select repeatedly and learn which words you use together. Type an unfamiliar word twice and finish it with a space or punctuation to add it to the learned words list. Removing it there also clears its usage counts. Automatic replacements and pasted text do not train these counts. Learning requires suggestions and an active dictionary, and skips private fields and apps that request no personalized learning.
- **Autocorrect before punctuation** ([#1505](https://github.com/Julow/Unexpected-Keyboard/pull/1505)): `. , ; : ! ?` autocorrect the word like the space bar.
- **Better Catalan, Spanish and English dictionaries**, downloaded from [Pegoku/Unexpected-Keyboard-dictionaries](https://github.com/Pegoku/Unexpected-Keyboard-dictionaries) together with the word pair files used by the two first features. Other languages are downloaded from the upstream repository.
- Suggestions for words after an elided article (`l'any`, `d'anar`), words with a middle dot (`col·legi`), no duplicated suggestions, and an "Install from a file" button for dictionaries and word pair files.

The APKs in the [releases](https://github.com/Pegoku/Unexpected-Keyboard/releases) are debug builds. They install as "Unexpected Keyboard (Debug)" next to the official app, with separate settings. After installing, open the app, enable the keyboard, then go to "Install dictionaries" and download Català, Español, English (United States) or English (United Kingdom).

---

⚠️ Google wants to kill the open-source Android community.

See [keepandroidopen.org](https://keepandroidopen.org/) and the [F-Droid blog](https://f-droid.org/en/2025/09/29/google-developer-registration-decree.html).

---

<p align="center">
<img src="./logo.hex.svg" alt="logo" width="250"/>
</p>

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
     alt="Get it on F-Droid"
     height="80">](https://f-droid.org/packages/juloo.keyboard2/)
[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png"
     alt="Get it on Google Play"
     height="80">](https://play.google.com/store/apps/details?id=juloo.keyboard2)

Lightweight and privacy-conscious virtual keyboard for Android.

https://github.com/Julow/Unexpected-Keyboard/assets/2310568/28f8f6fe-ac13-46f3-8c5e-d62443e16d0d

The main feature is that you can type more characters by swiping the keys towards the corners.

This application was originally designed for programmers using Termux.
Now perfect for everyday use.

This application contains no ads and is open source.

Usage: to apply the symbols located in the corners of each key, slide your finger in the direction of the symbols. For example, the Settings are opened by sliding in the left down corner.

| <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Screenshot-1" /> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Screenshot-2"/> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Screenshot-3"/> |
| --- | --- | --- |
| <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Screenshot-4" /> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="Screenshot-5" /> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" alt="Screenshot-6" /> |

## Help translate the application

Improve the application translations [using Weblate](https://hosted.weblate.org/engage/unexpected-keyboard/).

[<img src="https://hosted.weblate.org/widget/unexpected-keyboard/multi-auto.svg" alt="État de la traduction" />](https://hosted.weblate.org/engage/unexpected-keyboard/)

## Contributing

For instructions on building the application, see
[Contributing](CONTRIBUTING.md).

## Acknowledgement

The spell checking feature has been funded through through [NGI Mobifree Fund](https://nlnet.nl/mobifree), a fund established by [NLnet](https://nlnet.nl) with financial support from the European Commission's [Next Generation Internet](https://ngi.eu) program. Learn more at the [NLnet project page](https://nlnet.nl/project/UnexpectedKeyboard).

[<img src="https://nlnet.nl/logo/banner.png" alt="NLnet foundation logo" width="20%" />](https://nlnet.nl)
