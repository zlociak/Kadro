# Changelog

## Kadro v1.4-beta

### New Features
- **Multi-platform downloads (TikTok, YouTube, Instagram, Facebook):** Integrated **`youtubedl-android` (`0.18.1`)** with bundled **`yt-dlp`** and **`FFmpeg`** (`arm64-v8a`).
  - **YouTube:** Videos & Shorts with real resolution choices (`1080p`, `720p`, `480p`, `360p` — merged with audio via FFmpeg) and `MP3` audio extraction.
  - **Instagram & Facebook:** Public Reels, videos, and audio.
  - **TikTok:** Powered by `yt-dlp`, with the existing fast `Tt.java` Android User-Agent parser kept as an automatic fallback (including photo slideshows!).
- **Platform badge:** Displays a colored pill (`TikTok` / `YouTube` / `Instagram` / `Facebook`) on the download preview screen and clipboard banner.
- **In-app engine updater:** New **"Update download engine (yt-dlp)"** button in **Settings → General** so you can update extractors without installing a new APK.
- **Live `yt-dlp` progress & ETA:** Real-time percentage and remaining time directly from `yt-dlp` (plus Cancel support when leaving the download screen).
- **Multi-link queue:** Works with mixed links from TikTok, YouTube, Instagram, and Facebook in a single paste.
- **Open-source attribution:** Updated **Settings → Info** and `THIRD_PARTY_NOTICES.md` for `youtubedl-android`, `yt-dlp`, and `FFmpeg`.

---

## Kadro v1.3-beta

### New Features
- Built-in player powered by **AndroidX Media3 (ExoPlayer)** with speed (`0.5×`–`2×`), loop, and persistent mute.
- Redesigned **Files & History** tab with Material 3 cards, search bar, and single-file **Move to Trash**.
- Optional **Auto-Clean Manager** (`7 / 14 / 30 / 60` days, safely moves old files to Trash on Android 11+).
- Automatic updates enabled by default (daily background check).
- Moved MP4/MP3 selector back to the download screen and fixed the language-switch black flash using concrete `windowBackground` colors.

---

## Kadro v1.2-beta
- Fixed ETA calculation, vertical 9:16 preview, clipboard banner, recent downloads, multi-link queue, history stats & filters, color swatch dots, 5 stable languages (EN, PL, ES, FR, DE).

## Kadro v1.1-beta
- No-watermark TikTok best quality, backup link fallback, carousel `X / Y` progress, instant download on share, readable filenames, dark-mode-safe `#FreeApp` banner.
