# Pocket Steward 1.4.0-dev20

This update finishes the everyday file-browser features in the Files tab. Nothing here uses AI. Every change to your files still goes through the confirm sheet, the task journal and Undo, and nothing is ever deleted: removal means Trash.

Provenance: built on Pat's go, Dec 15 2026 12:23 AM ET, main channel, "All 12 but make sure the UI isnt shit". Branch `claude/files-browser-gaps-20261215`, commits 2d9841d, ed4f079, ba3e274 and the commit that adds this guide. Version code 60.

## Status of this build

- The code compiles and packages into an app in the cloud.
- The one launch check has not been run: it needs a phone or emulator, and the cloud machine has neither.
- Nothing in this guide has been tried on a phone yet. SD card and USB drive support in particular was built with no hardware to try it on.

## What is new in the Files tab

### Tapping a file
A tap opens the file straight in the app Android uses for that kind of file. The app that opens it may save changes back to the same file. Tapping an APK hands it to Android's installer (the app now asks for the "install apps" permission for that hand-off; Android still shows its own install prompt). To choose a different app, use the three dots on the row, then **Open with…**. Tapping a zip opens its actions with **Unpack here** at the top.

### The three dots on every row
Each file and folder has a three-dot button at the right edge (top right corner of the picture in grid view). It opens a sheet from the bottom of the screen with:

- Four large buttons across the top: **Move to**, **Copy to**, **Share**, **Rename**.
- Below them, a list: Unpack here (zips), Open, Pin to Files home (folders), Open with… (files), Zip, Show in folder (from search or a category), Select, Details, and **Move to Trash** in red at the bottom.

Long-press still selects several items, as before.

### The bar when items are selected
Five evenly spaced buttons along the bottom: **Move to**, **Copy to**, **Share**, **Trash**, **More**. More holds Rename, Zip and Details. Nothing scrolls sideways, so all five fit on the folded cover screen.

### Move to and Copy to
Both open a folder list that slides up over most of the screen:

- A row of chips at the top jumps straight to Internal storage, any plugged-in drive, your pinned folders and the standard folders.
- Under that, the path you are in, then the folders inside it. Tap one to go in.
- At the bottom edge, under your thumb: **New folder**, **Browse instead**, and a full-width button that says where the items will go, for example "Move to Documents".

New folder asks for a name, makes the folder and puts the items in it as one step. Browse instead is the old way: the items are held, you walk to a folder in the normal list, then tap paste. The confirm sheet still appears before anything moves.

### Remembered view
Sort order, list or grid, and "show hidden files" now stay as you left them after the app closes.

### Pinned folders
Pin a folder from its three dots, or from the top-right menu while you are inside it. Pinned folders appear as star chips in a **Pinned** section on the Files home, and as chips in the Move to / Copy to list. **Edit** beside the Pinned heading turns the chips into remove buttons. If a pinned folder is on a drive that is unplugged, tapping it says so.

### Folder size
Details on a folder now adds up everything inside it, all levels deep, and shows the running total while it counts.

### Search
When you start a search inside a folder, two chips appear under the search box: **In (folder name)** and **Everywhere**. The folder choice is the default and looks at the folder as it is right now, including files the background library has not caught up with. Long result lists end with a **Show more results** button.

### Zip and unpack
**Zip** packs the chosen items into one zip beside them and asks for its name first. **Unpack here** makes a folder beside the zip with everything inside. Both show the usual confirm sheet before the result appears, and Undo sends the result to Trash. The originals are never touched. Password-protected zips are not supported and say so. Zip and unpack need All files access; in granted-folder mode they are not offered.

### SD cards and USB drives
A plugged-in drive shows as its own card on the Files home, under Internal storage, with its name and a used-space bar. Open it and browse like any folder. Each drive has its own Trash folder on that drive, and items trashed there still appear on the Trash screen. Files move and copy between drives. A folder changes drives by Copy only, because moving it would mean deleting the original file by file, and this app never deletes. A read-only drive is labelled, and is not offered as a place to move things to.

## What is new when another app shares files in

With two or more shared files ticked, the main button becomes **Save N copies to one folder**. Pick the folder once, review the list, approve. A name already taken in that folder gets " (2)" added. With one file ticked it is still **Save a copy**. **Organize copies and review** is unchanged. The file rows are larger and the whole row toggles its tick.

## Also in this build

- The Nov 28 fix to the file picker is back. It had been lost on the current code line.
- The old GitHub automation files (28 of them) moved to the scrap folder `_to_delete/github-automation-20261215/`, with a note on why. None are deleted.

## Left as they were, on purpose

- Trash itself.
- The Sort Downloads organizer.
- Folder copies stop at 5,000 files per folder.
- In granted-folder mode, folders still cannot be moved, renamed or trashed.

## Install

A signed build has to be made on the PC that holds the signing key; the cloud cannot carry that key. Install over the current app and keep app data, so saved reviews, task history and Undo stay.
