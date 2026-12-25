# Changelog

## Kadro v1.3-beta

### New Features
- **Real built-in player (AndroidX Media3 / ExoPlayer):** Replaced the basic `VideoView` prototype with Google's minimalist open-source **ExoPlayer (`media3`)**:
  - Immediately stops and releases audio/video when exiting, pressing Back, or leaving the app.
  - Playback speed selector (`0.5×`, `1×`, `1.5×`, `2×`), loop/repeat toggle, and mute button (remembers mute state).
  - Full open-source attribution added in **Settings → Info**, `README.md`, and `THIRD_PARTY_NOTICES.md`.
- **Upgraded "Files & History" tab:** Renamed from *History*, redesigned with Material 3 cards showing file type icon, size, date, and status badge — plus a **search bar** to filter by filename or author and a **Move to Trash** option for individual files.
- **Optional Auto-Clean Manager:** Disabled by default. Lets you pick an interval (`Off` / `7` / `14` / `30` / `60` days), shows how many files and how much space can be freed, warns clearly before enabling, and safely moves old files to the phone's **Trash** (using `MediaStore.createTrashRequest` on Android 11+, recoverable for 30 days) instead of permanently deleting them.
- **Automatic updates enabled by default:** Checks GitHub Releases quietly once every 24 hours on launch (still toggleable in Settings).

### Fixes & Improvements
- **Cleaner home screen:** Moved the **Video (MP4) / Audio (MP3)** selector back to the "Continue" download screen as requested.
- **Fixed language-change black flash:** Replaced the attribute-based `windowBackground` with concrete light/dark Material 3 surface colors and smooth fade window animations.

---

## Kadro v1.2-beta

### New Features
- Built-in media player preview, clipboard link banner, recently downloaded list, multi-link queue, history stats & filters, and color swatch dots.
- Fixed ETA / remaining time calculation using smoothed download speed after data starts flowing.
- Vertical 9:16 TikTok preview, removed Cover button and quality chip icons, temporarily removed app icon picker, kept the 5 most stable languages (EN, PL, ES, FR, DE).

---

## Kadro v1.1-beta

### Fixes & Improvements
- No-watermark "Best" quality using `bitrateInfo`, automatic backup link fallback, carousel `X / Y` progress, true instant download on share, readable `@author_caption` filenames, dark-mode-safe `#FreeApp` banner, and clear history dialog.
