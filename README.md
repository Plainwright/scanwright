![ScanWright: a free, open-source Android app with no ads, no paywalls and no account. In development.](assets/banner.png)

# ScanWright

A free, open-source document scanner for Android, part of [Plainwright](https://plainwright.app): everyday apps with no ads, no paywalls and no account.

> **Status: in development, version 0.4.0.** Test releases are on the [Releases](https://github.com/Plainwright/scanwright/releases) page. Scanning with the camera (one page, a batch, or both sides of a card, also by itself once the page is still), reading QR codes, importing PDFs, importing photos or taking them in from another app's Share, finding the page's edges by itself, cropping, four filters, text recognition (English) with search by the text on your pages, search and sort, folders, adding and arranging pages of a saved scan, the Trash, a backup file with every scan, sharing one or several scans as PDF (with selectable text) or JPG, and a home-screen widget work. The features below are the plan for Plainwright 1.0 and may change before release.
> To hear when it's out, join the list at [plainwright.app](https://plainwright.app/#join).

ScanWright turns paper into clean PDFs with your camera. It finds the page edges, straightens the page and makes the text easy to read. It also reads the text on the page, so you can search your scans later.

It's an alternative to apps like CamScanner, Adobe Scan.

## Planned features

- Finds page edges by itself; drag the corners to fix them
- Documents with as many pages as you need
- Four filters: Original, Enhanced, Grayscale, Black and white
- Takes the picture by itself once the page is still
- Both sides of an ID card on one page
- Import photos you already took, and PDFs
- Text recognition, so every scan is searchable, done on the phone
- Folders to keep scans tidy
- Export as PDF or JPG, or share straight away
- Back up every scan to one file, and restore it on any phone
- QR code mode for reading codes, with [ZXing](https://github.com/zxing/zxing) (Apache License 2.0)

## Permissions (planned for 1.0)

Camera, asked the first time you scan. Nothing else.

## Text recognition

ScanWright reads the text on your pages with [Tesseract](https://github.com/tesseract-ocr/tesseract), through
[Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), entirely on the phone. The English model
(`eng.traineddata` from [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) 4.1.0) is bundled in
`app/src/main/assets/tessdata/`; nothing is downloaded, and the app still has no internet access. Tesseract,
Leptonica and the model are under the Apache License 2.0. The model's SHA-256 is
`7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`. Together they take the release APK from about
4 MB to about 15 MB.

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
