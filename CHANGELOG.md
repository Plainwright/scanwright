# Changelog

Everything added, changed or removed in ScanWright, newest first.
Versions follow major.minor.patch. 1.0.0 will be the first public release, as part of Plainwright 1.0.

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
