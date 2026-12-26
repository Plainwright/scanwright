# Changelog

Everything added, changed or removed in ScanWright, newest first.
Versions follow major.minor.patch. 1.0.0 will be the first public release, as part of Plainwright 1.0.

## [0.5.0] - 2026-12-26

Books, whiteboards, and text in more languages.

### Added
- **Book**, a camera mode for open books: hold the phone sideways, and each photo becomes two pages, split at the fold. The corners
  of both can still be moved. The camera stays open for the next two pages.
- **Whiteboard**, a camera mode for boards: the board turns white, shadows and glow go, and the pens keep their colour. It is also a
  filter, for any page in uneven light.
- **Text languages**, in the ⋮ menu: read pages in up to three languages at once. English, German, French, Spanish, Italian,
  Portuguese and Amharic come with the app, and it starts with English and your phone's own language. Any of Tesseract's more than
  100 other languages can be added from a file you download in your browser. Read saved scans again reads the scans you have in
  the new languages.
- **Check for a new version**, in About Plainwright: opens this app's page on plainwright.app in your browser, where the newest
  version and its download are. ScanWright itself still never goes online.
- **Downloads for the other apps**, in the same place: each Plainwright app you can already get has a Download button.

### Changed
- The code in the APK is compressed now, and the parts for x86 processors, which only Chromebooks and emulators have, are left out.
  With six more languages inside, the download is about 18 MB, up from 16 MB.

### Permissions
- Camera only, as in 0.4.0. Still no internet access.

## [0.4.0] - 2026-12-23

The camera takes the picture by itself, puts both sides of a card on one page, and reads codes. And PDFs can come in.

### Added
- **Auto**, at the top of the camera: it draws the page's edges as you move, and takes the picture once the page is still. In Batch,
  turn the page and it takes the next one; the same page is never taken twice. Off until you turn it on.
- **ID card**, next to Single and Batch: take the front, then the back, inside the frame, and both are put on one A4 page.
- **QR code**: point the camera at a QR code or barcode to see what it says, then copy, share or open it. For a web address it shows
  the site it really goes to, and nothing opens by itself. Wi-Fi codes show the network and its password.
- **Import a PDF**, under Import on the home screen: each page becomes a page of a new scan, so you can search and copy its text.

