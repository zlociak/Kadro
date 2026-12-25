# Changelog

## Kadro v1.2-beta

### New Features
- **Built-in media player:** Play downloaded videos and audio right inside Kadro with playback controls (while keeping the "Open in Files" button).
- **Upgraded home screen:**
  - Quick **Video / Audio** format selector directly on the home screen.
  - **Clipboard banner:** Automatically detects a TikTok link in your clipboard and lets you paste & open it in one tap.
  - **Recently downloaded** list (top 3 files) right below the link field for instant playback.
  - Quick clear button in the link input field.
- **Multi-link queue:** Paste text containing multiple TikTok links to detect and queue them all at once.
- **History stats & filters:** Shows total downloaded file count and storage used, plus filter chips (`All` / `Video` / `Audio` / `Photos`).
- **Color swatch previews:** Theme color chips now display actual color circles so you can preview every palette before selecting it.

### Fixes & Improvements
- **Fixed ETA / remaining time calculation:** Uses smoothed download speed measured only after data begins flowing (instead of dividing by connection startup latency), eliminating unrealistic estimates like "112 sec left" for a 2-second download.
- **Vertical 9:16 TikTok preview:** Full preview image is now displayed without cropping.
- **Cleaner UI:** Removed the unused "Cover" button, removed icons from quality chips, and temporarily removed the app icon switcher.
- **Focused language support:** Kept the 5 most stable languages (English, Polish, Spanish, French, German) and removed incomplete/experimental locales.

---

## Kadro v1.1-beta

### Fixes & Improvements
- **No-watermark "Best" quality:** Switched from `downloadAddr` (often watermarked) to the highest-bitrate clean stream from `bitrateInfo` with automatic fallback to `playAddr`.
- **Backup link fallback:** Automatically retries alternate stream URLs if the primary download fails, plus a **Retry download** button.
- **Carousel progress tracking:** Tracks all photos in slideshow posts (`X / Y`) instead of only monitoring the last image.
- **True instant download on share:** Starts downloading automatically after metadata loads when enabled.
- **Dynamic quality labels:** Displays real resolution and estimated file size (e.g. `1080p • 4.2 MB`) and hides quality chips for MP3/slideshows.
- **Cleaner filenames:** Readable `@author_short-caption` naming.
- **Dark-mode-safe `#FreeApp` banner:** Replaced the 619 KB static image with a lightweight Material 3 banner card.
- **Smoother language switching:** Removed redundant `setApplicationLocales` call in `onCreate()` and added fade transitions.
- **Clear history & status badges:** Added a "Clear history" confirmation dialog and status indicators (`✓`, `⏳`, `✗`) in History.
- **Better GitHub Actions summaries:** Clear status notes when a release is published or skipped in `apk.yml`.
