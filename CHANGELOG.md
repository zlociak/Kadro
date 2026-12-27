# Changelog

## 2.1.0-beta
### Bug Fixes & Reliability
- Fixed GIF generation commands in both the download flow and local History tools: the palette `split` graph is now passed through FFmpeg `-filter_complex` and mapped explicitly.
- Fixed a queue worker hand-off race so an item added while the previous worker is draining cannot remain queued without a worker.
- Made queue cancellation cover `yt-dlp` processes, FFmpeg conversion processes, and TikTok downloads submitted to Android `DownloadManager`. Process cancellation retries briefly to cover the process-start race; TikTok queue items now remain active until their downloads actually finish.
- Queue jobs now preserve the selected MP4/MP3/GIF/Ringtone output mode. Failed or cancelled yt-dlp/FFmpeg jobs remove their partial download and incomplete GIF files instead of leaving cache or public-folder debris.
- Fixed queue output modes: GIF jobs now download a capped MP4 segment and run the same palette-based FFmpeg conversion as single downloads; Ringtone jobs use `Ringtones/Kadro` for both yt-dlp and TikTok paths.
- Facebook queue downloads now try the resolver's candidate URLs instead of only the original URL. The resolver handles relative `/login/?next=` targets, supports either common `og:url` / canonical attribute order, and caps HTML parsing to avoid unbounded reads.
- Fixed Media3 A–B loop scheduling so it follows actual playback state, restarts when playback resumes, and does not keep seeking while paused. Closing the player also hides its overlay cleanly.
- Trim validation now rejects an end time beyond a known media duration, and the live cut preview refuses invalid trim values instead of silently coercing them.
- Added collision-resistant names for locally generated MP3/GIF/ringtone files and main queue/download outputs. Partial temporary copies are deleted when URI copying fails.
- Bounded TikTok page and preview-image reads; preview images use connection/read timeouts and sampled decoding to limit memory use. Local FFmpeg tools check their own readiness flag even when yt-dlp initialization fails.
- Added Android 15 `dataSync` foreground-service timeout handling so the service leaves the foreground and stops when the system enforces its time limit.

### Compatibility Note
- The app still writes `yt-dlp` and local FFmpeg outputs directly under public folders using `Environment.getExternalStoragePublicDirectory()` and `File`. With `targetSdk 35`, this is not a complete scoped-storage implementation for Android 11–15. A proper `MediaStore` migration must also update the existing DownloadManager-backed history and auto-clean flows; this release makes directory failures explicit but does not claim to solve that broader migration.

### Maintenance
- Removed the stale root-level duplicate `MainActivity.java`.
- Preserved the TikTok parser (`Tt.java`), Android User-Agent handling, `youtubedl-android:0.18.1` interop, release `code=...` note, signing keystore, and GPL license.

## 2.0.0-beta (Kadro 2.0)
### Major New Features
- **4 Output Modes on Download Screen:** **MP4 Video**, **MP3 Audio** (with `320 / 192 / 128 kbps` bitrate selector), **GIF** (bundled FFmpeg `palettegen`/`paletteuse`, 480px, 12fps, max 20s, saved to `Pictures/Kadro`), and **Ringtone** (trimmed MP3 saved straight to `Ringtones/Kadro`).
- **Interactive Live Trim (`RangeSlider` + Loop Preview):** Two-way synced slider and `Start` / `End` fields, live selected duration label, quick presets (*First 15s*, *First 30s*, *Last 30s*, *Reset*), strict time validation, and **Preview cut (loop)** in Media3 ExoPlayer.
- **Active Download Queue Mini-Panel:** Live Home card showing platform badge, title, progress bar, speed (`MB/s` / `KB/s`), ETA, **per-item cancel**, **Cancel all**, **Clear done**, and **Retry failed**.
- **YouTube Multi-Select Playlist Picker:** Fetches up to 50 items with titles and durations, with checkboxes and *Select all / Deselect all*. Now detects `watch?v=...&list=` and `music.youtube.com/playlist?list=` too.
- **Expanded Platform Support (12 platforms):** TikTok, YouTube, YouTube Music, Instagram, Facebook, X/Twitter (plus `fxtwitter`/`vxtwitter`), Reddit, Twitch, SoundCloud, Vimeo, Pinterest, and Dailymotion — with automatic tracking-parameter URL cleaner (`utm_*`, `si`, `igsh`, `fbclid`, etc.).
- **Local Offline FFmpeg Tools in Files & History:** One-tap **Extract MP3**, **Convert to GIF** (custom start & duration), **Save as ringtone**, **Rename file**, **File details** (resolution, duration, bitrate, size, source link), **Download again**, and **GIF** filter chip.
- **Upgraded Media3 Player:** Added `−10s` / `+10s` skip buttons, **A–B loop markers** (*Set A*, *Set B*, *Clear A–B*), and **Use cut** to apply markers directly to Trim.
- **Customization & Diagnostics:** Restored **App Icon Switcher** (*Violet*, *Sunset*, *Mint*), added **Filename Template** picker (*Author + Title*, *Short*, *Title only*, *Date + Author*), **Embed cover & metadata** toggle, **Subtitle language** picker, **Default MP3 bitrate**, **Home stats pill**, dismissible **Clipboard banner** with clean URL preview, and **Engine Diagnostics** card (*Copy diagnostics*).

