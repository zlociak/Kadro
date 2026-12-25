<div align="center">

<img src="docs/kadro.png" width="96" height="96" alt="Kadro Icon" />

# Kadro

**A minimalist TikTok downloader for Android, built with Material Design 3.**

[![Release](https://img.shields.io/github/v/release/zlociak/Kadro?style=for-the-badge&color=6750A4&label=Release)](https://github.com/zlociak/Kadro/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/zlociak/Kadro/apk.yml?style=for-the-badge&color=1E8E3E&label=Build)](https://github.com/zlociak/Kadro/actions)
[![License](https://img.shields.io/badge/License-MIT-49454F?style=for-the-badge)](LICENSE)

[**Download Latest APK**](https://github.com/zlociak/Kadro/releases/latest) · [Features](#features) · [How to use](#how-to-use) · [Languages](#languages)

</div>

---

## Features

| | Feature | Description |
| :---: | :--- | :--- |
| 🔗 | **Share or paste** | Send a video directly from TikTok to Kadro, or paste the link manually |
| 👀 | **Preview first** | Check the cover image and caption before starting a download |
| 🎬 | **Video & audio** | Save as `MP4` (with quality choice) or extract audio as `MP3` |
| 🖼️ | **Slideshows** | Download individual photos from TikTok slideshow posts |
| 📊 | **Live progress** | Real-time percentage, file size, and estimated time left |
| 📂 | **Quick actions** | Open the file, open in *Files by Google*, share, or copy the caption |
| 🕘 | **History** | Reopen, share, or delete previous downloads |
| 📶 | **Wi-Fi only** | Optionally block downloads over mobile data |
| 🔄 | **Updates** | Check GitHub Releases inside the app (automatic checks are off by default) |

## Personalization

- **Themes** — System default, light, and dark modes
- **Dynamic color** — Material You accent colors on Android 12+
- **App icons** — 3 selectable launcher icons
- **Layout** — Compact mode and toggleable animations

## Install

1. Download **`Kadro.apk`** from the [Releases](https://github.com/zlociak/Kadro/releases/latest) page.
2. Open the file on your Android device.
3. If prompted, allow installing apps from this source.

## How to use

1. In TikTok, tap **Share → Kadro** *(or copy the link and paste it inside the app)*.
2. Choose **MP4** or **MP3** and pick your preferred quality.
3. Tap **Download**.

> **Storage:** Files are saved to `Download/Kadro`. With *Save to gallery folders* enabled, they go to the `Kadro` folder inside `Movies`, `Music`, or `Pictures`.

## Languages

| Status | Languages |
| :--- | :--- |
| ✅ **Complete / nearly complete** | English, Polish, Ukrainian |
| 🟡 **Partly translated** | German, Spanish, French, Italian, Portuguese, Dutch, Turkish |
| ⏳ **Selectable (English fallback)** | Russian, Czech, Japanese, Chinese, Hindi |

Pull requests improving translations in `src/main/res/values-*/strings.xml` are welcome.

## Privacy & Build

- **No ads, no analytics.** Kadro only connects to TikTok to fetch media and to GitHub to check for updates — no third-party downloader servers are involved.
- **Automated builds.** Every push triggers `.github/workflows/apk.yml` in GitHub Actions to build and publish `Kadro.apk`.
- **Signing.** `kadro.keystore` is public so updates install cleanly over previous versions. Only install APKs from this repository's official Releases.

## Disclaimer

Kadro is not affiliated with TikTok. TikTok changes its website frequently, so downloading may occasionally break until the app is updated. Please download content for personal use only, respect creators' rights, and follow TikTok's Terms of Service.

---

<div align="center">
  <sub>MIT License · Built by <strong>zlociak</strong></sub>
</div>
