# How ScanWright should feel

ScanWright replaces CamScanner and Adobe Scan for people who just want to turn paper into a clean PDF.
People who switch should feel at home on day one: the camera button sits where their thumb expects it, and
taking, cropping and sharing pages works the way they already know.

This page is written **clean-room**. It describes how those apps behave and where their buttons sit, from a set of
screenshots of both apps taken on an Android phone in December 2026 (46 of CamScanner, 11 of Adobe Scan) and from using
them as a normal user. The screenshots are not kept in this repository. No code, artwork, icons or text was copied from
either app, and nothing here may be. ScanWright writes its own code, uses its own icon and colours, and words things in
its own voice.

What the screenshots covered: first launch, the home and files screens, the camera and its many modes, the camera
settings, the sort sheet, the settings pages, sign-in and paywalls. What they did not cover, because no page was scanned:
the crop screen, the filter screen, a saved document and the share flow. Those rows below come from general use of the
apps and say so.

## What people already know (keep it)

"0.0.2" means ScanWright 0.0.2 already worked this way; "0.0.3", "0.0.4" and "0.0.5" mean that version changed to
match.

| Habit | Seen in | ScanWright |
|---|---|---|
| A big round camera button starts a scan from the home screen: bottom centre in Adobe Scan, bottom right in CamScanner | both | Teal round button at the bottom centre. **0.0.2** |
| The files list shows a count of everything ("All" and the number) with sort, grid-or-list and select buttons on the right | CamScanner | "All (3)" above the list, with select, sort and grid-or-list buttons. **0.0.3**, select **0.0.5** |
| Choose several documents, then share or delete them together | CamScanner | Long-press a scan or tap the tick-list button; the top bar shows how many, with Select all, Share and Move to Trash. **0.0.5** |
| Sort sheet from the bottom with six orders: last changed, date made and name, each either way round, the chosen one ticked | CamScanner | Same six orders, the choice remembered. **0.0.3** |
| Search sits at the top of the home screen | CamScanner | Search button in the top bar; filters scans by name as you type. **0.0.3** |
| Each scan shows its first page, its name and a date | both | List or grid of cards. **0.0.2**, grid **0.0.3** |
| New scans are named after the moment they were made: day, month, year, hours and minutes | CamScanner | "Scan 10 Dec 2026 18.34". **0.0.3** (0.0.2 used the day only) |
| Empty list: a simple picture, one line saying there are no scans yet, and a hint to use the camera or import | both | Same idea, in our own words. **0.0.2** |
| The camera fills the screen with a close button at the top left | both | Same. **0.0.2** |
| Flash sits at the top right of the camera, next to a ⋮ menu for camera options | CamScanner | Flash cycles off, auto, on; ⋮ holds Grid lines. **0.0.2** flash, **0.0.3** menu |
| Grid lines over the picture can be turned on in the camera options | CamScanner | Same, remembered between visits. **0.0.3** |
| The shutter sound is a switch in the camera options, off at first | CamScanner | ⋮ Shutter sound, off at first; always on where the law asks for it. **0.0.5** |
| A two-part switch above the shutter picks **Single** (one page, then straight to cropping) or **Batch** (keep taking pages); Single is chosen at first | CamScanner | Same switch, same default, remembered. **0.0.3** (0.0.2 always worked like Batch) |
| The shutter is a big white circle inside a coloured ring, bottom centre | CamScanner (Adobe Scan: grey inside a white ring) | White circle inside a teal ring. **0.0.3** (0.0.2 had a white ring) |
| Import from the gallery is a picture icon with a short label beside the shutter | both (Adobe Scan bottom left, CamScanner bottom right) | Bottom left with the label "Import", like Adobe Scan. **0.0.2** icon, **0.0.3** label |
| The pages taken so far show as a small picture at the bottom right | Adobe Scan | Last page with the page count on top; tap it to review. **0.0.2** |
| Camera refused: a short reason and a button straight to the phone's settings | Adobe Scan | A dialog with the reason, Open Settings and Import photos. **0.0.2** |
| Drag round handles onto the four page corners; the page is straightened (general use) | both | Same, with the area outside the corners dimmed. **0.0.2** |
| The corners start on the page the app found in the photo (general use) | both | A simple first guess when the page is clearly lighter than the table; otherwise a little inside the edges. **0.0.4** (full edge detection later) |
| While a corner is dragged, a magnifier shows the spot under the finger (general use) | both | Round magnifier at the top, on the side away from the finger. **0.0.4** |
| Rotate, retake or delete a page before saving, with a strip of page thumbnails and a + to add more (general use) | both | Same. **0.0.2** |
| Filters shown as a row of small previews of the page with names under them: the original first, then a brightened colour version, greyscale and black and white (general use) | both | Original, Enhanced, Grayscale, Black and white, as small previews of the page. **0.0.3** (0.0.2 had three filters as plain chips) |
| Share a scan as a PDF or as pictures (general use) | both | Share asks: PDF (all pages in one file) or Pictures (JPG, one per page). **0.0.3** (0.0.2 shared PDF only) |
| A home-screen widget starts a scan in one tap | CamScanner | A teal widget, two cells wide: Scan, and a button to import photos. **0.0.5** |
| Deleted documents can be brought back for a while | CamScanner | Trash keeps scans 30 days; restore or delete for good, and Undo straight after deleting. **0.0.2** |

