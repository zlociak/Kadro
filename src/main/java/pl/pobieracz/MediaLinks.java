package pl.pobieracz;

import java.util.*;
import java.util.regex.*;

class MediaLinks {
  static final String PLATFORM_TIKTOK = "TikTok";
  static final String PLATFORM_YOUTUBE = "YouTube";
  static final String PLATFORM_INSTAGRAM = "Instagram";
  static final String PLATFORM_FACEBOOK = "Facebook";
  static final String PLATFORM_OTHER = "Media";

  private static final Pattern URL_PATTERN = Pattern.compile(
      "https?://(?:[a-z0-9-]+\\.)?(?:tiktok\\.com|youtube\\.com|youtu\\.be|instagram\\.com|facebook\\.com|fb\\.watch|fb\\.gg)/[\\p{Alnum}._~:/?#\\[\\]@!$&'()*+,;=%-]+",
      Pattern.CASE_INSENSITIVE);

  static List<String> links(String text) {
    List<String> out = new ArrayList<>();
    if (text == null || text.isEmpty()) return out;
    Matcher m = URL_PATTERN.matcher(text);
    while (m.find()) {
      String url = m.group().replaceAll("[.,;!?]+$", "");
      if (url.startsWith("http://")) url = "https://" + url.substring(7);
      if (!out.contains(url)) out.add(url);
    }
    return out;
  }

  static String platform(String url) {
    if (url == null) return PLATFORM_OTHER;
    String lower = url.toLowerCase(Locale.ROOT);
    if (lower.contains("tiktok.com")) return PLATFORM_TIKTOK;
    if (lower.contains("youtube.com") || lower.contains("youtu.be")) return PLATFORM_YOUTUBE;
    if (lower.contains("instagram.com")) return PLATFORM_INSTAGRAM;
    if (lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.gg")) return PLATFORM_FACEBOOK;
    return PLATFORM_OTHER;
  }

  static int badgeColor(String platform) {
    if (PLATFORM_YOUTUBE.equals(platform)) return 0xFFD32F2F;
    if (PLATFORM_INSTAGRAM.equals(platform)) return 0xFFC2185B;
    if (PLATFORM_FACEBOOK.equals(platform)) return 0xFF1565C0;
    if (PLATFORM_TIKTOK.equals(platform)) return 0xFF121212;
    return 0xFF455A64;
  }

  static boolean isTikTok(String url) {
    return PLATFORM_TIKTOK.equals(platform(url));
  }
}
