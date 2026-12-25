<div align="center">

<img src="docs/kadro.png" width="96" height="96" alt="Kadro Icon" />

# Kadro

**A minimalist TikTok downloader for Android, built with Material Design 3.**

[[https://img.shields.io/github/v/release/zlociak/Kadro?style=for-the-badge&color=6750A4&label=Release]](https://github.com/zlociak/Kadro/releases/latest)
[[https://img.shields.io/github/actions/workflow/status/zlociak/Kadro/apk.yml?style=for-the-badge&color=1E8E3E&label=Build]](https://github.com/zlociak/Kadro/actions)
[[https://img.shields.io/badge/License-MIT-49454F?style=for-the-badge]](LICENSE)

[**Download Latest APK**](https://github.com/zlociak/Kadro/releases/latest) · [Features](#features) · [How to use](#how-to-use) · [Languages](#languages) · [Changelog](CHANGELOG.md)

</div>

---

## Features

| | Feature | Description |
| :---: | :--- | :--- |
| 🔗 | **Share, paste, or detect** | Share straight from TikTok, paste manually, use the clipboard banner, or enable auto-paste on open |
| 📚 | **Multi-link queue** | Paste text containing multiple TikTok links to detect and queue them all at once |
| 👀 | **9:16 Preview** | Full vertical TikTok preview with caption before starting a download |
| 🎬 | **Video & audio** | Save as `MP4` (clean stream without watermark, real resolution & file size) or extract audio as `MP3` |
| 🖼️ | **Slideshows** | Download all photos from TikTok slideshow posts with live `X / Y` progress |
| 📊 | **Live progress & fallback** | Real-time progress, smoothed ETA, automatic backup link fallback, and retry button |
| ▶️ | **Built-in player** | Play downloaded videos and audio inside Kadro, or open in *Files by Google* |
| ⚡ | **Home shortcuts** | Quick `Video / Audio` selector, clear button, and recently downloaded list on the home screen |
| 🕘 | **History & stats** | Total file count and storage used, `All / Video / Audio / Photos` filters, status badges, and clear history |
| 📶 | **Wi-Fi only** | Optionally block downloads over mobile data |
| 🔄 | **In-app updates** | Checks GitHub Releases using `code=` build tracking (automatic checks are off by default) |

## Personalization

- **Themes** — System default, light, and dark modes
- **Dynamic color & swatches** — Material You on Android 12+, plus preset accent colors with live color dot previews
- **Layout** — Compact mode and toggleable animations

## Install

1. Download **`Kadro.apk`** from the [Releases](https://github.com/zlociak/Kadro/releases/latest) page.
2. Open the file on your Android device.
3. If prompted, allow installing apps from this source.

> **Updating from v26 or older?** Install `Kadro.apk` manually once (no need to uninstall). All newer versions update automatically inside the app.

## How to use

1. In TikTok, tap **Share → Kadro** *(or copy the link and tap the clipboard banner / paste inside the app)*.
2. Choose **MP4** or **MP3** (you can also set it right on the home screen) and pick your preferred quality.
3. Tap **Download**.
4. When finished, play the file directly in Kadro, open it in *Files by Google*, share it, or copy the caption.

> **Storage:** Files are saved to `Download/Kadro`. With *Save to gallery folders* enabled, they go to the `Kadro` folder inside `Movies`, `Music`, or `Pictures`.

## Languages

| Status | Languages |
| :--- | :--- |
| ✅ **Complete** | English, Polish, Spanish, French, German |

Pull requests improving translations in `src/main/res/values-*/strings.xml` are welcome.

## Privacy & Build

- **No ads, no analytics.** Kadro only connects to TikTok to fetch media and to GitHub to check for updates — no third-party downloader servers are involved.
- **Automated builds.** Every push triggers `.github/workflows/apk.yml` in GitHub Actions to build and publish `Kadro.apk` when the `VERSION` file is updated.
- **Signing.** `kadro.keystore` is public so updates install cleanly over previous versions. Only install APKs from this repository's official Releases.

## Disclaimer

Kadro is not affiliated with TikTok. TikTok changes its website frequently, so downloading may occasionally break until the app is updated. Please download content for personal use only, respect creators' rights, and follow TikTok's Terms of Service.

---

<div align="center">
  <sub>MIT License · Built by <strong>zlociak</strong></sub>
</div>