### Development
- Codes are read with [ZXing](https://github.com/zxing/zxing) 3.5.3, under the Apache License 2.0. It runs on the phone and needs no
  permission.
- 17 new unit tests.

### Permissions
- Camera only, as in 0.3.0. Still no internet access.

## [0.3.0] - 2026-12-23

Folders, and changing the pages of a scan you already saved.

### Added
- **Folders.** New folder in the ⋮ menu makes one. A row above your scans then shows All and each folder by name; tap one
  to see only its scans. A scan started in an open folder goes in it. Move to folder is in each scan's menu, and in the bar
  at the top when you select several. Deleting a folder never deletes a scan. Search looks in every folder.
- **Add pages** to a saved scan, with the camera or from photos, from the button at the top of the scan. They go at the end.
- **Arrange pages**, next to it: touch and hold a page, then drag it, to move it, or tap × to take it out. Undo steps back
  through every change, and nothing changes until you tap Save. TalkBack offers Move earlier and Move later.
- Backups hold folders, and pages in the order you put them. Backups from 0.2.1 still open, and 0.2.1 can read these.

### Fixed
- Closing ScanWright in the very moment a new scan finished saving could leave that scan without its pages.

### Safety
- Pages are never renamed or written over: a scan keeps a list of its pages in order, and changing them changes only the
  list, in one step. If the phone stops in the middle, the scan is as it was before or as it should be after.
- If a scan's pages have changed since a backup was made, restoring adds the backup's version next to it, named
  "… (backup)", instead of choosing one for you. Restoring the same backup again doesn't add it twice.

### Development
- The database moves to version 3: a table of folders, and a scan's folder and page order. Scans are kept as they are.
- 8 new unit tests.

### Permissions
- Camera only, as in 0.2.1. Still no internet access.

## [0.2.1] - 2026-12-22

Backups: every scan in one file you keep yourself, so a lost or broken phone doesn't take your scans with it.

### Added
- Back up, in the ⋮ menu: saves every scan, trashed ones too, with its pages, name, dates and the text read on it, to
  one zip file wherever you pick, such as Downloads, a USB stick or a cloud folder another app provides. It goes
  through Android's own file picker, so ScanWright needs no storage permission. The pages in the zip are ordinary JPG
  pictures, so you can get at them on a computer without ScanWright.
- Restore from backup, in the ⋮ menu: pick a backup and ScanWright says when it was made and how many scans it has.
  Restoring adds the scans this phone doesn't have. It never deletes a scan and never adds one twice. A scan on both
  keeps the name given last.
- A box shows how far a backup or restore is, and keeps the screen on until it's done.

### Safety
- Every page is checked against the backup's own checksum before its scan is added. If a backup is damaged or cut
  short, or the phone fills up, the scans that came through whole are kept and ScanWright says how many that is.
- A backup that couldn't be finished is deleted, so half a file isn't mistaken for a whole one.
- A file that isn't a ScanWright backup, or is from another Plainwright app or a newer ScanWright, is turned down with
  a message saying which, and nothing is changed.

### Development
- The list inside the zip is `backup.json`, in the layout NoteWright and TaskWright use (`"format":
  "plainwright-backup"`), with `"app": "scanwright"`. It is read and written with kotlinx.serialization.
- 13 new unit tests, with damaged, cut-short and hostile zip files among them.

### Permissions
- Camera only, as in 0.2.0. Still no internet access.

## [0.2.0] - 2026-12-22

Text recognition: ScanWright reads the text on your pages, on the phone, so you can find a scan by what's on it,
copy its text, and share PDFs whose text can be searched and selected.

### Added
- Text recognition. Every saved page is read in the background, one page at a time, a few seconds a page, while the
  app is open. Scans made before this version are read the first time it opens; pages left unread when the app
  closes are read the next time. English only for now; other languages written in the Latin alphabet partly work.
- Search finds scans by the text on their pages as well as by name, any case and across line breaks. While
  searching, the words around the match show under the scan's name.
- A Text button under each page of a saved scan shows the text read on it, to read, select or copy. It says so when
  the page is still being read or has no text.
- PDFs, shared or saved, carry each page's text hidden under its picture, in the place it is printed. PDF viewers
  can search them, and select and copy their text. Pages not read yet are written as pictures only, as before.

### Changed
- The search box says "Search names and text", and finding nothing says so for the name and the text.

### Development
- Text recognition is [Tesseract](https://github.com/tesseract-ocr/tesseract) 5 with Leptonica, through
  [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) 4.9.0 (Apache License 2.0), which JitPack
  builds from its source. Gradle may fetch only that library from JitPack. It declares no permissions.
- The English model, `eng.traineddata` from [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) 4.1.0
  (Apache License 2.0, 4.1 MB), is bundled in the app and copied to its own storage the first time it is needed.
  Nothing is ever downloaded.
- The release APK grows from 4.1 MB to 15.4 MB, mostly Tesseract's native code for three kinds of processor (64-bit
  and 32-bit ARM, and x86_64). It is kept compressed in the APK and unpacked when installed: on a 64-bit phone about
  7.5 MB, plus the 4.1 MB model copied to the app's storage. 32-bit x86, which hardly any device running Android 9 or
  newer uses, is no longer built.
- The database moves to version 2, with a table of the text read on each page; scans are kept as they are. Where
  each word sits is kept in a small file next to its page.
- 10 new unit tests: searching text, the words around a match, the word files, and where the hidden PDF text goes.

### Permissions
- Camera only, as in 0.1.0. Still no internet access: the build checks the release APK for it.

## [0.1.0] - 2026-12-16

The first test release, with the same features as 0.0.6. The APK on the Releases page is signed and has a SHA-256
checksum next to it.

### Added
- Release APKs are signed with Plainwright's own key, and each one comes with a SHA-256 checksum, so you can check
  that the file you downloaded is the one built from this source.
- The store listing (name, descriptions and what's new) in `fastlane/metadata/android/en-US/`, where F-Droid reads it.

### Changed
- Release APKs no longer carry the list of libraries the build tools add by default, which was encrypted so that
  only Google could read it.

### Permissions
- Camera only, as in 0.0.6. Still no internet access.

## [0.0.6] - 2026-12-16

ScanWright finds the page by itself: the four corners start on the page's edges, for photos taken with the camera
and photos imported alike. Drag them as before to correct them.

### Added
- Page edges found automatically. ScanWright looks for the page's straight edges and starts the corners on them: on
  a dark desk, a wooden table or a pale one, in uneven light, with the page turned or seen at an angle, or with a
  thumb over its edge. Where the page runs off the photo, its corners there go to the photo's edge. It can still
  miss, mostly with white paper on a white table in bright, uneven light, or on a busy pattern such as a checked
  cloth: drag the corners as before, or tap Whole photo.
- Photos imported from the gallery or shared from another app get the same. Before, they always started at the
  whole photo. A picture that is already just the page, such as an earlier scan, usually still starts whole; one
  with a large photo printed on it may get its corners on that photo.
- When no page is found, the corners start at the whole photo and a note at the bottom says so: drag the corners
  onto the page, or keep the whole photo. The note goes once a corner is moved. Before, camera photos started a
  little inside the edges.

### Changed
- The 0.0.4 first guess, a page clearly lighter than the table, is kept as a second try for curled pages whose
  edges aren't straight.
- Reset corners goes back to the edges found; Whole photo is still one tap away.

### Fixed
- Emptying a Trash that holds more than 999 scans now works on Android 9 to 11 too.

### Accessibility
- TalkBack reads the "No page edges found" note when a page without found edges comes up.

### Development
- Finding the page is ScanWright's own code, about 700 lines of Kotlin: no library, no Google Play services,
  nothing downloaded. It runs off the main thread on a 640 by 480 copy of the photo, and the release APK grows by
  about 16 KB.
- 21 new unit tests on made-up photos of pages: tables of several kinds, pages turned, seen at an angle, running off
  the photo or held with a thumb, uneven light, and pages, forms and printed lines with no sheet edge in view.

### Permissions
- Camera only, as in 0.0.5. Still no internet access.

## [0.0.5] - 2026-12-16

Widgets and sharing: start a scan without opening the app first, take in photos shared from other apps, and share or
trash several scans at once.

### Added
- A home-screen widget: Scan opens the camera and the picture button opens the photo picker. It starts two cells wide
  and can be made wider or taller.
- App shortcuts: long-press the ScanWright icon for New scan or Import photos. Neither throws away a scan you are
  still reviewing.
- Share photos to ScanWright from the gallery, Files or any other app: up to 30 at a time open as the pages of a new
  scan. Once it is saved or thrown away, Back returns to the app the photos came from.
- Choose several scans: long-press one, or tap the new tick-list button above the list. Then share them all (one PDF
  per scan, or every page as a picture) or move them to the Trash together, with Undo. Select all is in the top bar,
  and Back stops choosing.
- Shutter sound, in the camera's ⋮ menu. It is off unless you turn it on. Where the law asks for a shutter sound, it
  always plays and the switch is left out.

### Changed
- ScanWright no longer lists itself in its own share sheet.
- Files shared together never share a name: a repeat gets " (2)", " (3)" and so on, so none overwrites another.

### Accessibility
- While choosing scans, TalkBack reads each scan as a tick box, ticked or not. Long-press is offered as "Select".
- Shutter sound is announced as a switch, on or off.

### Development
- CI now runs lint as well as the build and the unit tests.

### Permissions
- Camera only, as in 0.0.4. Still no internet access. Photos shared from another app come with a one-time pass to
  read them, so no storage permission is needed.

## [0.0.4] - 2026-12-11

Fixes from using 0.0.3 every day: the rough edges of taking, cropping, saving and sharing pages.

### Added
- Camera photos: the corners now start on the page when it is clearly lighter than what it lies on, such as white
  paper on a desk. When ScanWright can't tell, they start a little inside the edges as before. Reset corners goes back
  to wherever they started.
- While you drag a corner, a magnifier at the top of the screen shows the spot under your finger.

### Fixed
- After adding or retaking a page, the review opens on that page instead of going back to page 1.
- In Single mode, a quick double tap on the shutter no longer adds two pages.
- The camera stays upright while it is open, so holding the phone flat over a desk no longer turns the screen and
  restarts the camera.
- The clock and battery icons are white over the black camera in light mode too, where they were dark on black.
- Turning the phone while photos are being imported or a scan is being saved no longer stops it halfway.
- If some imported photos can't be opened, ScanWright says how many instead of leaving them out without a word.
- Corners at the very edge of the photo, where imported photos start, are as easy to grab as the others.
- Back while the first photo is still being prepared no longer closes the app.
- Search: the keyboard's search key puts the keyboard away, and coming back from a scan to the results no longer
  brings the keyboard up again. The header counts the scans found ("Found (2)") instead of all of them.
- Rename: the keyboard's Done key saves. Saving the name unchanged no longer moves the scan to the top of
  "Last changed".
- Sharing from the list says "Getting it ready to share…" while the PDF or pictures are made.
- Small phones and large text: the buttons along the bottom and the four filters share the width evenly, so the last
  one is no longer squeezed. On tablets, a saved scan's pages are no wider than a page should be.

### Accessibility
- TalkBack reads the review's page thumbnails as "Page 2 of 5" and says which one is selected.
- The sort sheet and the filters say which choice is selected; Grid lines is announced as a switch, on or off.
- Page numbers under a saved scan's pages are no longer read twice.

### Permissions
- Camera only, as in 0.0.3. Still no internet access.

## [0.0.3] - 2026-12-10

A "feels like home" pass, checked against how CamScanner and Adobe Scan work.

### Added
- Camera: a Single or Batch switch above the shutter. Single (the default) goes straight to the corners after each
  photo; Batch keeps the camera open for page after page. The choice is remembered.
- Camera: a ⋮ menu with grid lines over the picture, to help line the page up.
- Scans list: "All" with the number of scans above the list, a sort button with six orders (last changed, date made
  or name, either way round) and a button to switch between list and grid. Both choices are remembered.
- Search scans by name from the top bar.
- A fourth look for pages, Enhanced: brighter paper and darker ink, colours kept.
- Share asks how: as one PDF, or as JPG pictures, one per page.

### Changed
- New scans are named after the day and time, like "Scan 10 Dec 2026 18.34", so scans made the same day no longer need
  a number.
- Filters are shown as small previews of the page, in the order Original, Enhanced, Grayscale, Black and white.
- The shutter is a white circle inside a teal ring, and the gallery button now says Import.
- docs/FEEL.md rewritten: what each point is based on, and which version matches it.

### Permissions
- Camera only, as in 0.0.2. Still no internet access.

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
