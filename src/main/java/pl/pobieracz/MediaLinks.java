package pl.pobieracz;

import java.net.URI;
import java.util.*;
import java.util.regex.*;

class MediaLinks {
  static final String PLATFORM_TIKTOK = "TikTok";
  static final String PLATFORM_YOUTUBE = "YouTube";
  static final String PLATFORM_YT_MUSIC = "YT Music";
  static final String PLATFORM_INSTAGRAM = "Instagram";
  static final String PLATFORM_FACEBOOK = "Facebook";
  static final String PLATFORM_X = "X";
  static final String PLATFORM_REDDIT = "Reddit";
  static final String PLATFORM_TWITCH = "Twitch";
  static final String PLATFORM_SOUNDCLOUD = "SoundCloud";
  static final String PLATFORM_VIMEO = "Vimeo";
  static final String PLATFORM_PINTEREST = "Pinterest";
  static final String PLATFORM_DAILYMOTION = "Dailymotion";
  static final String PLATFORM_OTHER = "Media";

  private static final Pattern URL_PATTERN = Pattern.compile(
      "https?://(?:[a-z0-9-]+\\.)?(?:"
          + "tiktok\\.com|youtube\\.com|youtu\\.be|instagram\\.com|"
          + "facebook\\.com|fb\\.watch|fb\\.gg|"
          + "x\\.com|twitter\\.com|fxtwitter\\.com|vxtwitter\\.com|"
          + "reddit\\.com|redd\\.it|v\\.redd\\.it|"
          + "twitch\\.tv|soundcloud\\.com|vimeo\\.com|"
          + "pinterest\\.com|pin\\.it|dailymotion\\.com|dai\\.ly"
          + ")/[\\p{Alnum}._~:/?#\\[\\]@!$&'()*+,;=%-]+",
      Pattern.CASE_INSENSITIVE);

  private static final Set<String> TRACKING_PARAMS = new HashSet<>(Arrays.asList(
      "si", "igsh", "igshid", "fbclid", "rdid", "_fb_noscript",
      "share_url", "_rdr", "mibextid", "sfnsn", "feature", "s", "ref_src", "ref_url"
  ));

  static List<String> links(String text) {
    List<String> out = new ArrayList<>();
    if (text == null || text.isEmpty()) return out;
    Matcher m = URL_PATTERN.matcher(text);
    while (m.find()) {
      String url = m.group().replaceAll("[.,;!?)]+$", "");
      if (url.startsWith("http://")) url = "https://" + url.substring(7);
      url = normalizeSocialUrl(url);
      if (!out.contains(url)) out.add(url);
    }
    return out;
  }

  static String normalizeSocialUrl(String url) {
    if (url == null) return "";
    String out = url.replaceFirst("://(?:fxtwitter|vxtwitter)\\.com/", "://x.com/");
    return out;
  }

  static String cleanUrl(String url) {
    if (url == null || url.isEmpty()) return "";
    try {
      URI uri = URI.create(url);
      String query = uri.getRawQuery();
      if (query == null || query.isEmpty()) return url;
      StringBuilder cleanQuery = new StringBuilder();
      for (String pair : query.split("&")) {
        if (pair.isEmpty()) continue;
        int eq = pair.indexOf('=');
        String key = (eq >= 0 ? pair.substring(0, eq) : pair).toLowerCase(Locale.ROOT);
        if (key.startsWith("utm_") || TRACKING_PARAMS.contains(key)) continue;
        // Strip X/Twitter ?t=... tracking param, keep YouTube timestamp t=
        if ("t".equals(key) && (url.contains("x.com/") || url.contains("twitter.com/"))) continue;
        if (cleanQuery.length() > 0) cleanQuery.append('&');
        cleanQuery.append(pair);
      }
      String base = url.substring(0, url.indexOf('?'));
      String frag = uri.getRawFragment();
      String res = cleanQuery.length() > 0 ? (base + "?" + cleanQuery) : base;
      if (frag != null && !frag.isEmpty()) res += "#" + frag;
      return res;
    } catch (Exception ignored) {
      return url;
    }
  }

  static boolean isPlaylistUrl(String url) {
    if (url == null) return false;
    String lower = url.toLowerCase(Locale.ROOT);
    boolean isYt = lower.contains("youtube.com") || lower.contains("youtu.be");
    if (!isYt) return false;
    return lower.contains("/playlist?") || lower.contains("list=");
  }

  static String platform(String url) {
    if (url == null) return PLATFORM_OTHER;
    String lower = url.toLowerCase(Locale.ROOT);
    if (lower.contains("tiktok.com")) return PLATFORM_TIKTOK;
    if (lower.contains("music.youtube.com")) return PLATFORM_YT_MUSIC;
    if (lower.contains("youtube.com") || lower.contains("youtu.be")) return PLATFORM_YOUTUBE;
    if (lower.contains("instagram.com")) return PLATFORM_INSTAGRAM;
    if (lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.gg")) return PLATFORM_FACEBOOK;
    if (lower.contains("x.com") || lower.contains("twitter.com")) return PLATFORM_X;
    if (lower.contains("reddit.com") || lower.contains("redd.it")) return PLATFORM_REDDIT;
    if (lower.contains("twitch.tv")) return PLATFORM_TWITCH;
    if (lower.contains("soundcloud.com")) return PLATFORM_SOUNDCLOUD;
    if (lower.contains("vimeo.com")) return PLATFORM_VIMEO;
    if (lower.contains("pinterest.com") || lower.contains("pin.it")) return PLATFORM_PINTEREST;
    if (lower.contains("dailymotion.com") || lower.contains("dai.ly")) return PLATFORM_DAILYMOTION;
    return PLATFORM_OTHER;
  }

  static int badgeColor(String platform) {
    if (PLATFORM_YOUTUBE.equals(platform)) return 0xFFD32F2F;
    if (PLATFORM_YT_MUSIC.equals(platform)) return 0xFFE53935;
    if (PLATFORM_INSTAGRAM.equals(platform)) return 0xFFC2185B;
    if (PLATFORM_FACEBOOK.equals(platform)) return 0xFF1565C0;
    if (PLATFORM_TIKTOK.equals(platform)) return 0xFF121212;
    if (PLATFORM_X.equals(platform)) return 0xFF212121;
    if (PLATFORM_REDDIT.equals(platform)) return 0xFFFF4500;
    if (PLATFORM_TWITCH.equals(platform)) return 0xFF7B1FA2;
    if (PLATFORM_SOUNDCLOUD.equals(platform)) return 0xFFEF6C00;
    if (PLATFORM_VIMEO.equals(platform)) return 0xFF00897B;
    if (PLATFORM_PINTEREST.equals(platform)) return 0xFFB71C1C;
    if (PLATFORM_DAILYMOTION.equals(platform)) return 0xFF0277BD;
    return 0xFF455A64;
  }

  static boolean isYouTubeFamily(String platform) {
    return PLATFORM_YOUTUBE.equals(platform) || PLATFORM_YT_MUSIC.equals(platform);
  }

  static boolean isTikTok(String url) {
    return PLATFORM_TIKTOK.equals(platform(url));
  }
}