## What people put up with (leave it out)

These are the parts of those apps that ScanWright removes on purpose:

- A sign-in wall before the first scan (Adobe Scan asks for a Google, Facebook or Apple account, and can add a
  "prove you're not a robot" puzzle). ScanWright opens on your scans.
- Onboarding slides that end in a free-trial offer, yearly and weekly plans, premium crowns, "Upgrade" buttons and
  "free" badges on the capture button. Everything is free.
- Watermarks stamped on exported pages. ScanWright never marks your pages.
- Cloud storage, auto-upload, sign-in to Google Drive, Dropbox, OneDrive and others, and "import from other apps"
  banners. Scans stay on the phone; ScanWright has no internet permission.
- Ads, reward points, education offers and "What's new" feeds.
- Widget help pages asking you to let the app run in the background and to turn off battery saving. ScanWright's
  widget is two buttons that open the app; it never runs in the background.
- A permission manager asking for notifications, photos, location and nearby devices. ScanWright asks for the camera
  only, the first time you tap the camera button. Importing uses the system photo picker, which needs no permission.
- A long strip of camera modes for features that send pages to a server (to Word, to Excel, translate, AI chat,
  restore and colourise photos, counting objects). ScanWright scans documents.

## Versions

- **0.0.2:** scan with the camera (several pages in a row, flash), import photos, drag four corners to straighten
  each page, rotate, retake, delete, three filters, save on the phone, rename, share as PDF, save PDF to a folder you
  choose, Trash.
- **0.0.3:** the "feels like home" pass from the screenshots: Single or Batch switch above the shutter, white shutter in
  a teal ring, labelled Import button, ⋮ camera options with grid lines; "All (n)" header with a six-way sort sheet and
  grid or list view; search by name; names with the time; Enhanced filter and filter previews; share as PDF or JPG
  pictures.
- **0.0.4:** fixes from daily use: corners start on the page when it stands out from the table, a magnifier while
  dragging a corner, the review opens on the page just taken, the camera stays upright, imports and saves survive
  turning the phone, and layout and TalkBack fixes for small screens, large text and tablets.
- **0.0.5:** widgets and sharing: a home-screen widget and long-press app shortcuts for New scan and Import photos;
  photos shared from any app open as a new scan; choose several scans to share or move to the Trash together; a
  shutter sound switch.
- **Not yet, still to come:** full automatic page edge detection (both apps find the page in any light; ScanWright's
  first guess only works when the page is lighter than the table, and imports still start at the whole photo),
  automatic capture when the page is steady, camera modes for ID cards, books, whiteboards and QR codes, folders,
  importing PDF files, reordering pages, adding pages to a saved scan, and text recognition so scans can be searched.
