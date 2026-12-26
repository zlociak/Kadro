## 1.6.1-beta
- **Auto-hide keyboard:** Automatically closes the soft keyboard when opening the Download screen, pressing *Paste & Go*, or switching tabs so it no longer covers the format/quality/trim options.
- **Shorter Trim input hints:** Shortened `Start` / `End` hints across all 5 languages (`Start (00:15)` / `Koniec (01:30)`) so they never get truncated on smaller screens.
- **Removed `cookies.txt` import:** Cleaned up the optional cookies UI and logic from *Settings → General*.

## 1.6-beta
### Cleanup, UI & Stability
- Removed unused JSON Settings export/import buttons.
- Fixed Auto-Clean Manager chip row wrapping (`Off`, `7 days`, `14 days`, `30 days`, `60 days`) so chips no longer clip or hide off-screen.
- Removed the "Rich animations" toggle while keeping smooth Material 3 transitions always enabled safely.
- Merged **Check for updates** and **Update download engine (`yt-dlp`)** into a single button that checks both and reports a combined result.
- Hardened UI/background lifecycle guards (`isAlive()`) and haptic feedback on completion/errors.

### New Features
- **Other versions / Rollback** button in *Settings → General* to browse the last 15 GitHub releases, download any APK, or open its release page (with a downgrade note for Android).
- **Paste & Go** button next to the home Download button.
- **Copy link** action inside *Files & History* item menu.
- **Sorting** (*Newest*, *Oldest*, *Largest*, *Name A–Z*) in *Files & History*.
- **Storage stats breakdown** (total size + video/audio counts) and **Open downloads folder** button.
- **Duplicate download warning** (*Open existing* / *Download again*).
- **Haptic feedback** toggle (enabled by default).
- **Optional `cookies.txt` import** in *Settings → General* (for login-gated Facebook/Instagram links).
- **SponsorBlock for YouTube** (optional, **OFF by default**) via `yt-dlp` `--sponsorblock-remove`.
- **Optional Trim (Start – End time)** on the download screen using `yt-dlp` `--download-sections`.
- **Optional Subtitles (`.srt`)** toggle for YouTube video downloads.

## 1.5.3-beta
- Fixed Settings Appearance screen showing the onboarding "Next" button (`R.id.done` hidden by default in layout and only styled/shown during active setup steps).
- Fixed bottom/top bar randomly disappearing by removing overlapping `TransitionManager.beginDelayedTransition` calls in `onCreate`/`onResume`, ending active transitions before starting new ones, and explicitly restoring chrome visibility/alpha.
- Upgraded Facebook downloader resolution: desktop Chrome User-Agent, `og:url`/canonical HTML extraction, tracking parameter stripping, and automatic `story.php` -> `/videos/`, `/watch/?v=`, `/reel/` fallback candidates before failing.

# Changelog

## Kadro v1.5.2-beta (Hotfix)
- **Facebook `/share/` & `fb.watch` redirect resolver:** Unwraps `facebook.com/share/r/...` and `/login/?next=...` redirects (stripping tracking query params like `rdid` / `_fb_noscript` / `share_url`) before passing the URL to `yt-dlp`, plus passes browser `User-Agent` and `Accept-Language` headers for Facebook requests.

---

## Kadro v1.5.1-beta (Hotfix)
- **Fixed critical bug affecting all downloads (TikTok, YouTube, Instagram, Facebook):** `makeFileName()` was accidentally calling itself recursively instead of `Tt.safeFileName()`, causing a `StackOverflowError` on every download attempt.
- Added empty-URL guard and automatic `yt-dlp` fallback if TikTok's `DownloadManager` fails to start.
- Shows real error details on the download screen instead of generic *Size: calculating…* on failure.
- Added built-in Crash Logger with one-tap *Report on GitHub* button.

---

## Kadro v1.5-beta

### Design & UX
- **Removed "Compact interface"** setting (unused / redundant).
- **Fixed bottom navigation label bug** on *Files & History* using a crisp short tab label (`Files` / `Pliki` / `Archivos` / `Fichiers` / `Dateien`) with `labelVisibilityMode="labeled"` and a full *Files & History* heading inside the page.
- **Smart thumbnails in Files & History & Recent Downloads:** Rounded `52×52dp` real video/photo thumbnails loaded asynchronously with `LruCache` — **automatically checks file existence and falls back to the icon if the file was deleted**.
- **Adaptive preview card:** Smoothly fits both vertical (9:16) TikToks and horizontal (16:9) YouTube/Facebook videos without excessive black letterboxing.
- **Rich Media Info card on Download screen:** Shows **creator (`@author` / uploader)**, **duration**, and stats (**views, likes, comments, shares**) plus **estimated/exact file sizes** inside quality chips for both TikTok and `yt-dlp`.

### New Features
- **Live download speed (`MB/s` / `KB/s`):** Shown alongside percentage/size and ETA for both TikTok (`DownloadManager`) and `yt-dlp`.
- **Save frame (Snapshot) in Media3 player:** One-tap camera button captures the current video frame as a `.jpg` in `Pictures/Kadro`.
- **Short clean filenames toggle:** Option in Settings → General to save as `@author_id` without hashtags/descriptions.
- **Recent links history (last 5):** Clock icon next to the link box opens the last 5 links with one tap (or clears them).
- **Date filters in Files & History:** `Any time` / `Today` / `This week` chips alongside search and media-type filters.
- **Mobile data warning for batch queue:** Asks for confirmation before queuing 2+ links when not on Wi-Fi.
- **Settings backup & restore (JSON):** Export and import all app preferences from Settings → General.
- **YouTube audio-only (`MP3`) default toggle:** Automatically selects `MP3` when opening a YouTube link without overriding your default format for other platforms.

---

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