### Bug Fixes & Refactoring
- Removed stray duplicate `MainActivity.java` from the repository root.
- Split monolithic `MainActivity.java` into modular helpers (`TimeUtils.java`, `MediaLinks.java`, `FacebookResolver.java`, `DownloadOptions.java`, `QueueManager.java`, `Work.java`).
- Fixed `saveUrlForDownload` & `registerYtdlFile`: source URLs are now saved for **all TikTok downloads** and **every queue/playlist item** (fixes *Copy link* and *Duplicate warning*).
- Fixed `startQueueDownload` reading UI views from a background thread (now uses immutable `DownloadOptions` snapshot).
- Fixed `auto_updates` toggle being ignored by the 7-day `yt-dlp` background updater, and updated `engine_at` after manual checks.
- Fixed blind `yt-dlp` update+retry on every error (now smart extractor-only retry on Wi-Fi, toggleable via `auto_retry_engine`).
- Fixed `computeYtdlBucketSizes` dead ternary and stopped double-counting audio size for muxed streams.
- Fixed `pasteAndGo()` to extract clean supported URLs instead of pasting raw text.
- Added strict `TimeUtils.validateTrim()` and changed trim inputs to `text` with `digits="0123456789:"` so `:` works on all keyboards.
- Added `isAlive()` lifecycle guards across background `runOnUiThread` callbacks.
- Fixed A–Z history sorting for Polish/locale diacritics using `Collator`.
- Cleaned 33+ unused legacy keys across all 5 `strings.xml` files.
- Fixed `README.md` broken image link, double-bracket badges, and license badge (`GPL v3.0`).

---

## 1.7.0-beta
- Added Quick Settings tile (`PasteTile.java`), foreground service (`Work.java`), basic YouTube playlist support, runtime permission prompts, and automatic Wi-Fi engine updates.

---

## 1.6.1-beta
- Auto-hide keyboard on download screen, *Paste & Go*, and tab switch.
- Shortened Trim hints across all 5 languages.
- Removed `cookies.txt` import UI and logic.

## 1.6-beta
- Merged *Check for updates* and *Update `yt-dlp` engine*, added *Other versions / Rollback*, *Paste & Go*, *Copy link*, history sorting, storage breakdown, duplicate warning, haptics toggle, SponsorBlock, optional Trim, and optional Subtitles (`.srt`).
- Removed JSON settings export/import and *Rich animations* toggle; fixed Auto-Clean chip wrapping.

## 1.5.3-beta
- Fixed onboarding button visibility, disappearing `nav`/`title` bars, and upgraded Facebook desktop-UA redirect/canonical/`story.php` resolution.

## 1.5.2-beta
- Fixed initial Facebook `/share/` & `fb.watch` redirect resolver.

## 1.5.1-beta
- Fixed recursive `StackOverflowError` in `makeFileName()`, added `yt-dlp` fallback for TikTok, real error display, and Crash Logger.

## 1.5-beta
- Async thumbnails (`LruCache`), adaptive preview card, Rich Media Info card, quality chip sizes, live download speed, Media3 snapshot, recent links history, date filters, mobile data warning, and `yt_audio_default`.

## 1.4-beta
- Multi-platform downloads via `youtubedl-android` (`0.18.1`) + bundled `FFmpeg`, platform badges, engine updater, live progress & ETA, multi-link queue.

## 1.3-beta
- Built-in AndroidX Media3 (ExoPlayer) player, redesigned Files & History, Auto-Clean Manager, daily auto-update checks.

## 1.2-beta
- Fixed ETA, 9:16 preview, clipboard banner, recent downloads, multi-link queue, 5 stable languages (EN, PL, ES, FR, DE).

## 1.1-beta
- No-watermark TikTok best quality, fallback links, carousel progress, instant share download, dark-mode-safe `#FreeApp` banner.
