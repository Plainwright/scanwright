![ScanWright: a free, open-source Android app with no ads, no paywalls and no account. In development.](assets/banner.png)

# ScanWright

A free, open-source document scanner for Android, part of [Plainwright](https://plainwright.app): everyday apps with no ads, no paywalls and no account.

> **Status: in development, version 0.5.0.** Test releases are on the [Releases](https://github.com/Plainwright/scanwright/releases) page. Scanning with the camera (one page, a batch, an open book, a whiteboard, or both sides of a card, also by itself once the page is still), reading QR codes, importing PDFs, importing photos or taking them in from another app's Share, finding the page's edges by itself, cropping, five filters, text recognition in seven languages, with more you can add, with search by the text on your pages, search and sort, folders, adding and arranging pages of a saved scan, the Trash, a backup file with every scan, sharing one or several scans as PDF (with selectable text) or JPG, and a home-screen widget work. The features below are the plan for Plainwright 1.0 and may change before release.
> To hear when it's out, join the list at [plainwright.app](https://plainwright.app/#join).

ScanWright turns paper into clean PDFs with your camera. It finds the page edges, straightens the page and makes the text easy to read. It also reads the text on the page, so you can search your scans later.

It's an alternative to apps like CamScanner, Adobe Scan.

## Planned features

- Finds page edges by itself; drag the corners to fix them
- Documents with as many pages as you need
- Five filters: Original, Enhanced, Grayscale, Black and white, Whiteboard
- Takes the picture by itself once the page is still
- Both sides of an ID card on one page
- Open books, split into two pages, and whiteboards
- Import photos you already took, and PDFs
- Text recognition, so every scan is searchable, in up to three languages at once, done on the phone
- Folders to keep scans tidy
- Export as PDF or JPG, or share straight away
- Back up every scan to one file, and restore it on any phone
- QR code mode for reading codes, with [ZXing](https://github.com/zxing/zxing) (Apache License 2.0)

## Permissions (planned for 1.0)

Camera, asked the first time you scan. Nothing else.

## Text recognition

ScanWright reads the text on your pages with [Tesseract](https://github.com/tesseract-ocr/tesseract), through
[Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), entirely on the phone. The models for
English, German, French, Spanish, Italian, Portuguese and Amharic (from
[tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) 4.1.0) are bundled in
`app/src/main/assets/tessdata/`; nothing is downloaded, and the app still has no internet access. Tesseract,
Leptonica and the models are under the Apache License 2.0. More languages can be added in the app from a file.

| Model | SHA-256 |
|---|---|
| `amh.traineddata` | `3ec3311833a108e07d58a1152b00c0cf1848752e4f85769d46e8ca2b718a2ccc` |
| `deu.traineddata` | `19d219bbb6672c869d20a9636c6816a81eb9a71796cb93ebe0cb1530e2cdb22d` |
| `eng.traineddata` | `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` |
| `fra.traineddata` | `ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca` |
| `ita.traineddata` | `b8f89e1e785118dac4d51ae042c029a64edb5c3ee42ef73027a6d412748d8827` |
| `por.traineddata` | `c4932b937207a9514b7514d518b931a99938c02a28a5a5a553f8599ed58b7deb` |
| `spa.traineddata` | `6f2e04d02774a18f01bed44b1111f2cd7f3ba7ac9dc4373cd3f898a40ea6b464` |

Together they take the release APK from about
2 MB to about 18 MB.

## Requirements

Android 9 or newer.

## Build it yourself

You need JDK 17 and the Android SDK (Android Studio includes both).
The shared Plainwright code lives in the `common/` folder as a git submodule, so clone with `--recursive`:

```
git clone --recursive https://github.com/Plainwright/scanwright.git
cd scanwright
./gradlew assembleDebug
```

On Windows use `gradlew.bat assembleDebug`. The app is written to `app/build/outputs/apk/debug/`.
If you cloned without `--recursive`, run `git submodule update --init` first.

`./gradlew assembleRelease` builds the smaller release version. Without a signing key it makes an unsigned APK in
`app/build/outputs/apk/release/`, which is how F-Droid builds it too. Signed releases use the project's own key, which
is never in this repo: Gradle reads where it is and its passwords from four Gradle properties or environment
variables, `PW_KEYSTORE_PATH` (the full path to the keystore file), `PW_KEYSTORE_PASS`, `PW_KEY_ALIAS` and `PW_KEY_PASS`.

Every push and pull request is also built, tested and linted on GitHub Actions; the debug APK is attached to each run.
Pushing a version tag such as `v0.1.0` drafts a GitHub release with the signed APK and its SHA-256 checksum.

## How it should feel

ScanWright should feel familiar to anyone coming from CamScanner or Adobe Scan: the camera button is where your thumb expects it.
[docs/FEEL.md](docs/FEEL.md) lists what we keep, what we leave out on purpose, and how that page was written without copying anyone.

## What changed

See [CHANGELOG.md](CHANGELOG.md). Each version lists what was added, changed and removed.

## Guide

How to use it, step by step: [plainwright.app/guide#scanwright](https://plainwright.app/guide#scanwright)

## Licence

ScanWright is free software under the [GNU General Public License v3.0](LICENSE).

## Contact

hello@plainwright.app
