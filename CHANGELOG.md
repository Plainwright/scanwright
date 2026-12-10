# Changelog

Everything added, changed or removed in ScanWright, newest first.
Versions follow major.minor.patch. 1.0.0 will be the first public release, as part of Plainwright 1.0.

## [0.0.2] - 2026-12-10

### Added
- Scanning with the camera: a big round shutter at the bottom, flash off, automatic or on, and several pages in a row
  with a page counter and the last page shown at the bottom right.
- Import photos you already took, through the system photo picker, from the home screen or the camera.
- Review before saving: drag four round handles onto the page corners and the page is straightened.
  Rotate, retake or delete any page, or add more.
- Three looks for each page: Original, Grayscale, Black and white. One tap uses the same look on every page.
- Scans saved on the phone, newest first, each with its first page, name, page count and date.
  New scans are named after the day, like "Scan 10 Dec 2026".
- Open a scan to see its pages. Share it as a PDF through Android's share menu, or save the PDF to a folder you choose.
- Rename a scan. Delete moves it to the Trash, with Undo straight away.
- Trash: scans stay 30 days, then are deleted for good. Restore one, delete one now, or empty the Trash.
- docs/FEEL.md: how ScanWright should feel to people coming from CamScanner and Adobe Scan, written clean-room.

### Not yet
- Finding page edges by itself. The corners start a little inside the photo's edges; drag them onto the page.

### Permissions
- Camera, asked the first time you tap the camera button. If you say no, ScanWright explains why it needs it and
  you can still import photos. ScanWright still never asks for internet access.

## [0.0.1] - 2026-12-10

### Added
- App setup: Kotlin and Jetpack Compose, for Android 9 (API 28) and newer.
- Application ID `app.plainwright.scan`.
- Scans list with an empty state. Scanning with the camera comes in the next versions.
- About Plainwright screen, from plainwright-common.
- ScanWright app icon, including the themed icon on Android 13 and newer.
- Backup rules: scans can move straight to a new phone but are never copied to a cloud account.
- Automatic build and tests on GitHub Actions for every push and pull request.

### Permissions
- None in this version. The camera permission arrives with scanning, asked the first time you tap New scan. ScanWright never asks for internet access.
