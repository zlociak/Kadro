package pl.pobieracz;

class DownloadOptions {
  static final String MODE_MP4 = "mp4";
  static final String MODE_MP3 = "mp3";
  static final String MODE_GIF = "gif";
  static final String MODE_RINGTONE = "ringtone";

  final String mode;
  final String quality;
  final String mp3Bitrate;
  final int trimStartSec;
  final int trimEndSec;
  final boolean subtitles;
  final String subLang;
  final boolean sponsorBlock;
  final boolean embedMetadata;
  final String fileTemplate;
  final boolean galleryFolders;

  DownloadOptions(
      String mode,
      String quality,
      String mp3Bitrate,
      int trimStartSec,
      int trimEndSec,
      boolean subtitles,
      String subLang,
      boolean sponsorBlock,
      boolean embedMetadata,
      String fileTemplate,
      boolean galleryFolders) {
    this.mode = mode == null ? MODE_MP4 : mode;
    this.quality = quality == null ? "medium" : quality;
    this.mp3Bitrate = mp3Bitrate == null ? "192" : mp3Bitrate;
    this.trimStartSec = trimStartSec;
    this.trimEndSec = trimEndSec;
    this.subtitles = subtitles;
    this.subLang = subLang == null ? "en" : subLang;
    this.sponsorBlock = sponsorBlock;
    this.embedMetadata = embedMetadata;
    this.fileTemplate = fileTemplate == null ? "author_title" : fileTemplate;
    this.galleryFolders = galleryFolders;
  }

  boolean hasTrim() {
    return trimStartSec >= 0 || trimEndSec >= 0;
  }

  String outputExt() {
    if (MODE_GIF.equals(mode)) return "gif";
    if (MODE_MP3.equals(mode) || MODE_RINGTONE.equals(mode)) return "mp3";
    return "mp4";
  }

  String outputMime() {
    if (MODE_GIF.equals(mode)) return "image/gif";
    if (MODE_MP3.equals(mode) || MODE_RINGTONE.equals(mode)) return "audio/mpeg";
    return "video/mp4";
  }

  boolean isAudioOutput() {
    return MODE_MP3.equals(mode) || MODE_RINGTONE.equals(mode);
  }
}
