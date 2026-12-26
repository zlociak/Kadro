<div align="center">

# Kadro

**A minimalist, ad-free media downloader & toolkit for Android, built with Material Design 3.**

Save videos, audio, GIFs, ringtones, subtitles, and photo slideshows from **12+ platforms** — no ads, no analytics, and no third-party downloader websites.

[![Release](https://img.shields.io/github/v/release/zlociak/Kadro?style=for-the-badge&color=6750A4&label=Release)](https://github.com/zlociak/Kadro/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/zlociak/Kadro/apk.yml?style=for-the-badge&color=1E8E3E&label=Build)](https://github.com/zlociak/Kadro/actions)
[![License](https://img.shields.io/badge/License-GPL%20v3.0-49454F?style=for-the-badge)](LICENSE)

[**Download Latest APK**](https://github.com/zlociak/Kadro/releases/latest) · [Features](#features) · [How to use](#how-to-use) · [Languages](#languages) · [Open-source](#open-source-libraries)

</div>

---

## Supported Platforms

| Platform | What you can save | Engine |
| :--- | :--- | :--- |
| **TikTok** | Videos (MP4), audio (MP3), photo slideshows, GIFs, ringtones | Fast built-in parser + automatic `yt-dlp` fallback |
| **YouTube & YT Music** | Videos, Shorts, Playlists (picker up to 50), `MP3`, subtitles (`.srt`), SponsorBlock | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |
| **Instagram & Facebook** | Public Reels, videos, audio (with Facebook redirect/canonical resolver) | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |
| **X / Twitter, Reddit, Twitch, SoundCloud, Vimeo, Pinterest, Dailymotion** | Videos, clips, audio, GIFs, ringtones | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |

## Key Features (v2.0)

- **4 Output Modes:** `MP4` video, `MP3` audio (`320 / 192 / 128 kbps`), animated **`GIF`** (480px, 12fps, max 20s via FFmpeg), and **`Ringtone`** (saved directly to `Ringtones/Kadro`).
- **Interactive Live Trim:** Material 3 `RangeSlider` synced with `Start`/`End` inputs, quick presets (*First 15s / First 30s / Last 30s*), strict time validation, and **loop preview** in Media3 ExoPlayer.
- **Active Download Queue Mini-Panel:** Live progress, speed, ETA, per-item cancel, cancel all, clear done, and retry failed right on the Home screen.
- **Multi-Select YouTube Playlist Picker:** Browse up to 50 videos with durations and queue only the ones you want.
- **Local Offline FFmpeg Tools:** Inside *Files & History*, extract `MP3`, convert clips to `GIF`, save as ringtone, rename files, view technical metadata, or re-download from the clean source link.
- **Upgraded Media3 Player:** `−10s` / `+10s` skip, **A–B loop markers**, frame snapshot (`Pictures/Kadro`), speed (`0.5×`–`2×`), repeat, and persistent mute.
- **Smart Link Hygiene:** Automatically strips tracking parameters (`utm_*`, `si`, `igsh`, `fbclid`, etc.), includes dismissible clipboard banner, *Paste & Go*, and Quick Settings tile.
- **Files & History:** Search, type filters (*All / Video / Audio / Photo / GIF*), date filters, locale-aware sorting, storage breakdown, duplicate warning, and optional **Auto-Clean Manager** (`7 / 14 / 30 / 60` days, safe Trash on Android 11+).
- **Updates & Diagnostics:** Merged **App + `yt-dlp` update check**, **Other versions / Rollback** (last 15 releases), **Crash Logger**, and **Engine Diagnostics** card.

## Personalization

- **Themes:** System default, Light, and Dark modes
- **Colors:** Material You dynamic color (Android 12+) plus 7 preset swatches
- **App Icons:** *Violet*, *Sunset*, and *Mint* adaptive icons
- **Filename Templates:** *Author + Title*, *Short (Author + ID)*, *Title only*, or *Date + Author*

## Install

1. Download **`Kadro.apk`** from the [Releases](https://github.com/zlociak/Kadro/releases/latest) page.
2. Open the file on your Android device *(64-bit `arm64-v8a`, Android 8.0+)*.
3. If prompted, allow installing apps from this source.

## Languages

| Flag | Language |
| :---: | :--- |
| 🇬🇧 | English |
| 🇵🇱 | Polski |
| 🇪🇸 | Español |
| 🇫🇷 | Français |
| 🇩🇪 | Deutsch |

## Open-source Libraries

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for full details:

- **[AndroidX Media3 (ExoPlayer)](https://github.com/androidx/media)** — Apache License 2.0
- **[youtubedl-android](https://github.com/yausername/youtubedl-android)** — GPL-3.0
- **[yt-dlp](https://github.com/yt-dlp/yt-dlp)** — The Unlicense
- **[FFmpeg](https://ffmpeg.org/)** — GPL-3.0-or-later / LGPL-2.1-or-later
- **[Material Components for Android](https://github.com/material-components/material-components-android)** — Apache License 2.0

## Privacy & Build

- **No ads, no analytics.** Connects only to the selected platform and GitHub Releases / `yt-dlp` updates.
- **Automated builds.** GitHub Actions (`.github/workflows/apk.yml`) builds and signs `Kadro.apk` with the public `kadro.keystore` so updates install cleanly.

---

<div align="center">
  <sub>GNU General Public License v3.0 · Built by <strong>zlociak</strong></sub>
</div>
