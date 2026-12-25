<div align="center">

<img src="docs/kadro.png" width="96" height="96" alt="Kadro Icon" />

# Kadro

**A minimalist media downloader for Android, built with Material Design 3.**

Save videos, audio, and photo slideshows from **TikTok**, **YouTube**, **Instagram**, and **Facebook** — no ads, no analytics, and no third-party downloader websites.

[[https://img.shields.io/github/v/release/zlociak/Kadro?style=for-the-badge&color=6750A4&label=Release]](https://github.com/zlociak/Kadro/releases/latest)
[[https://img.shields.io/github/actions/workflow/status/zlociak/Kadro/apk.yml?style=for-the-badge&color=1E8E3E&label=Build]](https://github.com/zlociak/Kadro/actions)
[[https://img.shields.io/badge/License-MIT-49454F?style=for-the-badge]](LICENSE)

[**Download Latest APK**](https://github.com/zlociak/Kadro/releases/latest) · [Features](#features) · [How to use](#how-to-use) · [Languages](#languages) · [Open-source](#open-source-libraries)

</div>

---

## Supported Platforms

| Platform | What you can save | Engine |
| :--- | :--- | :--- |
| **TikTok** | Videos (MP4), audio (MP3), photo slideshows | Built-in parser + automatic `yt-dlp` fallback |
| **YouTube** | Videos & Shorts (`1080p+`, `720p`, `480p` MP4) and audio (MP3) | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |
| **Instagram** | Public Reels, videos, and audio | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |
| **Facebook** | Public videos, Reels, and audio | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |

## Features

| | Feature | Description |
| :---: | :--- | :--- |
| 🔗 | **Share or paste** | Share directly from supported apps, use the clipboard banner, or paste links manually |
| 🏷️ | **Platform badges** | Automatic colored badge for TikTok, YouTube, Instagram, and Facebook |
| 👀 | **Preview first** | Vertical 9:16 preview with title/caption and video duration before downloading |
| 🎬 | **Video & audio** | Save as `MP4` with quality choice or extract audio as `MP3` |
| 🖼️ | **Slideshows** | Download individual photos from TikTok slideshow posts with `X / Y` progress |
| 📚 | **Multi-link queue** | Paste multiple links (even from different platforms) and queue them all at once |
| ▶️ | **Built-in player** | Minimalist **AndroidX Media3 (ExoPlayer)** with speed (`0.5×`–`2×`), loop, and mute |
| 📊 | **Live progress & ETA** | Real-time percentage, file size, smoothed remaining time, and cancel on exit |
| 🗂️ | **Files & History** | Search bar, type filters, file stats, quick actions, and single-file Move to Trash |
| 🧹 | **Auto-clean manager** | Optional (`7 / 14 / 30 / 60` days) — moves old downloads safely to Trash (Android 11+) |
| 📶 | **Wi-Fi only** | Optionally block downloads over mobile data |
| 🔄 | **Updates** | Automatic daily GitHub Releases check + in-app **Update download engine (`yt-dlp`)** |

## Personalization

- **Themes** — System default, light, and dark modes
- **Colors** — Material You dynamic color (Android 12+) plus preset accent color swatches
- **Layout** — Compact interface mode and toggleable animations

## Install

1. Download **`Kadro.apk`** from the [Releases](https://github.com/zlociak/Kadro/releases/latest) page.
2. Open the file on your Android device *(64-bit `arm64-v8a`, Android 8.0+)*.
3. If prompted, allow installing apps from this source.

## How to use

1. Share a link directly to **Kadro**, or copy and paste a link from TikTok, YouTube, Instagram, or Facebook.
2. Choose **Video (MP4)** or **Audio (MP3)** and pick your preferred quality.
3. Tap **Download now**.

> **Storage:** Files are saved to `Download/Kadro`. With *Save to gallery folders* enabled, they go to the `Kadro` folder inside `Movies`, `Music`, or `Pictures`.

## Languages

| Flag | Language |
| :---: | :--- |
| 🇬🇧 | English |
| 🇵🇱 | Polski |
| 🇪🇸 | Español |
| 🇫🇷 | Français |
| 🇩🇪 | Deutsch |

Only stable, maintained translations are included. Pull requests improving `src/main/res/values-*/strings.xml` are welcome.

## Open-source Libraries

Kadro uses the following open-source components (see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for details):

- **[AndroidX Media3 (ExoPlayer)](https://github.com/androidx/media)** — Apache License 2.0
- **[youtubedl-android](https://github.com/yausername/youtubedl-android)** — GPL-3.0
- **[yt-dlp](https://github.com/yt-dlp/yt-dlp)** — The Unlicense
- **[FFmpeg](https://ffmpeg.org/)** — GPL-3.0-or-later / LGPL-2.1-or-later
- **[Material Components for Android](https://github.com/material-components/material-components-android)** — Apache License 2.0

## Privacy & Build

- **No ads, no analytics.** Kadro connects directly to the selected platform to fetch media and to GitHub to check for app / `yt-dlp` updates — no third-party downloader servers are involved.
- **Automated builds.** GitHub Actions (`.github/workflows/apk.yml`) builds and publishes `Kadro.apk` automatically.
- **Signing.** `kadro.keystore` is public so updates install cleanly over previous versions. Only install APKs from this repository's official Releases.

## Disclaimer

Kadro is not affiliated with TikTok, YouTube, Instagram, or Facebook. Platforms change frequently, so downloading may occasionally break until the app or `yt-dlp` engine is updated. Please download content for personal use only, respect creators' rights, and follow each platform's Terms of Service.

---

<div align="center">
  <sub>GNU General Public License v3.0 · Built by <strong>zlociak</strong></sub>
</div>
