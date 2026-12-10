# How ScanWright should feel

ScanWright replaces CamScanner and Adobe Scan for people who just want to turn paper into a clean PDF.
People who switch should feel at home on day one: the camera button sits where their thumb expects it, and
taking, cropping and sharing pages works the way they already know.

This page is written **clean-room**. It describes what those apps do, from using them as a normal user on a
phone (December 2026). No code, artwork, icons or text was copied from them, and nothing here may be. ScanWright
writes its own code, uses its own icon and colours, and words things in its own voice.

## What people already know (keep it)

| Habit | Seen in | ScanWright |
|---|---|---|
| A big round camera button at the bottom of the home screen starts a scan | both | Teal round button, bottom centre. |
| The documents list opens first, newest at the top, each with a small picture of the first page | both | Same: first page, name, page count and date. |
| New documents are named after the day they were made | both | "Scan 10 Dec 2026", then "(2)", "(3)" the same day. |
| The camera fills the screen; a large round shutter sits at the bottom centre | both | Same. A white flash on the screen confirms each photo. |
| Flash control at the top of the camera: off, auto, on | both | One button that cycles off, auto and on. |
| Take several pages in a row; a stack of thumbnails with a page count shows how many | both | The last page with a counter at the bottom right; tap it to review. |
| Import photos you already took, from the camera screen or the home screen | both | Gallery button at the bottom left of the camera and in the home top bar. Uses the system photo picker. |
| Drag four round handles onto the page corners; the page is straightened | both | Same, with the area outside the corners dimmed. |
| Rotate, retake or delete a page before saving | both | All three along the bottom of the corners step. |
| Pick a look for the page: original colours, greyscale, black and white | both | Original, Grayscale, Black and white, per page or for every page at once. |
| A row of page thumbnails while reviewing, with a + to add more | both | Same row under the page. |
| A saved document shows its pages, with share and more along the bottom | both | Share, Save PDF, Rename, Delete along the bottom. |
| Share as PDF through the phone's share menu | both | Makes the PDF on the phone and opens Android's share sheet. |
| Deleted documents can be brought back for a while | CamScanner (recycle bin) | Trash keeps scans 30 days; restore or delete for good. Undo straight after deleting. |

## What people put up with (leave it out)

These are the parts of those apps that ScanWright removes on purpose:

- Sign-up and sign-in before the first scan, or to keep scanning. ScanWright opens on your scans.
- Watermarks stamped on exported PDFs. ScanWright never marks your pages.
- Paywalls, premium badges on filters, page limits, trial banners and "Upgrade" buttons. Everything is free.
- Uploading scans to someone's cloud, or syncing them by default. Scans stay on the phone; ScanWright has no
  internet permission.
- Ads, including full-screen ads after saving or sharing.
- Asking for storage, location or contacts. ScanWright asks for the camera only, the first time you tap the camera
  button, and explains why if you say no. Importing uses the system photo picker, which needs no permission.

## Versions

- **0.0.2:** scan with the camera (several pages in a row, flash), import photos, drag four corners to straighten
  each page, rotate, retake, delete, three filters, save on the phone, rename, share as PDF, save PDF to a folder you
  choose, Trash. **No automatic edge detection yet:** the corners start a little inside the photo's edges (imported
  photos start at the whole photo), and you drag them onto the page.
- **Later:** automatic page edge detection, a Clean filter, text recognition so scans can be searched, add pages to a
  saved scan, reorder pages, folders, export as JPG, QR codes, home-screen shortcut.
